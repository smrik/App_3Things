package com.example.data

import kotlinx.coroutines.flow.Flow

class TaskRepository(private val taskDao: TaskDao) {
    val allTasks: Flow<List<Task>> = taskDao.getAllTasks()
    val focusTasks: Flow<List<Task>> = taskDao.getFocusTasks()
    val backlogTasks: Flow<List<Task>> = taskDao.getBacklogTasks()
    val completedTasks: Flow<List<Task>> = taskDao.getCompletedTasks()

    fun getFocusTasksByDate(date: String): Flow<List<Task>> = taskDao.getFocusTasksByDate(date)
    suspend fun getFocusTasksByDateNow(date: String): List<Task> = taskDao.getFocusTasksByDateNow(date)

    suspend fun promoteFromInbox(id: Int, date: String, slot: Int?) = taskDao.promoteFromInbox(id, date, slot)

    suspend fun insertPriorityOrQueue(priority: Task) = taskDao.insertPriorityOrQueue(priority)

    suspend fun insert(task: Task) = taskDao.insertTask(task)
    suspend fun update(task: Task) = taskDao.updateTask(task)
    suspend fun delete(task: Task) = taskDao.deleteTask(task)
    suspend fun deleteById(id: Int) = taskDao.deleteTaskById(id)
}
