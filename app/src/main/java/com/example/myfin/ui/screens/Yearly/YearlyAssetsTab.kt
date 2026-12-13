package com.example.myfin.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.ui.AssetWealthMetrics
import com.example.myfin.ui.MultiYearAssetMetric
import com.example.myfin.ui.theme.*
import java.util.Calendar
import java.util.Locale
import kotlin.math.sin

@Composable
fun YearlyAssetsTab(
    currentWealthAccumulated: Double,
    annualTargetGoal: Double,
    goalCompletionPercentage: Float,
    wealthMetrics: AssetWealthMetrics,
    multiYearAssets: List<MultiYearAssetMetric>,
    selectedYear: Int,
    currencySymbol: String,
    isDiscreetMode: Boolean,
    onOpenGraphGuide: (GraphExplanationGuide) -> Unit
) {
    val totalKnownWealth = (wealthMetrics.totalInvestments + wealthMetrics.liquidReserves).coerceAtLeast(1.0)
    val liquidShare = (wealthMetrics.liquidReserves / totalKnownWealth).toFloat().coerceIn(0f, 1f)
    val investedShare = (wealthMetrics.totalInvestments / totalKnownWealth).toFloat().coerceIn(0f, 1f)
    val completionPct = (goalCompletionPercentage * 100).toInt()

    val targetBasisTag = "Annual Wealth Target"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        contentPadding = PaddingValues(
            top = 4.dp,
            bottom = 124.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        )
    ) {
        // 1. ASYMMETRICAL SPLIT HERO CARD (WITH CLEAR TARGET MATH)
        item(key = "compact_split_heart_card") {
            CompactSplitGoalHeartCard(
                title = "Wealth Accumulation Goal",
                targetBadgeLabel = targetBasisTag,
                currentAmount = currentWealthAccumulated,
                targetAmount = annualTargetGoal,
                completionRatio = goalCompletionPercentage,
                selectedYear = selectedYear,
                currencySymbol = currencySymbol,
                isDiscreet = isDiscreetMode,
                onInfoClick = {
                    val formattedGoal = if (isDiscreetMode) "••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", annualTargetGoal)}"
                    val formattedCurrent = if (isDiscreetMode) "••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", currentWealthAccumulated)}"
                    onOpenGraphGuide(
                        GraphExplanationGuide(
                            title = "How Target is Calculated",
                            subtitle = "Annual Wealth Milestone Formula",
                            whatItShows = "Your milestone of $formattedGoal is calculated as:\n\n" +
                                    "Target = max(25% of Annual Income, Fortress Emergency Fund)\n\n" +
                                    "• 25% Savings Rate: Benchmarks accumulating at least a quarter of your total annual earnings.\n" +
                                    "• Fortress Floor: Ensures your annual compounding milestone never dips below your essential emergency runway.",
                            visualElements = listOf(
                                "Accumulated ($formattedCurrent)" to "Total capital routed into SIPs/Assets + retained liquid cash this year.",
                                "Milestone Goal ($formattedGoal)" to "Target capital to accumulate by December 31st.",
                                "Liquid Wave ($completionPct%)" to "Visual indicator of progress toward this year's milestone."
                            ),
                            whyItMatters = "Ensures you are systematically converting living income into long-term compounding net worth.",
                            actionableTip = "Surplus funds moved to Fortress or investments raise the wave level directly."
                        )
                    )
                }
            )
            Spacer(modifier = Modifier.height(14.dp))
        }

        // 2. REALIZABLE NET WORTH & SOLVENCY BREAKDOWN
        item(key = "asset_wealth_breakdown_card") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(if (AppThemeState.isPitchBlack) 0.dp else 3.dp, RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                color = CardWhite,
                border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.8f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AppShapes.chip)
                            .clickable {
                                onOpenGraphGuide(
                                    GraphExplanationGuide(
                                        title = "Realizable Net Worth",
                                        subtitle = "Solvency & Lifetime Capital Audit",
                                        whatItShows = "Distinguishes between liquid cash, compounding market assets, collectable loans, and written-off bad debt.",
                                        visualElements = listOf(
                                            "Realizable Net Worth" to "Liquid cash + Active investments + Collectable receivables - Active Debt Owed.",
                                            "Gross Wealth" to "Assets before liabilities + Non-performing assets (NPA).",
                                            "Active Loans Out" to "Capital loaned to others expected to return.",
                                            "Debt & Liabilities" to "Outstanding credit card balances, EMIs, and borrowings.",
                                            "NPA Bad Debt" to "Uncollectable loans written off to protect net worth accuracy."
                                        ),
                                        whyItMatters = "Ensures your financial health reflects collectible, real capital rather than phantom receivables.",
                                        actionableTip = "Keep NPA at zero by avoiding uncollateralized lending."
                                    )
                                )
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Realizable Net Worth", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.Default.Info, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isDiscreetMode) "••••" else "${if (wealthMetrics.realizableNetWorth < 0) "-" else ""}$currencySymbol${String.format(Locale.US, "%,.2f", kotlin.math.abs(wealthMetrics.realizableNetWorth))}",
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Black,
                                color = if (wealthMetrics.realizableNetWorth < 0) Error700 else PrimaryAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Surface(
                            shape = AppShapes.pill,
                            color = SoftTealLight
                        ) {
                            Text(
                                text = if (isDiscreetMode) "Gross: ••••" else "Gross $currencySymbol${String.format(Locale.US, "%,.0f", wealthMetrics.grossWealth)}",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = SoftTealTextOnSoft,
                                maxLines = 1,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Liquid vs Invested Split Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.5.dp)
                            .clip(CircleShape)
                            .background(BorderLight.copy(alpha = 0.4f))
                    ) {
                        if (investedShare > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(investedShare.coerceAtLeast(0.01f))
                                    .fillMaxHeight()
                                    .background(SoftTeal)
                            )
                        }
                        if (liquidShare > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(liquidShare.coerceAtLeast(0.01f))
                                    .fillMaxHeight()
                                    .background(Success500)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Invested: ${(investedShare * 100).toInt()}%",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = SoftTealTextOnSoft,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                        Text(
                            text = "Liquid: ${(liquidShare * 100).toInt()}%",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Success700,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = BorderLight.copy(alpha = 0.6f), thickness = 0.7.dp)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickMetricTile(
                            modifier = Modifier.weight(1f),
                            label = "Investments",
                            value = if (isDiscreetMode) "••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", wealthMetrics.totalInvestments)}",
                            tint = SoftTealTextOnSoft
                        )
                        QuickMetricTile(
                            modifier = Modifier.weight(1f),
                            label = "Liquid Cash",
                            value = if (isDiscreetMode) "••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", wealthMetrics.liquidReserves)}",
                            tint = Success500
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickMetricTile(
                            modifier = Modifier.weight(1f),
                            label = "Active Loans Out",
                            value = if (isDiscreetMode) "••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", wealthMetrics.activeReceivables)}",
                            tint = Primary600
                        )
                        QuickMetricTile(
                            modifier = Modifier.weight(1f),
                            label = "NPA Bad Debt",
                            value = if (isDiscreetMode) "••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", wealthMetrics.npaWrittenOff)}",
                            tint = Error500
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    QuickMetricTile(
                        modifier = Modifier.fillMaxWidth(),
                        label = "Debt & Liabilities (-)",
                        value = if (isDiscreetMode) "••••" else if (wealthMetrics.totalDebtOwed > 0.0) "-$currencySymbol${String.format(Locale.US, "%,.0f", wealthMetrics.totalDebtOwed)}" else "${currencySymbol}0",
                        tint = if (wealthMetrics.totalDebtOwed > 0.0) Error700 else Success700
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        // 3. MULTI-YEAR COMPACT PORTFOLIO STOCK
        item(key = "multi_year_asset_pillars_card") {
            MultiYearSegmentedPillarsCard(
                multiYearAssets = multiYearAssets,
                selectedYear = selectedYear,
                currencySymbol = currencySymbol,
                isDiscreet = isDiscreetMode,
                onInfoClick = {
                    onOpenGraphGuide(
                        GraphExplanationGuide(
                            title = "Cumulative Portfolio Stock",
                            subtitle = "Multi-Year Compounding Wealth",
                            whatItShows = "Displays total accumulated asset stock over time (Investments + Liquid Reserves - Capital Drawdowns) across multi-year cycles.",
                            visualElements = listOf(
                                "Grey Bars" to "Past years' accumulated asset base.",
                                "Primary Gradient Bar" to "Active year's current portfolio stock.",
                                "Growth Badge" to "Year-over-year asset expansion rate."
                            ),
                            whyItMatters = "Validates that your wealth base is compounding continuously across multi-year cycles.",
                            actionableTip = "Aim to sustain steady positive year-over-year asset base growth."
                        )
                    )
                }
            )
        }
    }
}

