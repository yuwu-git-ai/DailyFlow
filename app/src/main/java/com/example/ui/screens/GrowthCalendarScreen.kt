package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.GrowthLog
import com.example.data.model.GrowthStatus
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.TealSecondary
import com.example.ui.viewmodel.MainViewModel
import com.example.util.FileHelper
import java.util.Calendar

val ColorSlackRed = Color(0xFFEF4444)
val ColorRestWhite = Color(0xFFFFFFFF)
val ColorGainsGreen = Color(0xFF10B981)
val ColorMilestoneOrange = Color(0xFFF97316)

@Composable
fun GrowthCalendarScreen(
    viewModel: MainViewModel,
    onOpenGrowthEditDialog: (dateString: String, existingLog: GrowthLog?) -> Unit,
    modifier: Modifier = Modifier
) {
    val growthLogs by viewModel.allGrowthLogs.collectAsState()
    val allTasks by viewModel.allTasks.collectAsState()
    val allDiaries by viewModel.allDiaries.collectAsState()
    val allAccounting by viewModel.allAccountingRecords.collectAsState()

    // Current viewing calendar month
    val todayCal = remember { Calendar.getInstance() }
    val todayYear = todayCal.get(Calendar.YEAR)
    val todayMonth = todayCal.get(Calendar.MONTH) // 0-based
    val todayDay = todayCal.get(Calendar.DAY_OF_MONTH)
    val todayDateString = remember { FileHelper.getTodayDateString() }

    var selectedYear by remember { mutableStateOf(todayYear) }
    var selectedMonth by remember { mutableStateOf(todayMonth) } // 0-based
    var selectedDateString by remember { mutableStateOf(todayDateString) }

    // Map dateString to GrowthLog
    val growthMap = remember(growthLogs) {
        growthLogs.associateBy { it.dateString }
    }

    // Monthly stats
    val monthPrefix = String.format("%04d-%02d", selectedYear, selectedMonth + 1)
    val currentMonthLogs = remember(growthLogs, monthPrefix) {
        growthLogs.filter { it.dateString.startsWith(monthPrefix) }
    }

    val orangeMilestoneCount = currentMonthLogs.count { it.getGrowthStatus() == GrowthStatus.MILESTONE }
    val greenGainsCount = currentMonthLogs.count { it.getGrowthStatus() == GrowthStatus.GAINS }
    val whiteRestCount = currentMonthLogs.count { it.getGrowthStatus() == GrowthStatus.REST }
    val redSlackCount = currentMonthLogs.count { it.getGrowthStatus() == GrowthStatus.SLACK }

    // Calendar grid calculation
    val daysInMonth = remember(selectedYear, selectedMonth) {
        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, selectedYear)
        cal.set(Calendar.MONTH, selectedMonth)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    val firstDayOfWeek = remember(selectedYear, selectedMonth) {
        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, selectedYear)
        cal.set(Calendar.MONTH, selectedMonth)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        if (dow == Calendar.SUNDAY) 6 else dow - 2
    }

    // Selected day data
    val selectedGrowthLog = growthMap[selectedDateString]

    // Tasks completed on selected date
    val tasksOnSelectedDate = remember(allTasks, selectedDateString) {
        val cal = Calendar.getInstance()
        allTasks.filter { task ->
            if (task.completedAt != null) {
                cal.timeInMillis = task.completedAt
                val formatted = String.format(
                    "%04d-%02d-%02d",
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH) + 1,
                    cal.get(Calendar.DAY_OF_MONTH)
                )
                formatted == selectedDateString
            } else if (task.dueDate != null) {
                cal.timeInMillis = task.dueDate
                val formatted = String.format(
                    "%04d-%02d-%02d",
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH) + 1,
                    cal.get(Calendar.DAY_OF_MONTH)
                )
                formatted == selectedDateString
            } else false
        }
    }

    // Diary on selected date
    val diaryOnSelectedDate = remember(allDiaries, selectedDateString) {
        allDiaries.find { it.dateString == selectedDateString }
    }

    // Accounting records on selected date
    val accountingOnSelectedDate = remember(allAccounting, selectedDateString) {
        allAccounting.filter { it.dateString == selectedDateString }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    onOpenGrowthEditDialog(selectedDateString, selectedGrowthLog)
                },
                containerColor = ColorMilestoneOrange,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("add_growth_log_fab")
            ) {
                Icon(Icons.Default.Addchart, contentDescription = "记录当日成长", modifier = Modifier.size(28.dp))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "成长日历 · 努力热力图",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "四色一目了然：红懈怠 · 白休息 · 绿收获 · 橙特殊",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Monthly Highlights Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "📊 本月努力分布复盘 (${selectedYear}年${selectedMonth + 1}月)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StatusHighlightItem(
                            emoji = "🌟",
                            label = "特殊收获",
                            count = "$orangeMilestoneCount 天",
                            color = ColorMilestoneOrange
                        )
                        StatusHighlightItem(
                            emoji = "🌿",
                            label = "有收获",
                            count = "$greenGainsCount 天",
                            color = ColorGainsGreen
                        )
                        StatusHighlightItem(
                            emoji = "☕",
                            label = "休息休整",
                            count = "$whiteRestCount 天",
                            color = IndigoPrimary
                        )
                        StatusHighlightItem(
                            emoji = "🚨",
                            label = "懈怠警醒",
                            count = "$redSlackCount 天",
                            color = ColorSlackRed
                        )
                    }
                }
            }

            // Month Selector Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (selectedMonth == 0) {
                            selectedMonth = 11
                            selectedYear -= 1
                        } else {
                            selectedMonth -= 1
                        }
                    }
                ) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "上个月")
                }

                Text(
                    text = "${selectedYear}年 ${selectedMonth + 1}月",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                IconButton(
                    onClick = {
                        if (selectedMonth == 11) {
                            selectedMonth = 0
                            selectedYear += 1
                        } else {
                            selectedMonth += 1
                        }
                    }
                ) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "下个月")
                }
            }

            // Calendar Heatmap Grid Card (High Contrast)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Weekday headers (一 到 日)
                    val weekDays = listOf("一", "二", "三", "四", "五", "六", "日")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        weekDays.forEach { w ->
                            Text(
                                text = w,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Divider(thickness = 0.5.dp)

                    // Calendar Days Grid
                    val totalCells = firstDayOfWeek + daysInMonth
                    val rowsCount = (totalCells + 6) / 7

                    for (row in 0 until rowsCount) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            for (col in 0 until 7) {
                                val cellIndex = row * 7 + col
                                val dayNumber = cellIndex - firstDayOfWeek + 1

                                if (dayNumber in 1..daysInMonth) {
                                    val dateStr = String.format("%04d-%02d-%02d", selectedYear, selectedMonth + 1, dayNumber)
                                    val isToday = (selectedYear == todayYear && selectedMonth == todayMonth && dayNumber == todayDay)
                                    val isSelected = (dateStr == selectedDateString)
                                    val growth = growthMap[dateStr]

                                    // High-Contrast Color Mapping as requested:
                                    // 红色: 懈怠了
                                    // 白色: 休息
                                    // 绿色: 有收获
                                    // 橙色: 特殊意义、特殊收获
                                    val status = growth?.getGrowthStatus()

                                    val cellBgColor = when (status) {
                                        GrowthStatus.MILESTONE -> ColorMilestoneOrange  // 橙色
                                        GrowthStatus.GAINS -> ColorGainsGreen          // 绿色
                                        GrowthStatus.REST -> ColorRestWhite            // 白色
                                        GrowthStatus.SLACK -> ColorSlackRed            // 红色
                                        null -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    }

                                    val cellTextColor = when (status) {
                                        GrowthStatus.REST -> Color(0xFF0F172A)         // 深黑字配纯白背景
                                        GrowthStatus.MILESTONE, GrowthStatus.GAINS, GrowthStatus.SLACK -> Color.White // 白字配鲜艳纯色
                                        null -> MaterialTheme.colorScheme.onSurface
                                    }

                                    val cellBorder = when {
                                        isSelected -> Modifier.border(3.dp, IndigoPrimary, RoundedCornerShape(10.dp))
                                        isToday -> Modifier.border(2.dp, ColorMilestoneOrange, RoundedCornerShape(10.dp))
                                        status == GrowthStatus.REST -> Modifier.border(1.dp, Color(0xFF94A3B8), RoundedCornerShape(10.dp))
                                        else -> Modifier
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .padding(3.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(cellBgColor)
                                            .then(cellBorder)
                                            .clickable {
                                                selectedDateString = dateStr
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = "$dayNumber",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isSelected || isToday || status != null) FontWeight.ExtraBold else FontWeight.Normal,
                                                color = cellTextColor
                                            )
                                            if (status != null) {
                                                Text(
                                                    text = status.emoji,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 9.sp
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f).aspectRatio(1f).padding(3.dp))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Explicit 4-Color Legend Row (High Contrast)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendBadge(color = ColorRestWhite, borderColor = Color(0xFF94A3B8), label = "⚪ 休息", textColor = Color(0xFF0F172A))
                        LegendBadge(color = ColorSlackRed, label = "🔴 懈怠了")
                        LegendBadge(color = ColorGainsGreen, label = "🟢 有收获")
                        LegendBadge(color = ColorMilestoneOrange, label = "🟠 特殊收获")
                    }
                }
            }

            // Selected Day Inspection Section (点击具体日期查看当日做了什么)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("selected_day_detail_card"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Title Bar for Selected Date
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.EventNote, contentDescription = null, tint = IndigoPrimary)
                            Text(
                                text = "$selectedDateString 复盘详情",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (selectedGrowthLog != null) {
                            TextButton(
                                onClick = {
                                    onOpenGrowthEditDialog(selectedDateString, selectedGrowthLog)
                                }
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("修改记录")
                            }
                        }
                    }

                    // Content details
                    if (selectedGrowthLog != null) {
                        val status = selectedGrowthLog.getGrowthStatus()

                        val bannerBg = when (status) {
                            GrowthStatus.MILESTONE -> ColorMilestoneOrange
                            GrowthStatus.GAINS -> ColorGainsGreen
                            GrowthStatus.REST -> ColorRestWhite
                            GrowthStatus.SLACK -> ColorSlackRed
                        }

                        val bannerText = when (status) {
                            GrowthStatus.REST -> Color(0xFF0F172A)
                            else -> Color.White
                        }

                        // Status Banner
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = bannerBg),
                            border = if (status == GrowthStatus.REST) androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1)) else null
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(text = status.emoji, style = MaterialTheme.typography.headlineSmall)
                                    Column {
                                        Text(
                                            text = status.label,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = bannerText
                                        )
                                        Text(
                                            text = status.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = bannerText.copy(alpha = 0.9f)
                                        )
                                    }
                                }
                            }
                        }

                        // 1. Study Record
                        if (selectedGrowthLog.studyRecord.isNotBlank()) {
                            DayDetailRow(
                                icon = Icons.Default.School,
                                iconColor = IndigoPrimary,
                                title = "今日学习成果",
                                content = selectedGrowthLog.studyRecord
                            )
                        }

                        // 2. Output Record
                        if (selectedGrowthLog.outputRecord.isNotBlank()) {
                            DayDetailRow(
                                icon = Icons.Default.Work,
                                iconColor = TealSecondary,
                                title = "核心产出与工作成果",
                                content = selectedGrowthLog.outputRecord
                            )
                        }

                        // 3. Exercise Record
                        if (selectedGrowthLog.exerciseRecord.isNotBlank()) {
                            DayDetailRow(
                                icon = Icons.Default.FitnessCenter,
                                iconColor = Color(0xFFEF4444),
                                title = "锻炼打卡",
                                content = selectedGrowthLog.exerciseRecord
                            )
                        }

                        // 4. Wins and Notes
                        if (selectedGrowthLog.winsAndNotes.isNotBlank()) {
                            DayDetailRow(
                                icon = Icons.Default.Lightbulb,
                                iconColor = AmberTertiary,
                                title = "进步亮点与反思",
                                content = selectedGrowthLog.winsAndNotes
                            )
                        }
                    } else {
                        // Empty Growth Log for this day
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "该日尚未评定努力状态与记录成果",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    onOpenGrowthEditDialog(selectedDateString, null)
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ColorMilestoneOrange)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("立即记录该日成果与打分")
                            }
                        }
                    }

                    // Linked Tasks on this day
                    if (tasksOnSelectedDate.isNotEmpty()) {
                        Divider(thickness = 0.5.dp)
                        Text(
                            text = "📋 当日完成/待办任务 (${tasksOnSelectedDate.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = IndigoPrimary
                        )
                        tasksOnSelectedDate.forEach { task ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (task.isCompleted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (task.isCompleted) TealSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // Linked Diary on this day
                    if (diaryOnSelectedDate != null) {
                        Divider(thickness = 0.5.dp)
                        Text(
                            text = "📖 当日随心日记",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = TealSecondary
                        )
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "${diaryOnSelectedDate.getMoodEnum().emoji} ${diaryOnSelectedDate.title}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = diaryOnSelectedDate.content,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3
                                )
                            }
                        }
                    }

                    // Linked Accounting Records on this day
                    if (accountingOnSelectedDate.isNotEmpty()) {
                        Divider(thickness = 0.5.dp)
                        Text(
                            text = "💰 当日收支明细 (${accountingOnSelectedDate.size} 笔)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = AmberTertiary
                        )
                        accountingOnSelectedDate.forEach { rec ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${rec.getEmoji()} ${rec.category}${if (rec.note.isNotBlank()) " · ${rec.note}" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = rec.formattedAmount(withSymbol = true),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (rec.type == "INCOME") TealSecondary else ColorSlackRed
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(60.dp))
        }
    }
}

@Composable
fun DayDetailRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconColor: Color,
    title: String,
    content: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(iconColor.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp
            )
        }
    }
}

@Composable
fun StatusHighlightItem(emoji: String, label: String, count: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = emoji, style = MaterialTheme.typography.titleMedium)
        Text(
            text = count,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun LegendBadge(
    color: Color,
    label: String,
    borderColor: Color? = null,
    textColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
                .then(
                    if (borderColor != null) Modifier.border(1.dp, borderColor, RoundedCornerShape(3.dp)) else Modifier
                )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            fontWeight = FontWeight.Medium
        )
    }
}
