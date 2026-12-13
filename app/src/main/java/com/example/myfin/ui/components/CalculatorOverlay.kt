package com.example.myfin.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.ui.theme.*
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class CalcTapeEntry(
    val expression: String,
    val resultFormatted: String,
    val rawResult: Double
)

/**
 * Shared calculator engine state persisted in-memory across Floating Quick Calculator
 * and the full CalculatorScreen.
 */
object SharedCalculatorState {
    var expression by mutableStateOf("")
    val tapeHistory = mutableStateListOf<CalcTapeEntry>()
    var isFloatingOpen by mutableStateOf(false)

    private val binaryOps = setOf('+', '-', '×', '÷')

    fun appendToken(token: String) {
        if (token.length == 1 && token[0] in binaryOps) {
            if (expression.isEmpty()) {
                if (token == "-") expression = "-"
                return
            }
            val lastChar = expression.last()
            if (lastChar in binaryOps) {
                expression = expression.dropLast(1) + token
                return
            }
        } else if (token == "%") {
            if (expression.isEmpty() || expression.last() in binaryOps || expression.last() == '%') return
        } else if (token == ".") {
            if (expression.endsWith("%") || expression.endsWith(")")) return
            val lastNumberSegment = expression.split('+', '-', '×', '÷', '(', ')').lastOrNull() ?: ""
            if (lastNumberSegment.contains('.')) return
            if (lastNumberSegment.isEmpty()) {
                expression += "0."
                return
            }
        }
        expression += token
    }

    fun backspace() {
        if (expression.endsWith(")")) {
            // If trailing negative wrapper (-123), unwrap cleanly or drop last char
            val idx = expression.lastIndexOf("(-")
            if (idx != -1) {
                val inner = expression.substring(idx + 2, expression.length - 1)
                if (inner.all { it.isDigit() || it == '.' }) {
                    expression = if (inner.length <= 1) expression.substring(0, idx)
                    else expression.substring(0, idx) + "(-${inner.dropLast(1)})"
                    return
                }
            }
        }
        if (expression.isNotEmpty()) {
            expression = expression.dropLast(1)
        }
    }

    fun clear() {
        expression = ""
    }

    fun toggleSign() {
        if (expression.isBlank()) {
            expression = "-"
            return
        }
        if (expression.endsWith(")")) {
            val idx = expression.lastIndexOf("(-")
            if (idx != -1) {
                val inner = expression.substring(idx + 2, expression.length - 1)
                if (inner.all { it.isDigit() || it == '.' }) {
                    expression = expression.substring(0, idx) + inner
                    return
                }
            }
        }
        val lastOpIdx = expression.indexOfLast { it in binaryOps }
        if (lastOpIdx == -1) {
            expression = if (expression.startsWith("-")) expression.drop(1) else "-$expression"
        } else if (lastOpIdx == 0 && expression.startsWith("-")) {
            expression = expression.drop(1)
        } else if (lastOpIdx < expression.length - 1) {
            val prefix = expression.substring(0, lastOpIdx + 1)
            val tail = expression.substring(lastOpIdx + 1)
            expression = "$prefix(-$tail)"
        }
    }

    fun evaluateAndCommitToTape(): Double? {
        val result = evaluateMathExpression(expression) ?: return null
        if (result.isNaN() || result.isInfinite()) return null
        if (expression.isNotBlank()) {
            tapeHistory.add(
                0,
                CalcTapeEntry(
                    expression = expression,
                    resultFormatted = formatCleanNumber(abs(result)),
                    rawResult = result
                )
            )
            expression = formatRawNumberString(result)
        }
        return result
    }

    fun reuseTapeEntry(item: CalcTapeEntry) {
        val cleanVal = formatRawNumberString(item.rawResult)
        if (expression.isEmpty() || expression.last() in binaryOps) {
            expression += cleanVal
        } else {
            val lastOpIdx = expression.indexOfLast { it in binaryOps }
            expression = if (lastOpIdx == -1) cleanVal else expression.substring(0, lastOpIdx + 1) + cleanVal
        }
    }
}

fun formatCleanNumber(value: Double): String {
    return if (value % 1.0 == 0.0) {
        String.format(Locale.US, "%,d", value.toLong())
    } else {
        String.format(Locale.US, "%,.2f", value)
    }
}

fun formatRawNumberString(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
}

