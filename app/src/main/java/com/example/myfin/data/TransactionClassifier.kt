package com.example.myfin.data

import java.util.Locale

/**
 * Pure domain classifier for transaction cashflow categorization, corporate float isolation,
 * loan/NPA tracking, and asset class inference.
 */
object TransactionClassifier {

    const val SALARY_CATEGORY = "Salary & Professional Inflow"
    const val BASE_SALARY_SUBCATEGORY = "Base Salary (Pay Slip)"
    val REIMBURSEMENT_CATEGORIES = setOf("Reimbursements & Claims", "Reimbursements & Corporate Inflow")

    fun isBaseSalarySubcategory(subcategory: String): Boolean {
        val clean = subcategory.trim()
        return clean.equals(BASE_SALARY_SUBCATEGORY, ignoreCase = true) ||
            clean.equals("Base Salary", ignoreCase = true)
    }

    fun isBaseSalary(type: TransactionType, category: String, subcategory: String): Boolean =
        type == TransactionType.INCOME &&
            category.trim().equals(SALARY_CATEGORY, ignoreCase = true) &&
            isBaseSalarySubcategory(subcategory)

    fun isBaseSalary(tx: TransactionEntity): Boolean =
        isBaseSalary(tx.type, tx.category, tx.subcategory)

    fun isBaseSalary(bill: FixedBillEntity): Boolean =
        isBaseSalary(bill.type, bill.category, bill.subcategory)

    fun isCorporateOutlay(tx: TransactionEntity): Boolean =
        (tx.type == TransactionType.CORPORATE &&
            REIMBURSEMENT_CATEGORIES.none { it.equals(tx.category.trim(), ignoreCase = true) }) ||
            (tx.type == TransactionType.EXPENSE && tx.category.equals("Work & Professional", ignoreCase = true))

    fun isCorporateReimbursement(tx: TransactionEntity): Boolean =
        (tx.type == TransactionType.CORPORATE &&
            REIMBURSEMENT_CATEGORIES.any { it.equals(tx.category.trim(), ignoreCase = true) }) ||
            (tx.type == TransactionType.INCOME &&
                REIMBURSEMENT_CATEGORIES.any { it.equals(tx.category.trim(), ignoreCase = true) })

    fun resolveTransferSubtype(
        raw: String,
        fallback: TransferSubtype = TransferSubtype.BILL_FUNDING
    ): TransferSubtype {
        val clean = raw.trim()
        if (clean.isBlank()) return fallback
        val normalized = clean.uppercase(Locale.ROOT)
        runCatching { TransferSubtype.valueOf(normalized) }.getOrNull()?.let { return it }
        return when (normalized) {
            "FORTRESS SWEEP", "WEALTH ALLOCATION", "FORTRESS" -> TransferSubtype.WEALTH_ALLOCATION
            "CASH ATM WITHDRAWAL", "ATM WITHDRAWAL", "CASH WITHDRAWAL" -> TransferSubtype.CASH_WITHDRAWAL
            "REBALANCE", "VAULT REBALANCE" -> TransferSubtype.REBALANCE
            "BILL FUNDING" -> TransferSubtype.BILL_FUNDING
            else -> fallback
        }
    }

    fun friendlyTransferLabel(rawSubcategory: String): String =
        when (rawSubcategory.trim().uppercase(Locale.ROOT)) {
            "WEALTH_ALLOCATION", "FORTRESS SWEEP" -> "Fortress Sweep"
            "BILL_FUNDING", "BILL FUNDING" -> "Bill Funding"
            "REBALANCE", "VAULT REBALANCE" -> "Vault Rebalance"
            "CASH_WITHDRAWAL", "CASH ATM WITHDRAWAL" -> "Cash ATM Withdrawal"
            else -> rawSubcategory.trim().ifBlank { "Vault Sweep" }
        }

    fun isPersonalExpense(tx: TransactionEntity): Boolean =
        tx.type == TransactionType.EXPENSE && !isCorporateOutlay(tx)

    fun isLoanRepayment(tx: TransactionEntity): Boolean =
        tx.type == TransactionType.INCOME &&
            (tx.subcategory.contains("Loan Paybacks Received", ignoreCase = true) ||
                tx.title.contains("Loan Payback", ignoreCase = true))

