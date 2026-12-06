package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.ModuleRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ModuleRecordDao {
    @Query("SELECT * FROM module_records WHERE moduleId = :moduleId ORDER BY recordDate DESC, id DESC")
    fun getRecordsByModule(moduleId: String): Flow<List<ModuleRecordEntity>>

    @Query("SELECT * FROM module_records ORDER BY recordDate DESC, id DESC")
    suspend fun getAllSnapshot(): List<ModuleRecordEntity>

    @Query("SELECT COUNT(*) FROM module_records")
    suspend fun getCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: ModuleRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<ModuleRecordEntity>)

    @Delete
    suspend fun delete(record: ModuleRecordEntity)

    @Query("DELETE FROM module_records")
    suspend fun clearAll()
}
