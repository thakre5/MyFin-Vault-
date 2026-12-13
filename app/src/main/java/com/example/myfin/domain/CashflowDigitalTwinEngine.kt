package com.example.myfin.domain

import com.example.myfin.data.AccountBalanceResult
import com.example.myfin.data.FixedBillEntity
import com.example.myfin.data.TransactionClassifier
import com.example.myfin.data.TransactionEntity
import com.example.myfin.data.TransactionType
import com.example.myfin.data.UserProfile
import com.example.myfin.data.fixedBillRolloverSignature
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class PayCycleMode(val label: String, val badge: String) {
    MONTHLY("Monthly Salary", "Monthly"),
    BIWEEKLY("Bi-Weekly (14d)", "Every 2 Weeks"),
    WEEKLY("Weekly (7d)", "Weekly"),
    IRREGULAR("Variable / Gig", "Variable");

    companion object {
        fun fromRaw(raw: String?): PayCycleMode =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: MONTHLY
    }
}

data class PayCycleBaseline(
    val mode: PayCycleMode = PayCycleMode.MONTHLY,
    val estimatedMonthlyInflow: Double = 0.0,
    val nextExpectedPaydayEpochMillis: Long = 0L,
    val nextExpectedPaydayDayOfMonth: Int = 1,
    val daysUntilNextPayday: Int = 0,
    val recommendedVolatilityCushion: Double = 0.0,
    val isVariableIncome: Boolean = false,
    val expectedSalaryDayOfMonth: Int = nextExpectedPaydayDayOfMonth
)

data class DailyLiquiditySnapshot(
    val dayOffset: Int,
    val dateEpochMillis: Long,
    val dateLabel: String,
    val totalLiquidBalance: Double,
    val operatingBalance: Double,
    val commitmentsBalance: Double,
    val fortressBalance: Double,
    val lowestAccountName: String,
    val dailyNetDelta: Double,
    val scheduledEventSummary: String? = null
)

data class AccountMabRadar(
    val accountName: String,
    val accountType: String,
    val currentBalance: Double,
    val minBalance: Double,
    val lowestProjectedBalance: Double,
    val lowestBalanceDateMillis: Long,
    val lowestBalanceDayOffset: Int,
    val firstBreachDateMillis: Long?,
    val firstBreachDayOffset: Int?,
    val shortfallToSafeMab: Double,
    val triggeringEventTitle: String? = null
)

data class CashflowTwinProjection(
    val horizonDays: Int = 90,
    val dailySnapshots: List<DailyLiquiditySnapshot> = emptyList(),
    val accountRadars: List<AccountMabRadar> = emptyList(),
    val earliestMabWarning: AccountMabRadar? = null,
    val payCycleBaseline: PayCycleBaseline = PayCycleBaseline(),
    val projectedMinLiquid: Double = 0.0,
    val projectedEndLiquid: Double = 0.0
)

data class SmartContextPreset(
    val id: String,
    val title: String,
    val category: String,
    val subcategory: String,
    val accountName: String,
    val type: TransactionType,
    val suggestedAmount: Double,
    val usageCount: Int,
    val reasonTag: String
)

/**
 * Pure JVM engine powering the Cashflow Digital Twin (90-day daily balance simulation,
 * early MAB breach radar, variable/bi-weekly/weekly pay cycles, and 2-second smart presets).
 */
object CashflowDigitalTwinEngine {

    private val shortDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM", Locale.US)

