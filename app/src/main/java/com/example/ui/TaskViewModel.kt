package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.Task
import com.example.data.TaskRepository
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class TaskViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: TaskRepository
    
    val allTasks: StateFlow<List<Task>>
    val focusTasks: StateFlow<List<Task>>
    val backlogTasks: StateFlow<List<Task>>
    val completedTasks: StateFlow<List<Task>>

    private val _generatingTasks = MutableStateFlow<Set<Int>>(emptySet())
    val generatingTasks: StateFlow<Set<Int>> = _generatingTasks.asStateFlow()

    private val _selectedDate = MutableStateFlow(getCurrentDateString())
    val selectedDate: StateFlow<String> = _selectedDate.asStateFlow()

    // Event flow for launching confetti
    private val _confettiTrigger = MutableStateFlow(0)
    val confettiTrigger: StateFlow<Int> = _confettiTrigger.asStateFlow()

    // Last deleted/completed task for Undo snackbars
    private var lastActionTask: Task? = null
    private var lastActionType: String? = null // "delete", "complete", "demote"
    private val _undoMessageEvent = MutableSharedFlow<String>()
    val undoMessageEvent: SharedFlow<String> = _undoMessageEvent.asSharedFlow()

    // Yesterday's incomplete tasks count for morning kickoff
    private val _yesterdayIncompleteTasks = MutableStateFlow<List<Task>>(emptyList())
    val yesterdayIncompleteTasks: StateFlow<List<Task>> = _yesterdayIncompleteTasks.asStateFlow()

    // Requested add slot from widget deep links
    private val _requestedAddSlot = MutableStateFlow<Int?>(null)
    val requestedAddSlot: StateFlow<Int?> = _requestedAddSlot.asStateFlow()

    fun setRequestedAddSlot(slot: Int?) {
        _requestedAddSlot.value = slot
    }

    init {
        val database = AppDatabase.getDatabase(application)
        val taskDao = database.taskDao()
        repository = TaskRepository(taskDao)

        allTasks = repository.allTasks.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        focusTasks = _selectedDate.flatMapLatest { date ->
            repository.getFocusTasksByDate(date)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        backlogTasks = repository.backlogTasks.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        completedTasks = repository.completedTasks.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        viewModelScope.launch {
            focusTasks.collect { tasks ->
                com.example.AppNotifier.updateNotificationAndWidget(application, tasks)
            }
        }

        checkYesterdayIncompleteTasks()
    }

    private fun checkYesterdayIncompleteTasks() {
        viewModelScope.launch {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -1)
            val yesterdayStr = sdf.format(cal.time)
            val tasks = repository.getFocusTasksByDateNow(yesterdayStr)
            _yesterdayIncompleteTasks.value = tasks.filter { !it.isCompleted }
        }
    }

    fun rolloverYesterdayTasks() {
        val incomplete = _yesterdayIncompleteTasks.value
        if (incomplete.isEmpty()) return
        viewModelScope.launch {
            val todayStr = getCurrentDateString()
            val currentTodayFocus = repository.getFocusTasksByDateNow(todayStr)
            var activeSlots = currentTodayFocus.mapNotNull { it.focusSlot }.toMutableSet()
            
            for (task in incomplete) {
                val nextSlot = listOf(1, 2, 3).firstOrNull { it !in activeSlots }
                if (nextSlot != null) {
                    activeSlots.add(nextSlot)
                    repository.update(task.copy(targetDate = todayStr, focusSlot = nextSlot, isFocus = true))
                } else {
                    // Send remainder to backlog
                    repository.update(task.copy(isFocus = false, focusSlot = null, targetDate = null))
                }
            }
            _yesterdayIncompleteTasks.value = emptyList()
            _undoMessageEvent.emit("Yesterday's tasks rolled over")
        }
    }

    fun dismissRollover() {
        _yesterdayIncompleteTasks.value = emptyList()
    }

    // Helper: Find open slot (1, 2, or 3)
    private fun getNextAvailableFocusSlot(currentFocus: List<Task>): Int? {
        val activeSlots = currentFocus.mapNotNull { it.focusSlot }
        val allSlots = listOf(1, 2, 3)
        return allSlots.firstOrNull { it !in activeSlots }
    }

    // Add a task to the Everything Else Backlog
    fun addTaskToBacklog(title: String) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val task = Task(
                title = title,
                isFocus = false,
                focusSlot = null,
                targetDate = null // Let backlogs be un-dated or just float
            )
            repository.insert(task)
        }
    }

    // Set a task's title at a specific focus slot (replacing or archiving existing)
    fun setFocusTaskTitleAtSlot(slot: Int, title: String, notes: String? = null) {
        if (title.isBlank()) return
        viewModelScope.launch {
            // Demote existing task in this slot if any
            val existing = focusTasks.value.find { it.focusSlot == slot }
            existing?.let {
                repository.update(it.copy(isFocus = false, focusSlot = null))
            }
            
            // Create and insert new focus task
            val task = Task(
                title = title,
                isFocus = true,
                focusSlot = slot,
                targetDate = _selectedDate.value,
                notes = notes
            )
            repository.insert(task)
        }
    }

    // Add a task directly to focus slots if space is available
    fun addTaskToFocus(title: String): Boolean {
        if (title.isBlank()) return false
        val currentFocus = focusTasks.value
        val nextSlot = getNextAvailableFocusSlot(currentFocus) ?: return false // No space
        
        viewModelScope.launch {
            val task = Task(
                title = title,
                isFocus = true,
                focusSlot = nextSlot,
                targetDate = _selectedDate.value
            )
            repository.insert(task)
        }
        return true
    }

    // Promote a backlog task to a focus slot
    fun promoteTask(task: Task): Boolean {
        val currentFocus = focusTasks.value
        val nextSlot = getNextAvailableFocusSlot(currentFocus) ?: return false // No slots available (slots is 3 maximum)
        
        viewModelScope.launch {
            repository.update(
                task.copy(
                    isFocus = true,
                    focusSlot = nextSlot,
                    targetDate = _selectedDate.value
                )
            )
        }
        return true
    }

    // Change slot of focus task (for reordering / drag and drop UI simulation)
    fun moveFocusSlot(task: Task, targetSlot: Int) {
        if (targetSlot !in listOf(1, 2, 3)) return
        viewModelScope.launch {
            // If another task currently holds targetSlot, swap them or displace it
            val displacement = focusTasks.value.find { it.focusSlot == targetSlot }
            if (displacement != null) {
                repository.update(displacement.copy(focusSlot = task.focusSlot))
            }
            repository.update(task.copy(focusSlot = targetSlot))
        }
    }

    // Demote a focus task back to backlog
    fun demoteTask(task: Task) {
        lastActionTask = task
        lastActionType = "demote"
        viewModelScope.launch {
            repository.update(
                task.copy(
                    isFocus = false,
                    focusSlot = null
                )
            )
            _undoMessageEvent.emit("Moved \"${task.title}\" to backlog")
        }
    }

    // Toggle task completion
    fun toggleCompletion(task: Task) {
        viewModelScope.launch {
            val newState = !task.isCompleted
            val updatedTask = task.copy(
                isCompleted = newState,
                dateCompleted = if (newState) System.currentTimeMillis() else null
            )
            repository.update(updatedTask)

            // Trigger confetti burst celebration when completing
            if (newState) {
                _confettiTrigger.value += 1
                lastActionTask = task
                lastActionType = "complete"
                _undoMessageEvent.emit("Completed \"${task.title}\"")
            }
        }
    }

    // Delete a task entirely
    fun deleteTask(task: Task) {
        lastActionTask = task
        lastActionType = "delete"
        viewModelScope.launch {
            repository.delete(task)
            _undoMessageEvent.emit("Deleted \"${task.title}\"")
        }
    }

    // Undo last action (delete, complete, or demote)
    fun undoLastAction() {
        val task = lastActionTask ?: return
        val type = lastActionType ?: return
        viewModelScope.launch {
            when (type) {
                "delete" -> repository.insert(task)
                "complete" -> {
                    repository.update(task.copy(isCompleted = false, dateCompleted = null))
                }
                "demote" -> {
                    repository.update(task)
                }
            }
            lastActionTask = null
            lastActionType = null
        }
    }

    // Archive completed focus tasks to historical memory to clear the board
    fun archiveCompletedFocusTasks() {
        viewModelScope.launch {
            focusTasks.value.filter { it.isCompleted }.forEach { task ->
                // Complete archive means we update its isFocus = false, keep isCompleted=true so it displays in our historical calendar completed counts!
                repository.update(
                    task.copy(
                        isFocus = false,
                        focusSlot = null
                    )
                )
            }
        }
    }

    // Utility: Date formats
    fun getCurrentDateString(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        return sdf.format(Date())
    }
    
    fun selectDate(date: String) {
        _selectedDate.value = date
    }

    fun selectPreviousDay() {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        try {
            val date = sdf.parse(_selectedDate.value) ?: return
            val cal = Calendar.getInstance()
            cal.time = date
            cal.add(Calendar.DAY_OF_YEAR, -1)
            _selectedDate.value = sdf.format(cal.time)
        } catch (e: Exception) {
            // ignore
        }
    }

    fun selectNextDay() {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        try {
            val date = sdf.parse(_selectedDate.value) ?: return
            val cal = Calendar.getInstance()
            cal.time = date
            cal.add(Calendar.DAY_OF_YEAR, 1)
            _selectedDate.value = sdf.format(cal.time)
        } catch (e: Exception) {
            // ignore
        }
    }

    // Move task to previous slot
    fun moveUp(task: Task) {
        val currentSlot = task.focusSlot ?: return
        if (currentSlot <= 1) return
        val currentFocus = focusTasks.value
        val aboveTask = currentFocus.find { it.focusSlot == currentSlot - 1 }
        
        viewModelScope.launch {
            aboveTask?.let {
                repository.update(it.copy(focusSlot = currentSlot))
            }
            repository.update(task.copy(focusSlot = currentSlot - 1))
        }
    }

    // Move task to next slot
    fun moveDown(task: Task) {
        val currentSlot = task.focusSlot ?: return
        if (currentSlot >= 3) return
        val currentFocus = focusTasks.value
        val belowTask = currentFocus.find { it.focusSlot == currentSlot + 1 }
        
        viewModelScope.launch {
            belowTask?.let {
                repository.update(it.copy(focusSlot = currentSlot))
            }
            repository.update(task.copy(focusSlot = currentSlot + 1))
        }
    }
    
    fun moveToNextDay(task: Task) {
        viewModelScope.launch {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val dateStr = task.targetDate ?: getCurrentDateString()
            val date = sdf.parse(dateStr)
            if (date != null) {
                val cal = Calendar.getInstance()
                cal.time = date
                cal.add(Calendar.DAY_OF_YEAR, 1)
                val nextDayStr = sdf.format(cal.time)
                
                val nextDayTasks = repository.getFocusTasksByDateNow(nextDayStr)
                val usedSlots = nextDayTasks.mapNotNull { it.focusSlot }
                val nextSlot = listOf(1, 2, 3).firstOrNull { it !in usedSlots }
                
                if (nextSlot != null) {
                    repository.update(task.copy(targetDate = nextDayStr, focusSlot = nextSlot))
                } else {
                    repository.update(task.copy(isFocus = false, focusSlot = null, targetDate = nextDayStr))
                }
            }
        }
    }

    fun getCalendarDays(): List<DayState> {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val dayFormat = SimpleDateFormat("E", Locale.getDefault()) // "Mon", etc.
        val todayStr = getCurrentDateString()
        
        val days = mutableListOf<DayState>()
        val tasksSnapshot = allTasks.value
        
        for (i in -14..14) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DATE, i)
            val dateStr = sdf.format(cal.time)
            val isToday = dateStr == todayStr
            val label = dayFormat.format(cal.time)
            
            val dayTasks = tasksSnapshot.filter { it.isFocus && it.targetDate == dateStr }
            val completed = dayTasks.count { it.isCompleted }
            val total = dayTasks.size
            
            days.add(DayState(dateStr, label, isToday, total, completed))
        }
        return days
    }

    fun breakDownTask(task: Task) {
        viewModelScope.launch {
            _generatingTasks.value += task.id
            val subtasksJson = com.example.data.GeminiApi.breakDownTask(task.title, task.notes)
            val updatedTask = task.copy(subtasks = subtasksJson)
            repository.update(updatedTask)
            _generatingTasks.value -= task.id
        }
    }

    fun toggleSubtask(task: Task, subtaskText: String) {
        viewModelScope.launch {
            try {
                // Subtasks stored as JSON string with completed state prefix or array
                // If it starts with [DONE], toggle it
                val array = org.json.JSONArray(task.subtasks)
                val newArray = org.json.JSONArray()
                for (i in 0 until array.length()) {
                    val item = array.getString(i)
                    if (item == subtaskText) {
                        if (item.startsWith("✓ ")) {
                            newArray.put(item.removePrefix("✓ "))
                        } else {
                            newArray.put("✓ $item")
                        }
                    } else {
                        newArray.put(item)
                    }
                }
                repository.update(task.copy(subtasks = newArray.toString()))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}

data class DayState(
    val dateString: String,
    val dayLabel: String,
    val isToday: Boolean,
    val totalFocus: Int,
    val completedFocus: Int
)
