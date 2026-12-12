package com.example.data

import androidx.room.*
import java.util.Date
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONException

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY dateCreated DESC")
    fun getAllTasks(): Flow<List<Task>>

    fun getFocusTasksByDate(date: String): Flow<List<Task>> =
        getFocusTasks().map { tasks -> tasks.filter { it.isPlannedFor(date) } }

    // Include legacy localized digits in slot checks without rewriting those rows.
    @Query("SELECT * FROM tasks WHERE isFocus = 1 AND (targetDate = :date OR targetDate GLOB '*[^0-9-]*')")
    suspend fun focusCandidates(date: String): List<Task>

    suspend fun getFocusTasksByDateNow(date: String): List<Task> =
        focusCandidates(date).filter { it.isPlannedFor(date) }

    @Query("SELECT DISTINCT targetDate FROM tasks WHERE isFocus = 1 AND isCompleted = 0 AND targetDate IS NOT NULL")
    suspend fun openPriorityDates(): List<String>

    @Query("""
        UPDATE tasks SET isFocus = 0, focusSlot = NULL, targetDate = NULL
        WHERE isFocus = 1 AND isCompleted = 0 AND targetDate IN (:dates)
    """)
    suspend fun releaseOpenPriorities(dates: List<String>): Int

    @Transaction
    suspend fun recoverMissedPriorities(today: String): Int {
        val missed = missedDates(openPriorityDates(), today)
        // Older Android SQLite builds accept at most 999 bound parameters.
        return missed.chunked(900).sumOf { releaseOpenPriorities(it) }
    }

    @Query("UPDATE tasks SET subtasks = :subtasks WHERE id = :id")
    suspend fun updateSubtasks(id: Int, subtasks: String)

    @Transaction
    suspend fun saveSteps(snapshot: Task, steps: String): Boolean {
        val current = findTask(snapshot.id) ?: return false
        // Inbox drafts must still point to the same unplanned task, and a priority
        // must still occupy the slot that the person opened for review.
        if (current.isFocus != snapshot.isFocus || current.targetDate != snapshot.targetDate ||
            current.focusSlot != snapshot.focusSlot || current.deadline != snapshot.deadline) return false
        if (current.isCompleted || current.dateCreated != snapshot.dateCreated ||
            current.subtasks != snapshot.subtasks || current.title != snapshot.title) return false
        updateSubtasks(snapshot.id, steps)
        return true
    }

    @Transaction
    suspend fun toggleSubtask(snapshot: Task, index: Int): Boolean {
        val current = currentPriority(snapshot) ?: return false
        if (snapshot.isCompleted || current.isCompleted || current.title != snapshot.title) return false
        // Rapid taps can share a snapshot. Allow intervening ticks, but reject edits
        // or reordered steps. Duplicate labels still refer to distinct positions.
        val before: JSONArray
        val latest: JSONArray
        try {
            before = JSONArray(snapshot.subtasks)
            latest = JSONArray(current.subtasks)
        } catch (_: JSONException) {
            return false
        }
        if (before.length() != latest.length() || index !in 0 until latest.length()) return false
        val checked = "✓ "
        for (i in 0 until latest.length()) {
            val original = before.opt(i) as? String ?: return false
            val label = (latest.opt(i) as? String)?.removePrefix(checked) ?: return false
            if (label.isBlank() || original.removePrefix(checked) != label) return false
        }
        val step = latest.getString(index)
        latest.put(index, if (step.startsWith(checked)) step.removePrefix(checked) else checked + step)
        updateSubtasks(snapshot.id, latest.toString())
        return true
    }

    @Query("SELECT * FROM tasks WHERE isFocus = 1")
    fun getFocusTasks(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE isFocus = 0 AND isCompleted = 0 ORDER BY dateCreated DESC, id ASC")
    fun getBacklogTasks(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE isCompleted = 1 AND dateCompleted IS NOT NULL ORDER BY dateCompleted DESC, id DESC")
    fun getCompletedTasks(): Flow<List<Task>>

    @Query("UPDATE tasks SET isFocus = 1, focusSlot = :slot, targetDate = :date WHERE id = :id AND isFocus = 0 AND isCompleted = 0")
    suspend fun assignInboxTask(id: Int, date: String, slot: Int): Int

    @Transaction
    suspend fun promoteFromInbox(id: Int, date: String, requestedSlot: Int?): Boolean {
        val occupied = getFocusTasksByDateNow(date).mapNotNull { it.focusSlot }
        val slot = requestedSlot ?: (1..3).firstOrNull { it !in occupied } ?: return false
        if (slot !in 1..3 || slot in occupied) return false
        return assignInboxTask(id, date, slot) == 1
    }

    @Transaction
    suspend fun applyPlan(day: String, tasks: List<Task>): Boolean {
        if (!validPlanDay(day) || tasks.size !in 1..3 || tasks.distinctBy { it.id }.size != tasks.size) return false
        val slots = freePrioritySlots(getFocusTasksByDateNow(day))
        if (tasks.size > slots.size) return false
        // Check the whole selection before assigning any row. A changed deadline can change the ranking.
        if (tasks.any { it.isFocus || it.isCompleted || findTask(it.id) != it }) return false
        tasks.forEachIndexed { index, task ->
            check(assignInboxTask(task.id, day, slots[index]) == 1)
        }
        return true
    }

    @Transaction
    suspend fun replaceFromInbox(id: Int, snapshot: Task): Boolean {
        val occupant = currentPriority(snapshot) ?: return false
        if (occupant.isCompleted != snapshot.isCompleted) return false
        val day = occupant.targetDate?.asciiDigits() ?: return false
        val slot = occupant.focusSlot ?: return false
        if (slot !in 1..3 || assignInboxTask(id, day, slot) != 1) return false
        updateTask(occupant.copy(
            isFocus = false, focusSlot = null,
            targetDate = if (occupant.isCompleted) occupant.targetDate else null,
        ))
        return true
    }

    @Transaction
    suspend fun insertPriorityOrQueue(priority: Task): Boolean {
        val date = requireNotNull(priority.targetDate)
        val available = getFocusTasksByDateNow(date).none { it.focusSlot == priority.focusSlot }
        insertTask(if (available) priority else priority.copy(isFocus = false, focusSlot = null, targetDate = null))
        return available
    }

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun findTask(id: Int): Task?

    // Compare the assignment inside the transaction. A delayed tap must never restore a
    // priority that recovery or another action has already moved.
    suspend fun currentPriority(snapshot: Task): Task? = findTask(snapshot.id)?.takeIf {
        it.isFocus && it.targetDate == snapshot.targetDate && it.focusSlot == snapshot.focusSlot
    }

    @Transaction
    suspend fun reorderPriority(snapshot: Task, destination: Int): Boolean {
        val task = currentPriority(snapshot) ?: return false
        val day = task.targetDate?.asciiDigits() ?: return false
        val source = task.focusSlot ?: return false
        if (destination !in 1..3 || source == destination) return false
        val other = getFocusTasksByDateNow(day).firstOrNull { it.focusSlot == destination }
        if (other != null) updateTask(other.copy(focusSlot = source))
        updateTask(task.copy(focusSlot = destination))
        return true
    }

    @Transaction
    suspend fun movePriorityToDay(snapshot: Task, day: String) {
        val task = currentPriority(snapshot) ?: return
        val occupied = getFocusTasksByDateNow(day).mapNotNull { it.focusSlot }
        val slot = (1..3).firstOrNull { it !in occupied }
        updateTask(task.copy(
            isFocus = slot != null,
            focusSlot = slot,
            targetDate = if (slot != null) day else null,
        ))
    }

    @Transaction
    suspend fun setCompleted(snapshot: Task, completed: Boolean): Boolean {
        val current = currentPriority(snapshot) ?: return false
        if (current.isCompleted == completed) return false
        val now = if (completed) Date() else null
        updateTask(current.copy(
            isCompleted = completed,
            dateCompleted = now?.time,
            completedDay = now?.let { plannerDateFormat().format(it) },
        ))
        return true
    }

    @Transaction
    suspend fun moveToInbox(snapshot: Task): Boolean {
        val task = currentPriority(snapshot) ?: return false
        updateTask(task.copy(isFocus = false, focusSlot = null, targetDate = null, isCompleted = false, dateCompleted = null, completedDay = null))
        return true
    }

    @Transaction
    suspend fun restorePriority(snapshot: Task) {
        val day = snapshot.targetDate?.asciiDigits() ?: return
        val task = findTask(snapshot.id) ?: return
        if (task.isFocus || task.isCompleted || getFocusTasksByDateNow(day).any { it.focusSlot == snapshot.focusSlot }) return
        updateTask(task.copy(
            isFocus = true, focusSlot = snapshot.focusSlot, targetDate = snapshot.targetDate,
            isCompleted = snapshot.isCompleted, dateCompleted = snapshot.dateCompleted, completedDay = snapshot.completedDay,
        ))
    }

    @Transaction
    suspend fun archiveCompleted(day: String) {
        getFocusTasksByDateNow(day).filter { it.isCompleted }.forEach {
            updateTask(it.copy(isFocus = false, focusSlot = null))
        }
    }

    @Query("UPDATE tasks SET deadline = :deadline WHERE id = :id")
    suspend fun setDeadline(id: Int, deadline: String?)

    @Insert
    suspend fun insertInboxTasks(tasks: List<Task>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: Task)

    @Update
    suspend fun updateTask(task: Task)

    @Transaction
    suspend fun deleteFromInbox(id: Int): Task? {
        val task = findTask(id) ?: return null
        if (task.isFocus || task.isCompleted) return null
        deleteTask(task)
        return task
    }

    @Delete
    suspend fun deleteTask(task: Task)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTaskById(id: Int)
}
