package com.example.myfin.domain

import com.example.myfin.data.DebtHoldingUiModel
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class DebtSimPoint(
    val monthIndex: Int,
    val baselineRemaining: Double,
    val acceleratedRemaining: Double
)

data class DebtPrepaymentSimulation(
    val initialPrincipal: Double = 0.0,
    val baselineMonths: Int = 0,
    val acceleratedMonths: Int = 0,
    val monthsSaved: Int = 0,
    val baselineTotalInterest: Double = 0.0,
    val acceleratedTotalInterest: Double = 0.0,
    val interestSaved: Double = 0.0,
    val baselineDebtFreeLabel: String = "Paid Off",
    val acceleratedDebtFreeLabel: String = "Paid Off",
    val points: List<DebtSimPoint> = emptyList(),
    val isConverged: Boolean = true
)

data class FreedomYearPoint(
    val yearIndex: Int,
    val calendarYear: Int,
    val nominalCorpus: Double,
    val realCorpusTodayValue: Double,
    val freedomTargetTodayValue: Double
)

data class FreedomRunwaySimulation(
    val freedomTargetTodayValue: Double = 0.0,
    val yearsToFreedom: Int? = null,
    val freedomYear: Int? = null,
    val projectedEndNominal: Double = 0.0,
    val projectedEndReal: Double = 0.0,
    val points: List<FreedomYearPoint> = emptyList()
)

/**
 * Pure JVM financial math engine for the Freedom Engine:
 * - Multi-debt prepayment & avalanche/snowball amortization simulator
 * - Step-up SIP & inflation-adjusted Financial Freedom Runway
 * - Newton-Raphson annualized XIRR solver
 */
object FreedomSimulatorEngine {

