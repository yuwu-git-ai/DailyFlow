package com.example

import android.content.Context
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AccountingAccountEntity
import com.example.data.model.AccountingBudgetEntity
import com.example.data.model.AccountingCategoryEntity
import com.example.data.model.AccountingLedgerCalculator
import com.example.data.model.AccountingRecord
import com.example.data.model.AccountingType
import com.example.data.model.DiaryEntry
import com.example.data.model.GrowthLog
import com.example.data.model.ModuleRecordEntity
import com.example.data.model.TaskItem
import com.example.data.model.TaskPlanEntity
import com.example.data.model.TaskRepeatType
import com.example.data.model.TaskSubtask
import com.example.data.security.SecurityManager
import com.example.ui.components.AccountingEditDialog
import com.example.ui.components.LockScreen
import com.example.ui.components.PlanDetailOverviewContent
import com.example.ui.components.groupPlanTasks
import com.example.ui.screens.TaskItemCard
import com.example.ui.theme.MyApplicationTheme
import com.example.util.AmountExpressionParser
import com.example.util.FileHelper
import com.example.util.ReminderScheduler
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("日记清单", appName)
    }

    @Test
    fun `launch MainActivity without crash`() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            assertNotNull(activity)
        }
        scenario.close()
    }

    @Test
    fun `securityManager supports 6-digit password and preserves it across mode changes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = SecurityManager(context)
        manager.disableLock()

        manager.setPassword("135790", "six digits", "APP")
        assertTrue(manager.isLockEnabled())
        assertEquals(6, manager.getExpectedPasswordLength())
        assertFalse(manager.verifyPassword("1357"))
        assertTrue(manager.verifyPassword("135790"))

        // Switching lock mode must NOT overwrite the 6-digit password
        manager.setLockMode("DIARY_ONLY")
        assertEquals("DIARY_ONLY", manager.getLockMode())
        assertTrue(manager.verifyPassword("135790"))
        assertFalse(manager.verifyPassword("1234"))
    }

    @Test
    fun `lockScreen unlocks with 6-digit pin even when expectedLength is unknown`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = SecurityManager(context)
        manager.setPassword("246810", "even digits", "APP")
        manager.lockNow()

        var unlocked = false
        composeTestRule.setContent {
            MyApplicationTheme {
                LockScreen(
                    passwordHint = manager.getPasswordHint(),
                    expectedLength = 0, // Simulate upgrade from old version where length wasn't stored
                    onVerify = { input ->
                        val ok = manager.verifyPassword(input)
                        if (ok) unlocked = true
                        ok
                    }
                )
            }
        }

        // Enter 6 digits: must NOT auto-fail after 4th digit!
        listOf("2", "4", "6", "8", "1", "0").forEach { digit ->
            composeTestRule.onNodeWithTag("lock_key_$digit")
                .performScrollTo()
                .performClick()
            composeTestRule.waitForIdle()
        }
        assertTrue("Expected 6-digit PIN to unlock successfully", unlocked)
    }

    @Test
    fun `single-file json export and import roundtrips all modules including schema v8 plans repeat streaks and subtasks`() {
        val sampleSubtasks = listOf(
            TaskSubtask(id = "s1", title = "看高数回放", isCompleted = true),
            TaskSubtask(id = "s2", title = "做第4章习题", isCompleted = false)
        )
        val json = FileHelper.exportToJson(
            taskPlans = listOf(
                TaskPlanEntity(
                    id = 12L,
                    title = "软件工程课程总览",
                    description = "包含小组项目、实验报告与期末笔试",
                    emoji = "💻",
                    categoryTag = "专业课"
                )
            ),
            tasks = listOf(
                TaskItem(
                    title = "完成季度报告",
                    priority = "HIGH",
                    categoryTag = "高数",
                    isWeeklyTask = true,
                    cycleNumber = 2,
                    subtasksJson = TaskItem.encodeSubtasksJson(sampleSubtasks),
                    planId = 12L,
                    repeatType = TaskRepeatType.WEEKLY.name,
                    streakCount = 4,
                    lastCompletedCycleKey = "2026-W50",
                    repeatReminderEnabled = true,
                    repeatReminderDayOfWeek = 5,
                    repeatReminderHour = 19,
                    repeatReminderMinute = 30,
                    autoPinOnDue = true
                )
            ),
            diaries = listOf(DiaryEntry(dateString = "2026-12-05", title = "晴天日记", content = "充实的一天")),
            growthLogs = listOf(GrowthLog(dateString = "2026-12-05", statusType = "MILESTONE", effortScore = 5)),
            accountingRecords = listOf(
                AccountingRecord(
                    type = "EXPENSE",
                    amountCents = 3850L,
                    category = "餐饮",
                    account = "微信",
                    note = "晚餐",
                    dateString = "2026-12-05"
                ),
                AccountingRecord(
                    type = "TRANSFER",
                    amountCents = 50000L,
                    category = "账户转账",
                    account = "银行卡",
                    targetAccount = "微信",
                    note = "充值微信零钱",
                    dateString = "2026-12-05"
                ),
                AccountingRecord(
                    type = "EXPENSE",
                    amountCents = 5200L,
                    category = "餐饮",
                    account = "银行卡",
                    targetAccount = "微信",
                    note = "聚餐AA",
                    dateString = "2026-12-06",
                    isAaMode = true,
                    aaTotalPaidCents = 10000L,
                    aaReceivedCents = 4800L
                ),
                AccountingRecord(
                    type = "EXPENSE",
                    amountCents = 0L,
                    category = "娱乐",
                    account = "银行卡",
                    targetAccount = "微信",
                    note = "全额代付后收回",
                    dateString = "2026-12-06",
                    isAaMode = true,
                    aaTotalPaidCents = 6000L,
                    aaReceivedCents = 6000L
                )
            ),
            accountingAccounts = listOf(
                AccountingAccountEntity(name = "微信", emoji = "💬", initialBalanceCents = 10000L),
                AccountingAccountEntity(name = "银行卡", emoji = "🏦", initialBalanceCents = 200000L)
            ),
            accountingCategories = listOf(
                AccountingCategoryEntity(name = "奶茶", emoji = "🧋", type = AccountingType.EXPENSE.name)
            ),
            accountingBudgets = listOf(
                AccountingBudgetEntity(category = "餐饮", monthlyLimitCents = 150000L)
            ),
            moduleRecords = listOf(
                ModuleRecordEntity(
                    moduleId = "habits",
                    title = "早起喝水",
                    recordDate = "2026-12-05",
                    numericValue = 1.0
                )
            ),
            customTags = listOf("健身", "编程")
        )

        val imported = FileHelper.importFromJson(json)
        assertEquals(8, imported.schemaVersion)
        assertFalse("v8 JSON should not serialize imageUris", json.contains("imageUris"))
        assertEquals(1, imported.taskPlans.size)
        val importedPlan = imported.taskPlans.first()
        assertEquals(12L, importedPlan.id)
        assertEquals("软件工程课程总览", importedPlan.title)
        assertEquals("💻", importedPlan.emoji)
        assertEquals("专业课", importedPlan.categoryTag)

        assertEquals(1, imported.tasks.size)
        val importedTask = imported.tasks.first()
        assertEquals("完成季度报告", importedTask.title)
        assertEquals("高数", importedTask.categoryTag)
        assertTrue(importedTask.isWeeklyTask)
        assertEquals(2, importedTask.cycleNumber)
        assertEquals(12L, importedTask.planId)
        assertEquals(TaskRepeatType.WEEKLY.name, importedTask.repeatType)
        assertEquals(4, importedTask.streakCount)
        assertEquals("2026-W50", importedTask.lastCompletedCycleKey)
        assertTrue(importedTask.repeatReminderEnabled)
        assertEquals(5, importedTask.repeatReminderDayOfWeek)
        assertEquals(19, importedTask.repeatReminderHour)
        assertEquals(30, importedTask.repeatReminderMinute)
        assertTrue(importedTask.autoPinOnDue)
        val importedSubtasks = importedTask.getSubtasks()
        assertEquals(2, importedSubtasks.size)
        assertEquals("看高数回放", importedSubtasks[0].title)
        assertTrue(importedSubtasks[0].isCompleted)
        assertFalse(importedSubtasks[1].isCompleted)
        assertEquals(1, imported.diaries.size)
        assertEquals("晴天日记", imported.diaries.first().title)
        assertEquals(1, imported.growthLogs.size)
        assertEquals("MILESTONE", imported.growthLogs.first().statusType)
        assertEquals(4, imported.accountingRecords.size)
        assertEquals(3850L, imported.accountingRecords.first().amountCents)
        assertEquals("微信", imported.accountingRecords[1].targetAccount)
        val aaRecord = imported.accountingRecords[2]
        assertTrue(aaRecord.isAaMode)
        assertEquals(10000L, aaRecord.aaTotalPaidCents)
        assertEquals(4800L, aaRecord.aaReceivedCents)
        assertEquals(5200L, aaRecord.amountCents)
        val fullReimbursedAa = imported.accountingRecords[3]
        assertTrue(fullReimbursedAa.isAaMode)
        assertEquals(0L, fullReimbursedAa.amountCents)
        assertEquals(6000L, fullReimbursedAa.aaTotalPaidCents)
        assertEquals(2, imported.accountingAccounts.size)
        assertEquals(1, imported.accountingCategories.size)
        assertEquals("奶茶", imported.accountingCategories.first().name)
        assertEquals(1, imported.accountingBudgets.size)
        assertEquals(150000L, imported.accountingBudgets.first().monthlyLimitCents)
        assertEquals(1, imported.moduleRecords.size)
        assertEquals("habits", imported.moduleRecords.first().moduleId)
        assertEquals(listOf("健身", "编程"), imported.customTags)
    }

    @Test
    fun `importFromJson remains backward compatible with v3 json without accounts`() {
        val v3Json = """
            {
              "app": "DailyFlow",
              "schemaVersion": 3,
              "tasks": [{"title": "旧版待办"}],
              "accountingRecords": [
                {"type": "EXPENSE", "amountCents": 1200, "category": "餐饮", "account": "微信", "dateString": "2026-12-01"}
              ]
            }
        """.trimIndent()
        val imported = FileHelper.importFromJson(v3Json)
        assertEquals(3, imported.schemaVersion)
        assertEquals(1, imported.tasks.size)
        assertEquals(1, imported.accountingRecords.size)
        assertEquals(0, imported.accountingAccounts.size)
    }

    @Test
    fun `lockScreenPrefs and action receiver toggle and persist state`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.lockscreen.LockScreenPrefs.setEnabled(context, false)
        com.example.lockscreen.LockScreenPrefs.setAutoPopupOnScreenOn(context, true)

        assertFalse(com.example.lockscreen.LockScreenPrefs.isEnabled(context))
        assertTrue(com.example.lockscreen.LockScreenPrefs.isAutoPopupOnScreenOn(context))

        com.example.lockscreen.LockScreenPrefs.setEnabled(context, true)
        com.example.lockscreen.LockScreenPrefs.setAutoPopupOnScreenOn(context, false)
        assertTrue(com.example.lockscreen.LockScreenPrefs.isEnabled(context))
        assertFalse(com.example.lockscreen.LockScreenPrefs.isAutoPopupOnScreenOn(context))

        // Notification action receiver should turn off lock screen display
        val receiver = com.example.lockscreen.LockScreenActionReceiver()
        receiver.onReceive(
            context,
            android.content.Intent(com.example.lockscreen.LockScreenActionReceiver.ACTION_DISABLE_LOCK_SCREEN)
        )
        assertFalse(com.example.lockscreen.LockScreenPrefs.isEnabled(context))
    }

    @Test
    fun `lockScreenTaskManager builds public ongoing notification with actions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tasks = listOf(
            TaskItem(title = "整理周报", priority = "HIGH"),
            TaskItem(title = "买菜做饭", priority = "MEDIUM")
        )
        val notification = com.example.lockscreen.LockScreenTaskManager.buildNotification(context, tasks)
        assertEquals(android.app.Notification.VISIBILITY_PUBLIC, notification.visibility)
        assertTrue((notification.flags and android.app.Notification.FLAG_ONGOING_EVENT) != 0)
        assertEquals(3, notification.actions?.size ?: 0)
    }

    @Test
    fun `launch LockScreenTaskActivity without crash`() {
        val scenario = ActivityScenario.launch(com.example.lockscreen.LockScreenTaskActivity::class.java)
        scenario.onActivity { activity ->
            assertNotNull(activity)
        }
        scenario.close()
    }

    @Test
    fun `amountExpressionParser splits multi-addition expressions and evaluates subtraction`() {
        val multiAdd = AmountExpressionParser.parse("10+20+30.5")
        assertTrue(multiAdd.isValid)
        assertTrue(multiAdd.isMultiAddSplit)
        assertEquals(6050L, multiAdd.totalCents)
        assertEquals(listOf(1000L, 2000L, 3050L), multiAdd.splitAmountsCents)

        val netSub = AmountExpressionParser.parse("50-12.5")
        assertTrue(netSub.isValid)
        assertFalse(netSub.isMultiAddSplit)
        assertEquals(3750L, netSub.totalCents)
        assertEquals(listOf(3750L), netSub.splitAmountsCents)

        assertFalse(AmountExpressionParser.parse("").isValid)
        assertFalse(AmountExpressionParser.parse("10+").isValid)
        assertFalse(AmountExpressionParser.parse("10-20").isValid)
    }

    @Test
    fun `accountingLedgerCalculator computes account balances, transfers, and daily cross-account category totals`() {
        val accounts = listOf(
            AccountingAccountEntity(id = 1, name = "微信", emoji = "💬", initialBalanceCents = 10000L, sortOrder = 0),
            AccountingAccountEntity(id = 2, name = "银行卡", emoji = "🏦", initialBalanceCents = 50000L, sortOrder = 1)
        )
        val records = listOf(
            AccountingRecord(
                id = 1,
                type = AccountingType.EXPENSE.name,
                amountCents = 1200L,
                category = "餐饮",
                account = "微信",
                dateString = "2026-12-05"
            ),
            AccountingRecord(
                id = 2,
                type = AccountingType.EXPENSE.name,
                amountCents = 2850L,
                category = "餐饮",
                account = "银行卡",
                dateString = "2026-12-05"
            ),
            AccountingRecord(
                id = 3,
                type = AccountingType.TRANSFER.name,
                amountCents = 10000L,
                category = "账户转账",
                account = "银行卡",
                targetAccount = "微信",
                dateString = "2026-12-05"
            )
        )

        val summaries = AccountingLedgerCalculator.computeAccountSummaries(accounts, records, "2026-12")
        val wechat = summaries.first { it.account.name == "微信" }
        val bank = summaries.first { it.account.name == "银行卡" }
        // WeChat: 100.00 - 12.00 + 100.00(transfer in) = 188.00
        assertEquals(18800L, wechat.currentBalanceCents)
        assertEquals(1200L, wechat.monthExpenseCents)
        // Bank: 500.00 - 28.50 - 100.00(transfer out) = 371.50
        assertEquals(37150L, bank.currentBalanceCents)
        assertEquals(2850L, bank.monthExpenseCents)
        // Total net worth stays 600.00 - 40.50 = 559.50 (internal transfer does not change total net worth)
        assertEquals(55950L, summaries.sumOf { it.currentBalanceCents })

        val dailyTotals = AccountingLedgerCalculator.computeDailyCategoryTotals(records)
        assertEquals(1, dailyTotals.size)
        val dining = dailyTotals.first()
        assertEquals("餐饮", dining.category)
        assertEquals(2, dining.recordCount)
        assertEquals(4050L, dining.totalCents)
        assertTrue(dining.accountBreakdownText.contains("微信¥12.00"))
        assertTrue(dining.accountBreakdownText.contains("银行卡¥28.50"))
    }

    @Test
    fun `lockScreenPrefs persists asset privacy mask toggle`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.lockscreen.LockScreenPrefs.setAssetHidden(context, true)
        assertTrue(com.example.lockscreen.LockScreenPrefs.isAssetHidden(context))
        com.example.lockscreen.LockScreenPrefs.setAssetHidden(context, false)
        assertFalse(com.example.lockscreen.LockScreenPrefs.isAssetHidden(context))
    }

    @Test
    fun `lockScreenBootReceiver handles boot completed and package replaced safely`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val receiver = com.example.lockscreen.LockScreenBootReceiver()

        com.example.lockscreen.LockScreenPrefs.setEnabled(context, true)
        receiver.onReceive(context, android.content.Intent(android.content.Intent.ACTION_BOOT_COMPLETED))
        receiver.onReceive(context, android.content.Intent(android.content.Intent.ACTION_MY_PACKAGE_REPLACED))
        assertTrue(com.example.lockscreen.LockScreenPrefs.isEnabled(context))

        com.example.lockscreen.LockScreenPrefs.setEnabled(context, false)
        receiver.onReceive(context, android.content.Intent(android.content.Intent.ACTION_BOOT_COMPLETED))
        assertFalse(com.example.lockscreen.LockScreenPrefs.isEnabled(context))
    }

    @Test
    fun `amountExpressionParser parses inline item notes with half and full width parens`() {
        val expr = AmountExpressionParser.parse("10+20(午餐)+30.5（咖啡）")
        assertTrue(expr.isValid)
        assertTrue(expr.isMultiAddSplit)
        assertEquals(6050L, expr.totalCents)
        assertEquals(3, expr.splitItems.size)
        assertEquals(1000L, expr.splitItems[0].amountCents)
        assertEquals("", expr.splitItems[0].itemNote)
        assertEquals(2000L, expr.splitItems[1].amountCents)
        assertEquals("午餐", expr.splitItems[1].itemNote)
        assertEquals(3050L, expr.splitItems[2].amountCents)
        assertEquals("咖啡", expr.splitItems[2].itemNote)

        assertFalse(AmountExpressionParser.parse("10+20(午餐").isValid)
    }

    @Test
    fun `accountingLedgerCalculator keeps backfill records in stats without mutating account balance`() {
        val accounts = listOf(
            AccountingAccountEntity(id = 1, name = "微信", emoji = "💬", initialBalanceCents = 10000L)
        )
        val records = listOf(
            AccountingRecord(
                id = 1,
                type = AccountingType.EXPENSE.name,
                amountCents = 2500L,
                category = "餐饮",
                account = "微信",
                dateString = "2026-12-06",
                isBackfill = true
            ),
            AccountingRecord(
                id = 2,
                type = AccountingType.EXPENSE.name,
                amountCents = 1500L,
                category = "交通",
                account = "微信",
                dateString = "2026-12-06",
                isBackfill = false
            )
        )
        val summaries = AccountingLedgerCalculator.computeAccountSummaries(accounts, records, "2026-12")
        val wechat = summaries.first()
        // Initial 100.00 - only normal 15.00 = 85.00 (25.00 backfill must not reduce balance)
        assertEquals(8500L, wechat.currentBalanceCents)
        // Month expense stats include both 25.00 + 15.00 = 40.00
        assertEquals(4000L, wechat.monthExpenseCents)
    }

    @Test
    fun `draftStorage and tagPrefs persist and clear reliably`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.util.DraftStorage.clearTaskDraft(context, 0L)
        com.example.util.DraftStorage.clearDiaryDraft(context, 0L)

        val subtasksJson = TaskItem.encodeSubtasksJson(
            listOf(TaskSubtask(id = "d1", title = "整理错题本", isCompleted = false))
        )
        com.example.util.DraftStorage.saveTaskDraft(
            context,
            com.example.util.TaskDraft(
                targetTaskId = 0L,
                title = "草稿任务",
                description = "自动保存内容",
                showOnLockScreen = true,
                isWeeklyTask = true,
                subtasksJson = subtasksJson
            )
        )
        val loadedTask = com.example.util.DraftStorage.loadTaskDraft(context, 0L)
        assertNotNull(loadedTask)
        assertEquals("草稿任务", loadedTask?.title)
        assertTrue(loadedTask?.showOnLockScreen == true)
        assertTrue(loadedTask?.isWeeklyTask == true)
        assertEquals(1, TaskItem.decodeSubtasksJson(loadedTask?.subtasksJson ?: "[]").size)

        com.example.util.DraftStorage.clearTaskDraft(context, 0L)
        assertEquals(null, com.example.util.DraftStorage.loadTaskDraft(context, 0L))

        com.example.util.TagPrefs.addCustomTag(context, "自研标签")
        assertTrue(com.example.util.TagPrefs.getCustomTags(context).contains("自研标签"))
    }

    @Test
    fun `tagPrefs removeCustomTag deletes custom tags, preserves built-in subject tags, and re-adding un-deletes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.util.TagPrefs.addCustomTag(context, "临时标签")
        assertTrue(com.example.util.TagPrefs.getCustomTags(context).contains("临时标签"))

        com.example.util.TagPrefs.removeCustomTag(context, "临时标签")
        assertFalse(com.example.util.TagPrefs.getCustomTags(context).contains("临时标签"))
        assertTrue(com.example.util.TagPrefs.getDeletedTags(context).contains("临时标签"))

        // Built-in tags and preset study subjects must never be deleted
        assertTrue(com.example.util.TagPrefs.isBuiltInTag("工作"))
        assertTrue(com.example.util.TagPrefs.isBuiltInTag("高数"))
        assertTrue(com.example.util.TagPrefs.isBuiltInTag("英语"))
        com.example.util.TagPrefs.removeCustomTag(context, "工作")
        com.example.util.TagPrefs.removeCustomTag(context, "高数")
        assertFalse(com.example.util.TagPrefs.getDeletedTags(context).contains("工作"))
        assertFalse(com.example.util.TagPrefs.getDeletedTags(context).contains("高数"))

        // Manually re-adding clears the deleted mark
        com.example.util.TagPrefs.addCustomTag(context, "临时标签")
        assertTrue(com.example.util.TagPrefs.getCustomTags(context).contains("临时标签"))
        assertFalse(com.example.util.TagPrefs.getDeletedTags(context).contains("临时标签"))
    }

    @Test
    fun `accountingLedgerCalculator updates both paid and reimbursed accounts for AA split-bill`() {
        val accounts = listOf(
            AccountingAccountEntity(id = 1, name = "银行卡", emoji = "🏦", initialBalanceCents = 100000L, sortOrder = 0),
            AccountingAccountEntity(id = 2, name = "微信", emoji = "💬", initialBalanceCents = 20000L, sortOrder = 1)
        )
        val records = listOf(
            AccountingRecord(
                id = 10,
                type = AccountingType.EXPENSE.name,
                amountCents = 5200L, // Net expense = 100.00 - 48.00 (rounded AA)
                category = "餐饮",
                account = "银行卡",
                targetAccount = "微信",
                note = "朋友聚餐AA",
                dateString = "2026-12-08",
                isAaMode = true,
                aaTotalPaidCents = 10000L,
                aaReceivedCents = 4800L
            ),
            AccountingRecord(
                id = 11,
                type = AccountingType.EXPENSE.name,
                amountCents = 1500L, // Exact half of 30.00 refunded to missing custom account "支付宝"
                category = "交通",
                account = "银行卡",
                targetAccount = "支付宝",
                note = "拼车AA",
                dateString = "2026-12-08",
                isAaMode = true,
                aaTotalPaidCents = 3000L,
                aaReceivedCents = 1500L
            )
        )

        val summaries = AccountingLedgerCalculator.computeAccountSummaries(accounts, records, "2026-12")
        val bank = summaries.first { it.account.name == "银行卡" }
        val wechat = summaries.first { it.account.name == "微信" }
        val alipay = summaries.firstOrNull { it.account.name == "支付宝" }

        assertNotNull(alipay)
        // Bank paid 100.00 + 30.00 = 130.00 -> 1000.00 - 130.00 = 870.00
        assertEquals(87000L, bank.currentBalanceCents)
        // Monthly expense reflects net expense only: 52.00 + 15.00 = 67.00
        assertEquals(6700L, bank.monthExpenseCents)
        // WeChat received 48.00 -> 200.00 + 48.00 = 248.00
        assertEquals(24800L, wechat.currentBalanceCents)
        assertEquals(0L, wechat.monthExpenseCents)
        // Alipay auto-created and received 15.00
        assertEquals(1500L, alipay!!.currentBalanceCents)
        // Total net worth drops by exact net expenses (1200.00 - 67.00 = 1133.00)
        assertEquals(113300L, summaries.sumOf { it.currentBalanceCents })
    }

    @Test
    fun `taskItem resetSubtasksJsonForNewCycle resets all subtask check states`() {
        val task = TaskItem(
            id = 5L,
            title = "高数每周练习",
            categoryTag = "高数",
            isWeeklyTask = true,
            cycleNumber = 3,
            subtasksJson = TaskItem.encodeSubtasksJson(
                listOf(
                    TaskSubtask(id = "a", title = "看第三章网课", isCompleted = true),
                    TaskSubtask(id = "b", title = "做课后习题", isCompleted = true)
                )
            )
        )
        val resetList = TaskItem.decodeSubtasksJson(task.resetSubtasksJsonForNewCycle())
        assertEquals(2, resetList.size)
        assertTrue(resetList.none { it.isCompleted })
        assertEquals(listOf("看第三章网课", "做课后习题"), resetList.map { it.title })
    }

    @Test
    fun `taskItemCard expands subtasks and toggles subtask completion directly on card`() {
        val sampleTask = TaskItem(
            id = 77L,
            title = "英语每周阅读",
            categoryTag = "英语",
            isWeeklyTask = true,
            cycleNumber = 1,
            subtasksJson = TaskItem.encodeSubtasksJson(
                listOf(
                    TaskSubtask(id = "sub_1", title = "精读两篇真题", isCompleted = false),
                    TaskSubtask(id = "sub_2", title = "整理生词本", isCompleted = true)
                )
            )
        )
        var toggledId: String? = null
        composeTestRule.setContent {
            MyApplicationTheme {
                TaskItemCard(
                    task = sampleTask,
                    onToggleComplete = {},
                    onToggleSubtask = { toggledId = it },
                    onToggleLockScreen = {},
                    onEdit = {},
                    onDelete = {}
                )
            }
        }

        // Expand subtasks directly on card and toggle first subtask
        composeTestRule.onNodeWithTag("task_subtasks_toggle_77").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("task_card_subtask_check_77_sub_1").performClick()
        assertEquals("sub_1", toggledId)
    }

    @Test
    fun `accountingEditDialog AA mode excludes half-rounded helper and retains exact helpers`() {
        val accounts = listOf(
            AccountingAccountEntity(id = 1, name = "银行卡", emoji = "🏦", initialBalanceCents = 50000L),
            AccountingAccountEntity(id = 2, name = "微信", emoji = "💬", initialBalanceCents = 10000L)
        )
        composeTestRule.setContent {
            MyApplicationTheme {
                AccountingEditDialog(
                    accounts = accounts,
                    customCategories = emptyList(),
                    onDismiss = {},
                    onSaveRecords = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("accounting_aa_switch").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("accounting_aa_helper_对半(50%)").assertExists()
        composeTestRule.onNodeWithTag("accounting_aa_helper_对半四舍五入(元)").assertDoesNotExist()
        composeTestRule.onNodeWithText("对半四舍五入(元)").assertDoesNotExist()
    }

    @Test
    fun `taskItem applyDailyCrossDayRefresh resets across midnight and preserves or clears streaks`() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 10, 8, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMillis = nowCal.timeInMillis
        val yesterdayKey = TaskItem.yesterdayDateKey(nowMillis)
        val threeDaysAgoCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, -3)
        }
        val threeDaysAgoKey = TaskItem.todayDateKey(threeDaysAgoCal.timeInMillis)

        // Completed yesterday -> resets completion + subtasks for today, keeps streakCount
        val doneYesterday = TaskItem(
            id = 10L,
            title = "每日跑步 3 公里",
            repeatType = TaskRepeatType.DAILY.name,
            isCompleted = true,
            completedAt = nowMillis - 24L * 3600_000L,
            streakCount = 6,
            lastCompletedCycleKey = yesterdayKey,
            subtasksJson = TaskItem.encodeSubtasksJson(
                listOf(TaskSubtask(id = "r1", title = "热身拉伸", isCompleted = true))
            )
        )
        val refreshedKeepStreak = TaskItem.applyDailyCrossDayRefresh(doneYesterday, nowMillis)
        assertNotNull(refreshedKeepStreak)
        assertFalse(refreshedKeepStreak!!.isCompleted)
        assertEquals(6, refreshedKeepStreak.streakCount)
        assertEquals(yesterdayKey, refreshedKeepStreak.lastCompletedCycleKey)
        assertTrue(refreshedKeepStreak.getSubtasks().none { it.isCompleted })

        // Completed 3 days ago -> resets completion AND clears missed streak
        val missedStreak = doneYesterday.copy(
            lastCompletedCycleKey = threeDaysAgoKey,
            streakCount = 6
        )
        val refreshedResetStreak = TaskItem.applyDailyCrossDayRefresh(missedStreak, nowMillis)
        assertNotNull(refreshedResetStreak)
        assertFalse(refreshedResetStreak!!.isCompleted)
        assertEquals(0, refreshedResetStreak.streakCount)
        assertEquals("", refreshedResetStreak.lastCompletedCycleKey)
    }

    @Test
    fun `taskItem toggleCompletionWithStreak increments and reverts daily and weekly streaks`() {
        val dayCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 10, 19, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMillis = dayCal.timeInMillis
        val yesterdayKey = TaskItem.yesterdayDateKey(nowMillis)
        val prevWeekKey = TaskItem.previousWeekCycleKey(nowMillis)

        val dailyTask = TaskItem(
            id = 1L,
            title = "每日阅读 30 分钟",
            repeatType = TaskRepeatType.DAILY.name,
            isCompleted = false,
            streakCount = 4,
            lastCompletedCycleKey = yesterdayKey
        )
        val checkedDaily = TaskItem.toggleCompletionWithStreak(dailyTask, nowMillis)
        assertTrue(checkedDaily.isCompleted)
        assertEquals(5, checkedDaily.streakCount)
        assertEquals(TaskItem.todayDateKey(nowMillis), checkedDaily.lastCompletedCycleKey)

        val uncheckedDaily = TaskItem.toggleCompletionWithStreak(checkedDaily, nowMillis)
        assertFalse(uncheckedDaily.isCompleted)
        assertEquals(4, uncheckedDaily.streakCount)
        assertEquals(yesterdayKey, uncheckedDaily.lastCompletedCycleKey)

        val weeklyTask = TaskItem(
            id = 2L,
            title = "高数每周习题",
            repeatType = TaskRepeatType.WEEKLY.name,
            isWeeklyTask = true,
            isCompleted = false,
            streakCount = 2,
            lastCompletedCycleKey = prevWeekKey
        )
        val checkedWeekly = TaskItem.toggleCompletionWithStreak(weeklyTask, nowMillis)
        assertTrue(checkedWeekly.isCompleted)
        assertEquals(3, checkedWeekly.streakCount)
        assertEquals(TaskItem.weekCycleKey(nowMillis), checkedWeekly.lastCompletedCycleKey)

        val uncheckedWeekly = TaskItem.toggleCompletionWithStreak(checkedWeekly, nowMillis)
        assertFalse(uncheckedWeekly.isCompleted)
        assertEquals(2, uncheckedWeekly.streakCount)
        assertEquals(prevWeekKey, uncheckedWeekly.lastCompletedCycleKey)
    }

    @Test
    fun `taskItem dueSoon countdown and autoPinOnDue surface urgent tasks on lock screen`() {
        val now = 1_765_000_000_000L
        val dueIn5Hours = TaskItem(
            id = 30L,
            title = "实验报告提交",
            dueDate = now + 5L * 3600_000L,
            showOnLockScreen = false,
            autoPinOnDue = true
        )
        assertTrue(dueIn5Hours.isDueSoonOrOverdue(now))
        assertFalse(dueIn5Hours.isOverdue(now))
        assertEquals("剩5小时", dueIn5Hours.formatDueCountdown(now))
        assertTrue(dueIn5Hours.shouldDisplayOnLockScreen(now))

        val dueIn5Days = dueIn5Hours.copy(dueDate = now + 5L * 24L * 3600_000L)
        assertFalse(dueIn5Days.isDueSoonOrOverdue(now))
        assertEquals(null, dueIn5Days.formatDueCountdown(now))
        assertFalse(dueIn5Days.shouldDisplayOnLockScreen(now))

        val overdue = dueIn5Hours.copy(dueDate = now - 60_000L)
        assertTrue(overdue.isOverdue(now))
        assertEquals("已逾期", overdue.formatDueCountdown(now))
        assertTrue(overdue.shouldDisplayOnLockScreen(now))
    }

    @Test
    fun `reminderScheduler computes next daily and weekly recurring trigger millis accurately`() {
        // 2026-12-10 is Thursday at 21:00
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 10, 21, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMillis = nowCal.timeInMillis

        // Daily at 20:00 (already passed today -> must advance to Dec 11 20:00)
        val dailyTask = TaskItem(
            id = 41L,
            title = "每天背单词",
            repeatType = TaskRepeatType.DAILY.name,
            repeatReminderEnabled = true,
            repeatReminderHour = 20,
            repeatReminderMinute = 0
        )
        val nextDaily = ReminderScheduler.computeNextRecurringTriggerMillis(dailyTask, nowMillis)!!
        val dailyRes = Calendar.getInstance().apply { timeInMillis = nextDaily }
        assertEquals(11, dailyRes.get(Calendar.DAY_OF_MONTH))
        assertEquals(20, dailyRes.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, dailyRes.get(Calendar.MINUTE))

        // Weekly on Friday (dayOfWeek = 5) at 18:30 -> must schedule Dec 11 18:30
        val weeklyTask = TaskItem(
            id = 42L,
            title = "每周提交实验周报",
            repeatType = TaskRepeatType.WEEKLY.name,
            isWeeklyTask = true,
            repeatReminderEnabled = true,
            repeatReminderDayOfWeek = 5,
            repeatReminderHour = 18,
            repeatReminderMinute = 30
        )
        val nextWeekly = ReminderScheduler.computeNextRecurringTriggerMillis(weeklyTask, nowMillis)!!
        val weeklyRes = Calendar.getInstance().apply { timeInMillis = nextWeekly }
        assertEquals(Calendar.FRIDAY, weeklyRes.get(Calendar.DAY_OF_WEEK))
        assertEquals(18, weeklyRes.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, weeklyRes.get(Calendar.MINUTE))
        assertTrue(nextWeekly > nowMillis)
    }

    @Test
    fun `draftStorage persists v29 planId repeat reminder and autoPin fields`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.util.DraftStorage.clearTaskDraft(context, 99L)

        com.example.util.DraftStorage.saveTaskDraft(
            context,
            com.example.util.TaskDraft(
                targetTaskId = 99L,
                title = "编译原理课程设计",
                planId = 7L,
                repeatType = TaskRepeatType.WEEKLY.name,
                isWeeklyTask = true,
                repeatReminderEnabled = true,
                repeatReminderDayOfWeek = 6,
                repeatReminderHour = 10,
                repeatReminderMinute = 15,
                autoPinOnDue = true
            )
        )
        val loaded = com.example.util.DraftStorage.loadTaskDraft(context, 99L)
        assertNotNull(loaded)
        assertEquals(7L, loaded?.planId)
        assertEquals(TaskRepeatType.WEEKLY.name, loaded?.repeatType)
        assertTrue(loaded?.repeatReminderEnabled == true)
        assertEquals(6, loaded?.repeatReminderDayOfWeek)
        assertEquals(10, loaded?.repeatReminderHour)
        assertEquals(15, loaded?.repeatReminderMinute)
        assertTrue(loaded?.autoPinOnDue == true)

        com.example.util.DraftStorage.clearTaskDraft(context, 99L)
    }

    @Test
    fun `taskItemCard renders plan badge daily streak recurring reminder and due countdown badges`() {
        val soonMillis = System.currentTimeMillis() + 6L * 3600_000L
        val sampleTask = TaskItem(
            id = 88L,
            title = "每日算法刷题",
            categoryTag = "算法",
            dueDate = soonMillis,
            planId = 3L,
            repeatType = TaskRepeatType.DAILY.name,
            streakCount = 5,
            repeatReminderEnabled = true,
            repeatReminderHour = 20,
            repeatReminderMinute = 30,
            autoPinOnDue = true
        )
        composeTestRule.setContent {
            MyApplicationTheme {
                TaskItemCard(
                    task = sampleTask,
                    planTitle = "秋招算法冲刺",
                    planEmoji = "💻",
                    onToggleComplete = {},
                    onToggleLockScreen = {},
                    onEdit = {},
                    onDelete = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("task_plan_badge_88", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("💻 秋招算法冲刺", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithTag("task_daily_badge_88", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("🔄 每天打卡", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithTag("task_streak_badge_88", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("🔥 连续5天", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithTag("task_repeat_reminder_badge_88", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("⏰ 每天 20:30", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithTag("task_countdown_badge_88", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `planDetailOverviewContent groups tasks into dated undated and collapsible completed sections`() {
        val now = System.currentTimeMillis()
        val plan = TaskPlanEntity(
            id = 5L,
            title = "数据结构与算法",
            description = "学期全部考核任务",
            emoji = "📘",
            categoryTag = "专业课"
        )
        val tasks = listOf(
            TaskItem(id = 101L, title = "实验二链表提交", planId = 5L, dueDate = now + 48L * 3600_000L),
            TaskItem(id = 102L, title = "小组大作业选题", planId = 5L, dueDate = null),
            TaskItem(id = 103L, title = "第一次随堂测验", planId = 5L, isCompleted = true, completedAt = now)
        )

        val groups = groupPlanTasks(tasks)
        assertEquals(1, groups.datedPending.size)
        assertEquals(1, groups.undatedPending.size)
        assertEquals(1, groups.completed.size)

        composeTestRule.setContent {
            MyApplicationTheme {
                PlanDetailOverviewContent(
                    plan = plan,
                    planTasks = tasks,
                    onBack = {},
                    onEditPlan = {},
                    onAddTaskUnderPlan = {},
                    onToggleComplete = {},
                    onToggleSubtask = { _, _ -> },
                    onToggleLockScreen = {},
                    onNextWeeklyCycle = {},
                    onEditTask = {},
                    onDeleteTask = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("plan_detail_list")
            .performScrollToNode(hasTestTag("plan_section_dated"))
        composeTestRule.onNodeWithTag("plan_section_dated").assertExists()
        composeTestRule.onNodeWithTag("plan_detail_list")
            .performScrollToNode(hasText("实验二链表提交"))
        composeTestRule.onNodeWithText("实验二链表提交").assertExists()

        composeTestRule.onNodeWithTag("plan_detail_list")
            .performScrollToNode(hasTestTag("plan_section_undated"))
        composeTestRule.onNodeWithTag("plan_section_undated").assertExists()
        composeTestRule.onNodeWithTag("plan_detail_list")
            .performScrollToNode(hasText("小组大作业选题"))
        composeTestRule.onNodeWithText("小组大作业选题").assertExists()

        // Completed section starts collapsed, expands on click
        composeTestRule.onNodeWithText("第一次随堂测验").assertDoesNotExist()
        composeTestRule.onNodeWithTag("plan_detail_list")
            .performScrollToNode(hasTestTag("plan_section_completed_toggle"))
        composeTestRule.onNodeWithTag("plan_section_completed_toggle").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("plan_detail_list")
            .performScrollToNode(hasText("第一次随堂测验"))
        composeTestRule.onNodeWithText("第一次随堂测验").assertExists()
    }
}
