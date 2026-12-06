package com.example.lockscreen

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Restores the lock-screen task service automatically after device reboot (关机重启)
 * or in-place APK upgrade (MY_PACKAGE_REPLACED) if the user enabled the feature.
 */
class LockScreenBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val supported = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON"
        )
        if (action in supported && LockScreenPrefs.isEnabled(context)) {
            LockScreenTaskManager.syncState(context)
        }
    }
}
