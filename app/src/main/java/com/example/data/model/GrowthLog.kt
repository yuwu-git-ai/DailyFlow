package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class GrowthStatus(
    val code: String,
    val label: String,
    val shortLabel: String,
    val emoji: String,
    val description: String
) {
    REST("REST", "休息", "休息", "☕", "休整养精蓄锐，张弛有度"),
    SLACK("SLACK", "懈怠了", "懈怠", "🚨", "分心拖延，需警惕及时复盘"),
    GAINS("GAINS", "有收获", "有收获", "🌿", "踏实精进，学有所成有产出"),
    MILESTONE("MILESTONE", "特殊意义 / 特殊收获", "特殊收获", "🌟", "重大突破，意义非凡")
}

@Entity(
    tableName = "growth_logs",
    indices = [Index(value = ["dateString"], unique = true)]
)
data class GrowthLog(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val dateString: String,              // YYYY-MM-DD
    val statusType: String = GrowthStatus.GAINS.name, // REST, SLACK, GAINS, MILESTONE
    val effortScore: Int = 3,            // 1 to 5
    val studyRecord: String = "",        // 今日学习成果
    val outputRecord: String = "",       // 今日产出成果
    val exerciseRecord: String = "",     // 今日锻炼记录
    val winsAndNotes: String = "",       // 进步与亮点心得
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun getGrowthStatus(): GrowthStatus {
        return try {
            GrowthStatus.valueOf(statusType)
        } catch (e: Exception) {
            when (effortScore) {
                1 -> GrowthStatus.SLACK
                2 -> GrowthStatus.REST
                3, 4 -> GrowthStatus.GAINS
                5 -> GrowthStatus.MILESTONE
                else -> GrowthStatus.GAINS
            }
        }
    }
}
