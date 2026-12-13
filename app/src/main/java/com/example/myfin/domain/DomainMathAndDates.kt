package com.example.myfin.domain

import com.example.myfin.data.BudgetPlanEntity
import com.example.myfin.data.CategoryEntity
import com.example.myfin.data.DebtEntity
import com.example.myfin.data.DebtHoldingUiModel
import com.example.myfin.data.FriendLoanPersonUiModel
import com.example.myfin.data.InvestmentEntity
import com.example.myfin.data.InvestmentHoldingUiModel
import com.example.myfin.data.TransactionClassifier
import com.example.myfin.data.TransactionEntity
import com.example.myfin.data.TransactionType
import com.example.myfin.ui.CategoryPerformance
import com.example.myfin.ui.UnlinkedLedgerAssetUiModel
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

/**
 * Pure, JVM-testable domain math, DST-safe calendar helpers, and wealth aggregators
 * shared across [com.example.myfin.ui.BudgetViewModel] and reporting projections.
 */
object DomainMathAndDates {

    private const val MILLIS_PER_MONTH = 30.4375 * 24.0 * 60.0 * 60.0 * 1000.0

    /**
     * Computes exact calendar day delta `[fromMillis] -> [toMillis]` in the device's local timezone,
     * avoiding 1-hour truncation bugs across DST transitions.
     */
    fun daysBetweenLocalDates(
        fromMillis: Long,
        toMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val startDate = Instant.ofEpochMilli(fromMillis).atZone(zoneId).toLocalDate()
        val endDate = Instant.ofEpochMilli(toMillis).atZone(zoneId).toLocalDate()
        return ChronoUnit.DAYS.between(startDate, endDate)
    }

    /**
     * Formats a transaction timestamp into "Today", "Yesterday", or "dd MMMM yyyy" using
     * DST-safe calendar-day math.
     */
    fun formatDateHeader(
        timestamp: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        return when (daysBetweenLocalDates(timestamp, nowMillis, zoneId)) {
            0L -> "Today"
            1L -> "Yesterday"
            else -> SimpleDateFormat("dd MMMM yyyy", Locale.US).format(Date(timestamp))
        }
    }

    fun formatOrdinalDay(day: Int): String {
        if (day in 11..13) return "${day}th"
        return when (day % 10) {
            1 -> "${day}st"
            2 -> "${day}nd"
            3 -> "${day}rd"
            else -> "${day}th"
        }
    }

    /**
     * Rounds remaining months upward (`ceil`), floored at 1 so goals due within a fractional month
     * never under-estimate remaining monthly contribution.
     */
    fun monthsRemainingCeiling(nowMillis: Long, targetDateMillis: Long): Int {
        val raw = (targetDateMillis - nowMillis) / MILLIS_PER_MONTH
        return ceil(raw).toInt().coerceAtLeast(1)
    }

