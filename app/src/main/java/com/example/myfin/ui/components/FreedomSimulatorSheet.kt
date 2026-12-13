package com.example.myfin.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.data.DebtHoldingUiModel
import com.example.myfin.domain.FreedomSimulatorEngine
import com.example.myfin.ui.AssetWealthMetrics
import com.example.myfin.ui.theme.*
import com.example.myfin.ui.util.CurrencyFormatter
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FreedomSimulatorSheet(
    debts: List<DebtHoldingUiModel>,
    assetWealth: AssetWealthMetrics,
    avgMonthlyLifestyleBurn: Double,
    monthlyPlannedSip: Double,
    currencySymbol: String,
    isDiscreet: Boolean,
    initialTab: Int = 0,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 1)) }

    // Debt Prepayment Simulator State
    var aprPct by remember { mutableFloatStateOf(11.5f) }
    var extraMonthly by remember { mutableFloatStateOf(2000f) }
    var oneTimeLump by remember { mutableFloatStateOf(0f) }
    var useAvalanche by remember { mutableStateOf(true) }

    // Freedom Runway State
    val defaultSip = remember(monthlyPlannedSip) { monthlyPlannedSip.coerceAtLeast(5000.0).toFloat() }
    var sipMonthly by remember { mutableFloatStateOf(defaultSip) }
    var expectedReturnPct by remember { mutableFloatStateOf(12f) }
    var stepUpPct by remember { mutableFloatStateOf(10f) }
    var inflationPct by remember { mutableFloatStateOf(6f) }
    var horizonYears by remember { mutableIntStateOf(15) }
    var showGuideInfo by remember { mutableStateOf(false) }

    val activeTotalDebt = remember(debts) { debts.filter { !it.entity.isArchived }.sumOf { it.remainingAmount } }
    val debtSim = remember(debts, aprPct, extraMonthly, oneTimeLump, useAvalanche) {
        FreedomSimulatorEngine.simulateDebtPrepayment(
            debts = debts,
            annualInterestRatePct = aprPct.toDouble(),
            extraMonthlyPayment = extraMonthly.toDouble(),
            oneTimeLumpSum = oneTimeLump.toDouble(),
            avalancheOrder = useAvalanche
        )
    }

    val effectiveBurn = avgMonthlyLifestyleBurn.takeIf { it > 0.0 } ?: 25_000.0
    val runwaySim = remember(assetWealth, sipMonthly, expectedReturnPct, stepUpPct, inflationPct, horizonYears, effectiveBurn) {
        FreedomSimulatorEngine.simulateFreedomRunway(
            currentPortfolio = assetWealth.totalInvestments,
            liquidReserves = assetWealth.liquidReserves,
            monthlySip = sipMonthly.toDouble(),
            annualReturnPct = expectedReturnPct.toDouble(),
            annualStepUpPct = stepUpPct.toDouble(),
            annualInflationPct = inflationPct.toDouble(),
            horizonYears = horizonYears,
            monthlyLifestyleBurn = effectiveBurn
        )
    }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 28.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    Surface(shape = CircleShape, color = Primary50, modifier = Modifier.size(36.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.RocketLaunch, contentDescription = null, tint = PrimaryTextOnSoft, modifier = Modifier.size(18.dp))
                        }
                    }
                    Column {
                        Text("Freedom Engine Simulator", fontSize = 18.sp, fontWeight = FontWeight.Black, color = TextDark)
                        Text("What-if debt payoff & inflation-adjusted FI runway", fontSize = 11.sp, color = TextMuted)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showGuideInfo = !showGuideInfo }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = "How Freedom Engine works",
                            tint = if (showGuideInfo) PrimaryAccent else TextMuted
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = TextMuted)
                    }
                }
            }

            if (showGuideInfo) {
                FeatureExplainerCard(
                    title = "How the Freedom Engine Simulator Works",
                    summary = "Pure on-device mathematical simulator that stress-tests debt elimination and financial independence without affecting your saved balances.",
                    bullets = listOf(
                        "Avalanche vs Snowball Debt Shock" to "Tests extra monthly payments & upfront lump sums. Avalanche targets Credit Cards/largest principal first; Snowball clears smallest balances first while cascading freed EMIs.",
                        "Inflation-Adjusted FI Runway" to "Projects your investments + Step-Up SIP compounding discounted by inflation against the 25x annual lifestyle burn Freedom Target (in today's purchasing power)."
                    )
                )
            }

            // Tab Bar
            AnimatedSegmentedBar(
                items = listOf(0, 1),
                selectedItem = selectedTab,
                onSelect = { selectedTab = it },
                labelProvider = { if (it == 0) "Debt Payoff Shock" else "FI Wealth Runway" },
                activeColorProvider = { PrimaryTextOnSoft },
                containerColor = if (AppThemeState.isPitchBlack) CanvasLight else Neutral100,
                indicatorColor = if (AppThemeState.isPitchBlack) PopupSurface else CardWhite,
                inactiveTextColor = TextMuted,
                containerBorder = BorderStroke(0.6.dp, BorderLight.copy(alpha = 0.85f))
            )

            if (selectedTab == 0) {
                if (activeTotalDebt <= 0.01) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppShapes.card,
                        color = Success100,
                        border = BorderStroke(0.8.dp, Success500.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Zero Active Debt Owed", fontSize = 15.sp, fontWeight = FontWeight.Black, color = Success700)
                            Text(
                                text = "You currently have no active loans or EMIs in Loans & Debt. Switch to 'FI Wealth Runway' to simulate long-term compounding!",
                                fontSize = 12.sp,
                                color = TextDark
                            )
                        }
                    }
                } else {
                    // Outcome Hero Summary
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppShapes.card,
                        color = CardWhite,
                        border = BorderStroke(0.8.dp, BorderLight)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Interest Saved", fontSize = 10.5.sp, color = TextMuted)
                                    Text(
                                        text = if (isDiscreet) "$currencySymbol ••••" else CurrencyFormatter.formatWhole(debtSim.interestSaved, currencySymbol),
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Success700,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Debt-Free Target", fontSize = 10.5.sp, color = TextMuted)
                                    Text(
                                        text = debtSim.acceleratedDebtFreeLabel,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Black,
                                        color = PrimaryAccent,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                    Text(
                                        text = if (debtSim.monthsSaved > 0) "${debtSim.monthsSaved} mo faster (vs ${debtSim.baselineDebtFreeLabel})"
                                        else "Same timeline (${debtSim.baselineMonths} mo)",
                                        fontSize = 10.sp,
                                        color = TextMuted,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }

                            if (debtSim.points.size >= 2) {
                                val baseColor = Neutral400
                                val accelColor = Success500
                                Canvas(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                                    val maxP = debtSim.points.maxOfOrNull { maxOf(it.baselineRemaining, it.acceleratedRemaining) }?.takeIf { it > 0 } ?: 1.0
                                    val w = size.width
                                    val h = size.height
                                    val pad = 8.dp.toPx()
                                    val useH = (h - pad * 2f).coerceAtLeast(8f)

                                    fun buildCurve(sel: (com.example.myfin.domain.DebtSimPoint) -> Double): Path {
                                        val p = Path()
                                        debtSim.points.forEachIndexed { i, pt ->
                                            val x = (i.toFloat() / debtSim.points.lastIndex.coerceAtLeast(1)) * w
                                            val y = h - pad - ((sel(pt) / maxP).toFloat().coerceIn(0f, 1f) * useH)
                                            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                                        }
                                        return p
                                    }

                                    drawPath(
                                        path = buildCurve { it.baselineRemaining },
                                        color = baseColor,
                                        style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f))
                                    )
                                    drawPath(
                                        path = buildCurve { it.acceleratedRemaining },
                                        color = accelColor,
                                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        "--- Baseline (${debtSim.baselineMonths}m)",
                                        fontSize = 10.sp,
                                        color = TextMuted,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                    Text(
                                        "— Accelerated (${debtSim.acceleratedMonths}m)",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Success700,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
                        }
                    }

                    // Controls
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(true to "Avalanche (Card First)", false to "Snowball (Smallest First)").forEach { (isAval, lbl) ->
                            val sel = useAvalanche == isAval
                            FilterChip(
                                selected = sel,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    useAvalanche = isAval
                                },
                                label = { Text(lbl, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    SimSliderRow(
                        label = "Estimated Weighted APR",
                        valueLabel = "${String.format(java.util.Locale.US, "%.1f", aprPct)}%",
                        value = aprPct,
                        range = 4f..36f,
                        onValueChange = { aprPct = (it * 2f).roundToInt() / 2f }
                    )

                    val maxExtra = maxOf(25_000f, (activeTotalDebt / 6.0).toFloat())
                    SimSliderRow(
                        label = "Extra Monthly Prepayment",
                        valueLabel = CurrencyFormatter.formatWhole(extraMonthly.toDouble(), currencySymbol, isDiscreet),
                        value = extraMonthly.coerceIn(0f, maxExtra),
                        range = 0f..maxExtra,
                        onValueChange = { extraMonthly = ((it / 500f).roundToInt() * 500f) }
                    )

                    val maxLump = maxOf(10_000f, activeTotalDebt.toFloat())
                    SimSliderRow(
                        label = "One-Time Lump Sum",
                        valueLabel = CurrencyFormatter.formatWhole(oneTimeLump.toDouble(), currencySymbol, isDiscreet),
                        value = oneTimeLump.coerceIn(0f, maxLump),
                        range = 0f..maxLump,
                        onValueChange = { oneTimeLump = ((it / 1000f).roundToInt() * 1000f) }
                    )
                }
            } else {
                // Freedom Runway Simulator
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = AppShapes.card,
                    color = CardWhite,
                    border = BorderStroke(0.8.dp, BorderLight)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Real Value in Today's Money", fontSize = 10.5.sp, color = TextMuted)
                                Text(
                                    text = if (isDiscreet) "$currencySymbol ••••••" else CurrencyFormatter.formatWhole(runwaySim.projectedEndReal, currencySymbol),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Black,
                                    color = PrimaryAccent,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                                val nomStr = if (isDiscreet) "••••" else CurrencyFormatter.formatWhole(runwaySim.projectedEndNominal, currencySymbol)
                                Text(
                                    "Nominal (${horizonYears}y): $nomStr",
                                    fontSize = 10.sp,
                                    color = TextMuted,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("FI Target (25× Burn)", fontSize = 10.5.sp, color = TextMuted)
                                Text(
                                    text = runwaySim.freedomYear?.toString() ?: ">${horizonYears} yrs",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (runwaySim.freedomYear != null) Success700 else Warning700,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                                val fiTargetStr = if (isDiscreet) "••••" else CurrencyFormatter.formatWhole(runwaySim.freedomTargetTodayValue, currencySymbol)
                                Text(
                                    "Need $fiTargetStr",
                                    fontSize = 10.sp,
                                    color = TextMuted,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        }

                        if (runwaySim.points.size >= 2) {
                            val realColor = PrimaryAccent
                            val nominalColor = SoftTeal
                            val fiLineColor = Success500
                            Canvas(modifier = Modifier.fillMaxWidth().height(118.dp)) {
                                val maxY = maxOf(
                                    runwaySim.points.maxOfOrNull { it.nominalCorpus } ?: 1.0,
                                    runwaySim.freedomTargetTodayValue
                                ).coerceAtLeast(1.0)
                                val w = size.width
                                val h = size.height
                                val pad = 8.dp.toPx()
                                val useH = (h - pad * 2f).coerceAtLeast(8f)

                                fun yFor(v: Double) = h - pad - ((v / maxY).toFloat().coerceIn(0f, 1f) * useH)

                                if (runwaySim.freedomTargetTodayValue > 0.0) {
                                    val fiY = yFor(runwaySim.freedomTargetTodayValue)
                                    drawLine(
                                        color = fiLineColor.copy(alpha = 0.7f),
                                        start = Offset(0f, fiY),
                                        end = Offset(w, fiY),
                                        strokeWidth = 1.4.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                                    )
                                }

                                fun curve(sel: (com.example.myfin.domain.FreedomYearPoint) -> Double): Path {
                                    val p = Path()
                                    runwaySim.points.forEachIndexed { idx, pt ->
                                        val x = (idx.toFloat() / runwaySim.points.lastIndex.coerceAtLeast(1)) * w
                                        val y = yFor(sel(pt))
                                        if (idx == 0) p.moveTo(x, y) else p.lineTo(x, y)
                                    }
                                    return p
                                }

                                drawPath(curve { it.nominalCorpus }, color = nominalColor.copy(alpha = 0.55f), style = Stroke(width = 1.8.dp.toPx()))
                                drawPath(curve { it.realCorpusTodayValue }, color = realColor, style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("— Today's Purchasing Power", fontSize = 9.5.sp, color = PrimaryAccent, fontWeight = FontWeight.Bold)
                                Text("--- 25× FI Line", fontSize = 9.5.sp, color = Success700, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                SimSliderRow(
                    label = "Monthly SIP Contribution",
                    valueLabel = CurrencyFormatter.formatWhole(sipMonthly.toDouble(), currencySymbol, isDiscreet),
                    value = sipMonthly.coerceIn(0f, 200_000f),
                    range = 0f..200_000f,
                    onValueChange = { sipMonthly = ((it / 1000f).roundToInt() * 1000f) }
                )
                SimSliderRow(
                    label = "Expected Return (CAGR)",
                    valueLabel = "${expectedReturnPct.roundToInt()}% / yr",
                    value = expectedReturnPct,
                    range = 5f..22f,
                    onValueChange = { expectedReturnPct = it.roundToInt().toFloat() }
                )
                SimSliderRow(
                    label = "Annual SIP Step-Up %",
                    valueLabel = "+${stepUpPct.roundToInt()}% / yr",
                    value = stepUpPct,
                    range = 0f..25f,
                    onValueChange = { stepUpPct = it.roundToInt().toFloat() }
                )
                SimSliderRow(
                    label = "Inflation Assumption (CPI)",
                    valueLabel = "${inflationPct.roundToInt()}% / yr",
                    value = inflationPct,
                    range = 2f..12f,
                    onValueChange = { inflationPct = it.roundToInt().toFloat() }
                )
                SimSliderRow(
                    label = "Projection Horizon",
                    valueLabel = "$horizonYears yrs",
                    value = horizonYears.toFloat(),
                    range = 5f..30f,
                    onValueChange = { horizonYears = it.roundToInt().coerceIn(5, 30) }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun SimSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextDark,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = valueLabel,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = PrimaryAccent,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            valueRange = range,
            onValueChange = onValueChange
        )
    }
}
