package com.example.ui.components

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.DiaryEntry
import com.example.data.model.Mood
import com.example.data.model.Weather
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.TealSecondary
import com.example.util.DiaryDraft
import com.example.util.DraftStorage
import com.example.util.FileHelper
import com.example.util.TagPrefs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiaryEditDialog(
    diary: DiaryEntry? = null,
    availableTags: List<String>,
    onDismiss: () -> Unit,
    onSave: (
        dateString: String,
        title: String,
        content: String,
        mood: String,
        weather: String,
        tags: String,
        isEncrypted: Boolean
    ) -> Unit,
    onAddCustomTag: (String) -> Unit,
    onDeleteCustomTag: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val targetDiaryId = diary?.id ?: 0L
    val defaultDate = remember(diary) { diary?.dateString ?: FileHelper.getTodayDateString() }
    val savedDraft = remember(targetDiaryId) {
        DraftStorage.loadDiaryDraft(context, targetDiaryId)
    }
    val initialShouldRestoreDraft = remember(targetDiaryId, savedDraft) {
        if (savedDraft == null) {
            false
        } else if (diary == null) {
            savedDraft.title.isNotBlank() ||
                savedDraft.content.isNotBlank() ||
                savedDraft.isEncrypted
        } else {
            savedDraft.dateString != diary.dateString ||
                savedDraft.title != diary.title ||
                savedDraft.content != diary.content ||
                savedDraft.mood != diary.mood ||
                savedDraft.weather != diary.weather ||
                savedDraft.tags != diary.tags ||
                savedDraft.isEncrypted != diary.isEncrypted
        }
    }

    var dateString by remember {
        mutableStateOf(
            if (initialShouldRestoreDraft && savedDraft!!.dateString.isNotBlank()) savedDraft.dateString else defaultDate
        )
    }
    var title by remember {
        mutableStateOf(if (initialShouldRestoreDraft) savedDraft!!.title else (diary?.title ?: ""))
    }
    var content by remember {
        mutableStateOf(if (initialShouldRestoreDraft) savedDraft!!.content else (diary?.content ?: ""))
    }
    var selectedMood by remember {
        mutableStateOf(
            if (initialShouldRestoreDraft) {
                try {
                    Mood.valueOf(savedDraft!!.mood)
                } catch (_: Exception) {
                    Mood.HAPPY
                }
            } else {
                diary?.getMoodEnum() ?: Mood.HAPPY
            }
        )
    }
    var selectedWeather by remember {
        mutableStateOf(
            if (initialShouldRestoreDraft) {
                try {
                    Weather.valueOf(savedDraft!!.weather)
                } catch (_: Exception) {
                    Weather.SUNNY
                }
            } else {
                diary?.getWeatherEnum() ?: Weather.SUNNY
            }
        )
    }
    var tagsInput by remember {
        mutableStateOf(if (initialShouldRestoreDraft) savedDraft!!.tags else (diary?.tags ?: "日常"))
    }
    var isEncrypted by remember {
        mutableStateOf(if (initialShouldRestoreDraft) savedDraft!!.isEncrypted else (diary?.isEncrypted ?: false))
    }

    var showCustomTagField by remember { mutableStateOf(false) }
    var customTagInput by remember { mutableStateOf("") }
    var localExtraTags by remember { mutableStateOf<List<String>>(emptyList()) }
    var deletedTagsLocally by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDeleteTag by remember { mutableStateOf<String?>(null) }
    var showDraftRestoredBanner by remember { mutableStateOf(initialShouldRestoreDraft) }
    var draftHandledExplicitly by remember { mutableStateOf(false) }

    fun hasMeaningfulChanges(): Boolean {
        return if (diary == null) {
            title.isNotBlank() ||
                content.isNotBlank() ||
                isEncrypted ||
                tagsInput != "日常" ||
                selectedMood != Mood.HAPPY ||
                selectedWeather != Weather.SUNNY ||
                dateString != defaultDate
        } else {
            dateString != diary.dateString ||
                title != diary.title ||
                content != diary.content ||
                selectedMood.name != diary.mood ||
                selectedWeather.name != diary.weather ||
                tagsInput != diary.tags ||
                isEncrypted != diary.isEncrypted
        }
    }

    fun persistDraftIfNeeded() {
        if (draftHandledExplicitly) return
        if (hasMeaningfulChanges()) {
            DraftStorage.saveDiaryDraft(
                context,
                DiaryDraft(
                    targetDiaryId = targetDiaryId,
                    dateString = dateString,
                    title = title,
                    content = content,
                    mood = selectedMood.name,
                    weather = selectedWeather.name,
                    tags = tagsInput,
                    isEncrypted = isEncrypted,
                    savedAt = System.currentTimeMillis()
                )
            )
        } else {
            DraftStorage.clearDiaryDraft(context, targetDiaryId)
        }
    }

    LaunchedEffect(dateString, title, content, selectedMood, selectedWeather, tagsInput, isEncrypted) {
        persistDraftIfNeeded()
    }

    DisposableEffect(targetDiaryId) {
        onDispose {
            persistDraftIfNeeded()
        }
    }

    val quickTags = TagPrefs.BUILTIN_DIARY_TAGS
    val selectedTagList = remember(tagsInput) {
        tagsInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }
    val combinedTags = remember(availableTags, localExtraTags, selectedTagList, deletedTagsLocally) {
        (quickTags + availableTags + localExtraTags + selectedTagList)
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
                .testTag("diary_edit_dialog"),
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
                        text = if (diary == null) "写日记 / 今日心声" else "编辑日记",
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
                        color = TealSecondary.copy(alpha = 0.12f),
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
                                color = TealSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(
                                onClick = {
                                    DraftStorage.clearDiaryDraft(context, targetDiaryId)
                                    dateString = defaultDate
                                    title = diary?.title ?: ""
                                    content = diary?.content ?: ""
                                    selectedMood = diary?.getMoodEnum() ?: Mood.HAPPY
                                    selectedWeather = diary?.getWeatherEnum() ?: Weather.SUNNY
                                    tagsInput = diary?.tags ?: "日常"
                                    isEncrypted = diary?.isEncrypted ?: false
                                    showDraftRestoredBanner = false
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("diary_discard_draft_btn")
                            ) {
                                Text("丢弃草稿")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Scrollable Content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Date & Weather selection bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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

                        // Weather icons
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Weather.values().forEach { weather ->
                                val isSelected = selectedWeather == weather
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                                        )
                                        .clickable { selectedWeather = weather },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(weather.emoji, style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                    }

                    // Mood selector
                    Text(
                        text = "今日心情",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Mood.values().forEach { mood ->
                            val isSelected = selectedMood == mood
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) TealSecondary.copy(alpha = 0.2f) else Color.Transparent
                                    )
                                    .clickable { selectedMood = mood }
                                    .padding(vertical = 8.dp, horizontal = 6.dp)
                            ) {
                                Text(mood.emoji, style = MaterialTheme.typography.headlineSmall)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    mood.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) TealSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }

                    // Diary Title Input
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("日记标题 *") },
                        placeholder = { Text("记录今天的一句话或主题...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("diary_title_input"),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )

                    // Tags selector with custom tag add & delete support
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "心情与标签（自定义标签右侧 × 可删除）",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            combinedTags.forEach { tag ->
                                val active = selectedTagList.any { it == tag }
                                val isCustomTag = !TagPrefs.isBuiltInTag(tag)
                                FilterChip(
                                    selected = active,
                                    onClick = {
                                        val currentList = selectedTagList.toMutableList()
                                        if (active) {
                                            currentList.removeAll { it == tag }
                                        } else {
                                            currentList.add(tag)
                                        }
                                        tagsInput = currentList.joinToString(", ")
                                    },
                                    label = { Text(tag) },
                                    trailingIcon = if (isCustomTag) {
                                        {
                                            IconButton(
                                                onClick = { pendingDeleteTag = tag },
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .testTag("diary_delete_tag_$tag")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "删除自定义标签 $tag",
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    } else null
                                )
                            }
                            AssistChip(
                                onClick = { showCustomTagField = !showCustomTagField },
                                label = { Text("+ 自定义") },
                                modifier = Modifier.testTag("diary_add_custom_tag_chip")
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
                                    label = { Text("新建日记标签") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("diary_custom_tag_input"),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                Button(
                                    onClick = {
                                        val clean = customTagInput.trim()
                                        if (clean.isNotEmpty()) {
                                            onAddCustomTag(clean)
                                            deletedTagsLocally = deletedTagsLocally - clean
                                            localExtraTags = (localExtraTags + clean).distinct()
                                            val currentList = selectedTagList.toMutableList()
                                            if (!currentList.contains(clean)) {
                                                currentList.add(clean)
                                                tagsInput = currentList.joinToString(", ")
                                            }
                                            customTagInput = ""
                                            showCustomTagField = false
                                        }
                                    },
                                    enabled = customTagInput.trim().isNotEmpty(),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("diary_apply_custom_tag_btn")
                                ) {
                                    Text("添加")
                                }
                            }
                        }
                    }

                    // Diary Content Textarea
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("日记正文 *") },
                        placeholder = { Text("记录今天的所思所想、发生的故事、值得感恩的事物...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("diary_content_input"),
                        shape = RoundedCornerShape(12.dp),
                        minLines = 6,
                        maxLines = 14
                    )

                    // Privacy Encryption Lock Switch
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        shape = RoundedCornerShape(16.dp)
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
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = if (isEncrypted) IndigoPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Column {
                                    Text(
                                        text = "设为私密日记",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "日记列表内容打码保护，需密码解锁查看",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Switch(
                                checked = isEncrypted,
                                onCheckedChange = { isEncrypted = it }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Bottom Actions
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
                            if (title.isNotBlank() || content.isNotBlank()) {
                                val pendingCustom = customTagInput.trim()
                                val finalTags = if (showCustomTagField && pendingCustom.isNotEmpty()) {
                                    onAddCustomTag(pendingCustom)
                                    val list = selectedTagList.toMutableList()
                                    if (!list.contains(pendingCustom)) list.add(pendingCustom)
                                    list.joinToString(", ")
                                } else {
                                    tagsInput
                                }
                                draftHandledExplicitly = true
                                DraftStorage.clearDiaryDraft(context, targetDiaryId)
                                onSave(
                                    dateString,
                                    title.ifBlank { "无题日记" },
                                    content,
                                    selectedMood.name,
                                    selectedWeather.name,
                                    finalTags,
                                    isEncrypted
                                )
                                onDismiss()
                            }
                        },
                        enabled = title.isNotBlank() || content.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("diary_save_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("保存日记")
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
                Text("确定删除自定义标签「$tagToDelete」吗？删除后它将从标签选择池移除。")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCustomTag(tagToDelete)
                        localExtraTags = localExtraTags.filterNot { it == tagToDelete }
                        deletedTagsLocally = deletedTagsLocally + tagToDelete
                        tagsInput = selectedTagList.filterNot { it == tagToDelete }.joinToString(", ")
                        pendingDeleteTag = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("diary_confirm_delete_tag_btn")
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
