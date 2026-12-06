package com.example.data.repository

import com.example.data.db.TaskDao
import com.example.data.model.TaskItem
import kotlinx.coroutines.flow.Flow

class TaskRepository(private val taskDao: TaskDao) {
    val allTasks: Flow<List<TaskItem>> = taskDao.getAllTasks()

    fun getTasksForDateRange(startOfDay: Long, endOfDay: Long): Flow<List<TaskItem>> {
        return taskDao.getTasksForDateRange(startOfDay, endOfDay)
    }

    suspend fun getTaskById(id: Long): TaskItem? = taskDao.getTaskById(id)

    suspend fun insert(task: TaskItem): Long = taskDao.insertTask(task)

    suspend fun insertAll(tasks: List<TaskItem>) = taskDao.insertAll(tasks)

    suspend fun update(task: TaskItem) = taskDao.updateTask(task)

    suspend fun delete(task: TaskItem) = taskDao.deleteTask(task)

    suspend fun deleteById(id: Long) = taskDao.deleteTaskById(id)

    suspend fun getAllSnapshot(): List<TaskItem> = taskDao.getAllTasksSnapshot()

    suspend fun clearAll() = taskDao.clearAll()
}
