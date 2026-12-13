package com.example.myfin.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.data.AccountBalanceResult
import com.example.myfin.ui.theme.*
import java.util.Locale
import kotlin.math.sqrt

@Composable
fun ReportsWealthTab(
    userProfileCurrency: String,
    vaultMode: String,
    onOpenStrategyInfo: () -> Unit,
    totalInvestments: Double,
    realizableNetWorth: Double,
    activeReceivables: Double = 0.0,
    totalDebtOwed: Double = 0.0,
    monthlyBurnRate: Double,
    accounts: List<AccountBalanceResult>,
    isDiscreet: Boolean,
    onOpenMetricInfo: (ChartMetricInfo) -> Unit
) {
    val totalLiquid = remember(accounts) { accounts.sumOf { it.currentBalance } }
    val isInfiniteRunway = monthlyBurnRate <= 0.0 && totalLiquid > 0.0
    val runwayMonths = remember(totalLiquid, monthlyBurnRate) {
        if (monthlyBurnRate > 0) (totalLiquid / monthlyBurnRate) else if (totalLiquid > 0) 99.0 else 0.0
    }
    val is3Vault = !vaultMode.equals("SIMPLE", ignoreCase = true)

    val bankAmount = remember(accounts) {
        accounts.filter { !it.accountType.equals("Cash", true) }.sumOf { it.currentBalance }
    }
    val cashAmount = remember(accounts) {
        accounts.filter { it.accountType.equals("Cash", true) }.sumOf { it.currentBalance }
    }

    // =========================================================
    // CANONICAL UNIFIED METRIC DEFINITIONS (GRAPH & TITLE SYNC)
    // =========================================================

    val netCapitalTrajectoryInfo = remember(userProfileCurrency, totalLiquid, totalInvestments, activeReceivables, totalDebtOwed, realizableNetWorth, isDiscreet) {
        val liqStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", totalLiquid)}"
        val invStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", totalInvestments)}"
        val recStr = if (isDiscreet) "••••" else "+$userProfileCurrency${String.format(Locale.US, "%,.0f", activeReceivables)}"
        val debtStr = if (isDiscreet) "••••" else "-$userProfileCurrency${String.format(Locale.US, "%,.0f", totalDebtOwed)}"
        val rnwStr = if (isDiscreet) "••••" else "${if (realizableNetWorth < 0) "-" else ""}$userProfileCurrency${String.format(Locale.US, "%,.0f", kotlin.math.abs(realizableNetWorth))}"
        ChartMetricInfo(
            title = "Net Capital Trajectory & Silhouette",
            subtitle = "Liquid Reserves vs. Compounding Wealth Assets",
            formula = "Realizable Net Worth = Liquid Reserves + Active Investments + Receivables - Total Debt",
            breakdown = "Liquid Vaults: $liqStr\nInvested Portfolio: $invStr\nFriend Receivables: $recStr\nDebt Liabilities: $debtStr\nRealizable Net Worth: $rnwStr",
            visualElements = listOf(
                "Cobalt Silhouette Layer" to "Liquid defensive buffer held across bank and cash accounts.",
                "Teal Silhouette Layer" to "Compounding market portfolio stock (Mutual funds, gold, SIPs)."
            ),
            advice = "Visualizes your liquid defensive buffer alongside appreciating capital. Aim to grow the teal compounding layer faster than the liquid baseline."
        )
    }

    val capitalDistributionInfo = remember(userProfileCurrency, bankAmount, cashAmount, totalInvestments, isDiscreet) {
        val bankStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", bankAmount)}"
        val cashStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", cashAmount)}"
        val invStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", totalInvestments)}"
        ChartMetricInfo(
            title = "Capital Allocation Bubbles",
            subtitle = "Three-Tier Wealth Balance Distribution",
            formula = "Total Capital = Bank Reserves + Cash Buffer + Invested Assets",
            breakdown = "Bank Reserves: $bankStr\nCash Buffer: $cashStr\nInvested Portfolio: $invStr",
            visualElements = listOf(
                "Cobalt Bubble" to "Bank balances held in operating and commitments accounts.",
                "Teal Bubble" to "Long-term investment assets, mutual funds, and wealth accounts.",
                "Emerald Bubble" to "Physical cash and petty expense buffers."
            ),
            advice = "Maintain small, focused cash reserves while routing excess bank liquidity into compounding investments."
        )
    }

    val emergencyRunwayInfo = remember(userProfileCurrency, totalLiquid, monthlyBurnRate, runwayMonths, isDiscreet) {
        val liqStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", totalLiquid)}"
        val burnStr = if (isDiscreet) "••••/mo" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", monthlyBurnRate)}/mo"
        val rwyStr = when {
            isDiscreet -> "•• Months"
            isInfiniteRunway -> "99+ Mos"
            else -> "${String.format(Locale.US, "%.1f", runwayMonths)} Months"
        }
        ChartMetricInfo(
            title = "Emergency Buffer Runway",
            subtitle = "Financial Survival Duration at Baseline Burn",
            formula = "Runway Months = Liquid Vaults ÷ Average Monthly Burn",
            breakdown = "Liquid Reserves: $liqStr\nMonthly Burn Rate: $burnStr\nRunway Buffer: $rwyStr",
            visualElements = listOf(
                "Runway Counter" to "Months your liquid reserves can fund full living expenses without any new income."
            ),
            advice = "Maintaining at least a 6-month buffer covers unexpected career or business interruptions without forcing distress asset liquidations."
        )
    }

    val vaultsStatusInfo = remember(accounts.size, is3Vault) {
        ChartMetricInfo(
            title = if (is3Vault) "Strategic Vault Architecture" else "Vaults Liquidity Status",
            subtitle = if (is3Vault) "Operating, Commitments & Fortress Tiers" else "Universal Account Balances",
            formula = "Spendable Surplus = Current Balance - MAB Buffer",
            breakdown = "Monitoring ${accounts.size} active accounts across all liquidity tiers.",
            visualElements = listOf(
                "Tier Badge" to "Indicates whether the account funds daily living, bills, or emergency reserves.",
                "MAB Buffer" to "Minimum required account balance protected against overdraft charges."
            ),
            advice = "Keep minimum balance floors protected and sweep uncommitted surpluses to your Fortress tier."
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(
                top = 4.dp,
                bottom = 124.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            )
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        // 1. Net Capital Trajectory Header & Area Chart
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenMetricInfo(netCapitalTrajectoryInfo) },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Net Capital Trajectory",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = TextDark
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Default.Info, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
                }
                Text(
                    text = "Liquid Reserves + Invested Portfolio",
                    fontSize = 11.5.sp,
                    color = TextMuted
                )
            }

            Surface(
                modifier = Modifier
                    .clip(AppShapes.pill)
                    .clickable { onOpenStrategyInfo() },
                shape = AppShapes.pill,
                color = if (is3Vault) Primary50 else CanvasLight,
                border = BorderStroke(0.7.dp, if (is3Vault) Primary600 else BorderLight)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (is3Vault) Icons.Default.Layers else Icons.Default.AccountBalanceWallet,
                        contentDescription = null,
                        tint = if (is3Vault) PrimaryTextOnSoft else TextDark,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (is3Vault) "3-Vault" else "Simple",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (is3Vault) PrimaryTextOnSoft else TextDark
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        LayeredMountainAreaChartCanvas(
            liquidTotal = totalLiquid,
            assetTotal = totalInvestments,
            currencySymbol = userProfileCurrency,
            isDiscreet = isDiscreet,
            onOpenInfo = { onOpenMetricInfo(netCapitalTrajectoryInfo) }
        )

        Spacer(modifier = Modifier.height(28.dp))

        // 2. Capital Distribution Header & Bubbles
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenMetricInfo(capitalDistributionInfo) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Capital Distribution",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = TextDark
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.Default.Info, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
            }
        }
        Spacer(modifier = Modifier.height(14.dp))

        ThreeBubbleAllocationCanvas(
            bankAmount = bankAmount,
            cashAmount = cashAmount,
            assetAmount = totalInvestments,
            currency = userProfileCurrency,
            isDiscreet = isDiscreet,
            onOpenInfo = { onOpenMetricInfo(capitalDistributionInfo) }
        )

        Spacer(modifier = Modifier.height(28.dp))

        // 3. Emergency Buffer Runway Header & Metric
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenMetricInfo(emergencyRunwayInfo) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Emergency Buffer Runway",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = TextDark
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.Default.Info, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { onOpenMetricInfo(emergencyRunwayInfo) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = when {
                        isDiscreet -> "•• Months"
                        isInfiniteRunway -> "99+ Mos"
                        else -> "${String.format(Locale.US, "%.1f", runwayMonths)} Months"
                    },
                    fontWeight = FontWeight.Black,
                    fontSize = 24.sp,
                    color = SoftTealTextOnSoft,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                Text("Living expenses secured in vaults", fontSize = 11.5.sp, color = TextMuted)
            }
            Box(
                modifier = Modifier
                    .clip(AppShapes.pill)
                    .background(SoftTealLight)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (runwayMonths >= 6) "Healthy Cushion" else "Building Buffer",
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = SoftTealTextOnSoft
                )
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // 4. Strategic Vaults Status Header & Itemized List
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenMetricInfo(vaultsStatusInfo) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (is3Vault) "Strategic Vaults Status" else "Vaults Liquidity Status",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = TextDark
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.Default.Info, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        if (accounts.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.card,
                color = CardWhite,
                border = BorderStroke(0.8.dp, BorderLight)
            ) {
                Text(
                    text = "No liquid vaults or bank accounts configured yet.",
                    fontSize = 12.5.sp,
                    color = TextMuted,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            accounts.forEach { acc ->
                val spendableSurplus = (acc.currentBalance - acc.minBalance).coerceAtLeast(0.0)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val balStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", acc.currentBalance)}"
                            val mabStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", acc.minBalance)}"
                            val surStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", spendableSurplus)}"
                            onOpenMetricInfo(
                                ChartMetricInfo(
                                    title = "${acc.accountName} Vault Audit",
                                    subtitle = "${acc.accountType} Tier Account Details",
                                    formula = "Spendable Surplus = Current Balance - Minimum Account Balance",
                                    breakdown = "Current Balance: $balStr\nMAB Protected Buffer: $mabStr\nFree Spendable Surplus: $surStr",
                                    visualElements = listOf(
                                        "MAB Buffer" to "Required minimum balance protected against overdraft charges.",
                                        "Free Surplus" to "Liquid funds freely available for safe spending or sweeping."
                                    ),
                                    advice = "Only spendable surplus above the MAB floor is factored into Safe-to-Spend algorithms."
                                )
                            )
                        }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (acc.accountType.equals("Cash", true)) SoftTealLight else Primary50),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (acc.accountType.equals("Cash", true)) Icons.Default.Payments else Icons.Default.AccountBalance,
                                contentDescription = null,
                                tint = if (acc.accountType.equals("Cash", true)) SoftTealTextOnSoft else PrimaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = acc.accountName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = TextDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (is3Vault) "${acc.accountType} Tier" else "${acc.accountType} Vault", fontSize = 11.sp, color = TextMuted)
                                if (acc.minBalance > 0.0) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (isDiscreet) "• MAB: ••••" else "• MAB: $userProfileCurrency${String.format(Locale.US, "%,.0f", acc.minBalance)}",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryAccent,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
                        }
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", acc.currentBalance)}",
                            fontWeight = FontWeight.Black,
                            fontSize = 14.5.sp,
                            color = TextDark,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                        if (acc.minBalance > 0.0) {
                            Text(
                                text = if (isDiscreet) "Surplus: ••••" else "Surplus: $userProfileCurrency${String.format(Locale.US, "%,.0f", spendableSurplus)}",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = SoftTealTextOnSoft,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        } else {
                            Text(
                                text = if (isDiscreet) "Base: ••••" else "Base: $userProfileCurrency${String.format(Locale.US, "%,.0f", acc.startingBalance)}",
                                fontSize = 10.5.sp,
                                color = TextMuted,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
                HorizontalDivider(color = BorderLight.copy(alpha = 0.35f), thickness = 0.7.dp)
            }
        }
    }
}