    fun computePayCycleBaseline(
        profile: UserProfile,
        allTxs: List<TransactionEntity>,
        currentCycleBills: List<FixedBillEntity>,
        monthlyBurnEstimate: Double,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): PayCycleBaseline {
        val mode = PayCycleMode.fromRaw(profile.payCycleType)
        val personalInflows = allTxs.filter {
            it.type == TransactionType.INCOME &&
                !TransactionClassifier.isNonPersonalInflow(it) &&
                it.amount > 0.0
        }.sortedByDescending { it.date }

        val salaryTxs = personalInflows.filter(TransactionClassifier::isBaseSalary)
        val latestPayTx = salaryTxs.firstOrNull() ?: personalInflows.firstOrNull()

        val salaryBills = currentCycleBills.filter { TransactionClassifier.isBaseSalary(it) }
        val configuredBillSalary = salaryBills.firstOrNull()?.amount?.takeIf { it > 0.0 } ?: 0.0
        val expectedSalaryDay = salaryBills.firstOrNull()?.dueDay?.coerceIn(1, 31)
            ?: latestPayTx?.let { Instant.ofEpochMilli(it.date).atZone(zoneId).dayOfMonth }
            ?: 1

        val trailing90StartMs = today.minusDays(90).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val trailing90Sum = personalInflows.filter { it.date >= trailing90StartMs }.sumOf { it.amount }
        val autoSmoothedMonthly = if (trailing90Sum > 0.0) trailing90Sum / 3.0 else 0.0

        val baseSalaryAmt = profile.baseMonthlyIncome.takeIf { it > 0.0 }
            ?: configuredBillSalary.takeIf { it > 0.0 }
            ?: (latestPayTx?.amount ?: 0.0)

        return when (mode) {
            PayCycleMode.MONTHLY -> {
                val thisMonthYm = YearMonth.from(today)
                val clampedThisMonth = min(expectedSalaryDay, thisMonthYm.lengthOfMonth())
                val candidateThisMonth = thisMonthYm.atDay(clampedThisMonth)
                val paidThisMonth = salaryTxs.any { it.year == today.year && it.month == today.monthValue } ||
                    salaryBills.any { it.isPaid }
                val nextPayday = if (!paidThisMonth && !candidateThisMonth.isBefore(today)) {
                    candidateThisMonth
                } else {
                    val nextYm = thisMonthYm.plusMonths(1)
                    nextYm.atDay(min(expectedSalaryDay, nextYm.lengthOfMonth()))
                }
                val daysAway = ChronoUnit.DAYS.between(today, nextPayday).toInt().coerceAtLeast(0)
                PayCycleBaseline(
                    mode = mode,
                    estimatedMonthlyInflow = baseSalaryAmt,
                    nextExpectedPaydayEpochMillis = nextPayday.atStartOfDay(zoneId).toInstant().toEpochMilli(),
                    nextExpectedPaydayDayOfMonth = nextPayday.dayOfMonth,
                    daysUntilNextPayday = daysAway,
                    recommendedVolatilityCushion = 0.0,
                    isVariableIncome = false,
                    expectedSalaryDayOfMonth = expectedSalaryDay
                )
            }
            PayCycleMode.BIWEEKLY, PayCycleMode.WEEKLY -> {
                val cadenceDays = if (mode == PayCycleMode.BIWEEKLY) 14L else 7L
                val anchorDate = latestPayTx?.let {
                    Instant.ofEpochMilli(it.date).atZone(zoneId).toLocalDate()
                } ?: today.withDayOfMonth(min(expectedSalaryDay, today.lengthOfMonth()))
                var nextPayday = anchorDate
                while (!nextPayday.isAfter(today)) {
                    nextPayday = nextPayday.plusDays(cadenceDays)
                }
                val perCheckAmt = profile.variableIncomeBaseline.takeIf { it > 0.0 }
                    ?: latestPayTx?.amount
                    ?: (baseSalaryAmt / if (mode == PayCycleMode.BIWEEKLY) 2.16 else 4.33)
                val monthlyEquiv = perCheckAmt * if (mode == PayCycleMode.BIWEEKLY) 2.1667 else 4.3333
                val cushionRate = if (mode == PayCycleMode.BIWEEKLY) 0.12 else 0.18
                val daysAway = ChronoUnit.DAYS.between(today, nextPayday).toInt().coerceAtLeast(0)
                PayCycleBaseline(
                    mode = mode,
                    estimatedMonthlyInflow = monthlyEquiv.coerceAtLeast(autoSmoothedMonthly),
                    nextExpectedPaydayEpochMillis = nextPayday.atStartOfDay(zoneId).toInstant().toEpochMilli(),
                    nextExpectedPaydayDayOfMonth = nextPayday.dayOfMonth,
                    daysUntilNextPayday = daysAway,
                    recommendedVolatilityCushion = max(monthlyBurnEstimate, perCheckAmt) * cushionRate,
                    isVariableIncome = true
                )
            }
            PayCycleMode.IRREGULAR -> {
                val conservativeMonthly = profile.variableIncomeBaseline.takeIf { it > 0.0 }
                    ?: (autoSmoothedMonthly * 0.85).takeIf { it > 0.0 }
                    ?: baseSalaryAmt
                val nextEstimated = today.plusDays(30)
                PayCycleBaseline(
                    mode = mode,
                    estimatedMonthlyInflow = conservativeMonthly,
                    nextExpectedPaydayEpochMillis = nextEstimated.atStartOfDay(zoneId).toInstant().toEpochMilli(),
                    nextExpectedPaydayDayOfMonth = nextEstimated.dayOfMonth,
                    daysUntilNextPayday = 30,
                    recommendedVolatilityCushion = max(monthlyBurnEstimate * 0.30, conservativeMonthly * 0.15),
                    isVariableIncome = true
                )
            }
        }
    }

