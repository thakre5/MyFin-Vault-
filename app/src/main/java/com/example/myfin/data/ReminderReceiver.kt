package com.example.myfin.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.myfin.MainActivity
import com.example.myfin.R
import com.example.myfin.domain.DomainMathAndDates
import com.example.myfin.ui.util.CurrencyFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.Calendar

class ReminderReceiver : BroadcastReceiver() {

    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        val action = intent?.action
        Log.d("ReminderReceiver", "Broadcast received with action: $action")

        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeout(8_500L) {
                val database = AppDatabase.getDatabase(context.applicationContext)
                val dao = database.budgetDao()
                val profile = dao.getUserProfileDirect() ?: UserProfile(id = 1)
                val isAnyReminderActive = profile.reminderEnabled || profile.isAutoPayReminderEnabled

                val isRescheduleOnly = action == Intent.ACTION_BOOT_COMPLETED ||
                        action == Intent.ACTION_MY_PACKAGE_REPLACED ||
                        action == Intent.ACTION_TIME_CHANGED ||
                        action == Intent.ACTION_TIMEZONE_CHANGED ||
                        action == "android.intent.action.QUICKBOOT_POWERON" ||
                        action == "com.htc.intent.action.QUICKBOOT_POWERON"

                if (isRescheduleOnly) {
                    Log.d("ReminderReceiver", "System boot/time change detected ($action). Rescheduling alarms...")
                    if (isAnyReminderActive) {
                        ReminderScheduler.scheduleDailyReminder(
                            context.applicationContext,
                            profile.reminderHour,
                            profile.reminderMinute
                        )
                    }
                    return@withTimeout
                }

                val isTest = action == ReminderScheduler.ACTION_TEST_NOTIFICATION

                // Re-arm the next day's alarm cycle if either Daily Reminder or AutoPay Alerts is enabled
                if (isAnyReminderActive && !isTest) {
                    ReminderScheduler.scheduleDailyReminder(
                        context.applicationContext,
                        profile.reminderHour,
                        profile.reminderMinute
                    )
                }

                ReminderScheduler.createNotificationChannels(context.applicationContext)

                val cal = Calendar.getInstance()
                val currentDay = cal.get(Calendar.DAY_OF_MONTH)
                val currentMonth = cal.get(Calendar.MONTH) + 1
                val currentYear = cal.get(Calendar.YEAR)
                val maxDayThisMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

                val isActionableOutflowBill = { bill: FixedBillEntity ->
                    !bill.isPaid &&
                    bill.type != TransactionType.INCOME &&
                    !(bill.type == TransactionType.CORPORATE &&
                        TransactionClassifier.REIMBURSEMENT_CATEGORIES.any { it.equals(bill.category.trim(), ignoreCase = true) }) &&
                    bill.dueDay != null && bill.dueDay in 1..31
                }

                val currentMonthAllBills = dao.getFixedBillsForMonthDirect(currentMonth, currentYear)
                val fixedBills = currentMonthAllBills.filter(isActionableOutflowBill)

                // Clamp dueDay to maxDayThisMonth so 30th/31st bills fire on the last day of shorter months
                val dueToday = if (profile.isAutoPayReminderEnabled) {
                    fixedBills.filter { bill ->
                        val effectiveDueDay = minOf(bill.dueDay ?: 1, maxDayThisMonth)
                        effectiveDueDay == currentDay
                    }
                } else emptyList()

                // Check for bills due within 48h, handling end-of-month rollover to next month's 1st/2nd
                val dueWithin48h = if (profile.isAutoPayReminderEnabled) {
                    val withinCurrentMonth = fixedBills.filter { bill ->
                        val effectiveDueDay = minOf(bill.dueDay ?: 1, maxDayThisMonth)
                        effectiveDueDay in (currentDay + 1)..(currentDay + 2)
                    }
                    if (currentDay >= maxDayThisMonth - 1) {
                        val maxRolloverDay = if (currentDay == maxDayThisMonth) 2 else 1
                        val nextMonthCal = Calendar.getInstance().apply { add(Calendar.MONTH, 1) }
                        val nextMonth = nextMonthCal.get(Calendar.MONTH) + 1
                        val nextYear = nextMonthCal.get(Calendar.YEAR)
                        val persistedNextMonthBills = dao.getFixedBillsForMonthDirect(nextMonth, nextYear)
                        val candidateNextMonthBills = if (persistedNextMonthBills.isNotEmpty()) {
                            persistedNextMonthBills
                        } else {
                            // Fallback to current/latest recurring bills when next month hasn't rolled over yet
                            val suppressedSigs = SecurityManager(context.applicationContext)
                                .getSuppressedRolloverBillSignatures(nextYear, nextMonth)
                            val fallbackSource = currentMonthAllBills.ifEmpty {
                                val historical = dao.getLatestHistoricalFixedBills(nextMonth, nextYear)
                                val first = historical.firstOrNull()
                                if (first != null) {
                                    historical.filter { it.month == first.month && it.year == first.year }
                                } else emptyList()
                            }
                            fallbackSource
                                .filter { fixedBillRolloverSignature(it) !in suppressedSigs }
                                .map { it.copy(isPaid = false, month = nextMonth, year = nextYear) }
                        }
                        val nextMonthDue = candidateNextMonthBills
                            .filter(isActionableOutflowBill)
                            .filter { (it.dueDay ?: 0) in 1..maxRolloverDay }
                        withinCurrentMonth + nextMonthDue
                    } else {
                        withinCurrentMonth
                    }
                } else emptyList()

                // If Daily Review Reminder is OFF and only AutoPay Alerts are ON, skip generic daily check-in if no bills are due
                if (!isTest && !profile.reminderEnabled && dueToday.isEmpty() && dueWithin48h.isEmpty()) {
                    return@withTimeout
                }

                val currency = profile.currencySymbol

                val notificationTitle = when {
                    isTest -> "🔔 MyFin Notification Test"
                    dueToday.isNotEmpty() -> "⚠️ AutoPay Due Today"
                    dueWithin48h.isNotEmpty() -> "Upcoming AutoPay Alert"
                    else -> "MyFin Daily Check-in"
                }

                val contentText = when {
                    isTest -> "Notifications and alarm dispatchers are working properly!"
                    dueToday.isNotEmpty() || dueWithin48h.isNotEmpty() -> {
                        buildString {
                            if (dueToday.isNotEmpty()) {
                                val todayNames = dueToday.joinToString(", ") { bill ->
                                    val formattedAmt = CurrencyFormatter.formatWhole(bill.amount, currency)
                                    "${formatBillDisplayName(bill)} ($formattedAmt)"
                                }
                                append("Due today: $todayNames.")
                            }
                            if (dueWithin48h.isNotEmpty()) {
                                if (isNotEmpty()) append(" ")
                                val upcomingNames = dueWithin48h.joinToString(", ") { bill ->
                                    val formattedAmt = CurrencyFormatter.formatWhole(bill.amount, currency)
                                    val dayOrd = DomainMathAndDates.formatOrdinalDay(bill.dueDay ?: 1)
                                    "${formatBillDisplayName(bill)} ($formattedAmt, Due $dayOrd)"
                                }
                                append("Due within 48h: $upcomingNames.")
                            }
                            val hasNonTransferDue = (dueToday + dueWithin48h).any { it.type != TransactionType.TRANSFER }
                            if (hasNonTransferDue) {
                                append(" Verify deduction vault balance to avoid bounce.")
                            } else {
                                append(" Ensure source vault has sufficient balance for scheduled transfer.")
                            }
                        }
                    }
                    fixedBills.isNotEmpty() -> {
                        "You have ${fixedBills.size} pending fixed commitments this month. Log daily spends to maintain your safe-to-spend buffer."
                    }
                    else -> {
                        "Keep your vaults accurate! Tap to log today's transactions and maintain zero leakage."
                    }
                }

                val launchIntent = Intent(context.applicationContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    if (dueToday.isNotEmpty() || dueWithin48h.isNotEmpty()) {
                        putExtra(EXTRA_NAV_TARGET, NAV_TARGET_AUTOPAY)
                    }
                }
                val pendingIntent = PendingIntent.getActivity(
                    context.applicationContext,
                    0,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val smallIconRes = R.drawable.ic_stat_myfin_vault

                val defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

                val builder = NotificationCompat.Builder(context.applicationContext, ReminderScheduler.CHANNEL_ID_REMINDERS)
                    .setSmallIcon(smallIconRes)
                    .setContentTitle(notificationTitle)
                    .setContentText(contentText)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setDefaults(NotificationCompat.DEFAULT_ALL)
                    .setSound(defaultSoundUri)
                    .setContentIntent(pendingIntent)
                    .setAutoCancel(true)

                val hasPermission = ContextCompat.checkSelfPermission(
                    context.applicationContext,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED

                val notificationId = when {
                    isTest -> NOTIFICATION_ID_TEST
                    dueToday.isNotEmpty() || dueWithin48h.isNotEmpty() -> NOTIFICATION_ID_AUTOPAY
                    else -> NOTIFICATION_ID_DAILY
                }
                if (hasPermission || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    try {
                        NotificationManagerCompat.from(context.applicationContext).notify(notificationId, builder.build())
                        Log.d("ReminderReceiver", "Notification posted successfully ID $notificationId")
                    } catch (e: Exception) {
                        Log.e("ReminderReceiver", "Failed to post notification: ${e.message}", e)
                    }
                } else {
                    Log.w("ReminderReceiver", "Notification NOT posted: POST_NOTIFICATIONS permission not granted.")
                }
                } // end withTimeout
            } catch (e: Exception) {
                Log.e("ReminderReceiver", "Error handling reminder broadcast: ${e.message}", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun formatBillDisplayName(bill: FixedBillEntity): String {
        val friendlySubcat = if (bill.type == TransactionType.TRANSFER) {
            TransactionClassifier.friendlyTransferLabel(bill.subcategory)
        } else {
            bill.subcategory.trim()
        }

        val cleanTitle = bill.title.trim()
        return when {
            cleanTitle.isBlank() || cleanTitle.equals(friendlySubcat, ignoreCase = true) || cleanTitle.startsWith("Vault Transfer", ignoreCase = true) -> {
                friendlySubcat.ifBlank { cleanTitle.ifBlank { "AutoPay Commitment" } }
            }
            cleanTitle.startsWith(friendlySubcat, ignoreCase = true) -> {
                val unique = cleanTitle.removePrefix(friendlySubcat).trim(' ', '-', ':', '(', ')')
                if (unique.isNotBlank()) "$friendlySubcat ($unique)" else friendlySubcat
            }
            friendlySubcat.isBlank() -> cleanTitle
            else -> "$friendlySubcat ($cleanTitle)"
        }
    }

    companion object {
        const val EXTRA_NAV_TARGET = "extra_nav_target"
        const val NAV_TARGET_AUTOPAY = "OPEN_AUTOPAY"
        private const val NOTIFICATION_ID_TEST = 1000
        private const val NOTIFICATION_ID_DAILY = 1001
        private const val NOTIFICATION_ID_AUTOPAY = 1002
    }
}
