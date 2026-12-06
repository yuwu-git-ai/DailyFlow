package com.example.data.repository

import com.example.data.db.DiaryDao
import com.example.data.model.DiaryEntry
import kotlinx.coroutines.flow.Flow

class DiaryRepository(private val diaryDao: DiaryDao) {
    val allDiaries: Flow<List<DiaryEntry>> = diaryDao.getAllDiaries()

    fun getDiaryById(id: Long): Flow<DiaryEntry?> = diaryDao.getDiaryById(id)

    fun getDiaryForDate(dateString: String): Flow<DiaryEntry?> = diaryDao.getDiaryForDate(dateString)

    suspend fun insert(diary: DiaryEntry): Long = diaryDao.insertDiary(diary)

    suspend fun insertAll(diaries: List<DiaryEntry>) = diaryDao.insertAll(diaries)

    suspend fun update(diary: DiaryEntry) = diaryDao.updateDiary(diary)

    suspend fun delete(diary: DiaryEntry) = diaryDao.deleteDiary(diary)

    suspend fun deleteById(id: Long) = diaryDao.deleteDiaryById(id)

    suspend fun getAllSnapshot(): List<DiaryEntry> = diaryDao.getAllDiariesSnapshot()

    suspend fun clearAll() = diaryDao.clearAll()
}
