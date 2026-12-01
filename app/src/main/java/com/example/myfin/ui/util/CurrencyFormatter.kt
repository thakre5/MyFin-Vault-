package com.example.myfin.ui.util

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

/**
 * Locale-aware, NaN/Infinity-safe currency formatting utilities.
 */
object CurrencyFormatter {

    fun format(
        amount: Double,
        currencySymbol: String = "₹",
        decimals: Int = 2,
        isDiscreet: Boolean = false
    ): String {
        if (isDiscreet) return "$currencySymbol ••••"
        val safe = if (amount.isFinite()) amount else 0.0
        val clampedDecimals = decimals.coerceIn(0, 4)
        val prefix = if (safe < 0.0) "-" else ""
        val absVal = abs(safe)

        val formattedNumber = if (currencySymbol.trim() == "₹") {
            formatIndianGrouping(absVal, clampedDecimals)
        } else {
            val nf = NumberFormat.getNumberInstance(Locale.US).apply {
                minimumFractionDigits = clampedDecimals
                maximumFractionDigits = clampedDecimals
                isGroupingUsed = true
            }
            nf.format(absVal)
        }
        return "$prefix$currencySymbol$formattedNumber"
    }

    fun formatWhole(
        amount: Double,
        currencySymbol: String = "₹",
        isDiscreet: Boolean = false
    ): String = format(amount = amount, currencySymbol = currencySymbol, decimals = 0, isDiscreet = isDiscreet)

    private fun formatIndianGrouping(absValue: Double, decimals: Int): String {
        val raw = String.format(Locale.US, "%.${decimals}f", absValue)
        val dotIdx = raw.indexOf('.')
        val intPart = if (dotIdx >= 0) raw.substring(0, dotIdx) else raw
        val fracPart = if (dotIdx >= 0) raw.substring(dotIdx) else ""

        if (intPart.length <= 3) return intPart + fracPart

        val lastThree = intPart.substring(intPart.length - 3)
        val prefixDigits = intPart.substring(0, intPart.length - 3)

        val groupedPrefix = buildString {
            var i = prefixDigits.length
            while (i > 0) {
                val start = (i - 2).coerceAtLeast(0)
                if (isNotEmpty()) insert(0, ',')
                insert(0, prefixDigits.substring(start, i))
                i = start
            }
        }
        return "$groupedPrefix,$lastThree$fracPart"
    }
}
