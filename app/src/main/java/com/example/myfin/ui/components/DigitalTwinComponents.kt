package com.example.myfin.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.data.AccountBalanceResult
import com.example.myfin.data.UserProfile
import com.example.myfin.domain.AccountMabRadar
import com.example.myfin.domain.CashflowTwinProjection
import com.example.myfin.domain.PayCycleMode
import com.example.myfin.ui.PaydayAllocationPlan
import com.example.myfin.ui.theme.*
import com.example.myfin.ui.util.CurrencyFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

fun buildMabNowBarAlert(
    id: String,
    accountName: String,
    isImmediateBreach: Boolean,
    immediateDeficit: Double,
    projectedRadar: AccountMabRadar?,
    currencySymbol: String,
    isDiscreet: Boolean,
    onDefend: () -> Unit
): NowBarAlert? {
    val hasProjected = projectedRadar != null &&
        projectedRadar.firstBreachDayOffset != null &&
        projectedRadar.shortfallToSafeMab > 0.0
    if (!isImmediateBreach && !hasProjected) return null

    val title = if (isImmediateBreach) {
        "MAB Shortfall: $accountName"
    } else {
        val d = projectedRadar?.firstBreachDayOffset ?: 0
        val whenWord = when {
            d <= 0 -> "now"
            d == 1 -> "tomorrow"
            else -> "in ${d}d"
        }
        "MAB Alert: $accountName ($whenWord)"
    }
    val deficitAmount = if (isImmediateBreach) immediateDeficit else (projectedRadar?.shortfallToSafeMab ?: 0.0)
    val deficitStr = if (isDiscreet) "••••" else CurrencyFormatter.formatWhole(deficitAmount, currencySymbol)
    val causeStr = projectedRadar?.triggeringEventTitle?.let { " • Trigger: $it" }.orEmpty()

    return NowBarAlert(
        id = id,
        icon = Icons.Default.WarningAmber,
        iconTint = Error700,
        iconBg = Error100,
        title = title,
        subtitle = "Need $deficitStr to hold MAB$causeStr",
        actionLabel = "Defend",
        actionColor = Error700,
        onAction = onDefend
    )
}

