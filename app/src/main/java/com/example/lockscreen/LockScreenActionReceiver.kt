package com.example.lockscreen

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class LockScreenActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_DISABLE_LOCK_SCREEN = "com.example.lockscreen.ACTION_DISABLE_LOCK_SCREEN"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ACTION_DISABLE_LOCK_SCREEN -> {
                LockScreenPrefs.setEnabled(context, false)
                LockScreenTaskManager.stopAll(context)
            }
        }
    }
}
