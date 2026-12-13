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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.data.TransactionEntity
import com.example.myfin.data.TransactionType
import com.example.myfin.ui.theme.*
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private val NEEDS_CATEGORY_SET = setOf(
    "utilities & living bills",
    "everyday living",
    "health & medical",
    "family & home support",
    "debt & financial obligations",
    "living",
    "rent",
    "bills"
)

@Composable
fun ReportsCategoriesTab(
    userProfileCurrency: String,
    totalExpenses: Double,
    totalAssets: Double,
    corporateOutlays: Double,
    corporateReimbursements: Double,
    allTimePendingClaim: Double = 0.0,
    allTimeAdvanceHeld: Double = 0.0,
    transactions: List<TransactionEntity>,
    allTransactions: List<TransactionEntity>,
    selectedTimeRange: TimeRangeFilter,
    isDiscreet: Boolean,
    onOpenMetricInfo: (ChartMetricInfo) -> Unit
) {
    val isPersonalExpense = remember {
        { tx: TransactionEntity ->
            tx.type == TransactionType.EXPENSE && !tx.category.trim().equals("Work & Professional", ignoreCase = true)
        }
    }

    val categoryExpenses = remember(transactions) {
        transactions
            .filter { isPersonalExpense(it) }
            .groupBy { it.category.trim() }
            .mapValues { entry -> entry.value.sumOf { it.amount } }
            .toList()
            .sortedByDescending { it.second }
    }

    val categorySurges = remember(allTransactions) {
        val now = Calendar.getInstance()
        val curM = now.get(Calendar.MONTH) + 1
        val curY = now.get(Calendar.YEAR)
        now.add(Calendar.MONTH, -1)
        val prevM = now.get(Calendar.MONTH) + 1
        val prevY = now.get(Calendar.YEAR)

        val curMap = allTransactions.filter {
            it.month == curM && it.year == curY && isPersonalExpense(it)
        }.groupBy { it.category.trim() }.mapValues { it.value.sumOf { tx -> tx.amount } }

        val prevMap = allTransactions.filter {
            it.month == prevM && it.year == prevY && isPersonalExpense(it)
        }.groupBy { it.category.trim() }.mapValues { it.value.sumOf { tx -> tx.amount } }

        curMap.mapNotNull { (cat, curAmt) ->
            val prevAmt = prevMap.entries.firstOrNull { it.key.equals(cat, ignoreCase = true) }?.value ?: 0.0
            if (prevAmt > 0 && curAmt > prevAmt) {
                val growth = (((curAmt - prevAmt) / prevAmt) * 100).toInt()
                if (growth >= 15) cat to growth else null
            } else null
        }.sortedByDescending { it.second }
    }

    val needsSum = remember(transactions) {
        transactions.filter {
            isPersonalExpense(it) && (it.category.trim().lowercase(Locale.ROOT) in NEEDS_CATEGORY_SET || it.linkedFixedBillId != null)
        }.sumOf { it.amount }
    }
    val wantsSum = remember(transactions, needsSum, totalExpenses) {
        max(0.0, totalExpenses - needsSum)
    }

    // Canonical Unified Metric Definitions (Discreet-Safe)
    val corporateFloatInfo = remember(
        userProfileCurrency,
        corporateOutlays,
        corporateReimbursements,
        allTimePendingClaim,
        allTimeAdvanceHeld,
        selectedTimeRange,
        isDiscreet
    ) {
        val outStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", corporateOutlays)}"
        val reimbStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", corporateReimbursements)}"
        val pendingStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", allTimePendingClaim)}"
        val advanceStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", allTimeAdvanceHeld)}"

        val allTimeLine = when {
            allTimePendingClaim > 0.0 -> "\nAll-Time Status: Company owes you $pendingStr"
            allTimeAdvanceHeld > 0.0 -> "\nAll-Time Status: Company advance held: $advanceStr"
            else -> "\nAll-Time Status: All settled"
        }

        ChartMetricInfo(
            title = "Corporate Work & Claims",
            subtitle = "Paid for Work vs. Received from Company",
            formula = "All-Time Net = Opening Balance + Paid for Work - From Company",
            breakdown = "${selectedTimeRange.label} Paid for Work: -$outStr\n${selectedTimeRange.label} From Company: +$reimbStr$allTimeLine",
            visualElements = listOf(
                "Owed to you" to "Total balance your company owes back to your personal vault.",
                "Advance held" to "Company advance held in your accounts, strictly ring-fenced from personal spending."
            ),
            advice = "Work expenses and reimbursements are ring-fenced from personal spending so business travel never distorts your true living budget."
        )
    }

    val spendingMatrixRadarInfo = remember(userProfileCurrency, categoryExpenses, selectedTimeRange, isDiscreet) {
        val topList = categoryExpenses.take(3).joinToString {
            val amtStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", it.second)}"
            "${it.first} ($amtStr)"
        }
        ChartMetricInfo(
            title = "Spending Matrix Radar",
            subtitle = "Multi-Axis Category Allocation (${selectedTimeRange.label})",
            formula = "Spoke Length = (Category Spend / Max Category Spend) * Max Radius",
            breakdown = "Evaluates personal expense density across your top categories in ${selectedTimeRange.label}.\nTop categories: ${topList.ifBlank { "None" }}",
            visualElements = listOf(
                "Radial Vertices" to "Protruding spikes represent categories absorbing the largest share of capital.",
                "Concentric Hexagons" to "Reference thresholds at 33%, 66%, and 100% of maximum category burn.",
                "Polygon Web" to "Your realized lifestyle expenditure footprint."
            ),
            advice = "A balanced hexagonal web prevents unmanaged spikes in any single category."
        )
    }

    val cashflowStreamSplitInfo = remember(userProfileCurrency, needsSum, wantsSum, totalAssets, isDiscreet) {
        val grandTotal = (needsSum + wantsSum + totalAssets).coerceAtLeast(1.0)
        val needsPct = ((needsSum / grandTotal) * 100).toInt()
        val wantsPct = ((wantsSum / grandTotal) * 100).toInt()
        val assetPct = ((totalAssets / grandTotal) * 100).toInt()

        val needsStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", needsSum)}"
        val wantsStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", wantsSum)}"
        val assetStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", totalAssets)}"

        ChartMetricInfo(
            title = "50 / 30 / 20 Cashflow Stream Split",
            subtitle = "Macro Budget Health & Funnel Proportions",
            formula = "Needs (50%) + Wants (30%) + SIP Wealth (20%)",
            breakdown = "Needs: $needsStr ($needsPct%)\nWants: $wantsStr ($wantsPct%)\nAssets / SIPs: $assetStr ($assetPct%)",
            visualElements = listOf(
                "Coral Top Band" to "Needs (Contractual rent, bills, groceries, non-negotiable living).",
                "Cobalt Middle Band" to "Wants (Dining, leisure, discretionary shopping).",
                "Teal Lower Band" to "Wealth SIPs (Compounding investment assets and mutual funds)."
            ),
            advice = "Aim to contain essential survival costs within 50% to maximize monthly wealth compounding."
        )
    }

    val budgetConsumptionInfo = remember(userProfileCurrency, totalExpenses, categoryExpenses.size, selectedTimeRange, isDiscreet) {
        val totalStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", totalExpenses)}"
        ChartMetricInfo(
            title = "Budget Consumption",
            subtitle = "Category Share of Outflow (${selectedTimeRange.label})",
            formula = "Category Share % = (Category Spend / Total Expenses) * 100",
            breakdown = "Total Outflow: $totalStr across ${categoryExpenses.size} categories in ${selectedTimeRange.label}.",
            visualElements = listOf(
                "Horizontal Gradient Bars" to "Visual proportion of budget absorbed by each category."
            ),
            advice = "Focus optimization on your top 2 categories to produce the highest capital retention impact."
        )
    }

    val categoryRosterInfo = remember(userProfileCurrency, totalExpenses, categoryExpenses.size, selectedTimeRange, isDiscreet) {
        val totalStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", totalExpenses)}"
        ChartMetricInfo(
            title = "Itemized Category Roster",
            subtitle = "Detailed Spend & Transaction History",
            formula = "Category Total = Sum of all transactions in category",
            breakdown = "Tracking ${categoryExpenses.size} active categories totaling $totalStr in ${selectedTimeRange.label}.",
            visualElements = listOf(
                "Mini Sparkline" to "Visual trajectory of transaction sizes within this category.",
                "Outflow Share" to "Percentage contribution to overall expenses."
            ),
            advice = "Watch out for frequent small-ticket transactions that quietly accumulate over time."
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

        // Corporate Work & Claims Banner (Synced with All-Time Pending Claim / Advance)
        val hasCorporateActivity = corporateOutlays > 0.0 ||
            corporateReimbursements > 0.0 ||
            allTimePendingClaim > 0.0 ||
            allTimeAdvanceHeld > 0.0

        if (hasCorporateActivity) {
            val isAdvanceHeld = allTimeAdvanceHeld > 0.0
            val isClaimDue = allTimePendingClaim > 0.0
            val displayAmount = when {
                isClaimDue -> allTimePendingClaim
                isAdvanceHeld -> allTimeAdvanceHeld
                else -> abs(corporateOutlays - corporateReimbursements)
            }
            val displayTitle = when {
                isClaimDue -> if (isDiscreet) "Company owes you ••••" else "Company owes you $userProfileCurrency${String.format(Locale.US, "%,.0f", allTimePendingClaim)}"
                isAdvanceHeld -> if (isDiscreet) "Company advance held: ••••" else "Company advance held: $userProfileCurrency${String.format(Locale.US, "%,.0f", allTimeAdvanceHeld)}"
                else -> "Corporate • All Settled"
            }
            val displayLabel = when {
                isClaimDue -> "Owed to you"
                isAdvanceHeld -> "Advance held"
                else -> "Settled"
            }
            val displayColor = when {
                isClaimDue -> Warning700
                isAdvanceHeld -> SoftTealTextOnSoft
                else -> Success700
            }
            val bannerBorderColor = when {
                isClaimDue -> Warning500.copy(alpha = 0.35f)
                isAdvanceHeld -> SoftTeal.copy(alpha = 0.40f)
                else -> Success500.copy(alpha = 0.35f)
            }
            val bannerBgBadge = when {
                isClaimDue -> Warning100
                isAdvanceHeld -> SoftTealLight
                else -> Success100
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(if (AppThemeState.isPitchBlack) 0.dp else 2.dp, AppShapes.card)
                    .clip(AppShapes.card)
                    .clickable { onOpenMetricInfo(corporateFloatInfo) },
                shape = AppShapes.card,
                color = CardWhite,
                border = BorderStroke(0.8.dp, bannerBorderColor)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(bannerBgBadge),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.WorkOutline,
                                contentDescription = null,
                                tint = displayColor,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayTitle,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = TextDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isDiscreet) "••••" else "Paid for Work: -$userProfileCurrency${String.format(Locale.US, "%,.0f", corporateOutlays)} • From Company: +$userProfileCurrency${String.format(Locale.US, "%,.0f", corporateReimbursements)}",
                                fontSize = 10.5.sp,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", displayAmount)}",
                                fontWeight = FontWeight.Black,
                                fontSize = 14.sp,
                                color = displayColor,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                            Text(
                                text = displayLabel,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = displayColor
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        shape = AppShapes.pill,
                        color = bannerBgBadge,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(displayColor)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Ring-Fenced: Excluded from personal living burn calculations",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = displayColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        // Spending Matrix Radar Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenMetricInfo(spendingMatrixRadarInfo) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Spending Matrix",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = TextDark
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Default.Info, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
                }
                Text(
                    text = "Personal Lifestyle Outflow Distribution",
                    fontSize = 11.5.sp,
                    color = TextMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        val radarDotColors = listOf(PrimaryAccent, SoftTeal, Success500, Warning500, Error500, Primary400)
        val topRadarCategories = categoryExpenses.take(6)

        if (topRadarCategories.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clickable { onOpenMetricInfo(spendingMatrixRadarInfo) },
                contentAlignment = Alignment.Center
            ) {
                Text("No categorized expenses in this cycle", fontSize = 12.sp, color = TextMuted)
            }
        } else if (topRadarCategories.size < 3) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppShapes.panel)
                    .clickable { onOpenMetricInfo(spendingMatrixRadarInfo) }
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(CircleShape)
                        .background(BorderLight.copy(alpha = 0.45f))
                ) {
                    topRadarCategories.forEachIndexed { idx, (_, amt) ->
                        val ratio = if (totalExpenses > 0) (amt / totalExpenses).toFloat().coerceIn(0.05f, 1f) else 1f
                        Box(
                            modifier = Modifier
                                .weight(ratio)
                                .fillMaxHeight()
                                .background(radarDotColors[idx % radarDotColors.size])
                        )
                    }
                }
                Text(
                    text = "Radar web activates with 3+ categories",
                    fontSize = 11.sp,
                    color = TextMuted
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .clip(AppShapes.panel)
                    .clickable { onOpenMetricInfo(spendingMatrixRadarInfo) },
                contentAlignment = Alignment.Center
            ) {
                CategoryRadarWebCanvas(
                    categoryExpenses = topRadarCategories,
                    dotColors = radarDotColors
                )
            }
        }

        // Compact category legend below radar
        if (topRadarCategories.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                topRadarCategories.chunked(2).forEach { rowPair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowPair.forEach { (cat, amt) ->
                            val idx = topRadarCategories.indexOfFirst { it.first == cat }.coerceAtLeast(0)
                            val dotColor = radarDotColors[idx % radarDotColors.size]
                            val catRatio = if (totalExpenses > 0) ((amt / totalExpenses) * 100).toInt() else 0
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(CanvasLight)
                                    .clickable { onOpenMetricInfo(spendingMatrixRadarInfo) }
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = cat,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "$catRatio%",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryAccent,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                        if (rowPair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        // 50 / 30 / 20 Cashflow Split Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenMetricInfo(cashflowStreamSplitInfo) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Cashflow Stream Split",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = TextDark
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Default.Info, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
                }
                Text(
                    text = "Needs (50%) • Wants (30%) • SIP Assets (20%)",
                    fontSize = 11.sp,
                    color = TextMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        SymmetricalFunnelRibbonCanvas(
            needsAmount = needsSum,
            wantsAmount = wantsSum,
            assetAmount = totalAssets,
            currency = userProfileCurrency,
            isDiscreet = isDiscreet,
            onOpenInfo = { onOpenMetricInfo(cashflowStreamSplitInfo) }
        )

        if (categorySurges.isNotEmpty()) {
            Spacer(modifier = Modifier.height(24.dp))
            val topSurge = categorySurges.first()
            val surgeMetricInfo = remember(topSurge) {
                ChartMetricInfo(
                    title = "Velocity Surge Analysis",
                    subtitle = "Month-over-Month Category Inflation",
                    formula = "Surge % = ((This Month - Last Month) / Last Month) * 100",
                    breakdown = "${topSurge.first} spiked by +${topSurge.second}% compared to the prior calendar month.",
                    visualElements = listOf(
                        "Amber Badge" to "Alerts when any category grows by more than 15% in a single cycle."
                    ),
                    advice = "Audit subcategories under ${topSurge.first} to check for one-time spikes versus recurring subscription price hikes."
                )
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppShapes.panel)
                    .clickable { onOpenMetricInfo(surgeMetricInfo) },
                shape = AppShapes.panel,
                color = Warning100,
                border = BorderStroke(0.7.dp, Warning500.copy(alpha = 0.35f))
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.TrendingUp, contentDescription = null, tint = Warning700, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("Month-over-Month Velocity Surge", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextDark)
                        Text("${topSurge.first} increased by +${topSurge.second}% vs last cycle", fontSize = 11.sp, color = Warning700)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Budget Consumption Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenMetricInfo(budgetConsumptionInfo) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Budget Consumption",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = TextDark
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.Default.Info, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        if (categoryExpenses.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("No categorized expenses in this cycle", fontSize = 12.sp, color = TextMuted)
            }
        } else {
            categoryExpenses.take(4).forEach { (cat, amount) ->
                val ratio = if (totalExpenses > 0) (amount / totalExpenses).toFloat() else 0f
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(AppShapes.chip)
                        .clickable {
                            val amtStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", amount)}"
                            onOpenMetricInfo(
                                ChartMetricInfo(
                                    title = "$cat Consumption",
                                    subtitle = "Share of Total Outflow",
                                    formula = "Share % = (Category Spend / Total Expenses) * 100",
                                    breakdown = "Realized spend of $amtStr, absorbing ${(ratio * 100).toInt()}% of total expenses in ${selectedTimeRange.label}.",
                                    advice = "Target reducing variable expenses in your top 2 categories to free up cash for emergency reserves."
                                )
                            )
                        }
                        .padding(vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = cat,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextDark,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isDiscreet) "•••• (${(ratio * 100).toInt()}%)" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", amount)} (${(ratio * 100).toInt()}%)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryAccent,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(BorderLight.copy(alpha = 0.5f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(ratio.coerceIn(0.04f, 1f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(Brush.horizontalGradient(listOf(SoftTeal, Primary600)))
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Itemized Category Roster Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenMetricInfo(categoryRosterInfo) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Itemized Category Roster",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = TextDark
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.Default.Info, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        if (categoryExpenses.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("No categorized expenses in this cycle", fontSize = 12.sp, color = TextMuted)
            }
        } else {
            categoryExpenses.forEach { (cat, amount) ->
                val ratio = if (totalExpenses > 0) (amount / totalExpenses) * 100 else 0.0
                val catTxs = remember(transactions, cat) {
                    transactions
                        .filter { it.category.trim().equals(cat, ignoreCase = true) && isPersonalExpense(it) }
                        .sortedBy { it.date }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(AppShapes.chip)
                        .clickable {
                            val amtStr = if (isDiscreet) "••••" else "$userProfileCurrency${String.format(Locale.US, "%,.0f", amount)}"
                            onOpenMetricInfo(
                                ChartMetricInfo(
                                    title = "$cat Audit",
                                    subtitle = "Category Breakdown & Sparkline",
                                    formula = "Total = Σ Transactions($cat)",
                                    breakdown = "Total spent: $amtStr across ${catTxs.size} transactions in ${selectedTimeRange.label}.",
                                    visualElements = listOf(
                                        "Mini Sparkline" to "Visual trajectory of transaction sizes within this category (oldest to newest)."
                                    ),
                                    advice = "Review smaller, frequent charges that quietly accumulate into large monthly totals."
                                )
                            )
                        }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = cat,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${String.format(Locale.US, "%.1f", ratio)}% total outflow",
                            fontSize = 11.sp,
                            color = TextMuted,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Canvas(
                        modifier = Modifier
                            .width(52.dp)
                            .height(20.dp)
                    ) {
                        if (catTxs.size >= 2) {
                            val maxCatTx = catTxs.maxOf { it.amount }.coerceAtLeast(1.0)
                            val p = Path()
                            catTxs.forEachIndexed { i, tx ->
                                val px = (i.toFloat() / (catTxs.size - 1)) * size.width
                                val py = size.height * (1f - (tx.amount / maxCatTx).toFloat().coerceIn(0.1f, 0.9f))
                                if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
                            }
                            drawPath(p, color = PrimaryAccent, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))
                        } else if (catTxs.size == 1) {
                            val midY = size.height * 0.5f
                            drawLine(
                                color = PrimaryAccent.copy(alpha = 0.35f),
                                start = Offset(0f, midY),
                                end = Offset(size.width, midY),
                                strokeWidth = 1.2.dp.toPx()
                            )
                            drawCircle(
                                color = PrimaryAccent,
                                radius = 3.dp.toPx(),
                                center = Offset(size.width * 0.5f, midY)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Text(
                        text = if (isDiscreet) "••••" else "-$userProfileCurrency${String.format(Locale.US, "%,.0f", amount)}",
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        color = Error700,
                        maxLines = 1,
                        softWrap = false,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
                HorizontalDivider(color = BorderLight.copy(alpha = 0.35f), thickness = 0.7.dp)
            }
        }
    }
}

@Composable
private fun CategoryRadarWebCanvas(
    categoryExpenses: List<Pair<String, Double>>,
    dotColors: List<Color>
) {
    val textMeasurer = rememberTextMeasurer()
    val labelColor = TextMuted
    Canvas(modifier = Modifier.fillMaxSize()) {
        val numAxes = categoryExpenses.size.coerceIn(3, 6)
        val c = center
        val maxR = size.minDimension * 0.31f

        for (ring in 1..3) {
            val r = maxR * (ring / 3f)
            val ringPath = Path()
            for (i in 0 until numAxes) {
                val angle = (i * 2 * Math.PI / numAxes) - Math.PI / 2
                val x = c.x + (r * cos(angle)).toFloat()
                val y = c.y + (r * sin(angle)).toFloat()
                if (i == 0) ringPath.moveTo(x, y) else ringPath.lineTo(x, y)
            }
            ringPath.close()
            drawPath(ringPath, color = BorderLight.copy(alpha = 0.5f), style = Stroke(width = 0.8.dp.toPx()))
        }

        for (i in 0 until numAxes) {
            val angle = (i * 2 * Math.PI / numAxes) - Math.PI / 2
            val x = c.x + (maxR * cos(angle)).toFloat()
            val y = c.y + (maxR * sin(angle)).toFloat()
            drawLine(color = BorderLight.copy(alpha = 0.6f), start = c, end = Offset(x, y), strokeWidth = 0.8.dp.toPx())
        }

        val maxAmount = categoryExpenses.maxOfOrNull { it.second }?.coerceAtLeast(1.0) ?: 1.0
        val polyPath = Path()
        val vertexPoints = mutableListOf<Offset>()

        for (i in 0 until numAxes) {
            val amt = categoryExpenses.getOrNull(i)?.second ?: 0.0
            val ratio = if (categoryExpenses.isNotEmpty()) (amt / maxAmount).toFloat().coerceIn(0.15f, 0.95f) else 0.2f
            val r = maxR * ratio
            val angle = (i * 2 * Math.PI / numAxes) - Math.PI / 2
            val x = c.x + (r * cos(angle)).toFloat()
            val y = c.y + (r * sin(angle)).toFloat()
            val pt = Offset(x, y)
            vertexPoints.add(pt)
            if (i == 0) polyPath.moveTo(x, y) else polyPath.lineTo(x, y)
        }
        polyPath.close()

        drawPath(polyPath, color = PrimaryAccent.copy(alpha = 0.22f))
        drawPath(polyPath, color = PrimaryAccent, style = Stroke(width = 2.dp.toPx()))

        for (i in vertexPoints.indices) {
            val pt = vertexPoints[i]
            val ptColor = dotColors[i % dotColors.size]
            drawCircle(color = CardWhite, radius = 4.dp.toPx(), center = pt)
            drawCircle(color = ptColor, radius = 2.5.dp.toPx(), center = pt)

            val rawName = categoryExpenses.getOrNull(i)?.first.orEmpty()
            if (rawName.isNotEmpty()) {
                val shortName = if (rawName.length > 10) rawName.take(9) + "…" else rawName
                val measured = textMeasurer.measure(
                    text = AnnotatedString(shortName),
                    style = TextStyle(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = labelColor)
                )
                val angle = (i * 2 * Math.PI / numAxes) - Math.PI / 2
                val labelR = maxR + 14.dp.toPx()
                val lx = (c.x + (labelR * cos(angle)).toFloat() - measured.size.width / 2f)
                    .coerceIn(0f, (size.width - measured.size.width).coerceAtLeast(0f))
                val ly = (c.y + (labelR * sin(angle)).toFloat() - measured.size.height / 2f)
                    .coerceIn(0f, (size.height - measured.size.height).coerceAtLeast(0f))
                drawText(textLayoutResult = measured, topLeft = Offset(lx, ly))
            }
        }
    }
}

@Composable
private fun SymmetricalFunnelRibbonCanvas(
    needsAmount: Double,
    wantsAmount: Double,
    assetAmount: Double,
    currency: String,
    isDiscreet: Boolean,
    onOpenInfo: () -> Unit
) {
    val rawTotal = needsAmount + wantsAmount + assetAmount
    if (rawTotal <= 0.0) {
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
                Text("No cashflow split activity in this cycle", fontSize = 12.sp, color = TextMuted)
            }
        }
        return
    }

    val total = rawTotal.coerceAtLeast(1.0)
    val needsPct = ((needsAmount / total) * 100).toInt()
    val wantsPct = ((wantsAmount / total) * 100).toInt()
    val assetPct = ((assetAmount / total) * 100).toInt()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppShapes.panel)
            .clickable { onOpenInfo() }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
        ) {
            val w = size.width
            val h = size.height

            val needsWeight = if (needsAmount <= 0.0) 0.03f else (needsAmount / total).toFloat().coerceAtLeast(0.08f)
            val wantsWeight = if (wantsAmount <= 0.0) 0.03f else (wantsAmount / total).toFloat().coerceAtLeast(0.08f)
            val assetWeight = if (assetAmount <= 0.0) 0.03f else (assetAmount / total).toFloat().coerceAtLeast(0.08f)
            val weightSum = (needsWeight + wantsWeight + assetWeight).coerceAtLeast(0.01f)

            val band1Bottom = h * (needsWeight / weightSum)
            val band2Bottom = (h * ((needsWeight + wantsWeight) / weightSum)).coerceAtLeast(band1Bottom)

            val path1 = Path().apply {
                moveTo(0f, 0f)
                cubicTo(w * 0.35f, 0f, w * 0.65f, 0f, w, 0f)
                lineTo(w, band1Bottom)
                cubicTo(w * 0.65f, band1Bottom, w * 0.35f, h * 0.35f, 0f, h * 0.35f)
                close()
            }
            drawPath(path1, color = Error500.copy(alpha = 0.85f))

            val path2 = Path().apply {
                moveTo(0f, h * 0.35f)
                cubicTo(w * 0.35f, h * 0.35f, w * 0.65f, band1Bottom, w, band1Bottom)
                lineTo(w, band2Bottom)
                cubicTo(w * 0.65f, band2Bottom, w * 0.35f, h * 0.65f, 0f, h * 0.65f)
                close()
            }
            drawPath(path2, color = PrimaryAccent.copy(alpha = 0.85f))

            val path3 = Path().apply {
                moveTo(0f, h * 0.65f)
                cubicTo(w * 0.35f, h * 0.65f, w * 0.65f, band2Bottom, w, band2Bottom)
                lineTo(w, h)
                cubicTo(w * 0.65f, h, w * 0.35f, h, 0f, h)
                close()
            }
            drawPath(path3, color = SoftTeal.copy(alpha = 0.85f))
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(Error500))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Needs $needsPct%", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextDark, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(Primary600))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Wants $wantsPct%", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextDark, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(SoftTeal))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Assets $assetPct%", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextDark, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
            }
        }
    }
}
