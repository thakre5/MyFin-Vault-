package com.example.myfin.ui.util

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

/**
 * Locale-aware, NaN/Infinity-safe currency formatting utilities.
 */
object CurrencyFormatter {

    private val INDIA_LOCALE = Locale("en", "IN")

    fun localeForCurrency(currencySymbol: String): Locale {
        return if (currencySymbol.trim() == "₹") INDIA_LOCALE else Locale.US
    }

    fun format(
        amount: Double,
        currencySymbol: String = "₹",
        decimals: Int = 2,
        isDiscreet: Boolean = false
    ): String {
        if (isDiscreet) return "$currencySymbol ••••"
        val safe = if (amount.isFinite()) amount else 0.0
        val prefix = if (safe < 0.0) "-" else ""
        val nf = NumberFormat.getNumberInstance(localeForCurrency(currencySymbol)).apply {
            minimumFractionDigits = decimals.coerceIn(0, 4)
            maximumFractionDigits = decimals.coerceIn(0, 4)
            isGroupingUsed = true
        }
        return "$prefix$currencySymbol${nf.format(abs(safe))}"
    }

    fun formatWhole(
        amount: Double,
        currencySymbol: String = "₹",
        isDiscreet: Boolean = false
    ): String = format(amount = amount, currencySymbol = currencySymbol, decimals = 0, isDiscreet = isDiscreet)
}
