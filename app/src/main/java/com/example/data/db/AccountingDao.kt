package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.AccountingAccountEntity
import com.example.data.model.AccountingBudgetEntity
import com.example.data.model.AccountingCategoryEntity
import com.example.data.model.AccountingRecord
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountingDao {
    // Records
    @Query("SELECT * FROM accounting_records ORDER BY dateString DESC, timestamp DESC, id DESC")
    fun getAllRecords(): Flow<List<AccountingRecord>>

    @Query("SELECT * FROM accounting_records WHERE dateString LIKE :yearMonthPrefix || '%' ORDER BY dateString DESC, timestamp DESC")
    fun getRecordsForMonth(yearMonthPrefix: String): Flow<List<AccountingRecord>>

    @Query("SELECT * FROM accounting_records WHERE dateString = :dateString ORDER BY timestamp DESC")
    fun getRecordsForDate(dateString: String): Flow<List<AccountingRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: AccountingRecord): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<AccountingRecord>)

    @Update
    suspend fun update(record: AccountingRecord)

    @Delete
    suspend fun delete(record: AccountingRecord)

    @Query("SELECT * FROM accounting_records ORDER BY dateString DESC, timestamp DESC, id DESC")
    suspend fun getAllSnapshot(): List<AccountingRecord>

    @Query("SELECT COUNT(*) FROM accounting_records")
    suspend fun getCount(): Int

    @Query("DELETE FROM accounting_records")
    suspend fun clearAll()

    @Query("UPDATE accounting_records SET account = :newName WHERE account = :oldName")
    suspend fun renameAccountInRecords(oldName: String, newName: String)

    @Query("UPDATE accounting_records SET targetAccount = :newName WHERE targetAccount = :oldName")
    suspend fun renameTargetAccountInRecords(oldName: String, newName: String)

    // Asset Accounts
    @Query("SELECT * FROM accounting_accounts ORDER BY sortOrder ASC, id ASC")
    fun getAllAccounts(): Flow<List<AccountingAccountEntity>>

    @Query("SELECT * FROM accounting_accounts ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllAccountsSnapshot(): List<AccountingAccountEntity>

    @Query("SELECT * FROM accounting_accounts WHERE name = :name LIMIT 1")
    suspend fun getAccountByName(name: String): AccountingAccountEntity?

    @Query("SELECT * FROM accounting_accounts WHERE id = :id LIMIT 1")
    suspend fun getAccountById(id: Long): AccountingAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccount(account: AccountingAccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAccountsIgnore(accounts: List<AccountingAccountEntity>)

    @Update
    suspend fun updateAccount(account: AccountingAccountEntity)

    @Query("DELETE FROM accounting_accounts WHERE id = :id")
    suspend fun deleteAccountById(id: Long)

    @Query("DELETE FROM accounting_accounts")
    suspend fun clearAllAccounts()

    // Custom Categories
    @Query("SELECT * FROM accounting_categories ORDER BY sortOrder ASC, id ASC")
    fun getAllCategories(): Flow<List<AccountingCategoryEntity>>

    @Query("SELECT * FROM accounting_categories ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllCategoriesSnapshot(): List<AccountingCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategory(category: AccountingCategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllCategories(categories: List<AccountingCategoryEntity>)

    @Query("DELETE FROM accounting_categories WHERE id = :id")
    suspend fun deleteCategoryById(id: Long)

    @Query("DELETE FROM accounting_categories")
    suspend fun clearAllCategories()

    // Category Monthly Budgets
    @Query("SELECT * FROM accounting_budgets ORDER BY id ASC")
    fun getAllBudgets(): Flow<List<AccountingBudgetEntity>>

    @Query("SELECT * FROM accounting_budgets ORDER BY id ASC")
    suspend fun getAllBudgetsSnapshot(): List<AccountingBudgetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudget(budget: AccountingBudgetEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllBudgets(budgets: List<AccountingBudgetEntity>)

    @Query("DELETE FROM accounting_budgets WHERE category = :category")
    suspend fun deleteBudgetByCategory(category: String)

    @Query("DELETE FROM accounting_budgets")
    suspend fun clearAllBudgets()
}
