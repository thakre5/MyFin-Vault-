package com.example.myfin.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BankBrandCatalogTest {

    @Test
    fun `resolve matches both full bank names and short forms across domestic and global banks`() {
        // Bank of Maharashtra (Full & Short)
        assertEquals(BankBrandId.BOM, BankBrandCatalog.resolve("BANK OF MAHARASHTRA"))
        assertEquals(BankBrandId.BOM, BankBrandCatalog.resolve("BOM Salary"))
        assertEquals(BankBrandId.BOM, BankBrandCatalog.resolve("Mahabank Operating"))

        // Other Major Domestic & Global Banks (Full & Short)
        assertEquals(BankBrandId.HDFC, BankBrandCatalog.resolve("HDFC Salary"))
        assertEquals(BankBrandId.HDFC, BankBrandCatalog.resolve("HDFCBank Commitments"))
        assertEquals(BankBrandId.SBI, BankBrandCatalog.resolve("sbi savings vault"))
        assertEquals(BankBrandId.SBI, BankBrandCatalog.resolve("State Bank of India"))
        assertEquals(BankBrandId.ICICI, BankBrandCatalog.resolve("ICICI Coral Card"))
        assertEquals(BankBrandId.AXIS, BankBrandCatalog.resolve("Axis Magnus"))
        assertEquals(BankBrandId.AXIS, BankBrandCatalog.resolve("AxisBank Main"))
        assertEquals(BankBrandId.KOTAK, BankBrandCatalog.resolve("Kotak 811 Operating"))
        assertEquals(BankBrandId.KOTAK, BankBrandCatalog.resolve("KMB Salary"))
        assertEquals(BankBrandId.INDUSIND, BankBrandCatalog.resolve("INDUSIND BANK"))
        assertEquals(BankBrandId.PNB, BankBrandCatalog.resolve("Punjab National Bank"))
        assertEquals(BankBrandId.PNB, BankBrandCatalog.resolve("PNB Savings"))
        assertEquals(BankBrandId.BOB, BankBrandCatalog.resolve("Bank of Baroda"))
        assertEquals(BankBrandId.BOB, BankBrandCatalog.resolve("BOB Operating"))
        assertEquals(BankBrandId.UNION, BankBrandCatalog.resolve("Union Bank of India"))
        assertEquals(BankBrandId.UNION, BankBrandCatalog.resolve("UBI Checking"))
        assertEquals(BankBrandId.CHASE, BankBrandCatalog.resolve("Chase Sapphire Reserve"))
        assertEquals(BankBrandId.CITI, BankBrandCatalog.resolve("Citibank Global Checking"))
        assertEquals(BankBrandId.BOFA, BankBrandCatalog.resolve("Bank of America"))
        assertEquals(BankBrandId.BOFA, BankBrandCatalog.resolve("BofA Checking"))
        assertEquals(BankBrandId.AMEX, BankBrandCatalog.resolve("American Express Platinum"))
        assertEquals(BankBrandId.AMEX, BankBrandCatalog.resolve("Amex Gold"))
        assertEquals(BankBrandId.CAPITAL_ONE, BankBrandCatalog.resolve("Capital One 360"))
        assertEquals(BankBrandId.REVOLUT, BankBrandCatalog.resolve("Revolut Multi-Currency"))
    }

    @Test
    fun `resolve returns null for generic vault and cash labels without false positives`() {
        assertNull(BankBrandCatalog.resolve(""))
        assertNull(BankBrandCatalog.resolve("Cash Wallet"))
        assertNull(BankBrandCatalog.resolve("Primary Checking"))
        assertNull(BankBrandCatalog.resolve("Emergency Reserve"))
        assertNull(BankBrandCatalog.resolve("Multi-Axis Savings"))
    }

    @Test
    fun `every BankBrandId defines non-blank displayName and legalOwner`() {
        assertEquals(21, BankBrandId.entries.size)
        BankBrandId.entries.forEach { brand ->
            assertTrue("Missing displayName for ${brand.name}", brand.displayName.isNotBlank())
            assertTrue("Missing legalOwner for ${brand.name}", brand.legalOwner.isNotBlank())
        }
    }
}
