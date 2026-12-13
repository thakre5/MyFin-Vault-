package com.example.myfin.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.myfin.MainActivity
import com.example.myfin.R
import com.example.myfin.data.ReminderReceiver

class VaultPulseWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val state = WidgetSnapshotStore.readState(context)

        appWidgetIds.forEach { appWidgetId ->
            val views = RemoteViews(context.packageName, R.layout.widget_vault_pulse)
            views.setTextViewText(R.id.widget_sts_value, state.safeToSpendLabel)
            views.setContentDescription(R.id.widget_sts_value, "Safe to spend ${state.safeToSpendLabel}")
            views.setTextViewText(R.id.widget_payday_badge, state.daysToPaydayLabel)
            views.setContentDescription(R.id.widget_payday_badge, state.daysToPaydayLabel)

            if (state.mabAlertLabel.isNotBlank()) {
                views.setViewVisibility(R.id.widget_mab_warning, View.VISIBLE)
                views.setTextViewText(R.id.widget_mab_warning, state.mabAlertLabel)
                views.setContentDescription(R.id.widget_mab_warning, state.mabAlertLabel)
            } else {
                views.setViewVisibility(R.id.widget_mab_warning, View.GONE)
            }

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openPending = PendingIntent.getActivity(
                context,
                1001,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPending)

            val quickLogIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(ReminderReceiver.EXTRA_NAV_TARGET, "OPEN_QUICK_LOG")
            }
            val quickLogPending = PendingIntent.getActivity(
                context,
                1002,
                quickLogIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_quick_log_btn, quickLogPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
