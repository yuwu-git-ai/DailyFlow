package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.AccountingRecord
import com.example.data.model.DiaryEntry
import com.example.data.model.GrowthLog
import com.example.data.model.SyncDataPayload
import com.example.data.model.TaskItem
import com.example.lockscreen.LockScreenTaskActivity
import com.example.ui.components.*
import com.example.ui.screens.*
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.TealSecondary
import com.example.ui.viewmodel.MainViewModel
import com.example.util.ExportFileResult
import com.example.util.FileHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

enum class AppTab(val label: String) {
    TASKS("任务清单"),
    ACCOUNTING("记账本"),
    CALENDAR("成长日历"),
    DIARY("随心日记"),
    SETTINGS("设置扩展")
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MyApplicationTheme {
                MainAppContent(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}

@Composable
fun MainAppContent(
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshLockScreenState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var currentTab by remember { mutableStateOf(AppTab.TASKS) }
    val isAppLocked by viewModel.isAppLocked.collectAsState()
    val passwordHint by viewModel.passwordHint.collectAsState()
    val expectedPasswordLength by viewModel.expectedPasswordLength.collectAsState()
    val preferFullKeyboard by viewModel.preferFullKeyboard.collectAsState()

    // Optional prompt for DIARY_ONLY lock mode
    var showDiaryUnlockPrompt by remember { mutableStateOf(false) }

    // Dialog & overlay states
    var editingTask by remember { mutableStateOf<TaskItem?>(null) }
    var showTaskDialog by remember { mutableStateOf(false) }

    var editingAccounting by remember { mutableStateOf<AccountingRecord?>(null) }
    var showAccountingDialog by remember { mutableStateOf(false) }

    var editingDiary by remember { mutableStateOf<DiaryEntry?>(null) }
    var showDiaryDialog by remember { mutableStateOf(false) }

    var editingGrowthLog by remember { mutableStateOf<GrowthLog?>(null) }
    var growthDialogDate by remember { mutableStateOf(FileHelper.getTodayDateString()) }
    var showGrowthDialog by remember { mutableStateOf(false) }

    // Export / Import state dialogs
    var exportSuccessDialogInfo by remember { mutableStateOf<ExportFileResult?>(null) }
    var pendingImportJson by remember { mutableStateOf<String?>(null) }
    var pendingImportPreview by remember { mutableStateOf<SyncDataPayload?>(null) }
    var pendingImportSourceName by remember { mutableStateOf("") }

    // Voice recognition state
    var currentVoiceTargetField by remember { mutableStateOf<String?>(null) }
    var voiceInputResult by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Speech-to-Text launcher
    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val spokenMatches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val recognizedText = spokenMatches?.firstOrNull() ?: ""
            if (recognizedText.isNotBlank() && currentVoiceTargetField != null) {
                voiceInputResult = Pair(currentVoiceTargetField!!, recognizedText)
            }
        }
    }

    // Notification Permission Launcher (Android 13+)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            Toast.makeText(context, "任务到期通知提醒已开启", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // SAF Export JSON Document Launcher (Save-As or API < 29 fallback)
    var jsonToExport by remember { mutableStateOf<String?>(null) }
    val exportFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val json = jsonToExport
        if (uri != null && json != null) {
            coroutineScope.launch {
                val result = withContext(Dispatchers.IO) {
                    try {
                        val bytes = json.toByteArray(Charsets.UTF_8)
                        context.contentResolver.openOutputStream(uri)?.use { os ->
                            os.write(bytes)
                            os.flush()
                        }
                        try {
                            context.contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            )
                        } catch (_: Exception) {
                        }
                        val (name, location) = FileHelper.resolveDisplayNameAndPath(context, uri)
                        ExportFileResult(
                            success = true,
                            uri = uri,
                            fileName = name,
                            locationDescription = location,
                            byteCount = bytes.size
                        )
                    } catch (e: Exception) {
                        ExportFileResult(
                            success = false,
                            errorMessage = e.localizedMessage
                        )
                    }
                }
                if (result.success) {
                    viewModel.recordBackupMeta(
                        fileName = result.fileName,
                        locationDescription = result.locationDescription,
                        uriString = result.uri?.toString(),
                        summaryText = viewModel.buildCurrentDataSummaryText()
                    )
                    exportSuccessDialogInfo = result
                } else {
                    Toast.makeText(context, "导出写入失败: ${result.errorMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun readAndPreviewImportUri(uri: Uri) {
        coroutineScope.launch {
            val readResult = withContext(Dispatchers.IO) {
                try {
                    val sb = StringBuilder()
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).forEachLine { line ->
                            sb.append(line).append("\n")
                        }
                    }
                    val (name, _) = FileHelper.resolveDisplayNameAndPath(context, uri)
                    Pair(name, sb.toString())
                } catch (e: Exception) {
                    null
                }
            }
            if (readResult == null) {
                Toast.makeText(context, "无法读取所选文件，请重新选择备份的 .json 文件", Toast.LENGTH_LONG).show()
                return@launch
            }
            val (fileName, content) = readResult
            val preview = viewModel.parseBackupPreview(content)
            if (preview == null) {
                Toast.makeText(context, "文件内容不是有效的 DailyFlow JSON 备份格式", Toast.LENGTH_LONG).show()
                return@launch
            }
            pendingImportSourceName = fileName
            pendingImportJson = content
            pendingImportPreview = preview
        }
    }

