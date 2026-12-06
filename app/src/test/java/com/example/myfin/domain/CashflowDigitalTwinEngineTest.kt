package com.example.myfin.domain

import com.example.myfin.data.AccountBalanceResult
import com.example.myfin.data.FixedBillEntity
import com.example.myfin.data.TransactionEntity
import com.example.myfin.data.TransactionType
import com.example.myfin.data.TransferSubtype
import com.example.myfin.data.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CashflowDigitalTwinEngineTest {

    private val zone: ZoneId = ZoneId.of("UTC")

    private fun epochOf(date: LocalDate): Long =
        date.atStartOfDay(zone).plusHours(10).toInstant().toEpochMilli()

    @Test
    fun `simulate90DayLiquidity flags early MAB breach on upcoming bill before payday`() {
        val today = LocalDate.of(2026, 4, 2)
        val accounts = listOf(
            AccountBalanceResult(
                accountName = "Operating Bank",
                startingBalance = 12_000.0,
                accountType = "Operating",
                minBalance = 5_000.0,
                currentBalance = 12_000.0
            ),
            AccountBalanceResult(
                accountName = "Fortress Vault",
                startingBalance = 100_000.0,
                accountType = "Fortress",
                minBalance = 0.0,
                currentBalance = 100_000.0
            )
        )
        val rentBill = FixedBillEntity(
            id = 10L,
            title = "Apartment Rent",
            amount = 9_500.0,
            category = "Fixed Obligations",
            subcategory = "Rent",
            accountName = "Operating Bank",
            type = TransactionType.EXPENSE,
            isPaid = false,
            dueDay = 5,
            month = 4,
            year = 2026
        )
        val profile = UserProfile(
            baseMonthlyIncome = 80_000.0,
            payCycleType = "MONTHLY"
        )

        val projection = CashflowDigitalTwinEngine.simulate90DayLiquidity(
            accounts = accounts,
            allFixedBills = listOf(rentBill),
            profile = profile,
            allTxs = emptyList(),
            dailyVariableBurn = 200.0,
            today = today,
            zoneId = zone,
            horizonDays = 90
        )

        assertEquals(91, projection.dailySnapshots.size)
        assertNotNull("Expected early MAB breach warning on Operating Bank", projection.earliestMabWarning)
        val warning = projection.earliestMabWarning!!
        assertEquals("Operating Bank", warning.accountName)
        assertTrue("Shortfall should exceed zero", warning.shortfallToSafeMab > 0.0)
        assertTrue(
            "Earliest breach should occur on or before rent due date (+3 days)",
            (warning.firstBreachDayOffset ?: Int.MAX_VALUE) <= 3
        )
    }

    @Test
    fun `simulate90DayLiquidity moves balance cleanly across vaults on recurring sweep`() {
        val today = LocalDate.of(2026, 4, 1)
        val accounts = listOf(
            AccountBalanceResult(
                accountName = "Operating Bank",
                startingBalance = 50_000.0,
                accountType = "Operating",
                minBalance = 5_000.0,
                currentBalance = 50_000.0
            ),
            AccountBalanceResult(
                accountName = "Commitments Vault",
                startingBalance = 10_000.0,
                accountType = "Commitments",
                minBalance = 2_000.0,
                currentBalance = 10_000.0
            )
        )
        val sweepBill = FixedBillEntity(
            id = 21L,
            title = "Bills Reserve Sweep",
            amount = 20_000.0,
            category = "Vault Transfer",
            subcategory = "Bill Funding",
            accountName = "Operating Bank",
            toAccountName = "Commitments Vault",
            type = TransactionType.TRANSFER,
            isPaid = false,
            dueDay = 3,
            month = 4,
            year = 2026
        )

        val projection = CashflowDigitalTwinEngine.simulate90DayLiquidity(
            accounts = accounts,
            allFixedBills = listOf(sweepBill),
            profile = UserProfile(baseMonthlyIncome = 0.0),
            allTxs = emptyList(),
            dailyVariableBurn = 0.0,
            today = today,
            zoneId = zone,
            horizonDays = 10
        )

        assertNull(projection.earliestMabWarning)
        val day2 = projection.dailySnapshots[2] // dayOffset = 2 -> April 3
        assertEquals(30_000.0, day2.operatingBalance, 0.01)
        assertEquals(30_000.0, day2.commitmentsBalance, 0.01)
        assertEquals(60_000.0, day2.totalLiquidBalance, 0.01)
    }

    @Test
    fun `computePayCycleBaseline adapts cadence and recommends volatility cushion for irregular income`() {
        val today = LocalDate.of(2026, 4, 15)
        val txs = listOf(
            TransactionEntity(
                id = 1L,
                title = "Client Retainer 1",
                amount = 45_000.0,
                category = "Salary & Business",
                subcategory = "Freelance",
                accountName = "Operating Bank",
                type = TransactionType.INCOME,
                date = epochOf(today.minusDays(20)),
                month = 3,
                year = 2026
            ),
            TransactionEntity(
                id = 2L,
                title = "Client Retainer 2",
                amount = 60_000.0,
                category = "Salary & Business",
                subcategory = "Freelance",
                accountName = "Operating Bank",
                type = TransactionType.INCOME,
                date = epochOf(today.minusDays(5)),
                month = 4,
                year = 2026
            )
        )
        val profile = UserProfile(
            baseMonthlyIncome = 0.0,
            payCycleType = "IRREGULAR",
            variableIncomeBaseline = 0.0
        )

        val baseline = CashflowDigitalTwinEngine.computePayCycleBaseline(
            profile = profile,
            allTxs = txs,
            currentCycleBills = emptyList(),
            monthlyBurnEstimate = 30_000.0,
            today = today,
            zoneId = zone
        )

        assertEquals(PayCycleMode.IRREGULAR, baseline.mode)
        assertTrue(baseline.isVariableIncome)
        assertEquals(29_750.0, baseline.estimatedMonthlyInflow, 0.01)
        assertTrue(baseline.recommendedVolatilityCushion > 0.0)
        assertTrue(baseline.daysUntilNextPayday in 1..31)
    }

    @Test
    fun `computeContextSmartPresets returns top recurring non-transfer entries within time window`() {
        val nowDate = LocalDate.of(2026, 4, 15)
        val nowMillis = epochOf(nowDate)
        val txs = listOf(
            TransactionEntity(
                id = 1L,
                title = "Morning Coffee",
                amount = 280.0,
                category = "Everyday Living",
                subcategory = "Dining & Coffee",
                accountName = "Primary Bank",
                type = TransactionType.EXPENSE,
                date = epochOf(nowDate.minusDays(2)),
                month = 4,
                year = 2026
            ),
            TransactionEntity(
                id = 2L,
                title = "Morning Coffee",
                amount = 320.0,
                category = "Everyday Living",
                subcategory = "Dining & Coffee",
                accountName = "Primary Bank",
                type = TransactionType.EXPENSE,
                date = epochOf(nowDate.minusDays(9)),
                month = 4,
                year = 2026
            ),
            TransactionEntity(
                id = 3L,
                title = "Internal Transfer",
                amount = 10_000.0,
                category = "Vault Transfer",
                subcategory = "Fortress Sweep",
                accountName = "Primary Bank",
                toAccountName = "Reserve Vault",
                type = TransactionType.TRANSFER,
                transferSubtype = TransferSubtype.WEALTH_ALLOCATION,
                date = epochOf(nowDate.minusDays(1)),
                month = 4,
                year = 2026
            )
        )

        val presets = CashflowDigitalTwinEngine.computeContextSmartPresets(
            allTxs = txs,
            activeAccountNames = setOf("Primary Bank", "Reserve Vault"),
            nowMillis = nowMillis,
            zoneId = zone,
            limit = 3
        )

        assertEquals(1, presets.size)
        assertEquals("Morning Coffee", presets.first().title)
        assertEquals(320.0, presets.first().suggestedAmount, 0.01)
        assertEquals(2, presets.first().usageCount)
    }

    @Test
    fun `computeContextSmartPresetsPerType separates presets by focused transaction type`() {
        val nowDate = LocalDate.of(2026, 4, 15)
        val nowMillis = epochOf(nowDate)
        val txs = listOf(
            TransactionEntity(
                id = 1L,
                title = "Lunch Bowl",
                amount = 240.0,
                category = "Everyday Living",
                subcategory = "Dining",
                accountName = "Primary Bank",
                type = TransactionType.EXPENSE,
                date = epochOf(nowDate.minusDays(1)),
                month = 4,
                year = 2026
            ),
            TransactionEntity(
                id = 2L,
                title = "Monthly Salary",
                amount = 85_000.0,
                category = "Salary & Professional Inflow",
                subcategory = "Base Salary (Pay Slip)",
                accountName = "Primary Bank",
                type = TransactionType.INCOME,
                date = epochOf(nowDate.minusDays(5)),
                month = 4,
                year = 2026
            ),
            TransactionEntity(
                id = 3L,
                title = "Nifty 50 Index SIP",
                amount = 15_000.0,
                category = "Wealth & Investments",
                subcategory = "Mutual Fund SIP",
                accountName = "Primary Bank",
                type = TransactionType.ASSET,
                date = epochOf(nowDate.minusDays(3)),
                month = 4,
                year = 2026
            )
        )

        val presets = CashflowDigitalTwinEngine.computeContextSmartPresetsPerType(
            allTxs = txs,
            activeAccountNames = setOf("Primary Bank"),
            nowMillis = nowMillis,
            zoneId = zone
        )

        assertTrue(presets.any { it.type == TransactionType.EXPENSE && it.title == "Lunch Bowl" })
        assertTrue(presets.any { it.type == TransactionType.INCOME && it.title == "Monthly Salary" })
        assertTrue(presets.any { it.type == TransactionType.ASSET && it.title == "Nifty 50 Index SIP" })
    }
}
