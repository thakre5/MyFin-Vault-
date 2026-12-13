package com.example.myfin.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class NowBarAlert(
    val id: String,
    val icon: ImageVector,
    val iconTint: Color,
    val iconBg: Color,
    val title: String,
    val subtitle: String = "",
    val actionLabel: String,
    val actionColor: Color,
    val onAction: () -> Unit,
    val onDismiss: (() -> Unit)? = null
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VaultNowBar(
    alerts: List<NowBarAlert>,
    modifier: Modifier = Modifier
) {
    if (alerts.isEmpty()) return

    var isExpanded by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val currentAlerts by rememberUpdatedState(alerts)
    val pagerState = rememberPagerState(pageCount = { currentAlerts.size })

    // Keep currentPage in bounds when an alert is dismissed or resolved
    LaunchedEffect(alerts.size) {
        if (alerts.isNotEmpty() && pagerState.currentPage >= alerts.size) {
            pagerState.scrollToPage((alerts.size - 1).coerceAtLeast(0))
        }
    }

    // Auto-scroll vertically every 4.5 seconds when not expanded and not being interacted with
    LaunchedEffect(alerts.size, isExpanded) {
        if (alerts.size > 1 && !isExpanded) {
            while (true) {
                delay(4500L)
                val count = currentAlerts.size
                if (count > 1 && !pagerState.isScrollInProgress) {
                    val nextPage = (pagerState.currentPage + 1) % count
                    pagerState.animateScrollToPage(
                        page = nextPage,
                        animationSpec = tween(450, easing = FastOutSlowInEasing)
                    )
                }
            }
        }
    }

    val cornerRadius by animateDpAsState(
        targetValue = if (isExpanded) 18.dp else 24.dp,
        animationSpec = tween(260),
        label = "nowBarCorner"
    )

    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val collapsedCapsuleHeight = (52f * fontScale).dp

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(260, easing = FastOutSlowInEasing))
            .shadow(
                if (AppThemeState.isPitchBlack) 0.dp else if (isExpanded) 3.dp else 1.5.dp,
                RoundedCornerShape(cornerRadius)
            ),
        shape = RoundedCornerShape(cornerRadius),
        color = CardWhite,
        border = BorderStroke(0.85.dp, Neutral200)
    ) {
        if (!isExpanded) {
            // VerticalPager lives inside screen LazyColumns, so it must receive a bounded finite height.
            VerticalPager(
                state = pagerState,
                key = { page -> alerts.getOrNull(page)?.id ?: page },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(collapsedCapsuleHeight),
                userScrollEnabled = alerts.size > 1
            ) { page ->
                val alert = alerts.getOrNull(page) ?: return@VerticalPager

                // =============================================================
                // COLLAPSED: Single-line Capsule
                // =============================================================
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Expand alert details",
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { isExpanded = true },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(alert.iconBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = alert.icon,
                                contentDescription = null,
                                tint = alert.iconTint,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = alert.title,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        if (alerts.size > 1) {
                            Column(
                                modifier = Modifier.padding(end = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(2.5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                repeat(alerts.size) { idx ->
                                    val isCurrent = pagerState.currentPage == idx
                                    Box(
                                        modifier = Modifier
                                            .size(width = 3.dp, height = if (isCurrent) 7.dp else 3.dp)
                                            .clip(CircleShape)
                                            .background(if (isCurrent) alert.actionColor else TextMuted.copy(alpha = 0.42f))
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(AppShapes.pill)
                                .clickable(role = Role.Button, onClick = alert.onAction),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = AppShapes.pill,
                                color = alert.actionColor
                            ) {
                                Text(
                                    text = alert.actionLabel,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = contrastOnColor(alert.actionColor),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .width(32.dp)
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Expand alert details"
                                ) { isExpanded = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Expand alert details",
                                tint = TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        } else {
            val activePage = pagerState.currentPage.coerceIn(0, (alerts.size - 1).coerceAtLeast(0))
            val alert = alerts.getOrNull(activePage)
            if (alert != null) {
                // =============================================================
                // EXPANDED: Dynamic Height Wrapped Around Actual Text
                // =============================================================
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Collapse alert details",
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { isExpanded = false }
                        .padding(horizontal = 13.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(alert.iconBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = alert.icon,
                                    contentDescription = null,
                                    tint = alert.iconTint,
                                    modifier = Modifier.size(14.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(7.dp))

                            Text(
                                text = alert.title,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDark,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (alerts.size > 1) {
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .padding(end = 4.dp)
                                        .clip(AppShapes.pill)
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = "Cycle alert ${activePage + 1} of ${alerts.size}"
                                        }
                                        .clickable {
                                            val next = (activePage + 1) % alerts.size
                                            coroutineScope.launch { pagerState.scrollToPage(next) }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = AppShapes.pill,
                                        color = Primary50,
                                        modifier = Modifier.heightIn(min = 32.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${activePage + 1}/${alerts.size} ↻",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = PrimaryTextOnSoft,
                                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Icon(
                                imageVector = Icons.Default.KeyboardArrowUp,
                                contentDescription = "Collapse alert",
                                tint = TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (alert.subtitle.isNotBlank()) {
                        Text(
                            text = alert.subtitle,
                            fontSize = 11.sp,
                            color = TextMuted,
                            lineHeight = 15.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (alert.onDismiss != null) {
                            TextButton(
                                onClick = {
                                    alert.onDismiss.invoke()
                                    isExpanded = false
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = "Dismiss",
                                    fontSize = 11.sp,
                                    color = TextMuted,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }

                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(AppShapes.pill)
                                .clickable(role = Role.Button) {
                                    alert.onAction.invoke()
                                    isExpanded = false
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = AppShapes.pill,
                                color = alert.actionColor
                            ) {
                                Text(
                                    text = alert.actionLabel,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = contrastOnColor(alert.actionColor),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
