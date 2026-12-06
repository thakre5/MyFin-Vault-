package com.example.myfin.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FloatingPagerIndicator(
    pagerState: PagerState,
    pageTitles: List<String>,
    modifier: Modifier = Modifier,
    isVisible: Boolean = true,
    activeColor: Color = PrimaryAccent,
    inactiveColor: Color = TextMuted.copy(alpha = 0.42f),
    containerColor: Color = CardWhite
) {
    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val slideOffsetPx = with(density) { 36.dp.toPx() }

    val animAlpha by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = tween(durationMillis = if (isVisible) 220 else 180),
        label = "indicatorAlpha"
    )

    val animTranslationY by animateFloatAsState(
        targetValue = if (isVisible) 0f else slideOffsetPx,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 400f),
        label = "indicatorSlide"
    )

    val isInteractive = isVisible && animAlpha > 0.5f && pagerState.pageCount > 1

    if (animAlpha > 0.01f && pagerState.pageCount > 0) {
        Surface(
            modifier = modifier
                .heightIn(min = 40.dp)
                .graphicsLayer {
                    alpha = animAlpha
                    translationY = animTranslationY
                }
                .shadow(
                    elevation = if (AppThemeState.isPitchBlack) 0.dp else 3.dp,
                    shape = AppShapes.chip,
                    ambientColor = Neutral900.copy(alpha = 0.08f),
                    spotColor = Neutral900.copy(alpha = 0.12f)
                )
                .clip(AppShapes.chip)
                .clickable(
                    enabled = isInteractive,
                    role = Role.Button,
                    onClickLabel = "Switch tab",
                    onClick = {
                        if (pagerState.pageCount > 1) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            coroutineScope.launch {
                                val next = (pagerState.currentPage + 1) % pagerState.pageCount
                                pagerState.animateScrollToPage(next)
                            }
                        }
                    }
                ),
            shape = AppShapes.chip,
            color = containerColor,
            border = BorderStroke(0.8.dp, BorderLight)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                AnimatedContent(
                    targetState = pagerState.currentPage,
                    transitionSpec = {
                        (fadeIn(animationSpec = tween(160)) + slideInVertically(animationSpec = tween(160)) { height -> height / 2 })
                            .togetherWith(fadeOut(animationSpec = tween(120)) + slideOutVertically(animationSpec = tween(120)) { height -> -height / 2 })
                    },
                    label = "tabTitleAnimation"
                ) { targetPage ->
                    val title = pageTitles.getOrNull(targetPage).orEmpty()
                    Text(
                        text = title,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = activeColor,
                        letterSpacing = 0.2.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(3.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(pagerState.pageCount) { pageIndex ->
                        val isSelected = pagerState.currentPage == pageIndex
                        val pageTitle = pageTitles.getOrNull(pageIndex).orEmpty().ifBlank { "Tab ${pageIndex + 1}" }
                        val dashWidth by animateDpAsState(
                            targetValue = if (isSelected) 16.dp else 6.dp,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
                            label = "dashWidth"
                        )

                        Box(
                            modifier = Modifier
                                .heightIn(min = 16.dp)
                                .semantics {
                                    role = Role.Tab
                                    selected = isSelected
                                    contentDescription = pageTitle
                                }
                                .clickable(
                                    enabled = isInteractive,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    if (!isSelected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(pageIndex)
                                        }
                                    }
                                }
                                .padding(vertical = 3.dp, horizontal = 1.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(dashWidth)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) activeColor else inactiveColor)
                            )
                        }
                    }
                }
            }
        }
    }
}