fun buildVaultFocusedNowBarAlerts(
    accountName: String,
    currentBalance: Double,
    isImmediateBreach: Boolean,
    immediateDeficit: Double,
    projection: CashflowTwinProjection,
    currencySymbol: String,
    isDiscreet: Boolean,
    onDefend: () -> Unit,
    onInspectTwin: () -> Unit
): List<NowBarAlert> = buildList {
    val focusedRadar = projection.accountRadars.firstOrNull {
        it.accountName.equals(accountName, ignoreCase = true)
    }
    buildMabNowBarAlert(
        id = "vault_mab_$accountName",
        accountName = accountName,
        isImmediateBreach = isImmediateBreach,
        immediateDeficit = immediateDeficit,
        projectedRadar = focusedRadar,
        currencySymbol = currencySymbol,
        isDiscreet = isDiscreet,
        onDefend = onDefend
    )?.let(::add)

    val floorAmt = focusedRadar?.lowestProjectedBalance ?: currentBalance
    val floorStr = if (isDiscreet) "••••" else CurrencyFormatter.formatWhole(floorAmt, currencySymbol)
    add(
        NowBarAlert(
            id = "vault_twin_$accountName",
            icon = Icons.Default.Timeline,
            iconTint = PrimaryTextOnSoft,
            iconBg = Primary50,
            title = "90d Digital Twin • ${projection.payCycleBaseline.mode.badge}",
            subtitle = "Projected 90d low for $accountName: $floorStr",
            actionLabel = "Inspect",
            actionColor = Primary600,
            onAction = onInspectTwin
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashflowDigitalTwinSheet(
    projection: CashflowTwinProjection,
    userProfile: UserProfile,
    currencySymbol: String,
    isDiscreet: Boolean,
    onDefendMab: (AccountMabRadar) -> Unit,
    onSavePayCycle: (PayCycleMode, Double) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val snapshots = projection.dailySnapshots
    var scrubbedIndex by remember(snapshots) { mutableIntStateOf(0) }
    val selectedSnapshot = snapshots.getOrNull(scrubbedIndex) ?: snapshots.firstOrNull()

    var selectedCycle by remember(userProfile.payCycleType) {
        mutableStateOf(PayCycleMode.fromRaw(userProfile.payCycleType))
    }
    var variableBaselineInput by remember(userProfile.variableIncomeBaseline) {
        mutableStateOf(
            if (userProfile.variableIncomeBaseline > 0.0) {
                userProfile.variableIncomeBaseline.toLong().toString()
            } else ""
        )
    }

    val totalMabFloor = remember(projection.accountRadars) {
        projection.accountRadars.sumOf { it.minBalance }
    }
    var showGuideInfo by remember { mutableStateOf(false) }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 28.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
        ) {
            // Sticky Header Row (stays anchored while scrolling 90-day trajectory & radar)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "90-Day Cashflow Digital Twin",
                        fontSize = 18.5.sp,
                        fontWeight = FontWeight.Black,
                        color = TextDark
                    )
                    Text(
                        text = "Predictive liquidity trajectory & early MAB radar",
                        fontSize = 11.5.sp,
                        color = TextMuted
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showGuideInfo = !showGuideInfo }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = "How 90-Day Digital Twin works",
                            tint = if (showGuideInfo) PrimaryAccent else TextMuted
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = TextMuted)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (showGuideInfo) {
                    FeatureExplainerCard(
                        title = "How 90-Day Digital Twin Works",
                        summary = "Projects your daily vault balances for the next 90 days by starting from today's balances, adding scheduled pay inflows, and deducting upcoming AutoPay bills + your 90-day trailing daily spend pace.",
                        bullets = listOf(
                            "Early MAB Radar" to "Flags the exact first date an account dips below its Minimum Average Balance floor, even if the 90-day lowest point happens later.",
                            "Why balances show negative" to "If a Commitments account relies on manual payday sweeps instead of recurring funding transfers, 3 months of unpaid AutoPay bills compound in the forecast as a heads-up to top up.",
                            "Pay Cycle Smoothing" to "Pick Bi-Weekly, Weekly, or Variable/Gig below to compute a volatility cushion so variable income still covers fixed obligations."
                        )
                    )
                }

            // Trajectory Summary & Interactive Scrubber Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.card,
                color = CardWhite,
                border = BorderStroke(0.8.dp, BorderLight)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (selectedSnapshot != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (selectedSnapshot.dayOffset == 0) "Today (${selectedSnapshot.dateLabel})"
                                    else "Day +${selectedSnapshot.dayOffset} • ${selectedSnapshot.dateLabel}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                                Text(
                                    text = if (isDiscreet) "$currencySymbol ••••••"
                                    else CurrencyFormatter.formatWhole(selectedSnapshot.totalLiquidBalance, currencySymbol),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("90d Floor", fontSize = 10.sp, color = TextMuted)
                                Text(
                                    text = if (isDiscreet) "$currencySymbol ••••"
                                    else CurrencyFormatter.formatWhole(projection.projectedMinLiquid, currencySymbol),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (projection.earliestMabWarning != null) Error700 else Success700,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        }

                        if (!selectedSnapshot.scheduledEventSummary.isNullOrBlank()) {
                            Surface(
                                shape = AppShapes.chip,
                                color = Primary50
                            ) {
                                Text(
                                    text = if (isDiscreet) "Events: ••••" else "Events: ${selectedSnapshot.scheduledEventSummary}",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PrimaryTextOnSoft,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    if (snapshots.size >= 2) {
                        val accentColor = PrimaryAccent
                        val mabColor = Error700
                        val gridColor = BorderLight
                        val chartSummary = selectedSnapshot?.let { snap ->
                            val balStr = if (isDiscreet) "hidden" else CurrencyFormatter.formatWhole(snap.totalLiquidBalance, currencySymbol)
                            "90-day cashflow chart. Selected Day ${snap.dayOffset}, ${snap.dateLabel}, balance $balStr. Tap or drag horizontally to inspect days."
                        } ?: "90-day cashflow chart"
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(138.dp)
                                .semantics { contentDescription = chartSummary }
                                .pointerInput(snapshots.size) {
                                    detectTapGestures { offset ->
                                        val ratio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        val nextIdx = (ratio * (snapshots.size - 1)).roundToInt().coerceIn(0, snapshots.lastIndex)
                                        if (nextIdx != scrubbedIndex) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            scrubbedIndex = nextIdx
                                        }
                                    }
                                }
                                .pointerInput(snapshots.size) {
                                    detectHorizontalDragGestures { change, _ ->
                                        change.consume()
                                        val ratio = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        val nextIdx = (ratio * (snapshots.size - 1)).roundToInt().coerceIn(0, snapshots.lastIndex)
                                        if (nextIdx != scrubbedIndex) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            scrubbedIndex = nextIdx
                                        }
                                    }
                                }
                        ) {
                            val vals = snapshots.map { it.totalLiquidBalance }
                            val rawMin = minOf(vals.minOrNull() ?: 0.0, totalMabFloor)
                            val rawMax = maxOf(vals.maxOrNull() ?: 1.0, totalMabFloor)
                            val span = (rawMax - rawMin).takeIf { it > 1.0 } ?: 1.0
                            val w = size.width
                            val h = size.height
                            val padV = 10.dp.toPx()
                            val usableH = (h - padV * 2f).coerceAtLeast(10f)

                            fun yFor(v: Double): Float {
                                val norm = ((v - rawMin) / span).toFloat().coerceIn(0f, 1f)
                                return h - padV - (norm * usableH)
                            }

                            // Horizontal baseline guide
                            drawLine(gridColor, Offset(0f, h - padV), Offset(w, h - padV), strokeWidth = 1f)

                            // Combined MAB Floor dashed line
                            if (totalMabFloor > 0.0) {
                                val yMab = yFor(totalMabFloor)
                                drawLine(
                                    color = mabColor.copy(alpha = 0.65f),
                                    start = Offset(0f, yMab),
                                    end = Offset(w, yMab),
                                    strokeWidth = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                                )
                            }

                            val linePath = Path()
                            val fillPath = Path()
                            snapshots.forEachIndexed { idx, snap ->
                                val x = (idx.toFloat() / snapshots.lastIndex.coerceAtLeast(1)) * w
                                val y = yFor(snap.totalLiquidBalance)
                                if (idx == 0) {
                                    linePath.moveTo(x, y)
                                    fillPath.moveTo(x, h - padV)
                                    fillPath.lineTo(x, y)
                                } else {
                                    linePath.lineTo(x, y)
                                    fillPath.lineTo(x, y)
                                }
                            }
                            fillPath.lineTo(w, h - padV)
                            fillPath.close()

                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(accentColor.copy(alpha = 0.28f), accentColor.copy(alpha = 0.02f))
                                )
                            )
                            drawPath(
                                path = linePath,
                                color = accentColor,
                                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                            )

                            val selX = (scrubbedIndex.toFloat() / snapshots.lastIndex.coerceAtLeast(1)) * w
                            val selY = yFor(snapshots[scrubbedIndex].totalLiquidBalance)
                            drawLine(
                                color = accentColor.copy(alpha = 0.35f),
                                start = Offset(selX, 0f),
                                end = Offset(selX, h),
                                strokeWidth = 1.2.dp.toPx()
                            )
                            drawCircle(color = CardWhite, radius = 5.dp.toPx(), center = Offset(selX, selY))
                            drawCircle(color = accentColor, radius = 3.2.dp.toPx(), center = Offset(selX, selY))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Today (Tap/drag chart to inspect)", fontSize = 9.5.sp, color = TextMuted)
                            Text("D+45", fontSize = 9.5.sp, color = TextMuted, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                            Text("D+${projection.horizonDays}", fontSize = 9.5.sp, color = TextMuted, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                        }
                    }
                }
            }

            // Per-Account MAB Radar List
            Text(
                text = "Account MAB Safety Radar (90d)",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = TextDark
            )

            projection.accountRadars.forEach { radar ->
                val isAtRisk = radar.firstBreachDayOffset != null && radar.shortfallToSafeMab > 0.0
                val lowDate = SimpleDateFormat("dd MMM", Locale.US).format(Date(radar.lowestBalanceDateMillis))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = AppShapes.panel,
                    color = if (isAtRisk) Error100 else CanvasLight,
                    border = BorderStroke(0.8.dp, if (isAtRisk) Error500.copy(alpha = 0.4f) else BorderLight)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${radar.accountName} (${radar.accountType})",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isAtRisk) Error700 else TextDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val lowStr = if (isDiscreet) "$currencySymbol ••••" else CurrencyFormatter.formatWhole(radar.lowestProjectedBalance, currencySymbol)
                            val mabStr = if (radar.minBalance > 0.0) {
                                if (isDiscreet) " • MAB ••••" else " • MAB ${CurrencyFormatter.formatWhole(radar.minBalance, currencySymbol)}"
                            } else " • No MAB floor"
                            val firstBreachStr = radar.firstBreachDateMillis?.let {
                                SimpleDateFormat("dd MMM", Locale.US).format(Date(it))
                            }
                            if (isAtRisk && firstBreachStr != null) {
                                val defStr = if (isDiscreet) "$currencySymbol ••••" else CurrencyFormatter.formatWhole(radar.shortfallToSafeMab, currencySymbol)
                                Text(
                                    text = "1st breach: $firstBreachStr (deficit $defStr)$mabStr",
                                    fontSize = 11.sp,
                                    color = TextDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                                Text(
                                    text = "90d low: $lowStr ($lowDate)",
                                    fontSize = 10.5.sp,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                            } else {
                                Text(
                                    text = "Lowest $lowStr ($lowDate)$mabStr",
                                    fontSize = 11.sp,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                            }
                            if (isAtRisk && !radar.triggeringEventTitle.isNullOrBlank()) {
                                Text(
                                    text = "Triggered by ${radar.triggeringEventTitle}",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Error700,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (isAtRisk) {
                            OutlinedButton(
                                onClick = { onDefendMab(radar) },
                                shape = AppShapes.pill,
                                border = BorderStroke(1.dp, Error500),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Top Up", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Error700)
                            }
                        } else {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Success500, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Variable / Gig & Pay Cycle Engine
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.card,
                color = CardWhite,
                border = BorderStroke(0.8.dp, BorderLight)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Pay Cycle & Volatility Smoothing",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PayCycleMode.entries.forEach { cycle ->
                            val isSel = selectedCycle == cycle
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(AppShapes.pill)
                                    .clickable { selectedCycle = cycle },
                                shape = AppShapes.pill,
                                color = if (isSel) Primary50 else CanvasLight,
                                border = BorderStroke(1.dp, if (isSel) PrimaryAccent else BorderLight)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = cycle.badge,
                                        fontSize = 10.5.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSel) PrimaryTextOnSoft else TextDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    if (selectedCycle != PayCycleMode.MONTHLY) {
                        OutlinedTextField(
                            value = variableBaselineInput,
                            onValueChange = { variableBaselineInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = {
                                Text(
                                    if (selectedCycle == PayCycleMode.IRREGULAR) "Conservative Monthly Baseline ($currencySymbol, 0 = Auto)"
                                    else "Per-Payout Estimate ($currencySymbol, 0 = Auto)",
                                    fontSize = 11.sp
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = AppShapes.inputField,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (projection.payCycleBaseline.recommendedVolatilityCushion > 0.0) {
                            val cushionStr = if (isDiscreet) "$currencySymbol ••••" else CurrencyFormatter.formatWhole(projection.payCycleBaseline.recommendedVolatilityCushion, currencySymbol)
                            Text(
                                text = "Recommended Income-Smoothing Buffer: $cushionStr retained in Operating",
                                fontSize = 11.sp,
                                color = PrimaryAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val baselineVal = variableBaselineInput.toDoubleOrNull() ?: 0.0
                            onSavePayCycle(selectedCycle, baselineVal)
                            Toast.makeText(context, "Pay cycle updated to ${selectedCycle.label}", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                    ) {
                        Text("Apply Pay Cycle Engine", fontWeight = FontWeight.Bold, color = contrastOnColor(Primary600), fontSize = 13.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaydayRitualBottomSheet(
    plan: PaydayAllocationPlan,
    projection: CashflowTwinProjection,
    operatingAccountName: String,
    commitmentsAccountName: String,
    fortressAccountName: String,
    currencySymbol: String,
    isDiscreet: Boolean = false,
    onExecute: (toCommitments: Double, toFortress: Double, extraSip: Double) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var includeCommitments by remember(plan) { mutableStateOf(plan.toCommitments > 0.0) }
    var commitmentsInput by remember(plan) {
        mutableStateOf(if (plan.toCommitments > 0.0) plan.toCommitments.toLong().toString() else "0")
    }

    var includeFortress by remember(plan) { mutableStateOf(plan.totalToFortress > 0.0) }
    var fortressInput by remember(plan) {
        mutableStateOf(if (plan.totalToFortress > 0.0) plan.totalToFortress.toLong().toString() else "0")
    }

    var includeExtraSip by remember { mutableStateOf(false) }
    var extraSipInput by remember { mutableStateOf("") }
    var showGuideInfo by remember { mutableStateOf(false) }

    fun copyAmtToClipboard(label: String, amtText: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, amtText))
        Toast.makeText(context, "Copied $label amount", Toast.LENGTH_SHORT).show()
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
                .imePadding()
                .padding(horizontal = 22.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "15-Second Payday Ritual",
                        fontSize = 18.5.sp,
                        fontWeight = FontWeight.Black,
                        color = TextDark
                    )
                    Text(
                        text = "Salary Detected: ${CurrencyFormatter.formatWhole(plan.salaryAmount, currencySymbol, isDiscreet = isDiscreet)} (${projection.payCycleBaseline.mode.badge})",
                        fontSize = 11.5.sp,
                        color = PrimaryAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showGuideInfo = !showGuideInfo }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = "How 15s Payday Ritual works",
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
                    title = "How 15-Second Payday Ritual Works",
                    summary = "Executes your entire Payday Waterfall in one atomic confirmation when income lands in Operating.",
                    bullets = listOf(
                        "Step 1 (Living Runway)" to "Retains daily living buffer + MAB safety in your Operating account.",
                        "Step 2 (Commitments Sweep)" to "Transfers exact pending bill/EMI shortfall to Commitments so AutoPay never bounces.",
                        "Step 3 & 4 (Fortress + SIP/Debt)" to "Routes emergency surplus to Fortress and optionally logs extra monthly wealth/debt sweeps together."
                    )
                )
            }

            // Step 1: Keep Operating Runway
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.panel,
                color = Success100,
                border = BorderStroke(0.7.dp, Success500.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Success700, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "1. Keep Living Runway in $operatingAccountName",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Success700
                        )
                        val keepAmt = CurrencyFormatter.formatWhole(plan.toOperating, currencySymbol, isDiscreet = isDiscreet)
                        Text(
                            text = "$keepAmt stays ring-fenced for lifestyle & variable burn.",
                            fontSize = 11.sp,
                            color = TextDark
                        )
                    }
                }
            }

            // Step 2: Sweep Commitments
            RitualStepTransferCard(
                stepTitle = "2. Fund $commitmentsAccountName (Bills & EMIs)",
                subtitle = "${plan.pendingBillsCount} pending bill(s) awaiting coverage",
                checked = includeCommitments,
                onCheckedChange = { includeCommitments = it },
                amountText = commitmentsInput,
                onAmountChange = { commitmentsInput = sanitizeSignedDecimalInput(it, allowNegative = false) },
                currencySymbol = currencySymbol,
                onCopy = { copyAmtToClipboard("Commitments Sweep", commitmentsInput) }
            )

            // Step 3: Route Fortress
            RitualStepTransferCard(
                stepTitle = "3. Route to $fortressAccountName (Safety Net)",
                subtitle = "Protects emergency FDs & compounds excess",
                checked = includeFortress,
                onCheckedChange = { includeFortress = it },
                amountText = fortressInput,
                onAmountChange = { fortressInput = sanitizeSignedDecimalInput(it, allowNegative = false) },
                currencySymbol = currencySymbol,
                onCopy = { copyAmtToClipboard("Fortress Sweep", fortressInput) }
            )

            // Step 4: Optional Mutual Fund / SIP Boost
            RitualStepTransferCard(
                stepTitle = "4. Optional Payday SIP / Wealth Boost",
                subtitle = "Logs an extra ASSET contribution directly from $operatingAccountName",
                checked = includeExtraSip,
                onCheckedChange = { includeExtraSip = it },
                amountText = extraSipInput,
                onAmountChange = { extraSipInput = sanitizeSignedDecimalInput(it, allowNegative = false) },
                currencySymbol = currencySymbol,
                onCopy = { copyAmtToClipboard("Payday SIP", extraSipInput) }
            )

            val commAmt = if (includeCommitments) commitmentsInput.toDoubleOrNull() ?: 0.0 else 0.0
            val fortAmt = if (includeFortress) fortressInput.toDoubleOrNull() ?: 0.0 else 0.0
            val sipAmt = if (includeExtraSip) extraSipInput.toDoubleOrNull() ?: 0.0 else 0.0
            val totalRouted = commAmt + fortAmt + sipAmt

            Button(
                enabled = totalRouted > 0.0,
                onClick = {
                    onExecute(commAmt, fortAmt, sipAmt)
                    Toast.makeText(context, "Payday Ritual transfers logged!", Toast.LENGTH_SHORT).show()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = AppShapes.pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Primary600,
                    disabledContainerColor = Neutral200,
                    disabledContentColor = TextMuted
                )
            ) {
                Text(
                    text = if (totalRouted > 0.0) {
                        if (isDiscreet) "Execute Ritual ($currencySymbol ••••)"
                        else "Execute Ritual (${CurrencyFormatter.formatWhole(totalRouted, currencySymbol)})"
                    } else "Select Transfers Above",
                    fontWeight = FontWeight.Bold,
                    color = if (totalRouted > 0.0) contrastOnColor(Primary600) else TextMuted
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun RitualStepTransferCard(
    stepTitle: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    amountText: String,
    onAmountChange: (String) -> Unit,
    currencySymbol: String,
    onCopy: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = AppShapes.panel,
        color = CardWhite,
        border = BorderStroke(0.9.dp, if (checked) PrimaryAccent.copy(alpha = 0.5f) else BorderLight)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = checked, onCheckedChange = onCheckedChange)
                Column(modifier = Modifier.weight(1f)) {
                    Text(stepTitle, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = TextDark)
                    Text(subtitle, fontSize = 10.5.sp, color = TextMuted)
                }
                IconButton(onClick = onCopy, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = PrimaryAccent, modifier = Modifier.size(16.dp))
                }
            }
            if (checked) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = onAmountChange,
                    label = { Text("Transfer Amount ($currencySymbol)", fontSize = 11.sp) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = AppShapes.inputField,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun FeatureExplainerCard(
    title: String,
    summary: String,
    bullets: List<Pair<String, String>>
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = AppShapes.card,
        color = if (AppThemeState.isPitchBlack) CanvasLight else Primary50,
        border = BorderStroke(0.9.dp, PrimaryAccent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = PrimaryAccent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryTextOnSoft
                )
            }
            Text(
                text = summary,
                fontSize = 11.5.sp,
                color = TextDark,
                lineHeight = 16.sp
            )
            bullets.forEach { (head, body) ->
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = "• $head",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    Text(
                        text = body,
                        fontSize = 10.5.sp,
                        color = TextMuted,
                        lineHeight = 14.5.sp,
                        modifier = Modifier.padding(start = 10.dp)
                    )
                }
            }
        }
    }
}
