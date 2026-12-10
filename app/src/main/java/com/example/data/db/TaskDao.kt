package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.TaskItem
import com.example.data.model.TaskPlanEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE isArchived = 0 ORDER BY isCompleted ASC, dueDate ASC, id DESC")
    fun getAllTasks(): Flow<List<TaskItem>>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun getTaskById(id: Long): TaskItem?

    @Query("SELECT * FROM tasks WHERE dueDate >= :startOfDay AND dueDate <= :endOfDay AND isArchived = 0 ORDER BY isCompleted ASC, dueDate ASC")
    fun getTasksForDateRange(startOfDay: Long, endOfDay: Long): Flow<List<TaskItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TaskItem): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tasks: List<TaskItem>)

    @Update
    suspend fun updateTask(task: TaskItem)

    @Delete
    suspend fun deleteTask(task: TaskItem)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTaskById(id: Long)

    @Query("SELECT * FROM tasks")
    suspend fun getAllTasksSnapshot(): List<TaskItem>

    @Query("DELETE FROM tasks")
    suspend fun clearAll()

    // Course & Long-Term Plans
    @Query("SELECT * FROM task_plans WHERE isArchived = 0 ORDER BY createdAt DESC, id DESC")
    fun getAllPlans(): Flow<List<TaskPlanEntity>>

    @Query("SELECT * FROM task_plans WHERE id = :id LIMIT 1")
    suspend fun getPlanById(id: Long): TaskPlanEntity?

    @Query("SELECT * FROM task_plans")
    suspend fun getAllPlansSnapshot(): List<TaskPlanEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlan(plan: TaskPlanEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllPlans(plans: List<TaskPlanEntity>)

    @Update
    suspend fun updatePlan(plan: TaskPlanEntity)

    @Delete
    suspend fun deletePlan(plan: TaskPlanEntity)

    @Query("UPDATE tasks SET planId = 0 WHERE planId = :planId")
    suspend fun unbindTasksFromPlan(planId: Long)

    @Query("DELETE FROM task_plans")
    suspend fun clearAllPlans()
}