fun evaluateMathExpression(expr: String): Double? {
    val sanitized = expr
        .replace("×", "*")
        .replace("÷", "/")
        .replace(",", "")
        .trim()

    if (sanitized.isEmpty()) return null

    return try {
        object {
            var pos = -1
            var ch = 0

            fun nextChar() {
                ch = if (++pos < sanitized.length) sanitized[pos].code else -1
            }

            fun eat(charToEat: Int): Boolean {
                while (ch == ' '.code) nextChar()
                if (ch == charToEat) {
                    nextChar()
                    return true
                }
                return false
            }

            fun parse(): Double {
                nextChar()
                val res = parseExpression()
                if (pos < sanitized.length) return Double.NaN
                return res.first
            }

            // Returns Pair(value, isBarePercent) where isBarePercent = true iff the sub-expression was a standalone % factor
            fun parseExpression(): Pair<Double, Boolean> {
                var (x, xIsPercent) = parseTerm()
                var hadAdditiveOp = false
                while (true) {
                    when {
                        eat('+'.code) -> {
                            hadAdditiveOp = true
                            val (termVal, termIsPct) = parseTerm()
                            x += if (termIsPct) x * termVal else termVal
                        }
                        eat('-'.code) -> {
                            hadAdditiveOp = true
                            val (termVal, termIsPct) = parseTerm()
                            x -= if (termIsPct) x * termVal else termVal
                        }
                        else -> return x to (if (hadAdditiveOp) false else xIsPercent)
                    }
                }
            }

            fun parseTerm(): Pair<Double, Boolean> {
                var (x, xIsPercent) = parseFactor()
                var hadMultOp = false
                while (true) {
                    when {
                        eat('*'.code) -> {
                            hadMultOp = true
                            val (factorVal, _) = parseFactor()
                            x *= factorVal
                        }
                        eat('/'.code) -> {
                            hadMultOp = true
                            val (divisor, _) = parseFactor()
                            x = if (divisor == 0.0) Double.NaN else x / divisor
                        }
                        else -> return x to (if (hadMultOp) false else xIsPercent)
                    }
                }
            }

            fun parseFactor(): Pair<Double, Boolean> {
                if (eat('+'.code)) return parseFactor()
                if (eat('-'.code)) {
                    val (inner, isPct) = parseFactor()
                    return (-inner) to isPct
                }

                var x: Double
                var isPct = false
                val startPos = pos
                if (eat('('.code)) {
                    val (innerVal, innerIsPct) = parseExpression()
                    x = innerVal
                    isPct = innerIsPct
                    if (!eat(')'.code)) return Double.NaN to false
                } else if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                    while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                    x = sanitized.substring(startPos, pos).toDouble()
                } else {
                    return Double.NaN to false
                }

                if (eat('%'.code)) {
                    x /= 100.0
                    isPct = true
                }
                return x to isPct
            }
        }.parse()
    } catch (_: Exception) {
        null
    }
}

/**
 * Draggable Android-style floating bubble that snaps to the nearest horizontal edge.
 * Automatically hides whenever any bottom sheet, drawer, or calculator screen/overlay is open.
 */
