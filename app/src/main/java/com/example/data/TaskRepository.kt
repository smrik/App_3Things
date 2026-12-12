package com.example.data

import kotlinx.coroutines.flow.Flow

class TaskRepository(private val taskDao: TaskDao) {
    val allTasks: Flow<List<Task>> = taskDao.getAllTasks()
    val focusTasks: Flow<List<Task>> = taskDao.getFocusTasks()
    val backlogTasks: Flow<List<Task>> = taskDao.getBacklogTasks()
    val completedTasks: Flow<List<Task>> = taskDao.getCompletedTasks()

    fun getFocusTasksByDate(date: String): Flow<List<Task>> = taskDao.getFocusTasksByDate(date)
    suspend fun getFocusTasksByDateNow(date: String): List<Task> = taskDao.getFocusTasksByDateNow(date)

    suspend fun recoverMissedPriorities(today: String) = taskDao.recoverMissedPriorities(today)

    suspend fun saveSteps(task: Task, steps: String) = taskDao.saveSteps(task, steps)
    suspend fun toggleSubtask(task: Task, index: Int) = taskDao.toggleSubtask(task, index)

    suspend fun promoteFromInbox(id: Int, date: String, slot: Int?) = taskDao.promoteFromInbox(id, date, slot)

    suspend fun applyPlan(day: String, tasks: List<Task>): Boolean = taskDao.applyPlan(day, tasks)

    suspend fun replaceFromInbox(id: Int, occupant: Task) = taskDao.replaceFromInbox(id, occupant)

    suspend fun insertPriorityOrQueue(priority: Task) = taskDao.insertPriorityOrQueue(priority)

    suspend fun setDeadline(id: Int, deadline: String?) = taskDao.setDeadline(id, deadline)
    suspend fun insertInboxTasks(tasks: List<Task>) = taskDao.insertInboxTasks(tasks)

    suspend fun insert(task: Task) = taskDao.insertTask(task)
    suspend fun reorderPriority(task: Task, slot: Int) = taskDao.reorderPriority(task, slot)
    suspend fun movePriorityToDay(task: Task, day: String) = taskDao.movePriorityToDay(task, day)
    suspend fun setCompleted(task: Task, completed: Boolean) = taskDao.setCompleted(task, completed)
    suspend fun moveToInbox(task: Task) = taskDao.moveToInbox(task)
    suspend fun restorePriority(task: Task) = taskDao.restorePriority(task)
    suspend fun archiveCompleted(day: String) = taskDao.archiveCompleted(day)
    suspend fun deleteFromInbox(id: Int) = taskDao.deleteFromInbox(id)
    suspend fun deleteById(id: Int) = taskDao.deleteTaskById(id)
}
