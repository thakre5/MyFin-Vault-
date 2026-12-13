package com.example.myfin.ui.util

import org.junit.Assert.assertEquals
import org.junit.Test

class CurrencyFormatterTest {

    @Test
    fun `inr formatting uses indian lakh grouping`() {
        assertEquals("₹1,50,000.00", CurrencyFormatter.format(150_000.0, "₹"))
        assertEquals("₹12,34,567", CurrencyFormatter.formatWhole(1_234_567.0, "₹"))
    }

    @Test
    fun `usd formatting uses western thousand grouping`() {
        assertEquals("$150,000.50", CurrencyFormatter.format(150_000.5, "$"))
        assertEquals("-$42.00", CurrencyFormatter.format(-42.0, "$"))
    }

    @Test
    fun `non-finite and discreet values are handled safely`() {
        assertEquals("₹0.00", CurrencyFormatter.format(Double.NaN, "₹"))
        assertEquals("$0.00", CurrencyFormatter.format(Double.POSITIVE_INFINITY, "$"))
        assertEquals("₹ ••••", CurrencyFormatter.format(99_999.0, "₹", isDiscreet = true))
    }

    @Test
    fun `tiny negative values round to positive zero without minus sign`() {
        assertEquals("₹0.00", CurrencyFormatter.format(-0.001, "₹"))
        assertEquals("-₹1,250.50", CurrencyFormatter.format(-1250.5, "₹"))
    }

    @Test
    fun `large values format accurately without scientific notation or double overflow`() {
        assertEquals("₹1,00,00,00,00,00,00,000.00", CurrencyFormatter.format(1e15, "₹"))
        assertEquals("$1,000,000,000,000,000.00", CurrencyFormatter.format(1e15, "$"))
    }
}
