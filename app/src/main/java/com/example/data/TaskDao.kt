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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: Task)

    @Update
    suspend fun updateTask(task: Task)

    @Delete
    suspend fun deleteTask(task: Task)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTaskById(id: Int)
}
