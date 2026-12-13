package com.example.myfin.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.data.TransactionType
import com.example.myfin.data.UserProfile
import com.example.myfin.domain.AccountMabRadar
import com.example.myfin.domain.CashflowTwinProjection
import com.example.myfin.ui.BudgetViewModel
import com.example.myfin.ui.CategoryPerformance
import com.example.myfin.ui.FilterCriteria
import com.example.myfin.ui.MonthlyUiState
import com.example.myfin.ui.components.AnimatedSegmentedBar
import com.example.myfin.ui.components.AppMotion
import com.example.myfin.ui.components.NowBarAlert
import com.example.myfin.ui.components.VaultNowBar
import com.example.myfin.ui.components.buildMabNowBarAlert
import com.example.myfin.ui.components.formatOrdinalDay
import com.example.myfin.ui.components.rememberAnimatedAmount
import com.example.myfin.ui.components.tactilePressScale
import com.example.myfin.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

@Composable
fun MonthlySummaryTab(
    viewModel: BudgetViewModel,
    uiState: MonthlyUiState,
    userProfile: UserProfile,
    filterCriteria: FilterCriteria,
    isDiscreetMode: Boolean,
    isCurrentMonth: Boolean,
    isPastMonth: Boolean,
    dismissedWaterfallMonth: Int,
    dismissedSweepMonth: Int,
    operatingAccountName: String,
    commitmentsAccountName: String,
    fortressAccountName: String,
    onOpenStsInfo: () -> Unit,
    onOpenThreePillarInfo: () -> Unit,
    onOpenFortressInfo: () -> Unit,
    onOpenBalanceFlowInfo: (Int) -> Unit,
    onOpenTransferSheet: () -> Unit,
    onDismissWaterfall: () -> Unit,
    onDismissSweep: () -> Unit,
    onNavigateToLedgerWithFilter: (TransactionType) -> Unit,
    onNavigateToCommitments: () -> Unit,
    onNavigateToPlanner: () -> Unit = {},
    onNavigateToWealthLoans: () -> Unit = {},
    onOpenDrawer: () -> Unit = {},
    onOpenAddSheet: () -> Unit = {},
    cashflowTwin: CashflowTwinProjection = CashflowTwinProjection(),
    onOpenDigitalTwin: () -> Unit = {},
    onOpenPaydayRitual: () -> Unit = {},
    onOpenCorporateCommand: () -> Unit = {},
    onDefendMab: (AccountMabRadar) -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var selectedMatrixType by remember { mutableStateOf<TransactionType?>(null) }
    val expandedCategories = remember { mutableStateMapOf<String, Boolean>() }
    var showMonthEndSweepConfirm by remember { mutableStateOf(false) }

    val isHealthy = uiState.metrics.safeToSpend > 0

    val profileBitmap by produceState<ImageBitmap?>(initialValue = null, userProfile.profileImageUri) {
        value = withContext(Dispatchers.IO) {
            try {
                val uriStr = userProfile.profileImageUri?.trim()?.takeIf { it.isNotBlank() } ?: return@withContext null
                val directFile = File(uriStr)
                when {
                    directFile.exists() -> BitmapFactory.decodeFile(directFile.absolutePath)?.asImageBitmap()
                    else -> {
                        val parsedUri = Uri.parse(uriStr)
                        if (parsedUri.scheme.equals("file", ignoreCase = true) && !parsedUri.path.isNullOrBlank()) {
                            BitmapFactory.decodeFile(parsedUri.path)?.asImageBitmap()
                        } else {
                            context.contentResolver.openInputStream(parsedUri)?.use { stream ->
                                BitmapFactory.decodeStream(stream)?.asImageBitmap()
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    val selectedMonthKey = uiState.selectedYear * 12 + uiState.selectedMonth

    val paydayPlan = uiState.paydaySuggestion
    val showWaterfallPrompt = remember(paydayPlan, selectedMonthKey, dismissedWaterfallMonth, isCurrentMonth) {
        isCurrentMonth && paydayPlan != null && (paydayPlan.toCommitments > 0.0 || paydayPlan.totalToFortress > 0.0) && dismissedWaterfallMonth != selectedMonthKey
    }

    val monthEndSweepPlan = uiState.monthEndSweepSuggestion
    val showMonthEndSweepPrompt = remember(monthEndSweepPlan, selectedMonthKey, dismissedSweepMonth, isCurrentMonth) {
        isCurrentMonth && monthEndSweepPlan != null && monthEndSweepPlan.sweepAmount > 0.0 && dismissedSweepMonth != selectedMonthKey
    }

    val nowBarAlerts = remember(
        uiState.commitmentsShortfall,
        uiState.isRolloverBannerVisible,
        uiState.rolloverBannerMessage,
        uiState.handoverStatus,
        isCurrentMonth,
        isPastMonth,
        showWaterfallPrompt,
        paydayPlan,
        showMonthEndSweepPrompt,
        monthEndSweepPlan,
        cashflowTwin.earliestMabWarning,
        isDiscreetMode,
        userProfile.currencySymbol,
        AppThemeState.isPitchBlack,
        AppThemeState.lightTheme
    ) {
        buildList {
            if (isCurrentMonth && cashflowTwin.earliestMabWarning != null) {
                val mabWarning = cashflowTwin.earliestMabWarning
                buildMabNowBarAlert(
                    id = "mab_radar_early",
                    accountName = mabWarning.accountName,
                    isImmediateBreach = false,
                    immediateDeficit = 0.0,
                    projectedRadar = mabWarning,
                    currencySymbol = userProfile.currencySymbol,
                    isDiscreet = isDiscreetMode,
                    onDefend = { onDefendMab(mabWarning) }
                )?.let(::add)
            }

            if (uiState.commitmentsShortfall.isShortfall) {
                val shortfall = uiState.commitmentsShortfall
                val dueText = shortfall.earliestDueDay?.let { " by ${formatOrdinalDay(it)}" } ?: ""
                val shortfallStr = if (isDiscreetMode) "${userProfile.currencySymbol} ••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", shortfall.shortfallAmount)}"
                add(
                    NowBarAlert(
                        id = "shortfall",
                        icon = Icons.Default.WarningAmber,
                        iconTint = Error700,
                        iconBg = Error100,
                        title = "Shortfall • $shortfallStr",
                        subtitle = "Transfer to ${shortfall.affectedAccountName}$dueText to protect MAB & avoid AutoPay bounce.",
                        actionLabel = "Transfer",
                        actionColor = Error700,
                        onAction = onOpenTransferSheet
                    )
                )
            }

            if (!isPastMonth && uiState.isRolloverBannerVisible) {
                add(
                    NowBarAlert(
                        id = "rollover",
                        icon = Icons.Default.SyncAlt,
                        iconTint = Primary600,
                        iconBg = Primary100,
                        title = "Next Cycle Auto-Scheduled",
                        subtitle = uiState.rolloverBannerMessage.ifBlank { "Recurring AutoPay bills and budget limits scheduled for next cycle." },
                        actionLabel = "Dismiss",
                        actionColor = Primary600,
                        onAction = { viewModel.dismissRolloverBanner() },
                        onDismiss = { viewModel.dismissRolloverBanner() }
                    )
                )
            }

            val handover = uiState.handoverStatus
            if (isCurrentMonth && handover.prevUnpaidBillsCount > 0) {
                val billWord = if (handover.prevUnpaidBillsCount == 1) "bill" else "bills"
                val amtStr = if (isDiscreetMode) "••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", handover.prevUnpaidBillsTotal)}"
                add(
                    NowBarAlert(
                        id = "prev_unpaid_autopay",
                        icon = Icons.Default.ReceiptLong,
                        iconTint = Warning700,
                        iconBg = Warning100,
                        title = "Unpaid ${handover.prevMonthLabel} AutoPay (${handover.prevUnpaidBillsCount})",
                        subtitle = "$amtStr across ${handover.prevUnpaidBillsCount} $billWord still marked unpaid in ${handover.prevMonthLabel}.",
                        actionLabel = "Review",
                        actionColor = Warning700,
                        onAction = {
                            viewModel.setSelectedMonth(handover.prevMonth, handover.prevYear)
                            viewModel.requestMonthlyTab(2)
                        },
                        onDismiss = { viewModel.dismissPrevUnpaidBanner() }
                    )
                )
            }

            if (isCurrentMonth && handover.isCycleHandoverVisible) {
                val lockLabel = if (handover.daysUntilBudgetLock <= 0) "Locks tonight" else "${handover.daysUntilBudgetLock}d to lock"
                val subtitleText = if (handover.unbudgetedHighBurnCategory != null && handover.unbudgetedHighBurnAvg > 0.0) {
                    val avgStr = if (isDiscreetMode) "••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", handover.unbudgetedHighBurnAvg)}"
                    "${handover.unbudgetedHighBurnCategory} averaged $avgStr/mo with ${userProfile.currencySymbol}0 target. Plan before 5th."
                } else {
                    "Review & lock your ${handover.currentMonthLabel} budget limits before the 5th."
                }
                add(
                    NowBarAlert(
                        id = "cycle_handover",
                        icon = Icons.Default.Tune,
                        iconTint = Primary600,
                        iconBg = Primary100,
                        title = "${handover.currentMonthLabel} Cycle Open • $lockLabel",
                        subtitle = subtitleText,
                        actionLabel = "Plan",
                        actionColor = Primary600,
                        onAction = onNavigateToPlanner,
                        onDismiss = { viewModel.dismissHandoverBanner() }
                    )
                )
            }

            if (showWaterfallPrompt && paydayPlan != null) {
                val parts = if (isDiscreetMode) {
                    "Bills & Fortress reserves"
                } else {
                    buildList {
                        if (paydayPlan.toCommitments > 0.0) add("${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", paydayPlan.toCommitments)} to Bills")
                        if (paydayPlan.totalToFortress > 0.0) add("${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", paydayPlan.totalToFortress)} to Fortress")
                    }.joinToString(" & ")
                }

                add(
                    NowBarAlert(
                        id = "payday",
                        icon = Icons.Default.AccountBalanceWallet,
                        iconTint = SoftTealTextOnSoft,
                        iconBg = SoftTealLight,
                        title = "Payday Allocation Ready",
                        subtitle = if (parts.isNotBlank()) "Guided 15s Ritual: $parts." else "Living cushion preserved in Operating.",
                        actionLabel = "15s Ritual",
                        actionColor = SoftTealTextOnSoft,
                        onAction = onOpenPaydayRitual,
                        onDismiss = onDismissWaterfall
                    )
                )
            }

            if (showMonthEndSweepPrompt && monthEndSweepPlan != null) {
                val sweepStr = if (isDiscreetMode) "${userProfile.currencySymbol} ••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", monthEndSweepPlan.sweepAmount)}"
                add(
                    NowBarAlert(
                        id = "sweep",
                        icon = Icons.Default.Savings,
                        iconTint = Success700,
                        iconBg = Success100,
                        title = "Wealth Sweep • $sweepStr",
                        subtitle = "Sweep unspent surplus to Fortress Extra.",
                        actionLabel = "Sweep",
                        actionColor = Success700,
                        onAction = { showMonthEndSweepConfirm = true },
                        onDismiss = onDismissSweep
                    )
                )
            }
        }
    }

    if (showMonthEndSweepConfirm && monthEndSweepPlan != null) {
        val sweepAmtStr = if (isDiscreetMode) "${userProfile.currencySymbol} ••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", monthEndSweepPlan.sweepAmount)}"
        AlertDialog(
            onDismissRequest = { showMonthEndSweepConfirm = false },
            containerColor = PopupSurface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Confirm Month-End Sweep", fontWeight = FontWeight.Bold, color = TextDark) },
            text = {
                Text(
                    text = "Sweep $sweepAmtStr from $operatingAccountName to $fortressAccountName (Fortress Extra)?",
                    color = TextMuted,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.applyMonthEndSweep(
                            plan = monthEndSweepPlan,
                            operatingAccount = operatingAccountName,
                            fortressAccount = fortressAccountName
                        )
                        onDismissSweep()
                        showMonthEndSweepConfirm = false
                        Toast.makeText(context, "Surplus swept to Fortress Extra!", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Sweep Now", color = PrimaryTextOnSoft, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showMonthEndSweepConfirm = false }) {
                    Text("Cancel", color = TextMuted)
                }
            }
        )
    }

    val activeMatrix = remember(uiState.categories, selectedMatrixType) {
        uiState.categories
            .filter { cat ->
                cat.category.isNotBlank() &&
                        cat.type != TransactionType.TRANSFER &&
                        (selectedMatrixType == null || cat.type == selectedMatrixType)
            }
            .sortedByDescending { it.actualAmount }
    }

    val pendingAutoPayBills = remember(uiState.fixedBills) {
        uiState.fixedBills.filter { bill ->
            !bill.isPaid &&
            bill.type != TransactionType.INCOME &&
            !(bill.type == TransactionType.CORPORATE && bill.category.equals("Reimbursements & Claims", ignoreCase = true))
        }
    }
    val pendingAutoPayTotal = remember(pendingAutoPayBills) {
        pendingAutoPayBills.sumOf { it.amount }
    }

    val daysUntilSalary = uiState.metrics.daysUntilPayday.coerceAtLeast(1)
    val safeDailyVelocity = if (uiState.metrics.safeToSpend > 0) {
        uiState.metrics.safeToSpend / daysUntilSalary
    } else 0.0

    val timeGreeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 4..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    val displayName = userProfile.displayName.trim().ifBlank { "User" }
    val displayInflow = rememberAnimatedAmount(uiState.metrics.personalIncome)
    val displayExpenses = rememberAnimatedAmount(uiState.metrics.lifestyleExpenses)
    val displayAssets = rememberAnimatedAmount(uiState.metrics.actualAssets)
    val animatedSafeToSpend = rememberAnimatedAmount(uiState.metrics.safeToSpend)

    val headingTextColor = TextDark
    val subtitleTextColor = TextMuted
    val cardSurfaceColor = CardWhite
    val cardBorderColor = BorderLight.copy(alpha = 0.85f)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 140.dp)
    ) {
        // 1. GREETING HEADER WITH ALIGNED AVATAR + 3-PILLAR METRIC CARDS
        item(key = "hero_greeting_and_pillars") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$timeGreeting,",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = subtitleTextColor
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = "Hello, $displayName 👋",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            color = headingTextColor,
                            letterSpacing = (-0.5).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = AppShapes.pill,
                                color = if (isHealthy) Success100 else Error100,
                                border = BorderStroke(
                                    0.8.dp,
                                    if (isHealthy) Success500.copy(alpha = 0.35f) else Error500.copy(alpha = 0.35f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (isHealthy) Success700 else Error700)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            isPastMonth -> "Month Closed"
                                            isHealthy -> "Safe Runway"
                                            else -> "Attention Needed"
                                        },
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isHealthy) Success700 else Error700
                                    )
                                }
                            }

                            Surface(
                                modifier = Modifier
                                    .clip(AppShapes.pill)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenDigitalTwin()
                                    },
                                shape = AppShapes.pill,
                                color = Primary50,
                                border = BorderStroke(0.7.dp, Primary200)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.Timeline, contentDescription = null, tint = PrimaryTextOnSoft, modifier = Modifier.size(12.dp))
                                    Text(
                                        text = "90d Twin • ${cashflowTwin.payCycleBaseline.mode.badge}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryTextOnSoft,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .shadow(if (AppThemeState.isPitchBlack) 0.dp else 5.dp, CircleShape)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Primary700, Primary500, MintWave)
                                )
                            )
                            .border(2.5.dp, CanvasLight, CircleShape)
                            .clickable(onClick = onOpenDrawer),
                        contentAlignment = Alignment.Center
                    ) {
                        if (profileBitmap != null) {
                            Image(
                                bitmap = profileBitmap!!,
                                contentDescription = "Profile",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = displayName.take(1).uppercase(),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 3-Pillar Metric Cards (Unobstructed)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PillarStatCard(
                        icon = Icons.Default.SouthWest,
                        iconBg = Success100,
                        iconTint = Success700,
                        amount = if (isDiscreetMode) "••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", displayInflow)}",
                        label = "Inflow",
                        surfaceColor = cardSurfaceColor,
                        borderColor = cardBorderColor,
                        valueColor = headingTextColor,
                        labelColor = subtitleTextColor,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateToLedgerWithFilter(TransactionType.INCOME) }
                    )

                    PillarStatCard(
                        icon = Icons.Default.NorthEast,
                        iconBg = Error100,
                        iconTint = Error700,
                        amount = if (isDiscreetMode) "••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", displayExpenses)}",
                        label = "Expenses",
                        surfaceColor = cardSurfaceColor,
                        borderColor = cardBorderColor,
                        valueColor = headingTextColor,
                        labelColor = subtitleTextColor,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateToLedgerWithFilter(TransactionType.EXPENSE) }
                    )

                    PillarStatCard(
                        icon = Icons.Default.LocalFireDepartment,
                        iconBg = SoftTealLight,
                        iconTint = SoftTealTextOnSoft,
                        amount = if (isDiscreetMode) "••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", displayAssets)}",
                        label = "SIP Assets",
                        surfaceColor = cardSurfaceColor,
                        borderColor = cardBorderColor,
                        valueColor = headingTextColor,
                        labelColor = subtitleTextColor,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateToLedgerWithFilter(TransactionType.ASSET) }
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }

        // 2. SAMSUNG NOW BAR DECK (Dynamic contextual alerts)
        if (nowBarAlerts.isNotEmpty()) {
            item(key = "now_bar_capsule") {
                VaultNowBar(
                    alerts = nowBarAlerts,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }
        }

        // 3. VIBRANT GRADIENT SAFE-TO-SPEND HERO CARD
        item(key = "fintech_hero_card") {
            val safeFraction = (uiState.metrics.safeToSpendPercentage / 100f).coerceIn(0f, 1f)
            val nextPaydayOrd = formatOrdinalDay(uiState.metrics.nextPaydayDay)
            val isAwaitingPayday = isCurrentMonth &&
                    uiState.metrics.personalIncome <= 0.0 &&
                    (uiState.metrics.isSalaryDelayed || uiState.metrics.daysUntilPayday <= 1)
            val dayWord = if (daysUntilSalary == 1) "day" else "days"

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .tactilePressScale()
                    .shadow(if (AppThemeState.isPitchBlack) 0.dp else 6.dp, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenStsInfo()
                    },
                shape = RoundedCornerShape(22.dp),
                color = Primary700
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Primary800,
                                    Primary700,
                                    Primary600
                                )
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "SAFE TO SPEND",
                                        color = Color.White.copy(alpha = 0.88f),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.7.sp
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.HelpOutline,
                                        contentDescription = "Explain Safe to Spend",
                                        tint = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        shape = AppShapes.pill,
                                        color = Color.White.copy(alpha = 0.18f),
                                        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.28f))
                                    ) {
                                        Text(
                                            text = "${uiState.metrics.safeToSpendPercentage}% Cap",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                if (isDiscreetMode) {
                                    Surface(
                                        shape = AppShapes.chip,
                                        color = Color.White.copy(alpha = 0.15f),
                                        modifier = Modifier.padding(vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = "  ● ● ● ● ●  ",
                                            fontSize = 20.sp,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", animatedSafeToSpend)}",
                                        fontSize = 28.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White,
                                        letterSpacing = (-0.7).sp,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }

                                Spacer(modifier = Modifier.height(3.dp))

                                Text(
                                    text = when {
                                        isPastMonth -> "Month closed • Final safe ledger balance"
                                        uiState.metrics.isSalaryDelayed -> "Salary expected ($nextPaydayOrd) • 1-day safety runway reserved"
                                        isCurrentMonth && isHealthy ->
                                            if (isDiscreetMode) "••••/day safe pace • $daysUntilSalary $dayWord until payday ($nextPaydayOrd)"
                                            else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", safeDailyVelocity)}/day safe pace • $daysUntilSalary $dayWord until payday ($nextPaydayOrd)"
                                        isAwaitingPayday -> "Awaiting salary credit ($nextPaydayOrd) • Reserved for AutoPay"
                                        isCurrentMonth -> "Runway deficit: Spending exceeds safe buffer"
                                        else -> "Projected runway reserved for $daysUntilSalary $dayWord"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (uiState.metrics.isSalaryDelayed || (!isHealthy && isAwaitingPayday)) HeroWarningText else Color.White.copy(alpha = 0.9f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.20f))
                                    .border(0.8.dp, Color.White.copy(alpha = 0.32f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = "Inspect Safe to Spend",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        if (uiState.metrics.safeToSpend <= 0.0 && isCurrentMonth) {
                            val mHero = uiState.metrics
                            val heroCurr = userProfile.currencySymbol
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = AppShapes.panel,
                                color = Color.White.copy(alpha = 0.14f),
                                border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.24f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "SURVIVAL PLAN (${daysUntilSalary}d)",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = HeroWarningText,
                                            letterSpacing = 0.5.sp
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = when {
                                                isDiscreetMode -> "Need ••••"
                                                mHero.survivalCashRequired > 0.0 -> "Need $heroCurr${String.format(Locale.US, "%,.0f", mHero.survivalCashRequired)}"
                                                else -> "Obligations Covered"
                                            },
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                        )
                                        Text(
                                            text = when {
                                                isDiscreetMode -> "Cash vs shortfall hidden"
                                                mHero.survivalGap > 0.0 -> "Held $heroCurr${String.format(Locale.US, "%,.0f", mHero.survivalCashAvailable)} • Short $heroCurr${String.format(Locale.US, "%,.0f", mHero.survivalGap)}"
                                                else -> "Held $heroCurr${String.format(Locale.US, "%,.0f", mHero.survivalCashAvailable)} for dues"
                                            },
                                            fontSize = 10.sp,
                                            color = Color.White.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 10.dp)
                                            .width(1.dp)
                                            .height(34.dp)
                                            .background(Color.White.copy(alpha = 0.24f))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "NEXT ACTION",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White.copy(alpha = 0.78f),
                                            letterSpacing = 0.5.sp
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = when {
                                                isAwaitingPayday && mHero.survivalCashRequired > 0.0 -> "Await/Log salary ($nextPaydayOrd)"
                                                mHero.survivalGap > 0.0 -> "Pause discretionary spend"
                                                else -> "Cover due bills first"
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = when {
                                                isDiscreetMode -> "Tap card to inspect"
                                                isAwaitingPayday && mHero.survivalGap > 0.0 -> "Short $heroCurr${String.format(Locale.US, "%,.0f", mHero.survivalGap)} before payday"
                                                mHero.survivalGap > 0.0 -> "Defer non-essential spends"
                                                else -> "Wait for inflow ($nextPaydayOrd)"
                                            },
                                            fontSize = 9.5.sp,
                                            color = Color.White.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when {
                                        isHealthy -> "Safe Runway Active"
                                        isAwaitingPayday -> "Awaiting Salary"
                                        else -> "Buffer Depleted"
                                    },
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                                Text(
                                    text = "Safe Limit",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.24f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(safeFraction.coerceAtLeast(if (isHealthy) 0.04f else 0f))
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(10.dp)) }

        // 4. SLIM UPCOMING AUTOPAY STRIP (Tappable -> AutoPay Tab)
        item(key = "upcoming_autopay_strip") {
            val hasPending = pendingAutoPayBills.isNotEmpty()
            val billWord = if (pendingAutoPayBills.size == 1) "bill" else "bills"
            val nextPaydayOrd = formatOrdinalDay(uiState.metrics.nextPaydayDay)

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(if (AppThemeState.isPitchBlack) 0.dp else 1.5.dp, AppShapes.panel)
                    .clip(AppShapes.panel)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onNavigateToCommitments()
                    },
                shape = AppShapes.panel,
                color = cardSurfaceColor,
                border = BorderStroke(0.8.dp, cardBorderColor)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (hasPending) Icons.Default.Bolt else Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (hasPending) Warning500 else Success500,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (hasPending) {
                                val amtLabel = if (isDiscreetMode) "••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", pendingAutoPayTotal)}"
                                "Upcoming AutoPay • $amtLabel due (${pendingAutoPayBills.size} $billWord before $nextPaydayOrd)"
                            } else {
                                "All AutoPay commitments settled for this month"
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = headingTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Open AutoPay",
                        tint = subtitleTextColor,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }

        // 5. CATEGORY MATRIX HEADER & 5-WAY SWITCHER (All | Expenses | Income | Assets | Corporate)
        item(key = "matrix_header_and_switcher") {
            val plannedExp = uiState.metrics.plannedExpenses
            val actualExp = uiState.metrics.actualExpenses
            val expDiff = plannedExp - actualExp
            val reimb = uiState.reimbursementStatus

            val liveHeadroomLabel = when (selectedMatrixType) {
                null -> "${activeMatrix.size} Active"
                TransactionType.EXPENSE -> when {
                    plannedExp <= 0 -> "No Target Cap"
                    expDiff >= 0 -> "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", expDiff)} Headroom"
                    else -> "+${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", abs(expDiff))} Over Budget"
                }
                TransactionType.INCOME -> "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", uiState.metrics.actualIncome)} Received"
                TransactionType.ASSET -> "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", uiState.metrics.actualAssets)} Funded"
                TransactionType.CORPORATE -> when {
                    reimb.pendingReimbursement > 0.0 -> "Company owes ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", reimb.pendingReimbursement)}"
                    reimb.excessAdvanceHeld > 0.0 -> "Advance held ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", reimb.excessAdvanceHeld)}"
                    else -> "All Settled"
                }
                TransactionType.TRANSFER -> "Transfers"
            }

            val (headroomBg, headroomText) = when (selectedMatrixType) {
                null -> Primary100 to PrimaryTextOnSoft
                TransactionType.EXPENSE -> if (plannedExp > 0 && expDiff < 0) Error100 to Error700 else Success100 to Success700
                TransactionType.INCOME -> Success100 to Success700
                TransactionType.ASSET -> SoftTealLight to SoftTealTextOnSoft
                TransactionType.CORPORATE -> when {
                    reimb.pendingReimbursement > 0.0 -> Warning100 to Warning700
                    reimb.excessAdvanceHeld > 0.0 -> SoftTealLight to SoftTealTextOnSoft
                    else -> Success100 to Success700
                }
                TransactionType.TRANSFER -> Primary100 to PrimaryTextOnSoft
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Category Matrix",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    color = headingTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                Spacer(modifier = Modifier.width(8.dp))

                val animatedHeadroomBg by animateColorAsState(
                    targetValue = headroomBg,
                    animationSpec = tween(260, easing = AppMotion.EmphasizedDecelerate),
                    label = "headroomBg"
                )
                val animatedHeadroomText by animateColorAsState(
                    targetValue = headroomText,
                    animationSpec = tween(260, easing = AppMotion.EmphasizedDecelerate),
                    label = "headroomText"
                )
                val displayHeadroomLabel = if (isDiscreetMode && selectedMatrixType != null) "••••" else liveHeadroomLabel

                Surface(
                    shape = AppShapes.pill,
                    color = animatedHeadroomBg,
                    border = BorderStroke(0.6.dp, animatedHeadroomText.copy(alpha = 0.30f))
                ) {
                    AnimatedContent(
                        targetState = displayHeadroomLabel,
                        label = "headroomLabelAnim",
                        transitionSpec = { AppMotion.fadeThrough(220) }
                    ) { targetLabel ->
                        Text(
                            text = targetLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = animatedHeadroomText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val matrixFilterOptions = remember {
                listOf<TransactionType?>(
                    null,
                    TransactionType.EXPENSE,
                    TransactionType.INCOME,
                    TransactionType.ASSET,
                    TransactionType.CORPORATE
                )
            }
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
                val minRequiredWidth = 355.dp * fontScale
                val needsScroll = maxWidth < minRequiredWidth
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (needsScroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                ) {
                    AnimatedSegmentedBar(
                        items = matrixFilterOptions,
                        selectedItem = selectedMatrixType,
                        onSelect = { selectedMatrixType = it },
                        modifier = if (needsScroll) Modifier.width(minRequiredWidth) else Modifier.fillMaxWidth(),
                        labelProvider = { type ->
                            when (type) {
                                null -> "All"
                                TransactionType.EXPENSE -> "Expenses"
                                TransactionType.INCOME -> "Income"
                                TransactionType.ASSET -> "Assets"
                                TransactionType.CORPORATE -> "Corporate"
                                TransactionType.TRANSFER -> "Transfers"
                            }
                        },
                        activeColorProvider = { type ->
                            when (type) {
                                null -> Primary600
                                TransactionType.EXPENSE -> Error500
                                TransactionType.INCOME -> Success500
                                TransactionType.ASSET -> SoftTeal
                                TransactionType.CORPORATE -> Warning700
                                TransactionType.TRANSFER -> TransferAccent
                            }
                        },
                        containerColor = Neutral100,
                        indicatorColor = PopupSurface,
                        containerShape = AppShapes.pill,
                        indicatorShape = AppShapes.pill,
                        containerPadding = 3.dp,
                        itemVerticalPadding = 8.dp,
                        fontSize = 10.5.sp
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        item(key = "category_matrix_animated_body") {
            val matrixOrder = remember {
                mapOf<TransactionType?, Int>(
                    null to 0,
                    TransactionType.EXPENSE to 1,
                    TransactionType.INCOME to 2,
                    TransactionType.ASSET to 3,
                    TransactionType.CORPORATE to 4
                )
            }
            AnimatedContent(
                targetState = selectedMatrixType,
                label = "categoryMatrixBodyTransition",
                transitionSpec = {
                    val fromIdx = matrixOrder[initialState] ?: 0
                    val toIdx = matrixOrder[targetState] ?: 0
                    AppMotion.directionalSlide(
                        isForward = toIdx >= fromIdx,
                        slideFraction = 0.14f,
                        durationMillis = 300
                    )
                }
            ) { targetMatrixType ->
                val targetMatrixRows = remember(uiState.categories, targetMatrixType) {
                    uiState.categories
                        .filter { cat ->
                            cat.category.isNotBlank() &&
                                cat.type != TransactionType.TRANSFER &&
                                (targetMatrixType == null || cat.type == targetMatrixType)
                        }
                        .sortedByDescending { it.actualAmount }
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    // Plain-English "Who Owes Whom" Banner when Corporate tab is active
                    if (targetMatrixType == TransactionType.CORPORATE) {
                        run {
                val curr = userProfile.currencySymbol
                val reimb = uiState.reimbursementStatus
                val m = uiState.metrics

                val (statusTitle, statusBg, statusTint, statusIcon) = when {
                    reimb.pendingReimbursement > 0.0 -> Quad(
                        if (isDiscreetMode) "Company owes you ••••" else "Company owes you $curr${String.format(Locale.US, "%,.0f", reimb.pendingReimbursement)}",
                        Warning100,
                        Warning700,
                        Icons.Default.Schedule
                    )
                    reimb.excessAdvanceHeld > 0.0 -> Quad(
                        if (isDiscreetMode) "Company advance held: ••••" else "Company advance held: $curr${String.format(Locale.US, "%,.0f", reimb.excessAdvanceHeld)}",
                        SoftTealLight,
                        SoftTealTextOnSoft,
                        Icons.Default.AccountBalanceWallet
                    )
                    else -> Quad(
                        "All settled (${curr}0 balance)",
                        Success100,
                        Success700,
                        Icons.Default.CheckCircle
                    )
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .shadow(if (AppThemeState.isPitchBlack) 0.dp else 2.dp, AppShapes.card),
                    shape = AppShapes.card,
                    color = CardWhite,
                    border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.7f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f, fill = false),
                                shape = AppShapes.pill,
                                color = statusBg,
                                border = BorderStroke(0.6.dp, statusTint.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = statusIcon,
                                        contentDescription = null,
                                        tint = statusTint,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = statusTitle,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = statusTint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }

                            if (!isDiscreetMode && m.priorClosingPendingReimbursement > 0.0) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${uiState.handoverStatus.prevMonthLabel} end: $curr${String.format(Locale.US, "%,.0f", m.priorClosingPendingReimbursement)}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        val netCorpPocket = m.workExpenses - m.corporateReimbursements
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = AppShapes.panel,
                                color = CanvasLight,
                                border = BorderStroke(0.6.dp, BorderLight)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp)) {
                                    Text(
                                        text = "Paid Work (-)",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isDiscreetMode) "••••" else "-$curr${String.format(Locale.US, "%,.0f", m.workExpenses)}",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Warning700,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }

                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = AppShapes.panel,
                                color = CanvasLight,
                                border = BorderStroke(0.6.dp, BorderLight)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp)) {
                                    Text(
                                        text = "From Co. (+)",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isDiscreetMode) "••••" else "+$curr${String.format(Locale.US, "%,.0f", m.corporateReimbursements)}",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Success700,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }

                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = AppShapes.panel,
                                color = CanvasLight,
                                border = BorderStroke(0.6.dp, BorderLight)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp)) {
                                    Text(
                                        text = "From Pocket",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = when {
                                            isDiscreetMode -> "••••"
                                            netCorpPocket >= 0.0 -> "$curr${String.format(Locale.US, "%,.0f", netCorpPocket)}"
                                            else -> "+$curr${String.format(Locale.US, "%,.0f", abs(netCorpPocket))}"
                                        },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (netCorpPocket > 0.0) PrimaryAccent else Success700,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(CanvasLight)
                                .border(0.6.dp, BorderLight, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Total Cash Out-of-Pocket (incl. Personal)",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextMuted,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isDiscreetMode) "••••" else "$curr${String.format(Locale.US, "%,.0f", m.totalPocketOutflowInclWork)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = TextDark,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(AppShapes.pill)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenCorporateCommand()
                                },
                            shape = AppShapes.pill,
                            color = Primary50,
                            border = BorderStroke(0.7.dp, Primary200)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.FolderShared, contentDescription = null, tint = PrimaryTextOnSoft, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Claim Folders, Receipts & HR PDF Packet",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryTextOnSoft,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Clickable Debt & Obligations Banner when Expenses tab is active
        if (targetMatrixType == TransactionType.EXPENSE) {
            run {
                val curr = userProfile.currencySymbol
                val m = uiState.metrics
                val hasDebt = m.totalDebtOwed > 0.0
                val pillBg = if (hasDebt) Error100 else Success100
                val pillTint = if (hasDebt) Error700 else Success700
                val pillText = when {
                    isDiscreetMode -> "Total Debt Owed: ••••"
                    hasDebt -> "Total Debt Owed: $curr${String.format(Locale.US, "%,.0f", m.totalDebtOwed)}"
                    else -> "Debt & Obligations • Settled"
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .shadow(if (AppThemeState.isPitchBlack) 0.dp else 2.dp, AppShapes.card)
                        .clip(AppShapes.card)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNavigateToWealthLoans()
                        },
                    shape = AppShapes.card,
                    color = CardWhite,
                    border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.7f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f, fill = false),
                                shape = AppShapes.pill,
                                color = pillBg,
                                border = BorderStroke(0.6.dp, pillTint.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (hasDebt) Icons.Default.CreditCard else Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = pillTint,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = pillText,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = pillTint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Manage Debt",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryAccent,
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = "Open Debt Tracker",
                                    tint = PrimaryAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = AppShapes.panel,
                                color = CanvasLight,
                                border = BorderStroke(0.6.dp, BorderLight)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                    Text(
                                        text = "Paid This Month",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextMuted
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isDiscreetMode) "••••" else "$curr${String.format(Locale.US, "%,.0f", m.monthDebtPaid)}",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Black,
                                        color = PrimaryAccent,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }

                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = AppShapes.panel,
                                color = CanvasLight,
                                border = BorderStroke(0.6.dp, BorderLight)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                    Text(
                                        text = "Active Liabilities",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextMuted
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    val activeOpenDebts = uiState.debtHoldings.count { !it.entity.isArchived && it.remainingAmount > 0.0 }
                                    Text(
                                        text = when {
                                            uiState.debtHoldings.none { !it.entity.isArchived } -> "None added"
                                            activeOpenDebts == 0 -> "All settled"
                                            else -> "$activeOpenDebts active"
                                        },
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Black,
                                        color = TextDark
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Clickable Friends & Loans Out Banner when Assets tab is active
        if (targetMatrixType == TransactionType.ASSET) {
            run {
                val curr = userProfile.currencySymbol
                val m = uiState.metrics
                val hasReceivable = m.activeFriendLoansReceivable > 0.0
                val pillBg = if (hasReceivable) SoftTealLight else Success100
                val pillTint = if (hasReceivable) SoftTealTextOnSoft else Success700
                val pillText = when {
                    isDiscreetMode -> "Friends Owe You: ••••"
                    hasReceivable -> "Friends owe you $curr${String.format(Locale.US, "%,.0f", m.activeFriendLoansReceivable)}"
                    else -> "Friend Loans • Settled"
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .shadow(if (AppThemeState.isPitchBlack) 0.dp else 2.dp, AppShapes.card)
                        .clip(AppShapes.card)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNavigateToWealthLoans()
                        },
                    shape = AppShapes.card,
                    color = CardWhite,
                    border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.7f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f, fill = false),
                                shape = AppShapes.pill,
                                color = pillBg,
                                border = BorderStroke(0.6.dp, pillTint.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.People,
                                        contentDescription = null,
                                        tint = pillTint,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = pillText,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = pillTint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Full Ledger",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryAccent,
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = "Open Friends Loans Ledger",
                                    tint = PrimaryAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = AppShapes.panel,
                                color = CanvasLight,
                                border = BorderStroke(0.6.dp, BorderLight)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                    Text(
                                        text = "Lent This Month (+)",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextMuted
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isDiscreetMode) "••••" else "$curr${String.format(Locale.US, "%,.0f", m.monthLoansGiven)}",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Black,
                                        color = SoftTeal,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }

                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = AppShapes.panel,
                                color = CanvasLight,
                                border = BorderStroke(0.6.dp, BorderLight)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                    Text(
                                        text = "Paid Back (-)",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextMuted
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isDiscreetMode) "••••" else "$curr${String.format(Locale.US, "%,.0f", m.monthLoanPaybacks)}",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Success700,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. CATEGORY MATRIX ROWS
        if (targetMatrixType == null) {
            run {
                val curr = userProfile.currencySymbol
                val m = uiState.metrics
                val reimb = uiState.reimbursementStatus

                val expenseCount = uiState.categories.count { it.type == TransactionType.EXPENSE && !it.isReimbursableFloat }
                val incomeCount = uiState.categories.count { it.type == TransactionType.INCOME && !it.isReimbursableFloat }
                val assetCount = uiState.categories.count { it.type == TransactionType.ASSET }
                val corpCount = uiState.categories.count { it.type == TransactionType.CORPORATE || it.isReimbursableFloat }

                val expSubtitle = when {
                    isDiscreetMode -> "$expenseCount active ${if (expenseCount == 1) "category" else "categories"}"
                    m.plannedExpenses > 0.0 -> {
                        val diff = m.plannedExpenses - m.actualExpenses
                        if (diff >= 0.0) "$curr${String.format(Locale.US, "%,.0f", diff)} left of $curr${String.format(Locale.US, "%,.0f", m.plannedExpenses)}"
                        else "Over by $curr${String.format(Locale.US, "%,.0f", abs(diff))} • $expenseCount cats"
                    }
                    else -> "$expenseCount active ${if (expenseCount == 1) "category" else "categories"}"
                }

                val incSubtitle = when {
                    isDiscreetMode -> "$incomeCount active ${if (incomeCount == 1) "category" else "categories"}"
                    m.plannedIncome > 0.0 -> "Planned: $curr${String.format(Locale.US, "%,.0f", m.plannedIncome)} • $incomeCount ${if (incomeCount == 1) "cat" else "cats"}"
                    else -> if (incomeCount == 0) "No income logged yet" else "$incomeCount active ${if (incomeCount == 1) "category" else "categories"}"
                }

                val assetSubtitle = when {
                    isDiscreetMode -> "$assetCount active ${if (assetCount == 1) "category" else "categories"}"
                    m.plannedAssets > 0.0 -> "Target: $curr${String.format(Locale.US, "%,.0f", m.plannedAssets)} • $assetCount ${if (assetCount == 1) "cat" else "cats"}"
                    else -> "$assetCount active ${if (assetCount == 1) "category" else "categories"}"
                }

                val corpSubtitle = when {
                    isDiscreetMode -> "$corpCount active ${if (corpCount == 1) "category" else "categories"}"
                    reimb.pendingReimbursement > 0.0 -> "Company owes you $curr${String.format(Locale.US, "%,.0f", reimb.pendingReimbursement)}"
                    reimb.excessAdvanceHeld > 0.0 -> "Company advance held: $curr${String.format(Locale.US, "%,.0f", reimb.excessAdvanceHeld)}"
                    m.workExpenses > 0.0 || m.corporateReimbursements > 0.0 ->
                        "All settled • Paid $curr${String.format(Locale.US, "%,.0f", m.workExpenses)} • Recv $curr${String.format(Locale.US, "%,.0f", m.corporateReimbursements)}"
                    else -> "All settled • No work float"
                }

                val corpPrimaryAmount = when {
                    reimb.pendingReimbursement > 0.0 -> reimb.pendingReimbursement
                    reimb.excessAdvanceHeld > 0.0 -> reimb.excessAdvanceHeld
                    m.workExpenses > 0.0 -> m.workExpenses
                    else -> m.corporateReimbursements
                }

                val corpAccentColor = when {
                    reimb.pendingReimbursement > 0.0 -> Warning700
                    reimb.excessAdvanceHeld > 0.0 -> SoftTeal
                    else -> Success500
                }

                val corpBadgeLabel = when {
                    reimb.pendingReimbursement > 0.0 -> "Owed to you"
                    reimb.excessAdvanceHeld > 0.0 -> "Advance held"
                    m.workExpenses > 0.0 || m.corporateReimbursements > 0.0 -> "Settled"
                    else -> null
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(if (AppThemeState.isPitchBlack) 0.dp else 3.dp, AppShapes.card),
                    shape = AppShapes.card,
                    color = CardWhite,
                    border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        SegmentSummaryRow(
                            title = "Expenses",
                            subtitle = expSubtitle,
                            amount = if (isDiscreetMode) "••••" else "$curr${String.format(Locale.US, "%,.0f", m.actualExpenses)}",
                            icon = Icons.Default.NorthEast,
                            accentColor = Error700,
                            progressFraction = if (m.plannedExpenses > 0.0) (m.actualExpenses / m.plannedExpenses).toFloat().coerceIn(0f, 1f) else null,
                            percentageLabel = if (m.plannedExpenses > 0.0) "${((m.actualExpenses / m.plannedExpenses) * 100).toInt()}%" else null,
                            onClick = { selectedMatrixType = TransactionType.EXPENSE }
                        )
                        HorizontalDivider(color = BorderLight.copy(alpha = 0.5f), thickness = 0.6.dp)

                        SegmentSummaryRow(
                            title = "Income",
                            subtitle = incSubtitle,
                            amount = if (isDiscreetMode) "••••" else "$curr${String.format(Locale.US, "%,.0f", m.actualIncome)}",
                            icon = Icons.Default.SouthWest,
                            accentColor = Success700,
                            progressFraction = if (m.plannedIncome > 0.0) (m.actualIncome / m.plannedIncome).toFloat().coerceIn(0f, 1f) else null,
                            percentageLabel = if (m.plannedIncome > 0.0) "${((m.actualIncome / m.plannedIncome) * 100).toInt()}%" else null,
                            onClick = { selectedMatrixType = TransactionType.INCOME }
                        )
                        HorizontalDivider(color = BorderLight.copy(alpha = 0.5f), thickness = 0.6.dp)

                        SegmentSummaryRow(
                            title = "Assets",
                            subtitle = assetSubtitle,
                            amount = if (isDiscreetMode) "••••" else "$curr${String.format(Locale.US, "%,.0f", m.actualAssets)}",
                            icon = Icons.Default.Savings,
                            accentColor = SoftTeal,
                            progressFraction = if (m.plannedAssets > 0.0) (m.actualAssets / m.plannedAssets).toFloat().coerceIn(0f, 1f) else null,
                            percentageLabel = if (m.plannedAssets > 0.0) "${((m.actualAssets / m.plannedAssets) * 100).toInt()}%" else null,
                            onClick = { selectedMatrixType = TransactionType.ASSET }
                        )
                        HorizontalDivider(color = BorderLight.copy(alpha = 0.5f), thickness = 0.6.dp)

                        SegmentSummaryRow(
                            title = "Corporate",
                            subtitle = corpSubtitle,
                            amount = if (isDiscreetMode) "••••" else "$curr${String.format(Locale.US, "%,.0f", corpPrimaryAmount)}",
                            icon = Icons.Default.BusinessCenter,
                            accentColor = corpAccentColor,
                            progressFraction = null,
                            percentageLabel = corpBadgeLabel,
                            onClick = { selectedMatrixType = TransactionType.CORPORATE }
                        )
                    }
                }
            }
        } else if (targetMatrixRows.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.card,
                color = CardWhite
            ) {
                Box(modifier = Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(text = "No active entries in this segment", fontSize = 12.sp, color = TextMuted)
                }
            }
        } else {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(if (AppThemeState.isPitchBlack) 0.dp else 3.dp, AppShapes.card),
                shape = AppShapes.card,
                color = CardWhite,
                border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    targetMatrixRows.forEachIndexed { index, cat ->
                        val isLegacy = remember(uiState.masterCategories, cat) {
                            uiState.masterCategories.any { it.name.equals(cat.category, ignoreCase = true) && it.type == cat.type && it.isLegacy }
                        }
                        val isNew = remember(uiState.masterCategories, cat) {
                            uiState.masterCategories.any { it.name.equals(cat.category, ignoreCase = true) && it.type == cat.type && it.isNew }
                        }
                        val mapKey = "${cat.type.name}_${cat.category}"

                        CategoryMatrixRow(
                            cat = cat,
                            isExpanded = expandedCategories[mapKey] ?: false,
                            onToggleExpand = {
                                expandedCategories[mapKey] = !(expandedCategories[mapKey] ?: false)
                            },
                            currencySymbol = userProfile.currencySymbol,
                            isDiscreetMode = isDiscreetMode,
                            isLegacy = isLegacy,
                            isNew = isNew
                        )
                        if (index < targetMatrixRows.lastIndex) {
                            HorizontalDivider(color = BorderLight.copy(alpha = 0.5f), thickness = 0.6.dp)
                        }
                    }
                }
            }
        }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun SegmentSummaryRow(
    title: String,
    subtitle: String,
    amount: String,
    icon: ImageVector,
    accentColor: Color,
    progressFraction: Float?,
    percentageLabel: String?,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .tactilePressScale(pressedScale = 0.985f)
            .clip(RoundedCornerShape(10.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(vertical = 10.dp, horizontal = 2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(AppShapes.chip)
                        .background(accentColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = amount,
                        fontWeight = FontWeight.Black,
                        fontSize = 14.5.sp,
                        color = TextDark,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                    if (!percentageLabel.isNullOrBlank()) {
                        Text(
                            text = percentageLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = "Open $title",
                    tint = TextMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (progressFraction != null) {
            val animatedSegmentProgress by animateFloatAsState(
                targetValue = progressFraction,
                animationSpec = tween(durationMillis = 480, easing = AppMotion.EmphasizedDecelerate),
                label = "segmentProgressAnim"
            )
            Spacer(modifier = Modifier.height(7.dp))
            LinearProgressIndicator(
                progress = { animatedSegmentProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.5.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = accentColor,
                trackColor = BorderLight.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
private fun PillarStatCard(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    amount: String,
    label: String,
    surfaceColor: Color,
    borderColor: Color,
    valueColor: Color,
    labelColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        modifier = modifier
            .tactilePressScale()
            .shadow(if (AppThemeState.isPitchBlack) 0.dp else 2.dp, AppShapes.card)
            .clip(AppShapes.card)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        shape = AppShapes.card,
        color = surfaceColor,
        border = BorderStroke(0.8.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(AppShapes.chip)
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = amount,
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = label,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CategoryMatrixRow(
    cat: CategoryPerformance,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    currencySymbol: String,
    isDiscreetMode: Boolean,
    isLegacy: Boolean = false,
    isNew: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    val rotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(200),
        label = "arrowRotation"
    )

    val isTargetOriented = cat.type == TransactionType.INCOME ||
            cat.type == TransactionType.ASSET ||
            (cat.type == TransactionType.CORPORATE && cat.category.equals("Reimbursements & Claims", ignoreCase = true))

    val isOverBudgetRow = cat.plannedAmount > 0.0 &&
            cat.actualAmount > cat.plannedAmount &&
            !isTargetOriented

    val progressFraction = if (cat.plannedAmount > 0) {
        (cat.actualAmount / cat.plannedAmount).toFloat().coerceIn(0f, 1f)
    } else 1f

    val utilizationPercentage = if (cat.plannedAmount > 0) {
        ((cat.actualAmount / cat.plannedAmount) * 100).toInt()
    } else 100

    val progressColor = when {
        isOverBudgetRow -> Error500
        cat.type == TransactionType.INCOME -> Success500
        cat.type == TransactionType.ASSET -> SoftTeal
        cat.type == TransactionType.CORPORATE -> Warning500
        utilizationPercentage >= 85 -> Warning500
        else -> Primary600
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggleExpand()
            }
            .padding(vertical = 8.dp, horizontal = 2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(AppShapes.chip)
                        .background(if (isLegacy) Warning100 else progressColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = cat.category.take(1).uppercase(),
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        color = if (isLegacy) Warning700 else progressColor
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = cat.category,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )

                        if (isLegacy) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Surface(
                                shape = AppShapes.pill,
                                color = Warning100,
                                border = BorderStroke(0.6.dp, Warning500)
                            ) {
                                Text(
                                    text = "Legacy",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Warning700,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        } else if (isNew) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(Success500)
                            )
                        }

                        if (isOverBudgetRow) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Surface(
                                shape = AppShapes.pill,
                                color = Error100,
                                border = BorderStroke(0.5.dp, Error500.copy(alpha = 0.35f)),
                                modifier = Modifier.wrapContentWidth()
                            ) {
                                Text(
                                    text = "Over",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Error700,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    val statusText = if (cat.plannedAmount > 0) {
                        val diff = cat.actualAmount - cat.plannedAmount
                        if (isDiscreetMode) {
                            "Target configured"
                        } else if (isTargetOriented) {
                            if (diff >= 0) {
                                "Target achieved (+${currencySymbol}${String.format(Locale.US, "%,.0f", diff)})"
                            } else {
                                "${currencySymbol}${String.format(Locale.US, "%,.0f", abs(diff))} needed to reach target"
                            }
                        } else {
                            val remaining = cat.plannedAmount - cat.actualAmount
                            if (remaining >= 0) {
                                "$currencySymbol${String.format(Locale.US, "%,.0f", remaining)} left of $currencySymbol${String.format(Locale.US, "%,.0f", cat.plannedAmount)}"
                            } else {
                                "Exceeded by $currencySymbol${String.format(Locale.US, "%,.0f", abs(remaining))}"
                            }
                        }
                    } else {
                        val maskedOrActual = if (isDiscreetMode) "••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", cat.actualAmount)}"
                        if (isLegacy) {
                            "Retiring next month • Logged: $maskedOrActual"
                        } else if (cat.type == TransactionType.CORPORATE) {
                            if (cat.category.equals("Reimbursements & Claims", ignoreCase = true)) {
                                "Received from company: $maskedOrActual"
                            } else {
                                "Paid for work: $maskedOrActual"
                            }
                        } else {
                            "No target limit configured"
                        }
                    }

                    val statusColor = when {
                        isOverBudgetRow -> Error700
                        isTargetOriented && cat.plannedAmount > 0 && cat.actualAmount >= cat.plannedAmount -> Success700
                        else -> TextMuted
                    }

                    Text(
                        text = statusText,
                        fontSize = 11.sp,
                        fontWeight = if (isOverBudgetRow) FontWeight.SemiBold else FontWeight.Normal,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (isDiscreetMode) "••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", cat.actualAmount)}",
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        color = if (isOverBudgetRow) Error700 else TextDark,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                    if (cat.plannedAmount > 0) {
                        Text(
                            text = "$utilizationPercentage%",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = progressColor,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = "Expand",
                    tint = TextMuted,
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(rotation)
                )
            }
        }

        if (cat.plannedAmount > 0) {
            val animatedCatProgress by animateFloatAsState(
                targetValue = progressFraction,
                animationSpec = tween(durationMillis = 480, easing = AppMotion.EmphasizedDecelerate),
                label = "catProgressAnim"
            )
            Spacer(modifier = Modifier.height(7.dp))
            LinearProgressIndicator(
                progress = { animatedCatProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.5.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = progressColor,
                trackColor = BorderLight.copy(alpha = 0.5f)
            )
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(tween(280, easing = AppMotion.EmphasizedDecelerate)) + fadeIn(tween(240)),
            exit = shrinkVertically(tween(220, easing = AppMotion.EmphasizedDecelerate)) + fadeOut(tween(180))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CanvasLight)
                    .padding(10.dp)
            ) {
                if (cat.activeSubcategories.isEmpty()) {
                    Text(text = "No logged transactions in subcategories", fontSize = 11.sp, color = TextMuted)
                } else {
                    Text(
                        text = "SUBCATEGORY CONTRIBUTIONS",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Black,
                        color = TextMuted,
                        letterSpacing = 0.5.sp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )

                    cat.activeSubcategories.forEach { sub ->
                        val subPercentage = if (cat.actualAmount > 0) {
                            ((sub.amount / cat.actualAmount) * 100).toInt()
                        } else 0

                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(progressColor)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = sub.name,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = TextDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Text(
                                    text = if (isDiscreetMode) "•••• ($subPercentage%)" else "$currencySymbol${String.format(Locale.US, "%,.2f", sub.amount)} ($subPercentage%)",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                            }
                            Spacer(modifier = Modifier.height(2.5.dp))
                            LinearProgressIndicator(
                                progress = { (subPercentage / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(1.5.dp)),
                                color = progressColor.copy(alpha = 0.65f),
                                trackColor = BorderLight.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }
        }
    }
}
