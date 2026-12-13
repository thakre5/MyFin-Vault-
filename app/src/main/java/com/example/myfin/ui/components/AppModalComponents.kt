package com.example.myfin.ui.components

import android.os.Build
import android.view.View
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.compose.BackHandler
import androidx.annotation.RequiresApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.ui.theme.AppShapes
import com.example.myfin.ui.theme.BorderLight
import com.example.myfin.ui.theme.CanvasLight
import com.example.myfin.ui.theme.ModalRimBorder
import com.example.myfin.ui.theme.ModalScrimColor
import com.example.myfin.ui.theme.PopupSurface
import com.example.myfin.ui.theme.Primary600
import com.example.myfin.ui.theme.PrimaryAccent
import com.example.myfin.ui.theme.SheetDragHandleColor
import com.example.myfin.ui.theme.SheetSurface
import com.example.myfin.ui.theme.TextDark
import com.example.myfin.ui.theme.TextMuted
import com.example.myfin.ui.theme.contrastOnColor
import kotlinx.coroutines.launch

/**
 * Tracks active bottom sheets / modal overlays so floating UI such as the quick-calc bubble
 * automatically hides whenever any bottom sheet is open.
 */
object ModalOverlayTracker {
    var activeModalCount by mutableIntStateOf(0)
        private set

    val isAnyModalOpen: Boolean
        get() = activeModalCount > 0

    fun increment() {
        activeModalCount += 1
    }

    fun decrement() {
        if (activeModalCount > 0) activeModalCount -= 1
    }
}

