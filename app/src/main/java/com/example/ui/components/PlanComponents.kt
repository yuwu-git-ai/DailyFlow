package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.TaskItem
import com.example.data.model.TaskPlanEntity
import com.example.ui.screens.TaskItemCard
import com.example.ui.theme.*
import com.example.util.TagPrefs

data class PlanTaskGroups(
    val datedPending: List<TaskItem>,
    val undatedPending: List<TaskItem>,
    val completed: List<TaskItem>
) {
    val totalCount: Int get() = datedPending.size + undatedPending.size + completed.size
    val pendingCount: Int get() = datedPending.size + undatedPending.size
}

fun groupPlanTasks(tasks: List<TaskItem>): PlanTaskGroups {
    val datedPending = tasks
        .filter { !it.isCompleted && it.dueDate != null }
        .sortedBy { it.dueDate }
    val undatedPending = tasks
        .filter { !it.isCompleted && it.dueDate == null }
        .sortedByDescending { it.getPriorityEnum().level }
    val completed = tasks
        .filter { it.isCompleted }
        .sortedByDescending { it.completedAt ?: it.createdAt }
    return PlanTaskGroups(
        datedPending = datedPending,
        undatedPending = undatedPending,
        completed = completed
    )
}

@Composable
fun PlanCard(
    plan: TaskPlanEntity,
    planTasks: List<TaskItem>,
    onOpenPlan: () -> Unit,
    onEditPlan: () -> Unit,
    onDeletePlan: () -> Unit
) {
    val groups = remember(planTasks) { groupPlanTasks(planTasks) }
    val total = groups.totalCount
    val done = groups.completed.size
    val ratio = if (total > 0) done.toFloat() / total.toFloat() else 0f
    val nextUrgent = groups.datedPending.firstOrNull()
    val urgentText = nextUrgent?.formatDueCountdown()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("plan_card_${plan.id}")
            .clickable { onOpenPlan() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(IndigoPrimary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = plan.emoji, fontSize = 22.sp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = plan.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "#${plan.categoryTag}",
                                style = MaterialTheme.typography.labelSmall,
                                color = IndigoPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (urgentText != null && nextUrgent.isDueSoonOrOverdue()) {
                                val badgeColor = if (nextUrgent.isOverdue()) MaterialTheme.colorScheme.error else AmberTertiary
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = badgeColor.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = "最近截止：$urgentText",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeColor,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = onEditPlan,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("plan_edit_btn_${plan.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "编辑大计划",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDeletePlan,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("plan_delete_btn_${plan.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "删除大计划",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (plan.description.isNotBlank()) {
                Text(
                    text = plan.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (total == 0) "尚未添加下属任务 · 点击进入总览"
                        else "总进度 $done/$total · 有截止日 ${groups.datedPending.size} · 无截止日 ${groups.undatedPending.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${(ratio * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = IndigoPrimary
                    )
                }
                LinearProgressIndicator(
                    progress = { ratio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (total > 0 && done == total) TealSecondary else IndigoPrimary,
                    trackColor = IndigoPrimary.copy(alpha = 0.14f),
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
fun PlanDetailOverviewContent(
    plan: TaskPlanEntity,
    planTasks: List<TaskItem>,
    onBack: () -> Unit,
    onEditPlan: () -> Unit,
    onAddTaskUnderPlan: () -> Unit,
    onToggleComplete: (TaskItem) -> Unit,
    onToggleSubtask: (TaskItem, String) -> Unit,
    onToggleLockScreen: (TaskItem) -> Unit,
    onNextWeeklyCycle: (TaskItem) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    onDeleteTask: (TaskItem) -> Unit
) {
    BackHandler { onBack() }

    val groups = remember(planTasks) { groupPlanTasks(planTasks) }
    val total = groups.totalCount
    val done = groups.completed.size
    val ratio = if (total > 0) done.toFloat() / total.toFloat() else 0f
    var completedExpanded by remember(plan.id) { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("plan_detail_list"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top back + edit bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onBack,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("plan_detail_back_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回大计划列表")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("返回全部计划", fontWeight = FontWeight.SemiBold)
                }

                FilledTonalButton(
                    onClick = onEditPlan,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("plan_detail_edit_btn")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("编辑计划", fontSize = 12.sp)
                }
            }
        }

        // Plan Hero Summary Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("plan_detail_header_card"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    IndigoPrimary.copy(alpha = 0.13f),
                                    TealSecondary.copy(alpha = 0.08f)
                                )
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(plan.emoji, fontSize = 26.sp)
                                }
                                Column {
                                    Text(
                                        text = plan.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "#${plan.categoryTag} · 共 $total 项任务",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = IndigoPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(56.dp)
                            ) {
                                CircularProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier.fillMaxSize(),
                                    color = if (total > 0 && done == total) TealSecondary else IndigoPrimary,
                                    trackColor = IndigoPrimary.copy(alpha = 0.2f),
                                    strokeWidth = 5.dp,
                                    strokeCap = StrokeCap.Round
                                )
                                Text(
                                    text = "$done/$total",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = IndigoPrimary
                                )
                            }
                        }

                        if (plan.description.isNotBlank()) {
                            Text(
                                text = plan.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PlanStatPill(
                                label = "有截止日",
                                count = groups.datedPending.size,
                                color = AmberTertiary,
                                modifier = Modifier.weight(1f)
                            )
                            PlanStatPill(
                                label = "无截止待定",
                                count = groups.undatedPending.size,
                                color = IndigoPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            PlanStatPill(
                                label = "已完成",
                                count = groups.completed.size,
                                color = TealSecondary,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Button(
                            onClick = onAddTaskUnderPlan,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 46.dp)
                                .testTag("plan_add_task_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("在此计划下新建任务（考试 / 报告 / 作业）")
                        }
                    }
                }
            }
        }

        if (total == 0) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "还没有关联任务",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "学期初老师预告的小组作业、课程报告、考试或长期习惯都可以先建进来，方便统一总览。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            // Section 1: Dated Pending Tasks
            item {
                PlanSectionHeader(
                    title = "有截止日待办",
                    count = groups.datedPending.size,
                    icon = Icons.Default.Event,
                    accentColor = AmberTertiary,
                    tag = "plan_section_dated"
                )
            }
            if (groups.datedPending.isEmpty()) {
                item {
                    PlanSectionEmptyHint("暂无带明确截止时间的待办任务")
                }
            } else {
                items(groups.datedPending, key = { "dated_${it.id}" }) { task ->
                    TaskItemCard(
                        task = task,
                        onToggleComplete = { onToggleComplete(task) },
                        onToggleSubtask = { subId -> onToggleSubtask(task, subId) },
                        onToggleLockScreen = { onToggleLockScreen(task) },
                        onNextWeeklyCycle = { onNextWeeklyCycle(task) },
                        onEdit = { onEditTask(task) },
                        onDelete = { onDeleteTask(task) }
                    )
                }
            }

            // Section 2: Undated Pending Tasks
            item {
                PlanSectionHeader(
                    title = "无截止日待定",
                    count = groups.undatedPending.size,
                    icon = Icons.Default.Explore,
                    accentColor = IndigoPrimary,
                    tag = "plan_section_undated"
                )
            }
            if (groups.undatedPending.isEmpty()) {
                item {
                    PlanSectionEmptyHint("暂无未定截止时间的待定任务")
                }
            } else {
                items(groups.undatedPending, key = { "undated_${it.id}" }) { task ->
                    TaskItemCard(
                        task = task,
                        onToggleComplete = { onToggleComplete(task) },
                        onToggleSubtask = { subId -> onToggleSubtask(task, subId) },
                        onToggleLockScreen = { onToggleLockScreen(task) },
                        onNextWeeklyCycle = { onNextWeeklyCycle(task) },
                        onEdit = { onEditTask(task) },
                        onDelete = { onDeleteTask(task) }
                    )
                }
            }

            // Section 3: Completed Tasks (Collapsible)
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = TealSecondary.copy(alpha = 0.1f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { completedExpanded = !completedExpanded }
                        .testTag("plan_section_completed_toggle")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = TealSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "已完成 (${groups.completed.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TealSecondary
                            )
                        }
                        Icon(
                            imageVector = if (completedExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (completedExpanded) "收起已完成" else "展开已完成",
                            tint = TealSecondary
                        )
                    }
                }
            }
            if (completedExpanded) {
                if (groups.completed.isEmpty()) {
                    item {
                        PlanSectionEmptyHint("还没有已完成的任务，加油！")
                    }
                } else {
                    items(groups.completed, key = { "done_${it.id}" }) { task ->
                        TaskItemCard(
                            task = task,
                            onToggleComplete = { onToggleComplete(task) },
                            onToggleSubtask = { subId -> onToggleSubtask(task, subId) },
                            onToggleLockScreen = { onToggleLockScreen(task) },
                            onNextWeeklyCycle = { onNextWeeklyCycle(task) },
                            onEdit = { onEditTask(task) },
                            onDelete = { onDeleteTask(task) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanStatPill(
    label: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.14f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.titleSmall,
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
}

@Composable
private fun PlanSectionHeader(
    title: String,
    count: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = "$title ($count)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
private fun PlanSectionEmptyHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 26.dp, bottom = 4.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanEditDialog(
    plan: TaskPlanEntity? = null,
    availableTags: List<String>,
    onDismiss: () -> Unit,
    onSave: (title: String, description: String, emoji: String, categoryTag: String) -> Unit
) {
    var title by remember { mutableStateOf(plan?.title ?: "") }
    var description by remember { mutableStateOf(plan?.description ?: "") }
    var emoji by remember { mutableStateOf(plan?.emoji ?: "📘") }
    var categoryTag by remember { mutableStateOf(plan?.categoryTag ?: "学习") }

    val emojiChoices = listOf("📘", "📐", "🌍", "💻", "🧪", "📖", "🏃", "🎯")
    val tagChoices = remember(availableTags, categoryTag) {
        (TagPrefs.BUILTIN_TASK_TAGS + availableTags + listOf(categoryTag))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .testTag("plan_edit_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (plan == null) "新建课程 / 大计划" else "编辑课程 / 大计划",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("计划 / 课程名称 *") },
                    placeholder = { Text("例如：软件工程期末项目 / 每日健康习惯") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("plan_title_input"),
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("目标说明 / 老师要求 (可选)") },
                    placeholder = { Text("例如：本学期包含小组展示、实验报告与期末笔试") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("plan_desc_input"),
                    shape = RoundedCornerShape(12.dp)
                )

                Text(
                    text = "选择图标",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    emojiChoices.forEach { item ->
                        FilterChip(
                            selected = emoji == item,
                            onClick = { emoji = item },
                            label = { Text(item, fontSize = 18.sp) }
                        )
                    }
                }

                Text(
                    text = "关联默认科目 / 标签",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tagChoices.forEach { tag ->
                        FilterChip(
                            selected = categoryTag == tag,
                            onClick = { categoryTag = tag },
                            label = { Text(tag) }
                        )
                    }
                }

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
                            if (title.isNotBlank()) {
                                onSave(title.trim(), description.trim(), emoji, categoryTag)
                                onDismiss()
                            }
                        },
                        enabled = title.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("plan_save_btn"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("保存计划")
                    }
                }
            }
        }
    }
}
