package com.example.myfin.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.example.myfin.domain.CashflowTwinProjection
import com.example.myfin.domain.SmartContextPreset
import com.example.myfin.ui.MonthlyUiState
import com.example.myfin.ui.util.CurrencyFormatter

data class WidgetPulseState(
    val safeToSpendLabel: String,
    val daysToPaydayLabel: String,
    val mabAlertLabel: String,
    val preset1Label: String,
    val preset1AmountLabel: String
)

/**
 * Lightweight, discreet-aware snapshot bridge powering the Home Screen AppWidget
 * and syncing automatically whenever ledger state changes.
 */
object WidgetSnapshotStore {

    private const val PREFS_NAME = "myfin_widget_snapshot_v1"
    private const val KEY_STS = "sts_label"
    private const val KEY_PAYDAY = "payday_label"
    private const val KEY_MAB_ALERT = "mab_alert_label"
    private const val KEY_PRESET_TITLE = "preset1_title"
    private const val KEY_PRESET_AMT = "preset1_amt"
    private const val KEY_CURRENCY = "currency_symbol"

    fun updateAndBroadcast(
        context: Context,
        monthlyState: MonthlyUiState,
        projection: CashflowTwinProjection,
        presets: List<SmartContextPreset>,
        currencySymbol: String,
        isDiscreet: Boolean
    ) {
        val appCtx = context.applicationContext
        val stsLabel = if (isDiscreet) {
            "$currencySymbol ••••"
        } else {
            CurrencyFormatter.formatWhole(monthlyState.metrics.safeToSpend, currencySymbol)
        }

        val days = projection.payCycleBaseline.daysUntilNextPayday
            .takeIf { it > 0 || monthlyState.metrics.daysUntilPayday == 0 }
            ?: monthlyState.metrics.daysUntilPayday
        val paydayLabel = if (days <= 0) "Payday Today" else "${days}d to Payday"

        val warning = projection.earliestMabWarning
        val mabAlert = if (warning != null && warning.shortfallToSafeMab > 0.0) {
            val dayStr = if ((warning.firstBreachDayOffset ?: 0) == 0) "Today" else "in ${warning.firstBreachDayOffset}d"
            if (isDiscreet) {
                "! ${warning.accountName} MAB risk $dayStr"
            } else {
                "! ${warning.accountName} dips ${CurrencyFormatter.formatWhole(warning.shortfallToSafeMab, currencySymbol)} below MAB $dayStr"
            }
        } else {
            ""
        }

        val topPreset = presets.firstOrNull()
        val presetTitle = topPreset?.title.orEmpty()
        val presetAmt = if (topPreset != null) {
            if (isDiscreet) "$currencySymbol ••••" else CurrencyFormatter.formatWhole(topPreset.suggestedAmount, currencySymbol)
        } else {
            ""
        }

        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_STS, stsLabel)
            .putString(KEY_PAYDAY, paydayLabel)
            .putString(KEY_MAB_ALERT, mabAlert)
            .putString(KEY_PRESET_TITLE, presetTitle)
            .putString(KEY_PRESET_AMT, presetAmt)
            .putString(KEY_CURRENCY, currencySymbol)
            .apply()

        notifyWidgets(appCtx)
    }

    fun clearAndBroadcast(context: Context) {
        val appCtx = context.applicationContext
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
        notifyWidgets(appCtx)
    }

    fun readState(context: Context, fallbackCurrency: String = "₹"): WidgetPulseState {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val effectiveCurrency = prefs.getString(KEY_CURRENCY, null)?.takeIf { it.isNotBlank() }
            ?: fallbackCurrency.ifBlank { "₹" }
        val defaultSts = "${effectiveCurrency}0"
        return WidgetPulseState(
            safeToSpendLabel = prefs.getString(KEY_STS, defaultSts) ?: defaultSts,
            daysToPaydayLabel = prefs.getString(KEY_PAYDAY, "MyFin Vault") ?: "MyFin Vault",
            mabAlertLabel = prefs.getString(KEY_MAB_ALERT, "").orEmpty(),
            preset1Label = prefs.getString(KEY_PRESET_TITLE, "").orEmpty(),
            preset1AmountLabel = prefs.getString(KEY_PRESET_AMT, "").orEmpty()
        )
    }

    fun notifyWidgets(context: Context) {
        val appCtx = context.applicationContext
        val manager = AppWidgetManager.getInstance(appCtx)
        val ids = manager.getAppWidgetIds(ComponentName(appCtx, VaultPulseWidgetProvider::class.java))
        if (ids.isNotEmpty()) {
            val intent = Intent(appCtx, VaultPulseWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            appCtx.sendBroadcast(intent)
        }
    }
}
