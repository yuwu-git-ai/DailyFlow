package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.DailyFlowApplication
import com.example.core.module.AppModuleDescriptor
import com.example.data.model.AccountingAccountEntity
import com.example.data.model.AccountingBudgetEntity
import com.example.data.model.AccountingCategoryEntity
import com.example.data.model.AccountingRecord
import com.example.data.model.AccountingType
import com.example.data.model.DiaryEntry
import com.example.data.model.GrowthLog
import com.example.data.model.Priority
import com.example.data.model.SyncDataPayload
import com.example.data.model.TaskItem
import com.example.data.model.TaskPlanEntity
import com.example.data.model.TaskRepeatType
import com.example.data.repository.AccountingRepository
import com.example.data.repository.DiaryRepository
import com.example.data.repository.GenericModuleRepository
import com.example.data.repository.GrowthRepository
import com.example.data.repository.TaskRepository
import com.example.data.security.SecurityManager
import com.example.lockscreen.LockScreenPrefs
import com.example.lockscreen.LockScreenTaskManager
import com.example.util.FileHelper
import com.example.util.ReminderScheduler
import com.example.util.TagPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Calendar

enum class TaskDateFilter(val label: String) {
    TODAY("今天"),
    TOMORROW("明天"),
    UPCOMING("未来"),
    ALL("全部")
}

enum class TaskStatusFilter(val label: String) {
    ALL("全部"),
    PENDING("进行中"),
    COMPLETED("已完成")
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as DailyFlowApplication
    private val taskRepository: TaskRepository = app.taskRepository
    private val diaryRepository: DiaryRepository = app.diaryRepository
    private val growthRepository: GrowthRepository = app.growthRepository
    private val accountingRepository: AccountingRepository = app.accountingRepository
    private val genericModuleRepository: GenericModuleRepository = app.genericModuleRepository
    private val moduleRegistry = app.moduleRegistry
    private val securityManager: SecurityManager = app.securityManager

    val moduleDescriptors: List<AppModuleDescriptor> = moduleRegistry.getDescriptors()

    val allTasks: StateFlow<List<TaskItem>> = taskRepository.allTasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPlans: StateFlow<List<TaskPlanEntity>> = taskRepository.allPlans
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allDiaries: StateFlow<List<DiaryEntry>> = diaryRepository.allDiaries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allGrowthLogs: StateFlow<List<GrowthLog>> = growthRepository.allGrowthLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allAccountingRecords: StateFlow<List<AccountingRecord>> = accountingRepository.allRecords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allAccountingAccounts: StateFlow<List<AccountingAccountEntity>> = accountingRepository.allAccounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allAccountingCategories: StateFlow<List<AccountingCategoryEntity>> = accountingRepository.allCategories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allAccountingBudgets: StateFlow<List<AccountingBudgetEntity>> = accountingRepository.allBudgets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Task Filters
    private val _dateFilter = MutableStateFlow(TaskDateFilter.TODAY)
    val dateFilter = _dateFilter.asStateFlow()

    private val _statusFilter = MutableStateFlow(TaskStatusFilter.ALL)
    val statusFilter = _statusFilter.asStateFlow()

    private val _selectedTag = MutableStateFlow<String?>(null)
    val selectedTag = _selectedTag.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    // Security state
    private val _isAppLocked = MutableStateFlow(
        securityManager.isEntireAppLocked() && !securityManager.isSessionUnlocked
    )
    val isAppLocked = _isAppLocked.asStateFlow()

    private val _isSessionUnlocked = MutableStateFlow(securityManager.isSessionUnlocked)
    val isSessionUnlocked = _isSessionUnlocked.asStateFlow()

    private val _isLockEnabled = MutableStateFlow(securityManager.isLockEnabled())
    val isLockEnabled = _isLockEnabled.asStateFlow()

    private val _lockMode = MutableStateFlow(securityManager.getLockMode())
    val lockMode = _lockMode.asStateFlow()

    private val _passwordHint = MutableStateFlow(securityManager.getPasswordHint())
    val passwordHint = _passwordHint.asStateFlow()

    private val _expectedPasswordLength = MutableStateFlow(securityManager.getExpectedPasswordLength())
    val expectedPasswordLength = _expectedPasswordLength.asStateFlow()

    private val _preferFullKeyboard = MutableStateFlow(!securityManager.isNumericPassword())
    val preferFullKeyboard = _preferFullKeyboard.asStateFlow()

    // Sync & Backup Metadata
    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage = _syncMessage.asStateFlow()

