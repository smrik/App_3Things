package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY dateCreated DESC")
    fun getAllTasks(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE isFocus = 1 AND targetDate = :date")
    fun getFocusTasksByDate(date: String): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE isFocus = 1 AND targetDate = :date")
    suspend fun getFocusTasksByDateNow(date: String): List<Task>

    @Query("SELECT * FROM tasks WHERE isFocus = 1")
    fun getFocusTasks(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE isFocus = 0 AND isCompleted = 0 ORDER BY dateCreated DESC")
    fun getBacklogTasks(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE dateCompleted IS NOT NULL")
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
    suspend fun insertPriorityOrQueue(priority: Task): Boolean {
        val date = requireNotNull(priority.targetDate)
        val available = getFocusTasksByDateNow(date).none { it.focusSlot == priority.focusSlot }
        insertTask(if (available) priority else priority.copy(isFocus = false, focusSlot = null, targetDate = null))
        return available
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: Task)

    @Update
    suspend fun updateTask(task: Task)

    @Delete
    suspend fun deleteTask(task: Task)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTaskById(id: Int)
}
