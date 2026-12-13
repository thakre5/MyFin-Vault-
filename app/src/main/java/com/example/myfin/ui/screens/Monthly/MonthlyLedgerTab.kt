package com.example.myfin.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.data.TransactionClassifier
import com.example.myfin.data.TransactionEntity
import com.example.myfin.data.TransactionType
import com.example.myfin.data.UserProfile
import com.example.myfin.ui.BudgetViewModel
import com.example.myfin.ui.FilterCriteria
import com.example.myfin.ui.MonthlyUiState
import com.example.myfin.ui.components.AppMotion
import com.example.myfin.ui.components.SwipeableTransactionItem
import com.example.myfin.ui.components.isYearMonthFuture
import com.example.myfin.ui.theme.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MonthlyLedgerTab(
    viewModel: BudgetViewModel,
    uiState: MonthlyUiState,
    userProfile: UserProfile,
    filterCriteria: FilterCriteria,
    accountsList: List<String>,
    isDiscreetMode: Boolean,
    onOpenFilterSheet: () -> Unit,
    onViewTx: (TransactionEntity) -> Unit,
    onEditTx: (TransactionEntity) -> Unit,
    onDeleteTx: (TransactionEntity) -> Unit,
    onAddTx: () -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    var isSearchExpanded by remember { mutableStateOf(filterCriteria.query.isNotBlank()) }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(isSearchExpanded) {
        if (isSearchExpanded) {
            searchFocusRequester.requestFocus()
        }
    }

    val hasCategoryFilter = filterCriteria.category.isNotBlank() && !filterCriteria.category.equals("ALL", ignoreCase = true)
    val hasAmountFilter = filterCriteria.minAmount != null || filterCriteria.maxAmount != null

    val hasActiveCustomFilters = filterCriteria.types.isNotEmpty() ||
            (filterCriteria.account.isNotBlank() && filterCriteria.account != "ALL") ||
            hasCategoryFilter ||
            hasAmountFilter ||
            filterCriteria.startDate != null ||
            filterCriteria.endDate != null

    val isSearchingOrFiltered = filterCriteria.query.isNotBlank() || hasActiveCustomFilters

    // Period-scoped Active/Closing Vault Balance (excluding Fortress & later-month movements)
    val nowCal = remember(uiState.selectedMonth, uiState.selectedYear) { Calendar.getInstance() }
    val sysYear = nowCal.get(Calendar.YEAR)
    val sysMonth = nowCal.get(Calendar.MONTH) + 1
    val isPastMonth = (uiState.selectedYear < sysYear) ||
            (uiState.selectedYear == sysYear && uiState.selectedMonth < sysMonth)
    val isFutureMonth = isYearMonthFuture(uiState.selectedYear, uiState.selectedMonth, nowCal)

    val activeVaultBalance = uiState.metrics.endLiquidBalance
    val selectedMonthLabel = remember(uiState.selectedMonth, uiState.selectedYear) {
        val shortMonth = DateFormatSymbols(Locale.US).shortMonths
            .getOrNull((uiState.selectedMonth - 1).coerceIn(0, 11))
            ?.uppercase(Locale.US)
            .orEmpty()
        "$shortMonth ${uiState.selectedYear}"
    }
    val vaultBalanceHeading = when {
        isPastMonth -> "CLOSING VAULT BALANCE • $selectedMonthLabel"
        isFutureMonth -> "PROJECTED VAULT BALANCE • $selectedMonthLabel"
        else -> "ACTIVE VAULT BALANCE"
    }

    val monthlyInflow = uiState.metrics.actualIncome
    val monthlyOutflow = uiState.metrics.lifestyleExpenses + uiState.metrics.actualAssets
    val remainingFromInflow = monthlyInflow - monthlyOutflow

    val dateRangeLabel = remember(filterCriteria.startDate, filterCriteria.endDate) {
        val start = filterCriteria.startDate
        val end = filterCriteria.endDate
        if (start != null || end != null) {
            val sdf = SimpleDateFormat("dd MMM", Locale.US)
            val startStr = start?.let { sdf.format(Date(it)) }
            val endStr = end?.let { sdf.format(Date(it)) }
            when {
                startStr != null && endStr != null -> "$startStr – $endStr"
                startStr != null -> "From $startStr"
                else -> "Until $endStr"
            }
        } else null
    }

    val amountRangeLabel = remember(filterCriteria.minAmount, filterCriteria.maxAmount, userProfile.currencySymbol) {
        val min = filterCriteria.minAmount
        val max = filterCriteria.maxAmount
        val curr = userProfile.currencySymbol
        when {
            min != null && max != null -> "$curr${String.format(Locale.US, "%,.0f", min)} – $curr${String.format(Locale.US, "%,.0f", max)}"
            min != null -> "≥ $curr${String.format(Locale.US, "%,.0f", min)}"
            max != null -> "≤ $curr${String.format(Locale.US, "%,.0f", max)}"
            else -> null
        }
    }

    val dateKeys = remember(uiState.groupedTransactions) {
        uiState.groupedTransactions.keys.toList()
    }

    // Stable expanded state map that clears on month change while preserving same-month edits
    val expandedDates = remember { mutableStateMapOf<String, Boolean>() }
    var lastMonthKey by remember { mutableIntStateOf(-1) }

    LaunchedEffect(uiState.selectedYear, uiState.selectedMonth, dateKeys, isSearchingOrFiltered) {
        val currentKey = uiState.selectedYear * 12 + uiState.selectedMonth
        if (lastMonthKey != currentKey) {
            expandedDates.clear()
            lastMonthKey = currentKey
        }
        dateKeys.forEachIndexed { index, dateKey ->
            if (!expandedDates.containsKey(dateKey)) {
                expandedDates[dateKey] = if (isSearchingOrFiltered) true else index < 2
            }
        }
    }

    // Scroll Physics: Slide sheet over dark cockpit with synchronous drag tracking & smooth snap
    val density = LocalDensity.current
    val minDeckHeightDp = 164.dp
    var deckHeightPx by remember { mutableFloatStateOf(with(density) { minDeckHeightDp.toPx() }) }
    var sheetOffsetPx by remember { mutableFloatStateOf(deckHeightPx) }
    var hasUserAdjustedSheet by remember { mutableStateOf(false) }
    var snapJob by remember { mutableStateOf<Job?>(null) }

    fun snapSheetToNearestEdge(velocityY: Float = 0f) {
        val current = sheetOffsetPx
        if (current <= 0f || current >= deckHeightPx) return
        val target = when {
            velocityY > 350f -> deckHeightPx
            velocityY < -350f -> 0f
            current >= deckHeightPx * 0.45f -> deckHeightPx
            else -> 0f
        }
        snapJob?.cancel()
        snapJob = coroutineScope.launch {
            Animatable(current).animateTo(
                targetValue = target,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) {
                sheetOffsetPx = value
            }
        }
    }

    val isListAtTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        }
    }
    val currentIsListAtTop by rememberUpdatedState(isListAtTop)

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val current = sheetOffsetPx

                // Scrolling up (finger moving up, delta < 0): collapse deck first
                if (delta < 0f && current > 0f) {
                    snapJob?.cancel()
                    hasUserAdjustedSheet = true
                    val newOffset = (current + delta).coerceIn(0f, deckHeightPx)
                    sheetOffsetPx = newOffset
                    return Offset(0f, newOffset - current)
                }

                // Scrolling down (finger moving down, delta > 0) when list is already at top: expand deck immediately
                if (delta > 0f && current < deckHeightPx && currentIsListAtTop) {
                    snapJob?.cancel()
                    hasUserAdjustedSheet = true
                    val newOffset = (current + delta).coerceIn(0f, deckHeightPx)
                    sheetOffsetPx = newOffset
                    return Offset(0f, newOffset - current)
                }

                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val current = sheetOffsetPx
                // Any unconsumed downward scroll after LazyColumn hits top expands the deck
                if (delta > 0f && current < deckHeightPx) {
                    snapJob?.cancel()
                    hasUserAdjustedSheet = true
                    val newOffset = (current + delta).coerceIn(0f, deckHeightPx)
                    sheetOffsetPx = newOffset
                    return Offset(0f, newOffset - current)
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                snapSheetToNearestEdge(available.y)
                return Velocity.Zero
            }
        }
    }

    val headerDraggableState = rememberDraggableState { delta ->
        snapJob?.cancel()
        hasUserAdjustedSheet = true
        sheetOffsetPx = (sheetOffsetPx + delta).coerceIn(0f, deckHeightPx)
    }

    val deckBg = LedgerCockpitSurface

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(deckBg)
            .nestedScroll(nestedScrollConnection)
    ) {
        // 1. FULL-BLEED MIDNIGHT COCKPIT DECK
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minDeckHeightDp)
                .background(deckBg)
                .onSizeChanged { size ->
                    if (size.height > 0) {
                        val measured = size.height.toFloat()
                        deckHeightPx = measured
                        sheetOffsetPx = if (!hasUserAdjustedSheet) measured else sheetOffsetPx.coerceIn(0f, measured)
                    }
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minDeckHeightDp)
                    .padding(top = 6.dp, bottom = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Column: Large Balance + Cash Flow Pod
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 20.dp)
                ) {
                    Text(
                        text = vaultBalanceHeading,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Neutral400,
                        letterSpacing = 0.8.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    if (isDiscreetMode) {
                        Surface(
                            shape = AppShapes.chip,
                            color = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = "  ● ● ● ● ●  ",
                                fontSize = 18.sp,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    } else {
                        Text(
                            text = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", activeVaultBalance)}",
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            letterSpacing = (-0.5).sp,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Frosted Glass Cash Flow Capsule
                    Surface(
                        shape = AppShapes.panel,
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = if (isDiscreetMode) "•••• in" else "+${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", monthlyInflow)} in",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HeroSuccessText,
                                maxLines = 1,
                                softWrap = false,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                            Text(text = "•", fontSize = 10.sp, color = Neutral500)
                            Text(
                                text = if (isDiscreetMode) "•••• out" else "-${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", monthlyOutflow)} out",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HeroErrorText,
                                maxLines = 1,
                                softWrap = false,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                            Text(text = "•", fontSize = 10.sp, color = Neutral500)
                            Text(
                                text = if (isDiscreetMode) "•••• left" else "${if (remainingFromInflow >= 0) "+" else ""}${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", remainingFromInflow)} left",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (remainingFromInflow >= 0) Primary300 else HeroErrorText,
                                maxLines = 1,
                                softWrap = false,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }

                // Right Edge: 3-Tier Layered Card Stack Peeking Directly Off Screen
                Box(
                    modifier = Modifier
                        .width(52.dp)
                        .height(98.dp)
                        .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
                ) {
                    // Layer 3: Royal Cobalt Blue Base
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Primary600)
                    )
                    // Layer 2: Soft Teal Middle
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(36.dp)
                            .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
                            .background(SoftTeal)
                    )
                    // Layer 1: Warm Amber Front
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(18.dp)
                            .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(Warning100, Warning500)
                                )
                            )
                    )
                }
            }
        }

        // 2. EDGE-TO-EDGE SLIDING SHEET DRAWER
        val expandFraction = (sheetOffsetPx / deckHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val topOffsetDp = with(density) { sheetOffsetPx.toDp() }
        val topCornerRadius = 28.dp * expandFraction
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topOffsetDp),
            shape = RoundedCornerShape(
                topStart = topCornerRadius,
                topEnd = topCornerRadius
            ),
            color = LedgerSheetSurface,
            border = if (expandFraction <= 0.02f) null else BorderStroke(1.dp, ModalRimBorder),
            shadowElevation = if (AppThemeState.isPitchBlack) 0.dp else 10.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Draggable Top Handle + Header Region
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .draggable(
                            state = headerDraggableState,
                            orientation = Orientation.Vertical,
                            onDragStopped = { velocity -> snapSheetToNearestEdge(velocity) }
                        )
                ) {
                    // Drag handle (also tappable to toggle expand/collapse)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                hasUserAdjustedSheet = true
                                val current = sheetOffsetPx
                                val target = if (current < deckHeightPx * 0.5f) deckHeightPx else 0f
                                snapJob?.cancel()
                                snapJob = coroutineScope.launch {
                                    Animatable(current).animateTo(
                                        targetValue = target,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    ) {
                                        sheetOffsetPx = value
                                    }
                                }
                            }
                            .padding(top = 10.dp, bottom = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(38.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(SheetDragHandleColor)
                        )
                    }

                    // Header Row: Transactions + Expanding Search + Filter
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isSearchExpanded) {
                            Text(
                                text = "Transactions",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black,
                                color = TextDark,
                                letterSpacing = (-0.4).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }

                        Row(
                            modifier = if (isSearchExpanded) Modifier.fillMaxWidth() else Modifier,
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isSearchExpanded) {
                                Surface(
                                    shape = AppShapes.pill,
                                    color = CardWhite,
                                    border = BorderStroke(0.8.dp, BorderLight),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 36.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Search,
                                            contentDescription = "Search",
                                            tint = TextMuted,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))

                                        Box(
                                            modifier = Modifier.weight(1f),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            if (filterCriteria.query.isEmpty()) {
                                                Text(
                                                    text = "Search...",
                                                    color = TextMuted,
                                                    fontSize = 12.sp,
                                                    maxLines = 1
                                                )
                                            }
                                            val focusManager = LocalFocusManager.current
                                            BasicTextField(
                                                value = filterCriteria.query,
                                                onValueChange = { viewModel.updateSearchQuery(it) },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                                                textStyle = TextStyle(
                                                    fontSize = 12.5.sp,
                                                    color = TextDark,
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                cursorBrush = SolidColor(PrimaryAccent),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .focusRequester(searchFocusRequester)
                                            )
                                        }

                                        IconButton(
                                            onClick = {
                                                viewModel.updateSearchQuery("")
                                                isSearchExpanded = false
                                            },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Close Search",
                                                tint = TextMuted,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                            } else {
                                IconButton(
                                    onClick = { isSearchExpanded = true },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = "Search",
                                        tint = TextDark,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = onOpenFilterSheet,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.TopEnd) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = if (hasActiveCustomFilters) "Filter (active)" else "Filter",
                                        tint = if (hasActiveCustomFilters) PrimaryAccent else TextDark,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    if (hasActiveCustomFilters) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(PrimaryAccent)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Active filter pills
                if (hasActiveCustomFilters) {
                    Spacer(modifier = Modifier.height(2.dp))
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(filterCriteria.types.toList(), key = { "flow_${it.name}" }) { type ->
                            RemovableFilterChip(
                                label = type.name.lowercase().replaceFirstChar { it.uppercase() },
                                onRemove = {
                                    viewModel.updateFilter(
                                        types = filterCriteria.types - type,
                                        account = filterCriteria.account,
                                        start = filterCriteria.startDate,
                                        end = filterCriteria.endDate,
                                        category = filterCriteria.category,
                                        minAmount = filterCriteria.minAmount,
                                        maxAmount = filterCriteria.maxAmount
                                    )
                                }
                            )
                        }

                        if (hasCategoryFilter) {
                            item {
                                RemovableFilterChip(
                                    label = filterCriteria.category,
                                    onRemove = {
                                        viewModel.updateFilter(
                                            types = filterCriteria.types,
                                            account = filterCriteria.account,
                                            start = filterCriteria.startDate,
                                            end = filterCriteria.endDate,
                                            category = "ALL",
                                            minAmount = filterCriteria.minAmount,
                                            maxAmount = filterCriteria.maxAmount
                                        )
                                    }
                                )
                            }
                        }

                        if (filterCriteria.account.isNotBlank() && filterCriteria.account != "ALL") {
                            item {
                                RemovableFilterChip(
                                    label = filterCriteria.account,
                                    onRemove = {
                                        viewModel.updateFilter(
                                            types = filterCriteria.types,
                                            account = "ALL",
                                            start = filterCriteria.startDate,
                                            end = filterCriteria.endDate,
                                            category = filterCriteria.category,
                                            minAmount = filterCriteria.minAmount,
                                            maxAmount = filterCriteria.maxAmount
                                        )
                                    }
                                )
                            }
                        }

                        amountRangeLabel?.let { label ->
                            item {
                                RemovableFilterChip(
                                    label = label,
                                    onRemove = {
                                        viewModel.updateFilter(
                                            types = filterCriteria.types,
                                            account = filterCriteria.account,
                                            start = filterCriteria.startDate,
                                            end = filterCriteria.endDate,
                                            category = filterCriteria.category,
                                            minAmount = null,
                                            maxAmount = null
                                        )
                                    }
                                )
                            }
                        }

                        dateRangeLabel?.let { label ->
                            item {
                                RemovableFilterChip(
                                    label = label,
                                    icon = Icons.Default.DateRange,
                                    onRemove = {
                                        viewModel.updateFilter(
                                            types = filterCriteria.types,
                                            account = filterCriteria.account,
                                            start = null,
                                            end = null,
                                            category = filterCriteria.category,
                                            minAmount = filterCriteria.minAmount,
                                            maxAmount = filterCriteria.maxAmount
                                        )
                                    }
                                )
                            }
                        }

                        item {
                            Surface(
                                shape = AppShapes.pill,
                                color = Color.Transparent,
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .clip(AppShapes.pill)
                                    .clickable { viewModel.resetFilters() }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "Reset All",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryAccent
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(
                    color = BorderLight.copy(alpha = 0.6f),
                    thickness = 0.8.dp,
                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                )

                // 3. GROUPED LIST WITH PRESERVED INNER WHITE CARDS
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 140.dp)
                ) {
                    if (uiState.groupedTransactions.isEmpty()) {
                        item(key = "empty_ledger") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 40.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "No transactions recorded",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = TextDark
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (filterCriteria.query.isNotBlank() || hasActiveCustomFilters) {
                                            "Try clearing search or filters"
                                        } else {
                                            "Log your first inflow, expense, or transfer for this month"
                                        },
                                        fontSize = 12.sp,
                                        color = TextMuted
                                    )
                                    if (filterCriteria.query.isNotBlank() || hasActiveCustomFilters) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        TextButton(onClick = { viewModel.resetFilters() }) {
                                            Icon(
                                                imageVector = Icons.Default.Refresh,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp),
                                                tint = PrimaryAccent
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Reset Filters",
                                                color = PrimaryAccent,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp
                                            )
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Button(
                                            onClick = onAddTx,
                                            shape = AppShapes.pill,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Primary600,
                                                contentColor = contrastOnColor(Primary600)
                                            )
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp),
                                                tint = contrastOnColor(Primary600)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = "Add First Entry",
                                                color = contrastOnColor(Primary600),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        uiState.groupedTransactions.forEach { (dateHeader, txList) ->
                            val dailyInflow = txList.filter { tx ->
                                !TransactionClassifier.isNpaWriteOff(tx) &&
                                    (tx.type == TransactionType.INCOME || TransactionClassifier.isCorporateReimbursement(tx))
                            }.sumOf { it.amount }

                            val dailyOutflow = txList.filter { tx ->
                                !TransactionClassifier.isNpaWriteOff(tx) &&
                                    (tx.type == TransactionType.EXPENSE ||
                                        tx.type == TransactionType.ASSET ||
                                        TransactionClassifier.isCorporateOutlay(tx))
                            }.sumOf { it.amount }

                            val dailyTransferVolume = txList.filter { it.type == TransactionType.TRANSFER }.sumOf { it.amount }
                            val sortedTxList = txList.sortedByDescending { it.date }
                            val isExpanded = expandedDates[dateHeader] ?: true

                            if (isExpanded) {
                                stickyHeader(key = "header_$dateHeader") {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = CanvasLight
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 44.dp)
                                                .clip(AppShapes.pill)
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    expandedDates[dateHeader] = false
                                                }
                                                .padding(top = 10.dp, bottom = 6.dp, start = 4.dp, end = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    text = dateHeader.uppercase(),
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 11.5.sp,
                                                    color = TextDark,
                                                    letterSpacing = 0.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "• ${txList.size} ${if (txList.size == 1) "entry" else "entries"}",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = TextMuted,
                                                    maxLines = 1
                                                )
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Icon(
                                                    imageVector = Icons.Default.KeyboardArrowUp,
                                                    contentDescription = "Collapse",
                                                    tint = TextMuted,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }

                                            Spacer(modifier = Modifier.width(8.dp))

                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (dailyInflow > 0.0) {
                                                    Text(
                                                        text = if (isDiscreetMode) "••••" else "+${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", dailyInflow)}",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.sp,
                                                        color = Success700,
                                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                    )
                                                }
                                                if (dailyOutflow > 0.0) {
                                                    Text(
                                                        text = if (isDiscreetMode) "••••" else "-${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", dailyOutflow)}",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.sp,
                                                        color = TextDark,
                                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                    )
                                                }
                                                if (TransactionType.TRANSFER in filterCriteria.types && dailyTransferVolume > 0.0) {
                                                    Text(
                                                        text = if (isDiscreetMode) "••••" else "⇄ ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", dailyTransferVolume)}",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.sp,
                                                        color = TransferAccent,
                                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // GROUPED DAILY CONTAINER
                                item(key = "container_$dateHeader") {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateItemPlacement(tween(260, easing = AppMotion.EmphasizedDecelerate))
                                            .shadow(if (AppThemeState.isPitchBlack) 0.dp else 1.5.dp, AppShapes.card)
                                            .clip(AppShapes.card),
                                        shape = AppShapes.card,
                                        color = CardWhite,
                                        border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.7f))
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            sortedTxList.forEachIndexed { index, tx ->
                                                key(tx.id) {
                                                    SwipeableTransactionItem(
                                                        transaction = tx,
                                                        currencySymbol = userProfile.currencySymbol,
                                                        isDiscreet = isDiscreetMode,
                                                        onTap = { onViewTx(it) },
                                                        onEdit = { onEditTx(it) },
                                                        onDelete = { onDeleteTx(it) }
                                                    )
                                                }
                                                if (index < sortedTxList.lastIndex) {
                                                    HorizontalDivider(
                                                        color = BorderLight.copy(alpha = 0.5f),
                                                        thickness = 0.6.dp,
                                                        modifier = Modifier.padding(start = 64.dp, end = 14.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                }
                            } else {
                                // Accordion Collapsed Row
                                item(key = "collapsed_$dateHeader") {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateItemPlacement(tween(260, easing = AppMotion.EmphasizedDecelerate))
                                            .padding(vertical = 3.dp)
                                            .shadow(if (AppThemeState.isPitchBlack) 0.dp else 1.dp, AppShapes.panel)
                                            .clip(AppShapes.panel)
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                expandedDates[dateHeader] = true
                                            },
                                        shape = AppShapes.panel,
                                        color = CardWhite,
                                        border = BorderStroke(0.7.dp, BorderLight.copy(alpha = 0.7f))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 44.dp)
                                                .padding(horizontal = 14.dp, vertical = 11.dp),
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
                                                        .background(
                                                            if (dailyInflow > dailyOutflow) Success500
                                                            else if (dailyOutflow > 0) Error500
                                                            else PrimaryAccent
                                                        )
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = dateHeader.uppercase(),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    color = TextDark,
                                                    letterSpacing = 0.3.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "• ${txList.size} ${if (txList.size == 1) "entry" else "entries"}",
                                                    fontSize = 11.sp,
                                                    color = TextMuted,
                                                    maxLines = 1
                                                )
                                            }

                                            Spacer(modifier = Modifier.width(8.dp))

                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (dailyInflow > 0.0) {
                                                    Text(
                                                        text = if (isDiscreetMode) "••••" else "+${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", dailyInflow)}",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.sp,
                                                        color = Success700,
                                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                    )
                                                }
                                                if (dailyOutflow > 0.0) {
                                                    Text(
                                                        text = if (isDiscreetMode) "••••" else "-${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", dailyOutflow)}",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.sp,
                                                        color = TextDark,
                                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                    )
                                                }
                                                if (TransactionType.TRANSFER in filterCriteria.types && dailyTransferVolume > 0.0) {
                                                    Text(
                                                        text = if (isDiscreetMode) "••••" else "⇄ ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", dailyTransferVolume)}",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.sp,
                                                        color = TransferAccent,
                                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                    )
                                                }
                                                Icon(
                                                    imageVector = Icons.Default.KeyboardArrowDown,
                                                    contentDescription = "Expand",
                                                    tint = TextMuted,
                                                    modifier = Modifier.size(16.dp)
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

@Composable
private fun RemovableFilterChip(
    label: String,
    icon: ImageVector? = null,
    onRemove: () -> Unit
) {
    Surface(
        shape = AppShapes.panel,
        color = Primary50,
        border = BorderStroke(0.6.dp, Primary200)
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = PrimaryTextOnSoft,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryTextOnSoft
            )
            Spacer(modifier = Modifier.width(3.dp))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Remove $label filter",
                        onClick = onRemove
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Remove $label",
                    tint = PrimaryTextOnSoft,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}
