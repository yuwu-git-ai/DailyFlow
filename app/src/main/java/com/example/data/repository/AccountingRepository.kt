package com.example.data.repository

import com.example.core.module.DataModuleHandler
import com.example.data.db.AccountingDao
import com.example.data.model.AccountingAccountEntity
import com.example.data.model.AccountingBudgetEntity
import com.example.data.model.AccountingCategories
import com.example.data.model.AccountingCategoryEntity
import com.example.data.model.AccountingRecord
import com.example.data.model.AccountingType
import com.example.util.FileHelper
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

class AccountingRepository(
    private val accountingDao: AccountingDao
) : DataModuleHandler {

    override val moduleId: String = "accounting"
    override val displayName: String = "收支记账与资产"
    override val schemaVersion: Int = 3

    val allRecords: Flow<List<AccountingRecord>> = accountingDao.getAllRecords()
    val allAccounts: Flow<List<AccountingAccountEntity>> = accountingDao.getAllAccounts()
    val allCategories: Flow<List<AccountingCategoryEntity>> = accountingDao.getAllCategories()
    val allBudgets: Flow<List<AccountingBudgetEntity>> = accountingDao.getAllBudgets()

    fun getRecordsForMonth(yearMonthPrefix: String): Flow<List<AccountingRecord>> {
        return accountingDao.getRecordsForMonth(yearMonthPrefix)
    }

    suspend fun ensureDefaultAccountsSeeded() {
        val existing = accountingDao.getAllAccountsSnapshot()
        if (existing.isEmpty()) {
            accountingDao.insertAccountsIgnore(AccountingCategories.defaultAccountEntities())
        }
    }

    suspend fun insert(record: AccountingRecord): Long = accountingDao.insert(record)

    suspend fun insertAll(records: List<AccountingRecord>) = accountingDao.insertAll(records)

    suspend fun update(record: AccountingRecord) = accountingDao.update(record)

    suspend fun delete(record: AccountingRecord) = accountingDao.delete(record)

    suspend fun getAllSnapshot(): List<AccountingRecord> = accountingDao.getAllSnapshot()

    suspend fun getAllAccountsSnapshot(): List<AccountingAccountEntity> = accountingDao.getAllAccountsSnapshot()

    suspend fun getAllCategoriesSnapshot(): List<AccountingCategoryEntity> = accountingDao.getAllCategoriesSnapshot()

    suspend fun getAllBudgetsSnapshot(): List<AccountingBudgetEntity> = accountingDao.getAllBudgetsSnapshot()

    suspend fun insertAllAccounts(accounts: List<AccountingAccountEntity>) = accountingDao.insertAccountsIgnore(accounts)

    suspend fun insertAllCategories(categories: List<AccountingCategoryEntity>) = accountingDao.insertAllCategories(categories)

    suspend fun insertAllBudgets(budgets: List<AccountingBudgetEntity>) = accountingDao.insertAllBudgets(budgets)

    /**
     * Calibrates an existing or new asset account so its live computed balance equals [desiredBalanceCents].
     * initialBalanceCents = desiredBalanceCents - transactionDeltaCents.
     */
    suspend fun saveOrCalibrateAccount(
        existingAccountId: Long = 0L,
        oldName: String? = null,
        name: String,
        emoji: String,
        desiredBalanceCents: Long,
        transactionDeltaCents: Long
    ) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val now = System.currentTimeMillis()
        val benchmark = desiredBalanceCents - transactionDeltaCents

        val existing = if (existingAccountId > 0L) {
            accountingDao.getAccountById(existingAccountId)
        } else {
            accountingDao.getAccountByName(cleanName)
        }

        if (existing != null) {
            if (!oldName.isNullOrBlank() && oldName != cleanName) {
                accountingDao.renameAccountInRecords(oldName, cleanName)
                accountingDao.renameTargetAccountInRecords(oldName, cleanName)
            }
            accountingDao.updateAccount(
                existing.copy(
                    name = cleanName,
                    emoji = emoji.ifBlank { AccountingCategories.defaultAccountEmoji(cleanName) },
                    initialBalanceCents = benchmark,
                    updatedAt = now
                )
            )
        } else {
            val count = accountingDao.getAllAccountsSnapshot().size
            accountingDao.insertAccount(
                AccountingAccountEntity(
                    name = cleanName,
                    emoji = emoji.ifBlank { AccountingCategories.defaultAccountEmoji(cleanName) },
                    initialBalanceCents = benchmark,
                    sortOrder = count,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
    }

    suspend fun deleteAccountById(id: Long) = accountingDao.deleteAccountById(id)

    suspend fun addCustomCategory(name: String, emoji: String, type: AccountingType) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val count = accountingDao.getAllCategoriesSnapshot().size
        accountingDao.insertCategory(
            AccountingCategoryEntity(
                name = clean,
                emoji = emoji.ifBlank { if (type == AccountingType.INCOME) "💰" else "🧾" },
                type = type.name,
                isCustom = true,
                sortOrder = count
            )
        )
    }

    suspend fun deleteCustomCategory(id: Long) = accountingDao.deleteCategoryById(id)

    suspend fun upsertBudget(category: String, monthlyLimitCents: Long) {
        if (category.isBlank() || monthlyLimitCents <= 0L) return
        accountingDao.upsertBudget(
            AccountingBudgetEntity(
                category = category.trim(),
                monthlyLimitCents = monthlyLimitCents,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteBudget(category: String) = accountingDao.deleteBudgetByCategory(category)

    override suspend fun getRecordCount(): Int = accountingDao.getCount()

    override suspend fun clearAll() {
        accountingDao.clearAll()
        accountingDao.clearAllAccounts()
        accountingDao.clearAllCategories()
        accountingDao.clearAllBudgets()
    }

    override suspend fun exportToJsonArray(): JSONArray {
        return recordsToJsonArray(getAllSnapshot())
    }

    override suspend fun importFromJsonArray(array: JSONArray, merge: Boolean): Int {
        val parsed = parseAccountingJsonArray(array)
        if (!merge) {
            accountingDao.clearAll()
            insertAll(parsed)
            return parsed.size
        }
        val existingKeys = getAllSnapshot().map { it.dedupKey() }.toHashSet()
        val toInsert = parsed.filter { existingKeys.add(it.dedupKey()) }
        if (toInsert.isNotEmpty()) {
            insertAll(toInsert)
        }
        return toInsert.size
    }

    suspend fun importAccountsFromJsonArray(array: JSONArray, merge: Boolean) {
        val parsed = parseAccountsJsonArray(array)
        if (parsed.isEmpty()) {
            if (!merge) ensureDefaultAccountsSeeded()
            return
        }
        if (!merge) {
            accountingDao.clearAllAccounts()
            accountingDao.insertAccountsIgnore(parsed)
            return
        }
        val existingNames = accountingDao.getAllAccountsSnapshot().map { it.name }.toHashSet()
        for (acc in parsed) {
            if (!existingNames.contains(acc.name)) {
                accountingDao.insertAccount(acc)
            }
        }
    }

    suspend fun importCategoriesFromJsonArray(array: JSONArray, merge: Boolean) {
        val parsed = parseCategoriesJsonArray(array)
        if (!merge) {
            accountingDao.clearAllCategories()
        }
        if (parsed.isNotEmpty()) {
            accountingDao.insertAllCategories(parsed)
        }
    }

    suspend fun importBudgetsFromJsonArray(array: JSONArray, merge: Boolean) {
        val parsed = parseBudgetsJsonArray(array)
        if (!merge) {
            accountingDao.clearAllBudgets()
        }
        if (parsed.isNotEmpty()) {
            if (!merge) {
                accountingDao.insertAllBudgets(parsed)
            } else {
                val existingCats = accountingDao.getAllBudgetsSnapshot().map { it.category }.toHashSet()
                val toAdd = parsed.filter { !existingCats.contains(it.category) }
                if (toAdd.isNotEmpty()) {
                    accountingDao.insertAllBudgets(toAdd)
                }
            }
        }
    }

    private fun AccountingRecord.dedupKey(): String {
        return "${type}|${amountCents}|${category}|${account}|${targetAccount}|${dateString}|${timestamp}|${note}|${isBackfill}|${isAaMode}|${aaTotalPaidCents}|${aaReceivedCents}"
    }

    companion object {
        fun recordsToJsonArray(records: List<AccountingRecord>): JSONArray {
            val array = JSONArray()
            for (r in records) {
                val obj = JSONObject()
                obj.put("id", r.id)
                obj.put("type", r.type)
                obj.put("amountCents", r.amountCents)
                obj.put("category", r.category)
                obj.put("account", r.account)
                obj.put("targetAccount", r.targetAccount)
                obj.put("note", r.note)
                obj.put("dateString", r.dateString)
                obj.put("timestamp", r.timestamp)
                obj.put("createdAt", r.createdAt)
                obj.put("updatedAt", r.updatedAt)
                obj.put("isBackfill", r.isBackfill)
                obj.put("isAaMode", r.isAaMode)
                obj.put("aaTotalPaidCents", r.aaTotalPaidCents)
                obj.put("aaReceivedCents", r.aaReceivedCents)
                array.put(obj)
            }
            return array
        }

        fun accountsToJsonArray(accounts: List<AccountingAccountEntity>): JSONArray {
            val array = JSONArray()
            for (a in accounts) {
                val obj = JSONObject()
                obj.put("name", a.name)
                obj.put("emoji", a.emoji)
                obj.put("initialBalanceCents", a.initialBalanceCents)
                obj.put("sortOrder", a.sortOrder)
                obj.put("createdAt", a.createdAt)
                obj.put("updatedAt", a.updatedAt)
                array.put(obj)
            }
            return array
        }

        fun categoriesToJsonArray(categories: List<AccountingCategoryEntity>): JSONArray {
            val array = JSONArray()
            for (c in categories) {
                val obj = JSONObject()
                obj.put("name", c.name)
                obj.put("emoji", c.emoji)
                obj.put("type", c.type)
                obj.put("isCustom", c.isCustom)
                obj.put("sortOrder", c.sortOrder)
                array.put(obj)
            }
            return array
        }

        fun budgetsToJsonArray(budgets: List<AccountingBudgetEntity>): JSONArray {
            val array = JSONArray()
            for (b in budgets) {
                val obj = JSONObject()
                obj.put("category", b.category)
                obj.put("monthlyLimitCents", b.monthlyLimitCents)
                obj.put("updatedAt", b.updatedAt)
                array.put(obj)
            }
            return array
        }

        fun parseAccountingJsonArray(array: JSONArray): List<AccountingRecord> {
            val list = mutableListOf<AccountingRecord>()
            val now = System.currentTimeMillis()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val typeStr = obj.optString("type", AccountingType.EXPENSE.name)
                val normalizedType = when (typeStr) {
                    AccountingType.INCOME.name -> AccountingType.INCOME.name
                    AccountingType.TRANSFER.name -> AccountingType.TRANSFER.name
                    else -> AccountingType.EXPENSE.name
                }
                val cents = obj.optLong("amountCents", 0L)
                val isAaMode = obj.optBoolean("isAaMode", false)
                val aaPaid = obj.optLong("aaTotalPaidCents", 0L)
                val aaReceived = obj.optLong("aaReceivedCents", 0L)
                if (cents < 0L || (cents == 0L && !(isAaMode && aaPaid > 0L))) continue
                list.add(
                    AccountingRecord(
                        id = 0,
                        type = normalizedType,
                        amountCents = cents,
                        category = obj.optString(
                            "category",
                            when (normalizedType) {
                                AccountingType.INCOME.name -> "其他"
                                AccountingType.TRANSFER.name -> "账户转账"
                                else -> "餐饮"
                            }
                        ),
                        account = obj.optString("account", "微信"),
                        targetAccount = obj.optString("targetAccount", ""),
                        note = obj.optString("note", ""),
                        dateString = obj.optString("dateString", FileHelper.getTodayDateString()),
                        timestamp = obj.optLong("timestamp", now),
                        createdAt = obj.optLong("createdAt", now),
                        updatedAt = obj.optLong("updatedAt", now),
                        isBackfill = obj.optBoolean("isBackfill", false),
                        isAaMode = isAaMode,
                        aaTotalPaidCents = aaPaid,
                        aaReceivedCents = aaReceived
                    )
                )
            }
            return list
        }

        fun parseAccountsJsonArray(array: JSONArray): List<AccountingAccountEntity> {
            val list = mutableListOf<AccountingAccountEntity>()
            val now = System.currentTimeMillis()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim()
                if (name.isEmpty()) continue
                list.add(
                    AccountingAccountEntity(
                        id = 0,
                        name = name,
                        emoji = obj.optString("emoji", AccountingCategories.defaultAccountEmoji(name)),
                        initialBalanceCents = obj.optLong("initialBalanceCents", 0L),
                        sortOrder = obj.optInt("sortOrder", i),
                        createdAt = obj.optLong("createdAt", now),
                        updatedAt = obj.optLong("updatedAt", now)
                    )
                )
            }
            return list
        }

        fun parseCategoriesJsonArray(array: JSONArray): List<AccountingCategoryEntity> {
            val list = mutableListOf<AccountingCategoryEntity>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim()
                if (name.isEmpty()) continue
                val typeStr = obj.optString("type", AccountingType.EXPENSE.name)
                val normalized = if (typeStr == AccountingType.INCOME.name) AccountingType.INCOME.name else AccountingType.EXPENSE.name
                list.add(
                    AccountingCategoryEntity(
                        id = 0,
                        name = name,
                        emoji = obj.optString("emoji", if (normalized == AccountingType.INCOME.name) "💰" else "🧾"),
                        type = normalized,
                        isCustom = obj.optBoolean("isCustom", true),
                        sortOrder = obj.optInt("sortOrder", i)
                    )
                )
            }
            return list
        }

        fun parseBudgetsJsonArray(array: JSONArray): List<AccountingBudgetEntity> {
            val list = mutableListOf<AccountingBudgetEntity>()
            val now = System.currentTimeMillis()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val category = obj.optString("category", "").trim()
                val limit = obj.optLong("monthlyLimitCents", 0L)
                if (category.isEmpty() || limit <= 0L) continue
                list.add(
                    AccountingBudgetEntity(
                        id = 0,
                        category = category,
                        monthlyLimitCents = limit,
                        updatedAt = obj.optLong("updatedAt", now)
                    )
                )
            }
            return list
        }
    }
}
