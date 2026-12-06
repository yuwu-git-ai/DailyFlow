package com.example.ui.components

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Priority
import com.example.data.model.TaskItem
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.PriorityHighColor
import com.example.ui.theme.PriorityLowColor
import com.example.ui.theme.PriorityMediumColor
import com.example.util.DraftStorage
import com.example.util.FileHelper
import com.example.util.TaskDraft
import java.util.Calendar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskEditDialog(
    task: TaskItem? = null,
    availableTags: List<String>,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        description: String,
        dueDate: Long?,
        hasReminder: Boolean,
        reminderTime: Long?,
        priority: Priority,
        categoryTag: String,
        showOnLockScreen: Boolean
    ) -> Unit,
    onAddCustomTag: (String) -> Unit,
    onTriggerVoiceInput: (targetField: String) -> Unit,
    voiceInputResult: Pair<String, String>? = null
) {
    val context = LocalContext.current
    val targetTaskId = task?.id ?: 0L
    val savedDraft = remember(targetTaskId) {
        DraftStorage.loadTaskDraft(context, targetTaskId)
    }
    val initialShouldRestoreDraft = remember(targetTaskId, savedDraft) {
        if (savedDraft == null) {
            false
        } else if (task == null) {
            savedDraft.title.isNotBlank() ||
                savedDraft.description.isNotBlank() ||
                savedDraft.dueDate != null ||
                savedDraft.hasReminder ||
                savedDraft.showOnLockScreen
        } else {
            savedDraft.title != task.title ||
                savedDraft.description != task.description ||
                savedDraft.priority != task.priority ||
                savedDraft.categoryTag != task.categoryTag ||
                savedDraft.dueDate != task.dueDate ||
                savedDraft.hasReminder != task.hasReminder ||
                savedDraft.reminderTime != task.reminderTime ||
                savedDraft.showOnLockScreen != task.showOnLockScreen
        }
    }

    var title by remember {
        mutableStateOf(if (initialShouldRestoreDraft) savedDraft!!.title else (task?.title ?: ""))
    }
    var description by remember {
        mutableStateOf(if (initialShouldRestoreDraft) savedDraft!!.description else (task?.description ?: ""))
    }
    var priority by remember {
        mutableStateOf(
            if (initialShouldRestoreDraft) {
                try {
                    Priority.valueOf(savedDraft!!.priority)
                } catch (_: Exception) {
                    Priority.MEDIUM
                }
            } else {
                task?.getPriorityEnum() ?: Priority.MEDIUM
            }
        )
    }
    var categoryTag by remember {
        mutableStateOf(
            if (initialShouldRestoreDraft) savedDraft!!.categoryTag else (task?.categoryTag ?: "工作")
        )
    }
    var customTagInput by remember { mutableStateOf("") }
    var showCustomTagField by remember { mutableStateOf(false) }
    var localExtraTags by remember { mutableStateOf<List<String>>(emptyList()) }

    var dueDateMillis by remember {
        mutableStateOf(if (initialShouldRestoreDraft) savedDraft!!.dueDate else task?.dueDate)
    }
    var hasReminder by remember {
        mutableStateOf(if (initialShouldRestoreDraft) savedDraft!!.hasReminder else (task?.hasReminder ?: false))
    }
    var reminderTimeMillis by remember {
        mutableStateOf(if (initialShouldRestoreDraft) savedDraft!!.reminderTime else task?.reminderTime)
    }
    var showOnLockScreen by remember {
        mutableStateOf(
            if (initialShouldRestoreDraft) savedDraft!!.showOnLockScreen else (task?.showOnLockScreen ?: false)
        )
    }
    var showDraftRestoredBanner by remember { mutableStateOf(initialShouldRestoreDraft) }
    var draftHandledExplicitly by remember { mutableStateOf(false) }

    fun hasMeaningfulChanges(): Boolean {
        return if (task == null) {
            title.isNotBlank() ||
                description.isNotBlank() ||
                dueDateMillis != null ||
                hasReminder ||
                showOnLockScreen ||
                categoryTag != "工作" ||
                priority != Priority.MEDIUM
        } else {
            title != task.title ||
                description != task.description ||
                priority.name != task.priority ||
                categoryTag != task.categoryTag ||
                dueDateMillis != task.dueDate ||
                hasReminder != task.hasReminder ||
                reminderTimeMillis != task.reminderTime ||
                showOnLockScreen != task.showOnLockScreen
        }
    }

    fun persistDraftIfNeeded() {
        if (draftHandledExplicitly) return
        if (hasMeaningfulChanges()) {
            DraftStorage.saveTaskDraft(
                context,
                TaskDraft(
                    targetTaskId = targetTaskId,
                    title = title,
                    description = description,
                    priority = priority.name,
                    categoryTag = categoryTag,
                    dueDate = dueDateMillis,
                    hasReminder = hasReminder,
                    reminderTime = reminderTimeMillis,
                    showOnLockScreen = showOnLockScreen,
                    savedAt = System.currentTimeMillis()
                )
            )
        } else {
            DraftStorage.clearTaskDraft(context, targetTaskId)
        }
    }

    LaunchedEffect(
        title,
        description,
        priority,
        categoryTag,
        dueDateMillis,
        hasReminder,
        reminderTimeMillis,
        showOnLockScreen
    ) {
        persistDraftIfNeeded()
    }

    DisposableEffect(targetTaskId) {
        onDispose {
            persistDraftIfNeeded()
        }
    }

    // Handle voice input updates
    LaunchedEffect(voiceInputResult) {
        voiceInputResult?.let { (field, text) ->
            if (field == "task_title") {
                title = if (title.isBlank()) text else "$title $text"
            } else if (field == "task_desc") {
                description = if (description.isBlank()) text else "$description $text"
            }
        }
    }

    val defaultTags = listOf("工作", "学习", "生活", "健康", "随笔", "财务")
    val combinedTags = remember(availableTags, localExtraTags, categoryTag) {
        (defaultTags + availableTags + localExtraTags + listOf(categoryTag))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    Dialog(
        onDismissRequest = {
            persistDraftIfNeeded()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .testTag("task_edit_dialog"),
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
                        text = if (task == null) "新建待办任务" else "编辑待办任务",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = {
                        persistDraftIfNeeded()
                        onDismiss()
                    }) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                }

                if (showDraftRestoredBanner) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = IndigoPrimary.copy(alpha = 0.1f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "已自动恢复上次未保存草稿",
                                style = MaterialTheme.typography.labelMedium,
                                color = IndigoPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(
                                onClick = {
                                    DraftStorage.clearTaskDraft(context, targetTaskId)
                                    title = task?.title ?: ""
                                    description = task?.description ?: ""
                                    priority = task?.getPriorityEnum() ?: Priority.MEDIUM
                                    categoryTag = task?.categoryTag ?: "工作"
                                    dueDateMillis = task?.dueDate
                                    hasReminder = task?.hasReminder ?: false
                                    reminderTimeMillis = task?.reminderTime
                                    showOnLockScreen = task?.showOnLockScreen ?: false
                                    showDraftRestoredBanner = false
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("task_discard_draft_btn")
                            ) {
                                Text("丢弃草稿")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Scrollable Content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Title Input with Voice Button
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("任务标题 *") },
                        placeholder = { Text("例如：撰写项目策划方案...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("task_title_input"),
                        trailingIcon = {
                            IconButton(
                                onClick = { onTriggerVoiceInput("task_title") },
                                modifier = Modifier.testTag("task_title_voice_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = "语音输入标题",
                                    tint = IndigoPrimary
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = false,
                        maxLines = 3
                    )

                    // Description Input with Voice Button
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("详细备注 / 步骤清单 (可选)") },
                        placeholder = { Text("添加详细描述、子任务或备忘要点...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("task_desc_input"),
                        trailingIcon = {
                            IconButton(
                                onClick = { onTriggerVoiceInput("task_desc") },
                                modifier = Modifier.testTag("task_desc_voice_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = "语音输入描述",
                                    tint = IndigoPrimary
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        minLines = 3,
                        maxLines = 6
                    )

                    // Priority Section
                    Text(
                        text = "优先级",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val priorities = listOf(
                            Triple(Priority.HIGH, "紧急高", PriorityHighColor),
                            Triple(Priority.MEDIUM, "普通中", PriorityMediumColor),
                            Triple(Priority.LOW, "轻缓低", PriorityLowColor)
                        )
                        for ((p, label, color) in priorities) {
                            val selected = (priority == p)
                            FilterChip(
                                selected = selected,
                                onClick = { priority = p },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = color.copy(alpha = 0.2f),
                                    selectedLabelColor = color
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = if (selected) color else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Category Tag Selection
                    Text(
                        text = "标签分类",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        combinedTags.forEach { tag ->
                            val isSelected = categoryTag == tag
                            InputChip(
                                selected = isSelected,
                                onClick = { categoryTag = tag },
                                label = { Text(tag) },
                                shape = RoundedCornerShape(8.dp)
                            )
                        }
                        AssistChip(
                            onClick = { showCustomTagField = !showCustomTagField },
                            label = { Text("+ 自定义") },
                            modifier = Modifier.testTag("task_add_custom_tag_chip")
                        )
                    }

                    if (showCustomTagField) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customTagInput,
                                onValueChange = { customTagInput = it },
                                label = { Text("新建标签名") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("task_custom_tag_input"),
                                shape = RoundedCornerShape(10.dp)
                            )
                            Button(
                                onClick = {
                                    val clean = customTagInput.trim()
                                    if (clean.isNotEmpty()) {
                                        onAddCustomTag(clean)
                                        localExtraTags = (localExtraTags + clean).distinct()
                                        categoryTag = clean
                                        customTagInput = ""
                                        showCustomTagField = false
                                    }
                                },
                                enabled = customTagInput.trim().isNotEmpty(),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("task_apply_custom_tag_btn")
                            ) {
                                Text("应用")
                            }
                        }
                    }

                    // Lock-screen floating visibility switch
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (showOnLockScreen)
                                IndigoPrimary.copy(alpha = 0.08f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ScreenLockPortrait,
                                    contentDescription = null,
                                    tint = if (showOnLockScreen) IndigoPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Column {
                                    Text(
                                        text = "显示在锁屏任务浮窗",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "默认不加入，勾选后该待办才会显示在锁屏浮窗中",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = showOnLockScreen,
                                onCheckedChange = { showOnLockScreen = it },
                                modifier = Modifier.testTag("task_show_lockscreen_switch")
                            )
                        }
                    }

                    // Due Date & Time Section
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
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
                                        imageVector = Icons.Default.CalendarToday,
                                        contentDescription = null,
                                        tint = IndigoPrimary
                                    )
                                    Text(
                                        text = "截止日期",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                if (dueDateMillis != null) {
                                    TextButton(onClick = {
                                        dueDateMillis = null
                                        hasReminder = false
                                        reminderTimeMillis = null
                                    }) {
                                        Text("清除日期")
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = if (dueDateMillis != null)
                                    "已设定：${FileHelper.formatDate(dueDateMillis!!, "yyyy年MM月dd日 HH:mm")}"
                                else "未设定截止时间",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (dueDateMillis != null) IndigoPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        showDateTimePicker(context, dueDateMillis) { selectedMillis ->
                                            dueDateMillis = selectedMillis
                                            if (hasReminder && reminderTimeMillis == null) {
                                                reminderTimeMillis = selectedMillis
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(if (dueDateMillis == null) "选择截止时间" else "更改时间")
                                }

                                OutlinedButton(
                                    onClick = {
                                        val cal = Calendar.getInstance().apply {
                                            set(Calendar.HOUR_OF_DAY, 20)
                                            set(Calendar.MINUTE, 0)
                                        }
                                        dueDateMillis = cal.timeInMillis
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("今晚8点")
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider()
                            Spacer(modifier = Modifier.height(12.dp))

                            // Reminder Switch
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
                                        imageVector = Icons.Default.NotificationsActive,
                                        contentDescription = null,
                                        tint = if (hasReminder) AmberTertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Column {
                                        Text(
                                            text = "定时通知提醒",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "到达预定时刻弹出通知提醒",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Switch(
                                    checked = hasReminder,
                                    onCheckedChange = { checked ->
                                        hasReminder = checked
                                        if (checked && reminderTimeMillis == null) {
                                            reminderTimeMillis = dueDateMillis ?: (System.currentTimeMillis() + 60 * 60 * 1000)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Bottom Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            persistDraftIfNeeded()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("暂存退出")
                    }

                    Button(
                        onClick = {
                            if (title.isNotBlank()) {
                                val pendingCustom = customTagInput.trim()
                                val finalTag = if (showCustomTagField && pendingCustom.isNotEmpty()) {
                                    onAddCustomTag(pendingCustom)
                                    pendingCustom
                                } else {
                                    categoryTag
                                }
                                draftHandledExplicitly = true
                                DraftStorage.clearTaskDraft(context, targetTaskId)
                                onSave(
                                    title,
                                    description,
                                    dueDateMillis,
                                    hasReminder,
                                    if (hasReminder) (reminderTimeMillis ?: dueDateMillis) else null,
                                    priority,
                                    finalTag,
                                    showOnLockScreen
                                )
                                onDismiss()
                            }
                        },
                        enabled = title.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("task_save_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("保存任务")
                    }
                }
            }
        }
    }
}

fun showDateTimePicker(
    context: Context,
    initialMillis: Long?,
    onSelected: (Long) -> Unit
) {
    val cal = Calendar.getInstance().apply {
        if (initialMillis != null) {
            timeInMillis = initialMillis
        }
    }

    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            cal.set(Calendar.YEAR, year)
            cal.set(Calendar.MONTH, month)
            cal.set(Calendar.DAY_OF_MONTH, dayOfMonth)

            TimePickerDialog(
                context,
                { _, hourOfDay, minute ->
                    cal.set(Calendar.HOUR_OF_DAY, hourOfDay)
                    cal.set(Calendar.MINUTE, minute)
                    cal.set(Calendar.SECOND, 0)
                    onSelected(cal.timeInMillis)
                },
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE),
                true
            ).show()
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH)
    ).show()
}
