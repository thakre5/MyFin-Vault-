package com.example.myfin.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionClassifierTest {

    private fun tx(
        title: String = "Test",
        amount: Double = 100.0,
        category: String = "Everyday Living",
        subcategory: String = "Groceries",
        type: TransactionType = TransactionType.EXPENSE
    ) = TransactionEntity(
        id = 1L,
        title = title,
        amount = amount,
        category = category,
        subcategory = subcategory,
        accountName = "PRIMARY BANK",
        type = type,
        month = 11,
        year = 2026
    )

    @Test
    fun `corporate outlays and reimbursements are isolated from personal burn`() {
        val corpOutlay = tx(category = "Work & Professional", type = TransactionType.CORPORATE)
        val legacyCorpOutlay = tx(category = "Work & Professional", type = TransactionType.EXPENSE)
        val corpClaim = tx(category = "Reimbursements & Claims", type = TransactionType.CORPORATE)
        val personalGroceries = tx(category = "Everyday Living", type = TransactionType.EXPENSE)

        assertTrue(TransactionClassifier.isCorporateOutlay(corpOutlay))
        assertTrue(TransactionClassifier.isCorporateOutlay(legacyCorpOutlay))
        assertFalse(TransactionClassifier.isCorporateOutlay(corpClaim))
        assertFalse(TransactionClassifier.isPersonalExpense(corpOutlay))
        assertFalse(TransactionClassifier.isPersonalExpense(legacyCorpOutlay))
        assertTrue(TransactionClassifier.isPersonalExpense(personalGroceries))
        assertTrue(TransactionClassifier.isCorporateReimbursement(corpClaim))
    }

    @Test
    fun `non-personal inflows exclude drawdowns, refunds, and loan paybacks`() {
        val salary = tx(category = "Salary & Professional Inflow", subcategory = "Base Salary", type = TransactionType.INCOME)
        val refund = tx(category = "Refunds & Recoveries", subcategory = "Tax & Purchase Refunds", type = TransactionType.INCOME)
        val drawdown = tx(category = "Passive & Capital Drawdowns", subcategory = "FD / Deposit Maturity", type = TransactionType.INCOME)
        val payback = tx(category = "Refunds & Recoveries", subcategory = "Loan Paybacks Received", type = TransactionType.INCOME)

        assertFalse(TransactionClassifier.isNonPersonalInflow(salary))
        assertTrue(TransactionClassifier.isNonPersonalInflow(refund))
        assertTrue(TransactionClassifier.isNonPersonalInflow(drawdown))
        assertTrue(TransactionClassifier.isNonPersonalInflow(payback))
    }

    @Test
    fun `asset classification distinguishes genuine savings from loans and npa write-offs`() {
        val sip = tx(title = "Nifty 50 SIP", category = "Investments & Wealth", subcategory = "Mutual Funds (MF)", type = TransactionType.ASSET)
        val loan = tx(title = "Friend Loan", category = "Liquid Reserves & Receivables", subcategory = "Personal Loans Given", type = TransactionType.ASSET)
        val npa = tx(title = "Bad Debt", category = "Liquid Reserves & Receivables", subcategory = "NPA Write-off", type = TransactionType.ASSET)

        assertTrue(TransactionClassifier.isGenuineSavingsOrAsset(sip))
        assertFalse(TransactionClassifier.isGenuineSavingsOrAsset(loan))
        assertFalse(TransactionClassifier.isGenuineSavingsOrAsset(npa))
        assertTrue(TransactionClassifier.isLoanGiven(loan))
        assertTrue(TransactionClassifier.isNpaWriteOff(npa))
    }

    @Test
    fun `asset group name and class inference handle title and subcategory`() {
        val sip = tx(title = "Parag Parikh Flexi Cap", subcategory = "Mutual Funds (MF)", type = TransactionType.ASSET)
        val generic = tx(title = "Gold ETF", subcategory = "Gold ETF", type = TransactionType.ASSET)

        assertEquals("Parag Parikh Flexi Cap", TransactionClassifier.resolveAssetGroupName(sip))
        assertEquals("Gold ETF", TransactionClassifier.resolveAssetGroupName(generic))
        assertEquals("Mutual Fund", TransactionClassifier.inferAssetClass("Mutual Funds (MF)", "Parag Parikh"))
        assertEquals("ETF", TransactionClassifier.inferAssetClass("ETF", "GoldBees ETF"))
        assertEquals("Gold", TransactionClassifier.inferAssetClass("Sovereign Gold Bond", "SGB"))
    }
}
