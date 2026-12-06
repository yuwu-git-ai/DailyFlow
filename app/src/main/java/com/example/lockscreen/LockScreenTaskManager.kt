package com.example.lockscreen

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.DailyFlowApplication
import com.example.R
import com.example.data.model.Priority
import com.example.data.model.TaskItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object LockScreenTaskManager {

    const val CHANNEL_ID = "dailyflow_lockscreen_tasks"
    const val CHANNEL_NAME = "锁屏常驻任务条"
    const val NOTIFICATION_ID = 9401

    const val POPUP_CHANNEL_ID = "dailyflow_lockscreen_popup"
    const val POPUP_CHANNEL_NAME = "锁屏亮屏任务浮窗"
    const val POPUP_NOTIFICATION_ID = 9402

    private const val REQ_OPEN_BOARD = 9401
    private const val REQ_OPEN_ADD = 9402
    private const val REQ_DISABLE = 9403
    private const val REQ_FULLSCREEN_POPUP = 9404

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "在锁屏和通知栏常驻展示待办任务，支持快速添加与关闭"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            manager?.createNotificationChannel(channel)

            val popupChannel = NotificationChannel(
                POPUP_CHANNEL_ID,
                POPUP_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "亮屏且未解锁时将待办任务浮窗展示在锁屏界面"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            manager?.createNotificationChannel(popupChannel)
        }
    }

    fun isDeviceLocked(context: Context): Boolean {
        return try {
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.isKeyguardLocked == true
        } catch (_: Throwable) {
            false
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                val manager = context.getSystemService(NotificationManager::class.java)
                manager?.canUseFullScreenIntent() ?: true
            } catch (_: Throwable) {
                true
            }
        } else {
            true
        }
    }

    fun openFullScreenIntentSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Throwable) {
            openAppSettings(context)
        }
    }

    fun openAppSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Throwable) {
        }
    }

    fun buildNotification(context: Context, pendingTasks: List<TaskItem>): Notification {
        ensureChannel(context)

        val openBoardIntent = Intent(context, LockScreenTaskActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openBoardPendingIntent = PendingIntent.getActivity(
            context,
            REQ_OPEN_BOARD,
            openBoardIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val addTaskIntent = Intent(context, LockScreenTaskActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(LockScreenTaskActivity.EXTRA_OPEN_ADD_INPUT, true)
        }
        val addTaskPendingIntent = PendingIntent.getActivity(
            context,
            REQ_OPEN_ADD,
            addTaskIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val disableIntent = Intent(context, LockScreenActionReceiver::class.java).apply {
            action = LockScreenActionReceiver.ACTION_DISABLE_LOCK_SCREEN
        }
        val disablePendingIntent = PendingIntent.getBroadcast(
            context,
            REQ_DISABLE,
            disableIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (pendingTasks.isEmpty()) {
            "锁屏任务已开启 · 暂无浮窗待办"
        } else {
            "锁屏待办 (${pendingTasks.size} 项未完成)"
        }

        val summaryLine = if (pendingTasks.isEmpty()) {
            "在任务中勾选「锁屏浮窗」或点「+ 加任务」新增"
        } else {
            pendingTasks.first().title
        }

        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle(title)
        if (pendingTasks.isEmpty()) {
            inboxStyle.addLine("暂无勾选展示的锁屏任务，点击可快速添加")
        } else {
            pendingTasks.take(4).forEach { task ->
                val prefix = if (task.priority == Priority.HIGH.name) "[紧急] " else "• "
                inboxStyle.addLine("$prefix${task.title}")
            }
            if (pendingTasks.size > 4) {
                inboxStyle.setSummaryText("还有 ${pendingTasks.size - 4} 项任务，点击展开浮窗")
            }
        }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(summaryLine)
            .setStyle(inboxStyle)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(openBoardPendingIntent)
            .addAction(0, "展开浮窗", openBoardPendingIntent)
            .addAction(0, "+ 加任务", addTaskPendingIntent)
            .addAction(0, "关闭", disablePendingIntent)
            .build()
    }

    fun needsAnyLockScreenPermission(context: Context): Boolean {
        return !hasNotificationPermission(context) || !canUseFullScreenIntent(context)
    }

    /**
     * Triggers the pre-unlock floating task board via:
     * 1) Direct Activity launch with BAL opt-in options (for OEMs with background-popup / lockscreen display permission)
     * 2) High-priority FullScreenIntent notification (when FullScreenIntent & notification permissions are granted)
     * 3) High-priority public lockscreen notification card fallback if only notification permission is granted.
     */
    fun triggerScreenOnBoard(context: Context, pendingTasks: List<TaskItem>) {
        if (!LockScreenPrefs.isEnabled(context) || !LockScreenPrefs.isAutoPopupOnScreenOn(context)) {
            return
        }
        ensureChannel(context)

        val boardIntent = Intent(context, LockScreenTaskActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION
            )
        }

        val balOptionsBundle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            android.app.ActivityOptions.makeBasic().apply {
                pendingIntentBackgroundActivityStartMode =
                    android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            }.toBundle()
        } else {
            null
        }

        try {
            if (balOptionsBundle != null) {
                context.startActivity(boardIntent, balOptionsBundle)
            } else {
                context.startActivity(boardIntent)
            }
        } catch (_: Throwable) {
        }

        if (hasNotificationPermission(context)) {
            try {
                val fullScreenPendingIntent = PendingIntent.getActivity(
                    context,
                    REQ_FULLSCREEN_POPUP,
                    boardIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    balOptionsBundle
                )
                val popupTitle = if (pendingTasks.isEmpty()) {
                    "锁屏待办浮窗 · 点击查看或加任务"
                } else {
                    "当前有 ${pendingTasks.size} 项待办任务"
                }
                val builder = NotificationCompat.Builder(context, POPUP_CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(popupTitle)
                    .setContentText(pendingTasks.firstOrNull()?.title ?: "点击展开锁屏任务卡片")
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setAutoCancel(true)
                    .setSilent(true)
                    .setTimeoutAfter(15_000L)
                    .setContentIntent(fullScreenPendingIntent)

                if (canUseFullScreenIntent(context)) {
                    builder.setFullScreenIntent(fullScreenPendingIntent, true)
                }

                val manager = context.getSystemService(NotificationManager::class.java)
                manager?.cancel(POPUP_NOTIFICATION_ID)
                manager?.notify(POPUP_NOTIFICATION_ID, builder.build())
            } catch (_: Throwable) {
            }
        }
    }

    fun dismissPopupNotification(context: Context) {
        try {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.cancel(POPUP_NOTIFICATION_ID)
        } catch (_: Throwable) {
        }
    }

    fun syncState(context: Context) {
        val appContext = context.applicationContext
        if (!LockScreenPrefs.isEnabled(appContext)) {
            stopAll(appContext)
            return
        }

        ensureChannel(appContext)
        try {
            val serviceIntent = Intent(appContext, LockScreenTaskService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(appContext, serviceIntent)
            } else {
                appContext.startService(serviceIntent)
            }
        } catch (_: Throwable) {
            refreshNotificationAsync(appContext)
        }
    }

    fun refreshNotificationAsync(context: Context) {
        val appContext = context.applicationContext
        if (!LockScreenPrefs.isEnabled(appContext)) {
            stopAll(appContext)
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = appContext as? DailyFlowApplication
                val pending = app?.taskRepository?.getAllSnapshot()
                    ?.filter { !it.isCompleted && it.showOnLockScreen }
                    .orEmpty()
                postNotification(appContext, pending)
            } catch (_: Throwable) {
            }
        }
    }

    fun postNotification(context: Context, pendingTasks: List<TaskItem>) {
        if (!LockScreenPrefs.isEnabled(context)) return
        if (!hasNotificationPermission(context)) return
        try {
            val notification = buildNotification(context, pendingTasks)
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.notify(NOTIFICATION_ID, notification)
        } catch (_: Throwable) {
        }
    }

    fun stopAll(context: Context) {
        val appContext = context.applicationContext
        try {
            appContext.stopService(Intent(appContext, LockScreenTaskService::class.java))
        } catch (_: Throwable) {
        }
        try {
            val manager = appContext.getSystemService(NotificationManager::class.java)
            manager?.cancel(NOTIFICATION_ID)
            manager?.cancel(POPUP_NOTIFICATION_ID)
        } catch (_: Throwable) {
        }
    }
}
