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
import com.example.data.model.TaskPlanEntity
import com.example.data.model.TaskRepeatType
import com.example.data.model.TaskSubtask
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.PriorityHighColor
import com.example.ui.theme.PriorityLowColor
import com.example.ui.theme.PriorityMediumColor
import com.example.ui.theme.TealSecondary
import com.example.util.DraftStorage
import com.example.util.FileHelper
import com.example.util.TagPrefs
import com.example.util.TaskDraft
import java.util.Calendar
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskEditDialog(
    task: TaskItem? = null,
    availableTags: List<String>,
    plans: List<TaskPlanEntity> = emptyList(),
    initialPlanId: Long = 0L,
    initialCategoryTag: String? = null,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        description: String,
        dueDate: Long?,
        hasReminder: Boolean,
        reminderTime: Long?,
        priority: Priority,
        categoryTag: String,
        showOnLockScreen: Boolean,
        isWeeklyTask: Boolean,
        subtasksJson: String,
        planId: Long,
        repeatType: TaskRepeatType,
        repeatReminderEnabled: Boolean,
        repeatReminderDayOfWeek: Int,
        repeatReminderHour: Int,
        repeatReminderMinute: Int,
        autoPinOnDue: Boolean
    ) -> Unit,
    onAddCustomTag: (String) -> Unit,
    onDeleteCustomTag: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val targetTaskId = task?.id ?: 0L
    val defaultNewTag = remember(initialCategoryTag) {
        initialCategoryTag?.trim()?.takeIf { it.isNotEmpty() } ?: "工作"
    }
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
                savedDraft.showOnLockScreen ||
                savedDraft.isWeeklyTask ||
                savedDraft.repeatType != TaskRepeatType.NONE.name ||
                savedDraft.repeatReminderEnabled ||
                savedDraft.autoPinOnDue ||
                TaskItem.decodeSubtasksJson(savedDraft.subtasksJson).isNotEmpty()
        } else {
            savedDraft.title != task.title ||
                savedDraft.description != task.description ||
                savedDraft.priority != task.priority ||
                savedDraft.categoryTag != task.categoryTag ||
                savedDraft.dueDate != task.dueDate ||
                savedDraft.hasReminder != task.hasReminder ||
                savedDraft.reminderTime != task.reminderTime ||
                savedDraft.showOnLockScreen != task.showOnLockScreen ||
                savedDraft.isWeeklyTask != task.isWeeklyTask ||
                savedDraft.planId != task.planId ||
                savedDraft.repeatType != task.repeatType ||
                savedDraft.repeatReminderEnabled != task.repeatReminderEnabled ||
                savedDraft.repeatReminderDayOfWeek != task.repeatReminderDayOfWeek ||
                savedDraft.repeatReminderHour != task.repeatReminderHour ||
                savedDraft.repeatReminderMinute != task.repeatReminderMinute ||
                savedDraft.autoPinOnDue != task.autoPinOnDue ||
                savedDraft.subtasksJson != task.subtasksJson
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
            if (initialShouldRestoreDraft) savedDraft!!.categoryTag else (task?.categoryTag ?: defaultNewTag)
        )
    }
    var customTagInput by remember { mutableStateOf("") }
    var showCustomTagField by remember { mutableStateOf(false) }
    var localExtraTags by remember { mutableStateOf<List<String>>(emptyList()) }
    var deletedTagsLocally by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDeleteTag by remember { mutableStateOf<String?>(null) }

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
    var planId by remember {
        mutableStateOf(
            if (initialShouldRestoreDraft) savedDraft!!.planId else (task?.planId ?: initialPlanId)
        )
    }
    var repeatType by remember {
        mutableStateOf(
            if (initialShouldRestoreDraft) {
                try {
                    TaskRepeatType.valueOf(savedDraft!!.repeatType)
                } catch (_: Exception) {
                    if (savedDraft!!.isWeeklyTask) TaskRepeatType.WEEKLY else TaskRepeatType.NONE
                }
            } else {
                task?.getRepeatTypeEnum() ?: TaskRepeatType.NONE
            }
        )
    }
    var repeatReminderEnabled by remember {
        mutableStateOf(
            if (initialShouldRestoreDraft) savedDraft!!.repeatReminderEnabled else (task?.repeatReminderEnabled ?: false)
        )
    }
    var repeatReminderDayOfWeek by remember {
        mutableStateOf(
            if (initialShouldRestoreDraft) savedDraft!!.repeatReminderDayOfWeek else (task?.repeatReminderDayOfWeek ?: 5)
        )
    }
    var repeatReminderHour by remember {
        mutableStateOf(
            if (initialShouldRestoreDraft) savedDraft!!.repeatReminderHour else (task?.repeatReminderHour ?: 20)
        )
    }
    var repeatReminderMinute by remember {
        mutableStateOf(
            if (initialShouldRestoreDraft) savedDraft!!.repeatReminderMinute else (task?.repeatReminderMinute ?: 0)
        )
    }
    var autoPinOnDue by remember {
        mutableStateOf(
            if (initialShouldRestoreDraft) savedDraft!!.autoPinOnDue else (task?.autoPinOnDue ?: false)
        )
    }

    var subtasks by remember {
        mutableStateOf(
            if (initialShouldRestoreDraft) {
                TaskItem.decodeSubtasksJson(savedDraft!!.subtasksJson)
            } else {
                task?.getSubtasks() ?: emptyList()
            }
        )
    }
    var newSubtaskInput by remember { mutableStateOf("") }
    var showDraftRestoredBanner by remember { mutableStateOf(initialShouldRestoreDraft) }
    var draftHandledExplicitly by remember { mutableStateOf(false) }

    val currentSubtasksJson = remember(subtasks) { TaskItem.encodeSubtasksJson(subtasks) }

    fun hasMeaningfulChanges(): Boolean {
        return if (task == null) {
            title.isNotBlank() ||
                description.isNotBlank() ||
                dueDateMillis != null ||
                hasReminder ||
                showOnLockScreen ||
                repeatType != TaskRepeatType.NONE ||
                repeatReminderEnabled ||
                autoPinOnDue ||
                subtasks.isNotEmpty() ||
                planId != initialPlanId ||
                categoryTag != defaultNewTag ||
                priority != Priority.MEDIUM
        } else {
            title != task.title ||
                description != task.description ||
                priority.name != task.priority ||
                categoryTag != task.categoryTag ||
                dueDateMillis != task.dueDate ||
                hasReminder != task.hasReminder ||
                reminderTimeMillis != task.reminderTime ||
                showOnLockScreen != task.showOnLockScreen ||
                planId != task.planId ||
                repeatType != task.getRepeatTypeEnum() ||
                repeatReminderEnabled != task.repeatReminderEnabled ||
                repeatReminderDayOfWeek != task.repeatReminderDayOfWeek ||
                repeatReminderHour != task.repeatReminderHour ||
                repeatReminderMinute != task.repeatReminderMinute ||
                autoPinOnDue != task.autoPinOnDue ||
                currentSubtasksJson != task.subtasksJson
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
                    isWeeklyTask = repeatType == TaskRepeatType.WEEKLY,
                    subtasksJson = currentSubtasksJson,
                    planId = planId,
                    repeatType = repeatType.name,
                    repeatReminderEnabled = repeatReminderEnabled,
                    repeatReminderDayOfWeek = repeatReminderDayOfWeek,
                    repeatReminderHour = repeatReminderHour,
                    repeatReminderMinute = repeatReminderMinute,
                    autoPinOnDue = autoPinOnDue,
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
        showOnLockScreen,
        planId,
        repeatType,
        repeatReminderEnabled,
        repeatReminderDayOfWeek,
        repeatReminderHour,
        repeatReminderMinute,
        autoPinOnDue,
        currentSubtasksJson
    ) {
        persistDraftIfNeeded()
    }

    DisposableEffect(targetTaskId) {
        onDispose {
            persistDraftIfNeeded()
        }
    }

    val defaultTags = TagPrefs.BUILTIN_TASK_TAGS
    val combinedTags = remember(availableTags, localExtraTags, categoryTag, deletedTagsLocally) {
        (defaultTags + availableTags + localExtraTags + listOf(categoryTag))
            .map { it.trim() }
            .filter { it.isNotEmpty() && !deletedTagsLocally.contains(it) }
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
                                    categoryTag = task?.categoryTag ?: defaultNewTag
                                    dueDateMillis = task?.dueDate
                                    hasReminder = task?.hasReminder ?: false
                                    reminderTimeMillis = task?.reminderTime
                                    showOnLockScreen = task?.showOnLockScreen ?: false
                                    planId = task?.planId ?: initialPlanId
                                    repeatType = task?.getRepeatTypeEnum() ?: TaskRepeatType.NONE
                                    repeatReminderEnabled = task?.repeatReminderEnabled ?: false
                                    repeatReminderDayOfWeek = task?.repeatReminderDayOfWeek ?: 5
                                    repeatReminderHour = task?.repeatReminderHour ?: 20
                                    repeatReminderMinute = task?.repeatReminderMinute ?: 0
                                    autoPinOnDue = task?.autoPinOnDue ?: false
                                    subtasks = task?.getSubtasks() ?: emptyList()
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
                    // Title Input
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("任务标题 *") },
                        placeholder = { Text("例如：高数每周习题 / 撰写项目策划方案...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("task_title_input"),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = false,
                        maxLines = 3
                    )

                    // Description Input
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("详细备注 / 章节范围 (可选)") },
                        placeholder = { Text("添加详细描述、章节页码或本周要求...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("task_desc_input"),
                        shape = RoundedCornerShape(12.dp),
                        minLines = 2,
                        maxLines = 5
                    )

                    // Subtasks Checklist Section
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (subtasks.isEmpty()) "子任务拆分 (可选)"
                                        else "子任务拆分 (${subtasks.count { it.isCompleted }}/${subtasks.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "卡片上可直接展开逐项勾选，换新周会自动重置为未完成",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = newSubtaskInput,
                                    onValueChange = { newSubtaskInput = it },
                                    placeholder = { Text("如：看回放 / 做课后题 / 订正错题") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("task_subtask_input"),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                FilledTonalButton(
                                    onClick = {
                                        val clean = newSubtaskInput.trim()
                                        if (clean.isNotEmpty()) {
                                            subtasks = subtasks + TaskSubtask(
                                                id = UUID.randomUUID().toString(),
                                                title = clean,
                                                isCompleted = false
                                            )
                                            newSubtaskInput = ""
                                        }
                                    },
                                    enabled = newSubtaskInput.trim().isNotEmpty(),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("task_add_subtask_btn")
                                ) {
                                    Text("添加")
                                }
                            }

                            if (subtasks.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    subtasks.forEachIndexed { index, sub ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Checkbox(
                                                    checked = sub.isCompleted,
                                                    onCheckedChange = { checked ->
                                                        subtasks = subtasks.map {
                                                            if (it.id == sub.id) it.copy(isCompleted = checked) else it
                                                        }
                                                    },
                                                    modifier = Modifier.testTag("task_editor_subtask_check_$index")
                                                )
                                                Text(
                                                    text = sub.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (index > 0) {
                                                    IconButton(
                                                        onClick = {
                                                            val mutable = subtasks.toMutableList()
                                                            val tmp = mutable[index - 1]
                                                            mutable[index - 1] = mutable[index]
                                                            mutable[index] = tmp
                                                            subtasks = mutable
                                                        },
                                                        modifier = Modifier.size(32.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.KeyboardArrowUp,
                                                            contentDescription = "上移子任务",
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = {
                                                        subtasks = subtasks.filterNot { it.id == sub.id }
                                                    },
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .testTag("task_editor_subtask_delete_$index")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Close,
                                                        contentDescription = "删除子任务",
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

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

                    // Category Tag Selection (custom tags have × delete button)
                    Text(
                        text = "标签分类（自定义标签右侧 × 可删除）",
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
                            val isCustomTag = !TagPrefs.isBuiltInTag(tag)
                            InputChip(
                                selected = isSelected,
                                onClick = { categoryTag = tag },
                                label = { Text(tag) },
                                trailingIcon = if (isCustomTag) {
                                    {
                                        IconButton(
                                            onClick = { pendingDeleteTag = tag },
                                            modifier = Modifier
                                                .size(20.dp)
                                                .testTag("task_delete_tag_$tag")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "删除自定义标签 $tag",
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                } else null,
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
                                        deletedTagsLocally = deletedTagsLocally - clean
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

                    // Linked Plan / Course Selector (if plans exist)
                    if (plans.isNotEmpty()) {
                        Text(
                            text = "归属课程 / 大计划（可选）",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilterChip(
                                selected = planId == 0L,
                                onClick = { planId = 0L },
                                label = { Text("独立任务") },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("task_plan_chip_0")
                            )
                            plans.forEach { p ->
                                FilterChip(
                                    selected = planId == p.id,
                                    onClick = {
                                        planId = p.id
                                        if (categoryTag == "工作" && p.categoryTag.isNotBlank()) {
                                            categoryTag = p.categoryTag
                                        }
                                    },
                                    label = { Text("${p.emoji} ${p.title}") },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("task_plan_chip_${p.id}")
                                )
                            }
                        }
                    }

                    // Repeat Type & Fixed Recurring Reminder Card (一次性 / 每天打卡 / 每周循环)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (repeatType != TaskRepeatType.NONE)
                                TealSecondary.copy(alpha = 0.1f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Repeat,
                                    contentDescription = null,
                                    tint = if (repeatType != TaskRepeatType.NONE) TealSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "周期规律与防忘提醒",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TaskRepeatType.values().forEach { type ->
                                    val selected = repeatType == type
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            repeatType = type
                                            if (type == TaskRepeatType.NONE) {
                                                repeatReminderEnabled = false
                                            }
                                        },
                                        label = { Text(type.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = TealSecondary,
                                            selectedLabelColor = androidx.compose.ui.graphics.Color.White
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("task_repeat_chip_${type.name}")
                                    )
                                }
                            }

                            Text(
                                text = when (repeatType) {
                                    TaskRepeatType.NONE -> "单次待办或截止型任务（如课程报告、期末考试）"
                                    TaskRepeatType.DAILY -> "适合每日运动、背单词、阅读：跨天零点自动重置未完成，并记录连续打卡天数"
                                    TaskRepeatType.WEEKLY -> "适合每周作业：支持按科目一键布置新一周，并累计连续完成周数"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (repeatType != TaskRepeatType.NONE) {
                                HorizontalDivider(thickness = 0.5.dp)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (repeatType == TaskRepeatType.DAILY) "每天固定时间提醒" else "每周固定星期提醒",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = if (repeatReminderEnabled) {
                                                val tStr = String.format(
                                                    java.util.Locale.US,
                                                    "%02d:%02d",
                                                    repeatReminderHour,
                                                    repeatReminderMinute
                                                )
                                                if (repeatType == TaskRepeatType.DAILY) {
                                                    "将在每天 $tStr 自动触发强提醒（已打卡则跳过）"
                                                } else {
                                                    "将在每${TaskItem.weekdayLabel(repeatReminderDayOfWeek)} $tStr 自动提醒"
                                                }
                                            } else "开启后到点自动提醒，不再忘记每周作业或每日打卡",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = repeatReminderEnabled,
                                        onCheckedChange = { repeatReminderEnabled = it },
                                        modifier = Modifier.testTag("task_repeat_reminder_switch")
                                    )
                                }

                                if (repeatReminderEnabled) {
                                    if (repeatType == TaskRepeatType.WEEKLY) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            (1..7).forEach { day ->
                                                FilterChip(
                                                    selected = repeatReminderDayOfWeek == day,
                                                    onClick = { repeatReminderDayOfWeek = day },
                                                    label = { Text(TaskItem.weekdayLabel(day)) },
                                                    modifier = Modifier.testTag("task_repeat_weekday_$day")
                                                )
                                            }
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            TimePickerDialog(
                                                context,
                                                { _, hour, minute ->
                                                    repeatReminderHour = hour
                                                    repeatReminderMinute = minute
                                                },
                                                repeatReminderHour,
                                                repeatReminderMinute,
                                                true
                                            ).show()
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("task_repeat_time_btn")
                                    ) {
                                        Icon(Icons.Default.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "固定提醒时间：${String.format(java.util.Locale.US, "%02d:%02d", repeatReminderHour, repeatReminderMinute)}（点击修改）"
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Lock-screen floating visibility & auto-pin on due switch
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (showOnLockScreen || autoPinOnDue)
                                IndigoPrimary.copy(alpha = 0.08f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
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
                                            text = "勾选后立即常驻展示在锁屏任务浮窗中",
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

                            HorizontalDivider(thickness = 0.5.dp)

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
                                    Icon(
                                        imageVector = Icons.Default.NotificationImportant,
                                        contentDescription = null,
                                        tint = if (autoPinOnDue) AmberTertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Column {
                                        Text(
                                            text = "临近截止自动推上锁屏",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "截止前 72 小时内或逾期时自动浮现锁屏提醒",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = autoPinOnDue,
                                    onCheckedChange = { autoPinOnDue = it },
                                    modifier = Modifier.testTag("task_autopin_due_switch")
                                )
                            }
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
                                val pendingSubtask = newSubtaskInput.trim()
                                val finalSubtasks = if (pendingSubtask.isNotEmpty()) {
                                    subtasks + TaskSubtask(
                                        id = UUID.randomUUID().toString(),
                                        title = pendingSubtask,
                                        isCompleted = false
                                    )
                                } else {
                                    subtasks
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
                                    showOnLockScreen,
                                    repeatType == TaskRepeatType.WEEKLY,
                                    TaskItem.encodeSubtasksJson(finalSubtasks),
                                    planId,
                                    repeatType,
                                    repeatReminderEnabled && repeatType != TaskRepeatType.NONE,
                                    repeatReminderDayOfWeek,
                                    repeatReminderHour,
                                    repeatReminderMinute,
                                    autoPinOnDue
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

    pendingDeleteTag?.let { tagToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTag = null },
            title = { Text("删除自定义标签？", fontWeight = FontWeight.Bold) },
            text = {
                Text("确定删除自定义标签「$tagToDelete」吗？删除后它将从标签选择池移除（已保存任务上的历史显示不受影响）。")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCustomTag(tagToDelete)
                        localExtraTags = localExtraTags.filterNot { it == tagToDelete }
                        deletedTagsLocally = deletedTagsLocally + tagToDelete
                        if (categoryTag == tagToDelete) {
                            categoryTag = "工作"
                        }
                        pendingDeleteTag = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("task_confirm_delete_tag_btn")
                ) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTag = null }) {
                    Text("取消")
                }
            }
        )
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