    private val _lastBackupMeta = MutableStateFlow(FileHelper.getLastBackupMeta(app))
    val lastBackupMeta = _lastBackupMeta.asStateFlow()

    // Lock-screen task board & asset privacy preferences
    val lockScreenTaskEnabled: StateFlow<Boolean> = LockScreenPrefs.enabledFlow
    val lockScreenAutoPopup: StateFlow<Boolean> = LockScreenPrefs.autoPopupFlow
    val isAssetHidden: StateFlow<Boolean> = LockScreenPrefs.assetHiddenFlow

    init {
        LockScreenPrefs.ensureInitialized(app)
        TagPrefs.ensureInitialized(app)
        viewModelScope.launch(Dispatchers.IO) {
            accountingRepository.ensureDefaultAccountsSeeded()
            refreshDailyRecurringTasksInternal()
        }
    }

    fun toggleAssetHidden() {
        LockScreenPrefs.setAssetHidden(app, !isAssetHidden.value)
    }

    fun refreshLockScreenState() {
        LockScreenPrefs.refresh(app)
    }

    fun setLockScreenTaskEnabled(enabled: Boolean) {
        LockScreenPrefs.setEnabled(app, enabled)
        LockScreenTaskManager.syncState(app)
    }

    fun setLockScreenAutoPopup(enabled: Boolean) {
        LockScreenPrefs.setAutoPopupOnScreenOn(app, enabled)
    }

