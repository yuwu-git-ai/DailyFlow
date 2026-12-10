package com.example.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.model.TaskItem
import com.example.data.model.TaskRepeatType
import com.example.receiver.TaskReminderReceiver
import java.util.Calendar

object ReminderScheduler {

    private const val RECURRING_REQUEST_OFFSET = 50000

    fun computeNextRecurringTriggerMillis(
        task: TaskItem,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        if (!task.repeatReminderEnabled) return null
        val type = task.getRepeatTypeEnum()
        if (type == TaskRepeatType.NONE) return null

        val hh = task.repeatReminderHour.coerceIn(0, 23)
        val mm = task.repeatReminderMinute.coerceIn(0, 59)
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            set(Calendar.HOUR_OF_DAY, hh)
            set(Calendar.MINUTE, mm)
        }

        return when (type) {
            TaskRepeatType.DAILY -> {
                if (cal.timeInMillis <= nowMillis) {
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                }
                cal.timeInMillis
            }
            TaskRepeatType.WEEKLY -> {
                val targetDay = TaskItem.dayOfWeekToCalendar(task.repeatReminderDayOfWeek)
                cal.set(Calendar.DAY_OF_WEEK, targetDay)
                if (cal.timeInMillis <= nowMillis) {
                    cal.add(Calendar.WEEK_OF_YEAR, 1)
                }
                cal.timeInMillis
            }
            TaskRepeatType.NONE -> null
        }
    }

    fun scheduleOrUpdateTaskAlarms(context: Context, task: TaskItem) {
        if (task.id <= 0L) return
        if (task.hasReminder && !task.isCompleted && (task.reminderTime ?: task.dueDate) != null) {
            scheduleTaskReminder(context, task)
        } else {
            cancelOneTimeReminder(context, task.id)
        }

        if (task.repeatReminderEnabled && task.getRepeatTypeEnum() != TaskRepeatType.NONE) {
            scheduleRecurringReminder(context, task)
        } else {
            cancelRecurringReminder(context, task.id)
        }
    }

    fun scheduleTaskReminder(context: Context, task: TaskItem) {
        val reminderTime = task.reminderTime ?: task.dueDate ?: return
        if (reminderTime <= System.currentTimeMillis() || task.isCompleted) {
            return
        }
        scheduleExactOrInexact(
            context = context,
            requestCode = task.id.toInt(),
            triggerMillis = reminderTime,
            task = task,
            isRecurring = false
        )
    }

    fun scheduleRecurringReminder(
        context: Context,
        task: TaskItem,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val triggerMillis = computeNextRecurringTriggerMillis(task, nowMillis) ?: return
        scheduleExactOrInexact(
            context = context,
            requestCode = task.id.toInt() + RECURRING_REQUEST_OFFSET,
            triggerMillis = triggerMillis,
            task = task,
            isRecurring = true
        )
    }

    private fun scheduleExactOrInexact(
        context: Context,
        requestCode: Int,
        triggerMillis: Long,
        task: TaskItem,
        isRecurring: Boolean
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            action = "com.example.dailytaskjournal.ACTION_REMINDER"
            putExtra(TaskReminderReceiver.EXTRA_TASK_ID, task.id)
            putExtra(TaskReminderReceiver.EXTRA_TASK_TITLE, task.title)
            putExtra(TaskReminderReceiver.EXTRA_TASK_DESC, task.description)
            putExtra(TaskReminderReceiver.EXTRA_TASK_PRIORITY, task.priority)
            putExtra(TaskReminderReceiver.EXTRA_IS_RECURRING, isRecurring)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerMillis,
                        pendingIntent
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerMillis,
                        pendingIntent
                    )
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerMillis,
                    pendingIntent
                )
            } else {
                alarmManager.set(
                    AlarmManager.RTC_WAKEUP,
                    triggerMillis,
                    pendingIntent
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun cancelTaskReminder(context: Context, taskId: Long) {
        cancelOneTimeReminder(context, taskId)
        cancelRecurringReminder(context, taskId)
    }

    private fun cancelOneTimeReminder(context: Context, taskId: Long) {
        cancelByRequestCode(context, taskId.toInt())
    }

    private fun cancelRecurringReminder(context: Context, taskId: Long) {
        cancelByRequestCode(context, taskId.toInt() + RECURRING_REQUEST_OFFSET)
    }

    private fun cancelByRequestCode(context: Context, requestCode: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            action = "com.example.dailytaskjournal.ACTION_REMINDER"
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }
}

