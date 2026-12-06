package com.example.core.module

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import org.json.JSONArray
import org.json.JSONObject

/**
 * Metadata descriptor for a functional feature module in the app.
 * New modules (e.g., Accounting, Habit Tracker, Reading Notes) declare an AppModuleDescriptor
 * and a DataModuleHandler so UI navigation, summary cards, and single-file JSON backup/migration
 * automatically recognize and migrate them.
 */
data class AppModuleDescriptor(
    val moduleId: String,
    val title: String,
    val shortLabel: String,
    val description: String,
    val icon: ImageVector,
    val accentColor: Color,
    val routeKey: String,
    val order: Int = 0
)

/**
 * Contract for any pluggable module that records user data and participates in
 * unified single-file JSON backup, restore, and cross-device migration.
 */
interface DataModuleHandler {
    val moduleId: String
    val displayName: String
    val schemaVersion: Int
        get() = 1

    suspend fun getRecordCount(): Int
    suspend fun exportToJsonArray(): JSONArray
    suspend fun importFromJsonArray(array: JSONArray, merge: Boolean): Int
    suspend fun clearAll()
}

data class ModuleSummary(
    val descriptor: AppModuleDescriptor,
    val recordCount: Int
)

data class ModuleExportResult(
    val totalRecords: Int,
    val countsByModule: Map<String, Int>,
    val rootJson: JSONObject
)

data class ModuleImportResult(
    val totalImported: Int,
    val importedByModule: Map<String, Int>
)

/**
 * Central registry for pluggable feature modules and their data migration handlers.
 */
class ModuleRegistry {
    private val descriptors = linkedMapOf<String, AppModuleDescriptor>()
    private val handlers = linkedMapOf<String, DataModuleHandler>()

    fun registerModule(
        descriptor: AppModuleDescriptor,
        handler: DataModuleHandler
    ) {
        descriptors[descriptor.moduleId] = descriptor
        handlers[descriptor.moduleId] = handler
    }

    fun registerExtraHandler(handler: DataModuleHandler) {
        handlers[handler.moduleId] = handler
    }

    fun getDescriptors(): List<AppModuleDescriptor> {
        return descriptors.values.sortedBy { it.order }
    }

    fun getHandlers(): List<DataModuleHandler> {
        return handlers.values.toList()
    }

    fun getHandler(moduleId: String): DataModuleHandler? = handlers[moduleId]

    suspend fun getModuleSummaries(): List<ModuleSummary> {
        return getDescriptors().map { descriptor ->
            val count = handlers[descriptor.moduleId]?.getRecordCount() ?: 0
            ModuleSummary(descriptor = descriptor, recordCount = count)
        }
    }

    suspend fun exportAllModules(): JSONObject {
        val modulesObj = JSONObject()
        for (handler in handlers.values) {
            val moduleNode = JSONObject()
            moduleNode.put("displayName", handler.displayName)
            moduleNode.put("schemaVersion", handler.schemaVersion)
            moduleNode.put("items", handler.exportToJsonArray())
            modulesObj.put(handler.moduleId, moduleNode)
        }
        return modulesObj
    }

    suspend fun clearAllModules() {
        for (handler in handlers.values) {
            handler.clearAll()
        }
    }
}
