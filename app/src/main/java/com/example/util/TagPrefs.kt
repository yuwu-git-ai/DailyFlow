package com.example.util

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

object TagPrefs {
    private const val PREFS_NAME = "daily_flow_custom_tags"
    private const val KEY_CUSTOM_TAGS = "custom_tags_json"

    private val _customTagsFlow = MutableStateFlow<List<String>>(emptyList())
    val customTagsFlow: StateFlow<List<String>> = _customTagsFlow.asStateFlow()

    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    _customTagsFlow.value = readTagsFromPrefs(context)
                    initialized = true
                }
            }
        }
    }

    fun getCustomTags(context: Context): List<String> {
        ensureInitialized(context)
        return _customTagsFlow.value
    }

    fun addCustomTag(context: Context, rawTag: String) {
        val clean = rawTag.trim()
        if (clean.isEmpty()) return
        synchronized(this) {
            val current = readTagsFromPrefs(context).toMutableList()
            if (current.none { it.equals(clean, ignoreCase = false) }) {
                current.add(clean)
                writeTagsToPrefs(context, current)
            } else {
                _customTagsFlow.value = current
            }
            initialized = true
        }
    }

    fun addAllCustomTags(context: Context, tags: List<String>) {
        if (tags.isEmpty()) return
        synchronized(this) {
            val current = readTagsFromPrefs(context).toMutableList()
            var changed = false
            tags.forEach { raw ->
                val clean = raw.trim()
                if (clean.isNotEmpty() && !current.contains(clean)) {
                    current.add(clean)
                    changed = true
                }
            }
            if (changed) {
                writeTagsToPrefs(context, current)
            } else {
                _customTagsFlow.value = current
            }
            initialized = true
        }
    }

    fun removeCustomTag(context: Context, tag: String) {
        synchronized(this) {
            val current = readTagsFromPrefs(context).filterNot { it == tag }
            writeTagsToPrefs(context, current)
            initialized = true
        }
    }

    private fun readTagsFromPrefs(context: Context): List<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_CUSTOM_TAGS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val item = arr.optString(i, "").trim()
                if (item.isNotEmpty() && !list.contains(item)) {
                    list.add(item)
                }
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeTagsToPrefs(context: Context, tags: List<String>) {
        val arr = JSONArray().apply { tags.forEach { put(it) } }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_TAGS, arr.toString())
            .apply()
        _customTagsFlow.value = tags
    }
}
