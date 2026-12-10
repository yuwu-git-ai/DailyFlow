package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class Priority(val label: String, val level: Int) {
    HIGH("高优先级", 3),
    MEDIUM("中优先级", 2),
    LOW("低优先级", 1)
}

enum class TaskRepeatType(val label: String) {
    NONE("一次性"),
    DAILY("每天打卡"),
    WEEKLY("每周循环")
}

data class TaskSubtask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val isCompleted: Boolean = false
)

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
    val showOnLockScreen: Boolean = false,
    val isWeeklyTask: Boolean = false,
    val cycleNumber: Int = 1,
    val subtasksJson: String = "[]",
    val planId: Long = 0L,
    val repeatType: String = TaskRepeatType.NONE.name,
    val streakCount: Int = 0,
    val lastCompletedCycleKey: String = "",
    val repeatReminderEnabled: Boolean = false,
    val repeatReminderDayOfWeek: Int = 5, // 1=周一 .. 7=周日
    val repeatReminderHour: Int = 20,
    val repeatReminderMinute: Int = 0,
    val autoPinOnDue: Boolean = false
) {
    fun getPriorityEnum(): Priority {
        return try {
            Priority.valueOf(priority)
        } catch (e: Exception) {
            Priority.MEDIUM
        }
    }

    fun getRepeatTypeEnum(): TaskRepeatType {
        return try {
            TaskRepeatType.valueOf(repeatType)
        } catch (_: Exception) {
            if (isWeeklyTask) TaskRepeatType.WEEKLY else TaskRepeatType.NONE
        }
    }

    fun isDueSoonOrOverdue(
        nowMillis: Long = System.currentTimeMillis(),
        windowHours: Long = 72L
    ): Boolean {
        val due = dueDate ?: return false
        if (isCompleted) return false
        return (due - nowMillis) <= windowHours * 3600_000L
    }

    fun isOverdue(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val due = dueDate ?: return false
        return !isCompleted && due < nowMillis
    }

    fun shouldDisplayOnLockScreen(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (isCompleted) return false
        return showOnLockScreen || (autoPinOnDue && isDueSoonOrOverdue(nowMillis))
    }

    fun formatDueCountdown(nowMillis: Long = System.currentTimeMillis()): String? {
        val due = dueDate ?: return null
        if (isCompleted) return null
        val diff = due - nowMillis
        return when {
            diff < 0L -> "已逾期"
            diff < 3600_000L -> "不足1小时"
            diff < 24L * 3600_000L -> "剩${diff / 3600_000L}小时"
            diff <= 72L * 3600_000L -> {
                val days = ((diff + 24L * 3600_000L - 1L) / (24L * 3600_000L)).coerceIn(1L, 3L)
                "剩${days}天"
            }
            else -> null
        }
    }

    fun formatRepeatReminderText(): String {
        if (!repeatReminderEnabled) return ""
        val type = getRepeatTypeEnum()
        if (type == TaskRepeatType.NONE) return ""
        val hh = repeatReminderHour.coerceIn(0, 23)
        val mm = repeatReminderMinute.coerceIn(0, 59)
        val timeStr = String.format(Locale.US, "%02d:%02d", hh, mm)
        return when (type) {
            TaskRepeatType.DAILY -> "每天 $timeStr"
            TaskRepeatType.WEEKLY -> "每${weekdayLabel(repeatReminderDayOfWeek)} $timeStr"
            TaskRepeatType.NONE -> ""
        }
    }

    fun getSubtasks(): List<TaskSubtask> = decodeSubtasksJson(subtasksJson)

    fun withSubtasks(subtasks: List<TaskSubtask>): TaskItem =
        copy(subtasksJson = encodeSubtasksJson(subtasks))

    fun resetSubtasksJsonForNewCycle(): String {
        val list = getSubtasks()
        if (list.isEmpty()) return "[]"
        return encodeSubtasksJson(list.map { it.copy(isCompleted = false) })
    }

    companion object {
        fun weekdayLabel(dayOfWeek: Int): String = when (dayOfWeek) {
            1 -> "周一"
            2 -> "周二"
            3 -> "周三"
            4 -> "周四"
            5 -> "周五"
            6 -> "周六"
            7 -> "周日"
            else -> "周五"
        }

        fun dayOfWeekToCalendar(dayOfWeek: Int): Int = when (dayOfWeek) {
            1 -> Calendar.MONDAY
            2 -> Calendar.TUESDAY
            3 -> Calendar.WEDNESDAY
            4 -> Calendar.THURSDAY
            5 -> Calendar.FRIDAY
            6 -> Calendar.SATURDAY
            7 -> Calendar.SUNDAY
            else -> Calendar.FRIDAY
        }

        fun todayDateKey(nowMillis: Long = System.currentTimeMillis()): String {
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))
        }

        fun yesterdayDateKey(nowMillis: Long = System.currentTimeMillis()): String {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, -1)
            }
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
        }

        fun weekCycleKey(nowMillis: Long = System.currentTimeMillis()): String {
            val cal = Calendar.getInstance().apply {
                firstDayOfWeek = Calendar.MONDAY
                minimalDaysInFirstWeek = 4
                timeInMillis = nowMillis
            }
            val week = cal.get(Calendar.WEEK_OF_YEAR)
            val year = cal.get(Calendar.YEAR)
            val month = cal.get(Calendar.MONTH)
            val isoYear = when {
                month == Calendar.DECEMBER && week == 1 -> year + 1
                month == Calendar.JANUARY && week >= 52 -> year - 1
                else -> year
            }
            return String.format(Locale.US, "%04d-W%02d", isoYear, week)
        }

        fun previousWeekCycleKey(nowMillis: Long = System.currentTimeMillis()): String {
            return weekCycleKey(nowMillis - 7L * 24L * 3600_000L)
        }

        /**
         * Checks whether a DAILY recurring task crossed midnight into a new day (or missed a day),
         * returning an updated TaskItem to persist, or null if no change is needed.
         */
        fun applyDailyCrossDayRefresh(
            task: TaskItem,
            nowMillis: Long = System.currentTimeMillis()
        ): TaskItem? {
            if (task.getRepeatTypeEnum() != TaskRepeatType.DAILY) return null
            val today = todayDateKey(nowMillis)
            val yesterday = yesterdayDateKey(nowMillis)

            if (task.isCompleted) {
                val lastKey = task.lastCompletedCycleKey.ifBlank {
                    task.completedAt?.let { todayDateKey(it) }.orEmpty()
                }
                if (lastKey.isNotBlank() && lastKey != today) {
                    val keptStreak = if (lastKey == yesterday) task.streakCount.coerceAtLeast(1) else 0
                    return task.copy(
                        isCompleted = false,
                        completedAt = null,
                        streakCount = keptStreak,
                        lastCompletedCycleKey = if (keptStreak > 0) yesterday else "",
                        subtasksJson = task.resetSubtasksJsonForNewCycle()
                    )
                }
            } else if (task.streakCount > 0 &&
                task.lastCompletedCycleKey.isNotBlank() &&
                task.lastCompletedCycleKey != today &&
                task.lastCompletedCycleKey != yesterday
            ) {
                return task.copy(streakCount = 0, lastCompletedCycleKey = "")
            }
            return null
        }

        /**
         * Computes updated completion state, streak count, and cycle key when toggling completion.
         */
        fun toggleCompletionWithStreak(
            task: TaskItem,
            nowMillis: Long = System.currentTimeMillis()
        ): TaskItem {
            val markingDone = !task.isCompleted
            val type = task.getRepeatTypeEnum()
            if (type == TaskRepeatType.NONE) {
                return task.copy(
                    isCompleted = markingDone,
                    completedAt = if (markingDone) nowMillis else null
                )
            }

            if (type == TaskRepeatType.DAILY) {
                val today = todayDateKey(nowMillis)
                val yesterday = yesterdayDateKey(nowMillis)
                return if (markingDone) {
                    val nextStreak = when (task.lastCompletedCycleKey) {
                        today -> task.streakCount.coerceAtLeast(1)
                        yesterday -> task.streakCount + 1
                        else -> 1
                    }
                    task.copy(
                        isCompleted = true,
                        completedAt = nowMillis,
                        streakCount = nextStreak,
                        lastCompletedCycleKey = today
                    )
                } else {
                    val revertedStreak = if (task.lastCompletedCycleKey == today) {
                        (task.streakCount - 1).coerceAtLeast(0)
                    } else {
                        task.streakCount
                    }
                    val revertedKey = if (revertedStreak > 0) yesterday else ""
                    task.copy(
                        isCompleted = false,
                        completedAt = null,
                        streakCount = revertedStreak,
                        lastCompletedCycleKey = revertedKey
                    )
                }
            }

            // WEEKLY
            val curWeek = weekCycleKey(nowMillis)
            val prevWeek = previousWeekCycleKey(nowMillis)
            return if (markingDone) {
                val nextStreak = when (task.lastCompletedCycleKey) {
                    curWeek -> task.streakCount.coerceAtLeast(1)
                    prevWeek -> task.streakCount + 1
                    else -> 1
                }
                task.copy(
                    isCompleted = true,
                    completedAt = nowMillis,
                    streakCount = nextStreak,
                    lastCompletedCycleKey = curWeek
                )
            } else {
                val revertedStreak = if (task.lastCompletedCycleKey == curWeek) {
                    (task.streakCount - 1).coerceAtLeast(0)
                } else {
                    task.streakCount
                }
                val revertedKey = if (revertedStreak > 0) prevWeek else ""
                task.copy(
                    isCompleted = false,
                    completedAt = null,
                    streakCount = revertedStreak,
                    lastCompletedCycleKey = revertedKey
                )
            }
        }

        fun decodeSubtasksJson(raw: String): List<TaskSubtask> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed == "[]") return emptyList()
            return try {
                val arr = JSONArray(trimmed)
                val result = mutableListOf<TaskSubtask>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title", "").trim()
                    if (title.isEmpty()) continue
                    val id = obj.optString("id", "").trim().ifEmpty { "sub_$i" }
                    val completed = obj.optBoolean("isCompleted", false)
                    result.add(TaskSubtask(id = id, title = title, isCompleted = completed))
                }
                result
            } catch (_: Exception) {
                emptyList()
            }
        }

        fun encodeSubtasksJson(subtasks: List<TaskSubtask>): String {
            if (subtasks.isEmpty()) return "[]"
            val arr = JSONArray()
            subtasks.forEach { st ->
                val cleanTitle = st.title.trim()
                if (cleanTitle.isNotEmpty()) {
                    arr.put(
                        JSONObject().apply {
                            put("id", st.id.ifBlank { UUID.randomUUID().toString() })
                            put("title", cleanTitle)
                            put("isCompleted", st.isCompleted)
                        }
                    )
                }
            }
            return arr.toString()
        }
    }
}