/**
 * Shared bottom sheet chrome giving every sheet an elevated surface over AMOLED black,
 * a deeper backdrop scrim, and a curved top rim border with visible drag handle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    cornerRadius: Dp = 28.dp,
    shape: Shape = RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius),
    containerColor: Color = SheetSurface,
    scrimColor: Color = ModalScrimColor,
    tonalElevation: Dp = 0.dp,
    properties: ModalBottomSheetProperties = ModalBottomSheetDefaults.properties(),
    showDragHandle: Boolean = true,
    dragHandle: @Composable (() -> Unit)? = {
        AppBottomSheetDragHandle(cornerRadius = cornerRadius, showPill = showDragHandle)
    },
    content: @Composable ColumnScope.() -> Unit
) {
    DisposableEffect(Unit) {
        ModalOverlayTracker.increment()
        onDispose { ModalOverlayTracker.decrement() }
    }

    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val currentAllowBackDismiss = properties.shouldDismissOnBackPress

    val dismissSheet: () -> Unit = {
        coroutineScope.launch {
            if (sheetState.isVisible) {
                sheetState.hide()
            }
        }.invokeOnCompletion {
            if (!sheetState.isVisible) {
                currentOnDismiss()
            }
        }
    }

    // On API 33+ with predictive back, disable M3's unconditional window back callback so
    // back presses close the soft keyboard first, and dismiss the sheet only once IME is hidden.
    val effectiveProperties = remember(properties, isImeVisible) {
        ModalBottomSheetDefaults.properties(
            securePolicy = properties.securePolicy,
            isFocusable = properties.isFocusable,
            shouldDismissOnBackPress = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                false
            } else {
                properties.shouldDismissOnBackPress && !isImeVisible
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = shape,
        containerColor = containerColor,
        tonalElevation = tonalElevation,
        scrimColor = scrimColor,
        properties = effectiveProperties,
        dragHandle = dragHandle,
        content = {
            val sheetView = LocalView.current
            val focusManager = LocalFocusManager.current
            val keyboardController = LocalSoftwareKeyboardController.current
            val sheetImeVisible = WindowInsets.ime.getBottom(density) > 0
            val latestSheetImeVisible by rememberUpdatedState(sheetImeVisible)
            val latestAllowBackDismiss by rememberUpdatedState(currentAllowBackDismiss)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                DisposableEffect(sheetView, currentAllowBackDismiss, sheetImeVisible) {
                    if (!currentAllowBackDismiss || sheetImeVisible) {
                        onDispose { }
                    } else {
                        val cleanup = attachModalBackCallback(
                            view = sheetView,
                            onBack = {
                                if (latestSheetImeVisible) {
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                } else if (latestAllowBackDismiss) {
                                    dismissSheet()
                                }
                            }
                        )
                        onDispose { cleanup() }
                    }
                }
            }

            BackHandler(enabled = sheetImeVisible || currentAllowBackDismiss) {
                if (sheetImeVisible) {
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                } else if (currentAllowBackDismiss) {
                    dismissSheet()
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.key == Key.Back && latestSheetImeVisible) {
                            if (keyEvent.type == KeyEventType.KeyUp && !keyEvent.nativeKeyEvent.isCanceled) {
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                            }
                            true
                        } else {
                            false
                        }
                    }
            ) {
                content()
            }
        }
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun attachModalBackCallback(
    view: View,
    onBack: () -> Unit
): () -> Unit {
    val callback = OnBackInvokedCallback { onBack() }
    var registeredDispatcher: OnBackInvokedDispatcher? = null

    fun registerIfAttached() {
        if (registeredDispatcher == null && view.isAttachedToWindow) {
            val dispatcher = view.findOnBackInvokedDispatcher() ?: return
            dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
            registeredDispatcher = dispatcher
        }
    }

    fun unregisterIfRegistered() {
        registeredDispatcher?.unregisterOnBackInvokedCallback(callback)
        registeredDispatcher = null
    }

    val attachListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {
            registerIfAttached()
        }

        override fun onViewDetachedFromWindow(v: View) {
            unregisterIfRegistered()
        }
    }

    view.addOnAttachStateChangeListener(attachListener)
    registerIfAttached()

    return {
        view.removeOnAttachStateChangeListener(attachListener)
        unregisterIfRegistered()
    }
}

@Composable
fun AppBottomSheetDragHandle(
    cornerRadius: Dp = 24.dp,
    showPill: Boolean = true
) {
    val rimColor = ModalRimBorder
    val pillColor = SheetDragHandleColor

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (showPill) 24.dp else 12.dp)
            .drawWithCache {
                val strokePx = 1.dp.toPx()
                val halfStroke = strokePx / 2f
                val r = cornerRadius.toPx().coerceAtMost(size.width / 2f)
                val arcBottom = (2f * r - halfStroke).coerceAtLeast(halfStroke + 1f)
                val endY = size.height.coerceAtLeast(r.coerceAtMost(size.height))
                val rimPath = Path().apply {
                    moveTo(halfStroke, r.coerceAtMost(endY))
                    arcTo(
                        rect = Rect(halfStroke, halfStroke, arcBottom, arcBottom),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false
                    )
                    lineTo((size.width - r).coerceAtLeast(r), halfStroke)
                    arcTo(
                        rect = Rect(
                            (size.width - 2f * r + halfStroke).coerceAtLeast(halfStroke),
                            halfStroke,
                            (size.width - halfStroke).coerceAtLeast(halfStroke + 1f),
                            arcBottom
                        ),
                        startAngleDegrees = 270f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false
                    )
                }
                onDrawBehind {
                    drawPath(
                        path = rimPath,
                        color = rimColor,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (showPill) {
            Surface(
                modifier = Modifier
                    .padding(top = 6.dp, bottom = 2.dp)
                    .width(40.dp)
                    .height(4.dp),
                shape = CircleShape,
                color = pillColor
            ) {}
        }
    }
}

private val SHARED_PICKER_MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/**
 * Shared Month / Year Selector Bottom Sheet reused across Monthly Dashboard and Budget Planner.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedMonthYearPickerSheet(
    selectedYear: Int,
    selectedMonth: Int,
    title: String? = null,
    onSelectYear: (Int) -> Unit,
    onSelectMonth: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 26.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    color = TextDark,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectYear(selectedYear - 1)
                    }
                ) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Previous Year", tint = TextDark)
                }
                Text(
                    text = selectedYear.toString(),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = PrimaryAccent,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectYear(selectedYear + 1)
                    }
                ) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Next Year", tint = TextDark)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            for (row in 0 until 4) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (col in 0 until 3) {
                        val monthNum = row * 3 + col + 1
                        val isSel = monthNum == selectedMonth
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp)
                                .clip(AppShapes.pill)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectMonth(monthNum)
                                },
                            shape = AppShapes.pill,
                            color = if (isSel) Primary600 else CanvasLight,
                            border = BorderStroke(0.6.dp, if (isSel) Primary600 else BorderLight)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = SHARED_PICKER_MONTHS[monthNum - 1],
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.5.sp,
                                    color = if (isSel) contrastOnColor(Primary600) else TextDark
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

/**
 * Shared dropdown selector for picking an active Vault/Account inside bottom sheets.
 */
@Composable
fun VaultAccountDropdownSelector(
    label: String,
    selectedAccount: String,
    accounts: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (accounts.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Surface(
            shape = AppShapes.inputField,
            color = CanvasLight,
            border = BorderStroke(1.dp, BorderLight),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .clip(AppShapes.inputField)
                .clickable { expanded = true }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(label, fontSize = 10.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = selectedAccount,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = TextMuted)
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(PopupSurface)
        ) {
            accounts.forEach { acc ->
                DropdownMenuItem(
                    text = { Text(acc, color = TextDark) },
                    onClick = {
                        onSelect(acc)
                        expanded = false
                    }
                )
            }
        }
    }
}
