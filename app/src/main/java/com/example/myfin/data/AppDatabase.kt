package com.example.myfin.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.Calendar

@Database(
    entities = [
        TransactionEntity::class,
        AccountEntity::class,
        CategoryEntity::class,
        SubcategoryEntity::class,
        FixedBillEntity::class,
        BudgetPlanEntity::class,
        UserProfile::class,
        NoteEntity::class,
        InvestmentEntity::class,
        GoalEntity::class,
        DebtEntity::class,
        CorporateClaimEntity::class
    ],
    version = 9,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun budgetDao(): BudgetDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        @Volatile
        private var isSessionSeedVerified: Boolean = false

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN minBalance REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE accounts ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE accounts ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE transactions ADD COLUMN transferSubtype TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN vaultMode TEXT NOT NULL DEFAULT '3-VAULT'")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_accounts_isArchived ON accounts(isArchived)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_accounts_sortOrder ON accounts(sortOrder)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_linkedFixedBillId ON transactions(linkedFixedBillId)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE categories ADD COLUMN isLegacy INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE categories ADD COLUMN isNew INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE subcategories ADD COLUMN isLegacy INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE subcategories ADD COLUMN isNew INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE user_profile ADD COLUMN fortressSweepThreshold REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN fortressEmergencyMonths INTEGER NOT NULL DEFAULT 6")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN fortressManualTarget REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN taxonomyGraceMonth INTEGER NOT NULL DEFAULT -1")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN taxonomyGraceYear INTEGER NOT NULL DEFAULT -1")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN isTaxonomyBannerDismissed INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profile ADD COLUMN initialReimbursementClaim REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN initialCompanyAdvance REAL NOT NULL DEFAULT 0.0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_fixed_bills_isPaid ON fixed_bills(isPaid)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `notes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `content` TEXT NOT NULL DEFAULT '',
                        `tag` TEXT NOT NULL DEFAULT 'General',
                        `isPinned` INTEGER NOT NULL DEFAULT 0,
                        `isChecklist` INTEGER NOT NULL DEFAULT 0,
                        `checklistJson` TEXT NOT NULL DEFAULT '[]',
                        `updatedAt` INTEGER NOT NULL
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_isPinned` ON `notes` (`isPinned`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_updatedAt` ON `notes` (`updatedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_tag` ON `notes` (`tag`)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transactions_accountName_type_category` ON `transactions` (`accountName`, `type`, `category`)"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Corporate Claim Settlement Tracking
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `isSettled` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_isSettled` ON `transactions` (`isSettled`)")

                // 2. Scheduled Local Auto-Backup Metadata
                db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `autoBackupEnabled` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `autoBackupTreeUri` TEXT")
                db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `lastAutoBackupAt` INTEGER NOT NULL DEFAULT 0")

                // 3. Offline Investments Ledger (Old + New Holdings)
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `investments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `assetClass` TEXT NOT NULL DEFAULT 'Mutual Fund',
                        `openingInvestedAmount` REAL NOT NULL DEFAULT 0.0,
                        `currentValuation` REAL NOT NULL DEFAULT 0.0,
                        `linkedSubcategory` TEXT,
                        `institution` TEXT NOT NULL DEFAULT '',
                        `notes` TEXT NOT NULL DEFAULT '',
                        `isArchived` INTEGER NOT NULL DEFAULT 0,
                        `updatedAt` INTEGER NOT NULL
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_investments_assetClass` ON `investments` (`assetClass`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_investments_linkedSubcategory` ON `investments` (`linkedSubcategory`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_investments_isArchived` ON `investments` (`isArchived`)")

                // 4. Financial Goals Engine
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `goals` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `targetAmount` REAL NOT NULL,
                        `initialSavedAmount` REAL NOT NULL DEFAULT 0.0,
                        `targetDateMillis` INTEGER NOT NULL,
                        `linkedAccountName` TEXT,
                        `linkedInvestmentId` INTEGER,
                        `iconName` TEXT NOT NULL DEFAULT 'Flag',
                        `isCompleted` INTEGER NOT NULL DEFAULT 0,
                        `createdAt` INTEGER NOT NULL
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_goals_isCompleted` ON `goals` (`isCompleted`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_goals_targetDateMillis` ON `goals` (`targetDateMillis`)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `initialFriendLoansReceivable` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `debts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `lenderOrCard` TEXT NOT NULL DEFAULT '',
                        `debtType` TEXT NOT NULL DEFAULT 'EMI',
                        `totalPrincipal` REAL NOT NULL DEFAULT 0.0,
                        `manualPaidOffset` REAL NOT NULL DEFAULT 0.0,
                        `monthlyEmi` REAL NOT NULL DEFAULT 0.0,
                        `linkedSubcategory` TEXT,
                        `notes` TEXT NOT NULL DEFAULT '',
                        `isArchived` INTEGER NOT NULL DEFAULT 0,
                        `updatedAt` INTEGER NOT NULL
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debts_debtType` ON `debts` (`debtType`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debts_linkedSubcategory` ON `debts` (`linkedSubcategory`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debts_isArchived` ON `debts` (`isArchived`)")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `claimId` INTEGER")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `receiptUri` TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_claimId` ON `transactions` (`claimId`)")

                db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `payCycleType` TEXT NOT NULL DEFAULT 'MONTHLY'")
                db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `variableIncomeBaseline` REAL NOT NULL DEFAULT 0.0")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `corporate_claims` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `tripCode` TEXT NOT NULL DEFAULT '',
                        `status` TEXT NOT NULL DEFAULT 'PENDING',
                        `submittedAt` INTEGER,
                        `reimbursedAt` INTEGER,
                        `notes` TEXT NOT NULL DEFAULT '',
                        `createdAt` INTEGER NOT NULL
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_corporate_claims_status` ON `corporate_claims` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_corporate_claims_createdAt` ON `corporate_claims` (`createdAt`)")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "myfin_vault.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9
                    )
                    .addCallback(object : RoomDatabase.Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            seedMasterTaxonomy(db, forceSeed = true)
                        }

                        override fun onOpen(db: SupportSQLiteDatabase) {
                            super.onOpen(db)
                            try {
                                db.setForeignKeyConstraintsEnabled(true)
                            } catch (_: Exception) {
                                db.execSQL("PRAGMA foreign_keys = ON;")
                            }
                            if (!isSessionSeedVerified) {
                                seedMasterTaxonomy(db, forceSeed = false)
                                isSessionSeedVerified = true
                            }
                        }

                        private fun seedMasterTaxonomy(db: SupportSQLiteDatabase, forceSeed: Boolean) {
                            db.beginTransaction()
                            try {
                                var needsInitialTaxonomySeed = forceSeed
                                if (!needsInitialTaxonomySeed) {
                                    // Check if taxonomy grace period was already initialized or if categories table is empty
                                    db.query("SELECT taxonomyGraceMonth FROM user_profile WHERE id = 1 LIMIT 1").use { cursor ->
                                        needsInitialTaxonomySeed = if (cursor.moveToFirst()) {
                                            cursor.getInt(0) == -1
                                        } else {
                                            true
                                        }
                                    }
                                    if (!needsInitialTaxonomySeed) {
                                        db.query("SELECT COUNT(*) FROM categories").use { cursor ->
                                            if (cursor.moveToFirst() && cursor.getInt(0) == 0) {
                                                needsInitialTaxonomySeed = true
                                            }
                                        }
                                    }
                                }

                                if (needsInitialTaxonomySeed) {
                                    db.execSQL("""
                                        UPDATE categories 
                                        SET isLegacy = 1 
                                        WHERE (name = 'Work & Professional' AND type = 'EXPENSE')
                                           OR (name = 'Reimbursements & Corporate Inflow' AND type = 'INCOME')
                                    """)
                                    db.execSQL("""
                                        UPDATE subcategories 
                                        SET isLegacy = 1 
                                        WHERE (parentCategory = 'Work & Professional' AND type = 'EXPENSE')
                                           OR (parentCategory = 'Reimbursements & Corporate Inflow' AND type = 'INCOME')
                                    """)

                                    CategoryEntity.defaultCategories.forEach { category ->
                                        val cv = ContentValues().apply {
                                            put("name", category.name)
                                            put("type", category.type.name)
                                            put("isLegacy", 0)
                                            put("isNew", if (category.isNew) 1 else 0)
                                        }
                                        db.insert("categories", SQLiteDatabase.CONFLICT_IGNORE, cv)
                                    }

                                    SubcategoryEntity.defaultSubcategories.forEach { subcategory ->
                                        val cv = ContentValues().apply {
                                            put("parentCategory", subcategory.parentCategory)
                                            put("name", subcategory.name)
                                            put("type", subcategory.type.name)
                                            put("isLegacy", 0)
                                            put("isNew", if (subcategory.isNew) 1 else 0)
                                        }
                                        db.insert("subcategories", SQLiteDatabase.CONFLICT_IGNORE, cv)
                                    }
                                }

                                val cal = Calendar.getInstance()
                                val curMonth = cal.get(Calendar.MONTH) + 1
                                val curYear = cal.get(Calendar.YEAR)

                                db.execSQL("""
                                    INSERT OR IGNORE INTO user_profile (
                                        id, displayName, email, dateOfBirth, baseMonthlyIncome, currencySymbol,
                                        isOnboardingCompleted, isBiometricEnabled, isScreenCaptureAllowed,
                                        isAutoPayReminderEnabled, isOverrunWarningEnabled, reminderEnabled,
                                        reminderHour, reminderMinute, vaultMode, fortressSweepThreshold,
                                        fortressEmergencyMonths, fortressManualTarget, taxonomyGraceMonth,
                                        taxonomyGraceYear, isTaxonomyBannerDismissed, initialReimbursementClaim,
                                        initialCompanyAdvance, initialFriendLoansReceivable, autoBackupEnabled, autoBackupTreeUri, lastAutoBackupAt,
                                        payCycleType, variableIncomeBaseline
                                    ) VALUES (
                                        1, 'Admin Vault', '', '', 0.0, '₹',
                                        0, 0, 0,
                                        1, 1, 0,
                                        20, 30, '3-VAULT', 0.0,
                                        6, 0.0, $curMonth,
                                        $curYear, 0, 0.0,
                                        0.0, 0.0, 0, NULL, 0,
                                        'MONTHLY', 0.0
                                    )
                                """)

                                db.execSQL("""
                                    UPDATE user_profile 
                                    SET taxonomyGraceMonth = $curMonth, 
                                        taxonomyGraceYear = $curYear 
                                    WHERE taxonomyGraceMonth = -1
                                """)

                                db.setTransactionSuccessful()
                            } finally {
                                db.endTransaction()
                            }
                        }
                    })
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
