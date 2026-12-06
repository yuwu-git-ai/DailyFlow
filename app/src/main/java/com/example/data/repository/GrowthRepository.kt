package com.example.data.repository

import com.example.data.db.GrowthDao
import com.example.data.model.GrowthLog
import kotlinx.coroutines.flow.Flow

class GrowthRepository(private val growthDao: GrowthDao) {
    val allGrowthLogs: Flow<List<GrowthLog>> = growthDao.getAllGrowthLogs()

    fun getGrowthLogForDate(dateString: String): Flow<GrowthLog?> {
        return growthDao.getGrowthLogForDate(dateString)
    }

    suspend fun getGrowthLogForDateSync(dateString: String): GrowthLog? {
        return growthDao.getGrowthLogForDateSync(dateString)
    }

    fun getGrowthLogsForMonth(yearMonthPrefix: String): Flow<List<GrowthLog>> {
        return growthDao.getGrowthLogsForMonth(yearMonthPrefix)
    }

    suspend fun insertOrUpdate(growthLog: GrowthLog): Long {
        return growthDao.insertGrowthLog(growthLog)
    }

    suspend fun insertAll(logs: List<GrowthLog>) {
        growthDao.insertAll(logs)
    }

    suspend fun delete(growthLog: GrowthLog) {
        growthDao.deleteGrowthLog(growthLog)
    }

    suspend fun getAllSnapshot(): List<GrowthLog> {
        return growthDao.getAllSnapshot()
    }

    suspend fun clearAll() {
        growthDao.clearAll()
    }
}