    fun simulate90DayLiquidity(
        accounts: List<AccountBalanceResult>,
        allFixedBills: List<FixedBillEntity>,
        profile: UserProfile,
        allTxs: List<TransactionEntity>,
        dailyVariableBurn: Double,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        horizonDays: Int = 90
    ): CashflowTwinProjection {
        val activeAccounts = accounts.filter { !it.isArchived }
        val sysYear = today.year
        val sysMonth = today.monthValue
        val currentMonthBills = allFixedBills.filter { it.year == sysYear && it.month == sysMonth }
        val payCycle = computePayCycleBaseline(
            profile = profile,
            allTxs = allTxs,
            currentCycleBills = currentMonthBills,
            monthlyBurnEstimate = dailyVariableBurn * 30.0,
            today = today,
            zoneId = zoneId
        )

        if (activeAccounts.isEmpty()) {
            return CashflowTwinProjection(horizonDays = horizonDays, payCycleBaseline = payCycle)
        }

        val canonicalNames = activeAccounts.associateBy { it.accountName.trim().lowercase(Locale.ROOT) }
        val balances = activeAccounts.associate { it.accountName to it.currentBalance }.toMutableMap()
        val lowestBal = activeAccounts.associate { it.accountName to it.currentBalance }.toMutableMap()
        val lowestDayOffset = activeAccounts.associate { it.accountName to 0 }.toMutableMap()
        val lowestEvent = mutableMapOf<String, String?>()
        val firstBreachDay = activeAccounts.associate { acc ->
            acc.accountName to (if (acc.minBalance > 0.0 && acc.currentBalance < acc.minBalance) 0 else null)
        }.toMutableMap<String, Int?>()

        // Determine primary Operating account to absorb daily lifestyle spend & variable pay inflows
        val primaryOperatingName = activeAccounts
            .filter {
                it.accountType.equals("Operating", ignoreCase = true) ||
                    it.accountType.equals("Cash", ignoreCase = true)
            }
            .maxByOrNull { it.currentBalance }?.accountName
            ?: activeAccounts.maxByOrNull { it.currentBalance }?.accountName

        // Build template recurring bills from most recent active bills (or current month)
        val templateBills = allFixedBills
            .sortedWith(compareByDescending<FixedBillEntity> { it.year * 12 + it.month }.thenByDescending { it.id })
            .distinctBy { fixedBillRolloverSignature(it) }

        val hasBaseSalaryBill = templateBills.any { TransactionClassifier.isBaseSalary(it) }

        // Pre-index scheduled bill events onto dates within [today .. today + horizonDays]
        val endDate = today.plusDays(horizonDays.toLong())
        val eventsByDate = mutableMapOf<LocalDate, MutableList<FixedBillEntity>>()

        fun addEventOnDate(date: LocalDate, bill: FixedBillEntity) {
            eventsByDate.getOrPut(date) { mutableListOf() }.add(bill)
        }

        // Current month: unpaid upcoming or overdue-pending bills (skip BaseSalary rows on non-monthly cycles to avoid double-count)
        currentMonthBills.filter {
            !it.isPaid && (payCycle.mode == PayCycleMode.MONTHLY || !TransactionClassifier.isBaseSalary(it))
        }.forEach { bill ->
            val ym = YearMonth.of(sysYear, sysMonth)
            val dueDom = (bill.dueDay ?: today.dayOfMonth).coerceIn(1, ym.lengthOfMonth())
            val rawDate = ym.atDay(dueDom)
            val effectiveDate = if (rawDate.isBefore(today)) today.plusDays(1) else rawDate
            if (!effectiveDate.isAfter(endDate)) {
                addEventOnDate(effectiveDate, bill)
            }
        }

        // Subsequent months within horizon from recurring templates
        val suppressedCheck = templateBills.filter {
            it.amount > 0.0 &&
                (payCycle.mode == PayCycleMode.MONTHLY || !TransactionClassifier.isBaseSalary(it))
        }
        var monthCursor = YearMonth.from(today).plusMonths(1)
        while (!monthCursor.atDay(1).isAfter(endDate)) {
            suppressedCheck.forEach { bill ->
                val dueDom = (bill.dueDay ?: 1).coerceIn(1, monthCursor.lengthOfMonth())
                val dueDate = monthCursor.atDay(dueDom)
                if (!dueDate.isAfter(endDate)) {
                    addEventOnDate(dueDate, bill)
                }
            }
            monthCursor = monthCursor.plusMonths(1)
        }

        // Inject synthetic pay inflows if user has configured base/variable salary without a Base Salary FixedBill,
        // or when on BIWEEKLY / WEEKLY / IRREGULAR cycles.
        if (payCycle.estimatedMonthlyInflow > 0.0 &&
            (payCycle.mode != PayCycleMode.MONTHLY || !hasBaseSalaryBill) &&
            primaryOperatingName != null
        ) {
            var payDate = Instant.ofEpochMilli(payCycle.nextExpectedPaydayEpochMillis).atZone(zoneId).toLocalDate()
            val stepDays = when (payCycle.mode) {
                PayCycleMode.WEEKLY -> 7L
                PayCycleMode.BIWEEKLY -> 14L
                PayCycleMode.MONTHLY, PayCycleMode.IRREGULAR -> 30L
            }
            val perCycleAmt = when (payCycle.mode) {
                PayCycleMode.WEEKLY -> payCycle.estimatedMonthlyInflow / 4.3333
                PayCycleMode.BIWEEKLY -> payCycle.estimatedMonthlyInflow / 2.1667
                PayCycleMode.MONTHLY, PayCycleMode.IRREGULAR -> payCycle.estimatedMonthlyInflow
            }
            while (!payDate.isAfter(endDate)) {
                if (!payDate.isBefore(today.plusDays(1))) {
                    addEventOnDate(
                        payDate,
                        FixedBillEntity(
                            title = "${payCycle.mode.badge} Inflow",
                            amount = perCycleAmt,
                            category = TransactionClassifier.SALARY_CATEGORY,
                            subcategory = TransactionClassifier.BASE_SALARY_SUBCATEGORY,
                            accountName = primaryOperatingName,
                            type = TransactionType.INCOME,
                            dueDay = payDate.dayOfMonth,
                            month = payDate.monthValue,
                            year = payDate.year
                        )
                    )
                }
                payDate = if (payCycle.mode == PayCycleMode.MONTHLY) {
                    val nextYm = YearMonth.from(payDate).plusMonths(1)
                    val anchorDom = payCycle.expectedSalaryDayOfMonth.coerceIn(1, 31)
                    nextYm.atDay(min(anchorDom, nextYm.lengthOfMonth()))
                } else {
                    payDate.plusDays(stepDays)
                }
            }
        }

        fun sumByTier(tier: String): Double = activeAccounts
            .filter { it.accountType.equals(tier, ignoreCase = true) }
            .sumOf { balances[it.accountName] ?: 0.0 }

        val snapshots = ArrayList<DailyLiquiditySnapshot>(horizonDays + 1)
        val initialTotal = activeAccounts.sumOf { balances[it.accountName] ?: 0.0 }
        val minAccInitial = activeAccounts.minByOrNull { balances[it.accountName] ?: 0.0 }?.accountName.orEmpty()
        snapshots.add(
            DailyLiquiditySnapshot(
                dayOffset = 0,
                dateEpochMillis = today.atStartOfDay(zoneId).toInstant().toEpochMilli(),
                dateLabel = shortDateFormatter.format(today),
                totalLiquidBalance = initialTotal,
                operatingBalance = sumByTier("Operating") + sumByTier("Cash"),
                commitmentsBalance = sumByTier("Commitments"),
                fortressBalance = sumByTier("Fortress"),
                lowestAccountName = minAccInitial,
                dailyNetDelta = 0.0
            )
        )

        val cleanDailyBurn = dailyVariableBurn.coerceAtLeast(0.0)
        var prevTotal = initialTotal

        for (day in 1..horizonDays) {
            val dDate = today.plusDays(day.toLong())
            val dayEvents = eventsByDate[dDate].orEmpty()
            val notableEvents = mutableListOf<String>()

            if (cleanDailyBurn > 0.0 && primaryOperatingName != null) {
                balances[primaryOperatingName] = (balances[primaryOperatingName] ?: 0.0) - cleanDailyBurn
            }

            dayEvents.forEach { bill ->
                val isCorpReimb = bill.type == TransactionType.CORPORATE &&
                    TransactionClassifier.REIMBURSEMENT_CATEGORIES.any { it.equals(bill.category.trim(), ignoreCase = true) }
                val fromKey = canonicalNames[bill.accountName.trim().lowercase(Locale.ROOT)]?.accountName
                val toKey = bill.toAccountName?.let { canonicalNames[it.trim().lowercase(Locale.ROOT)]?.accountName }

                when {
                    bill.type == TransactionType.INCOME || isCorpReimb -> {
                        if (fromKey != null) {
                            balances[fromKey] = (balances[fromKey] ?: 0.0) + bill.amount
                            notableEvents.add("+${bill.title}")
                        }
                    }
                    bill.type == TransactionType.TRANSFER -> {
                        if (fromKey != null) {
                            balances[fromKey] = (balances[fromKey] ?: 0.0) - bill.amount
                            notableEvents.add("${bill.title} ->")
                        }
                        if (toKey != null) {
                            balances[toKey] = (balances[toKey] ?: 0.0) + bill.amount
                        }
                    }
                    else -> {
                        if (fromKey != null) {
                            balances[fromKey] = (balances[fromKey] ?: 0.0) - bill.amount
                            notableEvents.add("-${bill.title}")
                        }
                    }
                }
            }

            // Update account lows & MAB breach trackers after day's settlement; attribute strictly to outflow/burn steps
            activeAccounts.forEach { acc ->
                val cur = balances[acc.accountName] ?: 0.0
                val outflowBillsToday = dayEvents.filter { bill ->
                    val isCorpReimb = bill.type == TransactionType.CORPORATE &&
                        TransactionClassifier.REIMBURSEMENT_CATEGORIES.any { it.equals(bill.category.trim(), ignoreCase = true) }
                    bill.type != TransactionType.INCOME && !isCorpReimb &&
                        bill.accountName.trim().equals(acc.accountName.trim(), ignoreCase = true)
                }
                val triggerTitle = outflowBillsToday.maxByOrNull { it.amount }?.title ?: "Daily lifestyle burn"

                if (cur < (lowestBal[acc.accountName] ?: cur)) {
                    lowestBal[acc.accountName] = cur
                    lowestDayOffset[acc.accountName] = day
                    lowestEvent[acc.accountName] = triggerTitle
                }
                if (acc.minBalance > 0.0 && cur < acc.minBalance && firstBreachDay[acc.accountName] == null) {
                    firstBreachDay[acc.accountName] = day
                    if (lowestEvent[acc.accountName] == null) {
                        lowestEvent[acc.accountName] = triggerTitle
                    }
                }
            }

            val dayTotal = activeAccounts.sumOf { balances[it.accountName] ?: 0.0 }
            val minAcc = activeAccounts.minByOrNull { balances[it.accountName] ?: 0.0 }?.accountName.orEmpty()
            snapshots.add(
                DailyLiquiditySnapshot(
                    dayOffset = day,
                    dateEpochMillis = dDate.atStartOfDay(zoneId).toInstant().toEpochMilli(),
                    dateLabel = shortDateFormatter.format(dDate),
                    totalLiquidBalance = dayTotal,
                    operatingBalance = sumByTier("Operating") + sumByTier("Cash"),
                    commitmentsBalance = sumByTier("Commitments"),
                    fortressBalance = sumByTier("Fortress"),
                    lowestAccountName = minAcc,
                    dailyNetDelta = dayTotal - prevTotal,
                    scheduledEventSummary = notableEvents.take(2).joinToString(", ").takeIf { it.isNotBlank() }
                )
            )
            prevTotal = dayTotal
        }

        val radars = activeAccounts.map { acc ->
            val lowOffset = lowestDayOffset[acc.accountName] ?: 0
            val lowBal = lowestBal[acc.accountName] ?: acc.currentBalance
            val breachOffset = firstBreachDay[acc.accountName]
            val lowDateMs = today.plusDays(lowOffset.toLong()).atStartOfDay(zoneId).toInstant().toEpochMilli()
            val breachDateMs = breachOffset?.let { today.plusDays(it.toLong()).atStartOfDay(zoneId).toInstant().toEpochMilli() }
            val shortfall = if (acc.minBalance > 0.0) (acc.minBalance - lowBal).coerceAtLeast(0.0) else 0.0
            AccountMabRadar(
                accountName = acc.accountName,
                accountType = acc.accountType,
                currentBalance = acc.currentBalance,
                minBalance = acc.minBalance,
                lowestProjectedBalance = lowBal,
                lowestBalanceDateMillis = lowDateMs,
                lowestBalanceDayOffset = lowOffset,
                firstBreachDateMillis = breachDateMs,
                firstBreachDayOffset = breachOffset,
                shortfallToSafeMab = shortfall,
                triggeringEventTitle = lowestEvent[acc.accountName]
            )
        }.sortedWith(
            compareBy<AccountMabRadar> { it.firstBreachDayOffset ?: Int.MAX_VALUE }
                .thenByDescending { it.shortfallToSafeMab }
        )

        val earliestWarning = radars.firstOrNull { it.firstBreachDayOffset != null && it.shortfallToSafeMab > 0.0 }
        val minLiquid = snapshots.minOfOrNull { it.totalLiquidBalance } ?: initialTotal
        val endLiquid = snapshots.lastOrNull()?.totalLiquidBalance ?: initialTotal

        return CashflowTwinProjection(
            horizonDays = horizonDays,
            dailySnapshots = snapshots,
            accountRadars = radars,
            earliestMabWarning = earliestWarning,
            payCycleBaseline = payCycle,
            projectedMinLiquid = minLiquid,
            projectedEndLiquid = endLiquid
        )
    }

