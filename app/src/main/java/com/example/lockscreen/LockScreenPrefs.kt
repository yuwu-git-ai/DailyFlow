package com.example.lockscreen

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object LockScreenPrefs {
    private const val PREFS_NAME = "daily_flow_lockscreen_prefs"
    private const val KEY_ENABLED = "lock_screen_tasks_enabled"
    private const val KEY_AUTO_POPUP = "lock_screen_auto_popup_on_screen_on"
    private const val KEY_ASSET_HIDDEN = "accounting_asset_hidden"

    private val _enabledFlow = MutableStateFlow(false)
    val enabledFlow: StateFlow<Boolean> = _enabledFlow.asStateFlow()

    private val _autoPopupFlow = MutableStateFlow(true)
    val autoPopupFlow: StateFlow<Boolean> = _autoPopupFlow.asStateFlow()

    private val _assetHiddenFlow = MutableStateFlow(false)
    val assetHiddenFlow: StateFlow<Boolean> = _assetHiddenFlow.asStateFlow()

    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    val prefs = context.applicationContext
                        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    _enabledFlow.value = prefs.getBoolean(KEY_ENABLED, false)
                    _autoPopupFlow.value = prefs.getBoolean(KEY_AUTO_POPUP, true)
                    _assetHiddenFlow.value = prefs.getBoolean(KEY_ASSET_HIDDEN, false)
                    initialized = true
                }
            }
        }
    }

    fun refresh(context: Context) {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _enabledFlow.value = prefs.getBoolean(KEY_ENABLED, false)
        _autoPopupFlow.value = prefs.getBoolean(KEY_AUTO_POPUP, true)
        _assetHiddenFlow.value = prefs.getBoolean(KEY_ASSET_HIDDEN, false)
        initialized = true
    }

    fun isEnabled(context: Context): Boolean {
        ensureInitialized(context)
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)
            .also { _enabledFlow.value = it }
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
        initialized = true
        _enabledFlow.value = enabled
    }

    fun isAutoPopupOnScreenOn(context: Context): Boolean {
        ensureInitialized(context)
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_POPUP, true)
            .also { _autoPopupFlow.value = it }
    }

    fun setAutoPopupOnScreenOn(context: Context, autoPopup: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_POPUP, autoPopup)
            .apply()
        initialized = true
        _autoPopupFlow.value = autoPopup
    }

    fun isAssetHidden(context: Context): Boolean {
        ensureInitialized(context)
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ASSET_HIDDEN, false)
            .also { _assetHiddenFlow.value = it }
    }

    fun setAssetHidden(context: Context, hidden: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ASSET_HIDDEN, hidden)
            .apply()
        initialized = true
        _assetHiddenFlow.value = hidden
    }
}