    private val REFUND_WORD_REGEX = Regex("\\brefund(s|ed|ing)?\\b", RegexOption.IGNORE_CASE)
    private val NON_REFUND_REGEX = Regex("\\bnon[-\\s]?refund(able)?\\b", RegexOption.IGNORE_CASE)
    private val ETF_WORD_REGEX = Regex("\\betfs?\\b", RegexOption.IGNORE_CASE)
    private val FD_RD_WORD_REGEX = Regex("\\b(fd|rd|fds|rds|deposit|deposits)\\b", RegexOption.IGNORE_CASE)
    private val PPF_EPF_WORD_REGEX = Regex("\\b(ppf|epf|nps|pf|vpf|gpf)\\b", RegexOption.IGNORE_CASE)

    fun isTaxOrPurchaseRefund(tx: TransactionEntity): Boolean =
        tx.type == TransactionType.INCOME &&
            (tx.subcategory.contains("Tax & Purchase Refunds", ignoreCase = true) ||
                (!NON_REFUND_REGEX.containsMatchIn(tx.title) && REFUND_WORD_REGEX.containsMatchIn(tx.title)))

    fun isCapitalDrawdown(tx: TransactionEntity): Boolean =
        tx.type == TransactionType.INCOME &&
            (tx.category.equals("Passive & Capital Drawdowns", ignoreCase = true) ||
                tx.subcategory.contains("Capital Gains", ignoreCase = true) ||
                tx.subcategory.contains("Realization", ignoreCase = true) ||
                tx.subcategory.contains("Emergency Fund Drawdown", ignoreCase = true) ||
                tx.subcategory.contains("FD / Deposit Maturity", ignoreCase = true))

    fun isNonPersonalInflow(tx: TransactionEntity): Boolean =
        isCorporateReimbursement(tx) ||
            isLoanRepayment(tx) ||
            isTaxOrPurchaseRefund(tx) ||
            isCapitalDrawdown(tx)

    fun isLoanGiven(tx: TransactionEntity): Boolean =
        tx.type == TransactionType.ASSET &&
            (tx.subcategory.contains("Personal Loans", ignoreCase = true) ||
                tx.subcategory.contains("Loaned", ignoreCase = true))

    fun isNpaWriteOff(tx: TransactionEntity): Boolean =
        tx.type == TransactionType.ASSET &&
            (tx.subcategory.contains("NPA", ignoreCase = true) ||
                tx.subcategory.contains("Bad Debt", ignoreCase = true) ||
                tx.category.equals("NPA", ignoreCase = true))

    fun isGenuineSavingsOrAsset(tx: TransactionEntity): Boolean =
        tx.type == TransactionType.ASSET && !isLoanGiven(tx) && !isNpaWriteOff(tx)

    fun resolveAssetGroupName(tx: TransactionEntity): String {
        val cleanTitle = tx.title.trim()
        val cleanSub = tx.subcategory.trim()
        return if (cleanTitle.isNotBlank() && !cleanTitle.equals(cleanSub, ignoreCase = true)) {
            cleanTitle
        } else {
            cleanSub.ifBlank { tx.category.trim().ifBlank { "Asset" } }
        }
    }

    fun inferAssetClass(subcategory: String, name: String): String {
        val combined = "$subcategory $name".lowercase(Locale.ROOT)
        return when {
            combined.contains("mutual") || combined.contains("sip") || combined.contains("nifty") ||
                combined.contains("index") || combined.contains("elss") || combined.contains("fund") -> "Mutual Fund"
            ETF_WORD_REGEX.containsMatchIn(combined) -> "ETF"
            combined.contains("stock") || combined.contains("equity") || combined.contains("share") -> "Equity"
            FD_RD_WORD_REGEX.containsMatchIn(combined) -> "FD/RD"
            combined.contains("gold") || combined.contains("silver") || combined.contains("sgb") ||
                combined.contains("commodit") -> "Gold"
            PPF_EPF_WORD_REGEX.containsMatchIn(combined) -> "PPF/EPF"
            else -> "Other"
        }
    }
}