@Composable
fun FloatingCalculatorBubble(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.75f),
        exit = fadeOut() + scaleOut(targetScale = 0.75f),
        modifier = modifier
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val statusTopPx = WindowInsets.statusBars.getTop(density).toFloat()
            val navBottomPx = maxOf(
                WindowInsets.navigationBars.getBottom(density),
                WindowInsets.ime.getBottom(density)
            ).toFloat()
            val bubbleSizePx = with(density) { 48.dp.toPx() }
            val edgeMarginPx = with(density) { 10.dp.toPx() }
            val maxWidthPx = with(density) { maxWidth.toPx() }
            val maxHeightPx = with(density) { maxHeight.toPx() }
            val topBoundPx = statusTopPx + with(density) { 64.dp.toPx() }
            val bottomBoundPx = (maxHeightPx - navBottomPx - with(density) { 96.dp.toPx() } - bubbleSizePx)
                .coerceAtLeast(topBoundPx)

            var offsetX by remember(maxWidthPx) {
                mutableFloatStateOf((maxWidthPx - bubbleSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx))
            }
            var offsetY by remember(maxHeightPx) {
                mutableFloatStateOf((maxHeightPx * 0.56f).coerceIn(topBoundPx, bottomBoundPx))
            }

            LaunchedEffect(topBoundPx, bottomBoundPx) {
                offsetY = offsetY.coerceIn(topBoundPx, bottomBoundPx)
            }

            Surface(
                modifier = Modifier
                    .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                    .size(48.dp)
                    .shadow(if (AppThemeState.isPitchBlack) 0.dp else 8.dp, CircleShape)
                    .pointerInput(maxWidthPx, maxHeightPx, topBoundPx, bottomBoundPx) {
                        detectDragGestures(
                            onDragEnd = {
                                val mid = (maxWidthPx - bubbleSizePx) / 2f
                                offsetX = if (offsetX <= mid) {
                                    edgeMarginPx
                                } else {
                                    (maxWidthPx - bubbleSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                offsetX = (offsetX + dragAmount.x).coerceIn(
                                    edgeMarginPx,
                                    (maxWidthPx - bubbleSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
                                )
                                offsetY = (offsetY + dragAmount.y).coerceIn(topBoundPx, bottomBoundPx)
                            }
                        )
                    }
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Open quick calculator"
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    },
                shape = CircleShape,
                color = Primary600,
                border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.45f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Primary600, Primary800)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Calculate,
                        contentDescription = "Quick Calculator",
                        tint = contrastOnColor(Primary600),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

/**
 * Gboard-style floating calculator overlay anchored to the bottom of the screen.
 * Dims the underlying screen, shows an auto-sizing floating calculation display pill
 * directly above a compact calculator keyboard with a circular checkmark completion button.
 */
@Composable
fun FloatingCalculatorOverlay(
    visible: Boolean,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onOpenFullCalculator: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val isDark = AppThemeState.isPitchBlack

    BackHandler(enabled = visible) {
        onDismiss()
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        val expression = SharedCalculatorState.expression
        val liveResult = remember(expression) {
            if (expression.isBlank()) null else evaluateMathExpression(expression)
        }
        val hasValidResult = liveResult != null && !liveResult.isNaN() && !liveResult.isInfinite()
        val formattedResult = remember(liveResult) {
            if (liveResult == null || liveResult.isNaN() || liveResult.isInfinite()) "0"
            else "${if (liveResult < 0) "-" else ""}$currencySymbol${formatCleanNumber(abs(liveResult))}"
        }

        fun copyCurrentResult(closeAfter: Boolean) {
            val evaluated = if (closeAfter && hasValidResult) {
                SharedCalculatorState.evaluateAndCommitToTape() ?: liveResult
            } else {
                liveResult
            }
            val rawCopy = if (evaluated != null && !evaluated.isNaN() && !evaluated.isInfinite()) {
                formatRawNumberString(evaluated)
            } else "0"
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Calc Result", rawCopy))
            val toastText = if (evaluated != null && !evaluated.isNaN() && !evaluated.isInfinite()) {
                "Copied ${if (evaluated < 0) "-" else ""}$currencySymbol${formatCleanNumber(abs(evaluated))}"
            } else {
                "Copied 0"
            }
            Toast.makeText(context, toastText, Toast.LENGTH_SHORT).show()
            if (closeAfter) onDismiss()
        }

        Box(modifier = Modifier.fillMaxSize()) {
            // Accessible backdrop scrim below foreground calculator UI
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ModalScrimColor)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Dismiss calculator"
                    }
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Dismiss calculator",
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // 1. Floating Auto-Sizing Calculation Pill (replaces search bar above keyboard)
                    val displayFontSize = when {
                        expression.length <= 16 -> 20.sp
                        expression.length <= 28 -> 17.sp
                        else -> 14.5.sp
                    }
                    val pillBg = if (isDark) PopupSurface else Primary100
                    val pillBorder = if (isDark) PrimaryAccent.copy(alpha = 0.45f) else Primary500.copy(alpha = 0.30f)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier
                                .widthIn(min = 216.dp)
                                .animateContentSize()
                                .shadow(if (isDark) 0.dp else 10.dp, RoundedCornerShape(28.dp)),
                            shape = RoundedCornerShape(28.dp),
                            color = pillBg,
                            border = BorderStroke(1.dp, pillBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Calculate,
                                    contentDescription = null,
                                    tint = if (isDark) Primary300 else Primary700,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = expression.ifBlank { "0" },
                                    fontSize = displayFontSize,
                                    fontWeight = FontWeight.Bold,
                                    color = if (expression.isBlank()) TextMuted else TextDark,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 23.sp,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (expression.isNotBlank() && hasValidResult) {
                                    Surface(
                                        shape = AppShapes.pill,
                                        color = if (isDark) Primary500.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.85f)
                                    ) {
                                        Text(
                                            text = "= $formattedResult",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isDark) Primary300 else Primary700,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. Gboard-Style Bottom Calculator Keyboard Dock
                    val dockBg = if (isDark) SheetSurface else CanvasLight
                    val numberKeyBg = CardWhite
                    val opKeyBg = Primary50
                    val opKeyColor = PrimaryTextOnSoft
                    val utilKeyBg = if (isDark) PopupSurface else Neutral100

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        color = dockBg,
                        shadowElevation = if (isDark) 0.dp else 18.dp,
                        border = BorderStroke(0.8.dp, ModalRimBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            // Top Keyboard Utility Toolbar
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ToolbarChip(
                                        icon = Icons.Default.ContentCopy,
                                        label = "Copy",
                                        onClick = { copyCurrentResult(closeAfter = false) }
                                    )
                                    ToolbarChip(
                                        icon = null,
                                        label = "+/-",
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            SharedCalculatorState.toggleSign()
                                        }
                                    )
                                    SharedCalculatorState.tapeHistory.firstOrNull()?.let { latest ->
                                        ToolbarChip(
                                            icon = null,
                                            label = "Ans: $currencySymbol${latest.resultFormatted}",
                                            onClick = { SharedCalculatorState.reuseTapeEntry(latest) }
                                        )
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ToolbarChip(
                                        icon = Icons.Default.OpenInFull,
                                        label = "Full",
                                        onClick = {
                                            onDismiss()
                                            onOpenFullCalculator()
                                        }
                                    )
                                    IconButton(
                                        onClick = onDismiss,
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Surface(
                                            modifier = Modifier.size(28.dp),
                                            shape = CircleShape,
                                            color = utilKeyBg
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.Default.Close, contentDescription = "Close calculator", tint = TextMuted, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = BorderLight.copy(alpha = 0.6f), thickness = 0.6.dp)

                            val rows = listOf(
                                listOf("7", "8", "9", "÷", "⌫"),
                                listOf("4", "5", "6", "×", "%"),
                                listOf("1", "2", "3", "-", "="),
                                listOf("AC", "0", ".", "+", "✓")
                            )

                            rows.forEach { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    row.forEach { key ->
                                        val isDone = key == "✓"
                                        val isEquals = key == "="
                                        val isAc = key == "AC"
                                        val isOp = key in setOf("÷", "×", "-", "+", "%")
                                        val isUtil = key == "⌫"

                                        val keyBg = when {
                                            isDone -> Success700
                                            isEquals -> Primary600
                                            isAc -> Success100
                                            isOp -> opKeyBg
                                            isUtil -> utilKeyBg
                                            else -> numberKeyBg
                                        }
                                        val keyFg = when {
                                            isDone -> contrastOnColor(Success700)
                                            isEquals -> contrastOnColor(Primary600)
                                            isAc -> Success700
                                            isOp -> opKeyColor
                                            else -> TextDark
                                        }
                                        val keyShape = if (isDone) CircleShape else AppShapes.chip

                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .shadow(if (isDark) 0.dp else if (isDone || isEquals) 2.dp else 0.6.dp, keyShape)
                                                .clip(keyShape)
                                                .clickable(role = Role.Button) {
                                                    when (key) {
                                                        "AC" -> {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            SharedCalculatorState.clear()
                                                        }
                                                        "⌫" -> {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            SharedCalculatorState.backspace()
                                                        }
                                                        "=" -> {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            SharedCalculatorState.evaluateAndCommitToTape()
                                                        }
                                                        "✓" -> {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            copyCurrentResult(closeAfter = true)
                                                        }
                                                        else -> {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            SharedCalculatorState.appendToken(key)
                                                        }
                                                    }
                                                },
                                            shape = keyShape,
                                            color = keyBg
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                when (key) {
                                                    "⌫" -> Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                                                        contentDescription = "Backspace",
                                                        tint = keyFg,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    "✓" -> Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = "Done & Copy",
                                                        tint = keyFg,
                                                        modifier = Modifier.size(21.dp)
                                                    )
                                                    else -> Text(
                                                        text = key,
                                                        fontSize = if (isAc || isUtil) 14.sp else 18.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = keyFg,
                                                        textAlign = TextAlign.Center,
                                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                    )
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
        }
    }
}

@Composable
private fun ToolbarChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        shape = AppShapes.pill,
        color = CardWhite,
        border = BorderStroke(0.6.dp, BorderLight),
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(AppShapes.pill)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = PrimaryTextOnSoft, modifier = Modifier.size(13.dp))
            }
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
