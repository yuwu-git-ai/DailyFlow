package com.example.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.DailyFlowApplication
import com.example.MainActivity
import com.example.data.model.TaskItem
import com.example.data.model.TaskRepeatType
import com.example.ui.activity.ReminderAlertActivity
import com.example.util.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class TaskReminderReceiver : BroadcastReceiver() {
    companion object {
        const val CHANNEL_ID = "task_reminders_channel"
        const val CHANNEL_NAME = "任务到期提醒"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TASK_TITLE = "extra_task_title"
        const val EXTRA_TASK_DESC = "extra_task_desc"
        const val EXTRA_TASK_PRIORITY = "extra_task_priority"
        const val EXTRA_IS_RECURRING = "extra_is_recurring"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, 0L)
        val fallbackTitle = intent.getStringExtra(EXTRA_TASK_TITLE) ?: "您的待办任务已到期"
        val fallbackDesc = intent.getStringExtra(EXTRA_TASK_DESC) ?: ""
        val fallbackPriority = intent.getStringExtra(EXTRA_TASK_PRIORITY) ?: "MEDIUM"
        val isRecurring = intent.getBooleanExtra(EXTRA_IS_RECURRING, false)

        val app = context.applicationContext as? DailyFlowApplication
        if (app != null && taskId > 0L) {
            val pendingResult: BroadcastReceiver.PendingResult? = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val now = System.currentTimeMillis()
                    val loaded = app.taskRepository.getTaskById(taskId)
                    if (loaded != null) {
                        val refreshed = TaskItem.applyDailyCrossDayRefresh(loaded, now)
                        val effectiveTask = if (refreshed != null) {
                            app.taskRepository.update(refreshed)
                            refreshed
                        } else {
                            loaded
                        }

                        if (isRecurring &&
                            effectiveTask.repeatReminderEnabled &&
                            effectiveTask.getRepeatTypeEnum() != TaskRepeatType.NONE
                        ) {
                            // Chain the next fixed-time daily/weekly occurrence (offset +61s so same minute won't re-fire immediately)
                            ReminderScheduler.scheduleRecurringReminder(
                                context = context.applicationContext,
                                task = effectiveTask,
                                nowMillis = now + 61_000L
                            )
                        }

                        if (!effectiveTask.isCompleted) {
                            dispatchNotificationAndAlert(
                                context = context.applicationContext,
                                taskId = effectiveTask.id,
                                taskTitle = effectiveTask.title,
                                taskDesc = effectiveTask.description,
                                taskPriority = effectiveTask.priority,
                                isRecurring = isRecurring
                            )
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    pendingResult?.finish()
                }
            }
            return
        }

        dispatchNotificationAndAlert(
            context = context,
            taskId = taskId,
            taskTitle = fallbackTitle,
            taskDesc = fallbackDesc,
            taskPriority = fallbackPriority,
            isRecurring = isRecurring
        )
    }

    private fun dispatchNotificationAndAlert(
        context: Context,
        taskId: Long,
        taskTitle: String,
        taskDesc: String,
        taskPriority: String,
        isRecurring: Boolean
    ) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "每日任务和待办事项的截止时间与周期循环提醒"
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        // Full Screen Alert Activity Intent (works on Lock Screen)
        val fullScreenIntent = Intent(context, ReminderAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("TASK_ID", taskId)
            putExtra("TASK_TITLE", taskTitle)
            putExtra("TASK_DESC", taskDesc)
        }

        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            (taskId.toInt() + 1000).coerceAtLeast(1),
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TASK_ID, taskId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            taskId.toInt(),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val priorityBadge = when (taskPriority) {
            "HIGH" -> "🚨 [紧急] "
            "LOW" -> "🌱 [轻量] "
            else -> "⏰ [待办] "
        }

        val notifTitle = if (isRecurring) "🔁 周期作业/打卡提醒" else "⏰ 任务强提醒到达！"

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(notifTitle)
            .setContentText("$priorityBadge$taskTitle")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(taskId.toInt().coerceAtLeast(1), notification)

        try {
            context.startActivity(fullScreenIntent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