    // SAF Import JSON Document Launcher
    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            readAndPreviewImportUri(uri)
        }
    }

    // Helper functions
    fun triggerVoiceInput(targetField: String) {
        currentVoiceTargetField = targetField
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "请说话，为您实时识别转文字...")
            }
            speechLauncher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "当前环境未找到语音识别引擎，请直接打字输入", Toast.LENGTH_SHORT).show()
        }
    }

    fun handleExportSingleFile() {
        coroutineScope.launch {
            val jsonString = viewModel.exportDataJson()
            jsonToExport = jsonString
            val fileName = FileHelper.buildDefaultBackupFileName()

            val result = withContext(Dispatchers.IO) {
                FileHelper.saveBackupFileToDownloads(context, fileName, jsonString)
            }
            if (result.success) {
                viewModel.recordBackupMeta(
                    fileName = result.fileName,
                    locationDescription = result.locationDescription,
                    uriString = result.uri?.toString(),
                    summaryText = viewModel.buildCurrentDataSummaryText()
                )
                exportSuccessDialogInfo = result
            } else {
                // Fallback to SAF CreateDocument on older Android or restricted storage
                exportFileLauncher.launch(fileName)
            }
        }
    }

    fun handleExportSaveAs() {
        coroutineScope.launch {
            val jsonString = viewModel.exportDataJson()
            jsonToExport = jsonString
            val fileName = FileHelper.buildDefaultBackupFileName()
            exportFileLauncher.launch(fileName)
        }
    }

    // Back handling
    BackHandler(enabled = !isAppLocked) {
        when {
            showDiaryUnlockPrompt -> showDiaryUnlockPrompt = false
            currentTab != AppTab.TASKS -> currentTab = AppTab.TASKS
        }
    }

    // App Lock Overlay
    if (isAppLocked) {
        LockScreen(
            passwordHint = passwordHint,
            expectedLength = expectedPasswordLength,
            preferFullKeyboard = preferFullKeyboard,
            onVerify = { input ->
                viewModel.verifyUnlock(input)
            }
        )
    } else if (showDiaryUnlockPrompt) {
        LockScreen(
            title = "解锁私密日记",
            subtitle = "验证您的隐私密码后即可查看加密日记",
            passwordHint = passwordHint,
            expectedLength = expectedPasswordLength,
            preferFullKeyboard = preferFullKeyboard,
            onVerify = { input ->
                val ok = viewModel.verifyUnlock(input)
                if (ok) {
                    showDiaryUnlockPrompt = false
                }
                ok
            },
            onDismiss = { showDiaryUnlockPrompt = false }
        )
    } else {
        Scaffold(
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp,
                    windowInsets = WindowInsets.navigationBars
                ) {
                    NavigationBarItem(
                        selected = currentTab == AppTab.TASKS,
                        onClick = { currentTab = AppTab.TASKS },
                        icon = {
                            Icon(
                                if (currentTab == AppTab.TASKS) Icons.Default.Checklist else Icons.Default.ChecklistRtl,
                                contentDescription = "任务清单"
                            )
                        },
                        label = { Text("任务") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = IndigoPrimary,
                            indicatorColor = IndigoPrimary.copy(alpha = 0.15f)
                        ),
                        modifier = Modifier.testTag("nav_tab_tasks")
                    )

                    NavigationBarItem(
                        selected = currentTab == AppTab.ACCOUNTING,
                        onClick = { currentTab = AppTab.ACCOUNTING },
                        icon = {
                            Icon(
                                Icons.Default.AccountBalanceWallet,
                                contentDescription = "记账本"
                            )
                        },
                        label = { Text("记账") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = AmberTertiary,
                            indicatorColor = AmberTertiary.copy(alpha = 0.15f)
                        ),
                        modifier = Modifier.testTag("nav_tab_accounting")
                    )

                    NavigationBarItem(
                        selected = currentTab == AppTab.CALENDAR,
                        onClick = { currentTab = AppTab.CALENDAR },
                        icon = {
                            Icon(
                                if (currentTab == AppTab.CALENDAR) Icons.Default.CalendarMonth else Icons.Default.CalendarToday,
                                contentDescription = "成长日历"
                            )
                        },
                        label = { Text("日历") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = AmberTertiary,
                            indicatorColor = AmberTertiary.copy(alpha = 0.15f)
                        ),
                        modifier = Modifier.testTag("nav_tab_calendar")
                    )

                    NavigationBarItem(
                        selected = currentTab == AppTab.DIARY,
                        onClick = { currentTab = AppTab.DIARY },
                        icon = {
                            Icon(
                                if (currentTab == AppTab.DIARY) Icons.Default.MenuBook else Icons.Default.AutoStories,
                                contentDescription = "随心日记"
                            )
                        },
                        label = { Text("日记") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = TealSecondary,
                            indicatorColor = TealSecondary.copy(alpha = 0.15f)
                        ),
                        modifier = Modifier.testTag("nav_tab_diary")
                    )

                    NavigationBarItem(
                        selected = currentTab == AppTab.SETTINGS,
                        onClick = { currentTab = AppTab.SETTINGS },
                        icon = {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = "设置"
                            )
                        },
                        label = { Text("设置") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = IndigoPrimary,
                            indicatorColor = IndigoPrimary.copy(alpha = 0.15f)
                        ),
                        modifier = Modifier.testTag("nav_tab_settings")
                    )
                }
            },
            contentWindowInsets = WindowInsets.safeDrawing
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                when (currentTab) {
                    AppTab.TASKS -> {
                        TasksScreen(
                            viewModel = viewModel,
                            onAddNewTask = {
                                editingTask = null
                                showTaskDialog = true
                            },
                            onEditTask = { task ->
                                editingTask = task
                                showTaskDialog = true
                            },
                            onPreviewLockScreenOverlay = {
                                context.startActivity(
                                    Intent(context, LockScreenTaskActivity::class.java)
                                )
                            }
                        )
                    }
                    AppTab.ACCOUNTING -> {
                        AccountingScreen(
                            viewModel = viewModel,
                            onAddNewRecord = {
                                editingAccounting = null
                                showAccountingDialog = true
                            },
                            onEditRecord = { record ->
                                editingAccounting = record
                                showAccountingDialog = true
                            }
                        )
                    }
                    AppTab.CALENDAR -> {
                        GrowthCalendarScreen(
                            viewModel = viewModel,
                            onOpenGrowthEditDialog = { dateStr, log ->
                                growthDialogDate = dateStr
                                editingGrowthLog = log
                                showGrowthDialog = true
                            }
                        )
                    }
                    AppTab.DIARY -> {
                        DiaryScreen(
                            viewModel = viewModel,
                            onAddNewDiary = {
                                editingDiary = null
                                showDiaryDialog = true
                            },
                            onEditDiary = { diary ->
                                editingDiary = diary
                                showDiaryDialog = true
                            },
                            onRequestUnlock = {
                                showDiaryUnlockPrompt = true
                            }
                        )
                    }
                    AppTab.SETTINGS -> {
                        SyncSettingsScreen(
                            viewModel = viewModel,
                            onExportSingleFile = { handleExportSingleFile() },
                            onExportSaveAs = { handleExportSaveAs() },
                            onImportJson = {
                                importFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            onQuickImportLastFile = { uriStr ->
                                try {
                                    readAndPreviewImportUri(Uri.parse(uriStr))
                                } catch (e: Exception) {
                                    Toast.makeText(context, "请手动选择备份文件导入", Toast.LENGTH_SHORT).show()
                                    importFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                }
                            },
                            onRequestLockApp = { viewModel.lockAppNow() },
                            onPreviewLockScreenOverlay = {
                                context.startActivity(
                                    Intent(context, LockScreenTaskActivity::class.java)
                                )
                            },
                            onNavigateToModule = { routeKey ->
                                currentTab = when (routeKey) {
                                    "TASKS" -> AppTab.TASKS
                                    "ACCOUNTING" -> AppTab.ACCOUNTING
                                    "CALENDAR" -> AppTab.CALENDAR
                                    "DIARY" -> AppTab.DIARY
                                    else -> AppTab.TASKS
                                }
                            }
                        )
                    }
                }
            }
        }

        // Export Completed Location Dialog
        exportSuccessDialogInfo?.let { result ->
            AlertDialog(
                onDismissRequest = { exportSuccessDialogInfo = null },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = TealSecondary)
                        Text("单文件导出成功", fontWeight = FontWeight.Bold)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "已将全部模块数据保存为单个备份文件：",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "📄 文件名：${result.fileName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "📂 保存位置：${result.locationDescription}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IndigoPrimary
                                )
                                Text(
                                    text = "📦 数据内容：${viewModel.buildCurrentDataSummaryText()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = "恢复数据时点击「选择文件导入」找到此文件即可完整还原。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = { exportSuccessDialogInfo = null }) {
                        Text("知道了")
                    }
                },
                dismissButton = {
                    if (result.uri != null) {
                        TextButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_STREAM, result.uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                try {
                                    context.startActivity(Intent.createChooser(sendIntent, "发送备份文件 (${result.fileName})"))
                                } catch (e: Exception) {
                                    Toast.makeText(context, "当前设备没有可接收文件的应用", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Text("发送文件")
                        }
                    }
                }
            )
        }

        // Import Confirmation & Preview Dialog
        if (pendingImportJson != null && pendingImportPreview != null) {
            val preview = pendingImportPreview!!
            AlertDialog(
                onDismissRequest = {
                    pendingImportJson = null
                    pendingImportPreview = null
                },
                title = { Text("确认导入备份文件", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "已读取文件：$pendingImportSourceName",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = IndigoPrimary
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("• 任务清单：${preview.tasks.size} 条", style = MaterialTheme.typography.bodySmall)
                                Text("• 记账明细：${preview.accountingRecords.size} 笔", style = MaterialTheme.typography.bodySmall)
                                if (preview.accountingAccounts.isNotEmpty() || preview.accountingBudgets.isNotEmpty()) {
                                    Text(
                                        "• 资产账户与预算：${preview.accountingAccounts.size} 个账户 · ${preview.accountingBudgets.size} 项预算",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Text("• 成长日历：${preview.growthLogs.size} 天", style = MaterialTheme.typography.bodySmall)
                                Text("• 随心日记：${preview.diaries.size} 篇", style = MaterialTheme.typography.bodySmall)
                                if (preview.moduleRecords.isNotEmpty()) {
                                    Text("• 扩展记录：${preview.moduleRecords.size} 条", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        Text(
                            text = "请选择导入方式：\n• 合并导入：保留当前数据并去重追加备份内容\n• 覆盖恢复：清空当前所有数据后完全还原为此备份",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val json = pendingImportJson ?: return@Button
                            pendingImportJson = null
                            pendingImportPreview = null
                            viewModel.importDataJson(json, merge = true) { _, msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        }
                    ) {
                        Text("合并导入")
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(
                            onClick = {
                                pendingImportJson = null
                                pendingImportPreview = null
                            }
                        ) {
                            Text("取消")
                        }
                        TextButton(
                            onClick = {
                                val json = pendingImportJson ?: return@TextButton
                                pendingImportJson = null
                                pendingImportPreview = null
                                viewModel.importDataJson(json, merge = false) { _, msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }
                            }
                        ) {
                            Text("覆盖恢复", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            )
        }

        // Accounting Edit Dialog
        if (showAccountingDialog) {
            val accounts by viewModel.allAccountingAccounts.collectAsState()
            val customCategories by viewModel.allAccountingCategories.collectAsState()
            AccountingEditDialog(
                record = editingAccounting,
                accounts = accounts,
                customCategories = customCategories,
                onDismiss = {
                    showAccountingDialog = false
                    editingAccounting = null
                    voiceInputResult = null
                },
                onSaveRecords = { recordsToSave ->
                    viewModel.saveAccountingRecordBatch(recordsToSave)
                    showAccountingDialog = false
                    editingAccounting = null
                    voiceInputResult = null
                },
                onAddCustomCategory = { name, emoji, type ->
                    viewModel.addCustomAccountingCategory(name, emoji, type)
                },
                onQuickAddAccount = { name, emoji, initialBalanceCents ->
                    viewModel.saveOrCalibrateAccount(
                        existingId = 0L,
                        oldName = null,
                        name = name,
                        emoji = emoji,
                        desiredBalanceCents = initialBalanceCents,
                        transactionDeltaCents = 0L
                    )
                },
                onTriggerVoiceInput = { field ->
                    triggerVoiceInput(field)
                },
                voiceInputResult = voiceInputResult
            )
        }

        // Task Edit Dialog
        if (showTaskDialog) {
            val availableTags by viewModel.availableTags.collectAsState()
            TaskEditDialog(
                task = editingTask,
                availableTags = availableTags,
                onDismiss = {
                    showTaskDialog = false
                    editingTask = null
                    voiceInputResult = null
                },
                onSave = { title, desc, dueDate, hasReminder, reminderTime, priority, tag, showOnLockScreen ->
                    viewModel.saveTask(
                        id = editingTask?.id ?: 0,
                        title = title,
                        description = desc,
                        dueDate = dueDate,
                        hasReminder = hasReminder,
                        reminderTime = reminderTime,
                        priority = priority,
                        categoryTag = tag,
                        showOnLockScreen = showOnLockScreen
                    )
                    showTaskDialog = false
                    editingTask = null
                    voiceInputResult = null
                },
                onAddCustomTag = { tag ->
                    viewModel.addCustomTag(tag)
                },
                onTriggerVoiceInput = { field ->
                    triggerVoiceInput(field)
                },
                voiceInputResult = voiceInputResult
            )
        }

        // Diary Edit Dialog
        if (showDiaryDialog) {
            val availableTags by viewModel.availableTags.collectAsState()
            DiaryEditDialog(
                diary = editingDiary,
                availableTags = availableTags,
                onDismiss = {
                    showDiaryDialog = false
                    editingDiary = null
                    voiceInputResult = null
                },
                onSave = { dateStr, title, content, mood, weather, tags, isEncrypted ->
                    viewModel.saveDiary(
                        id = editingDiary?.id ?: 0,
                        dateString = dateStr,
                        title = title,
                        content = content,
                        mood = mood,
                        weather = weather,
                        tags = tags,
                        isEncrypted = isEncrypted
                    )
                    showDiaryDialog = false
                    editingDiary = null
                    voiceInputResult = null
                },
                onAddCustomTag = { tag ->
                    viewModel.addCustomTag(tag)
                },
                onTriggerVoiceInput = { field ->
                    triggerVoiceInput(field)
                },
                voiceInputResult = voiceInputResult
            )
        }

        // Growth Log Edit Dialog
        if (showGrowthDialog) {
            GrowthLogEditDialog(
                growthLog = editingGrowthLog,
                initialDate = growthDialogDate,
                onDismiss = {
                    showGrowthDialog = false
                    editingGrowthLog = null
                    voiceInputResult = null
                },
                onSave = { dateStr, statusType, score, study, output, exercise, wins ->
                    viewModel.saveGrowthLog(
                        id = editingGrowthLog?.id ?: 0,
                        dateString = dateStr,
                        statusType = statusType,
                        effortScore = score,
                        studyRecord = study,
                        outputRecord = output,
                        exerciseRecord = exercise,
                        winsAndNotes = wins
                    )
                    showGrowthDialog = false
                    editingGrowthLog = null
                    voiceInputResult = null
                },
                onTriggerVoiceInput = { field ->
                    triggerVoiceInput(field)
                },
                voiceInputResult = voiceInputResult
            )
        }
    }
}
