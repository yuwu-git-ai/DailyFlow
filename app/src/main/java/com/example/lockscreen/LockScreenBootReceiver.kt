package com.example.lockscreen

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.DailyFlowApplication
import com.example.data.model.TaskItem
import com.example.util.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Restores the lock-screen task service and recurring/deadline alarms automatically
 * after device reboot (关机重启) or in-place APK upgrade (MY_PACKAGE_REPLACED).
 */
class LockScreenBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val supported = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON"
        )
        if (action !in supported) return

        if (LockScreenPrefs.isEnabled(context)) {
            LockScreenTaskManager.syncState(context)
        }

        val app = context.applicationContext as? DailyFlowApplication ?: return
        val pendingResult: BroadcastReceiver.PendingResult? = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val now = System.currentTimeMillis()
                app.taskRepository.getAllSnapshot().forEach { task ->
                    val refreshed = TaskItem.applyDailyCrossDayRefresh(task, now)
                    val target = if (refreshed != null) {
                        app.taskRepository.update(refreshed)
                        refreshed
                    } else {
                        task
                    }
                    ReminderScheduler.scheduleOrUpdateTaskAlarms(app, target)
                }
            } catch (e: Throwable) {
                e.printStackTrace()
            } finally {
                pendingResult?.finish()
            }
        }
    }
}

