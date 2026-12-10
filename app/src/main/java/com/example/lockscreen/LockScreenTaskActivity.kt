package com.example.lockscreen

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.DailyFlowApplication
import com.example.MainActivity
import com.example.data.model.Priority
import com.example.data.model.TaskItem
import com.example.ui.theme.*
import com.example.util.FileHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class LockScreenTaskActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_ADD_INPUT = "extra_open_add_input"
    }

    private var openAddRequested by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        openAddRequested = intent?.getBooleanExtra(EXTRA_OPEN_ADD_INPUT, false) == true
        LockScreenTaskManager.dismissPopupNotification(this)

        val app = application as DailyFlowApplication

        setContent {
            MyApplicationTheme {
                LockScreenTaskBoard(
                    app = app,
                    initialOpenAdd = openAddRequested,
                    onConsumeInitialOpenAdd = { openAddRequested = false },
                    onDismissOverlay = {
                        LockScreenTaskManager.dismissPopupNotification(this@LockScreenTaskActivity)
                        finishAndRemoveTask()
                    },
                    onDisableFeature = {
                        LockScreenPrefs.setEnabled(this@LockScreenTaskActivity, false)
                        LockScreenTaskManager.stopAll(this@LockScreenTaskActivity)
                        Toast.makeText(
                            this@LockScreenTaskActivity,
                            "已关闭锁屏任务显示",
                            Toast.LENGTH_SHORT
                        ).show()
                        finishAndRemoveTask()
                    },
                    onOpenMainApp = {
                        LockScreenTaskManager.dismissPopupNotification(this@LockScreenTaskActivity)
                        val mainIntent = Intent(this@LockScreenTaskActivity, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        startActivity(mainIntent)
                        finishAndRemoveTask()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        LockScreenTaskManager.dismissPopupNotification(this)
        if (intent.getBooleanExtra(EXTRA_OPEN_ADD_INPUT, false)) {
            openAddRequested = true
        }
    }
}

@Composable
fun LockScreenTaskBoard(
    app: DailyFlowApplication,
    initialOpenAdd: Boolean,
    onConsumeInitialOpenAdd: () -> Unit,
    onDismissOverlay: () -> Unit,
    onDisableFeature: () -> Unit,
    onOpenMainApp: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    BackHandler {
        onDismissOverlay()
    }

    // Privacy-safe: ONLY read tasks selected for lock screen, never diaries or accounting records
    val allTasks by app.taskRepository.allTasks.collectAsState(initial = emptyList())
    val pendingTasks = remember(allTasks) {
        allTasks.filter { it.shouldDisplayOnLockScreen() }
    }

    var showAddPanel by remember { mutableStateOf(initialOpenAdd) }
    var newTaskTitle by remember { mutableStateOf("") }
    var newTaskPriority by remember { mutableStateOf(Priority.MEDIUM) }
    var pendingCompleteTask by remember { mutableStateOf<TaskItem?>(null) }

    LaunchedEffect(initialOpenAdd) {
        if (initialOpenAdd) {
            showAddPanel = true
            onConsumeInitialOpenAdd()
        }
    }

    fun triggerBackupAndNotifRefresh() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val tasks = app.taskRepository.getAllSnapshot()
                val taskPlans = app.taskRepository.getAllPlansSnapshot()
                val diaries = app.diaryRepository.getAllSnapshot()
                val growth = app.growthRepository.getAllSnapshot()
                val accounting = app.accountingRepository.getAllSnapshot()
                val accountingAccounts = app.accountingRepository.getAllAccountsSnapshot()
                val accountingCategories = app.accountingRepository.getAllCategoriesSnapshot()
                val accountingBudgets = app.accountingRepository.getAllBudgetsSnapshot()
                val moduleRecords = app.genericModuleRepository.getAllSnapshot()
                val json = FileHelper.exportToJson(
                    tasks = tasks,
                    diaries = diaries,
                    growthLogs = growth,
                    accountingRecords = accounting,
                    accountingAccounts = accountingAccounts,
                    accountingCategories = accountingCategories,
                    accountingBudgets = accountingBudgets,
                    moduleRecords = moduleRecords,
                    modulesObject = app.moduleRegistry.exportAllModules(),
                    customTags = com.example.util.TagPrefs.getCustomTags(app),
                    taskPlans = taskPlans
                )
                File(app.filesDir, "daily_flow_autobackup.json").writeText(json, Charsets.UTF_8)
                FileHelper.syncAutoBackupToDownloads(app, json)
                LockScreenTaskManager.postNotification(
                    app,
                    tasks.filter { it.shouldDisplayOnLockScreen() }
                )
            } catch (_: Throwable) {
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0F172A),
                        Color(0xFF1E293B),
                        Color(0xFF0B1120)
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 18.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Clock / Date Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = FileHelper.formatDate(System.currentTimeMillis(), "HH:mm"),
                        fontSize = 36.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Text(
                        text = "${FileHelper.formatDate(System.currentTimeMillis(), "MM月dd日 EEEE")} · 点「收起浮窗」直达系统锁屏",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = IndigoPrimary.copy(alpha = 0.25f)
                ) {
                    Text(
                        text = "待办 ${pendingTasks.size} 项",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFC7D2FE),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Main Frosted Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Card Toolbar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Checklist,
                                contentDescription = null,
                                tint = IndigoPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "当前待办清单",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        FilledTonalButton(
                            onClick = { showAddPanel = !showAddPanel },
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("lockscreen_toggle_add_btn"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = if (showAddPanel) Icons.Default.Close else Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (showAddPanel) "收起输入" else "添加任务", fontSize = 13.sp)
                        }
                    }

                    // Inline Quick Task Composer
                    AnimatedVisibility(visible = showAddPanel) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = IndigoPrimary.copy(alpha = 0.08f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = newTaskTitle,
                                    onValueChange = { newTaskTitle = it },
                                    placeholder = { Text("输入要在锁屏记录的新待办...") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("lockscreen_add_input"),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FilterChip(
                                            selected = newTaskPriority == Priority.MEDIUM,
                                            onClick = { newTaskPriority = Priority.MEDIUM },
                                            label = { Text("普通") }
                                        )
                                        FilterChip(
                                            selected = newTaskPriority == Priority.HIGH,
                                            onClick = { newTaskPriority = Priority.HIGH },
                                            label = { Text("紧急") }
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            val clean = newTaskTitle.trim()
                                            if (clean.isNotEmpty()) {
                                                scope.launch {
                                                    withContext(Dispatchers.IO) {
                                                        app.taskRepository.insert(
                                                            TaskItem(
                                                                title = clean,
                                                                priority = newTaskPriority.name,
                                                                categoryTag = "锁屏速记",
                                                                showOnLockScreen = true
                                                            )
                                                        )
                                                    }
                                                    newTaskTitle = ""
                                                    showAddPanel = false
                                                    triggerBackupAndNotifRefresh()
                                                    Toast.makeText(context, "已添加到任务清单", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        enabled = newTaskTitle.isNotBlank(),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("lockscreen_save_task_btn")
                                    ) {
                                        Text("保存")
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(thickness = 0.6.dp)

                    // Pending Task Items
                    if (pendingTasks.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(TealSecondary.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DoneAll,
                                    contentDescription = null,
                                    tint = TealSecondary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Text(
                                text = "暂无浮窗待办",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "可在任务列表中勾选「锁屏浮窗」，或点上方「添加任务」",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(pendingTasks, key = { it.id }) { task ->
                                val isHigh = task.priority == Priority.HIGH.name
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(
                                            width = if (isHigh) 1.dp else 0.dp,
                                            color = if (isHigh) PriorityHighColor.copy(alpha = 0.4f) else Color.Transparent,
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { pendingCompleteTask = task }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = false,
                                            onCheckedChange = { pendingCompleteTask = task },
                                            colors = CheckboxDefaults.colors(uncheckedColor = IndigoPrimary),
                                            modifier = Modifier.testTag("lockscreen_task_checkbox_${task.id}")
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = task.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (isHigh) {
                                                    Text(
                                                        text = "紧急",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = PriorityHighColor,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                Text(
                                                    text = "#${task.categoryTag}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = IndigoPrimary
                                                )
                                                if (task.dueDate != null) {
                                                    Text(
                                                        text = FileHelper.formatDate(task.dueDate, "MM-dd HH:mm"),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(thickness = 0.6.dp)

                    // Bottom Control Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onDisableFeature,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("lockscreen_disable_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.VisibilityOff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("关闭锁屏显示", fontSize = 12.sp)
                        }

                        Button(
                            onClick = onDismissOverlay,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("lockscreen_close_overlay_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                        ) {
                            Text("收起浮窗", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    TextButton(
                        onClick = onOpenMainApp,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .testTag("lockscreen_open_main_btn")
                    ) {
                        Text(
                            text = "进入日记清单完整版",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    pendingCompleteTask?.let { taskToComplete ->
        AlertDialog(
            onDismissRequest = { pendingCompleteTask = null },
            title = { Text("确认完成任务？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "确定将「${taskToComplete.title}」标记为已完成并从锁屏浮窗移除吗？（之后仍可在应用主列表的「已完成」中找回）",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingCompleteTask = null
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                val completedTask = TaskItem.toggleCompletionWithStreak(taskToComplete)
                                app.taskRepository.update(completedTask)
                                com.example.util.ReminderScheduler.scheduleOrUpdateTaskAlarms(app, completedTask)
                            }
                            triggerBackupAndNotifRefresh()
                            Toast.makeText(context, "已完成：${taskToComplete.title}", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.testTag("lockscreen_confirm_complete_btn")
                ) {
                    Text("确认完成")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingCompleteTask = null },
                    modifier = Modifier.testTag("lockscreen_cancel_complete_btn")
                ) {
                    Text("取消")
                }
            }
        )
    }
}
