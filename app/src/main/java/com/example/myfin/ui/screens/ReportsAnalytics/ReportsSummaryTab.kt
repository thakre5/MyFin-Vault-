package com.example.myfin.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.data.TransactionEntity
import com.example.myfin.ui.theme.*
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

@Composable
fun ReportsSummaryTab(
    userProfileCurrency: String,
    totalIncome: Double,
    netSurplus: Double,
    fixedOutflow: Double,
    variableOutflow: Double,
    selectedVelocityRange: VelocityRange,
    onSelectVelocityRange: (VelocityRange) -> Unit,
    selectedTimeRange: TimeRangeFilter,
    onSelectTimeRange: (TimeRangeFilter) -> Unit,
    plannedBudget: Double,
    safeToSpend: Double,
    spendData: List<DailySpendData>,
    trajectoryData: List<TrajectoryPointData>,
    allTransactions: List<TransactionEntity>,
    isDiscreet: Boolean,
    onOpenMetricInfo: (ChartMetricInfo) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var showLocalVelocityMenu by remember { mutableStateOf(false) }

    val totalOutflow = fixedOutflow + variableOutflow
    val totalPeriodExpenses = spendData.sumOf { it.totalAmount }
    val daysCount = remember(selectedTimeRange) {
        val now = Calendar.getInstance()
        when (selectedTimeRange) {
            TimeRangeFilter.THIS_WEEK -> 7.0
            TimeRangeFilter.THIS_MONTH -> now.get(Calendar.DAY_OF_MONTH).coerceAtLeast(1).toDouble()
            TimeRangeFilter.LAST_MONTH -> {
                val lastMonthCal = Calendar.getInstance().apply { add(Calendar.MONTH, -1) }
                lastMonthCal.getActualMaximum(Calendar.DAY_OF_MONTH).toDouble()
            }
            TimeRangeFilter.THIS_YEAR -> now.get(Calendar.DAY_OF_YEAR).coerceAtLeast(1).toDouble()
        }
    }
    val dailyBurn = totalPeriodExpenses / daysCount

    val scaledPeriodBudget = remember(plannedBudget, selectedTimeRange) {
        when (selectedTimeRange) {
            TimeRangeFilter.THIS_WEEK -> plannedBudget * (7.0 / 30.0)
            TimeRangeFilter.THIS_MONTH, TimeRangeFilter.LAST_MONTH -> plannedBudget
            TimeRangeFilter.THIS_YEAR -> plannedBudget * 12.0
        }
    }

    val totalBudget = if (scaledPeriodBudget > 0) scaledPeriodBudget else (totalIncome.takeIf { it > 0 } ?: (totalOutflow * 1.25).coerceAtLeast(1.0))
    val retentionRate = if (totalIncome > 0) ((netSurplus / totalIncome) * 100).coerceIn(-100.0, 100.0) else 0.0
    val commitmentLoad = if (totalBudget > 0) ((fixedOutflow / totalBudget) * 100).coerceIn(0.0, 100.0) else 0.0
    val finalTarget = trajectoryData.lastOrNull()?.targetCumulative ?: scaledPeriodBudget

    // =========================================================
    // CANONICAL UNIFIED METRIC DEFINITIONS (GRAPH & TITLE SYNC)
    // =========================================================

    val capitalRetentionInfo = remember(userProfileCurrency, totalIncome, netSurplus, retentionRate, spendData.size, selectedTimeRange, isDiscreet) {
        val inStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", totalIncome)}"
        val netStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", netSurplus)} (${String.format(Locale.US, "%,.1f", retentionRate)}%)"
        ChartMetricInfo(
            title = "Capital Retention & Flow Waves",
            subtitle = "Net Saved vs. Verified Outflow Silhouette",
            formula = "Retention % = ((Personal Inflow - Lifestyle Burn - Assets) / Personal Inflow) * 100",
            breakdown = "Personal Inflow: $inStr | Net Retained: $netStr\nMeasured across ${spendData.size} active segments in ${selectedTimeRange.label}.",
            visualElements = listOf(
                "Teal/Cobalt Top Wave" to "Total daily/weekly outflow volume trajectory.",
                "Coral/Slate Lower Wave" to "Essential fixed non-negotiable commitments baseline.",
                "Wave Spread" to "Distance between ribbons represents variable lifestyle burn.",
                "Retained Badge" to "Total liquid and invested capital preserved in this cycle."
            ),
            advice = "A retention rate above 20% indicates healthy financial compounding. Keeping the spread between waves narrow prevents lifestyle creep."
        )
    }

    val allocationBreakdownInfo = remember(userProfileCurrency, fixedOutflow, variableOutflow, totalBudget, commitmentLoad, retentionRate, isDiscreet) {
        val fixStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", fixedOutflow)}"
        val varStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", variableOutflow)}"
        ChartMetricInfo(
            title = "Allocation Breakdown & Rings",
            subtitle = "Fixed Obligations vs. Discretionary Living",
            formula = "Commitment Load % = (Fixed Outflow / Total Budget) * 100",
            breakdown = "Fixed AutoPay: $fixStr (${commitmentLoad.toInt()}% of budget)\nVariable Spend: $varStr\nBudget Protected: ${retentionRate.coerceAtLeast(0.0).toInt()}%",
            visualElements = listOf(
                "Outer Cobalt Ring" to "Variable discretionary living spend volume.",
                "Inner Coral Ring" to "Fixed non-negotiable AutoPay obligations and bills.",
                "Center Percentage" to "Share of budget retained after all expenses."
            ),
            advice = "Keeping Fixed AutoPay commitments under 50% guarantees an ample safe-to-spend buffer for unpredicted costs."
        )
    }

    val outflowVelocityInfo = remember(userProfileCurrency, dailyBurn, selectedTimeRange, isDiscreet) {
        val burnStr = if (isDiscreet) "••••/day" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", dailyBurn)}/day"
        ChartMetricInfo(
            title = "Outflow Velocity Stack",
            subtitle = "Burn Rate Distribution (${selectedTimeRange.label})",
            formula = "Daily Burn = Total Outflow / Elapsed Days",
            breakdown = "Active cycle burn velocity: $burnStr across ${selectedTimeRange.label}.",
            visualElements = listOf(
                "Coral Base Segment" to "Essential fixed bill proportion.",
                "Cobalt Top Segment" to "Variable discretionary spend proportion.",
                "Bar Height" to "Total daily or weekly cash outflow."
            ),
            advice = "Track spike intervals to isolate whether fixed bills or discretionary surges caused the surge."
        )
    }

    val velocityDensityInfo = remember(allTransactions.size) {
        ChartMetricInfo(
            title = "Velocity Density",
            subtitle = "28-Day Transaction Impulse Frequency",
            formula = "Density = Count(Transactions per Day) over 28 Days",
            breakdown = "Tracks purchasing friction and how frequently transactions are logged across consecutive days.",
            visualElements = listOf(
                "Taller Bars" to "Days with high transaction frequency (>4 purchases).",
                "Muted Slate Bars" to "Zero-spend or low-frequency recovery days."
            ),
            advice = "Cluster spending into fewer days to cultivate 'no-spend' buffer days and reduce emotional micro-burn."
        )
    }

    val cumulativeTrajectoryInfo = remember(userProfileCurrency, selectedVelocityRange, finalTarget, isDiscreet) {
        val targetStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", finalTarget)}"
        ChartMetricInfo(
            title = "Cumulative Burn Trajectory",
            subtitle = "Pacing vs. Target Allowance (${selectedVelocityRange.label})",
            formula = "Variance = Target Linear Line - Actual Cumulative Curve",
            breakdown = "Target budget ceiling: $targetStr across ${selectedVelocityRange.label}.",
            visualElements = listOf(
                "Teal Straight Line" to "Linear target pace limit.",
                "Cobalt Curved Line" to "Your actual cumulative spending burn-down curve.",
                "Final End Point" to "Total realized burn at the latest measured interval."
            ),
            advice = "If the cobalt curve stays below the teal line, you are operating strictly within your planned budget allowance."
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
            .padding(
                top = 4.dp,
                bottom = 124.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            )
    ) {
        // 1. CAPITAL RETENTION HERO CARD
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(if (AppThemeState.isPitchBlack) 0.dp else 3.dp, RoundedCornerShape(24.dp))
                .clip(RoundedCornerShape(24.dp))
                .clickable { onOpenMetricInfo(capitalRetentionInfo) },
            shape = RoundedCornerShape(24.dp),
            color = CardWhite,
            border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.8f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(0.95f)) {
                    Text(
                        text = if (isDiscreet) "••••" else String.format(Locale.US, "%.1f%%", retentionRate),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Black,
                        color = TextDark,
                        letterSpacing = (-0.6).sp,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "CAPITAL RETENTION",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            color = TextMuted,
                            letterSpacing = 0.6.sp
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Icon(Icons.Default.Info, contentDescription = null, tint = TextMuted, modifier = Modifier.size(11.dp))
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = if (isDiscreet) "••••" else if (netSurplus >= 0) "$userProfileCurrency${String.format(Locale.US, "%,.0f", netSurplus)} retained" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", abs(netSurplus))} deficit",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (netSurplus >= 0) SoftTealTextOnSoft else Error700,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1.55f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    InteractiveDualGlowWaveCanvas(
                        spendData = spendData,
                        currencySymbol = userProfileCurrency,
                        isDiscreet = isDiscreet,
                        onOpenInfo = { onOpenMetricInfo(capitalRetentionInfo) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        spendData.forEach { step ->
                            Text(
                                text = step.dayLabel,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextMuted.copy(alpha = 0.7f),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // 2. ALLOCATION BREAKDOWN
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenMetricInfo(allocationBreakdownInfo) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Allocation Breakdown",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = TextDark
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Default.Info, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
                }
                Text(
                    text = "Commitments load vs. active safe-to-spend reserve",
                    fontSize = 11.5.sp,
                    color = TextMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(148.dp)
                    .clickable { onOpenMetricInfo(allocationBreakdownInfo) },
                contentAlignment = Alignment.Center
            ) {
                ConcentricRingsDonutCanvas(
                    fixedAmount = fixedOutflow,
                    variableAmount = variableOutflow
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (isDiscreet) "••%" else "${retentionRate.coerceAtLeast(0.0).toInt()}%",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        color = TextDark,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = "Protected",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextMuted
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = AppShapes.panel,
                    color = CardWhite,
                    border = BorderStroke(0.7.dp, BorderLight),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenMetricInfo(allocationBreakdownInfo) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Error500)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Fixed AutoPay", fontSize = 11.sp, color = TextMuted, fontWeight = FontWeight.Medium)
                            Text(
                                text = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", fixedOutflow)}",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDark,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }

                Surface(
                    shape = AppShapes.panel,
                    color = CardWhite,
                    border = BorderStroke(0.7.dp, BorderLight),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenMetricInfo(allocationBreakdownInfo) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Primary600)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Variable Spend", fontSize = 11.sp, color = TextMuted, fontWeight = FontWeight.Medium)
                            Text(
                                text = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", variableOutflow)}",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDark,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // 3. OUTFLOW VELOCITY (STACKED BARS)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.clickable { onOpenMetricInfo(outflowVelocityInfo) }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Outflow Velocity",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = TextDark
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Default.Info, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
                }
                Text(
                    text = "Daily burn velocity distribution",
                    fontSize = 11.5.sp,
                    color = TextMuted
                )
            }

            Box {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showLocalVelocityMenu = true
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = selectedTimeRange.label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted
                    )
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }

                DropdownMenu(
                    expanded = showLocalVelocityMenu,
                    onDismissRequest = { showLocalVelocityMenu = false },
                    modifier = Modifier.background(PopupSurface)
                ) {
                    TimeRangeFilter.entries.forEach { filter ->
                        DropdownMenuItem(
                            text = { Text(filter.label) },
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectTimeRange(filter)
                                showLocalVelocityMenu = false
                            }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        StackedOutflowBarsCanvas(
            spendData = spendData,
            currencySymbol = userProfileCurrency,
            isDiscreet = isDiscreet,
            onOpenInfo = { onOpenMetricInfo(outflowVelocityInfo) }
        )

        Spacer(modifier = Modifier.height(26.dp))

        // 4. VELOCITY DENSITY (MICRO STRIP)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenMetricInfo(velocityDensityInfo) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Velocity Density",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = TextDark
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(Icons.Default.Info, contentDescription = null, tint = TextMuted, modifier = Modifier.size(12.dp))
        }
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(AppShapes.pill)
                .clickable { onOpenMetricInfo(velocityDensityInfo) }
        ) {
            MicroFrequencyStripCanvas(transactions = allTransactions)
        }

        Spacer(modifier = Modifier.height(28.dp))

        // 5. CUMULATIVE TRAJECTORY HEADER & RANGE SELECTOR
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenMetricInfo(cumulativeTrajectoryInfo) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Cumulative Burn Trajectory",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = TextDark
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(Icons.Default.Info, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Pacing vs. planned budget ceiling curve",
            fontSize = 11.5.sp,
            color = TextMuted
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VelocityRange.entries.forEach { range ->
                val isSelected = selectedVelocityRange == range
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(AppShapes.pill)
                        .background(if (isSelected) Primary600 else Color.Transparent)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectVelocityRange(range)
                        }
                        .padding(horizontal = 4.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = range.label,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) contrastOnColor(Primary600) else TextMuted,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = if (isDiscreet) "Velocity Target: ••••" else "${selectedVelocityRange.label} Target: $userProfileCurrency${String.format(Locale.US, "%,.0f", finalTarget)}",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextMuted,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        Spacer(modifier = Modifier.height(10.dp))

        DualTrajectoryLineCanvas(
            trajectoryData = trajectoryData,
            currencySymbol = userProfileCurrency,
            isDiscreet = isDiscreet,
            onOpenInfo = { onOpenMetricInfo(cumulativeTrajectoryInfo) }
        )

        Spacer(modifier = Modifier.height(26.dp))

        Text(
            text = "Health Indicators",
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = TextDark
        )
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SummaryHealthIndicatorPill(
                modifier = Modifier.weight(1f),
                title = "Safe Reserve",
                value = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", safeToSpend)}",
                badgeText = "Remaining",
                accentColor = SoftTealTextOnSoft,
                onClick = {
                    val s2sStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", safeToSpend)}"
                    onOpenMetricInfo(
                        ChartMetricInfo(
                            title = "Safe-to-Spend Reserve",
                            subtitle = "Discretionary Liquid Buffer",
                            formula = "Safe_Spend = Liquid_Cash - Unpaid_Bills - Advance - Living_Buffer",
                            breakdown = "Currently have $s2sStr uncommitted liquid cash.",
                            advice = "This amount is 100% guilt-free to spend because all bills, loans, and emergency reserves are already protected."
                        )
                    )
                }
            )
            SummaryHealthIndicatorPill(
                modifier = Modifier.weight(1f),
                title = "AutoPay Load",
                value = "${commitmentLoad.toInt()}%",
                badgeText = "Committed",
                accentColor = Error700,
                onClick = {
                    onOpenMetricInfo(
                        ChartMetricInfo(
                            title = "Commitment Load",
                            subtitle = "Fixed Obligations Burden",
                            formula = "Load % = (Fixed_Commitments / Total_Income) * 100",
                            breakdown = "Fixed bills account for ${commitmentLoad.toInt()}% of your monthly inflow allowance.",
                            advice = "Keeping this figure below 50% protects your finances from insolvency if income experiences a sudden delay."
                        )
                    )
                }
            )
            SummaryHealthIndicatorPill(
                modifier = Modifier.weight(1f),
                title = "Runway Burn",
                value = if (isDiscreet) "••••/d" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", dailyBurn)}/d",
                badgeText = "Pacing",
                accentColor = Primary600,
                onClick = {
                    val burnStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", dailyBurn)}"
                    onOpenMetricInfo(
                        ChartMetricInfo(
                            title = "Daily Runway Burn Velocity",
                            subtitle = "Speed of Capital Outflow",
                            formula = "Burn_Velocity = Total_Outflow / Elapsed_Days",
                            breakdown = "Currently spending $burnStr each day on average.",
                            advice = "Multiplying this number by remaining days in the month gives your forecasted end-of-month cash requirement."
                        )
                    )
                }
            )
        }
    }
}

@Composable
fun SummaryHealthIndicatorPill(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    badgeText: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(AppShapes.card)
            .clickable(onClick = onClick),
        shape = AppShapes.card,
        color = CardWhite,
        border = BorderStroke(0.7.dp, BorderLight)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 10.sp,
                    color = TextMuted,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Black,
                color = TextDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = badgeText,
                fontSize = 10.sp,
                color = accentColor,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InteractiveDualGlowWaveCanvas(
    spendData: List<DailySpendData>,
    currencySymbol: String,
    isDiscreet: Boolean,
    onOpenInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    var touchIndex by remember(spendData) { mutableStateOf<Int?>(null) }
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .pointerInput(spendData) {
                detectTapGestures(
                    onTap = { offset ->
                        if (spendData.isNotEmpty()) {
                            val segmentW = size.width / spendData.size.coerceAtLeast(1)
                            val idx = (offset.x / segmentW).toInt().coerceIn(0, (spendData.size - 1).coerceAtLeast(0))
                            touchIndex = if (touchIndex == idx) null else idx
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onDoubleTap = { onOpenInfo() }
                )
            }
            .pointerInput(spendData) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset ->
                        if (spendData.isNotEmpty()) {
                            val segmentW = size.width / spendData.size.coerceAtLeast(1)
                            touchIndex = (offset.x / segmentW).toInt().coerceIn(0, (spendData.size - 1).coerceAtLeast(0))
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        if (spendData.isNotEmpty()) {
                            val segmentW = size.width / spendData.size.coerceAtLeast(1)
                            touchIndex = (change.position.x / segmentW).toInt().coerceIn(0, (spendData.size - 1).coerceAtLeast(0))
                        }
                    },
                    onDragEnd = { touchIndex = null },
                    onDragCancel = { touchIndex = null }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            val maxSpend = spendData.maxOfOrNull { it.totalAmount }?.coerceAtLeast(1.0) ?: 1.0
            val hasData = spendData.any { it.totalAmount > 0 }
            val count = spendData.size.coerceAtLeast(2)

            if (!hasData) {
                drawLine(
                    color = BorderLight.copy(alpha = 0.8f),
                    start = Offset(0f, h * 0.84f),
                    end = Offset(w, h * 0.84f),
                    strokeWidth = 1.5.dp.toPx()
                )
                return@Canvas
            }

            fun yForAmount(amount: Double): Float {
                if (amount <= 0.0) return h * 0.85f
                val ratio = (amount / maxSpend).toFloat().coerceIn(0f, 1f)
                return h * (0.85f - ratio * 0.70f)
            }

            val ptsWave1 = spendData.mapIndexed { idx, d ->
                val x = (idx.toFloat() / (count - 1)) * w
                Offset(x, yForAmount(d.totalAmount))
            }

            val ptsWave2 = spendData.mapIndexed { idx, d ->
                val x = (idx.toFloat() / (count - 1)) * w
                Offset(x, yForAmount(d.essentialAmount))
            }

            fun buildSpline(pts: List<Offset>): Pair<Path, Path> {
                val stroke = Path().apply {
                    if (pts.isNotEmpty()) {
                        moveTo(pts[0].x, pts[0].y)
                        for (i in 0 until pts.size - 1) {
                            val p0 = pts[i]
                            val p1 = pts[i + 1]
                            val cx = (p0.x + p1.x) / 2
                            cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                        }
                    }
                }
                val fill = Path().apply {
                    addPath(stroke)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                return Pair(stroke, fill)
            }

            val (stroke1, fill1) = buildSpline(ptsWave1)
            val (stroke2, fill2) = buildSpline(ptsWave2)

            drawPath(
                path = fill1,
                brush = Brush.verticalGradient(
                    colors = listOf(SoftTeal.copy(alpha = 0.50f), Primary500.copy(alpha = 0.22f), Color.Transparent)
                )
            )
            drawPath(
                path = stroke1,
                brush = Brush.horizontalGradient(listOf(SoftTeal, Primary600)),
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
            )

            drawPath(
                path = fill2,
                brush = Brush.verticalGradient(
                    colors = listOf(Error500.copy(alpha = 0.45f), Primary400.copy(alpha = 0.18f), Color.Transparent)
                )
            )
            drawPath(
                path = stroke2,
                brush = Brush.horizontalGradient(listOf(Error500, Primary400)),
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
            )

            touchIndex?.let { idx ->
                val pt = ptsWave1.getOrNull(idx)
                if (pt != null) {
                    drawLine(
                        color = Primary600.copy(alpha = 0.6f),
                        start = Offset(pt.x, 0f),
                        end = Offset(pt.x, h),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawCircle(color = Primary600, radius = 3.5.dp.toPx(), center = pt)
                }
            }
        }

        if (spendData.none { it.totalAmount > 0 }) {
            Surface(
                shape = AppShapes.pill,
                color = CardWhite,
                border = BorderStroke(0.6.dp, BorderLight),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    text = "No spending activity this period",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextMuted,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        touchIndex?.let { idx ->
            val data = spendData.getOrNull(idx)
            if (data != null && spendData.any { it.totalAmount > 0 }) {
                Surface(
                    shape = AppShapes.pill,
                    color = CardWhite,
                    border = BorderStroke(0.6.dp, Primary200),
                    shadowElevation = if (AppThemeState.isPitchBlack) 0.dp else 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 2.dp)
                ) {
                    Text(
                        text = if (isDiscreet) "${data.dayLabel}: ••••" else "${data.dayLabel}: $currencySymbol${String.format(Locale.US, "%,.0f", data.totalAmount)}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextDark,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ConcentricRingsDonutCanvas(
    fixedAmount: Double,
    variableAmount: Double
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val strokeWidth = 9.dp.toPx()
        val diameter = size.minDimension

        val outerRadius = (diameter / 2f) - (strokeWidth / 2f)
        drawCircle(
            color = Primary100,
            radius = outerRadius,
            center = center,
            style = Stroke(width = strokeWidth)
        )

        val total = (fixedAmount + variableAmount).coerceAtLeast(1.0)
        val variableSweep = if (variableAmount <= 0.0) 0f else ((variableAmount / total) * 360f).toFloat().coerceIn(8f, 355f)
        if (variableSweep > 0f) {
            drawArc(
                color = PrimaryAccent,
                startAngle = -90f,
                sweepAngle = variableSweep,
                useCenter = false,
                topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                size = Size(outerRadius * 2, outerRadius * 2),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }

        val innerRadius = outerRadius - strokeWidth - 10.dp.toPx()
        drawCircle(
            color = Error100,
            radius = innerRadius,
            center = center,
            style = Stroke(width = strokeWidth)
        )

        val fixedSweep = if (fixedAmount <= 0.0) 0f else ((fixedAmount / total) * 360f).toFloat().coerceIn(8f, 355f)
        if (fixedSweep > 0f) {
            drawArc(
                color = Error500,
                startAngle = 40f,
                sweepAngle = fixedSweep,
                useCenter = false,
                topLeft = Offset(center.x - innerRadius, center.y - innerRadius),
                size = Size(innerRadius * 2, innerRadius * 2),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
private fun StackedOutflowBarsCanvas(
    spendData: List<DailySpendData>,
    currencySymbol: String,
    isDiscreet: Boolean,
    onOpenInfo: () -> Unit
) {
    var selectedBarIndex by remember(spendData) { mutableStateOf<Int?>(null) }
    val currentSelectedBarIdx by rememberUpdatedState(selectedBarIndex)
    val haptic = LocalHapticFeedback.current
    val hasOutflowData = spendData.any { it.totalAmount > 0.0 }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .pointerInput(spendData) {
                    detectTapGestures(
                        onTap = { offset ->
                            if (spendData.isNotEmpty() && hasOutflowData) {
                                val count = spendData.size.coerceAtLeast(1)
                                val barWidth = 14.dp.toPx()
                                val spacing = (size.width - (count * barWidth)) / max(1, count - 1)
                                val idx = (offset.x / (barWidth + spacing)).toInt().coerceIn(0, (spendData.size - 1).coerceAtLeast(0))
                                selectedBarIndex = if (currentSelectedBarIdx == idx) null else idx
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDoubleTap = { onOpenInfo() }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val count = spendData.size
                val availableWidth = size.width
                val barWidth = 14.dp.toPx()
                val totalBarsWidth = count * barWidth
                val spacing = (availableWidth - totalBarsWidth) / max(1, count - 1)
                val cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())

                val maxSpend = spendData.maxOfOrNull { it.totalAmount }?.coerceAtLeast(1.0) ?: 1.0

                for (i in 0 until count) {
                    val data = spendData[i]
                    val x = i * (barWidth + spacing)

                    val heightRatio = if (data.totalAmount > 0) {
                        (data.totalAmount / maxSpend).toFloat().coerceIn(0.12f, 0.95f)
                    } else 0.06f

                    val totalH = size.height * heightRatio
                    val essentialRatio = if (data.totalAmount > 0) (data.essentialAmount / data.totalAmount).toFloat() else 0.5f
                    val redH = totalH * essentialRatio
                    val barTop = size.height - totalH

                    val isSelected = selectedBarIndex == i

                    drawRoundRect(
                        color = if (data.totalAmount > 0) {
                            if (isSelected) Primary400 else Primary600
                        } else BorderLight.copy(alpha = 0.4f),
                        topLeft = Offset(x, barTop),
                        size = Size(barWidth, totalH),
                        cornerRadius = cornerRadius
                    )

                    if (redH > 0f && data.totalAmount > 0) {
                        drawRoundRect(
                            color = Error500,
                            topLeft = Offset(x, size.height - redH),
                            size = Size(barWidth, redH),
                            cornerRadius = cornerRadius
                        )
                    }
                }
            }

            if (!hasOutflowData) {
                Surface(
                    shape = AppShapes.pill,
                    color = CardWhite,
                    border = BorderStroke(0.6.dp, BorderLight),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Text(
                        text = "No outflow recorded this period",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            selectedBarIndex?.let { idx ->
                val data = spendData.getOrNull(idx)
                if (data != null && hasOutflowData) {
                    Surface(
                        shape = AppShapes.pill,
                        color = CardWhite,
                        border = BorderStroke(0.6.dp, BorderLight),
                        shadowElevation = if (AppThemeState.isPitchBlack) 0.dp else 3.dp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 2.dp)
                    ) {
                        Text(
                            text = if (isDiscreet) "${data.dayLabel}: ••••" else "${data.dayLabel}: $currencySymbol${String.format(Locale.US, "%,.0f", data.totalAmount)}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextDark,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            spendData.forEach { data ->
                Box(
                    modifier = Modifier.widthIn(min = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = data.dayLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun MicroFrequencyStripCanvas(transactions: List<TransactionEntity>) {
    val dayFrequencies = remember(transactions) {
        val buckets = IntArray(28) { 0 }
        val now = System.currentTimeMillis()
        val oneDayMillis = 86400000L
        for (tx in transactions) {
            val diffDays = ((now - tx.date) / oneDayMillis).toInt()
            if (diffDays in 0..27) {
                buckets[27 - diffDays]++
            }
        }
        buckets
    }
    val hasRecentTxs = dayFrequencies.any { it > 0 }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val barCount = 28
                val spacing = size.width / barCount
                val barW = 3.dp.toPx()
                val maxCount = dayFrequencies.maxOrNull()?.coerceAtLeast(1) ?: 1

                for (i in 0 until barCount) {
                    val count = dayFrequencies[i]
                    val hRatio = if (count > 0) (count.toFloat() / maxCount).coerceIn(0.25f, 1f) else 0.12f
                    val barH = size.height * hRatio
                    drawRoundRect(
                        color = if (count > 0) {
                            if (i % 3 == 0) SoftTeal else PrimaryAccent
                        } else BorderLight.copy(alpha = 0.45f),
                        topLeft = Offset(i * spacing, size.height - barH),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                    )
                }
            }
            if (!hasRecentTxs) {
                Surface(
                    shape = AppShapes.pill,
                    color = CardWhite,
                    border = BorderStroke(0.5.dp, BorderLight)
                ) {
                    Text(
                        text = "No transactions in last 28 days",
                        fontSize = 10.sp,
                        color = TextMuted,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = "-28d", fontSize = 9.5.sp, color = TextMuted, fontWeight = FontWeight.Medium)
            Text(text = "Today", fontSize = 9.5.sp, color = TextMuted, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun DualTrajectoryLineCanvas(
    trajectoryData: List<TrajectoryPointData>,
    currencySymbol: String,
    isDiscreet: Boolean,
    onOpenInfo: () -> Unit
) {
    val labels = trajectoryData.map { it.stepLabel }
    val maxTrajectoryValue = trajectoryData.maxOfOrNull { max(it.actualCumulative, it.targetCumulative) }?.coerceAtLeast(100.0) ?: 100.0
    var selectedIndex by remember(trajectoryData) { mutableStateOf<Int?>(null) }
    val currentSelectedIdx by rememberUpdatedState(selectedIndex)
    val haptic = LocalHapticFeedback.current

    val yAxisLabels = remember(maxTrajectoryValue, isDiscreet) {
        listOf(1.0, 2.0 / 3.0, 1.0 / 3.0, 0.0).map { frac ->
            val v = maxTrajectoryValue * frac
            when {
                isDiscreet -> "•••"
                v <= 0.0 -> "0"
                v >= 1000.0 -> "${(v / 1000.0).toInt()}k"
                else -> "${v.toInt()}"
            }
        }
    }

    Row(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .height(110.dp)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            yAxisLabels.forEach { label ->
                Text(
                    text = label,
                    fontSize = 9.sp,
                    color = TextMuted,
                    fontWeight = FontWeight.Medium,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .pointerInput(trajectoryData) {
                        detectTapGestures(
                            onTap = { offset ->
                                if (trajectoryData.isNotEmpty()) {
                                    val count = trajectoryData.size.coerceAtLeast(2)
                                    val idx = ((offset.x / size.width.coerceAtLeast(1)) * (count - 1) + 0.5f)
                                        .toInt()
                                        .coerceIn(0, (trajectoryData.size - 1).coerceAtLeast(0))
                                    selectedIndex = if (currentSelectedIdx == idx) null else idx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onDoubleTap = { onOpenInfo() }
                        )
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    for (step in 0..3) {
                        val yLine = h * (step / 3f)
                        drawLine(
                            color = BorderLight.copy(alpha = if (step == 3) 0.75f else 0.45f),
                            start = Offset(0f, yLine),
                            end = Offset(w, yLine),
                            strokeWidth = 0.8.dp.toPx()
                        )
                    }

                    val count = trajectoryData.size.coerceAtLeast(2)
                    val targetPoints = (0 until count).map { i ->
                        val x = (i.toFloat() / (count - 1).coerceAtLeast(1)) * w
                        val targetVal = trajectoryData.getOrNull(i)?.targetCumulative ?: 0.0
                        val y = h * (1f - (targetVal / maxTrajectoryValue).toFloat().coerceIn(0f, 1f))
                        Offset(x, y)
                    }

                    val targetPath = Path().apply {
                        if (targetPoints.isNotEmpty()) {
                            moveTo(targetPoints[0].x, targetPoints[0].y)
                            for (i in 1 until targetPoints.size) {
                                lineTo(targetPoints[i].x, targetPoints[i].y)
                            }
                        }
                    }

                    drawPath(
                        path = targetPath,
                        color = SoftTeal,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )

                    val actualPoints = (0 until count).map { i ->
                        val actualVal = trajectoryData.getOrNull(i)?.actualCumulative ?: 0.0
                        val y = h * (1f - (actualVal / maxTrajectoryValue).toFloat().coerceIn(0f, 1f))
                        Offset(x = (i.toFloat() / (count - 1).coerceAtLeast(1)) * w, y = y)
                    }

                    val actualPath = Path().apply {
                        moveTo(actualPoints[0].x, actualPoints[0].y)
                        for (i in 0 until actualPoints.size - 1) {
                            val p0 = actualPoints[i]
                            val p1 = actualPoints[i + 1]
                            val cx = (p0.x + p1.x) / 2
                            cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                        }
                    }

                    drawPath(
                        path = actualPath,
                        color = PrimaryAccent,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    )

                    if (actualPoints.size >= 2) {
                        val lastPt = actualPoints.last()
                        drawCircle(color = CardWhite, radius = 4.5.dp.toPx(), center = lastPt)
                        drawCircle(color = PrimaryAccent, radius = 3.dp.toPx(), center = lastPt)
                    }
                }

                selectedIndex?.let { idx ->
                    val data = trajectoryData.getOrNull(idx)
                    if (data != null) {
                        Surface(
                            shape = AppShapes.pill,
                            color = CardWhite,
                            border = BorderStroke(0.6.dp, Primary200),
                            shadowElevation = if (AppThemeState.isPitchBlack) 0.dp else 3.dp,
                            modifier = Modifier.align(Alignment.TopCenter)
                        ) {
                            Text(
                                text = if (isDiscreet) "${data.stepLabel}: ••••" else "${data.stepLabel}: $currencySymbol${String.format(Locale.US, "%,.0f", data.actualCumulative)} (Target: $currencySymbol${String.format(Locale.US, "%,.0f", data.targetCumulative)})",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDark,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                labels.forEach { day ->
                    Text(
                        text = day,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
