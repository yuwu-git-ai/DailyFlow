package com.example.util

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.data.model.AccountingAccountEntity
import com.example.data.model.AccountingBudgetEntity
import com.example.data.model.AccountingCategoryEntity
import com.example.data.model.AccountingRecord
import com.example.data.model.DiaryEntry
import com.example.data.model.GrowthLog
import com.example.data.model.ModuleRecordEntity
import com.example.data.model.SyncDataPayload
import com.example.data.model.TaskItem
import com.example.data.model.TaskPlanEntity
import com.example.data.model.TaskRepeatType
import com.example.data.repository.AccountingRepository
import com.example.data.repository.GenericModuleRepository
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExportFileResult(
    val success: Boolean,
    val uri: Uri? = null,
    val fileName: String = "",
    val locationDescription: String = "",
    val byteCount: Int = 0,
    val errorMessage: String? = null
)

data class BackupMetaInfo(
    val fileName: String,
    val locationDescription: String,
    val uriString: String?,
    val exportedAt: Long,
    val summaryText: String
)

object FileHelper {

    private const val PREFS_BACKUP_META = "daily_flow_backup_meta"
    private const val KEY_LAST_FILE_NAME = "last_file_name"
    private const val KEY_LAST_LOCATION = "last_location"
    private const val KEY_LAST_URI = "last_uri"
    private const val KEY_LAST_TIME = "last_time"
    private const val KEY_LAST_SUMMARY = "last_summary"
    const val AUTO_LATEST_FILE_NAME = "DailyFlow_AutoLatest.json"
    private val autoBackupLock = Any()

    fun tasksToJsonArray(tasks: List<TaskItem>): JSONArray {
        val tasksArray = JSONArray()
        for (t in tasks) {
            val obj = JSONObject()
            obj.put("id", t.id)
            obj.put("title", t.title)
            obj.put("description", t.description)
            obj.put("dueDate", t.dueDate ?: JSONObject.NULL)
            obj.put("isCompleted", t.isCompleted)
            obj.put("completedAt", t.completedAt ?: JSONObject.NULL)
            obj.put("hasReminder", t.hasReminder)
            obj.put("reminderTime", t.reminderTime ?: JSONObject.NULL)
            obj.put("priority", t.priority)
            obj.put("categoryTag", t.categoryTag)
            obj.put("createdAt", t.createdAt)
            obj.put("isArchived", t.isArchived)
            obj.put("showOnLockScreen", t.showOnLockScreen)
            obj.put("isWeeklyTask", t.isWeeklyTask)
            obj.put("cycleNumber", t.cycleNumber)
            obj.put("planId", t.planId)
            obj.put("repeatType", t.repeatType)
            obj.put("streakCount", t.streakCount)
            if (t.lastCompletedCycleKey.isNotBlank()) {
                obj.put("lastCompletedCycleKey", t.lastCompletedCycleKey)
            }
            obj.put("repeatReminderEnabled", t.repeatReminderEnabled)
            obj.put("repeatReminderDayOfWeek", t.repeatReminderDayOfWeek)
            obj.put("repeatReminderHour", t.repeatReminderHour)
            obj.put("repeatReminderMinute", t.repeatReminderMinute)
            obj.put("autoPinOnDue", t.autoPinOnDue)
            val subtasksList = t.getSubtasks()
            if (subtasksList.isNotEmpty()) {
                obj.put("subtasks", JSONArray(TaskItem.encodeSubtasksJson(subtasksList)))
            }
            tasksArray.put(obj)
        }
        return tasksArray
    }

