package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class Priority(val label: String, val level: Int) {
    HIGH("高优先级", 3),
    MEDIUM("中优先级", 2),
    LOW("低优先级", 1)
}

@Entity(tableName = "tasks")
data class TaskItem(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val description: String = "",
    val dueDate: Long? = null,           // epoch millis for deadline
    val isCompleted: Boolean = false,
    val completedAt: Long? = null,
    val hasReminder: Boolean = false,
    val reminderTime: Long? = null,      // epoch millis for alarm
    val priority: String = Priority.MEDIUM.name,
    val categoryTag: String = "工作",
    val createdAt: Long = System.currentTimeMillis(),
    val isArchived: Boolean = false,
    val showOnLockScreen: Boolean = false
) {
    fun getPriorityEnum(): Priority {
        return try {
            Priority.valueOf(priority)
        } catch (e: Exception) {
            Priority.MEDIUM
        }
    }
}