@Composable
private fun LayeredMountainAreaChartCanvas(
    liquidTotal: Double,
    assetTotal: Double,
    currencySymbol: String,
    isDiscreet: Boolean,
    onOpenInfo: () -> Unit
) {
    val hasWealthData = (liquidTotal.coerceAtLeast(0.0) + assetTotal.coerceAtLeast(0.0)) > 0.0
    Box(modifier = Modifier.fillMaxWidth().clickable { onOpenInfo() }) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
        ) {
            val w = size.width
            val h = size.height

            if (!hasWealthData) {
                drawLine(
                    color = BorderLight.copy(alpha = 0.8f),
                    start = Offset(0f, h * 0.78f),
                    end = Offset(w, h * 0.78f),
                    strokeWidth = 1.5.dp.toPx()
                )
                return@Canvas
            }

            val safeLiquid = liquidTotal.coerceAtLeast(0.0)
            val safeAsset = assetTotal.coerceAtLeast(0.0)
            val maxLayer = maxOf(safeLiquid, safeAsset, 1.0)
            val liquidRatio = (safeLiquid / maxLayer).toFloat().coerceIn(0.12f, 0.90f)
            val assetRatio = (safeAsset / maxLayer).toFloat().coerceIn(0.12f, 0.90f)

            if (safeLiquid > 0.0) {
                val topY = h * (1f - liquidRatio)
                val startY = h * (1f - liquidRatio * 0.55f)
                val p1 = Path().apply {
                    moveTo(0f, startY)
                    cubicTo(w * 0.30f, h * (1f - liquidRatio * 0.72f), w * 0.65f, h * (1f - liquidRatio * 0.90f), w, topY)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(
                    p1,
                    brush = Brush.verticalGradient(listOf(Primary600.copy(alpha = 0.45f), Primary50))
                )
            }

            if (safeAsset > 0.0) {
                val topY = h * (1f - assetRatio)
                val startY = h * (1f - assetRatio * 0.45f)
                val p2 = Path().apply {
                    moveTo(0f, startY)
                    cubicTo(w * 0.35f, h * (1f - assetRatio * 0.65f), w * 0.70f, h * (1f - assetRatio * 0.85f), w, topY)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(
                    p2,
                    brush = Brush.verticalGradient(listOf(SoftTeal.copy(alpha = 0.55f), SoftTealLight.copy(alpha = 0.15f)))
                )
            }
        }

        if (!hasWealthData) {
            Surface(
                shape = AppShapes.pill,
                color = CardWhite,
                border = BorderStroke(0.6.dp, BorderLight),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 18.dp)
            ) {
                Text(
                    text = "No asset balances recorded yet",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextMuted,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(Primary600))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Liquid Cash", fontSize = 10.sp, color = TextDark, fontWeight = FontWeight.Bold)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(SoftTeal))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Investments", fontSize = 10.sp, color = TextDark, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ThreeBubbleAllocationCanvas(
    bankAmount: Double,
    cashAmount: Double,
    assetAmount: Double,
    currency: String,
    isDiscreet: Boolean,
    onOpenInfo: () -> Unit
) {
    val safeBank = bankAmount.coerceAtLeast(0.0)
    val safeAsset = assetAmount.coerceAtLeast(0.0)
    val safeCash = cashAmount.coerceAtLeast(0.0)
    val maxVal = maxOf(safeBank, safeAsset, safeCash)

    if (maxVal <= 0.0) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(AppShapes.card)
                .clickable { onOpenInfo() },
            shape = AppShapes.card,
            color = CardWhite,
            border = BorderStroke(0.8.dp, BorderLight)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("No capital reserves or holdings recorded yet", fontSize = 12.sp, color = TextMuted)
            }
        }
        return
    }

    fun bubbleSize(amt: Double): Dp {
        if (amt <= 0.0) return 54.dp
        val ratio = sqrt((amt / maxVal).toFloat()).coerceIn(0f, 1f)
        return (56f + ratio * 36f).dp
    }

    fun compactAmt(amt: Double): String = when {
        isDiscreet -> "••••"
        amt >= 1000.0 -> "$currency${(amt / 1000.0).toInt()}k"
        else -> "$currency${amt.toInt()}"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(104.dp)
            .clip(AppShapes.card)
            .clickable { onOpenInfo() },
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val bankFg = contrastOnColor(Primary600)
        Box(
            modifier = Modifier
                .size(bubbleSize(safeBank))
                .clip(CircleShape)
                .background(Primary600),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(4.dp)) {
                Text("Banks", fontSize = 10.sp, color = bankFg.copy(alpha = 0.88f), maxLines = 1)
                Text(
                    text = compactAmt(safeBank),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black,
                    color = bankFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        }

        val assetFg = contrastOnColor(SoftTeal)
        Box(
            modifier = Modifier
                .size(bubbleSize(safeAsset))
                .clip(CircleShape)
                .background(SoftTeal),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(4.dp)) {
                Text("Portfolio", fontSize = 10.sp, color = assetFg.copy(alpha = 0.88f), maxLines = 1)
                Text(
                    text = compactAmt(safeAsset),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Black,
                    color = assetFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        }

        val cashFg = contrastOnColor(Success500)
        Box(
            modifier = Modifier
                .size(bubbleSize(safeCash))
                .clip(CircleShape)
                .background(Success500),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(4.dp)) {
                Text("Cash", fontSize = 10.sp, color = cashFg.copy(alpha = 0.88f), maxLines = 1)
                Text(
                    text = compactAmt(safeCash),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    color = cashFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}
