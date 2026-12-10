package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.abs

enum class AccountingType(val label: String, val symbol: String) {
    EXPENSE("支出", "-"),
    INCOME("收入", "+"),
    TRANSFER("转账", "⇄")
}

data class AccountingCategory(
    val name: String,
    val emoji: String,
    val type: AccountingType,
    val isCustom: Boolean = false
)

object AccountingCategories {
    val expenseCategories = listOf(
        AccountingCategory("餐饮", "🍜", AccountingType.EXPENSE),
        AccountingCategory("交通", "🚇", AccountingType.EXPENSE),
        AccountingCategory("购物", "🛍️", AccountingType.EXPENSE),
        AccountingCategory("居住", "🏠", AccountingType.EXPENSE),
        AccountingCategory("娱乐", "🎮", AccountingType.EXPENSE),
        AccountingCategory("学习", "📚", AccountingType.EXPENSE),
        AccountingCategory("医疗", "💊", AccountingType.EXPENSE),
        AccountingCategory("其他", "📦", AccountingType.EXPENSE)
    )

    val incomeCategories = listOf(
        AccountingCategory("工资", "💼", AccountingType.INCOME),
        AccountingCategory("奖金", "🏆", AccountingType.INCOME),
        AccountingCategory("兼职", "🧑‍💻", AccountingType.INCOME),
        AccountingCategory("理财", "📈", AccountingType.INCOME),
        AccountingCategory("红包", "🧧", AccountingType.INCOME),
        AccountingCategory("退款", "↩️", AccountingType.INCOME),
        AccountingCategory("其他", "💎", AccountingType.INCOME)
    )

    val paymentAccounts = listOf("微信", "支付宝", "银行卡", "现金", "信用卡")

    fun defaultAccountEmoji(name: String): String = when (name) {
        "微信" -> "💬"
        "支付宝" -> "💠"
        "银行卡" -> "🏦"
        "现金" -> "💵"
        "信用卡" -> "💳"
        else -> "👛"
    }

    fun defaultAccountEntities(now: Long = System.currentTimeMillis()): List<AccountingAccountEntity> {
        return paymentAccounts.mapIndexed { index, name ->
            AccountingAccountEntity(
                name = name,
                emoji = defaultAccountEmoji(name),
                initialBalanceCents = 0L,
                sortOrder = index,
                createdAt = now,
                updatedAt = now
            )
        }
    }

    fun findEmoji(
        category: String,
        type: AccountingType,
        customCategories: List<AccountingCategoryEntity> = emptyList()
    ): String {
        if (type == AccountingType.TRANSFER) return "⇄"
        val customMatch = customCategories.firstOrNull {
            it.name == category && it.type == type.name
        }
        if (customMatch != null) return customMatch.emoji
        val list = if (type == AccountingType.INCOME) incomeCategories else expenseCategories
        return list.firstOrNull { it.name == category }?.emoji
            ?: if (type == AccountingType.INCOME) "💰" else "🧾"
    }
}

