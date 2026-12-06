package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.DiaryEntry
import kotlinx.coroutines.flow.Flow

@Dao
interface DiaryDao {
    @Query("SELECT * FROM diaries ORDER BY dateString DESC, createdAt DESC")
    fun getAllDiaries(): Flow<List<DiaryEntry>>

    @Query("SELECT * FROM diaries WHERE id = :id LIMIT 1")
    fun getDiaryById(id: Long): Flow<DiaryEntry?>

    @Query("SELECT * FROM diaries WHERE dateString = :dateString LIMIT 1")
    fun getDiaryForDate(dateString: String): Flow<DiaryEntry?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDiary(diary: DiaryEntry): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(diaries: List<DiaryEntry>)

    @Update
    suspend fun updateDiary(diary: DiaryEntry)

    @Delete
    suspend fun deleteDiary(diary: DiaryEntry)

    @Query("DELETE FROM diaries WHERE id = :id")
    suspend fun deleteDiaryById(id: Long)

    @Query("SELECT * FROM diaries")
    suspend fun getAllDiariesSnapshot(): List<DiaryEntry>

    @Query("DELETE FROM diaries")
    suspend fun clearAll()
}
