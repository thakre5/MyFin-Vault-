package com.example.myfin.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs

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
 * Interpolates a monetary/numeric [Double] smoothly in Double precision so large balances
 * never lose significant digits during or after animation.
 */
@Composable
fun rememberAnimatedAmount(
    targetAmount: Double,
    durationMillis: Int = 420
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
                animationSpec = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing)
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
