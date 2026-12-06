package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Generic extensible storage table for lightweight pluggable modules (e.g. future Habit Tracker,
 * Reading Log, Water Intake, Memorabilia) so new modules can persist and migrate data cleanly
 * without breaking or dropping database schemas.
 */
@Entity(
    tableName = "module_records",
    indices = [Index(value = ["moduleId", "recordDate"])]
)
data class ModuleRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val moduleId: String,
    val title: String,
    val category: String = "",
    val numericValue: Double = 0.0,
    val textPayloadJson: String = "{}",
    val recordDate: String, // YYYY-MM-DD
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