    /**
     * Escapes `%`, `_`, and `\` before binding to a SQLite `LIKE '%' || :query || '%' ESCAPE '\'` query.
     */
    fun escapeSqlLikeQuery(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                '\\', '%', '_' -> sb.append('\\').append(ch)
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Case-insensitive, whitespace-trimmed check against built-in protected categories.
     */
    fun isProtectedSystemCategory(name: String, protectedCategories: Set<String>): Boolean {
        val normalized = name.trim()
        return protectedCategories.any { it.equals(normalized, ignoreCase = true) }
    }

    /**
     * Resolves canonical counterparty name for friend loan / payback / NPA write-off ledger entries.
     */
    fun resolveFriendLoanName(tx: TransactionEntity): String {
        var clean = tx.title.trim()
        val prefixes = listOf(
            "loan payback from", "loan payback -", "loan payback:", "loan payback",
            "payback from", "payback -", "payback:", "loan to", "lent to",
            "personal loans (friends & family)", "loan paybacks received",
            "npa / bad debt write-off", "npa write-off"
        ).sortedByDescending { it.length }
        while (true) {
            val matched = prefixes.firstOrNull { clean.startsWith(it, ignoreCase = true) } ?: break
            clean = clean.removeRange(0, matched.length).trim(' ', '-', ':', '(', ')')
        }
        return if (clean.isBlank() || clean.equals("General", ignoreCase = true)) {
            "General Friend Loans"
        } else {
            clean
        }
    }

    /**
     * Aggregates per-friend loan balances cleanly without allowing an overpayment on one friend
     * to erase another friend's positive pending receivable when no opening Pre-MyFin bucket exists.
     */
    fun aggregateFriendLoans(
        allTxs: List<TransactionEntity>,
        initialFriendLoansReceivable: Double
    ): Pair<Double, List<FriendLoanPersonUiModel>> {
        val byPerson = linkedMapOf<String, MutableList<TransactionEntity>>()
        allTxs.filter {
            TransactionClassifier.isLoanGiven(it) ||
                TransactionClassifier.isLoanRepayment(it) ||
                TransactionClassifier.isNpaWriteOff(it)
        }.forEach { tx ->
            val personName = resolveFriendLoanName(tx)
            val key = personName.lowercase(Locale.ROOT)
            byPerson.getOrPut(key) { mutableListOf() }.add(tx)
        }

        val openingKey = "opening friend loans (pre-myfin)"
        val openingBucketTxs = byPerson.remove(openingKey).orEmpty()

        val personModels = mutableListOf<FriendLoanPersonUiModel>()

        byPerson.values.mapTo(personModels) { txs ->
            val displayName = txs.firstOrNull(TransactionClassifier::isLoanGiven)?.let(::resolveFriendLoanName)
                ?: resolveFriendLoanName(txs.first())
            val lent = txs.filter(TransactionClassifier::isLoanGiven).sumOf { it.amount }
            val repaid = txs.filter(TransactionClassifier::isLoanRepayment).sumOf { it.amount }
            val npa = txs.filter(TransactionClassifier::isNpaWriteOff).sumOf { it.amount }
            val lastDate = txs.maxOfOrNull { it.date } ?: 0L

            FriendLoanPersonUiModel(
                name = displayName,
                totalLent = lent,
                totalRepaid = repaid,
                totalNpa = npa,
                lastDateMillis = lastDate
            )
        }

        if (initialFriendLoansReceivable > 0.0 || openingBucketTxs.isNotEmpty()) {
            // Keep Pre-MyFin historical opening figure strictly isolated from unrelated live friend repayments.
            val openingRepaid = openingBucketTxs.filter(TransactionClassifier::isLoanRepayment).sumOf { it.amount }
            val openingNpa = openingBucketTxs.filter(TransactionClassifier::isNpaWriteOff).sumOf { it.amount }
            val openingLent = initialFriendLoansReceivable + openingBucketTxs.filter(TransactionClassifier::isLoanGiven).sumOf { it.amount }
            val openingLastDate = openingBucketTxs.maxOfOrNull { it.date } ?: 0L
            personModels.add(
                0,
                FriendLoanPersonUiModel(
                    name = "Opening Friend Loans (Pre-MyFin)",
                    totalLent = openingLent,
                    totalRepaid = openingRepaid.coerceAtMost(openingLent),
                    totalNpa = openingNpa,
                    lastDateMillis = openingLastDate,
                    isOpeningBalance = true
                )
            )
        }

        val sortedModels = personModels.sortedWith(
            compareByDescending<FriendLoanPersonUiModel> { it.pendingAmount }
                .thenByDescending { it.lastDateMillis }
        )
        // Sum individual positive pending receivables so one friend's overpayment cannot mask another's debt
        val totalCollectible = sortedModels.sumOf { it.pendingAmount }
        return totalCollectible to sortedModels
    }

    /**
     * Matches debt repayments deterministically against [DebtEntity] holdings (preferring active
     * holdings while still matching archived holdings for historical accuracy), preferring
     * exact title match before multi-character substring match or single-debt subcategory fallback.
     */
    fun aggregateDebtHoldings(
        debts: List<DebtEntity>,
        allTxs: List<TransactionEntity>
    ): List<DebtHoldingUiModel> {
        val orderedDebts = debts.sortedBy { it.isArchived }
        val debtsBySubcat = orderedDebts
            .filter { !it.linkedSubcategory.isNullOrBlank() }
            .groupBy { it.linkedSubcategory!!.trim().lowercase(Locale.ROOT) }

        val linkedPaidByDebtId = mutableMapOf<Long, Double>()
        allTxs.filter {
            TransactionClassifier.isPersonalExpense(it) &&
                (it.category.equals("Debt & Financial Obligations", ignoreCase = true) ||
                    it.subcategory.trim().lowercase(Locale.ROOT) in debtsBySubcat)
        }.forEach { tx ->
            val subKey = tx.subcategory.trim().lowercase(Locale.ROOT)
            val cleanTitle = tx.title.trim()
            val candidates = debtsBySubcat[subKey].orEmpty()
            val activeCandidates = candidates.filter { !it.isArchived }
            val matched = candidates.firstOrNull { d ->
                val dName = d.name.trim()
                dName.isNotBlank() && cleanTitle.equals(dName, ignoreCase = true)
            } ?: candidates.firstOrNull { d ->
                val dName = d.name.trim()
                dName.length >= 4 && cleanTitle.contains(dName, ignoreCase = true)
            } ?: when {
                activeCandidates.size == 1 -> activeCandidates.first()
                candidates.size == 1 -> candidates.first()
                else -> orderedDebts.firstOrNull { d ->
                    val dName = d.name.trim()
                    dName.isNotBlank() && cleanTitle.equals(dName, ignoreCase = true)
                }
            }
            if (matched != null) {
                linkedPaidByDebtId[matched.id] = (linkedPaidByDebtId[matched.id] ?: 0.0) + tx.amount
            }
        }

        return debts.map { debt ->
            DebtHoldingUiModel(
                entity = debt,
                linkedPaidTotal = linkedPaidByDebtId[debt.id] ?: 0.0
            )
        }
    }

    /**
     * Links genuine ledger ASSET SIPs to tracked [InvestmentEntity] holdings (preferring active
     * holdings while still matching archived holdings for historical accuracy) and groups unmatched SIPs
     * into [UnlinkedLedgerAssetUiModel] prompts.
     */
    fun aggregateUnifiedInvestments(
        investments: List<InvestmentEntity>,
        allTxs: List<TransactionEntity>
    ): Pair<List<InvestmentHoldingUiModel>, List<UnlinkedLedgerAssetUiModel>> {
        val genuineAssetTxs = allTxs.filter(TransactionClassifier::isGenuineSavingsOrAsset)
        val orderedInvestments = investments.sortedBy { it.isArchived }

        val holdingsBySubcat = orderedInvestments
            .filter { !it.linkedSubcategory.isNullOrBlank() }
            .groupBy { it.linkedSubcategory!!.trim().lowercase(Locale.ROOT) }

        val linkedSumsByInvId = mutableMapOf<Long, Double>()
        val unlinkedTxs = mutableListOf<TransactionEntity>()
        val parseNoteAliases: (InvestmentEntity) -> List<String> = { inv ->
            inv.notes.split(',', ';', '|', '\n')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }

        genuineAssetTxs.forEach { tx ->
            val subKey = tx.subcategory.trim().lowercase(Locale.ROOT)
            val cleanTitle = tx.title.trim()
            val groupName = TransactionClassifier.resolveAssetGroupName(tx)
            val candidates = holdingsBySubcat[subKey].orEmpty()
            val activeCandidates = candidates.filter { !it.isArchived }

            val matchedInv = candidates.firstOrNull { inv ->
                val invName = inv.name.trim()
                invName.equals(groupName, ignoreCase = true) ||
                    (cleanTitle.isNotBlank() && invName.equals(cleanTitle, ignoreCase = true))
            } ?: if (cleanTitle.isNotBlank()) {
                candidates.firstOrNull { inv ->
                    val invName = inv.name.trim()
                    parseNoteAliases(inv).any { it.equals(cleanTitle, ignoreCase = true) } ||
                        (invName.length >= 4 && cleanTitle.contains(invName, ignoreCase = true))
                }
            } else {
                null
            } ?: when {
                activeCandidates.size == 1 -> activeCandidates.first()
                candidates.size == 1 -> candidates.first()
                else -> orderedInvestments.firstOrNull { inv ->
                    val invName = inv.name.trim()
                    (invName.isNotBlank() && (
                        invName.equals(groupName, ignoreCase = true) ||
                            (cleanTitle.isNotBlank() && invName.equals(cleanTitle, ignoreCase = true))
                        )) ||
                        (cleanTitle.isNotBlank() && parseNoteAliases(inv).any { it.equals(cleanTitle, ignoreCase = true) })
                }
            }

            if (matchedInv != null) {
                linkedSumsByInvId[matchedInv.id] = (linkedSumsByInvId[matchedInv.id] ?: 0.0) + tx.amount
            } else {
                unlinkedTxs.add(tx)
            }
        }

        val holdingModels = investments.map { inv ->
            InvestmentHoldingUiModel(
                entity = inv,
                linkedSipTotal = linkedSumsByInvId[inv.id] ?: 0.0
            )
        }

        val unlinkedModels = unlinkedTxs
            .groupBy { tx ->
                val subKey = tx.subcategory.trim().lowercase(Locale.ROOT)
                val nameKey = TransactionClassifier.resolveAssetGroupName(tx).lowercase(Locale.ROOT)
                "$subKey:::$nameKey"
            }
            .mapNotNull { (key, txs) ->
                val total = txs.sumOf { it.amount }
                if (total <= 0.0) return@mapNotNull null
                val latest = txs.maxByOrNull { it.date } ?: txs.first()
                val displayName = TransactionClassifier.resolveAssetGroupName(latest)
                val subcat = latest.subcategory.trim().ifBlank { latest.category.trim() }
                UnlinkedLedgerAssetUiModel(
                    key = key,
                    displayName = displayName,
                    subcategory = subcat,
                    category = latest.category.trim(),
                    inferredAssetClass = TransactionClassifier.inferAssetClass(subcat, displayName),
                    totalInvested = total,
                    transactionCount = txs.size,
                    lastInvestedDate = latest.date
                )
            }
            .sortedByDescending { it.totalInvested }

        return holdingModels to unlinkedModels
    }

    /**
     * Computes true 12-month annualized EXPENSE category ceilings from persisted monthly [BudgetPlanEntity] rows
     * in the selected year, falling back to `12 * monthlyPlannedAmount` only for categories with fixed-bill ceilings
     * that lack explicit plan rows.
     */
    fun computeYearlyCategoryCeilings(
        yearPlans: List<BudgetPlanEntity>,
        fallbackMonthlyCategories: List<CategoryPerformance>
    ): Map<String, Double> {
        val merged = linkedMapOf<String, Double>()
        yearPlans
            .filter {
                it.type == TransactionType.EXPENSE &&
                    !it.category.equals("Work & Professional", ignoreCase = true) &&
                    it.plannedAmount > 0.0
            }
            .groupBy { it.category.trim() }
            .forEach { (cat, plans) ->
                merged[cat] = plans.sumOf { it.plannedAmount }
            }

        val knownLowerKeys = merged.keys.map { it.lowercase(Locale.ROOT) }.toSet()
        fallbackMonthlyCategories
            .filter { it.type == TransactionType.EXPENSE && !it.isReimbursableFloat && it.plannedAmount > 0.0 }
            .forEach { catPerf ->
                val clean = catPerf.category.trim()
                if (clean.lowercase(Locale.ROOT) !in knownLowerKeys) {
                    merged[clean] = catPerf.plannedAmount * 12.0
                }
            }
        return merged
    }

    /**
     * Resolves a Goal's mutually exclusive live-synced progress source.
     * Linking an investment holding prioritizes that holding's valuation so the entire
     * cash balance of a regular bank vault is never double-counted on top of it.
     */
    fun resolveGoalSyncedAmount(
        linkedInvestmentId: Long?,
        linkedAccountName: String?,
        investmentValue: Double?,
        accountBalance: Double?
    ): Double = when {
        linkedInvestmentId != null -> investmentValue ?: 0.0
        !linkedAccountName.isNullOrBlank() -> accountBalance ?: 0.0
        else -> 0.0
    }

    /**
     * Returns unique category names matching any of the selected flow types,
     * or all categories when [selectedTypes] is empty ("All Flows").
     */
    fun filterCategoryNamesForTypes(
        masterCategories: List<CategoryEntity>,
        selectedTypes: Set<TransactionType>
    ): List<String> {
        val scoped = if (selectedTypes.isEmpty()) {
            masterCategories
        } else {
            masterCategories.filter { it.type in selectedTypes }
        }
        return scoped.map { it.name }.distinct()
    }
}
