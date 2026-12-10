package com.example.data.model

data class SyncDataPayload(
    val app: String = "DailyFlow",
    val schemaVersion: Int = 8,
    val exportTimestamp: Long = System.currentTimeMillis(),
    val tasks: List<TaskItem> = emptyList(),
    val taskPlans: List<TaskPlanEntity> = emptyList(),
    val diaries: List<DiaryEntry> = emptyList(),
    val growthLogs: List<GrowthLog> = emptyList(),
    val accountingRecords: List<AccountingRecord> = emptyList(),
    val accountingAccounts: List<AccountingAccountEntity> = emptyList(),
    val accountingCategories: List<AccountingCategoryEntity> = emptyList(),
    val accountingBudgets: List<AccountingBudgetEntity> = emptyList(),
    val moduleRecords: List<ModuleRecordEntity> = emptyList(),
    val customTags: List<String> = emptyList()
)
