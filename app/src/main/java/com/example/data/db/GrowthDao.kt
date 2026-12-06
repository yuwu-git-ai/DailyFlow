package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.GrowthLog
import kotlinx.coroutines.flow.Flow

@Dao
interface GrowthDao {
    @Query("SELECT * FROM growth_logs ORDER BY dateString DESC")
    fun getAllGrowthLogs(): Flow<List<GrowthLog>>

    @Query("SELECT * FROM growth_logs WHERE dateString = :dateString LIMIT 1")
    fun getGrowthLogForDate(dateString: String): Flow<GrowthLog?>

    @Query("SELECT * FROM growth_logs WHERE dateString = :dateString LIMIT 1")
    suspend fun getGrowthLogForDateSync(dateString: String): GrowthLog?

    @Query("SELECT * FROM growth_logs WHERE dateString LIKE :yearMonthPrefix || '%' ORDER BY dateString ASC")
    fun getGrowthLogsForMonth(yearMonthPrefix: String): Flow<List<GrowthLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGrowthLog(log: GrowthLog): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(logs: List<GrowthLog>)

    @Update
    suspend fun updateGrowthLog(log: GrowthLog)

    @Delete
    suspend fun deleteGrowthLog(log: GrowthLog)

    @Query("SELECT * FROM growth_logs")
    suspend fun getAllSnapshot(): List<GrowthLog>

    @Query("DELETE FROM growth_logs")
    suspend fun clearAll()
}