// =========================================================
// 1. COMPACT ASYMMETRICAL SPLIT GOAL CARD (WITH CLEAR BADGES)
// =========================================================

@Composable
private fun CompactSplitGoalHeartCard(
    title: String,
    targetBadgeLabel: String,
    currentAmount: Double,
    targetAmount: Double,
    completionRatio: Float,
    selectedYear: Int,
    currencySymbol: String,
    isDiscreet: Boolean,
    onInfoClick: () -> Unit
) {
    val remainingGap = (targetAmount - currentAmount).coerceAtLeast(0.0)
    val pct = (completionRatio * 100).toInt()
    val safeRatio = remember(completionRatio) {
        if (completionRatio.isNaN() || completionRatio.isInfinite()) 0.04f
        else completionRatio.coerceIn(0.04f, 1f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(if (AppThemeState.isPitchBlack) 0.dp else 4.dp, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        color = CardWhite,
        border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.8f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            // Top Header: Benchmark Badge, Pacing Status & Info Icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = AppShapes.pill,
                        color = Primary100,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(AppShapes.pill)
                            .clickable(onClick = onInfoClick)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                tint = PrimaryTextOnSoft,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = targetBadgeLabel,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryTextOnSoft,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val nowCal = remember { Calendar.getInstance() }
                    val nowSysYear = nowCal.get(Calendar.YEAR)
                    val currentQuarter = (nowCal.get(Calendar.MONTH) / 3) + 1
                    val paceLabel = when {
                        pct >= 100 -> "Milestone Achieved"
                        selectedYear < nowSysYear -> "Year Closed"
                        selectedYear > nowSysYear -> "Planned Target"
                        else -> "Paced • Q$currentQuarter"
                    }

                    Surface(
                        shape = AppShapes.pill,
                        color = if (pct >= 100) Success100 else CanvasLight,
                        border = BorderStroke(0.6.dp, BorderLight)
                    ) {
                        Text(
                            text = paceLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (pct >= 100) Success700 else TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.5.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onInfoClick,
                    modifier = Modifier.size(44.dp).clip(CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Target Math Info",
                        tint = TextMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Body: Left Metrics & Right Liquid Heart
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = if (isDiscreet) "••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", currentAmount)}",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Black,
                            color = TextDark,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                        Text(
                            text = if (isDiscreet) " / ••••" else " / $currencySymbol${String.format(Locale.US, "%,.0f", targetAmount)}",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextMuted,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Crash-Safe Progress Bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(BorderLight.copy(alpha = 0.5f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(safeRatio)
                                .fillMaxHeight()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Primary600, Success500)
                                    )
                                )
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = if (isDiscreet) {
                            "Compounding active"
                        } else if (remainingGap == 0.0) {
                            "Annual wealth milestone reached!"
                        } else {
                            "Need $currencySymbol${String.format(Locale.US, "%,.0f", remainingGap)} more to achieve milestone"
                        },
                        fontSize = 10.5.sp,
                        color = TextMuted,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Compact Animated Liquid Heart Canvas (92.dp)
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .clip(AppShapes.card)
                        .clickable(onClick = onInfoClick),
                    contentAlignment = Alignment.Center
                ) {
                    CleanLivingHeartCanvas(
                        fillPercentage = completionRatio,
                        modifier = Modifier.fillMaxSize()
                    )

                    Text(
                        text = "$pct%",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        color = if (completionRatio >= 0.48f) contrastOnColor(Primary800) else TextDark,
                        letterSpacing = (-0.5).sp,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
            }
        }
    }
}

// =========================================================
// COMPACT ANIMATED LIQUID HEART CANVAS
// =========================================================

@Composable
private fun CleanLivingHeartCanvas(
    fillPercentage: Float,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "HeartWaveTransition")

    val wavePhase1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "WavePhase1"
    )

    val wavePhase2 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "WavePhase2"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        val heartPath = Path().apply {
            moveTo(w / 2f, h * 0.28f)
            cubicTo(w * 0.28f, h * 0.04f, w * 0.02f, h * 0.22f, w * 0.02f, h * 0.48f)
            cubicTo(w * 0.02f, h * 0.70f, w * 0.26f, h * 0.84f, w / 2f, h * 0.98f)
            cubicTo(w * 0.74f, h * 0.84f, w * 0.98f, h * 0.70f, w * 0.98f, h * 0.48f)
            cubicTo(w * 0.98f, h * 0.22f, w * 0.72f, h * 0.04f, w / 2f, h * 0.28f)
            close()
        }

        drawPath(path = heartPath, color = CardWhite)
        drawPath(path = heartPath, color = Primary50.copy(alpha = 0.65f))

        clipPath(heartPath) {
            val safeFill = if (fillPercentage.isNaN() || fillPercentage.isInfinite()) 0.04f
            else fillPercentage.coerceIn(0.04f, 1.0f)
            val fillHeight = h * safeFill
            val fillTop = (h * 0.98f) - fillHeight
            val amplitude = 4.dp.toPx()
            val wavelength = w * 0.85f

            val backWave = Path().apply {
                val startY = fillTop + amplitude * sin(wavePhase1)
                moveTo(0f, startY)
                var x = 0f
                while (x <= w) {
                    val y = fillTop + amplitude * sin((2 * Math.PI * (x / wavelength) + wavePhase1).toFloat())
                    lineTo(x, y)
                    x += 2.5f
                }
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = backWave,
                brush = Brush.verticalGradient(
                    colors = listOf(Primary500.copy(alpha = 0.65f), Primary800),
                    startY = fillTop - 8f,
                    endY = h
                )
            )

            val frontSurface = Path()
            val frontWave = Path().apply {
                val startY = fillTop + (amplitude * 0.85f) * sin(-wavePhase2)
                moveTo(0f, startY)
                frontSurface.moveTo(0f, startY)
                var x = 0f
                while (x <= w) {
                    val y = fillTop + (amplitude * 0.85f) * sin((2 * Math.PI * (x / (wavelength * 0.92f)) - wavePhase2).toFloat())
                    lineTo(x, y)
                    frontSurface.lineTo(x, y)
                    x += 2.5f
                }
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = frontWave,
                brush = Brush.verticalGradient(
                    colors = listOf(Primary400, Primary900),
                    startY = fillTop - 8f,
                    endY = h
                )
            )

            drawPath(
                path = frontSurface,
                color = CardWhite.copy(alpha = 0.45f),
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        drawPath(
            path = heartPath,
            color = Primary200,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

// =========================================================
// 3. MULTI-YEAR COMPACT SEGMENTED PILLARS (WITH YEAR LABELS)
// =========================================================

@Composable
private fun MultiYearSegmentedPillarsCard(
    multiYearAssets: List<MultiYearAssetMetric>,
    selectedYear: Int,
    currencySymbol: String,
    isDiscreet: Boolean,
    onInfoClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(if (AppThemeState.isPitchBlack) 0.dp else 3.dp, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        color = CardWhite,
        border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.8f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppShapes.chip)
                    .clickable(onClick = onInfoClick),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Cumulative Portfolio Stock", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = TextDark)
                    Text("Multi-year asset compounding trajectory", fontSize = 10.5.sp, color = TextMuted)
                }

                IconButton(
                    onClick = onInfoClick,
                    modifier = Modifier.size(44.dp).clip(CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Graph Explanation",
                        tint = TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (multiYearAssets.isEmpty()) {
                Text(
                    text = "No historical portfolio records available for comparison.",
                    fontSize = 11.5.sp,
                    color = TextMuted,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                MultiYearSegmentedCanvas(
                    multiYearAssets = multiYearAssets,
                    selectedYear = selectedYear,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                )

                Spacer(modifier = Modifier.height(6.dp))

                // Aligned Year Labels underneath pillars (using exact column width alignment)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    multiYearAssets.forEach { item ->
                        val isCurrent = item.year == selectedYear
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "'${item.year.toString().takeLast(2)}",
                                fontSize = 10.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                color = if (isCurrent) PrimaryAccent else TextMuted
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    multiYearAssets.forEach { item ->
                        val isCurrent = item.year == selectedYear
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(AppShapes.chip)
                                .background(if (isCurrent) Primary50 else Color.Transparent)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Year ${item.year}",
                                    fontWeight = if (isCurrent) FontWeight.Black else FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = if (isCurrent) PrimaryTextOnSoft else TextDark
                                )
                                if (item.growthPercent != 0.0) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = AppShapes.pill,
                                        color = if (item.growthPercent >= 0) Success100 else Error100
                                    ) {
                                        Text(
                                            text = if (item.growthPercent >= 0) "+${item.growthPercent.toInt()}%" else "${item.growthPercent.toInt()}%",
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (item.growthPercent >= 0) Success700 else Error700,
                                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.5.dp)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = if (isDiscreet) "••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", item.totalAssets)}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = if (isCurrent) PrimaryTextOnSoft else TextDark,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiYearSegmentedCanvas(
    multiYearAssets: List<MultiYearAssetMetric>,
    selectedYear: Int,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val count = multiYearAssets.size.coerceAtLeast(1)
        val maxVal = multiYearAssets.maxOfOrNull { it.totalAssets }?.coerceAtLeast(100.0) ?: 100.0

        val barWidth = 32.dp.toPx()
        val colWidth = w / count

        multiYearAssets.forEachIndexed { idx, item ->
            // Center each bar precisely in its equal-width column to match Modifier.weight(1f) text labels below
            val x = idx * colWidth + (colWidth - barWidth) / 2f
            val ratio = (item.totalAssets / maxVal).toFloat().coerceIn(0.06f, 0.90f)
            val barH = (h * 0.70f) * ratio
            val isCurrent = item.year == selectedYear
            val baseY = h - 6.dp.toPx()

            drawRoundRect(
                brush = if (isCurrent) {
                    Brush.verticalGradient(
                        colors = listOf(Primary600, Success500),
                        startY = baseY - barH,
                        endY = baseY
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(Neutral400, Neutral300),
                        startY = baseY - barH,
                        endY = baseY
                    )
                },
                topLeft = Offset(x, baseY - barH),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
            )
        }

        drawLine(
            color = Neutral200,
            start = Offset(0f, h - 6.dp.toPx()),
            end = Offset(w, h - 6.dp.toPx()),
            strokeWidth = 1.dp.toPx()
        )
    }
}