@Entity(tableName = "accounting_records")
data class AccountingRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val type: String = AccountingType.EXPENSE.name, // "EXPENSE", "INCOME", or "TRANSFER"
    val amountCents: Long,                          // Stored in cents (分) to prevent float rounding error
    val category: String = "餐饮",
    val account: String = "微信",
    val targetAccount: String = "",                 // Destination account when type == "TRANSFER"
    val note: String = "",
    val dateString: String,                         // YYYY-MM-DD
    val timestamp: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isBackfill: Boolean = false,                // True: recorded in ledger history without altering asset balance
    val isAaMode: Boolean = false,                  // True: AA split-bill where aaTotalPaidCents leaves account and aaReceivedCents enters targetAccount
    val aaTotalPaidCents: Long = 0L,                // Gross amount paid out from `account`
    val aaReceivedCents: Long = 0L                  // Reimbursement received into `targetAccount`
) {
    fun getAccountingType(): AccountingType {
        return try {
            AccountingType.valueOf(type)
        } catch (e: Exception) {
            AccountingType.EXPENSE
        }
    }

    fun getEmoji(customCategories: List<AccountingCategoryEntity> = emptyList()): String {
        return AccountingCategories.findEmoji(category, getAccountingType(), customCategories)
    }

    fun formattedAmount(withSymbol: Boolean = true): String {
        val plain = formatCentsToYuan(amountCents)
        return if (withSymbol) {
            val prefix = when (getAccountingType()) {
                AccountingType.INCOME -> "+¥"
                AccountingType.EXPENSE -> "-¥"
                AccountingType.TRANSFER -> "⇄¥"
            }
            "$prefix$plain"
        } else {
            "¥$plain"
        }
    }

    companion object {
        fun parseYuanToCents(input: String): Long? {
            val trimmed = input.trim().replace(",", "").replace("¥", "")
            if (trimmed.isEmpty()) return null
            return try {
                val decimal = BigDecimal(trimmed)
                if (decimal <= BigDecimal.ZERO) return null
                decimal.multiply(BigDecimal(100))
                    .setScale(0, RoundingMode.HALF_UP)
                    .longValueExact()
            } catch (e: Exception) {
                null
            }
        }

        fun parseSignedYuanToCents(input: String): Long? {
            val trimmed = input.trim().replace(",", "").replace("¥", "")
            if (trimmed.isEmpty()) return null
            return try {
                val decimal = BigDecimal(trimmed)
                decimal.multiply(BigDecimal(100))
                    .setScale(0, RoundingMode.HALF_UP)
                    .longValueExact()
            } catch (e: Exception) {
                null
            }
        }

        fun parseNonNegativeYuanToCents(input: String): Long? {
            val trimmed = input.trim().replace(",", "").replace("¥", "")
            if (trimmed.isEmpty()) return 0L
            return try {
                val decimal = BigDecimal(trimmed)
                if (decimal < BigDecimal.ZERO) return null
                decimal.multiply(BigDecimal(100))
                    .setScale(0, RoundingMode.HALF_UP)
                    .longValueExact()
            } catch (e: Exception) {
                null
            }
        }

        fun formatCentsToYuan(cents: Long): String {
            val absCents = abs(cents)
            val yuan = absCents / 100
            val remainder = absCents % 100
            val formatted = String.format(Locale.US, "%d.%02d", yuan, remainder)
            return if (cents < 0) "-$formatted" else formatted
        }
    }
}

@Entity(
    tableName = "accounting_accounts",
    indices = [Index(value = ["name"], unique = true)]
)
data class AccountingAccountEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val emoji: String = "💳",
    val initialBalanceCents: Long = 0L,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "accounting_categories",
    indices = [Index(value = ["type", "name"], unique = true)]
)
data class AccountingCategoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val emoji: String = "🧾",
    val type: String = AccountingType.EXPENSE.name,
    val isCustom: Boolean = true,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "accounting_budgets",
    indices = [Index(value = ["category"], unique = true)]
)
data class AccountingBudgetEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val category: String,
    val monthlyLimitCents: Long,
    val updatedAt: Long = System.currentTimeMillis()
)

data class AccountingAccountSummary(
    val account: AccountingAccountEntity,
    val currentBalanceCents: Long,
    val monthExpenseCents: Long,
    val monthIncomeCents: Long
)

data class DailyCategoryTotal(
    val category: String,
    val emoji: String,
    val totalCents: Long,
    val recordCount: Int,
    val accountBreakdownText: String
)

data class BudgetStatus(
    val category: String,
    val emoji: String,
    val limitCents: Long,
    val spentCents: Long,
    val ratio: Float,
    val isWarning: Boolean,
    val isOverspent: Boolean
)

object AccountingLedgerCalculator {

