package com.example.lockscreen

import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.DailyFlowApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class LockScreenTaskService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var lastScreenOnTriggerElapsed = 0L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> handleScreenOn()
                Intent.ACTION_USER_PRESENT -> LockScreenTaskManager.dismissPopupNotification(context)
            }
        }
    }

    private var receiverRegistered = false

    override fun onCreate() {
        super.onCreate()
        registerScreenReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!LockScreenPrefs.isEnabled(this)) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        LockScreenTaskManager.ensureChannel(this)
        val initialNotification = LockScreenTaskManager.buildNotification(this, emptyList())
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    LockScreenTaskManager.NOTIFICATION_ID,
                    initialNotification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(LockScreenTaskManager.NOTIFICATION_ID, initialNotification)
            }
        } catch (_: Throwable) {
            stopSelf()
            return START_NOT_STICKY
        }

        // Refresh notification content with actual pending lock-screen tasks from DB
        serviceScope.launch {
            try {
                val app = application as? DailyFlowApplication ?: return@launch
                val pending = app.taskRepository.getAllSnapshot()
                    .filter { !it.isCompleted && it.showOnLockScreen }
                val updated = LockScreenTaskManager.buildNotification(this@LockScreenTaskService, pending)
                if (LockScreenTaskManager.hasNotificationPermission(this@LockScreenTaskService)) {
                    val manager = getSystemService(NotificationManager::class.java)
                    manager?.notify(LockScreenTaskManager.NOTIFICATION_ID, updated)
                }
            } catch (_: Throwable) {
            }
        }

        return START_STICKY
    }

    private fun handleScreenOn() {
        if (!LockScreenPrefs.isEnabled(this) || !LockScreenPrefs.isAutoPopupOnScreenOn(this)) {
            return
        }
        // Only pop up before the user unlocks the phone, never interrupting unlocked usage
        if (!LockScreenTaskManager.isDeviceLocked(this)) {
            return
        }
        val nowElapsed = SystemClock.elapsedRealtime()
        if (nowElapsed - lastScreenOnTriggerElapsed < 800L) {
            return
        }
        lastScreenOnTriggerElapsed = nowElapsed

        serviceScope.launch {
            try {
                val app = application as? DailyFlowApplication ?: return@launch
                val pending = app.taskRepository.getAllSnapshot()
                    .filter { !it.isCompleted && it.showOnLockScreen }
                LockScreenTaskManager.triggerScreenOnBoard(this@LockScreenTaskService, pending)
            } catch (_: Throwable) {
            }
        }
    }

    private fun registerScreenReceiver() {
        if (receiverRegistered) return
        try {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            ContextCompat.registerReceiver(
                this,
                screenReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            receiverRegistered = true
        } catch (_: Throwable) {
        }
    }

    private fun stopForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Throwable) {
        }
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            try {
                unregisterReceiver(screenReceiver)
            } catch (_: Throwable) {
            }
            receiverRegistered = false
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
