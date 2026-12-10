package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Priority
import com.example.data.model.TaskItem
import com.example.data.model.TaskRepeatType
import com.example.ui.theme.*
import com.example.util.FileHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskItemCard(
    task: TaskItem,
    planTitle: String? = null,
    planEmoji: String? = null,
    onToggleComplete: () -> Unit,
    onToggleSubtask: (String) -> Unit = {},
    onToggleLockScreen: () -> Unit,
    onNextWeeklyCycle: () -> Unit = {},
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isCompleted = task.isCompleted
    val priority = task.getPriorityEnum()
    val priorityColor = when (priority) {
        Priority.HIGH -> PriorityHighColor
        Priority.MEDIUM -> PriorityMediumColor
        Priority.LOW -> PriorityLowColor
    }
    val repeatType = task.getRepeatTypeEnum()
    val isOverdue = task.isOverdue()
    val isDueSoon = task.isDueSoonOrOverdue()
    val countdownText = remember(task.dueDate, task.isCompleted) { task.formatDueCountdown() }
    val repeatReminderText = remember(
        task.repeatReminderEnabled,
        task.repeatType,
        task.repeatReminderDayOfWeek,
        task.repeatReminderHour,
        task.repeatReminderMinute
    ) { task.formatRepeatReminderText() }
    val isAutoPinnedNow = !task.showOnLockScreen && task.shouldDisplayOnLockScreen()

    val subtasks = remember(task.subtasksJson) { task.getSubtasks() }
    val doneSubtaskCount = remember(subtasks) { subtasks.count { it.isCompleted } }
    var subtasksExpanded by remember(task.id) { mutableStateOf(false) }

    val cardBorder = when {
        isOverdue -> BorderStroke(1.2.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f))
        isDueSoon -> BorderStroke(1.2.dp, AmberTertiary.copy(alpha = 0.7f))
        else -> null
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("task_item_card_${task.id}")
            .clickable { onEdit() },
        shape = RoundedCornerShape(16.dp),
        border = cardBorder,
        colors = CardDefaults.cardColors(
            containerColor = if (isCompleted)
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isCompleted) 0.dp else 1.5.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Checkbox(
                checked = isCompleted,
                onCheckedChange = { onToggleComplete() },
                colors = CheckboxDefaults.colors(
                    checkedColor = IndigoPrimary,
                    checkmarkColor = Color.White
                ),
                modifier = Modifier
                    .padding(end = 4.dp)
                    .testTag("task_complete_checkbox_${task.id}")
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (isCompleted) TextDecoration.LineThrough else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (task.description.isNotBlank()) {
                    Text(
                        text = task.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!planTitle.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(IndigoPrimary.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("task_plan_badge_${task.id}")
                        ) {
                            Text(
                                text = "${planEmoji ?: "📘"} $planTitle",
                                style = MaterialTheme.typography.labelSmall,
                                color = IndigoPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(IndigoPrimary.copy(alpha = 0.1f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "#${task.categoryTag}",
                            style = MaterialTheme.typography.labelSmall,
                            color = IndigoPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(priorityColor.copy(alpha = 0.15f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = priority.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = priorityColor,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    when (repeatType) {
                        TaskRepeatType.DAILY -> {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(TealSecondary.copy(alpha = 0.15f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .testTag("task_daily_badge_${task.id}")
                            ) {
                                Text(
                                    text = "🔄 每天打卡",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TealSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        TaskRepeatType.WEEKLY -> {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(TealSecondary.copy(alpha = 0.15f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .testTag("task_weekly_badge_${task.id}")
                            ) {
                                Text(
                                    text = "每周 · 第${task.cycleNumber}周",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TealSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        TaskRepeatType.NONE -> {}
                    }

                    if (task.streakCount > 0 && repeatType != TaskRepeatType.NONE) {
                        val unit = if (repeatType == TaskRepeatType.DAILY) "天" else "周"
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(AmberTertiary.copy(alpha = 0.18f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("task_streak_badge_${task.id}")
                        ) {
                            Text(
                                text = "🔥 连续${task.streakCount}$unit",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberTertiary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (repeatReminderText.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(AmberTertiary.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("task_repeat_reminder_badge_${task.id}")
                        ) {
                            Text(
                                text = "⏰ $repeatReminderText",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberTertiary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (countdownText != null) {
                        val badgeColor = if (isOverdue) MaterialTheme.colorScheme.error else AmberTertiary
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(badgeColor.copy(alpha = 0.16f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("task_countdown_badge_${task.id}")
                        ) {
                            Text(
                                text = countdownText,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (task.showOnLockScreen || isAutoPinnedNow) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (isAutoPinnedNow) AmberTertiary.copy(alpha = 0.16f)
                                    else TealSecondary.copy(alpha = 0.15f)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (isAutoPinnedNow) "临期浮窗" else "浮窗",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isAutoPinnedNow) AmberTertiary else TealSecondary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (task.dueDate != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = when {
                                    isOverdue -> MaterialTheme.colorScheme.error
                                    isDueSoon -> AmberTertiary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = FileHelper.formatDate(task.dueDate, "MM-dd HH:mm"),
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    isOverdue -> MaterialTheme.colorScheme.error
                                    isDueSoon -> AmberTertiary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }

                    if (task.hasReminder) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = "已设提醒",
                            tint = AmberTertiary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                // Expandable Subtasks Progress & Inline Checklist
                if (subtasks.isNotEmpty()) {
                    val subRatio = doneSubtaskCount.toFloat() / subtasks.size.toFloat()
                    val animatedSubRatio by animateFloatAsState(targetValue = subRatio, label = "sub_progress")
                    val allSubDone = doneSubtaskCount == subtasks.size

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (allSubDone) TealSecondary.copy(alpha = 0.12f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { subtasksExpanded = !subtasksExpanded }
                                .testTag("task_subtasks_toggle_${task.id}")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "子任务进度 $doneSubtaskCount/${subtasks.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (allSubDone) TealSecondary else IndigoPrimary
                                    )
                                    Icon(
                                        imageVector = if (subtasksExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = if (subtasksExpanded) "收起子任务" else "展开子任务",
                                        tint = if (allSubDone) TealSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { animatedSubRatio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp)),
                                    color = if (allSubDone) TealSecondary else IndigoPrimary,
                                    trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f),
                                    strokeCap = StrokeCap.Round
                                )
                            }
                        }

                        AnimatedVisibility(visible = subtasksExpanded) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    subtasks.forEach { sub ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { onToggleSubtask(sub.id) }
                                                .padding(vertical = 2.dp, horizontal = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(
                                                checked = sub.isCompleted,
                                                onCheckedChange = { onToggleSubtask(sub.id) },
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .testTag("task_card_subtask_check_${task.id}_${sub.id}")
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = sub.title,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (sub.isCompleted)
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                else MaterialTheme.colorScheme.onSurface,
                                                textDecoration = if (sub.isCompleted) TextDecoration.LineThrough else null,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (repeatType == TaskRepeatType.WEEKLY || task.isWeeklyTask) {
                    IconButton(
                        onClick = onNextWeeklyCycle,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("task_next_week_btn_${task.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Replay,
                            contentDescription = "布置新一周",
                            tint = TealSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onToggleLockScreen,
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("task_lockscreen_toggle_${task.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.ScreenLockPortrait,
                        contentDescription = if (task.showOnLockScreen) "移出锁屏浮窗" else "加入锁屏浮窗",
                        tint = when {
                            task.showOnLockScreen -> TealSecondary
                            isAutoPinnedNow -> AmberTertiary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("task_delete_btn_${task.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "删除任务",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
