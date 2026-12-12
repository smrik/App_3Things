package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.Task
import com.example.data.TaskRepository
import com.example.data.asciiDigits
import com.example.data.isPlannedFor
import com.example.data.localDay
import com.example.data.plannerDateFormat
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class TaskViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: TaskRepository
    
    val dailyPriorities: StateFlow<DailyPriorities>
    val backlogTasks: StateFlow<List<Task>>
    val completedTasks: StateFlow<List<Task>>

    private val _generatingTasks = MutableStateFlow<Set<Int>>(emptySet())
    val generatingTasks: StateFlow<Set<Int>> = _generatingTasks.asStateFlow()

    private val today = MutableStateFlow(localDay())
    private val selectedDate = MutableStateFlow(today.value)
    val todayTasks: StateFlow<List<Task>>

    private val _capture = MutableStateFlow(CaptureState.Ready)
    internal val capture = _capture.asStateFlow()
    private val _undoMessageEvent = MutableSharedFlow<UndoAction>()
    internal val undoMessageEvent = _undoMessageEvent.asSharedFlow()

    init {
        val database = AppDatabase.getDatabase(application)
        val taskDao = database.taskDao()
        repository = TaskRepository(taskDao)

        val scheduledTasks = repository.focusTasks.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
        dailyPriorities = combine(selectedDate, scheduledTasks) { date, scheduled ->
            DailyPriorities(date, scheduled.filter { it.isPlannedFor(date) })
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DailyPriorities(selectedDate.value, emptyList())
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

        todayTasks = combine(today, scheduledTasks) { day, tasks ->
            tasks.filter { it.isPlannedFor(day) }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

        viewModelScope.launch {
            scheduledTasks.collect { com.example.Reminders.refresh(application) }
        }
        viewModelScope.launch {
            todayTasks.collect { tasks ->
                com.example.AppNotifier.updateNotificationAndWidget(application, tasks)
            }
        }
    }

    // Called on first resume, later resumes and system date/time changes, never on tab selection.
    fun refreshLocalDate(): String {
        val day = localDay()
        today.value = day
        viewModelScope.launch {
            repository.recoverMissedPriorities(day)
            com.example.Reminders.refresh(getApplication())
        }
        return day
    }

    // Hold the save across activity recreation. Consume the draft only after Room commits.
    internal fun saveCapture(tasks: List<Task>, slot: Int?) {
        if (_capture.value !in setOf(CaptureState.Ready, CaptureState.Failed)) return
        val day = dailyPriorities.value.date
        val created = System.currentTimeMillis()
        val batch = tasks.filter { it.title.isNotBlank() }.map {
            Task(title = it.title.trim(), notes = it.notes, deadline = it.deadline, dateCreated = created)
        }
        if (batch.isEmpty()) return
        _capture.value = CaptureState.Saving
        viewModelScope.launch {
            _capture.value = try {
                if (slot == null) {
                    repository.insertInboxTasks(batch)
                    CaptureState.Saved
                } else {
                    val priority = batch.single().copy(isFocus = true, focusSlot = slot, targetDate = day)
                    if (repository.insertPriorityOrQueue(priority)) CaptureState.Saved else CaptureState.Queued
                }
            } catch (_: android.database.sqlite.SQLiteException) {
                CaptureState.Failed
            }
        }
    }

    internal fun resetCapture() {
        if (_capture.value != CaptureState.Saving) _capture.value = CaptureState.Ready
    }

    fun setDeadline(task: Task, deadline: String?) {
        viewModelScope.launch { repository.setDeadline(task.id, deadline) }
    }

    suspend fun promoteTask(task: Task, slot: Int? = null): Boolean =
        repository.promoteFromInbox(task.id, dailyPriorities.value.date, slot)

    suspend fun replacePriority(task: Task, occupant: Task): Boolean =
        occupant.isPlannedFor(dailyPriorities.value.date) && repository.replaceFromInbox(task.id, occupant)

    fun demoteTask(task: Task) {
        viewModelScope.launch {
            if (repository.moveToInbox(task)) {
                _undoMessageEvent.emit(UndoAction("Moved \"${task.title}\" to Inbox") {
                    repository.restorePriority(task)
                })
            }
        }
    }

    fun toggleCompletion(task: Task) {
        viewModelScope.launch {
            if (repository.setCompleted(task, !task.isCompleted) && !task.isCompleted) {
                _undoMessageEvent.emit(UndoAction("Completed \"${task.title}\"") {
                    repository.setCompleted(task, false)
                })
            }
        }
    }

    fun deleteTask(task: Task) {
        viewModelScope.launch {
            val deleted = repository.deleteFromInbox(task.id) ?: return@launch
            _undoMessageEvent.emit(UndoAction("Deleted \"${deleted.title}\"") {
                repository.insert(deleted)
            })
        }
    }

    internal fun undo(action: UndoAction) {
        viewModelScope.launch { action.restore() }
    }

    fun archiveCompletedFocusTasks() {
        val day = dailyPriorities.value.date
        viewModelScope.launch { repository.archiveCompleted(day) }
    }

    fun selectDate(date: String) {
        selectedDate.value = date
    }

    fun moveUp(task: Task) = moveFocusSlot(task, -1)

    fun moveDown(task: Task) = moveFocusSlot(task, 1)

    private fun moveFocusSlot(task: Task, offset: Int) {
        val slot = task.focusSlot ?: return
        viewModelScope.launch { repository.reorderPriority(task, slot + offset) }
    }

    fun moveToNextDay(task: Task) {
        val day = task.targetDate?.asciiDigits() ?: return
        val format = plannerDateFormat().apply { timeZone = TimeZone.getTimeZone("UTC") }
        val date = format.parse(day, java.text.ParsePosition(0)) ?: return
        val calendar = Calendar.getInstance(format.timeZone, Locale.US).apply {
            time = date
            add(Calendar.DATE, 1)
        }
        viewModelScope.launch { repository.movePriorityToDay(task, format.format(calendar.time)) }
    }

    fun getCalendarDays(): List<DayState> {
        val locale = Locale.getDefault()
        val key = plannerDateFormat()
        val weekday = SimpleDateFormat("EEE", locale)
        val number = SimpleDateFormat("d", locale)
        val caption = SimpleDateFormat("EEE · d MMM", locale)
        val calendar = Calendar.getInstance()
        // Show whole Monday–Sunday weeks across the existing two-week navigation range on either side.
        val daysSinceMonday = (calendar.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
        calendar.add(Calendar.DATE, -14 - daysSinceMonday)
        return List(35) {
            val day = calendar.time
            calendar.add(Calendar.DATE, 1)
            DayState(key.format(day), weekday.format(day).uppercase(locale),
                number.format(day), caption.format(day).uppercase(locale))
        }
    }

    fun breakDownTask(task: Task) {
        viewModelScope.launch {
            _generatingTasks.value += task.id
            val subtasksJson = com.example.data.GeminiApi.breakDownTask(task.title, task.notes)
            // A response can arrive after midnight, when recovery has already moved this task.
            if (subtasksJson != "[]") repository.updateSubtasks(task.id, subtasksJson)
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
                repository.updateSubtasks(task.id, newArray.toString())
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}

data class DailyPriorities(val date: String, val tasks: List<Task>)

data class DayState(
    val dateString: String,
    val weekday: String,
    val number: String,
    val caption: String,
)

internal enum class CaptureState { Ready, Saving, Saved, Queued, Failed }

internal class UndoAction(val message: String, val restore: suspend () -> Unit)
