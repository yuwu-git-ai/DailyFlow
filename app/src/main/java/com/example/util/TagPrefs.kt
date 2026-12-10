package com.example.util

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

object TagPrefs {
    private const val PREFS_NAME = "daily_flow_custom_tags"
    private const val KEY_CUSTOM_TAGS = "custom_tags_json"
    private const val KEY_DELETED_TAGS = "deleted_tags_json"

    val BUILTIN_TASK_TAGS = listOf(
        "工作", "学习", "高数", "英语", "专业课", "物理", "政治", "编程", "生活", "健康", "随笔", "财务"
    )
    val BUILTIN_DIARY_TAGS = listOf("日常", "思考", "工作", "生活", "感悟", "旅行", "读书")
    val ALL_BUILTIN_TAGS: Set<String> = (BUILTIN_TASK_TAGS + BUILTIN_DIARY_TAGS).toSet()

    private val _customTagsFlow = MutableStateFlow<List<String>>(emptyList())
    val customTagsFlow: StateFlow<List<String>> = _customTagsFlow.asStateFlow()

    private val _deletedTagsFlow = MutableStateFlow<Set<String>>(emptySet())
    val deletedTagsFlow: StateFlow<Set<String>> = _deletedTagsFlow.asStateFlow()

    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    _customTagsFlow.value = readTagsFromPrefs(context, KEY_CUSTOM_TAGS)
                    _deletedTagsFlow.value = readTagsFromPrefs(context, KEY_DELETED_TAGS).toSet()
                    initialized = true
                }
            }
        }
    }

    fun isBuiltInTag(tag: String): Boolean = ALL_BUILTIN_TAGS.contains(tag.trim())

    fun getCustomTags(context: Context): List<String> {
        ensureInitialized(context)
        return _customTagsFlow.value
    }

    fun getDeletedTags(context: Context): Set<String> {
        ensureInitialized(context)
        return _deletedTagsFlow.value
    }

    fun addCustomTag(context: Context, rawTag: String) {
        val clean = rawTag.trim()
        if (clean.isEmpty()) return
        synchronized(this) {
            val deleted = readTagsFromPrefs(context, KEY_DELETED_TAGS).toMutableList()
            if (deleted.removeAll { it == clean }) {
                writeTagsToPrefs(context, KEY_DELETED_TAGS, deleted)
                _deletedTagsFlow.value = deleted.toSet()
            } else {
                _deletedTagsFlow.value = deleted.toSet()
            }

            val current = readTagsFromPrefs(context, KEY_CUSTOM_TAGS).toMutableList()
            if (!isBuiltInTag(clean) && current.none { it == clean }) {
                current.add(clean)
                writeTagsToPrefs(context, KEY_CUSTOM_TAGS, current)
            }
            _customTagsFlow.value = current
            initialized = true
        }
    }

    fun addAllCustomTags(context: Context, tags: List<String>) {
        if (tags.isEmpty()) return
        synchronized(this) {
            val deleted = readTagsFromPrefs(context, KEY_DELETED_TAGS).toMutableList()
            val current = readTagsFromPrefs(context, KEY_CUSTOM_TAGS).toMutableList()
            var customChanged = false
            var deletedChanged = false
            tags.forEach { raw ->
                val clean = raw.trim()
                if (clean.isNotEmpty()) {
                    if (deleted.removeAll { it == clean }) {
                        deletedChanged = true
                    }
                    if (!isBuiltInTag(clean) && !current.contains(clean)) {
                        current.add(clean)
                        customChanged = true
                    }
                }
            }
            if (deletedChanged) {
                writeTagsToPrefs(context, KEY_DELETED_TAGS, deleted)
            }
            _deletedTagsFlow.value = deleted.toSet()
            if (customChanged) {
                writeTagsToPrefs(context, KEY_CUSTOM_TAGS, current)
            }
            _customTagsFlow.value = current
            initialized = true
        }
    }

    fun removeCustomTag(context: Context, tag: String) {
        val clean = tag.trim()
        if (clean.isEmpty() || isBuiltInTag(clean)) return
        synchronized(this) {
            val current = readTagsFromPrefs(context, KEY_CUSTOM_TAGS).filterNot { it == clean }
            writeTagsToPrefs(context, KEY_CUSTOM_TAGS, current)
            _customTagsFlow.value = current

            val deleted = readTagsFromPrefs(context, KEY_DELETED_TAGS).toMutableList()
            if (!deleted.contains(clean)) {
                deleted.add(clean)
                writeTagsToPrefs(context, KEY_DELETED_TAGS, deleted)
            }
            _deletedTagsFlow.value = deleted.toSet()
            initialized = true
        }
    }

    private fun readTagsFromPrefs(context: Context, key: String): List<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(key, null) ?: return emptyList()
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

    private fun writeTagsToPrefs(context: Context, key: String, tags: List<String>) {
        val arr = JSONArray().apply { tags.forEach { put(it) } }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(key, arr.toString())
            .apply()
    }
}
