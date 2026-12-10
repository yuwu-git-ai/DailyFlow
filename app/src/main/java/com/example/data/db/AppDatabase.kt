package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.AccountingAccountEntity
import com.example.data.model.AccountingBudgetEntity
import com.example.data.model.AccountingCategoryEntity
import com.example.data.model.AccountingRecord
import com.example.data.model.DiaryEntry
import com.example.data.model.GrowthLog
import com.example.data.model.ModuleRecordEntity
import com.example.data.model.TaskItem
import com.example.data.model.TaskPlanEntity

@Database(
    entities = [
        TaskItem::class,
        TaskPlanEntity::class,
        DiaryEntry::class,
        GrowthLog::class,
        AccountingRecord::class,
        ModuleRecordEntity::class,
        AccountingAccountEntity::class,
        AccountingCategoryEntity::class,
        AccountingBudgetEntity::class
    ],
    version = 10,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun diaryDao(): DiaryDao
    abstract fun growthDao(): GrowthDao
    abstract fun accountingDao(): AccountingDao
    abstract fun moduleRecordDao(): ModuleRecordDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_TO_V5: (SupportSQLiteDatabase) -> Unit = { db ->
            // 1. Ensure growth_logs exists with exact Room schema
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `growth_logs` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `dateString` TEXT NOT NULL,
                    `statusType` TEXT NOT NULL,
                    `effortScore` INTEGER NOT NULL,
                    `studyRecord` TEXT NOT NULL,
                    `outputRecord` TEXT NOT NULL,
                    `exerciseRecord` TEXT NOT NULL,
                    `winsAndNotes` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )

            var hasUpdatedAt = false
            db.query("PRAGMA table_info(`growth_logs`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0 && cursor.getString(nameIdx) == "updatedAt") {
                        hasUpdatedAt = true
                        break
                    }
                }
            }
            if (!hasUpdatedAt) {
                db.execSQL(
                    "ALTER TABLE `growth_logs` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0"
                )
            }

            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_growth_logs_dateString` ON `growth_logs` (`dateString`)"
            )

            // 2. Create accounting_records table if upgrading from v1-v4
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `accounting_records` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `type` TEXT NOT NULL,
                    `amountCents` INTEGER NOT NULL,
                    `category` TEXT NOT NULL,
                    `account` TEXT NOT NULL,
                    `targetAccount` TEXT NOT NULL DEFAULT '',
                    `note` TEXT NOT NULL,
                    `dateString` TEXT NOT NULL,
                    `timestamp` INTEGER NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )

            // 3. Create generic module_records table for extensible future modules
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `module_records` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `moduleId` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `numericValue` REAL NOT NULL,
                    `textPayloadJson` TEXT NOT NULL,
                    `recordDate` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_module_records_moduleId_recordDate` ON `module_records` (`moduleId`, `recordDate`)"
            )

            // 4. Drop removed legacy feature tables cleanly
            db.execSQL("DROP TABLE IF EXISTS `courses`")
            db.execSQL("DROP TABLE IF EXISTS `automation_rules`")
        }

        private val MIGRATION_TO_V6: (SupportSQLiteDatabase) -> Unit = { db ->
            var hasTargetAccount = false
            db.query("PRAGMA table_info(`accounting_records`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0 && cursor.getString(nameIdx) == "targetAccount") {
                        hasTargetAccount = true
                        break
                    }
                }
            }
            if (!hasTargetAccount) {
                db.execSQL(
                    "ALTER TABLE `accounting_records` ADD COLUMN `targetAccount` TEXT NOT NULL DEFAULT ''"
                )
            }

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `accounting_accounts` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `emoji` TEXT NOT NULL,
                    `initialBalanceCents` INTEGER NOT NULL,
                    `sortOrder` INTEGER NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_accounting_accounts_name` ON `accounting_accounts` (`name`)"
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `accounting_categories` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `emoji` TEXT NOT NULL,
                    `type` TEXT NOT NULL,
                    `isCustom` INTEGER NOT NULL,
                    `sortOrder` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_accounting_categories_type_name` ON `accounting_categories` (`type`, `name`)"
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `accounting_budgets` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `category` TEXT NOT NULL,
                    `monthlyLimitCents` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_accounting_budgets_category` ON `accounting_budgets` (`category`)"
            )
        }

        private val MIGRATION_TO_V7: (SupportSQLiteDatabase) -> Unit = { db ->
            // 1. Rebuild tasks table without imageUris and with showOnLockScreen
            var tasksHasShowOnLockScreen = false
            var tasksHasImageUris = false
            db.query("PRAGMA table_info(`tasks`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0) {
                        when (cursor.getString(nameIdx)) {
                            "showOnLockScreen" -> tasksHasShowOnLockScreen = true
                            "imageUris" -> tasksHasImageUris = true
                        }
                    }
                }
            }
            if (tasksHasImageUris || !tasksHasShowOnLockScreen) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tasks_v7` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `dueDate` INTEGER,
                        `isCompleted` INTEGER NOT NULL,
                        `completedAt` INTEGER,
                        `hasReminder` INTEGER NOT NULL,
                        `reminderTime` INTEGER,
                        `priority` TEXT NOT NULL,
                        `categoryTag` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `isArchived` INTEGER NOT NULL,
                        `showOnLockScreen` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                val lockColExpr = if (tasksHasShowOnLockScreen) "`showOnLockScreen`" else "0"
                db.execSQL(
                    """
                    INSERT INTO `tasks_v7` (
                        `id`, `title`, `description`, `dueDate`, `isCompleted`, `completedAt`,
                        `hasReminder`, `reminderTime`, `priority`, `categoryTag`, `createdAt`,
                        `isArchived`, `showOnLockScreen`
                    )
                    SELECT
                        `id`, `title`, `description`, `dueDate`, `isCompleted`, `completedAt`,
                        `hasReminder`, `reminderTime`, `priority`, `categoryTag`, `createdAt`,
                        `isArchived`, $lockColExpr
                    FROM `tasks`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `tasks`")
                db.execSQL("ALTER TABLE `tasks_v7` RENAME TO `tasks`")
            }

            // 2. Rebuild diaries table without imageUris
            var diariesHasImageUris = false
            db.query("PRAGMA table_info(`diaries`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0 && cursor.getString(nameIdx) == "imageUris") {
                        diariesHasImageUris = true
                        break
                    }
                }
            }
            if (diariesHasImageUris) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `diaries_v7` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `dateString` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `mood` TEXT NOT NULL,
                        `weather` TEXT NOT NULL,
                        `tags` TEXT NOT NULL,
                        `isEncrypted` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `diaries_v7` (
                        `id`, `dateString`, `title`, `content`, `mood`, `weather`,
                        `tags`, `isEncrypted`, `createdAt`, `updatedAt`
                    )
                    SELECT
                        `id`, `dateString`, `title`, `content`, `mood`, `weather`,
                        `tags`, `isEncrypted`, `createdAt`, `updatedAt`
                    FROM `diaries`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `diaries`")
                db.execSQL("ALTER TABLE `diaries_v7` RENAME TO `diaries`")
            }

            // 3. Add isBackfill column to accounting_records
            var hasIsBackfill = false
            db.query("PRAGMA table_info(`accounting_records`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0 && cursor.getString(nameIdx) == "isBackfill") {
                        hasIsBackfill = true
                        break
                    }
                }
            }
            if (!hasIsBackfill) {
                db.execSQL(
                    "ALTER TABLE `accounting_records` ADD COLUMN `isBackfill` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        private val MIGRATION_TO_V8: (SupportSQLiteDatabase) -> Unit = { db ->
            val taskCols = mutableSetOf<String>()
            db.query("PRAGMA table_info(`tasks`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0) taskCols.add(cursor.getString(nameIdx))
                }
            }
            if (!taskCols.contains("isWeeklyTask")) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `isWeeklyTask` INTEGER NOT NULL DEFAULT 0")
            }
            if (!taskCols.contains("cycleNumber")) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `cycleNumber` INTEGER NOT NULL DEFAULT 1")
            }

            val accCols = mutableSetOf<String>()
            db.query("PRAGMA table_info(`accounting_records`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0) accCols.add(cursor.getString(nameIdx))
                }
            }
            if (!accCols.contains("isAaMode")) {
                db.execSQL("ALTER TABLE `accounting_records` ADD COLUMN `isAaMode` INTEGER NOT NULL DEFAULT 0")
            }
            if (!accCols.contains("aaTotalPaidCents")) {
                db.execSQL("ALTER TABLE `accounting_records` ADD COLUMN `aaTotalPaidCents` INTEGER NOT NULL DEFAULT 0")
            }
            if (!accCols.contains("aaReceivedCents")) {
                db.execSQL("ALTER TABLE `accounting_records` ADD COLUMN `aaReceivedCents` INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_TO_V9: (SupportSQLiteDatabase) -> Unit = { db ->
            val taskCols = mutableSetOf<String>()
            db.query("PRAGMA table_info(`tasks`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0) taskCols.add(cursor.getString(nameIdx))
                }
            }
            if (!taskCols.contains("subtasksJson")) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `subtasksJson` TEXT NOT NULL DEFAULT '[]'")
            }
        }

        private val MIGRATION_TO_V10: (SupportSQLiteDatabase) -> Unit = { db ->
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `task_plans` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `description` TEXT NOT NULL,
                    `emoji` TEXT NOT NULL,
                    `categoryTag` TEXT NOT NULL,
                    `isArchived` INTEGER NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )

            val taskCols = mutableSetOf<String>()
            db.query("PRAGMA table_info(`tasks`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0) taskCols.add(cursor.getString(nameIdx))
                }
            }
            if (!taskCols.contains("planId")) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `planId` INTEGER NOT NULL DEFAULT 0")
            }
            if (!taskCols.contains("repeatType")) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `repeatType` TEXT NOT NULL DEFAULT 'NONE'")
            }
            if (!taskCols.contains("streakCount")) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `streakCount` INTEGER NOT NULL DEFAULT 0")
            }
            if (!taskCols.contains("lastCompletedCycleKey")) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `lastCompletedCycleKey` TEXT NOT NULL DEFAULT ''")
            }
            if (!taskCols.contains("repeatReminderEnabled")) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `repeatReminderEnabled` INTEGER NOT NULL DEFAULT 0")
            }
            if (!taskCols.contains("repeatReminderDayOfWeek")) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `repeatReminderDayOfWeek` INTEGER NOT NULL DEFAULT 5")
            }
            if (!taskCols.contains("repeatReminderHour")) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `repeatReminderHour` INTEGER NOT NULL DEFAULT 20")
            }
            if (!taskCols.contains("repeatReminderMinute")) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `repeatReminderMinute` INTEGER NOT NULL DEFAULT 0")
            }
            if (!taskCols.contains("autoPinOnDue")) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `autoPinOnDue` INTEGER NOT NULL DEFAULT 0")
            }

            // Preserve existing weekly recurring tasks in repeatType
            db.execSQL("UPDATE `tasks` SET `repeatType` = 'WEEKLY' WHERE `isWeeklyTask` = 1 AND `repeatType` = 'NONE'")
        }

        val MIGRATION_1_10 = object : Migration(1, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_TO_V5(db)
                MIGRATION_TO_V6(db)
                MIGRATION_TO_V7(db)
                MIGRATION_TO_V8(db)
                MIGRATION_TO_V9(db)
                MIGRATION_TO_V10(db)
            }
        }
        val MIGRATION_2_10 = object : Migration(2, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_TO_V5(db)
                MIGRATION_TO_V6(db)
                MIGRATION_TO_V7(db)
                MIGRATION_TO_V8(db)
                MIGRATION_TO_V9(db)
                MIGRATION_TO_V10(db)
            }
        }
        val MIGRATION_3_10 = object : Migration(3, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_TO_V5(db)
                MIGRATION_TO_V6(db)
                MIGRATION_TO_V7(db)
                MIGRATION_TO_V8(db)
                MIGRATION_TO_V9(db)
                MIGRATION_TO_V10(db)
            }
        }
        val MIGRATION_4_10 = object : Migration(4, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_TO_V5(db)
                MIGRATION_TO_V6(db)
                MIGRATION_TO_V7(db)
                MIGRATION_TO_V8(db)
                MIGRATION_TO_V9(db)
                MIGRATION_TO_V10(db)
            }
        }
        val MIGRATION_5_10 = object : Migration(5, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_TO_V6(db)
                MIGRATION_TO_V7(db)
                MIGRATION_TO_V8(db)
                MIGRATION_TO_V9(db)
                MIGRATION_TO_V10(db)
            }
        }
        val MIGRATION_6_10 = object : Migration(6, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_TO_V7(db)
                MIGRATION_TO_V8(db)
                MIGRATION_TO_V9(db)
                MIGRATION_TO_V10(db)
            }
        }
        val MIGRATION_7_10 = object : Migration(7, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_TO_V8(db)
                MIGRATION_TO_V9(db)
                MIGRATION_TO_V10(db)
            }
        }
        val MIGRATION_8_10 = object : Migration(8, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_TO_V9(db)
                MIGRATION_TO_V10(db)
            }
        }
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) = MIGRATION_TO_V10(db)
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "daily_flow.db"
                )
                    .addMigrations(
                        MIGRATION_1_10,
                        MIGRATION_2_10,
                        MIGRATION_3_10,
                        MIGRATION_4_10,
                        MIGRATION_5_10,
                        MIGRATION_6_10,
                        MIGRATION_7_10,
                        MIGRATION_8_10,
                        MIGRATION_9_10
                    )
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
