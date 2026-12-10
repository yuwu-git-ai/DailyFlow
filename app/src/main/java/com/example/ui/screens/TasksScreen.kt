package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.TaskItem
import com.example.data.model.TaskPlanEntity
import com.example.data.model.TaskRepeatType
import com.example.lockscreen.LockScreenTaskManager
import com.example.ui.components.PlanCard
import com.example.ui.components.PlanDetailOverviewContent
import com.example.ui.components.PlanEditDialog
import com.example.ui.components.showDateTimePicker
import com.example.ui.theme.*
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.TaskDateFilter
import com.example.ui.viewmodel.TaskStatusFilter
import com.example.util.FileHelper

private enum class TasksViewMode {
    TODO,
    PLANS
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasksScreen(
    viewModel: MainViewModel,
    onAddNewTask: (planId: Long, defaultTag: String?) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    onPreviewLockScreenOverlay: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tasks by viewModel.filteredTasks.collectAsState()
    val allTasks by viewModel.allTasks.collectAsState()
    val allPlans by viewModel.allPlans.collectAsState()
    val dateFilter by viewModel.dateFilter.collectAsState()
    val statusFilter by viewModel.statusFilter.collectAsState()
    val selectedTag by viewModel.selectedTag.collectAsState()
    val availableTags by viewModel.availableTags.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val lockScreenEnabled by viewModel.lockScreenTaskEnabled.collectAsState()

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var viewMode by remember { mutableStateOf(TasksViewMode.TODO) }
    var selectedPlanId by remember { mutableStateOf<Long?>(null) }
    var showPlanEditDialog by remember { mutableStateOf(false) }
    var editingPlan by remember { mutableStateOf<TaskPlanEntity?>(null) }
    var pendingDeletePlan by remember { mutableStateOf<TaskPlanEntity?>(null) }

    var showSearch by remember { mutableStateOf(false) }
    var showPermissionGuideDialog by remember { mutableStateOf(false) }
    var showWeeklyBatchDialog by remember { mutableStateOf(false) }
    var pendingSingleWeeklyResetTask by remember { mutableStateOf<TaskItem?>(null) }
    var pendingDeleteTask by remember { mutableStateOf<TaskItem?>(null) }
    var hasNotifPerm by remember { mutableStateOf(LockScreenTaskManager.hasNotificationPermission(context)) }
    var hasFullScreenPerm by remember { mutableStateOf(LockScreenTaskManager.canUseFullScreenIntent(context)) }
    val hasLockScreenPerms = hasNotifPerm && hasFullScreenPerm

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPerm = LockScreenTaskManager.hasNotificationPermission(context)
                hasFullScreenPerm = LockScreenTaskManager.canUseFullScreenIntent(context)
                viewModel.refreshDailyRecurringTasksIfNeeded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val plansById = remember(allPlans) { allPlans.associateBy { it.id } }
    val selectedPlan = remember(allPlans, selectedPlanId) {
        selectedPlanId?.let { id -> allPlans.firstOrNull { it.id == id } }
    }

    if (viewMode == TasksViewMode.PLANS && selectedPlan == null && selectedPlanId != null) {
        LaunchedEffect(selectedPlanId, allPlans) {
            selectedPlanId = null
        }
    }

    if (viewMode == TasksViewMode.PLANS && selectedPlan == null) {
        BackHandler {
            viewMode = TasksViewMode.TODO
        }
    }

    val lockScreenRemainingCount = remember(allTasks) {
        allTasks.count { it.shouldDisplayOnLockScreen() }
    }
    val nonLockScreenRemainingCount = remember(allTasks) {
        allTasks.count { !it.isCompleted && !it.shouldDisplayOnLockScreen() }
    }
    val dueSoonCount = remember(allTasks) {
        allTasks.count { it.isDueSoonOrOverdue() }
    }
    val completedCount = remember(allTasks) { allTasks.count { it.isCompleted } }
    val weeklyTasks = remember(allTasks) {
        allTasks.filter { it.getRepeatTypeEnum() == TaskRepeatType.WEEKLY || it.isWeeklyTask }
    }
    val dailyTasks = remember(allTasks) {
        allTasks.filter { it.getRepeatTypeEnum() == TaskRepeatType.DAILY }
    }
    val completedWeeklyCount = remember(weeklyTasks) { weeklyTasks.count { it.isCompleted } }
    val completedDailyCount = remember(dailyTasks) { dailyTasks.count { it.isCompleted } }
    val totalCount = allTasks.size
    val completionRatio = if (totalCount > 0) completedCount.toFloat() / totalCount else 0f
    val animatedProgress by animateFloatAsState(targetValue = completionRatio, label = "progress")

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            if (viewMode == TasksViewMode.PLANS && selectedPlan == null) {
                ExtendedFloatingActionButton(
                    onClick = {
                        editingPlan = null
                        showPlanEditDialog = true
                    },
                    containerColor = IndigoPrimary,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("tasks_add_plan_btn")
                ) {
                    Icon(Icons.Default.CreateNewFolder, contentDescription = "新建大计划")
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("新建大计划", fontWeight = FontWeight.SemiBold)
                }
            } else {
                FloatingActionButton(
                    onClick = {
                        if (selectedPlan != null) {
                            onAddNewTask(selectedPlan.id, selectedPlan.categoryTag)
                        } else {
                            onAddNewTask(0L, null)
                        }
                    },
                    containerColor = IndigoPrimary,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("add_task_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "新建任务", modifier = Modifier.size(28.dp))
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Top Mode Segmented Switcher (unless inside Plan detail overview)
            if (selectedPlan == null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (viewMode == TasksViewMode.TODO) "每日任务清单" else "课程与大计划",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = if (viewMode == TasksViewMode.TODO) {
                                    FileHelper.formatDate(System.currentTimeMillis(), "MM月dd日 EEEE")
                                } else {
                                    "按课程或长期目标总览有截止日、待定与已完成任务"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (viewMode == TasksViewMode.TODO) {
                            IconButton(
                                onClick = { showSearch = !showSearch },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            ) {
                                Icon(
                                    imageVector = if (showSearch) Icons.Default.Close else Icons.Default.Search,
                                    contentDescription = "搜索任务",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = viewMode == TasksViewMode.TODO,
                            onClick = {
                                viewMode = TasksViewMode.TODO
                                selectedPlanId = null
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Checklist,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("每日待办 (${allTasks.count { !it.isCompleted }})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = IndigoPrimary,
                                selectedLabelColor = Color.White,
                                selectedLeadingIconColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tasks_view_mode_todo")
                        )
                        FilterChip(
                            selected = viewMode == TasksViewMode.PLANS,
                            onClick = { viewMode = TasksViewMode.PLANS },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.FolderSpecial,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("大计划 (${allPlans.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = IndigoPrimary,
                                selectedLabelColor = Color.White,
                                selectedLeadingIconColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tasks_view_mode_plans")
                        )
                    }
                }
            }

            if (viewMode == TasksViewMode.PLANS) {
                if (selectedPlan != null) {
                    val planTasks = remember(allTasks, selectedPlan.id) {
                        allTasks.filter { it.planId == selectedPlan.id }
                    }
                    PlanDetailOverviewContent(
                        plan = selectedPlan,
                        planTasks = planTasks,
                        onBack = { selectedPlanId = null },
                        onEditPlan = {
                            editingPlan = selectedPlan
                            showPlanEditDialog = true
                        },
                        onAddTaskUnderPlan = {
                            onAddNewTask(selectedPlan.id, selectedPlan.categoryTag)
                        },
                        onToggleComplete = { viewModel.toggleTaskCompletion(it) },
                        onToggleSubtask = { t, subId -> viewModel.toggleTaskSubtask(t, subId) },
                        onToggleLockScreen = { viewModel.toggleTaskShowOnLockScreen(it) },
                        onNextWeeklyCycle = { pendingSingleWeeklyResetTask = it },
                        onEditTask = onEditTask,
                        onDeleteTask = { pendingDeleteTask = it }
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("plans_list"),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (allPlans.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = IndigoPrimary.copy(alpha = 0.08f)
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(64.dp)
                                                .clip(CircleShape)
                                                .background(IndigoPrimary.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.School,
                                                contentDescription = null,
                                                tint = IndigoPrimary,
                                                modifier = Modifier.size(34.dp)
                                            )
                                        }
                                        Text(
                                            text = "创建第一个课程 / 大计划",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "把学期初老师布置的小组作业、课程报告、考试节点或每日运动阅读习惯归入同一个计划，点开即可总览进度。",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Button(
                                            onClick = {
                                                editingPlan = null
                                                showPlanEditDialog = true
                                            },
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("新建大计划")
                                        }
                                    }
                                }
                            }
                        } else {
                            items(allPlans, key = { it.id }) { plan ->
                                val planTasks = remember(allTasks, plan.id) {
                                    allTasks.filter { it.planId == plan.id }
                                }
                                PlanCard(
                                    plan = plan,
                                    planTasks = planTasks,
                                    onOpenPlan = { selectedPlanId = plan.id },
                                    onEditPlan = {
                                        editingPlan = plan
                                        showPlanEditDialog = true
                                    },
                                    onDeletePlan = { pendingDeletePlan = plan }
                                )
                            }
                        }
                    }
                }
            } else {
                // Todo list view
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Search bar
                    item {
                        AnimatedVisibility(visible = showSearch) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { viewModel.setSearchQuery(it) },
                                placeholder = { Text("搜索任务名称、备注或标签...") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = null, tint = IndigoPrimary)
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                            Icon(Icons.Default.Clear, contentDescription = "清除搜索")
                                        }
                                    }
                                }
                            )
                        }
                    }

                    // Lock-Screen Task Board Quick Control Bar
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = if (lockScreenEnabled) IndigoPrimary.copy(alpha = 0.1f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (lockScreenEnabled) Icons.Default.ScreenLockPortrait else Icons.Default.MobileOff,
                                        contentDescription = null,
                                        tint = if (lockScreenEnabled) IndigoPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "锁屏任务浮窗",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (lockScreenEnabled) "已开启 · 展示勾选及临期自动推送待办" else "可随时开关，在锁屏查看与加任务",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (lockScreenEnabled && !hasLockScreenPerms) {
                                        TextButton(
                                            onClick = { showPermissionGuideDialog = true },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("tasks_lockscreen_perm_btn")
                                        ) {
                                            Text("去授权", fontSize = 12.sp, color = AmberTertiary)
                                        }
                                    }
                                    if (lockScreenEnabled) {
                                        TextButton(
                                            onClick = onPreviewLockScreenOverlay,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("tasks_preview_lockscreen_btn")
                                        ) {
                                            Text("预览", fontSize = 12.sp)
                                        }
                                    }
                                    Switch(
                                        checked = lockScreenEnabled,
                                        onCheckedChange = { enabled ->
                                            viewModel.setLockScreenTaskEnabled(enabled)
                                            if (enabled && LockScreenTaskManager.needsAnyLockScreenPermission(context)) {
                                                showPermissionGuideDialog = true
                                            }
                                        },
                                        modifier = Modifier.testTag("tasks_lockscreen_switch")
                                    )
                                }
                            }
                        }
                    }

                    // Daily Habits & Weekly Recurring Quick Control Bar
                    if (dailyTasks.isNotEmpty()) {
                        item {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tasks_daily_habit_bar"),
                                shape = RoundedCornerShape(14.dp),
                                color = AmberTertiary.copy(alpha = 0.1f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.LocalFireDepartment,
                                            contentDescription = null,
                                            tint = AmberTertiary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                        Column {
                                            Text(
                                                text = "每日习惯打卡 (今日 $completedDailyCount/${dailyTasks.size})",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "跨天零点自动重置未完成，连续打卡累计连击天数",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (weeklyTasks.isNotEmpty()) {
                        item {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tasks_weekly_bar"),
                                shape = RoundedCornerShape(16.dp),
                                color = TealSecondary.copy(alpha = 0.1f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Repeat,
                                            contentDescription = null,
                                            tint = TealSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column {
                                            Text(
                                                text = "每周循环作业 (${weeklyTasks.size} 项)",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = if (completedWeeklyCount > 0)
                                                    "已完成 $completedWeeklyCount 项 · 支持按科目批量布置新一周"
                                                else "点击任务右侧 ↻ 或「布置新一周」可按科重置并改本周要求",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    FilledTonalButton(
                                        onClick = { showWeeklyBatchDialog = true },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("tasks_weekly_batch_btn")
                                    ) {
                                        Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("布置新一周", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    // Progress Hero Card (Lock-screen vs Non-lock-screen remaining counts)
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tasks_progress_card"),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                IndigoPrimary.copy(alpha = 0.12f),
                                                TealSecondary.copy(alpha = 0.08f)
                                            )
                                        )
                                    )
                                    .padding(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = IndigoPrimary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = "未完成待办分布",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = IndigoPrimary.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = "浮窗任务还剩 $lockScreenRemainingCount 项未完成",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = IndigoPrimary,
                                                modifier = Modifier
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                                    .testTag("tasks_lockscreen_remaining_text")
                                            )
                                        }

                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                            ) {
                                                Text(
                                                    text = "非浮窗还剩 $nonLockScreenRemainingCount 项",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier
                                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                                        .testTag("tasks_non_lockscreen_remaining_text")
                                                )
                                            }

                                            if (dueSoonCount > 0) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = AmberTertiary.copy(alpha = 0.18f)
                                                ) {
                                                    Text(
                                                        text = "临近截止 $dueSoonCount",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = AmberTertiary,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.size(64.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            progress = { animatedProgress },
                                            modifier = Modifier.fillMaxSize(),
                                            color = IndigoPrimary,
                                            trackColor = IndigoPrimary.copy(alpha = 0.2f),
                                            strokeWidth = 6.dp,
                                            strokeCap = StrokeCap.Round
                                        )
                                        Text(
                                            text = "${(completionRatio * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = IndigoPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Date Filters Row (今天, 明天, 未来, 全部)
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TaskDateFilter.values().forEach { filter ->
                                val isSelected = dateFilter == filter
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.setDateFilter(filter) },
                                    label = { Text(filter.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = IndigoPrimary,
                                        selectedLabelColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Tags Horizontal Scroll
                    item {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                FilterChip(
                                    selected = selectedTag == null,
                                    onClick = { viewModel.setSelectedTag(null) },
                                    label = { Text("全部标签") },
                                    shape = RoundedCornerShape(8.dp)
                                )
                            }
                            items(availableTags) { tag ->
                                val isSelected = selectedTag == tag
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.setSelectedTag(if (isSelected) null else tag) },
                                    label = { Text(tag) },
                                    shape = RoundedCornerShape(8.dp)
                                )
                            }
                        }
                    }

                    // Status Filter Tabs (全部, 进行中, 已完成)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TaskStatusFilter.values().forEach { status ->
                                    val isSelected = statusFilter == status
                                    Text(
                                        text = status.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) IndigoPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .clickable { viewModel.setStatusFilter(status) }
                                            .padding(vertical = 4.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = "${tasks.size} 项任务",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            HorizontalDivider(thickness = 0.5.dp)
                        }
                    }

                    // Task Items or Empty State inside the same unified LazyColumn
                    if (tasks.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 40.dp, horizontal = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.TaskAlt,
                                            contentDescription = null,
                                            tint = IndigoPrimary,
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }
                                    Text(
                                        text = "暂无匹配的任务",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "点击右下角按钮添加新待办，也可切换顶部「大计划」按课程管理长期任务",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(tasks, key = { it.id }) { task ->
                            val linkedPlan = if (task.planId > 0L) plansById[task.planId] else null
                            TaskItemCard(
                                task = task,
                                planTitle = linkedPlan?.title,
                                planEmoji = linkedPlan?.emoji,
                                onToggleComplete = { viewModel.toggleTaskCompletion(task) },
                                onToggleSubtask = { subtaskId -> viewModel.toggleTaskSubtask(task, subtaskId) },
                                onToggleLockScreen = { viewModel.toggleTaskShowOnLockScreen(task) },
                                onNextWeeklyCycle = { pendingSingleWeeklyResetTask = task },
                                onEdit = { onEditTask(task) },
                                onDelete = { pendingDeleteTask = task }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPlanEditDialog) {
        PlanEditDialog(
            plan = editingPlan,
            availableTags = availableTags,
            onDismiss = {
                showPlanEditDialog = false
                editingPlan = null
            },
            onSave = { title, description, emoji, tag ->
                viewModel.savePlan(
                    id = editingPlan?.id ?: 0L,
                    title = title,
                    description = description,
                    emoji = emoji,
                    categoryTag = tag
                )
            }
        )
    }

    pendingDeletePlan?.let { planToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeletePlan = null },
            title = { Text("删除大计划？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "确定删除计划「${planToDelete.title}」吗？其下属待办任务不会被删除，仅会解除计划关联并保留在任务清单中。",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deletePlan(planToDelete)
                        if (selectedPlanId == planToDelete.id) {
                            selectedPlanId = null
                        }
                        pendingDeletePlan = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("plan_confirm_delete_btn")
                ) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePlan = null }) {
                    Text("取消")
                }
            }
        )
    }

    pendingSingleWeeklyResetTask?.let { taskToReset ->
        val weekMillis = 7L * 24L * 60L * 60L * 1000L
        var editedDesc by remember(taskToReset.id) { mutableStateOf(taskToReset.description) }
        var editedDueDate by remember(taskToReset.id) {
            mutableStateOf(taskToReset.dueDate?.let { it + weekMillis })
        }
        val subtaskCount = remember(taskToReset.subtasksJson) { taskToReset.getSubtasks().size }

        AlertDialog(
            onDismissRequest = { pendingSingleWeeklyResetTask = null },
            title = {
                Text(
                    text = "开启「${taskToReset.title}」第 ${taskToReset.cycleNumber + 1} 周",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = buildString {
                            append("将任务重置为未完成、周次 +1")
                            if (subtaskCount > 0) {
                                append("，并将 $subtaskCount 项子任务全部重置为未完成")
                            }
                            append("。")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = editedDesc,
                        onValueChange = { editedDesc = it },
                        label = { Text("新一周备注 / 作业范围") },
                        placeholder = { Text("例如：第 4 章课后题 1~12 题") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("single_weekly_reset_desc_input"),
                        shape = RoundedCornerShape(12.dp),
                        minLines = 2,
                        maxLines = 4
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (editedDueDate != null)
                                    "新截止时间：${FileHelper.formatDate(editedDueDate!!, "yyyy-MM-dd HH:mm")}"
                                else "新截止时间：未设置",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (editedDueDate != null) IndigoPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        showDateTimePicker(context, editedDueDate ?: System.currentTimeMillis()) {
                                            editedDueDate = it
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(if (editedDueDate == null) "设截止日" else "改日期", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        editedDueDate = (editedDueDate ?: System.currentTimeMillis()) + weekMillis
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("+7天", fontSize = 12.sp)
                                }
                                if (editedDueDate != null) {
                                    TextButton(
                                        onClick = { editedDueDate = null },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text("清除", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.startNextCycleWithEdits(
                            listOf(
                                MainViewModel.WeeklyResetRequest(
                                    task = taskToReset,
                                    newDescription = editedDesc,
                                    newDueDate = editedDueDate
                                )
                            )
                        )
                        pendingSingleWeeklyResetTask = null
                        android.widget.Toast.makeText(
                            context,
                            "「${taskToReset.title}」已开启第 ${taskToReset.cycleNumber + 1} 周",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.testTag("single_weekly_reset_confirm_btn")
                ) {
                    Text("确认布置新一周")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingSingleWeeklyResetTask = null }) {
                    Text("取消")
                }
            }
        )
    }

    if (showWeeklyBatchDialog && weeklyTasks.isNotEmpty()) {
        val weekMillis = 7L * 24L * 60L * 60L * 1000L
        val selectedIds = remember(weeklyTasks) {
            val defaultSelection = weeklyTasks.filter { it.isCompleted }.map { it.id }.ifEmpty {
                weeklyTasks.map { it.id }
            }
            mutableStateMapOf<Long, Boolean>().apply {
                weeklyTasks.forEach { t -> put(t.id, defaultSelection.contains(t.id)) }
            }
        }
        val editedDescMap = remember(weeklyTasks) {
            mutableStateMapOf<Long, String>().apply {
                weeklyTasks.forEach { t -> put(t.id, t.description) }
            }
        }
        val editedDueMap = remember(weeklyTasks) {
            mutableStateMapOf<Long, Long?>().apply {
                weeklyTasks.forEach { t -> put(t.id, t.dueDate?.let { it + weekMillis }) }
            }
        }
        val expandedEditIds = remember(weeklyTasks) { mutableStateMapOf<Long, Boolean>() }
        val subjects = remember(weeklyTasks) {
            weeklyTasks.map { it.categoryTag.trim().ifBlank { "未分类" } }.distinct()
        }

        AlertDialog(
            onDismissRequest = { showWeeklyBatchDialog = false },
            title = { Text("按科目布置新一周作业", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "点击科目胶囊可一键全选/取消整科作业；选中后可顺手修改本周备注与截止日（含子任务将自动重置为未完成）：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val allSelected = weeklyTasks.all { selectedIds[it.id] == true }
                        FilterChip(
                            selected = allSelected,
                            onClick = {
                                val target = !allSelected
                                weeklyTasks.forEach { selectedIds[it.id] = target }
                            },
                            label = { Text("全部 (${weeklyTasks.size})", fontSize = 11.sp) },
                            modifier = Modifier.testTag("weekly_batch_subject_all")
                        )
                        subjects.forEach { subject ->
                            val tasksInSubject = weeklyTasks.filter {
                                it.categoryTag.trim().ifBlank { "未分类" } == subject
                            }
                            val allSubjectSelected = tasksInSubject.isNotEmpty() &&
                                tasksInSubject.all { selectedIds[it.id] == true }
                            FilterChip(
                                selected = allSubjectSelected,
                                onClick = {
                                    val target = !allSubjectSelected
                                    tasksInSubject.forEach { selectedIds[it.id] = target }
                                },
                                label = { Text("#$subject (${tasksInSubject.size})", fontSize = 11.sp) },
                                modifier = Modifier.testTag("weekly_batch_subject_chip_$subject")
                            )
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .heightIn(max = 310.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        weeklyTasks.forEach { wt ->
                            val checked = selectedIds[wt.id] == true
                            val isInlineEditing = expandedEditIds[wt.id] == true
                            val subCount = wt.getSubtasks().size
                            val currentDue = editedDueMap[wt.id]

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (checked)
                                    TealSecondary.copy(alpha = 0.08f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedIds[wt.id] = !checked },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = { selectedIds[wt.id] = it }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = wt.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = buildString {
                                                    append("#${wt.categoryTag} · 第${wt.cycleNumber}周")
                                                    if (subCount > 0) append(" · ${subCount}子任务")
                                                    append(if (wt.isCompleted) " · 已完成" else " · 进行中")
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (wt.isCompleted) TealSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (checked) {
                                            TextButton(
                                                onClick = { expandedEditIds[wt.id] = !isInlineEditing },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                                modifier = Modifier.testTag("weekly_batch_edit_toggle_${wt.id}")
                                            ) {
                                                Text(if (isInlineEditing) "收起" else "改要求", fontSize = 11.sp)
                                            }
                                        }
                                    }

                                    AnimatedVisibility(visible = checked && isInlineEditing) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = editedDescMap[wt.id] ?: "",
                                                onValueChange = { editedDescMap[wt.id] = it },
                                                label = { Text("本周新备注 / 作业范围", fontSize = 12.sp) },
                                                singleLine = false,
                                                maxLines = 3,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("weekly_batch_desc_input_${wt.id}"),
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (currentDue != null)
                                                        "截止：${FileHelper.formatDate(currentDue, "MM-dd HH:mm")}"
                                                    else "未设截止日",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = IndigoPrimary
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    TextButton(
                                                        onClick = {
                                                            showDateTimePicker(context, currentDue ?: System.currentTimeMillis()) {
                                                                editedDueMap[wt.id] = it
                                                            }
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                                    ) {
                                                        Text("改截止日", fontSize = 11.sp)
                                                    }
                                                    if (currentDue != null) {
                                                        TextButton(
                                                            onClick = { editedDueMap[wt.id] = null },
                                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                                        ) {
                                                            Text("清除", fontSize = 11.sp)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                val chosen = weeklyTasks.filter { selectedIds[it.id] == true }
                Button(
                    onClick = {
                        val requests = chosen.map { wt ->
                            MainViewModel.WeeklyResetRequest(
                                task = wt,
                                newDescription = editedDescMap[wt.id] ?: wt.description,
                                newDueDate = editedDueMap[wt.id]
                            )
                        }
                        viewModel.startNextCycleWithEdits(requests)
                        showWeeklyBatchDialog = false
                        android.widget.Toast.makeText(
                            context,
                            "已为 ${chosen.size} 项作业开启新一周",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    },
                    enabled = chosen.isNotEmpty(),
                    modifier = Modifier.testTag("tasks_weekly_confirm_batch_btn")
                ) {
                    Text("布置新一周 (${chosen.size})")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWeeklyBatchDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    pendingDeleteTask?.let { taskToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTask = null },
            title = { Text("确认删除任务？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "确定要永久删除任务「${taskToDelete.title}」吗？删除后无法恢复。",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteTask(taskToDelete)
                        pendingDeleteTask = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("task_confirm_delete_btn")
                ) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTask = null }) {
                    Text("取消")
                }
            }
        )
    }

    if (showPermissionGuideDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionGuideDialog = false },
            title = { Text("开启锁屏弹窗所需权限", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "若不开启系统权限，仅点「预览」留在前台再锁屏才会显示；直接锁屏或重启后，系统会拦截后台弹出。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (hasNotifPerm) "✅ 通知栏权限：已开启" else "⚠️ 通知栏权限：未开启（必需）",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (hasNotifPerm) TealSecondary else MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (hasFullScreenPerm) "✅ 全屏浮窗权限：已授权" else "⚠️ 全屏浮窗权限：未开启（Android 14+ 必需）",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (hasFullScreenPerm) TealSecondary else AmberTertiary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "小米/OPPO/vivo/华为请在「应用权限」同时打开【锁屏显示】【后台弹出界面】并允许自启动。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = { LockScreenTaskManager.openFullScreenIntentSettings(context) }) {
                    Text("全屏浮窗授权")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { LockScreenTaskManager.openAppSettings(context) }) {
                        Text("应用权限页")
                    }
                    TextButton(onClick = { showPermissionGuideDialog = false }) {
                        Text("知道了")
                    }
                }
            }
        )
    }
}
