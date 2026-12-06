package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class Mood(val emoji: String, val label: String) {
    EXCITED("🤩", "超棒"),
    HAPPY("😊", "开心"),
    CALM("😌", "平静"),
    TIRED("🥱", "疲倦"),
    SAD("🥺", "失落"),
    ANXIOUS("😰", "焦虑")
}

enum class Weather(val emoji: String, val label: String) {
    SUNNY("☀️", "晴朗"),
    CLOUDY("⛅", "多云"),
    OVERCAST("☁️", "阴天"),
    RAINY("🌧️", "下雨"),
    SNOWY("❄️", "降雪"),
    WINDY("🍃", "大风")
}

@Entity(tableName = "diaries")
data class DiaryEntry(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val dateString: String,              // YYYY-MM-DD
    val title: String,
    val content: String,
    val mood: String = Mood.HAPPY.name,
    val weather: String = Weather.SUNNY.name,
    val tags: String = "日常",           // Comma-separated tags
    val isEncrypted: Boolean = false,    // Private diary requiring lock to read
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun getMoodEnum(): Mood {
        return try {
            Mood.valueOf(mood)
        } catch (e: Exception) {
            Mood.CALM
        }
    }

    fun getWeatherEnum(): Weather {
        return try {
            Weather.valueOf(weather)
        } catch (e: Exception) {
            Weather.SUNNY
        }
    }

    fun getTagList(): List<String> {
        if (tags.isBlank()) return emptyList()
        return tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }
}
