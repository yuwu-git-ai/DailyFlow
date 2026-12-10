package com.example.data.repository

import com.example.core.module.DataModuleHandler
import com.example.data.db.ModuleRecordDao
import com.example.data.model.DiaryEntry
import com.example.data.model.GrowthLog
import com.example.data.model.ModuleRecordEntity
import com.example.data.model.TaskItem
import com.example.util.FileHelper
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

class TaskDataModuleHandler(
    private val taskRepository: TaskRepository
) : DataModuleHandler {
    override val moduleId: String = "tasks"
    override val displayName: String = "任务清单"
    override val schemaVersion: Int = 2

    override suspend fun getRecordCount(): Int = taskRepository.getAllSnapshot().size

    override suspend fun exportToJsonArray(): JSONArray {
        return FileHelper.tasksToJsonArray(taskRepository.getAllSnapshot())
    }

    override suspend fun importFromJsonArray(array: JSONArray, merge: Boolean): Int {
        val parsed = FileHelper.parseTasksJsonArray(array)
        if (!merge) {
            clearAll()
            taskRepository.insertAll(parsed)
            return parsed.size
        }
        val existing = taskRepository.getAllSnapshot()
            .map { "${it.title}|${it.createdAt}|${it.dueDate}" }
            .toHashSet()
        val toInsert = parsed.filter { existing.add("${it.title}|${it.createdAt}|${it.dueDate}") }
        if (toInsert.isNotEmpty()) {
            taskRepository.insertAll(toInsert)
        }
        return toInsert.size
    }

    override suspend fun clearAll() {
        taskRepository.clearAll()
        taskRepository.clearAllPlans()
    }
}

class DiaryDataModuleHandler(
    private val diaryRepository: DiaryRepository
) : DataModuleHandler {
    override val moduleId: String = "diaries"
    override val displayName: String = "随心日记"
    override val schemaVersion: Int = 1

    override suspend fun getRecordCount(): Int = diaryRepository.getAllSnapshot().size

    override suspend fun exportToJsonArray(): JSONArray {
        return FileHelper.diariesToJsonArray(diaryRepository.getAllSnapshot())
    }

    override suspend fun importFromJsonArray(array: JSONArray, merge: Boolean): Int {
        val parsed = FileHelper.parseDiariesJsonArray(array)
        if (!merge) {
            clearAll()
            diaryRepository.insertAll(parsed)
            return parsed.size
        }
        val existing = diaryRepository.getAllSnapshot()
            .map { "${it.dateString}|${it.title}|${it.createdAt}" }
            .toHashSet()
        val toInsert = parsed.filter { existing.add("${it.dateString}|${it.title}|${it.createdAt}") }
        if (toInsert.isNotEmpty()) {
            diaryRepository.insertAll(toInsert)
        }
        return toInsert.size
    }

    override suspend fun clearAll() = diaryRepository.clearAll()
}

class GrowthDataModuleHandler(
    private val growthRepository: GrowthRepository
) : DataModuleHandler {
    override val moduleId: String = "growth_logs"
    override val displayName: String = "成长日历"
    override val schemaVersion: Int = 1

    override suspend fun getRecordCount(): Int = growthRepository.getAllSnapshot().size

    override suspend fun exportToJsonArray(): JSONArray {
        return FileHelper.growthLogsToJsonArray(growthRepository.getAllSnapshot())
    }

    override suspend fun importFromJsonArray(array: JSONArray, merge: Boolean): Int {
        val parsed = FileHelper.parseGrowthLogsJsonArray(array)
        if (!merge) {
            clearAll()
            growthRepository.insertAll(parsed)
            return parsed.size
        }
        // growth_logs has unique index on dateString, insertOrUpdate handles conflict gracefully
        growthRepository.insertAll(parsed)
        return parsed.size
    }

    override suspend fun clearAll() = growthRepository.clearAll()
}

class GenericModuleRepository(
    private val moduleRecordDao: ModuleRecordDao
) : DataModuleHandler {
    override val moduleId: String = "generic_modules"
    override val displayName: String = "扩展插件数据"
    override val schemaVersion: Int = 1

    fun getRecordsByModule(moduleId: String): Flow<List<ModuleRecordEntity>> {
        return moduleRecordDao.getRecordsByModule(moduleId)
    }

    suspend fun insert(record: ModuleRecordEntity): Long = moduleRecordDao.insert(record)

    suspend fun insertAll(records: List<ModuleRecordEntity>) = moduleRecordDao.insertAll(records)

    suspend fun delete(record: ModuleRecordEntity) = moduleRecordDao.delete(record)

    suspend fun getAllSnapshot(): List<ModuleRecordEntity> = moduleRecordDao.getAllSnapshot()

    override suspend fun getRecordCount(): Int = moduleRecordDao.getCount()

    override suspend fun clearAll() = moduleRecordDao.clearAll()

    override suspend fun exportToJsonArray(): JSONArray {
        val records = getAllSnapshot()
        val array = JSONArray()
        for (m in records) {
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
            array.put(obj)
        }
        return array
    }

    override suspend fun importFromJsonArray(array: JSONArray, merge: Boolean): Int {
        val parsed = parseModuleRecordsJsonArray(array)
        if (!merge) {
            clearAll()
            insertAll(parsed)
            return parsed.size
        }
        val existing = getAllSnapshot()
            .map { "${it.moduleId}|${it.recordDate}|${it.title}|${it.createdAt}" }
            .toHashSet()
        val toInsert = parsed.filter { existing.add("${it.moduleId}|${it.recordDate}|${it.title}|${it.createdAt}") }
        if (toInsert.isNotEmpty()) {
            insertAll(toInsert)
        }
        return toInsert.size
    }

    companion object {
        fun parseModuleRecordsJsonArray(array: JSONArray): List<ModuleRecordEntity> {
            val list = mutableListOf<ModuleRecordEntity>()
            val now = System.currentTimeMillis()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val moduleId = obj.optString("moduleId", "")
                val title = obj.optString("title", "")
                if (moduleId.isBlank() || title.isBlank()) continue
                list.add(
                    ModuleRecordEntity(
                        id = 0,
                        moduleId = moduleId,
                        title = title,
                        category = obj.optString("category", ""),
                        numericValue = obj.optDouble("numericValue", 0.0),
                        textPayloadJson = obj.optString("textPayloadJson", "{}"),
                        recordDate = obj.optString("recordDate", FileHelper.getTodayDateString()),
                        createdAt = obj.optLong("createdAt", now),
                        updatedAt = obj.optLong("updatedAt", now)
                    )
                )
            }
            return list
        }
    }
}
