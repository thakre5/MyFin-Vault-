package com.example.myfin.ui.components

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.ui.theme.AppShapes
import com.example.myfin.ui.theme.AppThemeState
import com.example.myfin.ui.theme.CardWhite
import com.example.myfin.ui.theme.Neutral100
import com.example.myfin.ui.theme.TextMuted
import kotlin.math.abs

/**
 * Calibrated Material-3 emphasized decelerate curve and shared transitions used across screens and toggles.
 */
object AppMotion {
    val EmphasizedDecelerate = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    fun directionalSlide(
        isForward: Boolean,
        slideFraction: Float = 0.16f,
        durationMillis: Int = 320
    ): ContentTransform {
        val outFraction = (slideFraction * 0.65f).coerceAtLeast(0.06f)
        val fadeInMs = (durationMillis * 0.85f).toInt().coerceAtLeast(200)
        val fadeOutMs = (durationMillis * 0.72f).toInt().coerceAtLeast(180)
        val enter = slideInHorizontally(
            tween(durationMillis = durationMillis, easing = EmphasizedDecelerate)
        ) { fullWidth ->
            val offset = (fullWidth * slideFraction).toInt()
            if (isForward) offset else -offset
        } + fadeIn(tween(fadeInMs)) + scaleIn(
            initialScale = 0.985f,
            animationSpec = tween(durationMillis = durationMillis, easing = EmphasizedDecelerate)
        )

        val exit = slideOutHorizontally(
            tween(durationMillis = (durationMillis * 0.85f).toInt(), easing = EmphasizedDecelerate)
        ) { fullWidth ->
            val offset = (fullWidth * outFraction).toInt()
            if (isForward) -offset else offset
        } + fadeOut(tween(fadeOutMs))

        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }

    fun fadeThrough(durationMillis: Int = 280): ContentTransform {
        val enter = fadeIn(tween(durationMillis = durationMillis, delayMillis = 40)) +
            scaleIn(initialScale = 0.975f, animationSpec = tween(durationMillis, easing = EmphasizedDecelerate))
        val exit = fadeOut(tween((durationMillis * 0.75f).toInt())) +
            scaleOut(targetScale = 0.985f, animationSpec = tween((durationMillis * 0.75f).toInt()))
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }
}

/**
 * Navigation transition categories tailored to how the user moved between screens.
 */
enum class ScreenTransitionKind {
    DOCK_FORWARD,
    DOCK_BACKWARD,
    PUSH,
    POP,
    DRAWER
}

/**
 * Shared sliding-pill segmented toggle bar with spring indicator glide, color fade, and haptic feedback.
 */
@Composable
fun <T> AnimatedSegmentedBar(
    items: List<T>,
    selectedItem: T,
    onSelect: (T) -> Unit,
    labelProvider: (T) -> String,
    activeColorProvider: (T) -> Color,
    modifier: Modifier = Modifier,
    containerColor: Color = Neutral100,
    indicatorColor: Color = CardWhite,
    inactiveTextColor: Color = TextMuted,
    selectedTextColorProvider: ((T) -> Color)? = null,
    containerShape: Shape = AppShapes.pill,
    indicatorShape: Shape = AppShapes.pill,
    containerBorder: BorderStroke? = null,
    containerPadding: Dp = 3.dp,
    itemVerticalPadding: Dp = 7.dp,
    itemHorizontalPadding: Dp = 4.dp,
    fontSize: TextUnit = 11.sp
) {
    if (items.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val selectedIndex = items.indexOf(selectedItem).coerceAtLeast(0)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(containerShape)
            .background(containerColor)
            .then(if (containerBorder != null) Modifier.border(containerBorder, containerShape) else Modifier)
            .padding(containerPadding)
    ) {
        val segmentWidth = maxWidth / items.size
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(
                dampingRatio = 0.84f,
                stiffness = 380f
            ),
            label = "segmentedIndicatorOffset"
        )
        val activeIndicatorBg by animateColorAsState(
            targetValue = indicatorColor,
            animationSpec = tween(220, easing = AppMotion.EmphasizedDecelerate),
            label = "segmentedIndicatorColor"
        )

        Box(
            modifier = Modifier
                .matchParentSize()
        ) {
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .shadow(if (AppThemeState.isPitchBlack) 0.dp else 1.5.dp, indicatorShape, clip = false)
                    .clip(indicatorShape)
                    .background(activeIndicatorBg)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val isSelected = item == selectedItem
                val targetTextColor = if (isSelected) {
                    selectedTextColorProvider?.invoke(item) ?: activeColorProvider(item)
                } else {
                    inactiveTextColor
                }
                val animatedTextColor by animateColorAsState(
                    targetValue = targetTextColor,
                    animationSpec = tween(220, easing = AppMotion.EmphasizedDecelerate),
                    label = "segmentedLabelColor"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .clip(indicatorShape)
                        .semantics { selected = isSelected }
                        .clickable(
                            role = Role.Tab,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (!isSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(item)
                            }
                        }
                        .padding(vertical = itemVerticalPadding, horizontal = itemHorizontalPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labelProvider(item),
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = fontSize,
                        color = animatedTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Interpolates a monetary/numeric [Double] smoothly in Double precision so large balances
 * never lose significant digits during or after animation.
 */
@Composable
fun rememberAnimatedAmount(
    targetAmount: Double,
    durationMillis: Int = 500
): Double {
    val safeTarget = if (targetAmount.isFinite()) targetAmount else 0.0
    var startAmount by remember { mutableDoubleStateOf(safeTarget) }
    var endAmount by remember { mutableDoubleStateOf(safeTarget) }
    val progress = remember { Animatable(1f) }
    val interpolated = startAmount + (endAmount - startAmount) * progress.value.toDouble()

    LaunchedEffect(safeTarget) {
        if (abs(endAmount - safeTarget) > 0.009) {
            startAmount = startAmount + (endAmount - startAmount) * progress.value.toDouble()
            endAmount = safeTarget
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMillis, easing = AppMotion.EmphasizedDecelerate)
            )
        } else {
            startAmount = safeTarget
            endAmount = safeTarget
        }
    }

    return if (progress.value >= 0.999f) safeTarget else interpolated
}

/**
 * Adds a subtle tactile spring press-scale effect without intercepting clicks or drags.
 */
fun Modifier.tactilePressScale(
    pressedScale: Float = 0.975f,
    enabled: Boolean = true
): Modifier = composed {
    if (!enabled) return@composed this
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "tactilePressScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    isPressed = event.type != PointerEventType.Release &&
                        event.type != PointerEventType.Exit &&
                        event.changes.any { it.pressed }
                }
            }
        }
}