    private const val MAX_AMORTIZATION_MONTHS = 360
    private val ymFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US)

    private data class SimScheduleResult(
        val months: Int,
        val totalInterest: Double,
        val monthlyTotals: List<Double>,
        val converged: Boolean
    )

    fun simulateDebtPrepayment(
        debts: List<DebtHoldingUiModel>,
        annualInterestRatePct: Double,
        extraMonthlyPayment: Double,
        oneTimeLumpSum: Double = 0.0,
        startYearMonth: YearMonth = YearMonth.now(),
        avalancheOrder: Boolean = true
    ): DebtPrepaymentSimulation {
        val activeDebts = debts.filter { !it.entity.isArchived && it.remainingAmount > 0.01 }
        if (activeDebts.isEmpty()) {
            return DebtPrepaymentSimulation()
        }

        val initialPrincipal = activeDebts.sumOf { it.remainingAmount }
        val monthlyRate = (annualInterestRatePct.coerceIn(0.0, 60.0) / 100.0) / 12.0

        // Order debts: Avalanche targets Credit Card / smallest-rate fallback -> highest principal/credit-card priority,
        // Snowball targets smallest balance first for fastest psychological win.
        val orderedTemplate = if (avalancheOrder) {
            activeDebts.sortedWith(
                compareByDescending<DebtHoldingUiModel> {
                    if (it.entity.debtType.contains("Credit Card", ignoreCase = true)) 1 else 0
                }.thenByDescending { it.remainingAmount }
            )
        } else {
            activeDebts.sortedBy { it.remainingAmount }
        }

        val baseSchedule = runAmortization(
            orderedDebts = orderedTemplate,
            monthlyRate = monthlyRate,
            extraMonthly = 0.0,
            oneTimeLumpSum = 0.0
        )
        val accelSchedule = runAmortization(
            orderedDebts = orderedTemplate,
            monthlyRate = monthlyRate,
            extraMonthly = extraMonthlyPayment.coerceAtLeast(0.0),
            oneTimeLumpSum = oneTimeLumpSum.coerceAtLeast(0.0)
        )

        val effectiveBaseForSavings = if (!baseSchedule.converged && accelSchedule.converged && baseSchedule.monthlyTotals.size < accelSchedule.monthlyTotals.size) {
            runAmortization(
                orderedDebts = orderedTemplate,
                monthlyRate = monthlyRate,
                extraMonthly = 0.0,
                oneTimeLumpSum = 0.0,
                maxMonthsOverride = accelSchedule.months.coerceAtLeast(1),
                stopOnNegativeAmortization = false
            )
        } else {
            baseSchedule
        }

        val maxLen = max(effectiveBaseForSavings.monthlyTotals.size, accelSchedule.monthlyTotals.size)
        val points = (0 until maxLen).map { mIdx ->
            DebtSimPoint(
                monthIndex = mIdx,
                baselineRemaining = effectiveBaseForSavings.monthlyTotals.getOrElse(mIdx) { 0.0 },
                acceleratedRemaining = accelSchedule.monthlyTotals.getOrElse(mIdx) { 0.0 }
            )
        }

        val baseFreeLabel = if (baseSchedule.converged) {
            ymFormatter.format(startYearMonth.plusMonths(baseSchedule.months.toLong()))
        } else "30y+"
        val accelFreeLabel = if (accelSchedule.converged) {
            ymFormatter.format(startYearMonth.plusMonths(accelSchedule.months.toLong()))
        } else "30y+"

        val effectiveBaseMonths = if (baseSchedule.converged) {
            baseSchedule.months
        } else if (accelSchedule.converged) {
            MAX_AMORTIZATION_MONTHS
        } else {
            baseSchedule.months
        }
        val effectiveBaseInterest = if (!baseSchedule.converged && accelSchedule.converged) {
            effectiveBaseForSavings.totalInterest
        } else {
            baseSchedule.totalInterest
        }

        return DebtPrepaymentSimulation(
            initialPrincipal = initialPrincipal,
            baselineMonths = baseSchedule.months,
            acceleratedMonths = accelSchedule.months,
            monthsSaved = (effectiveBaseMonths - accelSchedule.months).coerceAtLeast(0),
            baselineTotalInterest = effectiveBaseInterest,
            acceleratedTotalInterest = accelSchedule.totalInterest,
            interestSaved = (effectiveBaseInterest - accelSchedule.totalInterest).coerceAtLeast(0.0),
            baselineDebtFreeLabel = baseFreeLabel,
            acceleratedDebtFreeLabel = accelFreeLabel,
            points = points,
            isConverged = baseSchedule.converged && accelSchedule.converged
        )
    }

    private fun runAmortization(
        orderedDebts: List<DebtHoldingUiModel>,
        monthlyRate: Double,
        extraMonthly: Double,
        oneTimeLumpSum: Double,
        maxMonthsOverride: Int = MAX_AMORTIZATION_MONTHS,
        stopOnNegativeAmortization: Boolean = true
    ): SimScheduleResult {
        val principals = orderedDebts.map { it.remainingAmount }.toDoubleArray()
        val baseEmis = orderedDebts.map { model ->
            val rem = model.remainingAmount
            val minDefault = max(rem * monthlyRate * 1.25 + 1.0, min(rem, max(rem / 24.0, 500.0)))
            model.entity.monthlyEmi.takeIf { it > 0.0 } ?: minDefault
        }.toDoubleArray()

        // Apply upfront one-time lump sum across priority order
        var lumpLeft = oneTimeLumpSum
        for (i in principals.indices) {
            if (lumpLeft <= 0.0) break
            val applied = min(principals[i], lumpLeft)
            principals[i] -= applied
            lumpLeft -= applied
        }

        val trajectory = mutableListOf(principals.sum())
        var totalInterest = 0.0
        var months = 0

        val totalMinPaymentBudget = baseEmis.sum() + extraMonthly
        var converged = true

        val horizonMonths = maxMonthsOverride.coerceIn(1, MAX_AMORTIZATION_MONTHS)
        while (principals.sum() > 0.01 && months < horizonMonths) {
            months++
            var availableExtra = extraMonthly

            // Accrue monthly interest and pay each debt's base EMI (rolling freed EMIs into extra pool)
            for (i in principals.indices) {
                if (principals[i] <= 0.01) {
                    availableExtra += baseEmis[i]
                    principals[i] = 0.0
                    continue
                }
                val interest = principals[i] * monthlyRate
                totalInterest += interest
                val dueWithInterest = principals[i] + interest
                val paid = min(dueWithInterest, baseEmis[i])
                principals[i] = (dueWithInterest - paid).coerceAtLeast(0.0)
                if (paid < baseEmis[i]) {
                    availableExtra += (baseEmis[i] - paid)
                }
            }

            // Cascade leftover extra payment across remaining active debts
            for (i in principals.indices) {
                if (availableExtra <= 0.0) break
                if (principals[i] <= 0.01) continue
                val applied = min(principals[i], availableExtra)
                principals[i] -= applied
                availableExtra -= applied
            }

            val totalRem = principals.sum()
            trajectory.add(totalRem)

            // Guard against negative/flat amortization stalling until 360 months if total interest exceeds budget
            if (stopOnNegativeAmortization && months == 1 && totalRem > trajectory.first() && totalMinPaymentBudget <= principals.sum() * monthlyRate) {
                converged = false
                break
            }
        }
        if (principals.sum() > 0.05) converged = false

        return SimScheduleResult(
            months = months,
            totalInterest = totalInterest,
            monthlyTotals = trajectory,
            converged = converged
        )
    }

    fun simulateFreedomRunway(
        currentPortfolio: Double,
        liquidReserves: Double,
        monthlySip: Double,
        annualReturnPct: Double,
        annualStepUpPct: Double,
        annualInflationPct: Double,
        horizonYears: Int = 20,
        monthlyLifestyleBurn: Double = 0.0,
        startYear: Int = YearMonth.now().year
    ): FreedomRunwaySimulation {
        val clampedHorizon = horizonYears.coerceIn(1, 40)
        val monthlyReturn = (annualReturnPct.coerceIn(0.0, 40.0) / 100.0) / 12.0
        val stepUpFactor = 1.0 + (annualStepUpPct.coerceIn(0.0, 50.0) / 100.0)
        val inflationRate = annualInflationPct.coerceIn(0.0, 20.0) / 100.0

        val fiTargetToday = if (monthlyLifestyleBurn > 0.0) monthlyLifestyleBurn * 12.0 * 25.0 else 0.0

        var corpus = (currentPortfolio + liquidReserves).coerceAtLeast(0.0)
        var currentSip = monthlySip.coerceAtLeast(0.0)
        var yearsToFreedom: Int? = if (fiTargetToday > 0.0 && corpus >= fiTargetToday) 0 else null

        val points = ArrayList<FreedomYearPoint>(clampedHorizon + 1)
        points.add(
            FreedomYearPoint(
                yearIndex = 0,
                calendarYear = startYear,
                nominalCorpus = corpus,
                realCorpusTodayValue = corpus,
                freedomTargetTodayValue = fiTargetToday
            )
        )

        for (year in 1..clampedHorizon) {
            for (m in 1..12) {
                corpus = corpus * (1.0 + monthlyReturn) + currentSip
            }
            val discount = (1.0 + inflationRate).pow(year.toDouble())
            val realVal = if (discount > 0.0) corpus / discount else corpus
            if (fiTargetToday > 0.0 && yearsToFreedom == null && realVal >= fiTargetToday) {
                yearsToFreedom = year
            }
            points.add(
                FreedomYearPoint(
                    yearIndex = year,
                    calendarYear = startYear + year,
                    nominalCorpus = corpus,
                    realCorpusTodayValue = realVal,
                    freedomTargetTodayValue = fiTargetToday
                )
            )
            currentSip *= stepUpFactor
        }

        val last = points.last()
        return FreedomRunwaySimulation(
            freedomTargetTodayValue = fiTargetToday,
            yearsToFreedom = yearsToFreedom,
            freedomYear = yearsToFreedom?.let { startYear + it },
            projectedEndNominal = last.nominalCorpus,
            projectedEndReal = last.realCorpusTodayValue,
            points = points
        )
    }

    /**
     * Computes annualized Extended Internal Rate of Return (XIRR) using Newton-Raphson iteration
     * on `(epochMillis, signedAmount)` cashflows (negative = contribution, positive = current value/payout).
     */
    fun computeXirrAnnualized(cashFlows: List<Pair<Long, Double>>): Double? {
        if (cashFlows.size < 2) return null
        val sorted = cashFlows.sortedBy { it.first }
        val hasPos = sorted.any { it.second > 0.0 }
        val hasNeg = sorted.any { it.second < 0.0 }
        if (!hasPos || !hasNeg) return null

        val t0 = sorted.first().first
        if (sorted.last().first <= t0) return null
        val yearFractions = sorted.map { (ts, _) -> (ts - t0).toDouble() / (365.0 * 86_400_000.0) }
        val amounts = sorted.map { it.second }
        val scale = amounts.sumOf { abs(it) }.coerceAtLeast(1.0)
        val npvTol = max(1e-6, scale * 1e-9)

        var rate = 0.12
        for (iter in 0 until 60) {
            var npv = 0.0
            var dNpv = 0.0
            val base = 1.0 + rate
            if (base <= 0.0001) return null
            for (i in amounts.indices) {
                val t = yearFractions[i]
                val factor = base.pow(t)
                if (!factor.isFinite() || factor == 0.0) return null
                npv += amounts[i] / factor
                if (t != 0.0) {
                    dNpv -= t * amounts[i] / (factor * base)
                }
            }
            if (abs(npv) < npvTol) return (rate * 100.0).coerceIn(-99.9, 500.0)
            if (abs(dNpv) < 1e-10) return null
            val nextRate = rate - (npv / dNpv)
            if (!nextRate.isFinite()) return null
            rate = nextRate.coerceIn(-0.99, 5.0)
        }
        return null
    }
}
