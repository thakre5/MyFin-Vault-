package com.example.myfin.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.ui.components.AnimatedSegmentedBar
import com.example.myfin.ui.components.AppMotion
import com.example.myfin.ui.components.SharedCalculatorState
import com.example.myfin.ui.components.evaluateMathExpression
import com.example.myfin.ui.components.formatCleanNumber
import com.example.myfin.ui.components.formatRawNumberString
import com.example.myfin.ui.theme.*
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun CalculatorScreen(
    currencySymbol: String = "₹",
    onOpenDrawer: () -> Unit,
    onNavigateBack: () -> Unit = {}
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Calculator, 1 = SIP & EMI
    val isDark = AppThemeState.isPitchBlack

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasLight)
    ) {
        // 1. THEME-ADAPTIVE TOP BAR + SEGMENTED SWITCHER
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = "Menu",
                        tint = TextDark,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Segmented Mode Switcher Pill with Sliding Indicator
                AnimatedSegmentedBar(
                    items = listOf(0, 1),
                    selectedItem = selectedTab,
                    onSelect = { selectedTab = it },
                    labelProvider = { idx -> if (idx == 0) "Calculator" else "SIP & EMI" },
                    activeColorProvider = { contrastOnColor(Primary600) },
                    selectedTextColorProvider = { contrastOnColor(Primary600) },
                    containerColor = if (isDark) SheetSurface else Primary50,
                    indicatorColor = Primary600,
                    containerBorder = BorderStroke(0.8.dp, BorderLight),
                    containerShape = RoundedCornerShape(20.dp),
                    indicatorShape = AppShapes.card,
                    containerPadding = 3.dp,
                    itemVerticalPadding = 6.dp,
                    fontSize = 12.sp,
                    modifier = Modifier.width(210.dp)
                )

                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (isDark) SheetSurface else Neutral100)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Back",
                        tint = TextDark,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        // 2. TAB BODY WITH DIRECTIONAL TRANSITION
        AnimatedContent(
            targetState = selectedTab,
            label = "calculatorModeTransition",
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            transitionSpec = {
                AppMotion.directionalSlide(
                    isForward = targetState >= initialState,
                    slideFraction = 0.16f,
                    durationMillis = 300
                )
            }
        ) { tab ->
            if (tab == 0) {
                StandardTapeCalculatorTab(currencySymbol = currencySymbol)
            } else {
                SipAndEmiEstimatorTab(currencySymbol = currencySymbol)
            }
            if (showClearHistoryConfirm) {
                AlertDialog(
                    onDismissRequest = { showClearHistoryConfirm = false },
                    containerColor = PopupSurface,
                    tonalElevation = 0.dp,
                    title = { Text("Clear Calculator History?", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextDark) },
                    text = {
                        Text(
                            "This will clear all ${tapeHistory.size} saved entries from your calculation tape.",
                            fontSize = 13.sp,
                            color = TextMuted
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                tapeHistory.clear()
                                showClearHistoryConfirm = false
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Error500,
                                contentColor = contrastOnColor(Error500)
                            ),
                            shape = AppShapes.pill
                        ) {
                            Text("Clear History", fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showClearHistoryConfirm = false }) {
                            Text("Cancel", color = TextDark)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun StandardTapeCalculatorTab(currencySymbol: String) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val isDark = AppThemeState.isPitchBlack

    val expression = SharedCalculatorState.expression
    val tapeHistory = SharedCalculatorState.tapeHistory
    var showHistoryTape by rememberSaveable { mutableStateOf(false) }
    var showClearHistoryConfirm by remember { mutableStateOf(false) }

    val liveResult = remember(expression) {
        if (expression.isBlank()) null else evaluateMathExpression(expression)
    }

    val formattedResult = remember(liveResult) {
        if (liveResult == null || liveResult.isNaN() || liveResult.isInfinite()) {
            "0"
        } else {
            formatCleanNumber(abs(liveResult))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. EXPRESSIVE ROUNDED TOP DISPLAY PANEL (Image 1 Style)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.36f),
            shape = RoundedCornerShape(30.dp),
            color = if (isDark) CardWhite else Primary50,
            border = BorderStroke(0.8.dp, if (isDark) BorderLight else Primary200.copy(alpha = 0.7f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Display Utility Strip (History Tape Toggle + Copy Pill)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = AppShapes.pill,
                        color = if (showHistoryTape) Primary600 else CardWhite.copy(alpha = if (isDark) 0.85f else 0.75f),
                        border = BorderStroke(0.6.dp, BorderLight),
                        modifier = Modifier
                            .heightIn(min = 32.dp)
                            .clip(AppShapes.pill)
                            .clickable(role = Role.Button) { showHistoryTape = !showHistoryTape }
                    ) {
                        val activeHistoryInk = contrastOnColor(Primary600)
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = "History Tape",
                                tint = if (showHistoryTape) activeHistoryInk else TextMuted,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (tapeHistory.isEmpty()) "History" else "History (${tapeHistory.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (showHistoryTape) activeHistoryInk else TextDark
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (showHistoryTape && tapeHistory.isNotEmpty()) {
                            Surface(
                                shape = AppShapes.pill,
                                color = Error100,
                                modifier = Modifier
                                    .heightIn(min = 32.dp)
                                    .clip(AppShapes.pill)
                                    .clickable(role = Role.Button) { showClearHistoryConfirm = true }
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Clear",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Error700
                                    )
                                }
                            }
                        }
                        val isValidLive = liveResult != null && !liveResult.isNaN() && !liveResult.isInfinite()
                        Surface(
                            shape = AppShapes.pill,
                            color = CardWhite.copy(alpha = if (isDark) 0.85f else 0.75f),
                            border = BorderStroke(0.6.dp, BorderLight),
                            modifier = Modifier
                                .heightIn(min = 32.dp)
                                .clip(AppShapes.pill)
                                .clickable(role = Role.Button) {
                                    if (!isValidLive) {
                                        Toast.makeText(context, "Nothing valid to copy", Toast.LENGTH_SHORT).show()
                                        return@clickable
                                    }
                                    val resultVal = liveResult ?: return@clickable
                                    val rawCopy = formatRawNumberString(resultVal)
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Calc Result", rawCopy))
                                    val showMinus = resultVal <= -0.005
                                    Toast.makeText(
                                        context,
                                        "Copied ${if (showMinus) "-" else ""}$currencySymbol$formattedResult",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy",
                                    tint = if (isValidLive) PrimaryTextOnSoft else TextMuted.copy(alpha = 0.5f),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Copy",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isValidLive) PrimaryTextOnSoft else TextMuted.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }

                // Expandable History Tape inside Display Card
                AnimatedVisibility(
                    visible = showHistoryTape,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    if (tapeHistory.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Text(
                                text = "Tap '=' to save calculations here",
                                fontSize = 11.5.sp,
                                color = TextMuted
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 110.dp)
                                .padding(vertical = 6.dp),
                            reverseLayout = true,
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            items(tapeHistory) { item ->
                                Surface(
                                    shape = AppShapes.chip,
                                    color = if (isDark) SheetSurface else Color.White.copy(alpha = 0.75f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(AppShapes.chip)
                                        .clickable { SharedCalculatorState.reuseTapeEntry(item) }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = item.expression,
                                            fontSize = 12.sp,
                                            color = TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "= ${if (item.rawResult <= -0.005) "-" else ""}$currencySymbol${item.resultFormatted}",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryTextOnSoft
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Main Right-Aligned Equation & Live Preview with Cursor Accent Bar
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.End
                ) {
                    val exprFontSize = when {
                        expression.length <= 10 -> 40.sp
                        expression.length <= 18 -> 30.sp
                        else -> 22.sp
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = expression.ifBlank { "0" },
                            fontSize = exprFontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = if (expression.isBlank()) TextMuted else TextDark,
                            textAlign = TextAlign.End,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .height(34.dp)
                                .clip(CircleShape)
                                .background(Success700)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    val previewText = if (expression.isBlank()) {
                        ""
                    } else if (liveResult == null || liveResult.isNaN() || liveResult.isInfinite()) {
                        "Invalid"
                    } else {
                        "= ${if (liveResult <= -0.005) "-" else ""}$currencySymbol$formattedResult"
                    }
                    if (previewText.isNotEmpty()) {
                        Text(
                            text = previewText,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (previewText == "Invalid") Error500 else TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 2. 4x5 CIRCULAR TACTILE KEYPAD (Image 1 Layout)
        val keypadRows = listOf(
            listOf("AC", "⌫", "%", "÷"),
            listOf("7", "8", "9", "×"),
            listOf("4", "5", "6", "-"),
            listOf("1", "2", "3", "+"),
            listOf("0", ".", "+/-", "=")
        )

        val numberCircleBg = if (isDark) SheetSurface else CardWhite
        val accentCircleBg = if (isDark) PopupSurface else Primary100
        val accentCircleFg = if (isDark) Primary300 else Primary700
        val equalsCircleBg = if (isDark) Primary600 else Primary200
        val equalsCircleFg = contrastOnColor(equalsCircleBg)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.64f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            keypadRows.forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEach { key ->
                        val isEquals = key == "="
                        val isAc = key == "AC"
                        val isSoftAccent = key in setOf("⌫", "%", "÷", "×", "-", "+")

                        val keyBg = when {
                            isAc -> Success100
                            isEquals -> equalsCircleBg
                            isSoftAccent -> accentCircleBg
                            else -> numberCircleBg
                        }
                        val keyContentColor = when {
                            isAc -> Success700
                            isEquals -> equalsCircleFg
                            isSoftAccent -> accentCircleFg
                            else -> TextDark
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .shadow(if (isDark) 0.dp else if (isEquals) 3.dp else 1.dp, CircleShape)
                                    .clip(CircleShape)
                                    .clickable {
                                        when (key) {
                                            "AC" -> {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                SharedCalculatorState.clear()
                                            }
                                            "⌫" -> {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                SharedCalculatorState.backspace()
                                            }
                                            "+/-" -> {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                SharedCalculatorState.toggleSign()
                                            }
                                            "=" -> {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                SharedCalculatorState.evaluateAndCommitToTape()
                                            }
                                            else -> {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                SharedCalculatorState.appendToken(key)
                                            }
                                        }
                                    },
                                shape = CircleShape,
                                color = keyBg,
                                border = BorderStroke(
                                    0.7.dp,
                                    if (isDark) BorderLight else Color.Black.copy(alpha = 0.04f)
                                )
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (key == "⌫") {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Backspace,
                                            contentDescription = "Backspace",
                                            tint = keyContentColor,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    } else {
                                        Text(
                                            text = key,
                                            fontSize = when {
                                                key == "AC" -> 20.sp
                                                key == "+/-" -> 19.sp
                                                isSoftAccent || isEquals -> 26.sp
                                                else -> 24.sp
                                            },
                                            fontWeight = if (isSoftAccent || isAc || isEquals) FontWeight.Bold else FontWeight.SemiBold,
                                            color = keyContentColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (showClearHistoryConfirm) {
                AlertDialog(
                    onDismissRequest = { showClearHistoryConfirm = false },
                    containerColor = PopupSurface,
                    tonalElevation = 0.dp,
                    title = { Text("Clear Calculator History?", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextDark) },
                    text = {
                        Text(
                            "This will clear all ${tapeHistory.size} saved entries from your calculation tape.",
                            fontSize = 13.sp,
                            color = TextMuted
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                tapeHistory.clear()
                                showClearHistoryConfirm = false
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Error500,
                                contentColor = contrastOnColor(Error500)
                            ),
                            shape = AppShapes.pill
                        ) {
                            Text("Clear History", fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showClearHistoryConfirm = false }) {
                            Text("Cancel", color = TextDark)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun SipAndEmiEstimatorTab(currencySymbol: String) {
    var isSipMode by rememberSaveable { mutableStateOf(true) }

    // SIP States
    var monthlySip by rememberSaveable { mutableFloatStateOf(10000f) }
    var sipReturnRate by rememberSaveable { mutableFloatStateOf(12f) }
    var sipYears by rememberSaveable { mutableFloatStateOf(10f) }

    // EMI States
    var loanPrincipal by rememberSaveable { mutableFloatStateOf(500000f) }
    var loanInterestRate by rememberSaveable { mutableFloatStateOf(9.5f) }
    var loanTenureYears by rememberSaveable { mutableFloatStateOf(5f) }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 6.dp),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        color = CanvasLight
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Mode Switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppShapes.panel)
                    .background(Neutral100)
                    .padding(4.dp)
            ) {
                listOf(
                    true to "SIP Wealth Compounder",
                    false to "Loan EMI Calculator"
                ).forEach { (sipMode, label) ->
                    val selected = isSipMode == sipMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(AppShapes.pill)
                            .background(if (selected) CardWhite else Color.Transparent)
                            .clickable { isSipMode = sipMode }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) PrimaryAccent else TextMuted
                        )
                    }
                }
            }

            if (isSipMode) {
                val months = (sipYears.toInt() * 12).coerceAtLeast(1)
                val monthlyRate = (sipReturnRate / 12.0) / 100.0
                val totalInvested = monthlySip.toDouble() * months
                val maturityValue = if (monthlyRate == 0.0) {
                    totalInvested
                } else {
                    monthlySip * (((1 + monthlyRate).pow(months.toDouble()) - 1) / monthlyRate) * (1 + monthlyRate)
                }
                val wealthGained = (maturityValue - totalInvested).coerceAtLeast(0.0)
                val investedRatio = if (maturityValue > 0) (totalInvested / maturityValue).toFloat().coerceIn(0.05f, 0.95f) else 0.5f

                // Hero Card (Royal Cobalt Blue Gradient)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(if (AppThemeState.isPitchBlack) 0.dp else 5.dp, RoundedCornerShape(24.dp)),
                    shape = RoundedCornerShape(24.dp),
                    color = Primary800
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    listOf(Primary700, Primary900)
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "PROJECTED MATURITY VALUE",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = Primary200,
                                letterSpacing = 0.8.sp
                            )
                            Surface(
                                shape = AppShapes.pill,
                                color = Color.White.copy(alpha = 0.15f)
                            ) {
                                val multiplier = if (totalInvested > 0) maturityValue / totalInvested else 1.0
                                Text(
                                    text = "${String.format(Locale.US, "%.1fx", multiplier)} Return",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFA7F3D0),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "$currencySymbol${String.format(Locale.US, "%,.0f", maturityValue)}",
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            letterSpacing = (-0.8).sp
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(investedRatio)
                                    .fillMaxHeight()
                                    .background(Primary300)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f - investedRatio)
                                    .fillMaxHeight()
                                    .background(Success500)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EstimatorMetricBox(
                                label = "Principal Invested",
                                value = "$currencySymbol${String.format(Locale.US, "%,.0f", totalInvested)}",
                                tint = Primary200,
                                modifier = Modifier.weight(1f)
                            )
                            EstimatorMetricBox(
                                label = "Est. Wealth Gained",
                                value = "+$currencySymbol${String.format(Locale.US, "%,.0f", wealthGained)}",
                                tint = Success100,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Controls Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = CardWhite,
                    border = BorderStroke(0.8.dp, BorderLight)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        SliderControlRow(
                            title = "Monthly SIP Deposit",
                            valueDisplay = "$currencySymbol${String.format(Locale.US, "%,.0f", monthlySip)}",
                            value = monthlySip,
                            valueRange = 500f..150000f,
                            onValueChange = { monthlySip = (it / 500f).roundToInt() * 500f }
                        )
                        SliderControlRow(
                            title = "Expected Return Rate (p.a.)",
                            valueDisplay = "${String.format(Locale.US, "%.1f", sipReturnRate)}%",
                            value = sipReturnRate,
                            valueRange = 4f..25f,
                            onValueChange = { sipReturnRate = (it * 2f).roundToInt() / 2f }
                        )
                        SliderControlRow(
                            title = "Investment Duration",
                            valueDisplay = "${sipYears.roundToInt()} Years",
                            value = sipYears,
                            valueRange = 1f..35f,
                            onValueChange = { sipYears = it.roundToInt().toFloat() }
                        )
                    }
                }
            } else {
                val months = (loanTenureYears.roundToInt() * 12).coerceAtLeast(1)
                val monthlyRate = (loanInterestRate / 12.0) / 100.0
                val emi = if (monthlyRate == 0.0) {
                    loanPrincipal.toDouble() / months
                } else {
                    (loanPrincipal * monthlyRate * (1 + monthlyRate).pow(months.toDouble())) /
                            ((1 + monthlyRate).pow(months.toDouble()) - 1)
                }
                val totalPayable = emi * months
                val totalInterest = (totalPayable - loanPrincipal).coerceAtLeast(0.0)
                val principalRatio = if (totalPayable > 0) (loanPrincipal / totalPayable).toFloat().coerceIn(0.05f, 0.95f) else 0.5f

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(if (AppThemeState.isPitchBlack) 0.dp else 5.dp, RoundedCornerShape(24.dp)),
                    shape = RoundedCornerShape(24.dp),
                    color = Neutral900,
                    border = if (AppThemeState.isPitchBlack) BorderStroke(0.8.dp, BorderLight) else null
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                    ) {
                        Text(
                            text = "MONTHLY LOAN EMI",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = Neutral400,
                            letterSpacing = 0.8.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "$currencySymbol${String.format(Locale.US, "%,.0f", emi)} / mo",
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            letterSpacing = (-0.8).sp
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(principalRatio)
                                    .fillMaxHeight()
                                    .background(Primary400)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f - principalRatio)
                                    .fillMaxHeight()
                                    .background(Error500)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EstimatorMetricBox(
                                label = "Total Interest",
                                value = "$currencySymbol${String.format(Locale.US, "%,.0f", totalInterest)}",
                                tint = Error100,
                                modifier = Modifier.weight(1f)
                            )
                            EstimatorMetricBox(
                                label = "Total Payable",
                                value = "$currencySymbol${String.format(Locale.US, "%,.0f", totalPayable)}",
                                tint = Primary200,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = CardWhite,
                    border = BorderStroke(0.8.dp, BorderLight)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        SliderControlRow(
                            title = "Loan Principal Amount",
                            valueDisplay = "$currencySymbol${String.format(Locale.US, "%,.0f", loanPrincipal)}",
                            value = loanPrincipal,
                            valueRange = 25000f..5000000f,
                            onValueChange = { loanPrincipal = (it / 25000f).roundToInt() * 25000f }
                        )
                        SliderControlRow(
                            title = "Annual Interest Rate",
                            valueDisplay = "${String.format(Locale.US, "%.1f", loanInterestRate)}%",
                            value = loanInterestRate,
                            valueRange = 5f..24f,
                            onValueChange = { loanInterestRate = (it * 2f).roundToInt() / 2f }
                        )
                        SliderControlRow(
                            title = "Loan Tenure",
                            valueDisplay = "${loanTenureYears.roundToInt()} Years (${loanTenureYears.roundToInt() * 12} mos)",
                            value = loanTenureYears,
                            valueRange = 1f..30f,
                            onValueChange = { loanTenureYears = it.roundToInt().toFloat() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EstimatorMetricBox(
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = AppShapes.panel,
        color = Color.White.copy(alpha = 0.09f),
        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.14f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(text = label, fontSize = 10.sp, color = Color.White.copy(alpha = 0.7f))
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = tint)
            if (showClearHistoryConfirm) {
                AlertDialog(
                    onDismissRequest = { showClearHistoryConfirm = false },
                    containerColor = PopupSurface,
                    tonalElevation = 0.dp,
                    title = { Text("Clear Calculator History?", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextDark) },
                    text = {
                        Text(
                            "This will clear all ${tapeHistory.size} saved entries from your calculation tape.",
                            fontSize = 13.sp,
                            color = TextMuted
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                tapeHistory.clear()
                                showClearHistoryConfirm = false
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Error500,
                                contentColor = contrastOnColor(Error500)
                            ),
                            shape = AppShapes.pill
                        ) {
                            Text("Clear History", fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showClearHistoryConfirm = false }) {
                            Text("Cancel", color = TextDark)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun SliderControlRow(
    title: String,
    valueDisplay: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = title, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = TextDark)
            Surface(
                shape = AppShapes.chip,
                color = Primary50
            ) {
                Text(
                    text = valueDisplay,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Black,
                    color = PrimaryTextOnSoft,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = Primary600,
                activeTrackColor = Primary600
            )
        )
    }
}