    fun taskPlansToJsonArray(plans: List<TaskPlanEntity>): JSONArray {
        val arr = JSONArray()
        for (p in plans) {
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("title", p.title)
                    put("description", p.description)
                    put("emoji", p.emoji)
                    put("categoryTag", p.categoryTag)
                    put("isArchived", p.isArchived)
                    put("createdAt", p.createdAt)
                    put("updatedAt", p.updatedAt)
                }
            )
        }
        return arr
    }

    fun diariesToJsonArray(diaries: List<DiaryEntry>): JSONArray {
        val diariesArray = JSONArray()
        for (d in diaries) {
            val obj = JSONObject()
            obj.put("id", d.id)
            obj.put("dateString", d.dateString)
            obj.put("title", d.title)
            obj.put("content", d.content)
            obj.put("mood", d.mood)
            obj.put("weather", d.weather)
            obj.put("tags", d.tags)
            obj.put("isEncrypted", d.isEncrypted)
            obj.put("createdAt", d.createdAt)
            obj.put("updatedAt", d.updatedAt)
            diariesArray.put(obj)
        }
        return diariesArray
    }

    fun growthLogsToJsonArray(growthLogs: List<GrowthLog>): JSONArray {
        val growthArray = JSONArray()
        for (g in growthLogs) {
            val obj = JSONObject()
            obj.put("id", g.id)
            obj.put("dateString", g.dateString)
            obj.put("statusType", g.statusType)
            obj.put("effortScore", g.effortScore)
            obj.put("studyRecord", g.studyRecord)
            obj.put("outputRecord", g.outputRecord)
            obj.put("exerciseRecord", g.exerciseRecord)
            obj.put("winsAndNotes", g.winsAndNotes)
            obj.put("createdAt", g.createdAt)
            obj.put("updatedAt", g.updatedAt)
            growthArray.put(obj)
        }
        return growthArray
    }

    fun parseTasksJsonArray(tasksArray: JSONArray): List<TaskItem> {
        val tasksList = mutableListOf<TaskItem>()
        for (i in 0 until tasksArray.length()) {
            val obj = tasksArray.optJSONObject(i) ?: continue
            val title = obj.optString("title", "")
            if (title.isBlank()) continue
            val rawSubtasks = obj.optJSONArray("subtasks")?.toString()
                ?: obj.optString("subtasksJson", "[]")
            val normalizedSubtasks = TaskItem.encodeSubtasksJson(TaskItem.decodeSubtasksJson(rawSubtasks))
            val isWeekly = obj.optBoolean("isWeeklyTask", false)
            val repeatType = obj.optString("repeatType", "").trim().ifEmpty {
                if (isWeekly) TaskRepeatType.WEEKLY.name else TaskRepeatType.NONE.name
            }
            tasksList.add(
                TaskItem(
                    id = 0,
                    title = title,
                    description = obj.optString("description", ""),
                    dueDate = if (obj.isNull("dueDate")) null else obj.optLong("dueDate"),
                    isCompleted = obj.optBoolean("isCompleted", false),
                    completedAt = if (obj.isNull("completedAt")) null else obj.optLong("completedAt"),
                    hasReminder = obj.optBoolean("hasReminder", false),
                    reminderTime = if (obj.isNull("reminderTime")) null else obj.optLong("reminderTime"),
                    priority = obj.optString("priority", "MEDIUM"),
                    categoryTag = obj.optString("categoryTag", "工作"),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    isArchived = obj.optBoolean("isArchived", false),
                    showOnLockScreen = obj.optBoolean("showOnLockScreen", false),
                    isWeeklyTask = isWeekly || repeatType == TaskRepeatType.WEEKLY.name,
                    cycleNumber = obj.optInt("cycleNumber", 1).coerceAtLeast(1),
                    subtasksJson = normalizedSubtasks,
                    planId = obj.optLong("planId", 0L),
                    repeatType = repeatType,
                    streakCount = obj.optInt("streakCount", 0).coerceAtLeast(0),
                    lastCompletedCycleKey = obj.optString("lastCompletedCycleKey", ""),
                    repeatReminderEnabled = obj.optBoolean("repeatReminderEnabled", false),
                    repeatReminderDayOfWeek = obj.optInt("repeatReminderDayOfWeek", 5).coerceIn(1, 7),
                    repeatReminderHour = obj.optInt("repeatReminderHour", 20).coerceIn(0, 23),
                    repeatReminderMinute = obj.optInt("repeatReminderMinute", 0).coerceIn(0, 59),
                    autoPinOnDue = obj.optBoolean("autoPinOnDue", false)
                )
            )
        }
        return tasksList
    }

    fun parseTaskPlansJsonArray(arr: JSONArray): List<TaskPlanEntity> {
        val list = mutableListOf<TaskPlanEntity>()
        val now = System.currentTimeMillis()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val title = obj.optString("title", "").trim()
            if (title.isBlank()) continue
            list.add(
                TaskPlanEntity(
                    id = obj.optLong("id", 0L),
                    title = title,
                    description = obj.optString("description", ""),
                    emoji = obj.optString("emoji", "📘").ifBlank { "📘" },
                    categoryTag = obj.optString("categoryTag", "学习").ifBlank { "学习" },
                    isArchived = obj.optBoolean("isArchived", false),
                    createdAt = obj.optLong("createdAt", now),
                    updatedAt = obj.optLong("updatedAt", now)
                )
            )
        }
        return list
    }

    fun parseDiariesJsonArray(diariesArray: JSONArray): List<DiaryEntry> {
        val diariesList = mutableListOf<DiaryEntry>()
        for (i in 0 until diariesArray.length()) {
            val obj = diariesArray.optJSONObject(i) ?: continue
            diariesList.add(
                DiaryEntry(
                    id = 0,
                    dateString = obj.optString("dateString", getTodayDateString()),
                    title = obj.optString("title", ""),
                    content = obj.optString("content", ""),
                    mood = obj.optString("mood", "HAPPY"),
                    weather = obj.optString("weather", "SUNNY"),
                    tags = obj.optString("tags", "日常"),
                    isEncrypted = obj.optBoolean("isEncrypted", false),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                )
            )
        }
        return diariesList
    }

    fun parseGrowthLogsJsonArray(growthArray: JSONArray): List<GrowthLog> {
        val growthList = mutableListOf<GrowthLog>()
        for (i in 0 until growthArray.length()) {
            val obj = growthArray.optJSONObject(i) ?: continue
            val dateStr = obj.optString("dateString", "")
            if (dateStr.isBlank()) continue
            growthList.add(
                GrowthLog(
                    id = 0,
                    dateString = dateStr,
                    statusType = obj.optString("statusType", "GAINS"),
                    effortScore = obj.optInt("effortScore", 3),
                    studyRecord = obj.optString("studyRecord", ""),
                    outputRecord = obj.optString("outputRecord", ""),
                    exerciseRecord = obj.optString("exerciseRecord", ""),
                    winsAndNotes = obj.optString("winsAndNotes", ""),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                )
            )
        }
        return growthList
    }

    fun exportToJson(
        tasks: List<TaskItem>,
        diaries: List<DiaryEntry>,
        growthLogs: List<GrowthLog> = emptyList(),
        accountingRecords: List<AccountingRecord> = emptyList(),
        accountingAccounts: List<AccountingAccountEntity> = emptyList(),
        accountingCategories: List<AccountingCategoryEntity> = emptyList(),
        accountingBudgets: List<AccountingBudgetEntity> = emptyList(),
        moduleRecords: List<ModuleRecordEntity> = emptyList(),
        modulesObject: JSONObject? = null,
        customTags: List<String> = emptyList(),
        taskPlans: List<TaskPlanEntity> = emptyList()
    ): String {
        val root = JSONObject()
        root.put("app", "DailyFlow")
        root.put("schemaVersion", 8)
        root.put("exportTimestamp", System.currentTimeMillis())

        val tasksArray = tasksToJsonArray(tasks)
        val taskPlansArray = taskPlansToJsonArray(taskPlans)
        val diariesArray = diariesToJsonArray(diaries)
        val growthArray = growthLogsToJsonArray(growthLogs)
        val accountingArray = AccountingRepository.recordsToJsonArray(accountingRecords)
        val accountsArray = AccountingRepository.accountsToJsonArray(accountingAccounts)
        val categoriesArray = AccountingRepository.categoriesToJsonArray(accountingCategories)
        val budgetsArray = AccountingRepository.budgetsToJsonArray(accountingBudgets)
        val moduleRecordsArray = JSONArray().apply {
            for (m in moduleRecords) {
                val obj = JSONObject()
                obj.put("id", m.id)
                obj.put("moduleId", m.moduleId)
                obj.put("title", m.title)
                obj.put("category", m.category)
                obj.put("numericValue", m.numericValue)
                obj.put("textPayloadJson", m.textPayloadJson)
                obj.put("recordDate", m.recordDate)
                obj.put("createdAt", m.createdAt)
                obj.put("updatedAt", m.updatedAt)
                put(obj)
            }
        }
        val customTagsArray = JSONArray().apply {
            customTags.distinct().forEach { if (it.isNotBlank()) put(it) }
        }

        // Preserve top-level arrays for direct readability and v1/v2/v3/v4 compatibility
        root.put("tasks", tasksArray)
        if (taskPlansArray.length() > 0) {
            root.put("taskPlans", taskPlansArray)
        }
        root.put("diaries", diariesArray)
        root.put("growthLogs", growthArray)
        root.put("accountingRecords", accountingArray)
        root.put("accountingAccounts", accountsArray)
        root.put("accountingCategories", categoriesArray)
        root.put("accountingBudgets", budgetsArray)
        root.put("moduleRecords", moduleRecordsArray)
        if (customTagsArray.length() > 0) {
            root.put("customTags", customTagsArray)
        }

        // Extensible unified modules section
        val resolvedModules = modulesObject ?: JSONObject().apply {
            put("tasks", JSONObject().put("schemaVersion", 2).put("items", tasksArray).put("plans", taskPlansArray))
            put("diaries", JSONObject().put("schemaVersion", 1).put("items", diariesArray))
            put("growth_logs", JSONObject().put("schemaVersion", 1).put("items", growthArray))
            put("generic_modules", JSONObject().put("schemaVersion", 1).put("items", moduleRecordsArray))
        }
        val tasksModuleObj = resolvedModules.optJSONObject("tasks")
            ?: JSONObject().put("schemaVersion", 2).put("items", tasksArray)
        tasksModuleObj.put("schemaVersion", 2)
        tasksModuleObj.put("items", tasksArray)
        tasksModuleObj.put("plans", taskPlansArray)
        resolvedModules.put("tasks", tasksModuleObj)

        val accountingModuleObj = resolvedModules.optJSONObject("accounting")
            ?: JSONObject().put("schemaVersion", 3).put("items", accountingArray)
        accountingModuleObj.put("schemaVersion", 3)
        accountingModuleObj.put("items", accountingArray)
        accountingModuleObj.put("accounts", accountsArray)
        accountingModuleObj.put("categories", categoriesArray)
        accountingModuleObj.put("budgets", budgetsArray)
        resolvedModules.put("accounting", accountingModuleObj)
        root.put("modules", resolvedModules)

        return root.toString(2)
    }

    fun importFromJson(jsonString: String): SyncDataPayload {
        val root = JSONObject(jsonString)
        val app = root.optString("app", "DailyFlow")
        val version = root.optInt("schemaVersion", 2)
        val timestamp = root.optLong("exportTimestamp", System.currentTimeMillis())
        val modulesObj = root.optJSONObject("modules")

        fun resolveArray(topKey: String, moduleKey: String, nestedKey: String = "items"): JSONArray? {
            return root.optJSONArray(topKey)
                ?: modulesObj?.optJSONObject(moduleKey)?.optJSONArray(nestedKey)
        }

        val tasksList = resolveArray("tasks", "tasks")?.let { parseTasksJsonArray(it) } ?: emptyList()
        val taskPlansList = resolveArray("taskPlans", "tasks", "plans")?.let { parseTaskPlansJsonArray(it) } ?: emptyList()
        val diariesList = resolveArray("diaries", "diaries")?.let { parseDiariesJsonArray(it) } ?: emptyList()
        val growthList = resolveArray("growthLogs", "growth_logs")?.let { parseGrowthLogsJsonArray(it) } ?: emptyList()
        val accountingList = resolveArray("accountingRecords", "accounting")?.let {
            AccountingRepository.parseAccountingJsonArray(it)
        } ?: emptyList()
        val accountsList = resolveArray("accountingAccounts", "accounting", "accounts")?.let {
            AccountingRepository.parseAccountsJsonArray(it)
        } ?: emptyList()
        val categoriesList = resolveArray("accountingCategories", "accounting", "categories")?.let {
            AccountingRepository.parseCategoriesJsonArray(it)
        } ?: emptyList()
        val budgetsList = resolveArray("accountingBudgets", "accounting", "budgets")?.let {
            AccountingRepository.parseBudgetsJsonArray(it)
        } ?: emptyList()
        val moduleRecordsList = resolveArray("moduleRecords", "generic_modules")?.let {
            GenericModuleRepository.parseModuleRecordsJsonArray(it)
        } ?: emptyList()
        val customTagsList = mutableListOf<String>()
        root.optJSONArray("customTags")?.let { arr ->
            for (i in 0 until arr.length()) {
                val tag = arr.optString(i, "").trim()
                if (tag.isNotEmpty() && !customTagsList.contains(tag)) {
                    customTagsList.add(tag)
                }
            }
        }

        return SyncDataPayload(
            app = app,
            schemaVersion = version,
            exportTimestamp = timestamp,
            tasks = tasksList,
            taskPlans = taskPlansList,
            diaries = diariesList,
            growthLogs = growthList,
            accountingRecords = accountingList,
            accountingAccounts = accountsList,
            accountingCategories = categoriesList,
            accountingBudgets = budgetsList,
            moduleRecords = moduleRecordsList,
            customTags = customTagsList
        )
    }

    fun buildDefaultBackupFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        return "DailyFlow_Backup_$stamp.json"
    }

    /**
     * Saves the entire app backup into ONE single .json file directly inside
     * Public Downloads/DailyFlow/ on Android 10+ (zero broad permissions required).
     * Returns success=false on API < 29 so the caller can launch SAF CreateDocument cleanly.
     */
    fun saveBackupFileToDownloads(
        context: Context,
        fileName: String,
        jsonContent: String
    ): ExportFileResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return ExportFileResult(
                success = false,
                fileName = fileName,
                errorMessage = "当前系统版本需通过系统文件选择器指定保存位置"
            )
        }

        return try {
            val resolver = context.contentResolver
            val bytes = jsonContent.toByteArray(Charsets.UTF_8)
            val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/DailyFlow"

            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/json")
                put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }

            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val uri = resolver.insert(collection, values)
                ?: return ExportFileResult(
                    success = false,
                    fileName = fileName,
                    errorMessage = "无法在下载目录创建文件"
                )

            resolver.openOutputStream(uri)?.use { output ->
                output.write(bytes)
                output.flush()
            } ?: return ExportFileResult(
                success = false,
                fileName = fileName,
                errorMessage = "无法写入输出流"
            )

            val doneValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(uri, doneValues, null, null)

            ExportFileResult(
                success = true,
                uri = uri,
                fileName = fileName,
                locationDescription = "内部存储 / Download / DailyFlow / $fileName",
                byteCount = bytes.size
            )
        } catch (e: Exception) {
            e.printStackTrace()
            ExportFileResult(
                success = false,
                fileName = fileName,
                errorMessage = e.localizedMessage
            )
        }
    }

    /**
     * Automatically maintains ONE up-to-date snapshot file (`DailyFlow_AutoLatest.json`)
     * inside `Download/DailyFlow/` on Android 10+ so reinstallations or upgrades never lose data.
     */
    fun syncAutoBackupToDownloads(context: Context, jsonContent: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return synchronized(autoBackupLock) {
            try {
                val resolver = context.contentResolver
                val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
                val bytes = jsonContent.toByteArray(Charsets.UTF_8)
                val projection = arrayOf(MediaStore.Downloads._ID)
                val selection = "${MediaStore.Downloads.DISPLAY_NAME} = ?"
                val selectionArgs = arrayOf(AUTO_LATEST_FILE_NAME)

                var existingUri: Uri? = null
                resolver.query(collection, projection, selection, selectionArgs, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idCol = cursor.getColumnIndex(MediaStore.Downloads._ID)
                        if (idCol >= 0) {
                            val id = cursor.getLong(idCol)
                            existingUri = android.content.ContentUris.withAppendedId(collection, id)
                        }
                    }
                }

                if (existingUri != null) {
                    val wroteInPlace = try {
                        resolver.openOutputStream(existingUri!!, "wt")?.use { out ->
                            out.write(bytes)
                            out.flush()
                            true
                        } ?: false
                    } catch (_: Exception) {
                        false
                    }
                    if (wroteInPlace) {
                        return@synchronized true
                    }
                    try {
                        resolver.delete(existingUri!!, null, null)
                    } catch (_: Exception) {
                    }
                }

                val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/DailyFlow"
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, AUTO_LATEST_FILE_NAME)
                    put(MediaStore.Downloads.MIME_TYPE, "application/json")
                    put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val newUri = resolver.insert(collection, values) ?: return@synchronized false
                resolver.openOutputStream(newUri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: return@synchronized false
                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(newUri, doneValues, null, null)
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    /**
     * Reads the latest auto-synced backup (`Download/DailyFlow/DailyFlow_AutoLatest.json`)
     * on Android 10+ when recovering after reinstall or cleared internal storage.
     */
    fun readLatestAutoBackupFromDownloads(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return try {
            val resolver = context.contentResolver
            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val projection = arrayOf(MediaStore.Downloads._ID)
            val selection = "${MediaStore.Downloads.DISPLAY_NAME} = ?"
            val selectionArgs = arrayOf(AUTO_LATEST_FILE_NAME)

            var foundUri: Uri? = null
            resolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Downloads.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idCol = cursor.getColumnIndex(MediaStore.Downloads._ID)
                    if (idCol >= 0) {
                        val id = cursor.getLong(idCol)
                        foundUri = android.content.ContentUris.withAppendedId(collection, id)
                    }
                }
            }

            val uri = foundUri ?: return null
            resolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            }?.takeIf { it.isNotBlank() }
        } catch (_: Throwable) {
            null
        }
    }

    fun resolveDisplayNameAndPath(context: Context, uri: Uri): Pair<String, String> {
        var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "DailyFlow_Backup.json"
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && nameIndex >= 0) {
                    val queried = cursor.getString(nameIndex)
                    if (!queried.isNullOrBlank()) {
                        displayName = queried
                    }
                }
            }
        } catch (_: Exception) {
        }

        val rawPath = uri.path ?: ""
        val locationDesc = when {
            rawPath.contains("primary:", ignoreCase = true) -> {
                val rel = rawPath.substringAfter("primary:")
                "内部存储 / $rel"
            }
            rawPath.contains("downloads", ignoreCase = true) -> {
                "下载目录 (Downloads) / $displayName"
            }
            else -> {
                "已选位置 / $displayName"
            }
        }
        return Pair(displayName, locationDesc)
    }

    fun saveLastBackupMeta(
        context: Context,
        fileName: String,
        locationDescription: String,
        uriString: String?,
        summaryText: String
    ) {
        context.getSharedPreferences(PREFS_BACKUP_META, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_FILE_NAME, fileName)
            .putString(KEY_LAST_LOCATION, locationDescription)
            .putString(KEY_LAST_URI, uriString)
            .putLong(KEY_LAST_TIME, System.currentTimeMillis())
            .putString(KEY_LAST_SUMMARY, summaryText)
            .apply()
    }

    fun getLastBackupMeta(context: Context): BackupMetaInfo? {
        val prefs = context.getSharedPreferences(PREFS_BACKUP_META, Context.MODE_PRIVATE)
        val fileName = prefs.getString(KEY_LAST_FILE_NAME, null) ?: return null
        val location = prefs.getString(KEY_LAST_LOCATION, null) ?: return null
        val uriString = prefs.getString(KEY_LAST_URI, null)
        val exportedAt = prefs.getLong(KEY_LAST_TIME, 0L)
        val summary = prefs.getString(KEY_LAST_SUMMARY, "") ?: ""
        return BackupMetaInfo(
            fileName = fileName,
            locationDescription = location,
            uriString = uriString,
            exportedAt = exportedAt,
            summaryText = summary
        )
    }

    fun formatDate(timestamp: Long, format: String = "yyyy-MM-dd HH:mm"): String {
        return SimpleDateFormat(format, Locale.getDefault()).format(Date(timestamp))
    }

    fun getTodayDateString(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    }
}