    fun computeContextSmartPresetsPerType(
        allTxs: List<TransactionEntity>,
        activeAccountNames: Set<String>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        limitPerType: Int = 3
    ): List<SmartContextPreset> {
        val standardTypes = listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.ASSET)
        val combined = mutableListOf<SmartContextPreset>()
        standardTypes.forEach { txType ->
            val filtered = allTxs.filter { it.type == txType }
            combined += computeContextSmartPresets(
                allTxs = filtered,
                activeAccountNames = activeAccountNames,
                nowMillis = nowMillis,
                zoneId = zoneId,
                limit = limitPerType
            )
        }
        val corpOutlays = allTxs.filter { it.type == TransactionType.CORPORATE && TransactionClassifier.isCorporateOutlay(it) }
        val corpClaims = allTxs.filter { it.type == TransactionType.CORPORATE && TransactionClassifier.isCorporateReimbursement(it) }
        combined += computeContextSmartPresets(corpOutlays, activeAccountNames, nowMillis, zoneId, limitPerType)
        combined += computeContextSmartPresets(corpClaims, activeAccountNames, nowMillis, zoneId, limitPerType)
        return combined
    }

    /**
     * Ranks top [limit] context-aware 2-second quick-log presets using day-of-month timing,
     * time-of-day window, and historical frequency without leaving the local device.
     */
    fun computeContextSmartPresets(
        allTxs: List<TransactionEntity>,
        activeAccountNames: Set<String>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        limit: Int = 3
    ): List<SmartContextPreset> {
        val candidates = allTxs.filter {
            it.type != TransactionType.TRANSFER &&
                !TransactionClassifier.isNpaWriteOff(it) &&
                it.amount > 0.0 &&
                (activeAccountNames.isEmpty() || activeAccountNames.any { acc -> acc.equals(it.accountName, ignoreCase = true) })
        }
        if (candidates.isEmpty()) return emptyList()

        val lookbackMs = nowMillis - 120L * 86_400_000L
        val recent = candidates.filter { it.date >= lookbackMs }.ifEmpty { candidates }
        val nowZoned = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val nowLocalDate = nowZoned.toLocalDate()
        val nowDom = nowZoned.dayOfMonth
        val nowMonthLen = nowLocalDate.lengthOfMonth()
        val nowBucket = timeBucketForHour(nowZoned.hour)

        val grouped = recent.groupBy { tx ->
            val label = tx.title.trim().ifBlank { tx.subcategory.trim().ifBlank { tx.category.trim() } }
            "${tx.type.name}|||${tx.category.trim().lowercase(Locale.ROOT)}|||${tx.subcategory.trim().lowercase(Locale.ROOT)}|||${label.lowercase(Locale.ROOT)}"
        }

        val scored = grouped.entries.mapNotNull { (key, list) ->
            if (list.isEmpty()) return@mapNotNull null
            val latest = list.maxByOrNull { it.date } ?: list.first()
            val label = latest.title.trim().ifBlank { latest.subcategory.trim().ifBlank { latest.category.trim() } }
            val domHits = list.count {
                val txDate = Instant.ofEpochMilli(it.date).atZone(zoneId).toLocalDate()
                val txDom = txDate.dayOfMonth
                val txMonthLen = txDate.lengthOfMonth()
                val directDiff = abs(txDom - nowDom)
                val wrapDiff = if (txDom >= nowDom) (txMonthLen - txDom) + nowDom else (nowMonthLen - nowDom) + txDom
                min(directDiff, wrapDiff) <= 3
            }.coerceAtMost(2)
            val bucketHits = list.count {
                timeBucketForHour(Instant.ofEpochMilli(it.date).atZone(zoneId).hour) == nowBucket
            }.coerceAtMost(2)
            val latestLocalDate = Instant.ofEpochMilli(latest.date).atZone(zoneId).toLocalDate()
            val daysAgo = ChronoUnit.DAYS.between(latestLocalDate, nowLocalDate).coerceAtLeast(0L)
            val recencyBoost = when {
                daysAgo <= 1L -> 10.0
                daysAgo <= 3L -> 7.0
                daysAgo <= 7L -> 4.5
                daysAgo <= 21L -> 2.0
                else -> 0.5
            }
            val score = (list.size * 2.0) + (domHits * 2.5) + (bucketHits * 1.8) + recencyBoost
            val reason = when {
                daysAgo == 0L -> "Today"
                daysAgo <= 3L -> "Recent"
                domHits > 0 && nowDom <= 10 -> "Early-month cycle"
                domHits > 0 -> "Monthly timing"
                bucketHits > 0 -> "${nowBucket.label} habit"
                else -> "Frequent (${list.size}×)"
            }
            val medianAmt = list.map { it.amount }.sorted().let { sorted -> sorted[sorted.size / 2] }
            Triple(
                score,
                latest.date,
                SmartContextPreset(
                    id = key,
                    title = label,
                    category = latest.category,
                    subcategory = latest.subcategory,
                    accountName = latest.accountName,
                    type = latest.type,
                    suggestedAmount = medianAmt,
                    usageCount = list.size,
                    reasonTag = reason
                )
            )
        }.sortedWith(
            compareByDescending<Triple<Double, Long, SmartContextPreset>> { it.first }
                .thenByDescending { it.second }
        )

        val top = scored.take(limit)
        val mostRecent = scored.maxByOrNull { it.second }
        val finalPresets = if (limit > 0 && mostRecent != null) {
            val isVeryRecent = mostRecent.third.reasonTag == "Today" || mostRecent.third.reasonTag == "Recent"
            when {
                isVeryRecent -> listOf(mostRecent) + top.filter { it.third.id != mostRecent.third.id }.take((limit - 1).coerceAtLeast(0))
                top.none { it.third.id == mostRecent.third.id } -> top.dropLast(1) + mostRecent
                else -> top
            }
        } else {
            top
        }
        return finalPresets.map { it.third }
    }

    private enum class DayTimeBucket(val label: String) {
        MORNING("Morning"),
        AFTERNOON("Afternoon"),
        EVENING("Evening"),
        LATE("Night")
    }

    private fun timeBucketForHour(hour: Int): DayTimeBucket = when (hour) {
        in 5..11 -> DayTimeBucket.MORNING
        in 12..16 -> DayTimeBucket.AFTERNOON
        in 17..22 -> DayTimeBucket.EVENING
        else -> DayTimeBucket.LATE
    }
}
