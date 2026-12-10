package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.lockscreen.LockScreenTaskManager
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.TealSecondary
import com.example.ui.viewmodel.MainViewModel
import com.example.util.FileHelper

@Composable
fun SyncSettingsScreen(
    viewModel: MainViewModel,
    onExportSingleFile: () -> Unit,
    onExportSaveAs: () -> Unit,
    onImportJson: () -> Unit,
    onQuickImportLastFile: (String) -> Unit,
    onRequestLockApp: () -> Unit,
    onPreviewLockScreenOverlay: () -> Unit = {},
    onNavigateToModule: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val isLockEnabled by viewModel.isLockEnabled.collectAsState()
    val lockMode by viewModel.lockMode.collectAsState()
    val passwordHint by viewModel.passwordHint.collectAsState()
    val syncMessage by viewModel.syncMessage.collectAsState()
    val lastBackupMeta by viewModel.lastBackupMeta.collectAsState()
    val lockScreenEnabled by viewModel.lockScreenTaskEnabled.collectAsState()
    val lockScreenAutoPopup by viewModel.lockScreenAutoPopup.collectAsState()

    val allTasks by viewModel.allTasks.collectAsState()
    val allDiaries by viewModel.allDiaries.collectAsState()
    val allGrowthLogs by viewModel.allGrowthLogs.collectAsState()
    val allAccounting by viewModel.allAccountingRecords.collectAsState()

    // Dialog state for setting up / changing password & lock-screen guide
    var showSetPasswordDialog by remember { mutableStateOf(false) }
    var showLockScreenGuideDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var confirmPinInput by remember { mutableStateOf("") }
    var hintInput by remember { mutableStateOf("") }
    var selectedMode by remember(lockMode) { mutableStateOf(lockMode) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var showNewPinPlain by remember { mutableStateOf(false) }

    var hasNotifPerm by remember { mutableStateOf(LockScreenTaskManager.hasNotificationPermission(context)) }
    var hasFullScreenPerm by remember { mutableStateOf(LockScreenTaskManager.canUseFullScreenIntent(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPerm = LockScreenTaskManager.hasNotificationPermission(context)
                hasFullScreenPerm = LockScreenTaskManager.canUseFullScreenIntent(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Title
        Column {
            Text(
                text = "模块扩展与数据中心",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "统一管理数据模块、单文件备份迁移与隐私锁",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Sync message notification banner
        syncMessage?.let { msg ->
            Card(
                colors = CardDefaults.cardColors(containerColor = TealSecondary.copy(alpha = 0.15f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = TealSecondary)
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TealSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { viewModel.clearSyncMessage() }) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "关闭",
                            tint = TealSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Section 1: Extensible Modules Hub (模块化功能中心)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(IndigoPrimary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Widgets, contentDescription = null, tint = IndigoPrimary)
                    }
                    Column {
                        Text(
                            text = "已接入数据模块 (${viewModel.moduleDescriptors.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "所有模块均接入统一存储与单文件迁移引擎",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                viewModel.moduleDescriptors.forEach { module ->
                    val countText = when (module.moduleId) {
                        "tasks" -> "${allTasks.size} 条"
                        "accounting" -> "${allAccounting.size} 笔"
                        "growth_logs" -> "${allGrowthLogs.size} 天"
                        "diaries" -> "${allDiaries.size} 篇"
                        else -> "0 条"
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigateToModule(module.routeKey) }
                            .testTag("module_card_${module.moduleId}"),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(module.accentColor.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = module.icon,
                                        contentDescription = module.title,
                                        tint = module.accentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = module.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = module.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = countText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = module.accentColor
                                )
                                Icon(
                                    Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section 2: Lock-Screen Task Display Card (锁屏任务浮现控制)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(IndigoPrimary.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.ScreenLockPortrait, contentDescription = null, tint = IndigoPrimary)
                        }
                        Column {
                            Text(
                                text = "锁屏任务浮现",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (lockScreenEnabled) "已开启 · 锁屏通知条 & 亮屏浮窗" else "未开启 · 不在锁屏展示任务",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (lockScreenEnabled) IndigoPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Switch(
                        checked = lockScreenEnabled,
                        onCheckedChange = { enabled ->
                            viewModel.setLockScreenTaskEnabled(enabled)
                            if (enabled && LockScreenTaskManager.needsAnyLockScreenPermission(context)) {
                                showLockScreenGuideDialog = true
                            }
                            Toast.makeText(
                                context,
                                if (enabled) "已开启锁屏任务展示" else "已关闭锁屏任务展示",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.testTag("settings_lockscreen_switch")
                    )
                }

                if (lockScreenEnabled) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "亮屏时自动弹出任务浮窗",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "有未完成待办且点亮屏幕时自动浮现，可在浮窗内直接完成、添加或关闭",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = lockScreenAutoPopup,
                            onCheckedChange = { viewModel.setLockScreenAutoPopup(it) },
                            modifier = Modifier.testTag("settings_lockscreen_autopopup_switch")
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (hasNotifPerm) "✅ 通知栏权限已开启" else "⚠️ 需开启通知权限",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (hasNotifPerm) TealSecondary else MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (hasFullScreenPerm) "✅ 锁屏全屏浮窗已授权" else "⚠️ 需开启全屏浮窗",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (hasFullScreenPerm) TealSecondary else AmberTertiary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = "省电说明：仅监听系统亮屏瞬间唤醒浮窗（息屏零轮询耗电），点击「收起浮窗」即可进入正常手机解锁界面。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPreviewLockScreenOverlay,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_preview_lockscreen_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("预览浮窗", fontSize = 13.sp)
                        }

                        FilledTonalButton(
                            onClick = { showLockScreenGuideDialog = true },
                            modifier = Modifier
                                .weight(1.2f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_lockscreen_guide_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("锁屏权限引导", fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // Section 3: Single-File Data Backup & Migration (单文件导出与导入)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(TealSecondary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.FolderZip, contentDescription = null, tint = TealSecondary)
                    }
                    Column {
                        Text(
                            text = "单文件导出与导入迁移",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "全模块数据打包为一个 .json 文件，位置清晰可见",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = "当前共有 ${allTasks.size} 条任务、${allAccounting.size} 笔记账、${allGrowthLogs.size} 天成长记录、${allDiaries.size} 篇日记。导出后将全部保存至同一个 .json 文件，可在更换手机或重装后通过同一文件完整恢复。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 20.sp
                )

                // Persistent Last Export Location Card
                if (lastBackupMeta != null) {
                    val meta = lastBackupMeta!!
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = IndigoPrimary.copy(alpha = 0.08f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("last_backup_info_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "📄 最近一次导出文件",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = IndigoPrimary
                            )
                            Text(
                                text = "文件名：${meta.fileName}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "保存位置：${meta.locationDescription}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (meta.exportedAt > 0L) {
                                Text(
                                    text = "导出时间：${FileHelper.formatDate(meta.exportedAt)} (${meta.summaryText})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Primary Export & Import Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onExportSingleFile,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("export_json_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TealSecondary)
                    ) {
                        Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("导出为一个文件")
                    }

                    Button(
                        onClick = onImportJson,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("import_json_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("选择文件导入")
                    }
                }

                // Secondary: Custom location Save-As & Quick import last exported file
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportSaveAs,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_save_as_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.SaveAs, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("另存到指定文件夹", fontSize = 12.sp)
                    }

                    val uriStr = lastBackupMeta?.uriString
                    if (!uriStr.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = { onQuickImportLastFile(uriStr) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_import_last_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.RestorePage, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("导入上次文件", fontSize = 12.sp)
                        }
                    }
                }

                // Auto-Recovery from local snapshot or Download/DailyFlow/DailyFlow_AutoLatest.json
                FilledTonalButton(
                    onClick = {
                        viewModel.restoreFromAutoBackup { _, msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("restore_autobackup_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("找回自动备份 (本地 / Download/DailyFlow)", fontSize = 13.sp)
                }
            }
        }

        // Section 4: Password Encryption & Security (密码加密保护)
        Card(
            modifier = Modifier.fillMaxWidth(),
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(IndigoPrimary.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = IndigoPrimary)
                        }
                        Column {
                            Text(
                                text = "隐私密码加密保护",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isLockEnabled) "已开启保护 (支持4~16位数字/字符)" else "未开启密码锁",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isLockEnabled) IndigoPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Switch(
                        checked = isLockEnabled,
                        onCheckedChange = { checked ->
                            if (checked) {
                                pinInput = ""
                                confirmPinInput = ""
                                hintInput = ""
                                selectedMode = lockMode
                                passwordError = null
                                showSetPasswordDialog = true
                            } else {
                                viewModel.disableAppLock()
                                Toast.makeText(context, "密码保护已停用", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.testTag("password_lock_switch")
                    )
                }

                if (isLockEnabled) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "密码保护模式",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (lockMode == "APP") "锁定整个应用" else "仅锁定加密日记",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = lockMode == "APP",
                                onClick = {
                                    viewModel.updateLockMode("APP")
                                    Toast.makeText(context, "已切换为：锁定整个应用", Toast.LENGTH_SHORT).show()
                                },
                                label = { Text("整机") },
                                modifier = Modifier.testTag("lock_mode_app_chip")
                            )
                            FilterChip(
                                selected = lockMode == "DIARY_ONLY",
                                onClick = {
                                    viewModel.updateLockMode("DIARY_ONLY")
                                    Toast.makeText(context, "已切换为：仅锁定加密日记", Toast.LENGTH_SHORT).show()
                                },
                                label = { Text("日记") },
                                modifier = Modifier.testTag("lock_mode_diary_chip")
                            )
                        }
                    }

                    if (passwordHint.isNotBlank()) {
                        Text(
                            text = "密码提示：$passwordHint",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                pinInput = ""
                                confirmPinInput = ""
                                hintInput = passwordHint
                                selectedMode = lockMode
                                passwordError = null
                                showSetPasswordDialog = true
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("修改密码")
                        }

                        Button(
                            onClick = onRequestLockApp,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("立即锁定")
                        }
                    }
                }
            }
        }

        // Section 5: App Information & Features
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "功能特性与数据迁移说明",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "• 🧩 模块化架构：任务清单、随手记账、成长日历、随心日记等模块各自独立管理数据，统一接入自动快照与迁移中心。\n" +
                        "• 🔄 覆盖更新与双保险自动备份：同包名递增版本安装可直接保留原有数据升级；每次记录变动都会自动同步更新至 内部存储/Download/DailyFlow/${FileHelper.AUTO_LATEST_FILE_NAME}。\n" +
                        "• 📱 锁屏任务浮现：支持按任务勾选是否展示在锁屏浮窗，并配备防误触完成确认弹窗。\n" +
                        "• 🔒 隐私安全锁与草稿自动保存：支持 4~16 位数字或字符密码（SHA-256 加盐保护），编辑任务与日记未保存退出会自动存为持久草稿。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 22.sp
                )
            }
        }

        // Section 6: Version Evolution History (版本进化史)
        VersionEvolutionCard()

        Spacer(modifier = Modifier.height(60.dp))
    }

    // Set / Change Password Dialog
    if (showSetPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showSetPasswordDialog = false },
            title = { Text(if (isLockEnabled) "修改安全密码" else "设置安全密码锁") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "请设置 4~16 位数字或字符密码（例如 6 位数字 PIN 码），用于保护您的隐私数据。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { valStr ->
                            if (valStr.length <= 16) {
                                pinInput = valStr
                                passwordError = null
                            }
                        },
                        label = { Text("输入新密码 (4-16位)") },
                        singleLine = true,
                        visualTransformation = if (showNewPinPlain) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showNewPinPlain = !showNewPinPlain }) {
                                Icon(
                                    imageVector = if (showNewPinPlain) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "显示或隐藏密码"
                                )
                            }
                        },
                        supportingText = { Text("当前长度：${pinInput.length} 位") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_new_password_input"),
                        shape = RoundedCornerShape(10.dp)
                    )

                    OutlinedTextField(
                        value = confirmPinInput,
                        onValueChange = { valStr ->
                            if (valStr.length <= 16) {
                                confirmPinInput = valStr
                                passwordError = null
                            }
                        },
                        label = { Text("再次确认密码") },
                        singleLine = true,
                        visualTransformation = if (showNewPinPlain) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_confirm_password_input"),
                        shape = RoundedCornerShape(10.dp)
                    )

                    OutlinedTextField(
                        value = hintInput,
                        onValueChange = { hintInput = it },
                        label = { Text("密码提示 (防遗忘)") },
                        placeholder = { Text("例如：常用6位纪念日") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )

                    if (passwordError != null) {
                        Text(
                            text = passwordError ?: "",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            pinInput.length < 4 -> {
                                passwordError = "密码长度至少需要 4 位"
                            }
                            pinInput.length > 16 -> {
                                passwordError = "密码长度不能超过 16 位"
                            }
                            pinInput.isBlank() -> {
                                passwordError = "密码不能全为空格"
                            }
                            pinInput != confirmPinInput -> {
                                passwordError = "两次输入的密码不一致"
                            }
                            else -> {
                                viewModel.setLockPassword(pinInput, hintInput.trim(), selectedMode)
                                showSetPasswordDialog = false
                                Toast.makeText(context, "已保存 ${pinInput.length} 位安全密码", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.testTag("settings_save_password_button")
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSetPasswordDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    if (showLockScreenGuideDialog) {
        AlertDialog(
            onDismissRequest = { showLockScreenGuideDialog = false },
            title = { Text("开启锁屏自动浮现权限引导", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "为了让浮窗在您点亮手机、尚未解锁密码前稳定弹出，请确认以下系统权限（不同品牌手机位置略有差异）：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "1. Android 14+ 全屏通知意图：点击下方「全屏浮窗授权」打开允许开关，否则直接息屏/锁屏再亮屏时系统会拦截浮窗弹出。",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "2. 小米/HyperOS/OPPO/vivo/华为：进入「应用权限页」开启【锁屏显示】和【后台弹出界面】及【自启动】，并在通知设置中允许锁屏显示。",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "3. 重启/关机恢复：已内置开机自启监听，开启上述权限后，关机重启再次亮屏也可自动生效。",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        LockScreenTaskManager.openFullScreenIntentSettings(context)
                    },
                    modifier = Modifier.testTag("guide_open_fullscreen_settings_btn")
                ) {
                    Text("全屏浮窗授权")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = { LockScreenTaskManager.openAppSettings(context) },
                        modifier = Modifier.testTag("guide_open_app_settings_btn")
                    ) {
                        Text("应用权限页")
                    }
                    TextButton(onClick = { showLockScreenGuideDialog = false }) {
                        Text("完成")
                    }
                }
            }
        )
    }
}

private data class VersionEvolutionEntry(
    val version: String,
    val date: String,
    val highlights: List<String>
)

@Composable
private fun VersionEvolutionCard() {
    val entries = remember {
        listOf(
            VersionEvolutionEntry(
                version = "v2.9 (当前版本)",
                date = "Schema v8 · DB v10",
                highlights = listOf(
                    "新增「课程 / 大计划」总览视图：支持把学期初布置的小组作业、报告、考试归入同一计划，点开按「有截止日待办 / 无截止日待定 / 已完成」三组清晰管理",
                    "周期任务升级为「一次性 / 每天打卡 / 每周循环」三模式：每日习惯跨天零点自动重置未完成，支持每日/每周连击天数（🔥 连续X天/周）统计",
                    "新增周期固定时间防忘提醒（每日 HH:mm 或每周固定星期几 HH:mm 循环触发，已完成自动跳过）",
                    "新增临近截止自动高亮倒计时（72小时内/已逾期）与「临近截止自动推上锁屏浮窗」开关"
                )
            ),
            VersionEvolutionEntry(
                version = "v2.8",
                date = "Schema v7 · DB v9",
                highlights = listOf(
                    "作业/任务支持拆分多条子任务，卡片上可直接展开逐项勾选并显示进度条",
                    "新增预设学习科目标签（高数、英语、专业课、物理、政治、编程），「布置新一周」支持按科目一键勾选整科作业",
                    "单条或批量开启新一周时，可顺手修改本周备注内容与截止日期，同时自动重置全部子任务为未完成",
                    "记账 AA 拼单模式删去「对半四舍五入(元)」快捷按钮，保留精确对半、多人分摊与自由输入"
                )
            ),
            VersionEvolutionEntry(
                version = "v2.7",
                date = "Schema v6 · DB v8",
                highlights = listOf(
                    "自定义标签支持随时删除，并持久化屏蔽已删除的旧标签避免回弹",
                    "成长日历详情页移除待办清单完成展示，聚焦成长打卡、日记与收支复盘",
                    "新增「每周循环作业」模式：支持单条 ↻ 或顶部「布置新一周」一键重置未完成并顺延 7 天，无需删了重输",
                    "新增记账「AA 拼单模式」：支持跨账户垫付并按一笔净支出入账，同步更新双账户余额",
                    "移除语音转文字输入入口，保持界面简洁专注"
                )
            ),
            VersionEvolutionEntry(
                version = "v2.6",
                date = "Schema v5 · DB v7",
                highlights = listOf(
                    "精简图片附件功能与冗余依赖，导出 JSON 结构更纯净（兼容导入旧版备份）",
                    "新增记账专属数字键盘（0-9、.、+、-、(备注)），支持 10+20(午餐)+30.5 分项备注拆账",
                    "新增「补账模式（不扣减账户余额）」，仅计入统计不改动现有余额",
                    "修复自定义标签无法添加的 Bug 并永久保存标签；任务页改为全页流畅滚动",
                    "支持按任务勾选是否显示在锁屏浮窗，顶部改为统计浮窗/非浮窗未完成数量",
                    "新增锁屏完成、记账/任务/日记删除二次确认弹窗，防止误触丢失",
                    "新增任务与日记持久草稿自动保存，退出未点保存下次打开自动恢复",
                    "在设置底部新增版本进化史卡片，持续记录每次迭代"
                )
            ),
            VersionEvolutionEntry(
                version = "v2.5",
                date = "Schema v4 · DB v6",
                highlights = listOf(
                    "新增智能记账模块：支持多账户资产校准、资产净值隐藏、分类预算预警及 10+20+30.5 表达式拆账",
                    "增强锁屏任务开机自启与全屏浮窗授权引导"
                )
            ),
            VersionEvolutionEntry(
                version = "v2.4",
                date = "Schema v3 · DB v5",
                highlights = listOf(
                    "新增锁屏任务常驻通知与亮屏任务浮窗（支持独立速记，不暴露隐私日记和账本）"
                )
            ),
            VersionEvolutionEntry(
                version = "v2.2 ~ v2.3",
                date = "Schema v2",
                highlights = listOf(
                    "新增单文件 JSON 全局导出/导入（自动同步至 Download/DailyFlow）、SHA-256 隐私密码锁（支持整机/仅日记锁定）"
                )
            ),
            VersionEvolutionEntry(
                version = "v1.0 ~ v2.1",
                date = "Initial Release",
                highlights = listOf(
                    "上线每日任务清单、成长日历打卡、随心心情日记三大核心模块"
                )
            )
        )
    }

    var expanded by remember { mutableStateOf(true) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_version_history_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(AmberTertiary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Timeline, contentDescription = null, tint = AmberTertiary)
                    }
                    Column {
                        Text(
                            text = "版本进化史",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "当前：DailyFlow v2.9 · 记录每次升级新增特性",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "收起版本进化史" else "展开版本进化史",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (expanded) {
                entries.forEachIndexed { index, entry ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (index == 0) {
                            IndigoPrimary.copy(alpha = 0.08f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = entry.version,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (index == 0) IndigoPrimary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = entry.date,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            entry.highlights.forEach { line ->
                                Text(
                                    text = "• $line",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

