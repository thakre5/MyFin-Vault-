package com.example.myfin.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.util.Calendar
import java.util.Locale

// Lightweight POJO projection for category spending aggregations across trailing lookback windows
data class CategorySpendingRollup(
    val category: String,
    val type: TransactionType,
    val totalAmount: Double
)

// Smart Merchant & Subcategory Auto-Fill projection
data class MerchantSuggestion(
    val title: String,
    val category: String,
    val subcategory: String,
    val accountName: String,
    val type: TransactionType,
    val usageCount: Int
)

// Subcategory rollup for auto-syncing new ASSET transactions into InvestmentEntity holdings
data class SubcategoryAssetTotal(
    val subcategory: String,
    val totalAmount: Double
)

fun fixedBillRolloverSignature(bill: FixedBillEntity): String {
    val cleanCat = bill.category.trim().lowercase(Locale.ROOT)
    val cleanSubcat = bill.subcategory.trim().lowercase(Locale.ROOT)
    val cleanTitle = bill.title.trim().lowercase(Locale.ROOT)
    val cleanAcc = bill.accountName.trim().lowercase(Locale.ROOT)
    val cleanToAcc = bill.toAccountName?.trim()?.lowercase(Locale.ROOT) ?: ""
    val cleanType = bill.type.name

    return if (cleanTitle.isNotBlank() && cleanTitle != cleanSubcat) {
        "${cleanCat}_${cleanSubcat}_${cleanTitle}_${cleanAcc}_${cleanToAcc}_${cleanType}"
    } else {
        val due = bill.dueDay ?: -1
        "${cleanCat}_${cleanSubcat}_${due}_${cleanAcc}_${cleanToAcc}_${cleanType}"
    }
}

@Dao
interface BudgetDao {

    // ========================================================================
    // 1. User Profile & Settings
    // ========================================================================
    @Query("SELECT * FROM user_profile WHERE id = 1")
    fun getUserProfile(): Flow<UserProfile?>

    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    suspend fun getUserProfileDirect(): UserProfile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveUserProfile(profile: UserProfile)

    @Query("UPDATE user_profile SET isTaxonomyBannerDismissed = 1 WHERE id = 1")
    suspend fun dismissTaxonomyBanner()

    @Query("UPDATE user_profile SET autoBackupEnabled = :enabled, autoBackupTreeUri = :treeUri WHERE id = 1")
    suspend fun updateAutoBackupConfig(enabled: Boolean, treeUri: String?)

    @Query("UPDATE user_profile SET lastAutoBackupAt = :timestamp WHERE id = 1")
    suspend fun updateLastAutoBackupTimestamp(timestamp: Long)

    @Query("DELETE FROM user_profile")
    suspend fun clearUserProfile()

