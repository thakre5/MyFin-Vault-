package com.example.myfin.domain

import com.example.myfin.data.DebtEntity
import com.example.myfin.data.DebtHoldingUiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

class FreedomSimulatorEngineTest {

    private fun debtHolding(
        id: Long,
        name: String,
        principal: Double,
        emi: Double
    ) = DebtHoldingUiModel(
        entity = DebtEntity(
            id = id,
            name = name,
            debtType = "EMI",
            totalPrincipal = principal,
            manualPaidOffset = 0.0,
            monthlyEmi = emi
        ),
        linkedPaidTotal = 0.0
    )

    @Test
    fun `simulateDebtPrepayment reduces months and saves interest with extra payment`() {
        val debts = listOf(
            debtHolding(id = 1L, name = "Car Loan", principal = 200_000.0, emi = 6_000.0),
            debtHolding(id = 2L, name = "Credit Card EMI", principal = 50_000.0, emi = 2_500.0)
        )

        val sim = FreedomSimulatorEngine.simulateDebtPrepayment(
            debts = debts,
            annualInterestRatePct = 12.0,
            extraMonthlyPayment = 3_000.0,
            oneTimeLumpSum = 15_000.0,
            startYearMonth = YearMonth.of(2026, 4),
            avalancheOrder = true
        )

        assertEquals(250_000.0, sim.initialPrincipal, 0.01)
        assertTrue(sim.isConverged)
        assertTrue("Accelerated payoff must be faster", sim.acceleratedMonths < sim.baselineMonths)
        assertEquals(sim.baselineMonths - sim.acceleratedMonths, sim.monthsSaved)
        assertTrue("Interest saved must be positive", sim.interestSaved > 0.0)
        assertEquals(0.0, sim.points.last().acceleratedRemaining, 0.01)
    }

    @Test
    fun `simulateDebtPrepayment prevents runaway loop on negative amortization`() {
        val debts = listOf(
            debtHolding(id = 9L, name = "Interest Only Trap", principal = 500_000.0, emi = 1_000.0)
        )

        val sim = FreedomSimulatorEngine.simulateDebtPrepayment(
            debts = debts,
            annualInterestRatePct = 24.0, // monthly interest ~10,000 >> 1,000 EMI
            extraMonthlyPayment = 0.0,
            oneTimeLumpSum = 0.0,
            startYearMonth = YearMonth.of(2026, 4)
        )

        assertEquals(1, sim.baselineMonths)
        assertEquals("30y+", sim.baselineDebtFreeLabel)
        assertTrue(!sim.isConverged)
    }

    @Test
    fun `simulateFreedomRunway reaches 25x annual burn target with compounding and step-up SIP`() {
        val sim = FreedomSimulatorEngine.simulateFreedomRunway(
            currentPortfolio = 1_000_000.0,
            liquidReserves = 500_000.0,
            monthlySip = 40_000.0,
            annualReturnPct = 12.0,
            annualStepUpPct = 10.0,
            annualInflationPct = 6.0,
            horizonYears = 20,
            monthlyLifestyleBurn = 35_000.0,
            startYear = 2026
        )

        // 25 * 12 * 35,000 = 10,500,000 today's value FI target
        assertEquals(10_500_000.0, sim.freedomTargetTodayValue, 0.01)
        assertNotNull("Expected FI target to be crossed within 20 years", sim.yearsToFreedom)
        assertEquals(2026 + sim.yearsToFreedom!!, sim.freedomYear)
        assertEquals(21, sim.points.size)
        assertTrue(sim.projectedEndReal > sim.freedomTargetTodayValue)
    }

    @Test
    fun `simulateFreedomRunway returns null yearsToFreedom when burn target is unreachable`() {
        val sim = FreedomSimulatorEngine.simulateFreedomRunway(
            currentPortfolio = 10_000.0,
            liquidReserves = 0.0,
            monthlySip = 1_000.0,
            annualReturnPct = 6.0,
            annualStepUpPct = 0.0,
            annualInflationPct = 6.0,
            horizonYears = 5,
            monthlyLifestyleBurn = 200_000.0,
            startYear = 2026
        )

        assertNull(sim.yearsToFreedom)
        assertNull(sim.freedomYear)
    }

    @Test
    fun `computeXirrAnnualized solves standard 1-year 10 percent investment return`() {
        val t0 = ZonedDateTime.of(2025, 1, 1, 12, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli()
        val t1 = ZonedDateTime.of(2026, 1, 1, 12, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli()

        val xirr = FreedomSimulatorEngine.computeXirrAnnualized(
            listOf(
                t0 to -10_000.0,
                t1 to 11_000.0
            )
        )

        assertNotNull(xirr)
        assertTrue("Expected XIRR near 10%, got $xirr", abs(xirr!! - 10.0) < 0.15)
    }

    @Test
    fun `computeXirrAnnualized returns null when cashflows are degenerate or unconverged`() {
        val sameDay = ZonedDateTime.of(2026, 1, 1, 12, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli()
        val sameDayResult = FreedomSimulatorEngine.computeXirrAnnualized(
            listOf(sameDay to -10_000.0, sameDay to 12_000.0)
        )
        assertNull("Same-day cashflows have undefined XIRR and must return null", sameDayResult)

        // Alternating cashflows with no positive real root in [-0.99, 5.0]
        val t0 = ZonedDateTime.of(2025, 1, 1, 12, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli()
        val t1 = ZonedDateTime.of(2025, 7, 1, 12, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli()
        val t2 = ZonedDateTime.of(2026, 1, 1, 12, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli()
        val unconverged = FreedomSimulatorEngine.computeXirrAnnualized(
            listOf(t0 to -100.0, t1 to 1_000_000.0, t2 to -100.0)
        )
        assertNull("Unconverged XIRR must return null instead of fallback guess", unconverged)
    }

    @Test
    fun `simulateDebtPrepayment reports positive savings when baseline negatively amortizes but accelerated converges`() {
        val debts = listOf(
            debtHolding(id = 9L, name = "High APR Card", principal = 100_000.0, emi = 1_500.0)
        )

        val sim = FreedomSimulatorEngine.simulateDebtPrepayment(
            debts = debts,
            annualInterestRatePct = 24.0, // 2% monthly = 2,000 interest > 1,500 baseline EMI
            extraMonthlyPayment = 8_500.0, // total 10,000/mo pays off in ~12 months
            oneTimeLumpSum = 0.0,
            startYearMonth = YearMonth.of(2026, 4)
        )

        assertEquals(1, sim.baselineMonths)
        assertEquals("30y+", sim.baselineDebtFreeLabel)
        assertTrue(sim.acceleratedMonths in 10..14)
        assertTrue(sim.monthsSaved > 300)
        assertTrue("Interest saved must be positive", sim.interestSaved > 0.0)
        assertTrue("Baseline trajectory must stay positive", sim.points.last().baselineRemaining > 0.0)
    }
}
