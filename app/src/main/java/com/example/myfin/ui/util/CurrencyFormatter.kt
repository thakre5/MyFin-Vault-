package com.example.myfin.ui.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/**
 * Locale-aware, NaN/Infinity-safe currency formatting utilities.
 */
object CurrencyFormatter {

    private val usFormatterThreadLocal = object : ThreadLocal<NumberFormat>() {
        override fun initialValue(): NumberFormat = NumberFormat.getNumberInstance(Locale.US).apply {
            isGroupingUsed = true
        }
    }

    fun format(
        amount: Double,
        currencySymbol: String = "₹",
        decimals: Int = 2,
        isDiscreet: Boolean = false
    ): String {
        if (isDiscreet) return "$currencySymbol ••••"
        val safe = if (amount.isFinite()) amount else 0.0
        val clampedDecimals = decimals.coerceIn(0, 4)

        // Round at the requested scale first so tiny negative values like -0.001 never format as "-₹0.00".
        val scaled = BigDecimal.valueOf(safe).setScale(clampedDecimals, RoundingMode.HALF_UP)
        val isEffectivelyZero = scaled.compareTo(BigDecimal.ZERO) == 0
        val prefix = if (!isEffectivelyZero && scaled.signum() < 0) "-" else ""
        val absScaled = if (isEffectivelyZero) BigDecimal.ZERO.setScale(clampedDecimals) else scaled.abs()

        val formattedNumber = if (currencySymbol.trim() == "₹") {
            formatIndianGrouping(absScaled)
        } else {
            val nf = usFormatterThreadLocal.get()!!.apply {
                minimumFractionDigits = clampedDecimals
                maximumFractionDigits = clampedDecimals
            }
            nf.format(absScaled)
        }
        return "$prefix$currencySymbol$formattedNumber"
    }

    fun formatWhole(
        amount: Double,
        currencySymbol: String = "₹",
        isDiscreet: Boolean = false
    ): String = format(amount = amount, currencySymbol = currencySymbol, decimals = 0, isDiscreet = isDiscreet)

    private fun formatIndianGrouping(absScaled: BigDecimal): String {
        val raw = absScaled.toPlainString()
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