    fun computeAccountSummaries(
        accounts: List<AccountingAccountEntity>,
        records: List<AccountingRecord>,
        monthPrefix: String
    ): List<AccountingAccountSummary> {
        val accountMap = linkedMapOf<String, AccountingAccountEntity>()
        accounts.sortedBy { it.sortOrder }.forEach { accountMap[it.name] = it }

        // Ensure any account referenced by imported/historical records also appears seamlessly
        records.forEach { r ->
            if (r.account.isNotBlank() && !accountMap.containsKey(r.account)) {
                accountMap[r.account] = AccountingAccountEntity(
                    name = r.account,
                    emoji = AccountingCategories.defaultAccountEmoji(r.account),
                    initialBalanceCents = 0L,
                    sortOrder = accountMap.size + 10
                )
            }
            if ((r.getAccountingType() == AccountingType.TRANSFER || (r.getAccountingType() == AccountingType.EXPENSE && r.isAaMode)) &&
                r.targetAccount.isNotBlank() &&
                !accountMap.containsKey(r.targetAccount)
            ) {
                accountMap[r.targetAccount] = AccountingAccountEntity(
                    name = r.targetAccount,
                    emoji = AccountingCategories.defaultAccountEmoji(r.targetAccount),
                    initialBalanceCents = 0L,
                    sortOrder = accountMap.size + 10
                )
            }
        }

        return accountMap.values.map { acc ->
            var delta = 0L
            var monthExp = 0L
            var monthInc = 0L

            for (r in records) {
                val inMonth = r.dateString.startsWith(monthPrefix)
                when (r.getAccountingType()) {
                    AccountingType.EXPENSE -> {
                        if (r.isAaMode) {
                            if (!r.isBackfill) {
                                if (r.account == acc.name) {
                                    delta -= r.aaTotalPaidCents
                                }
                                val receiveAcc = r.targetAccount.ifBlank { r.account }
                                if (receiveAcc == acc.name) {
                                    delta += r.aaReceivedCents
                                }
                            }
                            if (r.account == acc.name && inMonth) {
                                monthExp += r.amountCents
                            }
                        } else if (r.account == acc.name) {
                            if (!r.isBackfill) {
                                delta -= r.amountCents
                            }
                            if (inMonth) monthExp += r.amountCents
                        }
                    }
                    AccountingType.INCOME -> {
                        if (r.account == acc.name) {
                            if (!r.isBackfill) {
                                delta += r.amountCents
                            }
                            if (inMonth) monthInc += r.amountCents
                        }
                    }
                    AccountingType.TRANSFER -> {
                        if (!r.isBackfill) {
                            if (r.account == acc.name) {
                                delta -= r.amountCents
                            }
                            if (r.targetAccount == acc.name) {
                                delta += r.amountCents
                            }
                        }
                    }
                }
            }

            AccountingAccountSummary(
                account = acc,
                currentBalanceCents = acc.initialBalanceCents + delta,
                monthExpenseCents = monthExp,
                monthIncomeCents = monthInc
            )
        }
    }

    fun computeDailyCategoryTotals(
        dayRecords: List<AccountingRecord>,
        customCategories: List<AccountingCategoryEntity> = emptyList()
    ): List<DailyCategoryTotal> {
        return dayRecords
            .filter { it.getAccountingType() == AccountingType.EXPENSE }
            .groupBy { it.category }
            .map { (cat, list) ->
                val total = list.sumOf { it.amountCents }
                val byAccount = list.groupBy { it.account }
                    .mapValues { (_, items) -> items.sumOf { it.amountCents } }
                val breakdown = if (byAccount.size <= 1) {
                    byAccount.keys.firstOrNull().orEmpty()
                } else {
                    byAccount.entries.joinToString(" + ") { (accName, cents) ->
                        "$accName¥${AccountingRecord.formatCentsToYuan(cents)}"
                    }
                }
                DailyCategoryTotal(
                    category = cat,
                    emoji = AccountingCategories.findEmoji(cat, AccountingType.EXPENSE, customCategories),
                    totalCents = total,
                    recordCount = list.size,
                    accountBreakdownText = breakdown
                )
            }
            .sortedByDescending { it.totalCents }
    }
}