    // Filtered tasks
    val filteredTasks: StateFlow<List<TaskItem>> = combine(
        allTasks,
        dateFilter,
        statusFilter,
        selectedTag,
        searchQuery
    ) { tasks, dateF, statusF, tag, query ->
        val cal = Calendar.getInstance()

        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val todayStart = cal.timeInMillis
        val todayEnd = todayStart + 24 * 60 * 60 * 1000 - 1

        val tomorrowStart = todayEnd + 1
        val tomorrowEnd = tomorrowStart + 24 * 60 * 60 * 1000 - 1

        tasks.filter { task ->
            val matchesDate = when (dateF) {
                TaskDateFilter.TODAY -> {
                    task.dueDate == null ||
                        (task.dueDate in todayStart..todayEnd) ||
                        (task.dueDate < todayStart && !task.isCompleted)
                }
                TaskDateFilter.TOMORROW -> {
                    task.dueDate != null && task.dueDate in tomorrowStart..tomorrowEnd
                }
                TaskDateFilter.UPCOMING -> {
                    task.dueDate != null && task.dueDate > tomorrowEnd
                }
                TaskDateFilter.ALL -> true
            }

            val matchesStatus = when (statusF) {
                TaskStatusFilter.ALL -> true
                TaskStatusFilter.PENDING -> !task.isCompleted
                TaskStatusFilter.COMPLETED -> task.isCompleted
            }

            val matchesTag = tag == null || task.categoryTag.equals(tag, ignoreCase = true)

            val matchesQuery = query.isBlank() ||
                task.title.contains(query, ignoreCase = true) ||
                task.description.contains(query, ignoreCase = true) ||
                task.categoryTag.contains(query, ignoreCase = true)

            matchesDate && matchesStatus && matchesTag && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // All distinct categories (preset subject/work tags + saved tasks/diaries + persisted custom tags, excluding deleted tags)
    val availableTags: StateFlow<List<String>> = combine(
        allTasks,
        allDiaries,
        TagPrefs.customTagsFlow,
        TagPrefs.deletedTagsFlow
    ) { tasks, diaries, persistedTags, deletedTags ->
        val set = linkedSetOf<String>()
        set.addAll(TagPrefs.BUILTIN_TASK_TAGS)
        persistedTags.forEach { tag ->
            val clean = tag.trim()
            if (clean.isNotEmpty() && !deletedTags.contains(clean)) set.add(clean)
        }
        tasks.forEach { task ->
            val clean = task.categoryTag.trim()
            if (clean.isNotEmpty() && !deletedTags.contains(clean)) set.add(clean)
        }
        diaries.forEach { d ->
            d.getTagList().forEach { tag ->
                val clean = tag.trim()
                if (clean.isNotEmpty() && !deletedTags.contains(clean)) set.add(clean)
            }
        }
        set.toList()
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        TagPrefs.BUILTIN_TASK_TAGS
    )

    fun addCustomTag(tag: String) {
        val clean = tag.trim()
        if (clean.isEmpty()) return
        TagPrefs.addCustomTag(app, clean)
        scheduleAutoBackup()
    }

    fun deleteCustomTag(tag: String) {
        val clean = tag.trim()
        if (clean.isEmpty() || TagPrefs.isBuiltInTag(clean)) return
        TagPrefs.removeCustomTag(app, clean)
        if (_selectedTag.value == clean) {
            _selectedTag.value = null
        }
        scheduleAutoBackup()
    }

    fun setDateFilter(filter: TaskDateFilter) {
        _dateFilter.value = filter
    }

    fun setStatusFilter(filter: TaskStatusFilter) {
        _statusFilter.value = filter
    }

    fun setSelectedTag(tag: String?) {
        _selectedTag.value = tag
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearSyncMessage() {
        _syncMessage.value = null
    }

    fun refreshBackupMeta() {
        _lastBackupMeta.value = FileHelper.getLastBackupMeta(app)
    }

    fun recordBackupMeta(
        fileName: String,
        locationDescription: String,
        uriString: String?,
        summaryText: String
    ) {
        FileHelper.saveLastBackupMeta(
            context = app,
            fileName = fileName,
            locationDescription = locationDescription,
            uriString = uriString,
            summaryText = summaryText
        )
        refreshBackupMeta()
    }

    fun refreshDailyRecurringTasksIfNeeded() {
        viewModelScope.launch(Dispatchers.IO) {
            refreshDailyRecurringTasksInternal()
        }
    }

    private suspend fun refreshDailyRecurringTasksInternal() {
        val now = System.currentTimeMillis()
        var changed = false
        taskRepository.getAllSnapshot().forEach { task ->
            val refreshed = TaskItem.applyDailyCrossDayRefresh(task, now)
            if (refreshed != null) {
                taskRepository.update(refreshed)
                ReminderScheduler.scheduleOrUpdateTaskAlarms(app, refreshed)
                changed = true
            }
        }
        if (changed) {
            scheduleAutoBackup()
            LockScreenTaskManager.refreshNotificationAsync(app)
        }
    }

    // Plan CRUD (课程 / 长期大计划)
    fun savePlan(
        id: Long = 0L,
        title: String,
        description: String,
        emoji: String,
        categoryTag: String
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        viewModelScope.launch {
            val cleanTag = categoryTag.trim().ifBlank { "学习" }
            if (!TagPrefs.getDeletedTags(app).contains(cleanTag)) {
                TagPrefs.addCustomTag(app, cleanTag)
            }
            val now = System.currentTimeMillis()
            val existing = if (id > 0L) taskRepository.getPlanById(id) else null
            val plan = TaskPlanEntity(
                id = id,
                title = cleanTitle,
                description = description.trim(),
                emoji = emoji.ifBlank { "📘" },
                categoryTag = cleanTag,
                isArchived = existing?.isArchived ?: false,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            if (id == 0L) {
                taskRepository.insertPlan(plan)
            } else {
                taskRepository.updatePlan(plan)
            }
            scheduleAutoBackup()
        }
    }

    fun deletePlan(plan: TaskPlanEntity) {
        viewModelScope.launch {
            taskRepository.deletePlanAndUnbindTasks(plan)
            scheduleAutoBackup()
        }
    }

    // Task CRUD
    fun saveTask(
        id: Long = 0,
        title: String,
        description: String,
        dueDate: Long?,
        hasReminder: Boolean,
        reminderTime: Long?,
        priority: Priority,
        categoryTag: String,
        showOnLockScreen: Boolean = false,
        isWeeklyTask: Boolean = false,
        subtasksJson: String = "[]",
        planId: Long = 0L,
        repeatType: TaskRepeatType = if (isWeeklyTask) TaskRepeatType.WEEKLY else TaskRepeatType.NONE,
        repeatReminderEnabled: Boolean = false,
        repeatReminderDayOfWeek: Int = 5,
        repeatReminderHour: Int = 20,
        repeatReminderMinute: Int = 0,
        autoPinOnDue: Boolean = false
    ) {
        viewModelScope.launch {
            val cleanTag = categoryTag.trim().ifBlank { "日常" }
            if (cleanTag.isNotEmpty() && !TagPrefs.getDeletedTags(app).contains(cleanTag)) {
                TagPrefs.addCustomTag(app, cleanTag)
            }
            val existing = if (id > 0L) taskRepository.getTaskById(id) else null
            val normalizedSubtasksJson = TaskItem.encodeSubtasksJson(TaskItem.decodeSubtasksJson(subtasksJson))
            val effectiveWeekly = repeatType == TaskRepeatType.WEEKLY
            val task = TaskItem(
                id = id,
                title = title.trim(),
                description = description.trim(),
                dueDate = dueDate,
                isCompleted = existing?.isCompleted ?: false,
                completedAt = existing?.completedAt,
                hasReminder = hasReminder,
                reminderTime = reminderTime,
                priority = priority.name,
                categoryTag = cleanTag,
                createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                isArchived = existing?.isArchived ?: false,
                showOnLockScreen = showOnLockScreen,
                isWeeklyTask = effectiveWeekly,
                cycleNumber = existing?.cycleNumber?.coerceAtLeast(1) ?: 1,
                subtasksJson = normalizedSubtasksJson,
                planId = planId.coerceAtLeast(0L),
                repeatType = repeatType.name,
                streakCount = existing?.streakCount ?: 0,
                lastCompletedCycleKey = existing?.lastCompletedCycleKey ?: "",
                repeatReminderEnabled = repeatReminderEnabled && repeatType != TaskRepeatType.NONE,
                repeatReminderDayOfWeek = repeatReminderDayOfWeek.coerceIn(1, 7),
                repeatReminderHour = repeatReminderHour.coerceIn(0, 23),
                repeatReminderMinute = repeatReminderMinute.coerceIn(0, 59),
                autoPinOnDue = autoPinOnDue
            )

            val savedId = if (id == 0L) {
                taskRepository.insert(task)
            } else {
                taskRepository.update(task)
                id
            }

            ReminderScheduler.scheduleOrUpdateTaskAlarms(app, task.copy(id = savedId))
            scheduleAutoBackup()
            LockScreenTaskManager.refreshNotificationAsync(app)
        }
    }

    data class WeeklyResetRequest(
        val task: TaskItem,
        val newDescription: String = task.description,
        val newDueDate: Long? = task.dueDate?.plus(7L * 24L * 60L * 60L * 1000L)
    )

    fun startNextWeeklyCycle(task: TaskItem) {
        val weekMillis = 7L * 24L * 60L * 60L * 1000L
        startNextCycleWithEdits(
            listOf(
                WeeklyResetRequest(
                    task = task,
                    newDescription = task.description,
                    newDueDate = task.dueDate?.let { it + weekMillis }
                )
            )
        )
    }

    fun startNextCycleForWeeklyTasks(tasksToReset: List<TaskItem>) {
        val weekMillis = 7L * 24L * 60L * 60L * 1000L
        startNextCycleWithEdits(
            tasksToReset.map { t ->
                WeeklyResetRequest(
                    task = t,
                    newDescription = t.description,
                    newDueDate = t.dueDate?.let { it + weekMillis }
                )
            }
        )
    }

    fun startNextCycleWithEdits(requests: List<WeeklyResetRequest>) {
        if (requests.isEmpty()) return
        viewModelScope.launch {
            val weekMillis = 7L * 24L * 60L * 60L * 1000L
            requests.forEach { req ->
                val task = req.task
                val nextDue = req.newDueDate
                val nextReminder = if (task.hasReminder) {
                    when {
                        task.dueDate != null && nextDue != null && task.reminderTime != null ->
                            task.reminderTime + (nextDue - task.dueDate)
                        nextDue != null -> nextDue
                        else -> task.reminderTime?.let { it + weekMillis }
                    }
                } else {
                    null
                }
                val updated = task.copy(
                    description = req.newDescription.trim(),
                    isCompleted = false,
                    completedAt = null,
                    isWeeklyTask = true,
                    repeatType = TaskRepeatType.WEEKLY.name,
                    cycleNumber = task.cycleNumber.coerceAtLeast(1) + 1,
                    dueDate = nextDue,
                    reminderTime = nextReminder,
                    subtasksJson = task.resetSubtasksJsonForNewCycle()
                )
                taskRepository.update(updated)
                ReminderScheduler.scheduleOrUpdateTaskAlarms(app, updated)
            }
            scheduleAutoBackup()
            LockScreenTaskManager.refreshNotificationAsync(app)
        }
    }

    fun toggleTaskSubtask(task: TaskItem, subtaskId: String) {
        viewModelScope.launch {
            val currentList = task.getSubtasks()
            if (currentList.isEmpty()) return@launch
            val updatedList = currentList.map { st ->
                if (st.id == subtaskId) st.copy(isCompleted = !st.isCompleted) else st
            }
            val updated = task.withSubtasks(updatedList)
            taskRepository.update(updated)
            scheduleAutoBackup()
            LockScreenTaskManager.refreshNotificationAsync(app)
        }
    }

    fun toggleTaskCompletion(task: TaskItem) {
        viewModelScope.launch {
            val updated = TaskItem.toggleCompletionWithStreak(task)
            taskRepository.update(updated)
            ReminderScheduler.scheduleOrUpdateTaskAlarms(app, updated)
            scheduleAutoBackup()
            LockScreenTaskManager.refreshNotificationAsync(app)
        }
    }

    fun toggleTaskShowOnLockScreen(task: TaskItem) {
        viewModelScope.launch {
            val updated = task.copy(showOnLockScreen = !task.showOnLockScreen)
            taskRepository.update(updated)
            scheduleAutoBackup()
            LockScreenTaskManager.refreshNotificationAsync(app)
        }
    }

    fun deleteTask(task: TaskItem) {
        viewModelScope.launch {
            ReminderScheduler.cancelTaskReminder(app, task.id)
            taskRepository.delete(task)
            scheduleAutoBackup()
            LockScreenTaskManager.refreshNotificationAsync(app)
        }
    }

    // Diary CRUD
    fun saveDiary(
        id: Long = 0,
        dateString: String,
        title: String,
        content: String,
        mood: String,
        weather: String,
        tags: String,
        isEncrypted: Boolean
    ) {
        viewModelScope.launch {
            val deletedTags = TagPrefs.getDeletedTags(app)
            tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach {
                if (!deletedTags.contains(it)) {
                    TagPrefs.addCustomTag(app, it)
                }
            }
            val diary = DiaryEntry(
                id = id,
                dateString = dateString,
                title = title.trim(),
                content = content.trim(),
                mood = mood,
                weather = weather,
                tags = tags,
                isEncrypted = isEncrypted,
                updatedAt = System.currentTimeMillis()
            )
            if (id == 0L) {
                diaryRepository.insert(diary)
            } else {
                diaryRepository.update(diary)
            }
            scheduleAutoBackup()
        }
    }

    fun deleteDiary(diary: DiaryEntry) {
        viewModelScope.launch {
            diaryRepository.delete(diary)
            scheduleAutoBackup()
        }
    }

    // Growth Log CRUD
    fun saveGrowthLog(
        id: Long = 0,
        dateString: String,
        statusType: String,
        effortScore: Int,
        studyRecord: String,
        outputRecord: String,
        exerciseRecord: String,
        winsAndNotes: String
    ) {
        viewModelScope.launch {
            val log = GrowthLog(
                id = id,
                dateString = dateString,
                statusType = statusType,
                effortScore = effortScore.coerceIn(1, 5),
                studyRecord = studyRecord.trim(),
                outputRecord = outputRecord.trim(),
                exerciseRecord = exerciseRecord.trim(),
                winsAndNotes = winsAndNotes.trim(),
                updatedAt = System.currentTimeMillis()
            )
            growthRepository.insertOrUpdate(log)
            scheduleAutoBackup()
        }
    }

    fun deleteGrowthLog(growthLog: GrowthLog) {
        viewModelScope.launch {
            growthRepository.delete(growthLog)
            scheduleAutoBackup()
        }
    }

    // Accounting Module CRUD (Records, Asset Accounts, Custom Categories, Budgets)
    fun saveAccountingRecord(
        id: Long = 0,
        type: String,
        amountCents: Long,
        category: String,
        account: String,
        targetAccount: String = "",
        note: String,
        dateString: String,
        timestamp: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val record = AccountingRecord(
                id = id,
                type = type,
                amountCents = amountCents,
                category = category.ifBlank { if (type == AccountingType.TRANSFER.name) "账户转账" else "其他" },
                account = account.ifBlank { "微信" },
                targetAccount = if (type == AccountingType.TRANSFER.name) targetAccount else "",
                note = note.trim(),
                dateString = dateString,
                timestamp = timestamp,
                createdAt = now,
                updatedAt = now
            )
            if (id == 0L) {
                accountingRepository.insert(record)
            } else {
                accountingRepository.update(record)
            }
            scheduleAutoBackup()
        }
    }

    fun saveAccountingRecordBatch(records: List<AccountingRecord>) {
        if (records.isEmpty()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            if (records.size == 1 && records[0].id > 0L) {
                accountingRepository.update(records[0].copy(updatedAt = now))
            } else {
                val prepared = records.mapIndexed { idx, rec ->
                    rec.copy(
                        id = 0L,
                        timestamp = rec.timestamp + idx,
                        createdAt = now + idx,
                        updatedAt = now + idx
                    )
                }
                accountingRepository.insertAll(prepared)
            }
            scheduleAutoBackup()
        }
    }

    fun deleteAccountingRecord(record: AccountingRecord) {
        viewModelScope.launch {
            accountingRepository.delete(record)
            scheduleAutoBackup()
        }
    }

    fun saveOrCalibrateAccount(
        existingId: Long = 0L,
        oldName: String? = null,
        name: String,
        emoji: String,
        desiredBalanceCents: Long,
        transactionDeltaCents: Long
    ) {
        viewModelScope.launch {
            accountingRepository.saveOrCalibrateAccount(
                existingAccountId = existingId,
                oldName = oldName,
                name = name,
                emoji = emoji,
                desiredBalanceCents = desiredBalanceCents,
                transactionDeltaCents = transactionDeltaCents
            )
            scheduleAutoBackup()
        }
    }

    fun deleteAccount(id: Long) {
        viewModelScope.launch {
            accountingRepository.deleteAccountById(id)
            scheduleAutoBackup()
        }
    }

    fun addCustomAccountingCategory(name: String, emoji: String, type: AccountingType) {
        viewModelScope.launch {
            accountingRepository.addCustomCategory(name, emoji, type)
            scheduleAutoBackup()
        }
    }

    fun deleteCustomAccountingCategory(id: Long) {
        viewModelScope.launch {
            accountingRepository.deleteCustomCategory(id)
            scheduleAutoBackup()
        }
    }

    fun saveCategoryBudget(category: String, monthlyLimitCents: Long) {
        viewModelScope.launch {
            accountingRepository.upsertBudget(category, monthlyLimitCents)
            scheduleAutoBackup()
        }
    }

    fun deleteCategoryBudget(category: String) {
        viewModelScope.launch {
            accountingRepository.deleteBudget(category)
            scheduleAutoBackup()
        }
    }

    // Security & Password Lock
    fun verifyUnlock(password: String): Boolean {
        val success = securityManager.verifyPassword(password)
        if (success) {
            _isAppLocked.value = false
            _isSessionUnlocked.value = true
            _expectedPasswordLength.value = securityManager.getExpectedPasswordLength()
            _preferFullKeyboard.value = !securityManager.isNumericPassword()
        }
        return success
    }

    fun setLockPassword(password: String, hint: String, mode: String) {
        securityManager.setPassword(password, hint, mode)
        _isLockEnabled.value = true
        _lockMode.value = securityManager.getLockMode()
        _passwordHint.value = hint
        _expectedPasswordLength.value = securityManager.getExpectedPasswordLength()
        _preferFullKeyboard.value = !securityManager.isNumericPassword()
        _isAppLocked.value = false
        _isSessionUnlocked.value = true
    }

    fun updateLockMode(mode: String) {
        securityManager.setLockMode(mode)
        _lockMode.value = securityManager.getLockMode()
        _isAppLocked.value = securityManager.isEntireAppLocked() && !securityManager.isSessionUnlocked
    }

    fun disableAppLock() {
        securityManager.disableLock()
        _isLockEnabled.value = false
        _isAppLocked.value = false
        _isSessionUnlocked.value = false
        _expectedPasswordLength.value = 0
        _preferFullKeyboard.value = false
    }

    fun lockAppNow() {
        securityManager.lockNow()
        _isSessionUnlocked.value = false
        _isAppLocked.value = securityManager.isLockEnabled()
    }

    // Cross-Platform Single-File JSON Export / Import (Extensible across all registered modules)
    suspend fun exportDataJson(): String = withContext(Dispatchers.IO) {
        val tasks = taskRepository.getAllSnapshot()
        val taskPlans = taskRepository.getAllPlansSnapshot()
        val diaries = diaryRepository.getAllSnapshot()
        val growthLogs = growthRepository.getAllSnapshot()
        val accountingRecords = accountingRepository.getAllSnapshot()
        val accountingAccounts = accountingRepository.getAllAccountsSnapshot()
        val accountingCategories = accountingRepository.getAllCategoriesSnapshot()
        val accountingBudgets = accountingRepository.getAllBudgetsSnapshot()
        val moduleRecords = genericModuleRepository.getAllSnapshot()
        val modulesObj = moduleRegistry.exportAllModules()
        val customTags = TagPrefs.getCustomTags(app)
        FileHelper.exportToJson(
            tasks = tasks,
            diaries = diaries,
            growthLogs = growthLogs,
            accountingRecords = accountingRecords,
            accountingAccounts = accountingAccounts,
            accountingCategories = accountingCategories,
            accountingBudgets = accountingBudgets,
            moduleRecords = moduleRecords,
            modulesObject = modulesObj,
            customTags = customTags,
            taskPlans = taskPlans
        )
    }

    fun buildCurrentDataSummaryText(): String {
        val p = allPlans.value.size
        val t = allTasks.value.size
        val a = allAccountingRecords.value.size
        val g = allGrowthLogs.value.size
        val d = allDiaries.value.size
        return if (p > 0) {
            "计划 $p 个 · 任务 $t 条 · 记账 $a 笔 · 日历 $g 天 · 日记 $d 篇"
        } else {
            "任务 $t 条 · 记账 $a 笔 · 日历 $g 天 · 日记 $d 篇"
        }
    }

    fun scheduleAutoBackup() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val tasks = taskRepository.getAllSnapshot()
                val taskPlans = taskRepository.getAllPlansSnapshot()
                val diaries = diaryRepository.getAllSnapshot()
                val growthLogs = growthRepository.getAllSnapshot()
                val accounting = accountingRepository.getAllSnapshot()
                val accountingAccounts = accountingRepository.getAllAccountsSnapshot()
                val accountingCategories = accountingRepository.getAllCategoriesSnapshot()
                val accountingBudgets = accountingRepository.getAllBudgetsSnapshot()
                val moduleRecords = genericModuleRepository.getAllSnapshot()
                val customTags = TagPrefs.getCustomTags(app)
                val hasCustomAccountingMeta = accountingAccounts.any { it.initialBalanceCents != 0L } ||
                    accountingCategories.isNotEmpty() ||
                    accountingBudgets.isNotEmpty()
                if (tasks.isNotEmpty() || taskPlans.isNotEmpty() || diaries.isNotEmpty() ||
                    growthLogs.isNotEmpty() || accounting.isNotEmpty() || moduleRecords.isNotEmpty() ||
                    hasCustomAccountingMeta || customTags.isNotEmpty()
                ) {
                    val json = FileHelper.exportToJson(
                        tasks = tasks,
                        diaries = diaries,
                        growthLogs = growthLogs,
                        accountingRecords = accounting,
                        accountingAccounts = accountingAccounts,
                        accountingCategories = accountingCategories,
                        accountingBudgets = accountingBudgets,
                        moduleRecords = moduleRecords,
                        modulesObject = moduleRegistry.exportAllModules(),
                        customTags = customTags,
                        taskPlans = taskPlans
                    )
                    val backupFile = File(app.filesDir, "daily_flow_autobackup.json")
                    backupFile.writeText(json, Charsets.UTF_8)
                    FileHelper.syncAutoBackupToDownloads(app, json)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun restoreFromAutoBackup(onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val backupFile = File(app.filesDir, "daily_flow_autobackup.json")
                val content = if (backupFile.exists() && backupFile.length() > 0L) {
                    backupFile.readText(Charsets.UTF_8)
                } else {
                    FileHelper.readLatestAutoBackupFromDownloads(app)
                }
                if (content.isNullOrBlank()) {
                    withContext(Dispatchers.Main) {
                        onResult(
                            false,
                            "未检测到本地或下载目录(${FileHelper.AUTO_LATEST_FILE_NAME})的自动快照备份，您可以点击「选择文件导入」。"
                        )
                    }
                    return@launch
                }
                importDataJson(content, merge = true, onResult = onResult)
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onResult(false, "恢复快照失败: ${e.localizedMessage}")
                }
            }
        }
    }

    fun parseBackupPreview(jsonString: String): SyncDataPayload? {
        return try {
            FileHelper.importFromJson(jsonString)
        } catch (e: Exception) {
            null
        }
    }

    fun importDataJson(jsonString: String, merge: Boolean, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val root = JSONObject(jsonString)
                val modulesObj = root.optJSONObject("modules")
                val payload: SyncDataPayload = FileHelper.importFromJson(jsonString)

                if (!merge) {
                    moduleRegistry.clearAllModules()
                }

                var importedPlans = 0
                var importedTasks = 0
                var importedDiaries = 0
                var importedGrowth = 0
                var importedAccounting = 0
                var importedExtra = 0

                val diariesHandler = moduleRegistry.getHandler("diaries")
                val growthHandler = moduleRegistry.getHandler("growth_logs")
                val accountingHandler = moduleRegistry.getHandler("accounting")
                val genericHandler = moduleRegistry.getHandler("generic_modules")

                if (payload.tasks.isNotEmpty() || payload.taskPlans.isNotEmpty()) {
                    val (plansCount, tasksCount) = taskRepository.importPlansAndTasks(
                        plans = payload.taskPlans,
                        tasks = payload.tasks,
                        merge = merge
                    )
                    importedPlans = plansCount
                    importedTasks = tasksCount
                }

                val diariesArr = root.optJSONArray("diaries")
                    ?: modulesObj?.optJSONObject("diaries")?.optJSONArray("items")
                if (diariesArr != null && diariesHandler != null) {
                    importedDiaries = diariesHandler.importFromJsonArray(diariesArr, merge)
                }

                val growthArr = root.optJSONArray("growthLogs")
                    ?: modulesObj?.optJSONObject("growth_logs")?.optJSONArray("items")
                if (growthArr != null && growthHandler != null) {
                    importedGrowth = growthHandler.importFromJsonArray(growthArr, merge)
                }

                val accountingArr = root.optJSONArray("accountingRecords")
                    ?: modulesObj?.optJSONObject("accounting")?.optJSONArray("items")
                if (accountingArr != null && accountingHandler != null) {
                    importedAccounting = accountingHandler.importFromJsonArray(accountingArr, merge)
                }

                val accountsArr = root.optJSONArray("accountingAccounts")
                    ?: modulesObj?.optJSONObject("accounting")?.optJSONArray("accounts")
                if (accountsArr != null) {
                    accountingRepository.importAccountsFromJsonArray(accountsArr, merge)
                } else if (!merge) {
                    accountingRepository.ensureDefaultAccountsSeeded()
                }

                val categoriesArr = root.optJSONArray("accountingCategories")
                    ?: modulesObj?.optJSONObject("accounting")?.optJSONArray("categories")
                if (categoriesArr != null) {
                    accountingRepository.importCategoriesFromJsonArray(categoriesArr, merge)
                }

                val budgetsArr = root.optJSONArray("accountingBudgets")
                    ?: modulesObj?.optJSONObject("accounting")?.optJSONArray("budgets")
                if (budgetsArr != null) {
                    accountingRepository.importBudgetsFromJsonArray(budgetsArr, merge)
                }

                val genericArr = root.optJSONArray("moduleRecords")
                    ?: modulesObj?.optJSONObject("generic_modules")?.optJSONArray("items")
                if (genericArr != null && genericHandler != null) {
                    importedExtra = genericHandler.importFromJsonArray(genericArr, merge)
                }

                // Import any additional custom registered module handlers dynamically
                if (modulesObj != null) {
                    val coreIds = setOf("tasks", "diaries", "growth_logs", "accounting", "generic_modules")
                    for (handler in moduleRegistry.getHandlers()) {
                        if (handler.moduleId !in coreIds) {
                            val arr = modulesObj.optJSONObject(handler.moduleId)?.optJSONArray("items")
                            if (arr != null) {
                                importedExtra += handler.importFromJsonArray(arr, merge)
                            }
                        }
                    }
                }

                // Restore custom tags from backup
                if (payload.customTags.isNotEmpty()) {
                    TagPrefs.addAllCustomTags(app, payload.customTags)
                }

                // Refresh daily tasks across midnight and reschedule alarms using persisted task IDs
                val now = System.currentTimeMillis()
                taskRepository.getAllSnapshot().forEach { task ->
                    val refreshed = TaskItem.applyDailyCrossDayRefresh(task, now)
                    val target = if (refreshed != null) {
                        taskRepository.update(refreshed)
                        refreshed
                    } else {
                        task
                    }
                    ReminderScheduler.scheduleOrUpdateTaskAlarms(app, target)
                }

                scheduleAutoBackup()
                LockScreenTaskManager.refreshNotificationAsync(app)

                val summaryMsg = buildString {
                    append(if (merge) "合并导入成功！" else "覆盖恢复成功！")
                    append("共导入")
                    if (importedPlans > 0) append("大计划 $importedPlans 个、")
                    append("任务 $importedTasks 条、记账 $importedAccounting 笔、成长日历 $importedGrowth 条、日记 $importedDiaries 篇")
                    if (importedExtra > 0) append("、扩展记录 $importedExtra 条")
                }
                _syncMessage.value = summaryMsg
                withContext(Dispatchers.Main) {
                    onResult(true, summaryMsg)
                }
            } catch (e: Exception) {
                e.printStackTrace()
                val err = "导入解析失败，请确认选择的是有效的 DailyFlow JSON 备份文件 (${e.localizedMessage ?: "格式错误"})"
                _syncMessage.value = err
                withContext(Dispatchers.Main) {
                    onResult(false, err)
                }
            }
        }
    }
}
