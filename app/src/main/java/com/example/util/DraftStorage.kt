package com.example.util

import android.content.Context
import org.json.JSONObject

data class TaskDraft(
    val targetTaskId: Long = 0L,
    val title: String = "",
    val description: String = "",
    val priority: String = "MEDIUM",
    val categoryTag: String = "工作",
    val dueDate: Long? = null,
    val hasReminder: Boolean = false,
    val reminderTime: Long? = null,
    val showOnLockScreen: Boolean = false,
    val isWeeklyTask: Boolean = false,
    val subtasksJson: String = "[]",
    val planId: Long = 0L,
    val repeatType: String = "NONE",
    val repeatReminderEnabled: Boolean = false,
    val repeatReminderDayOfWeek: Int = 5,
    val repeatReminderHour: Int = 20,
    val repeatReminderMinute: Int = 0,
    val autoPinOnDue: Boolean = false,
    val savedAt: Long = System.currentTimeMillis()
)

data class DiaryDraft(
    val targetDiaryId: Long = 0L,
    val dateString: String = "",
    val title: String = "",
    val content: String = "",
    val mood: String = "HAPPY",
    val weather: String = "SUNNY",
    val tags: String = "日常",
    val isEncrypted: Boolean = false,
    val savedAt: Long = System.currentTimeMillis()
)

object DraftStorage {
    private const val PREFS_NAME = "daily_flow_drafts"

    private fun taskKey(targetTaskId: Long): String = "task_draft_$targetTaskId"
    private fun diaryKey(targetDiaryId: Long): String = "diary_draft_$targetDiaryId"

    fun saveTaskDraft(context: Context, draft: TaskDraft) {
        val obj = JSONObject().apply {
            put("targetTaskId", draft.targetTaskId)
            put("title", draft.title)
            put("description", draft.description)
            put("priority", draft.priority)
            put("categoryTag", draft.categoryTag)
            put("dueDate", draft.dueDate ?: JSONObject.NULL)
            put("hasReminder", draft.hasReminder)
            put("reminderTime", draft.reminderTime ?: JSONObject.NULL)
            put("showOnLockScreen", draft.showOnLockScreen)
            put("isWeeklyTask", draft.isWeeklyTask)
            put("subtasksJson", draft.subtasksJson)
            put("planId", draft.planId)
            put("repeatType", draft.repeatType)
            put("repeatReminderEnabled", draft.repeatReminderEnabled)
            put("repeatReminderDayOfWeek", draft.repeatReminderDayOfWeek)
            put("repeatReminderHour", draft.repeatReminderHour)
            put("repeatReminderMinute", draft.repeatReminderMinute)
            put("autoPinOnDue", draft.autoPinOnDue)
            put("savedAt", draft.savedAt)
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(taskKey(draft.targetTaskId), obj.toString())
            .apply()
    }

    fun loadTaskDraft(context: Context, targetTaskId: Long): TaskDraft? {
        val raw = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(taskKey(targetTaskId), null) ?: return null
        return try {
            val obj = JSONObject(raw)
            TaskDraft(
                targetTaskId = obj.optLong("targetTaskId", targetTaskId),
                title = obj.optString("title", ""),
                description = obj.optString("description", ""),
                priority = obj.optString("priority", "MEDIUM"),
                categoryTag = obj.optString("categoryTag", "工作"),
                dueDate = if (obj.isNull("dueDate")) null else obj.optLong("dueDate"),
                hasReminder = obj.optBoolean("hasReminder", false),
                reminderTime = if (obj.isNull("reminderTime")) null else obj.optLong("reminderTime"),
                showOnLockScreen = obj.optBoolean("showOnLockScreen", false),
                isWeeklyTask = obj.optBoolean("isWeeklyTask", false),
                subtasksJson = obj.optString("subtasksJson", "[]"),
                planId = obj.optLong("planId", 0L),
                repeatType = obj.optString("repeatType", if (obj.optBoolean("isWeeklyTask", false)) "WEEKLY" else "NONE"),
                repeatReminderEnabled = obj.optBoolean("repeatReminderEnabled", false),
                repeatReminderDayOfWeek = obj.optInt("repeatReminderDayOfWeek", 5).coerceIn(1, 7),
                repeatReminderHour = obj.optInt("repeatReminderHour", 20).coerceIn(0, 23),
                repeatReminderMinute = obj.optInt("repeatReminderMinute", 0).coerceIn(0, 59),
                autoPinOnDue = obj.optBoolean("autoPinOnDue", false),
                savedAt = obj.optLong("savedAt", System.currentTimeMillis())
            )
        } catch (_: Exception) {
            null
        }
    }

    fun clearTaskDraft(context: Context, targetTaskId: Long) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(taskKey(targetTaskId))
            .apply()
    }

    fun saveDiaryDraft(context: Context, draft: DiaryDraft) {
        val obj = JSONObject().apply {
            put("targetDiaryId", draft.targetDiaryId)
            put("dateString", draft.dateString)
            put("title", draft.title)
            put("content", draft.content)
            put("mood", draft.mood)
            put("weather", draft.weather)
            put("tags", draft.tags)
            put("isEncrypted", draft.isEncrypted)
            put("savedAt", draft.savedAt)
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(diaryKey(draft.targetDiaryId), obj.toString())
            .apply()
    }

    fun loadDiaryDraft(context: Context, targetDiaryId: Long): DiaryDraft? {
        val raw = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(diaryKey(targetDiaryId), null) ?: return null
        return try {
            val obj = JSONObject(raw)
            DiaryDraft(
                targetDiaryId = obj.optLong("targetDiaryId", targetDiaryId),
                dateString = obj.optString("dateString", ""),
                title = obj.optString("title", ""),
                content = obj.optString("content", ""),
                mood = obj.optString("mood", "HAPPY"),
                weather = obj.optString("weather", "SUNNY"),
                tags = obj.optString("tags", "日常"),
                isEncrypted = obj.optBoolean("isEncrypted", false),
                savedAt = obj.optLong("savedAt", System.currentTimeMillis())
            )
        } catch (_: Exception) {
            null
        }
    }

    fun clearDiaryDraft(context: Context, targetDiaryId: Long) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(diaryKey(targetDiaryId))
            .apply()
    }
}