    // ========================================================================
    // 2. Liquid Vault Accounts
    // ========================================================================
    @Query("SELECT * FROM accounts ORDER BY isArchived ASC, sortOrder ASC, accountName ASC")
    fun getAllAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY isArchived ASC, sortOrder ASC, accountName ASC")
    suspend fun getAllAccountsDirect(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE accountName = :name COLLATE NOCASE LIMIT 1")
    suspend fun getAccountByName(name: String): AccountEntity?

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun getAccountCount(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAccountIgnore(account: AccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccount(account: AccountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccounts(accounts: List<AccountEntity>)

    @Delete
    suspend fun deleteAccount(account: AccountEntity)

    @Query("DELETE FROM accounts WHERE accountName = :name COLLATE NOCASE")
    suspend fun deleteAccountByName(name: String)

    @Query("UPDATE accounts SET isArchived = 1 WHERE accountName = :name COLLATE NOCASE")
    suspend fun archiveAccount(name: String)

    @Query("UPDATE accounts SET isArchived = 0 WHERE accountName = :name COLLATE NOCASE")
    suspend fun unarchiveAccount(name: String)

    @Query("DELETE FROM accounts")
    suspend fun clearAllAccounts()

    @Query("SELECT COUNT(*) FROM transactions WHERE accountName = :accName COLLATE NOCASE OR toAccountName = :accName COLLATE NOCASE")
    suspend fun getTransactionCountForAccount(accName: String): Int

    @Query("SELECT COUNT(*) FROM fixed_bills WHERE accountName = :accName COLLATE NOCASE OR toAccountName = :accName COLLATE NOCASE")
    suspend fun getLinkedBillCountForAccount(accName: String): Int

    @Query("UPDATE goals SET linkedAccountName = NULL WHERE linkedAccountName = :accName COLLATE NOCASE")
    suspend fun clearLinkedAccountFromGoals(accName: String)

    @Query("UPDATE goals SET linkedInvestmentId = NULL WHERE linkedInvestmentId = :investmentId")
    suspend fun clearLinkedInvestmentFromGoals(investmentId: Long)

    @Query("""
        SELECT 
            accountName,
            startingBalance,
            accountType,
            minBalance,
            isArchived,
            sortOrder,
            (startingBalance + totalInflow - totalOutflow) AS currentBalance,
            totalInflow,
            totalOutflow
        FROM (
            SELECT 
                a.accountName, 
                a.startingBalance, 
                a.accountType,
                COALESCE(a.minBalance, 0.0) AS minBalance,
                COALESCE(a.isArchived, 0) AS isArchived,
                a.sortOrder,
                (COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE (t.type = 'INCOME' OR (t.type = 'CORPORATE' AND (t.category = 'Reimbursements & Claims' COLLATE NOCASE OR t.category = 'Reimbursements & Corporate Inflow' COLLATE NOCASE))) AND t.accountName = a.accountName COLLATE NOCASE), 0.0) + 
                 COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.type = 'TRANSFER' AND t.toAccountName = a.accountName COLLATE NOCASE), 0.0)
                ) AS totalInflow,
                (COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE (t.type = 'EXPENSE' OR (t.type = 'ASSET' AND NOT (LOWER(t.subcategory) LIKE '%npa%' OR LOWER(t.subcategory) LIKE '%bad debt%' OR LOWER(t.category) = 'npa')) OR (t.type = 'CORPORATE' AND t.category != 'Reimbursements & Claims' COLLATE NOCASE AND t.category != 'Reimbursements & Corporate Inflow' COLLATE NOCASE)) AND t.accountName = a.accountName COLLATE NOCASE), 0.0) + 
                 COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.type = 'TRANSFER' AND t.accountName = a.accountName COLLATE NOCASE), 0.0)
                ) AS totalOutflow
            FROM accounts a
        )
        ORDER BY isArchived ASC, sortOrder ASC, accountName ASC
    """)
    fun getAccountBalances(): Flow<List<AccountBalanceResult>>

    @Query("""
        SELECT 
            accountName,
            startingBalance,
            accountType,
            minBalance,
            isArchived,
            sortOrder,
            (startingBalance + totalInflow - totalOutflow) AS currentBalance,
            totalInflow,
            totalOutflow
        FROM (
            SELECT 
                a.accountName, 
                a.startingBalance, 
                a.accountType,
                COALESCE(a.minBalance, 0.0) AS minBalance,
                COALESCE(a.isArchived, 0) AS isArchived,
                a.sortOrder,
                (COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE (t.type = 'INCOME' OR (t.type = 'CORPORATE' AND (t.category = 'Reimbursements & Claims' COLLATE NOCASE OR t.category = 'Reimbursements & Corporate Inflow' COLLATE NOCASE))) AND t.accountName = a.accountName COLLATE NOCASE), 0.0) + 
                 COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.type = 'TRANSFER' AND t.toAccountName = a.accountName COLLATE NOCASE), 0.0)
                ) AS totalInflow,
                (COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE (t.type = 'EXPENSE' OR (t.type = 'ASSET' AND NOT (LOWER(t.subcategory) LIKE '%npa%' OR LOWER(t.subcategory) LIKE '%bad debt%' OR LOWER(t.category) = 'npa')) OR (t.type = 'CORPORATE' AND t.category != 'Reimbursements & Claims' COLLATE NOCASE AND t.category != 'Reimbursements & Corporate Inflow' COLLATE NOCASE)) AND t.accountName = a.accountName COLLATE NOCASE), 0.0) + 
                 COALESCE((SELECT SUM(t.amount) FROM transactions t WHERE t.type = 'TRANSFER' AND t.accountName = a.accountName COLLATE NOCASE), 0.0)
                ) AS totalOutflow
            FROM accounts a
            WHERE a.isArchived = 0
        )
        ORDER BY sortOrder ASC, accountName ASC
    """)
    fun getActiveAccountBalances(): Flow<List<AccountBalanceResult>>

    // ========================================================================
    // 3. Categories & Subcategories (With Grace-Period Filtering)
    // ========================================================================
    @Query("SELECT * FROM categories ORDER BY type ASC, name ASC")
    fun getAllCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY type ASC, name ASC")
    suspend fun getAllCategoriesDirect(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE name = :name COLLATE NOCASE AND type = :type LIMIT 1")
    suspend fun getCategoryByNameAndType(name: String, type: TransactionType): CategoryEntity?

    @Query("SELECT * FROM subcategories WHERE parentCategory = :parentCategory COLLATE NOCASE AND type = :type")
    suspend fun getSubcategoriesForParentDirect(parentCategory: String, type: TransactionType): List<SubcategoryEntity>

    // Uses IGNORE so re-inserting an existing category never triggers ON DELETE CASCADE on child subcategories
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoryIgnore(category: CategoryEntity): Long

    @Transaction
    suspend fun insertCategory(category: CategoryEntity) {
        val rowId = insertCategoryIgnore(category)
        if (rowId == -1L) {
            updateCategory(category)
        }
    }

    @Transaction
    suspend fun insertCategories(categories: List<CategoryEntity>) {
        categories.forEach { category ->
            insertCategory(category)
        }
    }

    @Update
    suspend fun updateCategory(category: CategoryEntity)

    @Delete
    suspend fun deleteCategory(category: CategoryEntity)

    @Query("DELETE FROM categories")
    suspend fun clearAllCategories()

    @Query("SELECT * FROM subcategories ORDER BY parentCategory ASC, name ASC")
    fun getAllSubcategories(): Flow<List<SubcategoryEntity>>

    @Query("SELECT * FROM subcategories ORDER BY parentCategory ASC, name ASC")
    suspend fun getAllSubcategoriesDirect(): List<SubcategoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSubcategoryIgnore(subcategory: SubcategoryEntity): Long

    @Transaction
    suspend fun insertSubcategory(subcategory: SubcategoryEntity) {
        val rowId = insertSubcategoryIgnore(subcategory)
        if (rowId == -1L) {
            updateSubcategory(subcategory)
        }
    }

    @Transaction
    suspend fun insertSubcategories(subcategories: List<SubcategoryEntity>) {
        subcategories.forEach { subcategory ->
            insertSubcategory(subcategory)
        }
    }

    @Update
    suspend fun updateSubcategory(subcategory: SubcategoryEntity)

    @Delete
    suspend fun deleteSubcategory(subcategory: SubcategoryEntity)

    @Query("DELETE FROM subcategories WHERE parentCategory = :parentCategory COLLATE NOCASE AND type = :type")
    suspend fun deleteSubcategoriesForParentAndType(parentCategory: String, type: TransactionType)

    @Query("DELETE FROM subcategories")
    suspend fun clearAllSubcategories()

    // ========================================================================
    // 4. Fixed Bills / Commitments
    // ========================================================================
    @Query("SELECT * FROM fixed_bills WHERE month = :month AND year = :year ORDER BY isPaid ASC, dueDay ASC, title ASC")
    fun getFixedBillsForMonth(month: Int, year: Int): Flow<List<FixedBillEntity>>

    @Query("SELECT * FROM fixed_bills WHERE month = :month AND year = :year ORDER BY isPaid ASC, dueDay ASC, title ASC")
    suspend fun getFixedBillsForMonthDirect(month: Int, year: Int): List<FixedBillEntity>

    @Query("SELECT * FROM fixed_bills ORDER BY year DESC, month DESC, id ASC")
    suspend fun getAllFixedBills(): List<FixedBillEntity>

    @Query("SELECT * FROM fixed_bills ORDER BY year DESC, month DESC, id ASC")
    fun getAllFixedBillsFlow(): Flow<List<FixedBillEntity>>

    @Query("SELECT * FROM fixed_bills WHERE id = :id LIMIT 1")
    suspend fun getFixedBillById(id: Long): FixedBillEntity?

    @Query("SELECT COUNT(*) FROM fixed_bills WHERE month = :month AND year = :year")
    suspend fun getFixedBillCount(month: Int, year: Int): Int

    @Query("SELECT * FROM fixed_bills WHERE (year < :year) OR (year = :year AND month < :month) ORDER BY year DESC, month DESC")
    suspend fun getLatestHistoricalFixedBills(month: Int, year: Int): List<FixedBillEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFixedBill(bill: FixedBillEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFixedBills(bills: List<FixedBillEntity>)

    @Update
    suspend fun updateFixedBill(bill: FixedBillEntity)

    @Delete
    suspend fun deleteFixedBill(bill: FixedBillEntity)

    @Query("DELETE FROM fixed_bills")
    suspend fun clearAllFixedBills()

    @Query("DELETE FROM fixed_bills WHERE category = :category COLLATE NOCASE AND type = :type AND isPaid = 0 AND ((year > :currentYear) OR (year = :currentYear AND month >= :currentMonth))")
    suspend fun deleteFutureUnpaidFixedBillsByCategoryAndType(category: String, type: TransactionType, currentMonth: Int, currentYear: Int)

    @Query("DELETE FROM fixed_bills WHERE category = :category COLLATE NOCASE AND subcategory = :subcategory COLLATE NOCASE AND type = :type AND isPaid = 0 AND ((year > :currentYear) OR (year = :currentYear AND month >= :currentMonth))")
    suspend fun deleteFutureUnpaidFixedBillsBySubcategoryAndType(category: String, subcategory: String, type: TransactionType, currentMonth: Int, currentYear: Int)

    // ========================================================================
    // 5. Budget Plans
    // ========================================================================
    @Query("SELECT * FROM budget_plans WHERE month = :month AND year = :year ORDER BY category ASC")
    fun getBudgetPlansForMonth(month: Int, year: Int): Flow<List<BudgetPlanEntity>>

    @Query("SELECT * FROM budget_plans WHERE month = :month AND year = :year ORDER BY category ASC")
    suspend fun getBudgetPlansForMonthDirect(month: Int, year: Int): List<BudgetPlanEntity>

    @Query("SELECT * FROM budget_plans ORDER BY year DESC, month DESC, category ASC")
    suspend fun getAllBudgetPlans(): List<BudgetPlanEntity>

    @Query("SELECT * FROM budget_plans WHERE year = :year ORDER BY month ASC, category ASC")
    fun getBudgetPlansForYear(year: Int): Flow<List<BudgetPlanEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBudgetPlanIgnore(plan: BudgetPlanEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudgetPlan(plan: BudgetPlanEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudgetPlans(plans: List<BudgetPlanEntity>)

    @Query("DELETE FROM budget_plans WHERE category = :category COLLATE NOCASE AND type = :type")
    suspend fun deleteBudgetPlansForCategoryAndType(category: String, type: TransactionType)

    @Query("DELETE FROM budget_plans")
    suspend fun clearAllBudgetPlans()

    // ========================================================================
    // 6. Transactions, Merchant Auto-Fill & Corporate Claim Matcher
    // ========================================================================
    @Query("SELECT * FROM transactions WHERE month = :month AND year = :year ORDER BY date DESC, id DESC")
    fun getTransactionsForMonth(month: Int, year: Int): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY date DESC, id DESC")
    fun getAllTransactionsFlow(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY date DESC, id DESC")
    suspend fun getAllTransactions(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE linkedFixedBillId = :billId LIMIT 1")
    suspend fun getTransactionByLinkedBill(billId: Long): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactions(transactions: List<TransactionEntity>)

    @Update
    suspend fun updateTransaction(transaction: TransactionEntity)

    @Delete
    suspend fun deleteTransaction(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE linkedFixedBillId = :billId")
    suspend fun deleteTransactionByLinkedBill(billId: Long)

    @Query("DELETE FROM transactions")
    suspend fun clearAllTransactions()

    // Smart Merchant & Subcategory Auto-Fill
    @Query("""
        SELECT MAX(title) AS title, category, subcategory, accountName, type, COUNT(*) AS usageCount
        FROM transactions
        WHERE type = :type
          AND TRIM(title) != ''
          AND title NOT LIKE 'Vault Transfer%'
          AND title LIKE '%' || :query || '%' ESCAPE '\' COLLATE NOCASE
        GROUP BY LOWER(TRIM(title)), category, subcategory, accountName, type
        ORDER BY usageCount DESC, MAX(date) DESC
        LIMIT 5
    """)
    suspend fun getMerchantSuggestions(query: String, type: TransactionType): List<MerchantSuggestion>

    // Corporate Claim Aging & Matcher (Oldest unsettled outlays first)
    @Query("""
        SELECT * FROM transactions
        WHERE isSettled = 0
          AND (
              (type = 'CORPORATE'
               AND category != 'Reimbursements & Claims' COLLATE NOCASE
               AND category != 'Reimbursements & Corporate Inflow' COLLATE NOCASE)
              OR (type = 'EXPENSE' AND category = 'Work & Professional' COLLATE NOCASE)
          )
        ORDER BY date ASC, id ASC
    """)
    fun getUnsettledCorporateOutlays(): Flow<List<TransactionEntity>>

    @Query("UPDATE transactions SET isSettled = :isSettled WHERE id = :id")
    suspend fun updateTransactionSettled(id: Long, isSettled: Boolean)

    @Query("UPDATE transactions SET isSettled = :isSettled WHERE id IN (:ids)")
    suspend fun setTransactionsSettledBatch(ids: List<Long>, isSettled: Boolean)

    // Bill Variance / Price-Creep 3-Month Trailing Average (summed per month first)
    @Query("""
        SELECT AVG(monthlyTotal) FROM (
            SELECT SUM(amount) AS monthlyTotal FROM transactions
            WHERE category = :category COLLATE NOCASE
              AND subcategory = :subcategory COLLATE NOCASE
              AND type = :type
              AND (year * 12 + month) BETWEEN (:targetMonthKey - 3) AND (:targetMonthKey - 1)
            GROUP BY year, month
        )
    """)
    suspend fun getTrailing3MonthBillAverage(
        category: String,
        subcategory: String,
        type: TransactionType,
        targetMonthKey: Int
    ): Double?

    // ========================================================================
    // 7. Cascading Rename & Non-Destructive Cleanup (Type-Safe + Legacy Overloads)
    // ========================================================================
    @Query("UPDATE transactions SET accountName = :newName WHERE accountName = :oldName COLLATE NOCASE")
    suspend fun cascadeRenameAccountInTransactions(oldName: String, newName: String)

    @Query("UPDATE transactions SET toAccountName = :newName WHERE toAccountName = :oldName COLLATE NOCASE")
    suspend fun cascadeRenameToAccountInTransactions(oldName: String, newName: String)

    @Query("UPDATE fixed_bills SET accountName = :newName WHERE accountName = :oldName COLLATE NOCASE")
    suspend fun cascadeRenameAccountInFixedBills(oldName: String, newName: String)

    @Query("UPDATE fixed_bills SET toAccountName = :newName WHERE toAccountName = :oldName COLLATE NOCASE")
    suspend fun cascadeRenameToAccountInFixedBills(oldName: String, newName: String)

    @Query("UPDATE goals SET linkedAccountName = :newName WHERE linkedAccountName = :oldName COLLATE NOCASE")
    suspend fun cascadeRenameAccountInGoals(oldName: String, newName: String)

    @Query("UPDATE transactions SET category = :newName WHERE category = :oldName COLLATE NOCASE AND type = :type")
    suspend fun cascadeRenameCategoryAndTypeInTransactions(oldName: String, newName: String, type: TransactionType)

    @Query("UPDATE budget_plans SET category = :newName WHERE category = :oldName COLLATE NOCASE AND type = :type")
    suspend fun cascadeRenameCategoryAndTypeInBudgetPlans(oldName: String, newName: String, type: TransactionType)

    @Query("UPDATE fixed_bills SET category = :newName WHERE category = :oldName COLLATE NOCASE AND type = :type")
    suspend fun cascadeRenameCategoryAndTypeInFixedBills(oldName: String, newName: String, type: TransactionType)

    @Query("UPDATE subcategories SET parentCategory = :newName WHERE parentCategory = :oldName COLLATE NOCASE AND type = :type")
    suspend fun cascadeRenameCategoryAndTypeInSubcategories(oldName: String, newName: String, type: TransactionType)

    @Query("UPDATE transactions SET subcategory = :newName WHERE category = :parentCat COLLATE NOCASE AND subcategory = :oldName COLLATE NOCASE AND type = :type")
    suspend fun cascadeRenameSubcategoryAndTypeInTransactions(parentCat: String, oldName: String, newName: String, type: TransactionType)

    @Query("UPDATE fixed_bills SET subcategory = :newName WHERE category = :parentCat COLLATE NOCASE AND subcategory = :oldName COLLATE NOCASE AND type = :type")
    suspend fun cascadeRenameSubcategoryAndTypeInFixedBills(parentCat: String, oldName: String, newName: String, type: TransactionType)

    @Query("UPDATE investments SET linkedSubcategory = :newName WHERE linkedSubcategory = :oldName COLLATE NOCASE")
    suspend fun cascadeRenameSubcategoryInInvestments(oldName: String, newName: String)

    // ========================================================================
    // 8. Atomic Operations (Safe Preservation of Historical Ledger Data)
    // ========================================================================
    @Transaction
    suspend fun updateAccountAndCascade(
        oldName: String,
        newName: String,
        startingBalance: Double,
        accountType: String,
        minBalance: Double = 0.0,
        isArchived: Boolean = false,
        sortOrder: Int = 0
    ) {
        val cleanOldName = oldName.trim()
        val cleanNewName = newName.trim().uppercase()
        if (cleanNewName.isBlank()) return

        val existingAll = getAllAccountsDirect()
        val distinctConflict = existingAll.any {
            !it.accountName.equals(cleanOldName, ignoreCase = true) &&
                it.accountName.equals(cleanNewName, ignoreCase = true)
        }
        if (distinctConflict) {
            throw IllegalStateException("An account named '$cleanNewName' already exists.")
        }

        // Remove any case-variant duplicate row (e.g., "Primary Bank" -> "PRIMARY BANK") before inserting
        if (cleanOldName != cleanNewName) {
            deleteAccountByName(cleanOldName)
        }

        val updatedAccount = AccountEntity(
            accountName = cleanNewName,
            startingBalance = startingBalance,
            accountType = accountType,
            minBalance = minBalance,
            isArchived = isArchived,
            sortOrder = sortOrder
        )
        insertAccount(updatedAccount)

        if (cleanOldName != cleanNewName) {
            cascadeRenameAccountInTransactions(cleanOldName, cleanNewName)
            cascadeRenameToAccountInTransactions(cleanOldName, cleanNewName)
            cascadeRenameAccountInFixedBills(cleanOldName, cleanNewName)
            cascadeRenameToAccountInFixedBills(cleanOldName, cleanNewName)
            cascadeRenameAccountInGoals(cleanOldName, cleanNewName)
        }
    }

    @Transaction
    suspend fun updateCategoryAndCascade(
        oldCategory: CategoryEntity,
        newName: String
    ) {
        val trimmedNew = newName.trim()
        if (trimmedNew.isBlank()) return

        if (oldCategory.name == trimmedNew) {
            updateCategory(oldCategory.copy(isLegacy = false, isNew = false))
            return
        }

        val rawExistingTarget = getCategoryByNameAndType(trimmedNew, oldCategory.type)
        val isCaseOnlyRename = rawExistingTarget != null && rawExistingTarget.name.equals(oldCategory.name, ignoreCase = true)
        val existingTarget = if (isCaseOnlyRename) null else rawExistingTarget
        val resolvedTargetName = if (isCaseOnlyRename) trimmedNew else (existingTarget?.name ?: trimmedNew)

        if (existingTarget == null) {
            insertCategory(CategoryEntity(name = resolvedTargetName, type = oldCategory.type, isLegacy = false, isNew = false))
        }

        cascadeRenameCategoryAndTypeInTransactions(oldCategory.name, resolvedTargetName, oldCategory.type)
        cascadeRenameCategoryAndTypeInFixedBills(oldCategory.name, resolvedTargetName, oldCategory.type)

        if (existingTarget == null) {
            cascadeRenameCategoryAndTypeInBudgetPlans(oldCategory.name, resolvedTargetName, oldCategory.type)
            cascadeRenameCategoryAndTypeInSubcategories(oldCategory.name, resolvedTargetName, oldCategory.type)
        } else {
            // Merge into existing category safely without violating PK/unique constraints
            val oldSubs = getSubcategoriesForParentDirect(oldCategory.name, oldCategory.type)
            oldSubs.forEach { sub ->
                insertSubcategoryIgnore(
                    sub.copy(
                        parentCategory = resolvedTargetName,
                        isLegacy = false,
                        isNew = false
                    )
                )
            }
            deleteSubcategoriesForParentAndType(oldCategory.name, oldCategory.type)

            val allPlans = getAllBudgetPlans()
            val targetKeys = allPlans
                .filter { it.category.equals(resolvedTargetName, ignoreCase = true) && it.type == oldCategory.type }
                .map { "${it.month}_${it.year}" }
                .toSet()
            allPlans
                .filter { it.category.equals(oldCategory.name, ignoreCase = true) && it.type == oldCategory.type }
                .forEach { oldPlan ->
                    val key = "${oldPlan.month}_${oldPlan.year}"
                    if (key !in targetKeys) {
                        insertBudgetPlan(oldPlan.copy(category = resolvedTargetName))
                    }
                }
            deleteBudgetPlansForCategoryAndType(oldCategory.name, oldCategory.type)
        }

        deleteCategory(oldCategory)
    }

    @Transaction
    suspend fun deleteCategoryAndCascade(category: CategoryEntity) {
        deleteSubcategoriesForParentAndType(category.name, category.type)
        deleteBudgetPlansForCategoryAndType(category.name, category.type)
        deleteCategory(category)
    }

    @Transaction
    suspend fun updateSubcategoryAndCascade(
        oldSubcategory: SubcategoryEntity,
        newName: String
    ) {
        val trimmedNew = newName.trim()
        if (trimmedNew.isBlank()) return
        if (oldSubcategory.name == trimmedNew) {
            updateSubcategory(oldSubcategory.copy(isLegacy = false, isNew = false))
            return
        }

        insertSubcategory(
            SubcategoryEntity(
                parentCategory = oldSubcategory.parentCategory,
                name = trimmedNew,
                type = oldSubcategory.type,
                isLegacy = false,
                isNew = false
            )
        )
        cascadeRenameSubcategoryAndTypeInTransactions(
            parentCat = oldSubcategory.parentCategory,
            oldName = oldSubcategory.name,
            newName = trimmedNew,
            type = oldSubcategory.type
        )
        cascadeRenameSubcategoryAndTypeInFixedBills(
            parentCat = oldSubcategory.parentCategory,
            oldName = oldSubcategory.name,
            newName = trimmedNew,
            type = oldSubcategory.type
        )
        if (oldSubcategory.type == TransactionType.ASSET) {
            cascadeRenameSubcategoryInInvestments(oldSubcategory.name, trimmedNew)
        }
        deleteSubcategory(oldSubcategory)
    }

    @Transaction
    suspend fun deleteAccountSafely(account: AccountEntity) {
        clearLinkedAccountFromGoals(account.accountName)
        deleteAccount(account)
    }

    @Transaction
    suspend fun restoreTransactionAtomic(transaction: TransactionEntity) {
        insertTransaction(transaction)
        transaction.linkedFixedBillId?.let { billId ->
            val linkedBill = getFixedBillById(billId)
            if (linkedBill != null) {
                updateFixedBill(linkedBill.copy(isPaid = true, amount = transaction.amount))
            }
        }
    }

    @Transaction
    suspend fun deleteInvestmentSafely(investment: InvestmentEntity) {
        clearLinkedInvestmentFromGoals(investment.id)
        deleteInvestment(investment)
    }

    @Transaction
    suspend fun toggleFixedBillPaidAtomic(
        billId: Long,
        customAmount: Double,
        customDateMillis: Long
    ) {
        val currentBill = getFixedBillById(billId) ?: return
        val updatedStatus = !currentBill.isPaid

        if (updatedStatus) {
            val paidBill = currentBill.copy(isPaid = true, amount = customAmount)
            updateFixedBill(paidBill)
            deleteTransactionByLinkedBill(paidBill.id)

            val calTx = Calendar.getInstance().apply { timeInMillis = customDateMillis }
            val txMonth = calTx.get(Calendar.MONTH) + 1
            val txYear = calTx.get(Calendar.YEAR)

            val subtype = if (paidBill.type == TransactionType.TRANSFER) {
                TransactionClassifier.resolveTransferSubtype(paidBill.subcategory, TransferSubtype.BILL_FUNDING)
            } else TransferSubtype.NONE

            insertTransaction(
                TransactionEntity(
                    title = paidBill.title.ifBlank { paidBill.subcategory },
                    amount = customAmount,
                    category = paidBill.category,
                    subcategory = paidBill.subcategory.ifBlank { paidBill.title },
                    accountName = paidBill.accountName,
                    toAccountName = paidBill.toAccountName,
                    type = paidBill.type,
                    date = customDateMillis,
                    month = txMonth,
                    year = txYear,
                    linkedFixedBillId = paidBill.id,
                    transferSubtype = subtype
                )
            )
        } else {
            updateFixedBill(currentBill.copy(isPaid = false))
            deleteTransactionByLinkedBill(currentBill.id)
        }
    }

    @Transaction
    suspend fun insertMissingClonedBills(
        month: Int,
        year: Int,
        bills: List<FixedBillEntity>
    ): Int {
        if (bills.isEmpty()) return 0
        val existingSigs = getFixedBillsForMonthDirect(month, year)
            .map(::fixedBillRolloverSignature)
            .toSet()
        val toInsert = bills
            .distinctBy(::fixedBillRolloverSignature)
            .filter { fixedBillRolloverSignature(it) !in existingSigs }
        if (toInsert.isEmpty()) return 0
        insertFixedBills(toInsert)
        return toInsert.size
    }

    @Transaction
    suspend fun insertMissingClonedBudgetPlans(
        month: Int,
        year: Int,
        plans: List<BudgetPlanEntity>
    ): Int {
        if (plans.isEmpty()) return 0
        val existingKeys = getBudgetPlansForMonthDirect(month, year)
            .map { "${it.category.trim().lowercase(Locale.ROOT)}:::${it.type.name}" }
            .toSet()
        val toInsert = plans
            .distinctBy { "${it.category.trim().lowercase(Locale.ROOT)}:::${it.type.name}" }
            .filter { "${it.category.trim().lowercase(Locale.ROOT)}:::${it.type.name}" !in existingKeys }
        if (toInsert.isEmpty()) return 0
        insertBudgetPlans(toInsert)
        return toInsert.size
    }

    @Transaction
    suspend fun completeOnboardingAtomic(
        profile: UserProfile,
        accounts: List<AccountEntity>,
        fixedBills: List<FixedBillEntity>,
        debts: List<DebtEntity> = emptyList(),
        investments: List<InvestmentEntity> = emptyList()
    ) {
        saveUserProfile(profile.copy(id = 1))
        clearAllAccounts()
        insertAccounts(accounts)
        if (fixedBills.isNotEmpty()) {
            insertFixedBills(fixedBills)
        }
        if (debts.isNotEmpty()) {
            clearAllDebts()
            insertDebts(debts)
        }
        if (investments.isNotEmpty()) {
            clearAllInvestments()
            insertInvestments(investments)
        }
    }

    @Transaction
    suspend fun restoreVaultSnapshotAtomic(
        snapshot: ParsedVaultSnapshot,
        wipeExisting: Boolean
    ) {
        if (wipeExisting) {
            clearAllTransactions()
            clearAllFixedBills()
            clearAllBudgetPlans()
            clearAllNotes()
            clearAllInvestments()
            clearAllGoals()
            clearAllDebts()
            clearAllCorporateClaims()
        }

        if (snapshot.categories != null) {
            if (wipeExisting) {
                clearAllCategories()
                clearAllSubcategories()
                if (snapshot.categories.isNotEmpty()) {
                    insertCategories(snapshot.categories)
                }
            } else {
                snapshot.categories.forEach { insertCategoryIgnore(it) }
            }
        }
        if (snapshot.subcategories != null && snapshot.subcategories.isNotEmpty()) {
            // Map (lowercase(name), type) -> exact persisted parentCategory name so SQLite BINARY FK never fails on case differences
            val canonicalParentMap = getAllCategoriesDirect()
                .associate { ("${it.name.trim().lowercase(Locale.ROOT)}_${it.type.name}") to it.name }
                .toMutableMap()

            val missingParents = mutableListOf<CategoryEntity>()
            snapshot.subcategories.forEach { sub ->
                val cleanParent = sub.parentCategory.trim()
                val key = "${cleanParent.lowercase(Locale.ROOT)}_${sub.type.name}"
                if (key !in canonicalParentMap) {
                    canonicalParentMap[key] = cleanParent
                    missingParents.add(CategoryEntity(name = cleanParent, type = sub.type, isLegacy = false, isNew = false))
                }
            }
            if (missingParents.isNotEmpty()) {
                missingParents.forEach { insertCategoryIgnore(it) }
            }

            val alignedSubs = snapshot.subcategories.map { sub ->
                val key = "${sub.parentCategory.trim().lowercase(Locale.ROOT)}_${sub.type.name}"
                val canonicalParent = canonicalParentMap[key] ?: sub.parentCategory.trim()
                sub.copy(parentCategory = canonicalParent)
            }
            if (wipeExisting) {
                insertSubcategories(alignedSubs)
            } else {
                alignedSubs.forEach { insertSubcategoryIgnore(it) }
            }
        }
        if (snapshot.accounts != null) {
            if (wipeExisting) {
                clearAllAccounts()
                if (snapshot.accounts.isNotEmpty()) {
                    insertAccounts(snapshot.accounts)
                }
            } else {
                snapshot.accounts.forEach { insertAccountIgnore(it) }
            }
        }

        if (wipeExisting) {
            if (snapshot.fixedBills.isNotEmpty()) insertFixedBills(snapshot.fixedBills)
            if (snapshot.budgetPlans.isNotEmpty()) insertBudgetPlans(snapshot.budgetPlans)
            if (snapshot.corporateClaims.isNotEmpty()) insertCorporateClaims(snapshot.corporateClaims)
            if (snapshot.transactions.isNotEmpty()) insertTransactions(snapshot.transactions)
            if (snapshot.notes.isNotEmpty()) insertNotes(snapshot.notes)
            if (snapshot.investments.isNotEmpty()) insertInvestments(snapshot.investments)
            if (snapshot.goals.isNotEmpty()) insertGoals(snapshot.goals)
            if (snapshot.debts.isNotEmpty()) insertDebts(snapshot.debts)
        } else {
            fun claimKey(c: CorporateClaimEntity) =
                "${c.title.trim().lowercase(Locale.ROOT)}|${c.tripCode.trim().lowercase(Locale.ROOT)}|${c.createdAt}"
            val existingClaimsByKey = getAllCorporateClaimsDirect()
                .associateByTo(mutableMapOf(), ::claimKey)
            val remappedClaimIds = mutableMapOf<Long, Long>()
            snapshot.corporateClaims.forEach { claim ->
                val key = claimKey(claim)
                val existing = existingClaimsByKey[key]
                val resolvedId = if (existing != null) {
                    existing.id
                } else {
                    val inserted = claim.copy(id = 0L)
                    val newId = insertCorporateClaim(inserted)
                    existingClaimsByKey[key] = inserted.copy(id = newId)
                    newId
                }
                if (claim.id > 0L) remappedClaimIds[claim.id] = resolvedId
            }

            if (snapshot.fixedBills.isNotEmpty()) {
                val existingBillKeys = getAllFixedBills()
                    .mapTo(mutableSetOf()) { "${fixedBillRolloverSignature(it)}|${it.month}|${it.year}" }
                val billsToInsert = snapshot.fixedBills
                    .distinctBy { "${fixedBillRolloverSignature(it)}|${it.month}|${it.year}" }
                    .filter { "${fixedBillRolloverSignature(it)}|${it.month}|${it.year}" !in existingBillKeys }
                    .map { it.copy(id = 0L) }
                if (billsToInsert.isNotEmpty()) insertFixedBills(billsToInsert)
            }

            if (snapshot.budgetPlans.isNotEmpty()) {
                snapshot.budgetPlans.forEach { insertBudgetPlanIgnore(it.copy(id = 0L)) }
            }

            if (snapshot.transactions.isNotEmpty()) {
                fun txNaturalKey(t: TransactionEntity) =
                    "${t.date}|${t.type.name}|${t.amount}|${t.title.trim().lowercase(Locale.ROOT)}|${t.category.trim().lowercase(Locale.ROOT)}|${t.subcategory.trim().lowercase(Locale.ROOT)}|${t.accountName.trim().lowercase(Locale.ROOT)}|${t.toAccountName.orEmpty().trim().lowercase(Locale.ROOT)}"
                val existingTxCounts = getAllTransactions()
                    .groupingBy(::txNaturalKey)
                    .eachCount()
                    .toMutableMap()
                val txsToInsert = mutableListOf<TransactionEntity>()
                snapshot.transactions.forEach { tx ->
                    val key = txNaturalKey(tx)
                    val remainingExisting = existingTxCounts[key] ?: 0
                    if (remainingExisting > 0) {
                        existingTxCounts[key] = remainingExisting - 1
                    } else {
                        txsToInsert.add(
                            tx.copy(
                                id = 0L,
                                linkedFixedBillId = null,
                                claimId = tx.claimId?.let { oldClaimId -> remappedClaimIds[oldClaimId] },
                                receiptUri = tx.receiptUri
                            )
                        )
                    }
                }
                if (txsToInsert.isNotEmpty()) insertTransactions(txsToInsert)
            }

            if (snapshot.notes.isNotEmpty()) {
                fun noteKey(n: NoteEntity) =
                    "${n.title.trim().lowercase(Locale.ROOT)}|${n.tag.trim().lowercase(Locale.ROOT)}|${n.updatedAt}|${n.content}|${n.checklistJson}"
                val existingNoteKeys = getAllNotesDirect().mapTo(mutableSetOf(), ::noteKey)
                val notesToInsert = snapshot.notes
                    .distinctBy(::noteKey)
                    .filter { noteKey(it) !in existingNoteKeys }
                    .map { it.copy(id = 0L) }
                if (notesToInsert.isNotEmpty()) insertNotes(notesToInsert)
            }

            fun investmentKey(inv: InvestmentEntity) =
                "${inv.name.trim().lowercase(Locale.ROOT)}|${inv.assetClass.trim().lowercase(Locale.ROOT)}|${inv.linkedSubcategory.orEmpty().trim().lowercase(Locale.ROOT)}"
            val existingInvestmentsByKey = getAllInvestmentsDirect()
                .associateByTo(mutableMapOf(), ::investmentKey)
            val remappedInvestmentIds = mutableMapOf<Long, Long>()
            snapshot.investments.forEach { inv ->
                val key = investmentKey(inv)
                val existing = existingInvestmentsByKey[key]
                val resolvedId = if (existing != null) {
                    existing.id
                } else {
                    val inserted = inv.copy(id = 0L)
                    val newId = insertInvestment(inserted)
                    existingInvestmentsByKey[key] = inserted.copy(id = newId)
                    newId
                }
                if (inv.id > 0L) remappedInvestmentIds[inv.id] = resolvedId
            }

            if (snapshot.goals.isNotEmpty()) {
                fun goalKey(g: GoalEntity) =
                    "${g.title.trim().lowercase(Locale.ROOT)}|${g.targetAmount}|${g.targetDateMillis}|${g.createdAt}"
                val existingGoalKeys = getAllGoalsDirect().mapTo(mutableSetOf(), ::goalKey)
                val remappedGoals = snapshot.goals
                    .distinctBy(::goalKey)
                    .filter { goalKey(it) !in existingGoalKeys }
                    .map { g ->
                        g.copy(
                            id = 0L,
                            linkedInvestmentId = g.linkedInvestmentId?.let { oldId -> remappedInvestmentIds[oldId] }
                        )
                    }
                if (remappedGoals.isNotEmpty()) insertGoals(remappedGoals)
            }

            if (snapshot.debts.isNotEmpty()) {
                fun debtKey(d: DebtEntity) =
                    "${d.name.trim().lowercase(Locale.ROOT)}|${d.debtType.trim().lowercase(Locale.ROOT)}|${d.totalPrincipal}|${d.linkedSubcategory.orEmpty().trim().lowercase(Locale.ROOT)}"
                val existingDebtKeys = getAllDebtsDirect().mapTo(mutableSetOf(), ::debtKey)
                val debtsToInsert = snapshot.debts
                    .distinctBy(::debtKey)
                    .filter { debtKey(it) !in existingDebtKeys }
                    .map { it.copy(id = 0L) }
                if (debtsToInsert.isNotEmpty()) insertDebts(debtsToInsert)
            }
        }
        snapshot.userProfile?.let { saveUserProfile(it.copy(id = 1)) }
    }

    @Transaction
    suspend fun reorderAccounts(orderedAccounts: List<AccountEntity>) {
        val updated = orderedAccounts.mapIndexed { index, account ->
            account.copy(sortOrder = index)
        }
        insertAccounts(updated)
    }

    // ========================================================================
    // 9. Yearly Analytics Aggregations
    // ========================================================================
    @Query("""
        SELECT 
            m.month,
            COALESCE(SUM(CASE WHEN t.type = 'INCOME' AND t.category != 'Reimbursements & Corporate Inflow' COLLATE NOCASE AND t.category != 'Reimbursements & Claims' COLLATE NOCASE THEN t.amount ELSE 0 END), 0.0) AS totalActualIncome,
            COALESCE(SUM(CASE WHEN t.type = 'EXPENSE' AND t.category != 'Work & Professional' COLLATE NOCASE THEN t.amount ELSE 0 END), 0.0) AS totalActualExpense,
            COALESCE(SUM(CASE WHEN t.type = 'ASSET' AND NOT (LOWER(t.subcategory) LIKE '%npa%' OR LOWER(t.subcategory) LIKE '%bad debt%' OR LOWER(t.category) = 'npa' OR LOWER(t.subcategory) LIKE '%personal loans%' OR LOWER(t.subcategory) LIKE '%loaned%') THEN t.amount ELSE 0 END), 0.0) AS totalAsset
        FROM (
            SELECT 1 AS month UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
            UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8
            UNION ALL SELECT 9 UNION ALL SELECT 10 UNION ALL SELECT 11 UNION ALL SELECT 12
        ) m
        LEFT JOIN transactions t ON m.month = t.month AND m.month IS NOT NULL AND t.year = :year AND t.type != 'TRANSFER'
        GROUP BY m.month
        ORDER BY m.month ASC
    """)
    fun getYearlySummary(year: Int): Flow<List<MonthlySummary>>

    @Query("""
        SELECT category, type, SUM(amount) AS totalActualAmount, SUM(amount) AS totalAmount 
        FROM transactions 
        WHERE year = :year AND type != 'TRANSFER'
          AND NOT (type = 'EXPENSE' AND category = 'Work & Professional' COLLATE NOCASE)
          AND NOT (type = 'INCOME' AND (category = 'Reimbursements & Corporate Inflow' COLLATE NOCASE OR category = 'Reimbursements & Claims' COLLATE NOCASE))
        GROUP BY category, type 
        ORDER BY totalActualAmount DESC
    """)
    fun getYearlyCategoryBreakdown(year: Int): Flow<List<YearlyCategoryRollup>>

    // ========================================================================
    // 10. Trailing Window Analytics (L3M Spending Matrix)
    // ========================================================================
    @Query("""
        SELECT category, type, SUM(amount) AS totalAmount
        FROM transactions
        WHERE (year * 12 + month) BETWEEN (:targetMonthKey - 3) AND (:targetMonthKey - 1)
          AND type != 'TRANSFER'
          AND NOT (type = 'EXPENSE' AND category = 'Work & Professional' COLLATE NOCASE)
          AND NOT (type = 'INCOME' AND (category = 'Reimbursements & Corporate Inflow' COLLATE NOCASE OR category = 'Reimbursements & Claims' COLLATE NOCASE))
        GROUP BY category, type
    """)
    fun getTrailing3MonthCategoryTotals(targetMonthKey: Int): Flow<List<CategorySpendingRollup>>

    // ========================================================================
    // 11. Financial Notes & Checklists
    // ========================================================================
    @Query("SELECT * FROM notes ORDER BY isPinned DESC, updatedAt DESC")
    fun getAllNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes ORDER BY id ASC")
    suspend fun getAllNotesDirect(): List<NoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: NoteEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotes(notes: List<NoteEntity>)

    @Delete
    suspend fun deleteNote(note: NoteEntity)

    @Query("UPDATE notes SET isPinned = :isPinned, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateNotePin(id: Long, isPinned: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM notes")
    suspend fun clearAllNotes()

    // ========================================================================
    // 12. Offline Investments Portfolio (Old + Linked SIP Holdings)
    // ========================================================================
    @Query("SELECT * FROM investments ORDER BY isArchived ASC, currentValuation DESC, name ASC")
    fun getAllInvestments(): Flow<List<InvestmentEntity>>

    @Query("SELECT * FROM investments ORDER BY id ASC")
    suspend fun getAllInvestmentsDirect(): List<InvestmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvestment(investment: InvestmentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvestments(investments: List<InvestmentEntity>)

    @Update
    suspend fun updateInvestment(investment: InvestmentEntity)

    @Delete
    suspend fun deleteInvestment(investment: InvestmentEntity)

    @Query("DELETE FROM investments")
    suspend fun clearAllInvestments()

    @Query("""
        SELECT subcategory, COALESCE(SUM(amount), 0.0) AS totalAmount
        FROM transactions
        WHERE type = 'ASSET'
          AND LOWER(subcategory) NOT LIKE '%personal loans%'
          AND LOWER(subcategory) NOT LIKE '%loaned%'
          AND LOWER(subcategory) NOT LIKE '%npa%'
          AND LOWER(subcategory) NOT LIKE '%bad debt%'
          AND LOWER(category) != 'npa'
        GROUP BY subcategory
    """)
    fun getTotalAssetSpendBySubcategory(): Flow<List<SubcategoryAssetTotal>>

    // ========================================================================
    // 13. Financial Goals Engine
    // ========================================================================
    @Query("SELECT * FROM goals ORDER BY isCompleted ASC, targetDateMillis ASC")
    fun getAllGoals(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals ORDER BY id ASC")
    suspend fun getAllGoalsDirect(): List<GoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: GoalEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoals(goals: List<GoalEntity>)

    @Update
    suspend fun updateGoal(goal: GoalEntity)

    @Delete
    suspend fun deleteGoal(goal: GoalEntity)

    @Query("DELETE FROM goals")
    suspend fun clearAllGoals()

    // ========================================================================
    // 14. Debt & Liabilities Engine
    // ========================================================================
    @Query("SELECT * FROM debts ORDER BY isArchived ASC, (totalPrincipal - manualPaidOffset) DESC, name ASC")
    fun getAllDebts(): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts ORDER BY id ASC")
    suspend fun getAllDebtsDirect(): List<DebtEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebt(debt: DebtEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebts(debts: List<DebtEntity>)

    @Update
    suspend fun updateDebt(debt: DebtEntity)

    @Delete
    suspend fun deleteDebt(debt: DebtEntity)

    @Query("DELETE FROM debts")
    suspend fun clearAllDebts()

    // ========================================================================
    // 15. Corporate Claim Folders & Receipt Tracking
    // ========================================================================
    @Query("""
        SELECT * FROM corporate_claims
        ORDER BY CASE status WHEN 'PENDING' THEN 0 WHEN 'SUBMITTED' THEN 1 ELSE 2 END, createdAt DESC
    """)
    fun getAllCorporateClaims(): Flow<List<CorporateClaimEntity>>

    @Query("SELECT * FROM corporate_claims ORDER BY id ASC")
    suspend fun getAllCorporateClaimsDirect(): List<CorporateClaimEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCorporateClaim(claim: CorporateClaimEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCorporateClaims(claims: List<CorporateClaimEntity>)

    @Update
    suspend fun updateCorporateClaim(claim: CorporateClaimEntity)

    @Delete
    suspend fun deleteCorporateClaim(claim: CorporateClaimEntity)

    @Query("DELETE FROM corporate_claims")
    suspend fun clearAllCorporateClaims()

    @Query("UPDATE transactions SET claimId = :claimId WHERE id IN (:txIds)")
    suspend fun assignTransactionsToClaim(txIds: List<Long>, claimId: Long?)

    @Query("UPDATE transactions SET claimId = NULL WHERE claimId = :claimId")
    suspend fun unassignTransactionsFromClaim(claimId: Long)

    @Query("UPDATE transactions SET receiptUri = :receiptUri WHERE id = :txId")
    suspend fun updateTransactionReceiptUri(txId: Long, receiptUri: String?)
}
