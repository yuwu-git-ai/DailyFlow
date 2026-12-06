package com.example.ui.components

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.GrowthLog
import com.example.data.model.GrowthStatus
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.TealSecondary

@Composable
fun GrowthLogEditDialog(
    growthLog: GrowthLog? = null,
    initialDate: String,
    onDismiss: () -> Unit,
    onSave: (
        dateString: String,
        statusType: String,
        effortScore: Int,
        studyRecord: String,
        outputRecord: String,
        exerciseRecord: String,
        winsAndNotes: String
    ) -> Unit,
    onTriggerVoiceInput: (targetField: String) -> Unit,
    voiceInputResult: Pair<String, String>? = null
) {
    val context = LocalContext.current
    var dateString by remember { mutableStateOf(growthLog?.dateString ?: initialDate) }
    var selectedStatus by remember {
        mutableStateOf(growthLog?.getGrowthStatus() ?: GrowthStatus.GAINS)
    }
    var studyRecord by remember { mutableStateOf(growthLog?.studyRecord ?: "") }
    var outputRecord by remember { mutableStateOf(growthLog?.outputRecord ?: "") }
    var exerciseRecord by remember { mutableStateOf(growthLog?.exerciseRecord ?: "") }
    var winsAndNotes by remember { mutableStateOf(growthLog?.winsAndNotes ?: "") }

    // Handle voice input updates
    LaunchedEffect(voiceInputResult) {
        voiceInputResult?.let { (field, text) ->
            when (field) {
                "growth_study" -> studyRecord = if (studyRecord.isBlank()) text else "$studyRecord $text"
                "growth_output" -> outputRecord = if (outputRecord.isBlank()) text else "$outputRecord $text"
                "growth_exercise" -> exerciseRecord = if (exerciseRecord.isBlank()) text else "$exerciseRecord $text"
                "growth_wins" -> winsAndNotes = if (winsAndNotes.isBlank()) text else "$winsAndNotes $text"
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .testTag("growth_log_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (growthLog == null) "记录今日成长与努力定级" else "编辑成长打卡记录",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Date Picker
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "打卡日期",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )

                        OutlinedButton(
                            onClick = {
                                val parts = dateString.split("-")
                                val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
                                val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
                                val day = parts.getOrNull(2)?.toIntOrNull() ?: 1

                                DatePickerDialog(context, { _, y, m, d ->
                                    val formatted = String.format("%04d-%02d-%02d", y, m + 1, d)
                                    dateString = formatted
                                }, year, month, day).show()
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(dateString)
                        }
                    }

                    // 4-Color Status Selection Section (High Contrast)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "选择今日努力定级与状态 (日历将以此着色)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        // 4 Big High-Contrast Status Cards
                        val statusOptions = listOf(
                            GrowthStatusItem(
                                status = GrowthStatus.MILESTONE,
                                title = "橙色 · 特殊收获 / 特殊意义",
                                subtitle = "🌟 里程碑突破、极具纪念意义的重大成果",
                                bgColor = Color(0xFFF97316),
                                textColor = Color.White
                            ),
                            GrowthStatusItem(
                                status = GrowthStatus.GAINS,
                                title = "绿色 · 有收获",
                                subtitle = "🌿 踏实专注推进，学习与工作卓有成效",
                                bgColor = Color(0xFF10B981),
                                textColor = Color.White
                            ),
                            GrowthStatusItem(
                                status = GrowthStatus.REST,
                                title = "白色 · 休息",
                                subtitle = "☕ 养精蓄锐休整，健康自律的必要一环",
                                bgColor = Color(0xFFFFFFFF),
                                textColor = Color(0xFF0F172A),
                                borderColor = Color(0xFFCBD5E1)
                            ),
                            GrowthStatusItem(
                                status = GrowthStatus.SLACK,
                                title = "红色 · 懈怠了",
                                subtitle = "🚨 拖延分心，诚实记录以警醒自我防沉沦",
                                bgColor = Color(0xFFEF4444),
                                textColor = Color.White
                            )
                        )

                        statusOptions.forEach { item ->
                            val isSelected = selectedStatus == item.status
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedStatus = item.status },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) item.bgColor else item.bgColor.copy(alpha = 0.12f)
                                ),
                                border = if (isSelected) {
                                    androidx.compose.foundation.BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
                                } else {
                                    androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        item.borderColor ?: item.bgColor.copy(alpha = 0.5f)
                                    )
                                },
                                elevation = CardDefaults.cardElevation(if (isSelected) 4.dp else 0.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) item.textColor else MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = item.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isSelected) item.textColor.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "已选择",
                                            tint = item.textColor,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 1. Study Record Input
                    OutlinedTextField(
                        value = studyRecord,
                        onValueChange = { studyRecord = it },
                        label = { Text("📚 今日学习成果") },
                        placeholder = { Text("例如：精读专业书20页、掌握Compose状态提升、背单词50个...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("growth_study_input"),
                        trailingIcon = {
                            IconButton(onClick = { onTriggerVoiceInput("growth_study") }) {
                                Icon(Icons.Default.Mic, contentDescription = "语音输入", tint = IndigoPrimary)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        minLines = 2,
                        maxLines = 4
                    )

                    // 2. Output Record Input
                    OutlinedTextField(
                        value = outputRecord,
                        onValueChange = { outputRecord = it },
                        label = { Text("💼 今日核心产出 / 工作成果") },
                        placeholder = { Text("例如：完成客户方案PPT、交付3个核心功能代码、撰写分析报告...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("growth_output_input"),
                        trailingIcon = {
                            IconButton(onClick = { onTriggerVoiceInput("growth_output") }) {
                                Icon(Icons.Default.Mic, contentDescription = "语音输入", tint = IndigoPrimary)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        minLines = 2,
                        maxLines = 4
                    )

                    // 3. Exercise Record Input
                    OutlinedTextField(
                        value = exerciseRecord,
                        onValueChange = { exerciseRecord = it },
                        label = { Text("🏃 今日锻炼 / 运动打卡") },
                        placeholder = { Text("例如：晨跑5公里配速5'20\"、胸背力量训练45分钟、瑜伽拉伸...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("growth_exercise_input"),
                        trailingIcon = {
                            IconButton(onClick = { onTriggerVoiceInput("growth_exercise") }) {
                                Icon(Icons.Default.Mic, contentDescription = "语音输入", tint = TealSecondary)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        minLines = 2,
                        maxLines = 4
                    )

                    // 4. Wins and Notes Input
                    OutlinedTextField(
                        value = winsAndNotes,
                        onValueChange = { winsAndNotes = it },
                        label = { Text("🌟 进步与亮点心得 / 复盘") },
                        placeholder = { Text("今天比昨天进步了什么？有哪些值得赞许的坚持或需要反思之处？") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("growth_wins_input"),
                        trailingIcon = {
                            IconButton(onClick = { onTriggerVoiceInput("growth_wins") }) {
                                Icon(Icons.Default.Mic, contentDescription = "语音输入", tint = AmberTertiary)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        minLines = 2,
                        maxLines = 4
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Bottom Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("取消")
                    }

                    Button(
                        onClick = {
                            val score = when (selectedStatus) {
                                GrowthStatus.MILESTONE -> 5
                                GrowthStatus.GAINS -> 4
                                GrowthStatus.REST -> 2
                                GrowthStatus.SLACK -> 1
                            }
                            onSave(
                                dateString,
                                selectedStatus.name,
                                score,
                                studyRecord,
                                outputRecord,
                                exerciseRecord,
                                winsAndNotes
                            )
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_growth_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("保存打卡")
                    }
                }
            }
        }
    }
}

private data class GrowthStatusItem(
    val status: GrowthStatus,
    val title: String,
    val subtitle: String,
    val bgColor: Color,
    val textColor: Color,
    val borderColor: Color? = null
)
