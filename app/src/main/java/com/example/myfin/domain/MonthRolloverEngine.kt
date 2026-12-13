package com.example.myfin.domain

import com.example.myfin.data.BudgetDao
import com.example.myfin.data.BudgetPlanEntity
import com.example.myfin.data.FixedBillEntity
import com.example.myfin.data.SecurityManager
import com.example.myfin.data.TransactionClassifier
import com.example.myfin.data.TransactionType
import com.example.myfin.data.fixedBillRolloverSignature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

/**
 * Coordinates AutoPay bill cloning, monthly budget plan propagation, deleted-bill suppression,
 * and Base Salary AutoPay synchronization under a single non-reentrant [rolloverMutex].
 */
class MonthRolloverEngine(
    private val dao: BudgetDao,
    private val securityManager: SecurityManager
) {
    val rolloverMutex = Mutex()

    fun getBillSignature(bill: FixedBillEntity): String = fixedBillRolloverSignature(bill)

    fun clearRolloverSuppressionForBill(bill: FixedBillEntity, calNow: Calendar = Calendar.getInstance()) {
        val billSig = getBillSignature(bill)
        securityManager.removeSuppressedRolloverBillSignature(bill.year, bill.month, billSig)
        val sysMonth = calNow.get(Calendar.MONTH) + 1
        val sysYear = calNow.get(Calendar.YEAR)
        if (bill.month == sysMonth && bill.year == sysYear) {
            val nextCal = (calNow.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
            securityManager.removeSuppressedRolloverBillSignature(
                nextCal.get(Calendar.YEAR),
                nextCal.get(Calendar.MONTH) + 1,
                billSig
            )
        }
    }

    suspend fun getActiveCategoryKeys(
        sysMonth: Int,
        sysYear: Int,
        fallbackProfileGrace: Pair<Int, Int>? = null
    ): Set<String> {
        val profile = dao.getUserProfileDirect()
        val graceYear = profile?.taxonomyGraceYear ?: fallbackProfileGrace?.first ?: -1
        val graceMonth = profile?.taxonomyGraceMonth ?: fallbackProfileGrace?.second ?: -1
        val isGrace = graceYear == sysYear && graceMonth == sysMonth
        return dao.getAllCategoriesDirect()
            .filter { isGrace || !it.isLegacy }
            .map { "${it.name.trim().lowercase(Locale.ROOT)}:::${it.type.name}" }
            .toSet()
    }

    suspend fun cloneMissingBillsToMonth(
        sourceBills: List<FixedBillEntity>,
        targetMonth: Int,
        targetYear: Int
    ): Int {
        if (sourceBills.isEmpty()) return 0
        val suppressedSigs = securityManager.getSuppressedRolloverBillSignatures(targetYear, targetMonth)
        val profileBaseSalary = dao.getUserProfileDirect()?.baseMonthlyIncome?.takeIf { it > 0.0 }
        val billsToClone = sourceBills
            .filter { getBillSignature(it) !in suppressedSigs }
            .map {
                val effectiveAmount = if (TransactionClassifier.isBaseSalary(it) && profileBaseSalary != null) {
                    profileBaseSalary
                } else {
                    it.amount
                }
                FixedBillEntity(
                    title = it.title,
                    amount = effectiveAmount,
                    category = it.category,
                    subcategory = it.subcategory,
                    accountName = it.accountName,
                    toAccountName = it.toAccountName,
                    type = it.type,
                    isPaid = false,
                    dueDay = it.dueDay,
                    month = targetMonth,
                    year = targetYear
                )
            }
        return dao.insertMissingClonedBills(
            month = targetMonth,
            year = targetYear,
            bills = billsToClone
        )
    }

    suspend fun cloneMissingBudgetsToMonth(
        sourcePlans: List<BudgetPlanEntity>,
        validCategoryKeys: Set<String>,
        targetMonth: Int,
        targetYear: Int,
        requirePositiveAmount: Boolean = true
    ): Int {
        if (sourcePlans.isEmpty()) return 0
        val plansToClone = sourcePlans
            .filter {
                (!requirePositiveAmount || it.plannedAmount > 0.0) &&
                    validCategoryKeys.contains("${it.category.trim().lowercase(Locale.ROOT)}:::${it.type.name}")
            }
            .map { plan ->
                BudgetPlanEntity(
                    category = plan.category.trim(),
                    plannedAmount = plan.plannedAmount,
                    type = plan.type,
                    month = targetMonth,
                    year = targetYear
                )
            }
        return dao.insertMissingClonedBudgetPlans(
            month = targetMonth,
            year = targetYear,
            plans = plansToClone
        )
    }

    suspend fun syncMonthRollover(targetMonth: Int, targetYear: Int): Pair<Int, Int> =
        withContext(Dispatchers.IO) {
            rolloverMutex.withLock {
                syncMonthRolloverLocked(targetMonth, targetYear)
            }
        }

    suspend fun syncMonthRolloverLocked(targetMonth: Int, targetYear: Int): Pair<Int, Int> {
        val nowCal = Calendar.getInstance()
        val sysMonth = nowCal.get(Calendar.MONTH) + 1
        val sysYear = nowCal.get(Calendar.YEAR)
        val sysKey = sysYear * 12 + (sysMonth - 1)
        val targetKey = targetYear * 12 + (targetMonth - 1)

        var totalClonedBills = 0
        val historicalBills = dao.getLatestHistoricalFixedBills(targetMonth, targetYear)
        if (historicalBills.isNotEmpty()) {
            var currentIterMonth = historicalBills.first().month
            var currentIterYear = historicalBills.first().year
            var latestKnownBills: List<FixedBillEntity> = historicalBills.filter {
                it.month == currentIterMonth && it.year == currentIterYear
            }

            while (currentIterYear < targetYear || (currentIterYear == targetYear && currentIterMonth < targetMonth)) {
                val prevMonth = currentIterMonth
                val prevYear = currentIterYear

                if (currentIterMonth == 12) {
                    currentIterMonth = 1
                    currentIterYear += 1
                } else {
                    currentIterMonth += 1
                }

                val sourceBills = dao.getFixedBillsForMonthDirect(prevMonth, prevYear).ifEmpty { latestKnownBills }
                totalClonedBills += cloneMissingBillsToMonth(
                    sourceBills = sourceBills,
                    targetMonth = currentIterMonth,
                    targetYear = currentIterYear
                )

                // Never carry deleted/suppressed bills from an empty intermediate month forward
                val persistedIterBills = dao.getFixedBillsForMonthDirect(currentIterMonth, currentIterYear)
                latestKnownBills = if (persistedIterBills.isNotEmpty()) {
                    persistedIterBills
                } else {
                    val suppressedInIter = securityManager.getSuppressedRolloverBillSignatures(currentIterYear, currentIterMonth)
                    sourceBills.filter { getBillSignature(it) !in suppressedInIter }
                }
            }
        }

        var totalClonedBudgets = 0
        val historicalPlans = dao.getAllBudgetPlans()
            .filter { (it.year * 12 + (it.month - 1)) < targetKey }
        if (historicalPlans.isNotEmpty()) {
            var iterMonth = historicalPlans.first().month
            var iterYear = historicalPlans.first().year
            var latestKnownPlans = historicalPlans.filter {
                it.month == iterMonth && it.year == iterYear
            }

            val validCategoryKeys = getActiveCategoryKeys(sysMonth = sysMonth, sysYear = sysYear)

            while (iterYear < targetYear || (iterYear == targetYear && iterMonth < targetMonth)) {
                val prevMonth = iterMonth
                val prevYear = iterYear

                if (iterMonth == 12) {
                    iterMonth = 1
                    iterYear += 1
                } else {
                    iterMonth += 1
                }

                val iterKey = iterYear * 12 + (iterMonth - 1)
                val sourcePlans = dao.getBudgetPlansForMonthDirect(prevMonth, prevYear).ifEmpty { latestKnownPlans }

                // Allow first-time current-month budget rollover regardless of day-of-month
                val shouldCloneBudgets = iterKey > sysKey ||
                    (iterKey == sysKey && !securityManager.isBudgetAutoRolloverCompleted(iterYear, iterMonth))

                if (shouldCloneBudgets) {
                    totalClonedBudgets += cloneMissingBudgetsToMonth(
                        sourcePlans = sourcePlans,
                        validCategoryKeys = validCategoryKeys,
                        targetMonth = iterMonth,
                        targetYear = iterYear
                    )
                    if (iterKey == sysKey) {
                        securityManager.markBudgetAutoRolloverCompleted(iterYear, iterMonth)
                    }
                }

                latestKnownPlans = dao.getBudgetPlansForMonthDirect(iterMonth, iterYear)
                    .ifEmpty { sourcePlans }
            }
        }

        return totalClonedBills to totalClonedBudgets
    }

    /**
     * Propagates missing AutoPay bills & budget plans from [fromMonth]/[fromYear] into already-initialized
     * future months (>= current system month). Must be invoked under [rolloverMutex].
     */
    suspend fun syncInitializedFutureMonthsLocked(
        fromMonth: Int,
        fromYear: Int,
        onNextMonthBannerReady: (suspend (nextMonth: Int, nextYear: Int) -> Unit)? = null
    ) {
        val nowCal = Calendar.getInstance()
        val sysMonth = nowCal.get(Calendar.MONTH) + 1
        val sysYear = nowCal.get(Calendar.YEAR)
        val sysDay = nowCal.get(Calendar.DAY_OF_MONTH)
        val maxDayInMonth = nowCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val sysKey = sysYear * 12 + (sysMonth - 1)
        val fromKey = fromYear * 12 + (fromMonth - 1)

        // Never overwrite future months directly from a historical month edit
        if (fromKey < sysKey) return

        val allBills = dao.getAllFixedBills()
        val futureBillMonthKeys = allBills
            .map { it.year * 12 + (it.month - 1) }
            .filter { it > fromKey && it > sysKey }
            .toSet()

        val allPlans = dao.getAllBudgetPlans()
        val futurePlanMonthKeys = allPlans
            .map { it.year * 12 + (it.month - 1) }
            .filter { it > fromKey && it > sysKey }
            .toSet()

        val targetMonthKeys = (futureBillMonthKeys + futurePlanMonthKeys).toMutableSet()
        val isMonthEndWindow = sysDay >= 28 || sysDay == maxDayInMonth
        if (isMonthEndWindow && fromKey == sysKey) {
            targetMonthKeys.add(sysKey + 1)
        }

        if (targetMonthKeys.isEmpty()) return

        val sourceBills = dao.getFixedBillsForMonthDirect(fromMonth, fromYear)
        val sourcePlans = dao.getBudgetPlansForMonthDirect(fromMonth, fromYear)
        val validCategoryKeys = getActiveCategoryKeys(sysMonth = sysMonth, sysYear = sysYear)

        for (key in targetMonthKeys.sorted()) {
            val futureYear = key / 12
            val futureMonth = (key % 12) + 1

            cloneMissingBillsToMonth(
                sourceBills = sourceBills,
                targetMonth = futureMonth,
                targetYear = futureYear
            )
            cloneMissingBudgetsToMonth(
                sourcePlans = sourcePlans,
                validCategoryKeys = validCategoryKeys,
                targetMonth = futureMonth,
                targetYear = futureYear
            )
        }

        if (isMonthEndWindow && (sysKey + 1) in targetMonthKeys) {
            val nextYear = (sysKey + 1) / 12
            val nextMonth = ((sysKey + 1) % 12) + 1
            onNextMonthBannerReady?.invoke(nextMonth, nextYear)
        }
    }

    /**
     * Propagates an updated planned amount for [category] / [type] forward into already-initialized future months.
     * Must be invoked under [rolloverMutex].
     */
    suspend fun propagateUpdatedBudgetPlanToFutureLocked(
        category: String,
        type: TransactionType,
        plannedAmount: Double,
        fromMonth: Int,
        fromYear: Int
    ) {
        val nowCal = Calendar.getInstance()
        val sysMonth = nowCal.get(Calendar.MONTH) + 1
        val sysYear = nowCal.get(Calendar.YEAR)
        val sysKey = sysYear * 12 + (sysMonth - 1)
        val fromKey = fromYear * 12 + (fromMonth - 1)
        if (fromKey < sysKey) return

        val futurePlans = dao.getAllBudgetPlans().filter { plan ->
            val key = plan.year * 12 + (plan.month - 1)
            key > fromKey && key >= sysKey &&
                plan.type == type &&
                plan.category.equals(category, ignoreCase = true)
        }
        futurePlans.forEach { futurePlan ->
            if (abs(futurePlan.plannedAmount - plannedAmount) > 0.009) {
                dao.insertBudgetPlan(futurePlan.copy(category = category, plannedAmount = plannedAmount))
            }
        }
    }

    suspend fun syncBaseSalaryFixedBillLocked(
        salaryAmount: Double,
        selectedMonth: Int,
        selectedYear: Int
    ) {
        if (salaryAmount <= 0.0) return
        val nowCal = Calendar.getInstance()
        val sysMonth = nowCal.get(Calendar.MONTH) + 1
        val sysYear = nowCal.get(Calendar.YEAR)
        val sysKey = sysYear * 12 + (sysMonth - 1)
        val selectedKey = selectedYear * 12 + (selectedMonth - 1)

        val allBills = dao.getAllFixedBills()
        val baseSalaryBills = allBills.filter(TransactionClassifier::isBaseSalary)

        baseSalaryBills.filter { bill ->
            !bill.isPaid && (bill.year * 12 + (bill.month - 1)) >= sysKey
        }.forEach { bill ->
            if (abs(bill.amount - salaryAmount) > 0.009) {
                dao.updateFixedBill(bill.copy(amount = salaryAmount))
            }
            clearRolloverSuppressionForBill(bill, nowCal)
        }

        val futureBillKeys = allBills.map { it.year * 12 + (it.month - 1) }.filter { it > sysKey }
        val futurePlanKeys = dao.getAllBudgetPlans().map { it.year * 12 + (it.month - 1) }.filter { it > sysKey }
        val targetKeys = buildSet {
            add(sysKey)
            if (selectedKey >= sysKey) add(selectedKey)
            addAll(futureBillKeys)
            addAll(futurePlanKeys)
        }

        val monthsMissingSalaryBill = targetKeys.sorted().filter { key ->
            val m = (key % 12) + 1
            val y = key / 12
            baseSalaryBills.none { it.month == m && it.year == y }
        }
        if (monthsMissingSalaryBill.isEmpty()) return

        val templateBill = baseSalaryBills.maxByOrNull { it.year * 12 + (it.month - 1) }
        val matchedSubcategory = dao.getAllSubcategoriesDirect()
            .firstOrNull { sub ->
                TransactionClassifier.isBaseSalary(
                    type = sub.type,
                    category = sub.parentCategory,
                    subcategory = sub.name
                )
            }?.name
            ?: templateBill?.subcategory
            ?: TransactionClassifier.BASE_SALARY_SUBCATEGORY

        val activeAccounts = dao.getAllAccountsDirect().filter { !it.isArchived }
        val preferredAccount = templateBill?.accountName?.takeIf { accName ->
            activeAccounts.any { it.accountName.equals(accName, ignoreCase = true) }
        } ?: activeAccounts.firstOrNull { it.accountType.equals("Operating", ignoreCase = true) }?.accountName
            ?: activeAccounts.firstOrNull()?.accountName
            ?: "PRIMARY BANK"

        val latestSalaryTx = dao.getAllTransactions()
            .filter(TransactionClassifier::isBaseSalary)
            .maxByOrNull { it.date }
        val preferredDueDay = templateBill?.dueDay ?: latestSalaryTx?.let { tx ->
            Calendar.getInstance().apply { timeInMillis = tx.date }.get(Calendar.DAY_OF_MONTH)
        } ?: 1

        val title = templateBill?.title?.takeIf { it.isNotBlank() } ?: "Monthly Salary"

        monthsMissingSalaryBill.forEach { key ->
            val m = (key % 12) + 1
            val y = key / 12
            val bill = FixedBillEntity(
                title = title,
                amount = salaryAmount,
                category = TransactionClassifier.SALARY_CATEGORY,
                subcategory = matchedSubcategory,
                accountName = preferredAccount,
                toAccountName = null,
                type = TransactionType.INCOME,
                isPaid = false,
                dueDay = preferredDueDay,
                month = m,
                year = y
            )
            dao.insertFixedBill(bill)
            clearRolloverSuppressionForBill(bill, nowCal)
        }
    }
}
