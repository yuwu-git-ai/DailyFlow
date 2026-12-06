package com.example

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import com.example.data.security.SecurityManager
import com.example.ui.components.LockScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.util.AmountExpressionParser
import com.example.util.FileHelper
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
    fun `single-file json export and import roundtrips all modules including schema v4 accounting metadata`() {
        val json = FileHelper.exportToJson(
            tasks = listOf(TaskItem(title = "完成季度报告", priority = "HIGH")),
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
        assertEquals(5, imported.schemaVersion)
        assertFalse("v5 JSON should not serialize imageUris", json.contains("imageUris"))
        assertEquals(1, imported.tasks.size)
        assertEquals("完成季度报告", imported.tasks.first().title)
        assertEquals(1, imported.diaries.size)
        assertEquals("晴天日记", imported.diaries.first().title)
        assertEquals(1, imported.growthLogs.size)
        assertEquals("MILESTONE", imported.growthLogs.first().statusType)
        assertEquals(2, imported.accountingRecords.size)
        assertEquals(3850L, imported.accountingRecords.first().amountCents)
        assertEquals("微信", imported.accountingRecords[1].targetAccount)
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

        com.example.util.DraftStorage.saveTaskDraft(
            context,
            com.example.util.TaskDraft(
                targetTaskId = 0L,
                title = "草稿任务",
                description = "自动保存内容",
                showOnLockScreen = true
            )
        )
        val loadedTask = com.example.util.DraftStorage.loadTaskDraft(context, 0L)
        assertNotNull(loadedTask)
        assertEquals("草稿任务", loadedTask?.title)
        assertTrue(loadedTask?.showOnLockScreen == true)

        com.example.util.DraftStorage.clearTaskDraft(context, 0L)
        assertEquals(null, com.example.util.DraftStorage.loadTaskDraft(context, 0L))

        com.example.util.TagPrefs.addCustomTag(context, "自研标签")
        assertTrue(com.example.util.TagPrefs.getCustomTags(context).contains("自研标签"))
    }
}
