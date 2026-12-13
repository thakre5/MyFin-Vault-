package com.example.myfin.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["month", "year"]),
        Index(value = ["date"]),
        Index(value = ["accountName"]),
        Index(value = ["accountName", "type", "category"]),
        Index(value = ["toAccountName"]),
        Index(value = ["category"]),
        Index(value = ["type"]),
        Index(value = ["linkedFixedBillId"]),
        Index(value = ["isSettled"]),
        Index(value = ["claimId"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amount: Double,
    val category: String,
    val subcategory: String = "General",
    val accountName: String,
    val toAccountName: String? = null,
    val type: TransactionType,
    val date: Long = System.currentTimeMillis(),
    val month: Int,
    val year: Int,
    val linkedFixedBillId: Long? = null,
    val transferSubtype: TransferSubtype = TransferSubtype.NONE,
    val isSettled: Boolean = false,
    val claimId: Long? = null,
    val receiptUri: String? = null
)

@Entity(
    tableName = "notes",
    indices = [
        Index(value = ["isPinned"]),
        Index(value = ["updatedAt"]),
        Index(value = ["tag"])
    ]
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String = "",
    val tag: String = "General",
    val isPinned: Boolean = false,
    val isChecklist: Boolean = false,
    val checklistJson: String = "[]", // Serialized checklist items with optional amounts
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "accounts",
    indices = [
        Index(value = ["isArchived"]),
        Index(value = ["sortOrder"])
    ]
)
data class AccountEntity(
    @PrimaryKey val accountName: String,
    val startingBalance: Double,
    val accountType: String = "Operating",
    val minBalance: Double = 0.0,
    val isArchived: Boolean = false,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "fixed_bills",
    indices = [
        Index(value = ["title", "month", "year"]),
        Index(value = ["month", "year"]),
        Index(value = ["accountName"]),
        Index(value = ["category"]),
        Index(value = ["isPaid"])
    ]
)
data class FixedBillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amount: Double,
    val category: String,
    val subcategory: String = "General",
    val accountName: String,
    val toAccountName: String? = null,
    val type: TransactionType = TransactionType.EXPENSE,
    val isPaid: Boolean = false,
    val dueDay: Int? = null,
    val month: Int,
    val year: Int
)

@Entity(
    tableName = "budget_plans",
    indices = [
        Index(value = ["category", "month", "year", "type"], unique = true),
        Index(value = ["month", "year"])
    ]
)
data class BudgetPlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val plannedAmount: Double,
    val type: TransactionType,
    val month: Int,
    val year: Int
)

@Entity(
    tableName = "investments",
    indices = [
        Index(value = ["assetClass"]),
        Index(value = ["linkedSubcategory"]),
        Index(value = ["isArchived"])
    ]
)
data class InvestmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val assetClass: String = "Mutual Fund", // Mutual Fund, Equity, ETF, FD/RD, Gold, PPF/EPF, Other
    val openingInvestedAmount: Double = 0.0, // Historical invested capital prior to app usage
    val currentValuation: Double = 0.0,      // Manually updated offline market/maturity valuation
    val linkedSubcategory: String? = null,   // Optional: auto-adds new ASSET transactions in this subcategory
    val institution: String = "",
    val notes: String = "",
    val isArchived: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "goals",
    indices = [
        Index(value = ["isCompleted"]),
        Index(value = ["targetDateMillis"])
    ]
)
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val targetAmount: Double,
    val initialSavedAmount: Double = 0.0,
    val targetDateMillis: Long,
    val linkedAccountName: String? = null,   // Optional: syncs live progress from a Vault account
    val linkedInvestmentId: Long? = null,    // Optional: syncs live progress from an InvestmentEntity
    val iconName: String = "Flag",
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "debts",
    indices = [
        Index(value = ["debtType"]),
        Index(value = ["linkedSubcategory"]),
        Index(value = ["isArchived"])
    ]
)
data class DebtEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val lenderOrCard: String = "",
    val debtType: String = "EMI", // Credit Card, EMI, Personal Loan, Borrowed, Pay Later, Other
    val totalPrincipal: Double = 0.0,
    val manualPaidOffset: Double = 0.0,
    val monthlyEmi: Double = 0.0,
    val linkedSubcategory: String? = null,
    val notes: String = "",
    val isArchived: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "user_profile")
data class UserProfile(
    @PrimaryKey val id: Int = 1,
    val displayName: String = "Admin Vault",
    val email: String = "",
    val dateOfBirth: String = "",
    val baseMonthlyIncome: Double = 0.0,
    val currencySymbol: String = "₹",
    val profileImageUri: String? = null,
    val coverImageUri: String? = null,
    val isOnboardingCompleted: Boolean = false,
    val isBiometricEnabled: Boolean = false,
    val isScreenCaptureAllowed: Boolean = false,
    val isAutoPayReminderEnabled: Boolean = true,
    val isOverrunWarningEnabled: Boolean = true,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 30,
    val vaultMode: String = "3-VAULT",

    // Fortress Auto-Sweep & Safety Net Engine
    val fortressSweepThreshold: Double = 0.0,   // Liquid balance kept in savings before auto-booking FDs
    val fortressEmergencyMonths: Int = 6,       // Runway target multiplier (e.g. 3, 6, 9, 12 months)
    val fortressManualTarget: Double = 0.0,     // 0.0 = dynamic (monthly burn * months); > 0.0 = manual target override

    // Master Taxonomy Lifecycle Window
    val taxonomyGraceMonth: Int = -1,           // -1 = uninitialized; stamped on first run after update
    val taxonomyGraceYear: Int = -1,            // -1 = uninitialized; stamped on first run after update
    val isTaxonomyBannerDismissed: Boolean = false,

    // Opening Corporate Float Reconciliation
    val initialReimbursementClaim: Double = 0.0, // Historical out-of-pocket claims owed by company before onboarding
    val initialCompanyAdvance: Double = 0.0,     // Unspent corporate advance cash held by user before onboarding
    val initialFriendLoansReceivable: Double = 0.0, // Pre-MyFin personal loans owed back by friends/family

    // Scheduled Local Auto-Backups (SAF Tree URI)
    val autoBackupEnabled: Boolean = false,
    val autoBackupTreeUri: String? = null,
    val lastAutoBackupAt: Long = 0L,

    // Cashflow Digital Twin & Variable Income Smoothing (v9)
    val payCycleType: String = "MONTHLY",          // MONTHLY, BIWEEKLY, WEEKLY, IRREGULAR
    val variableIncomeBaseline: Double = 0.0       // 0.0 = auto-compute 90-day trailing baseline
)

@Entity(
    tableName = "corporate_claims",
    indices = [
        Index(value = ["status"]),
        Index(value = ["createdAt"])
    ]
)
data class CorporateClaimEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val tripCode: String = "",
    val status: String = "PENDING",                // PENDING, SUBMITTED, REIMBURSED
    val submittedAt: Long? = null,
    val reimbursedAt: Long? = null,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
