package com.example.data.repository

import com.example.data.db.TaskDao
import com.example.data.model.TaskItem
import com.example.data.model.TaskPlanEntity
import kotlinx.coroutines.flow.Flow

class TaskRepository(private val taskDao: TaskDao) {
    val allTasks: Flow<List<TaskItem>> = taskDao.getAllTasks()
    val allPlans: Flow<List<TaskPlanEntity>> = taskDao.getAllPlans()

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

    suspend fun getPlanById(id: Long): TaskPlanEntity? = taskDao.getPlanById(id)

    suspend fun getAllPlansSnapshot(): List<TaskPlanEntity> = taskDao.getAllPlansSnapshot()

    suspend fun insertPlan(plan: TaskPlanEntity): Long = taskDao.insertPlan(plan)

    suspend fun insertAllPlans(plans: List<TaskPlanEntity>) = taskDao.insertAllPlans(plans)

    suspend fun updatePlan(plan: TaskPlanEntity) = taskDao.updatePlan(plan)

    suspend fun deletePlanAndUnbindTasks(plan: TaskPlanEntity) {
        taskDao.unbindTasksFromPlan(plan.id)
        taskDao.deletePlan(plan)
    }

    suspend fun clearAllPlans() = taskDao.clearAllPlans()

    /**
     * Imports task plans and tasks in order, remapping exported plan IDs to newly inserted
     * local Room primary keys so task->plan bindings survive cross-device backup/restore.
     * Returns Pair(importedPlanCount, importedTaskCount).
     */
    suspend fun importPlansAndTasks(
        plans: List<TaskPlanEntity>,
        tasks: List<TaskItem>,
        merge: Boolean
    ): Pair<Int, Int> {
        if (!merge) {
            clearAll()
            clearAllPlans()
        }

        val existingPlans = if (merge) getAllPlansSnapshot() else emptyList()
        val planIdMap = mutableMapOf<Long, Long>()
        val titleToPlanId = existingPlans.associate { it.title.trim() to it.id }.toMutableMap()
        var importedPlansCount = 0

        for (p in plans) {
            val cleanTitle = p.title.trim()
            if (cleanTitle.isEmpty()) continue
            val existingId = titleToPlanId[cleanTitle]
            val targetId = if (existingId != null) {
                existingId
            } else {
                val newId = insertPlan(p.copy(id = 0L, title = cleanTitle))
                titleToPlanId[cleanTitle] = newId
                importedPlansCount++
                newId
            }
            if (p.id > 0L) {
                planIdMap[p.id] = targetId
            }
        }

        val remappedTasks = tasks.map { t ->
            val mappedPlanId = if (t.planId > 0L) (planIdMap[t.planId] ?: 0L) else 0L
            t.copy(id = 0L, planId = mappedPlanId)
        }

        val toInsertTasks = if (!merge) {
            remappedTasks
        } else {
            val existingKeys = getAllSnapshot()
                .map { "${it.title}|${it.createdAt}|${it.dueDate}" }
                .toHashSet()
            remappedTasks.filter { existingKeys.add("${it.title}|${it.createdAt}|${it.dueDate}") }
        }

        if (toInsertTasks.isNotEmpty()) {
            insertAll(toInsertTasks)
        }
        return Pair(importedPlansCount, toInsertTasks.size)
    }
}
