package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.MenuBook
import com.example.core.module.AppModuleDescriptor
import com.example.core.module.ModuleRegistry
import com.example.data.db.AppDatabase
import com.example.data.repository.AccountingRepository
import com.example.data.repository.DiaryDataModuleHandler
import com.example.data.repository.DiaryRepository
import com.example.data.repository.GenericModuleRepository
import com.example.data.repository.GrowthDataModuleHandler
import com.example.data.repository.GrowthRepository
import com.example.data.repository.TaskDataModuleHandler
import com.example.data.repository.TaskRepository
import com.example.data.security.SecurityManager
import com.example.lockscreen.LockScreenPrefs
import com.example.lockscreen.LockScreenTaskManager
import com.example.receiver.TaskReminderReceiver
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.TealSecondary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DailyFlowApplication : Application() {

    lateinit var database: AppDatabase
        private set

    lateinit var taskRepository: TaskRepository
        private set

    lateinit var diaryRepository: DiaryRepository
        private set

    lateinit var growthRepository: GrowthRepository
        private set

    lateinit var accountingRepository: AccountingRepository
        private set

    lateinit var genericModuleRepository: GenericModuleRepository
        private set

    lateinit var moduleRegistry: ModuleRegistry
        private set

    lateinit var securityManager: SecurityManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        taskRepository = TaskRepository(database.taskDao())
        diaryRepository = DiaryRepository(database.diaryDao())
        growthRepository = GrowthRepository(database.growthDao())
        accountingRepository = AccountingRepository(database.accountingDao())
        genericModuleRepository = GenericModuleRepository(database.moduleRecordDao())
        securityManager = SecurityManager(this)

        // Register modular feature descriptors & unified data migration handlers
        moduleRegistry = ModuleRegistry().apply {
            registerModule(
                AppModuleDescriptor(
                    moduleId = "tasks",
                    title = "任务清单",
                    shortLabel = "任务",
                    description = "待办事项、优先级、定时提醒与锁屏任务浮窗",
                    icon = Icons.Default.Checklist,
                    accentColor = IndigoPrimary,
                    routeKey = "TASKS",
                    order = 1
                ),
                TaskDataModuleHandler(taskRepository)
            )
            registerModule(
                AppModuleDescriptor(
                    moduleId = "accounting",
                    title = "随手记账",
                    shortLabel = "记账",
                    description = "资产账户、多笔拆账、预算预警与跨账户分类汇总",
                    icon = Icons.Default.AccountBalanceWallet,
                    accentColor = AmberTertiary,
                    routeKey = "ACCOUNTING",
                    order = 2
                ),
                accountingRepository
            )
            registerModule(
                AppModuleDescriptor(
                    moduleId = "growth_logs",
                    title = "成长日历",
                    shortLabel = "日历",
                    description = "四色努力热力图、每日复盘与锻炼打卡",
                    icon = Icons.Default.CalendarMonth,
                    accentColor = AmberTertiary,
                    routeKey = "CALENDAR",
                    order = 3
                ),
                GrowthDataModuleHandler(growthRepository)
            )
            registerModule(
                AppModuleDescriptor(
                    moduleId = "diaries",
                    title = "随心日记",
                    shortLabel = "日记",
                    description = "随笔心情日记、标签归档与隐私加密",
                    icon = Icons.Default.MenuBook,
                    accentColor = TealSecondary,
                    routeKey = "DIARY",
                    order = 4
                ),
                DiaryDataModuleHandler(diaryRepository)
            )
            registerExtraHandler(genericModuleRepository)
        }

        LockScreenPrefs.ensureInitialized(this)
        com.example.util.TagPrefs.ensureInitialized(this)
        createNotificationChannels()
        LockScreenTaskManager.ensureChannel(this)

        // Asynchronously check auto backup recovery if db was cleared, seed default accounts, and sync lock-screen tasks
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val tasks = taskRepository.getAllSnapshot()
                val plans = taskRepository.getAllPlansSnapshot()
                val diaries = diaryRepository.getAllSnapshot()
                val accounting = accountingRepository.getAllSnapshot()
                if (tasks.isEmpty() && plans.isEmpty() && diaries.isEmpty() && accounting.isEmpty()) {
                    val backupFile = java.io.File(filesDir, "daily_flow_autobackup.json")
                    val backupJson = if (backupFile.exists() && backupFile.length() > 0L) {
                        backupFile.readText(Charsets.UTF_8)
                    } else {
                        com.example.util.FileHelper.readLatestAutoBackupFromDownloads(this@DailyFlowApplication)
                    }
                    if (!backupJson.isNullOrBlank()) {
                        val payload = com.example.util.FileHelper.importFromJson(backupJson)
                        if (payload.tasks.isNotEmpty() ||
                            payload.taskPlans.isNotEmpty() ||
                            payload.diaries.isNotEmpty() ||
                            payload.growthLogs.isNotEmpty() ||
                            payload.accountingRecords.isNotEmpty() ||
                            payload.accountingAccounts.isNotEmpty() ||
                            payload.accountingCategories.isNotEmpty() ||
                            payload.accountingBudgets.isNotEmpty() ||
                            payload.moduleRecords.isNotEmpty()
                        ) {
                            taskRepository.importPlansAndTasks(
                                plans = payload.taskPlans,
                                tasks = payload.tasks,
                                merge = false
                            )
                            diaryRepository.insertAll(payload.diaries)
                            growthRepository.insertAll(payload.growthLogs)
                            accountingRepository.insertAll(payload.accountingRecords)
                            if (payload.accountingAccounts.isNotEmpty()) {
                                accountingRepository.insertAllAccounts(payload.accountingAccounts)
                            }
                            if (payload.accountingCategories.isNotEmpty()) {
                                accountingRepository.insertAllCategories(payload.accountingCategories)
                            }
                            if (payload.accountingBudgets.isNotEmpty()) {
                                accountingRepository.insertAllBudgets(payload.accountingBudgets)
                            }
                            genericModuleRepository.insertAll(payload.moduleRecords)
                            if (payload.customTags.isNotEmpty()) {
                                com.example.util.TagPrefs.addAllCustomTags(this@DailyFlowApplication, payload.customTags)
                            }
                        }
                    }
                }
                accountingRepository.ensureDefaultAccountsSeeded()

                // Refresh DAILY recurring tasks across midnight and reschedule active/recurring alarms
                val now = System.currentTimeMillis()
                taskRepository.getAllSnapshot().forEach { task ->
                    val refreshed = com.example.data.model.TaskItem.applyDailyCrossDayRefresh(task, now)
                    val target = if (refreshed != null) {
                        taskRepository.update(refreshed)
                        refreshed
                    } else {
                        task
                    }
                    com.example.util.ReminderScheduler.scheduleOrUpdateTaskAlarms(this@DailyFlowApplication, target)
                }
            } catch (e: Throwable) {
                e.printStackTrace()
            } finally {
                try {
                    if (LockScreenPrefs.isEnabled(this@DailyFlowApplication)) {
                        LockScreenTaskManager.syncState(this@DailyFlowApplication)
                    }
                } catch (e: Throwable) {
                    e.printStackTrace()
                }
            }
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val taskChannel = NotificationChannel(
                TaskReminderReceiver.CHANNEL_ID,
                TaskReminderReceiver.CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "每日任务截止日期和定时提醒"
                enableVibration(true)
            }

            val strongAlertChannel = NotificationChannel(
                "dailyflow_strong_alert",
                "强提醒与锁屏浮现",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "紧急待办任务强提醒，可在锁屏界面强制浮现"
                enableVibration(true)
            }

            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(taskChannel)
            manager?.createNotificationChannel(strongAlertChannel)
        }
    }
}
