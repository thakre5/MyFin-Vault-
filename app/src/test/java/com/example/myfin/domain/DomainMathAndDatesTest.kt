package com.example.myfin.domain

import com.example.myfin.data.BudgetPlanEntity
import com.example.myfin.data.CategoryEntity
import com.example.myfin.data.DebtEntity
import com.example.myfin.data.InvestmentEntity
import com.example.myfin.data.TransactionEntity
import com.example.myfin.data.TransactionType
import com.example.myfin.ui.CategoryPerformance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class DomainMathAndDatesTest {

    private fun tx(
        id: Long = 1L,
        title: String = "Test",
        amount: Double = 100.0,
        category: String = "Everyday Living",
        subcategory: String = "Groceries",
        type: TransactionType = TransactionType.EXPENSE,
        date: Long = 1_700_000_000_000L
    ) = TransactionEntity(
        id = id,
        title = title,
        amount = amount,
        category = category,
        subcategory = subcategory,
        accountName = "PRIMARY BANK",
        type = type,
        date = date,
        month = 11,
        year = 2026
    )

    @Test
    fun `daysBetweenLocalDates handles spring-forward DST 23-hour day accurately`() {
        val nyZone = ZoneId.of("America/New_York")
        // 2026-03-08 is US spring-forward (23-hour day). 23:30 on Mar 7 to 00:30 on Mar 9 is ~25h elapsed, 2 calendar days.
        val mar7Late = ZonedDateTime.of(2026, 3, 7, 23, 30, 0, 0, nyZone).toInstant().toEpochMilli()
        val mar9Early = ZonedDateTime.of(2026, 3, 9, 0, 30, 0, 0, nyZone).toInstant().toEpochMilli()

        assertEquals(2L, DomainMathAndDates.daysBetweenLocalDates(mar7Late, mar9Early, nyZone))

        // Same day late night to next calendar day after 1 hour = 1 calendar day ("Yesterday")
        val mar8Morning = ZonedDateTime.of(2026, 3, 8, 9, 0, 0, 0, nyZone).toInstant().toEpochMilli()
        assertEquals("Today", DomainMathAndDates.formatDateHeader(mar7Late, mar7Late, nyZone))
        assertEquals("Yesterday", DomainMathAndDates.formatDateHeader(mar7Late, mar8Morning, nyZone))
    }

    @Test
    fun `monthsRemainingCeiling rounds up fractional months and floors at 1`() {
        val now = 1_700_000_000_000L
        val fifteenDaysMs = 15L * 24L * 60L * 60L * 1000L
        val fortyDaysMs = 40L * 24L * 60L * 60L * 1000L

        assertEquals(1, DomainMathAndDates.monthsRemainingCeiling(now, now - 10_000L))
        assertEquals(1, DomainMathAndDates.monthsRemainingCeiling(now, now + fifteenDaysMs))
        assertEquals(2, DomainMathAndDates.monthsRemainingCeiling(now, now + fortyDaysMs))
    }

    @Test
    fun `escapeSqlLikeQuery escapes backslash percent and underscore`() {
        assertEquals("""100\% \_promo\\test""", DomainMathAndDates.escapeSqlLikeQuery("""100% _promo\test"""))
    }

    @Test
    fun `isProtectedSystemCategory matches case-insensitively with whitespace`() {
        val protectedSet = setOf("Salary & Professional Inflow", "Investments & Wealth")
        assertTrue(DomainMathAndDates.isProtectedSystemCategory("  salary & professional inflow ", protectedSet))
        assertFalse(DomainMathAndDates.isProtectedSystemCategory("Dining & Coffee", protectedSet))
    }

    @Test
    fun `resolveFriendLoanName strips known prefixes cleanly`() {
        assertEquals("Rahul", DomainMathAndDates.resolveFriendLoanName(tx(title = "Lent to Rahul")))
        assertEquals("Priya", DomainMathAndDates.resolveFriendLoanName(tx(title = "Loan Payback from Priya")))
        assertEquals("Amit", DomainMathAndDates.resolveFriendLoanName(tx(title = "NPA Write-off - Amit")))
        assertEquals("Amit", DomainMathAndDates.resolveFriendLoanName(tx(title = "NPA Write-off - Lent to Amit")))
        assertEquals("General Friend Loans", DomainMathAndDates.resolveFriendLoanName(tx(title = "General")))
    }

    @Test
    fun `aggregateFriendLoans prevents overpayment to one friend from reducing another debt`() {
        val txs = listOf(
            // Rahul borrowed 1000 and paid back 1500 (500 overpayment)
            tx(id = 1, title = "Rahul", amount = 1000.0, subcategory = "Personal Loans Given", type = TransactionType.ASSET),
            tx(id = 2, title = "Rahul", amount = 1500.0, subcategory = "Loan Paybacks Received", type = TransactionType.INCOME),
            // Neha still owes 2000
            tx(id = 3, title = "Neha", amount = 2000.0, subcategory = "Personal Loans Given", type = TransactionType.ASSET)
        )

        val (totalCollectible, models) = DomainMathAndDates.aggregateFriendLoans(txs, initialFriendLoansReceivable = 0.0)
        assertEquals(2000.0, totalCollectible, 0.01)
        assertEquals(0.0, models.first { it.name == "Rahul" }.pendingAmount, 0.01)
        assertEquals(2000.0, models.first { it.name == "Neha" }.pendingAmount, 0.01)

        // Pre-MyFin opening receivable remains strictly separate from live friend overpayments and only combines in total
        val (withOpeningTotal, withOpeningModels) = DomainMathAndDates.aggregateFriendLoans(txs, initialFriendLoansReceivable = 1200.0)
        assertEquals(3200.0, withOpeningTotal, 0.01)
        assertEquals(1200.0, withOpeningModels.first { it.isOpeningBalance }.pendingAmount, 0.01)
    }

    @Test
    fun `unlinked Pre-MyFin debt is isolated from live expense transactions`() {
        val manualPreMyFinDebt = DebtEntity(
            id = 1L,
            name = "Old Personal Borrowing",
            totalPrincipal = 15_000.0,
            manualPaidOffset = 2_000.0,
            linkedSubcategory = null
        )
        val liveEmiExpense = tx(
            id = 11L,
            title = "Credit Card Bill",
            amount = 5_000.0,
            category = "Debt & Financial Obligations",
            subcategory = "Credit Cards & EMI",
            type = TransactionType.EXPENSE
        )

        val result = DomainMathAndDates.aggregateDebtHoldings(listOf(manualPreMyFinDebt), listOf(liveEmiExpense))
        val holding = result.single()
        assertEquals(0.0, holding.linkedPaidTotal, 0.01)
        assertEquals(13_000.0, holding.remainingAmount, 0.01)
    }

    @Test
    fun `aggregateDebtHoldings prioritizes exact title match over substring`() {
        val shortCard = DebtEntity(id = 1L, name = "Card", totalPrincipal = 10_000.0, linkedSubcategory = "Credit Card Bill")
        val exactCard = DebtEntity(id = 2L, name = "Card Pro", totalPrincipal = 20_000.0, linkedSubcategory = "Credit Card Bill")
        val payment = tx(
            id = 10L,
            title = "Card Pro",
            amount = 4_000.0,
            category = "Debt & Financial Obligations",
            subcategory = "Credit Card Bill",
            type = TransactionType.EXPENSE
        )

        val result = DomainMathAndDates.aggregateDebtHoldings(listOf(shortCard, exactCard), listOf(payment))
        assertEquals(0.0, result.first { it.entity.id == 1L }.linkedPaidTotal, 0.01)
        assertEquals(4_000.0, result.first { it.entity.id == 2L }.linkedPaidTotal, 0.01)
    }

    @Test
    fun `aggregateUnifiedInvestments links matched assets and surfaces unlinked sips`() {
        val inv = InvestmentEntity(
            id = 1L,
            name = "Nifty 50 SIP",
            assetClass = "Mutual Fund",
            openingInvestedAmount = 10_000.0,
            linkedSubcategory = "Mutual Funds (MF)"
        )
        val matchedTx = tx(
            id = 1L,
            title = "Nifty 50 SIP",
            amount = 5_000.0,
            category = "Investments & Wealth",
            subcategory = "Mutual Funds (MF)",
            type = TransactionType.ASSET
        )
        val unlinkedTx = tx(
            id = 2L,
            title = "GoldBees",
            amount = 2_500.0,
            category = "Investments & Wealth",
            subcategory = "Gold ETF",
            type = TransactionType.ASSET
        )

        val (holdings, unlinked) = DomainMathAndDates.aggregateUnifiedInvestments(listOf(inv), listOf(matchedTx, unlinkedTx))
        assertEquals(5_000.0, holdings.single().linkedSipTotal, 0.01)
        assertEquals(15_000.0, holdings.single().totalInvested, 0.01)
        assertEquals(15_000.0, holdings.single().currentValue, 0.01)
        assertEquals(1, unlinked.size)
        assertEquals("GoldBees", unlinked.single().displayName)
        assertEquals("ETF", unlinked.single().inferredAssetClass)
    }

    @Test
    fun `computeYearlyCategoryCeilings sums annual expense plans and excludes work float`() {
        val plans = listOf(
            BudgetPlanEntity(id = 1L, category = "Groceries & Home", plannedAmount = 8000.0, type = TransactionType.EXPENSE, month = 1, year = 2026),
            BudgetPlanEntity(id = 2L, category = "Groceries & Home", plannedAmount = 9000.0, type = TransactionType.EXPENSE, month = 2, year = 2026),
            BudgetPlanEntity(id = 3L, category = "Work & Professional", plannedAmount = 5000.0, type = TransactionType.EXPENSE, month = 1, year = 2026),
            BudgetPlanEntity(id = 4L, category = "Salary & Professional Inflow", plannedAmount = 80000.0, type = TransactionType.INCOME, month = 1, year = 2026)
        )
        val fallback = listOf(
            CategoryPerformance(category = "Utilities", type = TransactionType.EXPENSE, plannedAmount = 1500.0, actualAmount = 0.0),
            CategoryPerformance(category = "Groceries & Home", type = TransactionType.EXPENSE, plannedAmount = 1000.0, actualAmount = 0.0)
        )

        val ceilings = DomainMathAndDates.computeYearlyCategoryCeilings(plans, fallback)
        assertEquals(17_000.0, ceilings["Groceries & Home"] ?: 0.0, 0.01)
        assertEquals(18_000.0, ceilings["Utilities"] ?: 0.0, 0.01)
        assertFalse(ceilings.containsKey("Work & Professional"))
        assertFalse(ceilings.containsKey("Salary & Professional Inflow"))
    }

    @Test
    fun `resolveGoalSyncedAmount prevents double counting vault cash with linked holding`() {
        val withHoldingAndBank = DomainMathAndDates.resolveGoalSyncedAmount(
            linkedInvestmentId = 7L,
            linkedAccountName = "HDFC BANK",
            investmentValue = 21_000.0,
            accountBalance = 22_000.0
        )
        assertEquals(21_000.0, withHoldingAndBank, 0.01)

        val withBankOnly = DomainMathAndDates.resolveGoalSyncedAmount(
            linkedInvestmentId = null,
            linkedAccountName = "HDFC BANK",
            investmentValue = 21_000.0,
            accountBalance = 22_000.0
        )
        assertEquals(22_000.0, withBankOnly, 0.01)
    }

    @Test
    fun `filterCategoryNamesForTypes scopes categories cleanly for single and multi-flow selection`() {
        val cats = listOf(
            CategoryEntity("Everyday Living", TransactionType.EXPENSE),
            CategoryEntity("Salary & Professional Inflow", TransactionType.INCOME),
            CategoryEntity("Refunds & Recoveries", TransactionType.INCOME),
            CategoryEntity("Investments & Wealth", TransactionType.ASSET)
        )

        assertEquals(4, DomainMathAndDates.filterCategoryNamesForTypes(cats, emptySet()).size)
        assertEquals(
            listOf("Salary & Professional Inflow", "Refunds & Recoveries"),
            DomainMathAndDates.filterCategoryNamesForTypes(cats, setOf(TransactionType.INCOME))
        )
        assertEquals(
            listOf("Everyday Living", "Salary & Professional Inflow", "Refunds & Recoveries"),
            DomainMathAndDates.filterCategoryNamesForTypes(cats, setOf(TransactionType.EXPENSE, TransactionType.INCOME))
        )
        assertTrue(DomainMathAndDates.filterCategoryNamesForTypes(cats, setOf(TransactionType.TRANSFER)).isEmpty())
    }

    @Test
    fun `aggregateDebtHoldings matches archived history and allows single-debt custom title fallback`() {
        val archivedDebt = DebtEntity(
            id = 1L,
            name = "Old Bike Loan",
            totalPrincipal = 50_000.0,
            linkedSubcategory = "Vehicle Loan",
            isArchived = true
        )
        val activeSingleDebt = DebtEntity(
            id = 2L,
            name = "SBI Home Loan",
            totalPrincipal = 500_000.0,
            linkedSubcategory = "Home Loan EMI",
            isArchived = false
        )
        val archivedPayment = tx(
            id = 1L,
            title = "Old Bike Loan",
            amount = 10_000.0,
            category = "Debt & Financial Obligations",
            subcategory = "Vehicle Loan",
            type = TransactionType.EXPENSE
        )
        val customTitledEmi = tx(
            id = 2L,
            title = "March Bank AutoDebit",
            amount = 25_000.0,
            category = "Debt & Financial Obligations",
            subcategory = "Home Loan EMI",
            type = TransactionType.EXPENSE
        )

        val holdings = DomainMathAndDates.aggregateDebtHoldings(
            listOf(archivedDebt, activeSingleDebt),
            listOf(archivedPayment, customTitledEmi)
        )
        assertEquals(10_000.0, holdings.first { it.entity.id == 1L }.linkedPaidTotal, 0.01)
        assertEquals(25_000.0, holdings.first { it.entity.id == 2L }.linkedPaidTotal, 0.01)
    }

    @Test
    fun `aggregateUnifiedInvestments links historical SIPs to archived holdings`() {
        val archivedInv = InvestmentEntity(
            id = 1L,
            name = "Closed Tax Saver",
            assetClass = "Mutual Fund",
            openingInvestedAmount = 50_000.0,
            linkedSubcategory = "ELSS",
            isArchived = true
        )
        val historicalSip = tx(
            id = 1L,
            title = "Closed Tax Saver",
            amount = 12_000.0,
            category = "Investments & Wealth",
            subcategory = "ELSS",
            type = TransactionType.ASSET
        )

        val (holdings, unlinked) = DomainMathAndDates.aggregateUnifiedInvestments(
            listOf(archivedInv),
            listOf(historicalSip)
        )
        assertEquals(12_000.0, holdings.single().linkedSipTotal, 0.01)
        assertTrue(unlinked.isEmpty())
    }

    @Test
    fun `aggregateUnifiedInvestments links custom titled monthly SIPs into existing holdings`() {
        val goldInv = InvestmentEntity(
            id = 1L,
            name = "Digital Gold",
            assetClass = "Gold",
            openingInvestedAmount = 19_358.0,
            linkedSubcategory = "Digital Gold & Commodities"
        )
        val mfInv = InvestmentEntity(
            id = 2L,
            name = "Mutual Funds SIP",
            assetClass = "Mutual Fund",
            openingInvestedAmount = 3_500.0,
            linkedSubcategory = "Mutual Funds (MF)",
            notes = "SIP1"
        )
        val customNoteGoldTx = tx(
            id = 10L,
            title = "Dec Gold Buy",
            amount = 2_000.0,
            category = "Investments & Wealth",
            subcategory = "Digital Gold & Commodities",
            type = TransactionType.ASSET
        )
        val aliasedMfTx = tx(
            id = 11L,
            title = "SIP1",
            amount = 500.0,
            category = "Investments & Wealth",
            subcategory = "Mutual Funds (MF)",
            type = TransactionType.ASSET
        )

        val (holdings, unlinked) = DomainMathAndDates.aggregateUnifiedInvestments(
            listOf(goldInv, mfInv),
            listOf(customNoteGoldTx, aliasedMfTx)
        )
        assertEquals(2_000.0, holdings.first { it.entity.id == 1L }.linkedSipTotal, 0.01)
        assertEquals(500.0, holdings.first { it.entity.id == 2L }.linkedSipTotal, 0.01)
        assertTrue(unlinked.isEmpty())
    }
}
