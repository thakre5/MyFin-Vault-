package com.example.myfin.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.data.FixedBillEntity
import com.example.myfin.data.TransactionType
import com.example.myfin.data.UserProfile
import com.example.myfin.ui.MonthlyUiState
import com.example.myfin.ui.components.AnimatedSegmentedBar
import com.example.myfin.ui.components.AppMotion
import com.example.myfin.ui.components.formatEntryDisplayTitle
import com.example.myfin.ui.components.formatOrdinalDay
import com.example.myfin.ui.components.resolveMonthAnchorDateMillis
import com.example.myfin.ui.components.tactilePressScale
import com.example.myfin.ui.theme.*
import java.util.Calendar
import java.util.Locale

enum class CommitmentMacroFilter(val label: String) {
    ALL("All"),
    OUTFLOW("Outflow"),
    INFLOW("Inflow"),
    INTERNAL("Internal")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MonthlyAutoPayTab(
    uiState: MonthlyUiState,
    userProfile: UserProfile,
    isDiscreetMode: Boolean,
    isCurrentMonth: Boolean,
    isPastMonth: Boolean,
    hideSettledCommitments: Boolean,
    onResetFilters: () -> Unit,
    onAddAutoPay: () -> Unit,
    onTapBill: (FixedBillEntity) -> Unit,
    onEditBill: (FixedBillEntity) -> Unit,
    onDeleteBill: (FixedBillEntity) -> Unit,
    onSettleBill: (FixedBillEntity, Double, Long) -> Unit
) {
    var activeMacroFilter by remember { mutableStateOf(CommitmentMacroFilter.ALL) }
    var isSettledSectionExpanded by remember { mutableStateOf(false) }

    val chevronRotation by animateFloatAsState(
        targetValue = if (isSettledSectionExpanded) 180f else 0f,
        animationSpec = tween(200),
        label = "chevronRotation"
    )

    val currentDayOfMonth = remember(uiState.selectedMonth, uiState.selectedYear, uiState.fixedBills) {
        Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
    }

    // Outflow: Expenses, SIP Investments, Fortress Sweeps, Corporate Outlays
    val isOutflow = remember {
        { bill: FixedBillEntity ->
            when {
                bill.type == TransactionType.EXPENSE -> true
                bill.type == TransactionType.ASSET -> true
                bill.type == TransactionType.TRANSFER -> {
                    bill.subcategory.equals("WEALTH_ALLOCATION", ignoreCase = true) ||
                            bill.toAccountName?.contains("Fortress", ignoreCase = true) == true ||
                            bill.category.equals("Fortress", ignoreCase = true)
                }
                bill.type == TransactionType.CORPORATE -> !bill.category.equals("Reimbursements & Claims", ignoreCase = true)
                else -> false
            }
        }
    }

    // Inflow: Salary & Corporate Claims
    val isInflow = remember {
        { bill: FixedBillEntity ->
            bill.type == TransactionType.INCOME ||
                    (bill.type == TransactionType.CORPORATE && bill.category.equals("Reimbursements & Claims", ignoreCase = true))
        }
    }

    // Internal: Operating -> Commitments Bill Funding sweeps & rebalances
    val isInternal = remember {
        { bill: FixedBillEntity ->
            bill.type == TransactionType.TRANSFER && !isOutflow(bill)
        }
    }

    val filteredBills = remember(uiState.fixedBills, activeMacroFilter, hideSettledCommitments) {
        uiState.fixedBills.filter { bill ->
            val matchesSettledVisibility = !hideSettledCommitments || !bill.isPaid
            val matchesMacro = when (activeMacroFilter) {
                CommitmentMacroFilter.ALL -> true
                CommitmentMacroFilter.OUTFLOW -> isOutflow(bill)
                CommitmentMacroFilter.INFLOW -> isInflow(bill)
                CommitmentMacroFilter.INTERNAL -> isInternal(bill)
            }
            matchesSettledVisibility && matchesMacro
        }
    }

    val overdueOrActionNeeded = remember(filteredBills, currentDayOfMonth, isCurrentMonth, isPastMonth) {
        filteredBills.filter { bill ->
            if (bill.isPaid) false
            else when {
                isPastMonth -> true
                isCurrentMonth -> bill.dueDay != null && bill.dueDay <= currentDayOfMonth
                else -> false
            }
        }
    }

    val pendingOutflowTotal = remember(filteredBills) {
        filteredBills.filter { !it.isPaid && isOutflow(it) }.sumOf { it.amount }
    }
    val pendingInflowTotal = remember(filteredBills) {
        filteredBills.filter { !it.isPaid && isInflow(it) }.sumOf { it.amount }
    }
    val pendingInternalTotal = remember(filteredBills) {
        filteredBills.filter { !it.isPaid && isInternal(it) }.sumOf { it.amount }
    }

    val overdueOutflowCount = remember(overdueOrActionNeeded) {
        overdueOrActionNeeded.count { isOutflow(it) }
    }

    val headingColor = TextDark
    val subtextColor = TextMuted
    val filterRowBg = Neutral100

    Column(modifier = Modifier.fillMaxSize()) {
        // 1. TOP HEADER
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Recurring Commitments",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = headingColor,
                    letterSpacing = (-0.3).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "AutoPay, Standing Orders & Sweeps",
                    fontSize = 11.sp,
                    color = subtextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.widthIn(max = 180.dp)
            ) {
                TextButton(
                    onClick = onAddAutoPay,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add AutoPay",
                        modifier = Modifier.size(15.dp),
                        tint = PrimaryAccent
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "Add AutoPay",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = PrimaryAccent
                    )
                }

                Spacer(modifier = Modifier.height(3.dp))

                val (badgeText, badgeBg, badgeTextCol) = remember(
                    activeMacroFilter,
                    pendingOutflowTotal,
                    pendingInflowTotal,
                    pendingInternalTotal,
                    overdueOutflowCount,
                    isDiscreetMode,
                    userProfile.currencySymbol,
                    AppThemeState.isPitchBlack,
                    AppThemeState.lightTheme
                ) {
                    val curr = userProfile.currencySymbol
                    when (activeMacroFilter) {
                        CommitmentMacroFilter.INFLOW -> {
                            val txt = if (isDiscreetMode) "•••• Expected" else "+$curr${String.format(Locale.US, "%,.0f", pendingInflowTotal)} Expected"
                            Triple(txt, Success100, Success700)
                        }
                        CommitmentMacroFilter.INTERNAL -> {
                            val txt = if (isDiscreetMode) "•••• Scheduled" else "⇄ $curr${String.format(Locale.US, "%,.0f", pendingInternalTotal)} Sweeps"
                            Triple(txt, TransferSoft, TransferTextOnSoft)
                        }
                        CommitmentMacroFilter.OUTFLOW -> {
                            if (overdueOutflowCount > 0) {
                                val txt = if (isDiscreetMode) "•••• Due ($overdueOutflowCount Overdue)" else "-$curr${String.format(Locale.US, "%,.0f", pendingOutflowTotal)} Due ($overdueOutflowCount Overdue)"
                                Triple(txt, Error100, Error700)
                            } else {
                                val txt = if (isDiscreetMode) "•••• Due" else "-$curr${String.format(Locale.US, "%,.0f", pendingOutflowTotal)} Due"
                                Triple(txt, Warning100, Warning700)
                            }
                        }
                        CommitmentMacroFilter.ALL -> {
                            if (overdueOutflowCount > 0) {
                                val txt = if (isDiscreetMode) "•••• Due ($overdueOutflowCount Overdue)" else "$curr${String.format(Locale.US, "%,.0f", pendingOutflowTotal)} Due ($overdueOutflowCount Overdue)"
                                Triple(txt, Error100, Error700)
                            } else {
                                val txt = if (isDiscreetMode) "•••• Pending" else "$curr${String.format(Locale.US, "%,.0f", pendingOutflowTotal)} Pending"
                                Triple(txt, Warning100, Warning700)
                            }
                        }
                    }
                }

                val animatedBadgeBg by animateColorAsState(
                    targetValue = badgeBg,
                    animationSpec = tween(260, easing = AppMotion.EmphasizedDecelerate),
                    label = "autoPayBadgeBg"
                )
                val animatedBadgeTextCol by animateColorAsState(
                    targetValue = badgeTextCol,
                    animationSpec = tween(260, easing = AppMotion.EmphasizedDecelerate),
                    label = "autoPayBadgeText"
                )

                Surface(
                    shape = AppShapes.pill,
                    color = animatedBadgeBg,
                    border = BorderStroke(0.6.dp, animatedBadgeTextCol.copy(alpha = 0.30f))
                ) {
                    AnimatedContent(
                        targetState = badgeText,
                        label = "autoPayBadgeTextAnim",
                        transitionSpec = { AppMotion.fadeThrough(220) }
                    ) { targetBadge ->
                        Text(
                            text = targetBadge,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = animatedBadgeTextCol,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp),
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 2. 4-WAY MACRO SWITCHER WITH SLIDING PILL
        AnimatedSegmentedBar(
            items = CommitmentMacroFilter.entries,
            selectedItem = activeMacroFilter,
            onSelect = { activeMacroFilter = it },
            labelProvider = { it.label },
            activeColorProvider = { filter ->
                when (filter) {
                    CommitmentMacroFilter.ALL -> PrimaryAccent
                    CommitmentMacroFilter.OUTFLOW -> Error500
                    CommitmentMacroFilter.INFLOW -> Success500
                    CommitmentMacroFilter.INTERNAL -> TransferAccent
                }
            },
            containerColor = filterRowBg,
            indicatorColor = PopupSurface,
            inactiveTextColor = subtextColor,
            containerShape = AppShapes.pill,
            indicatorShape = AppShapes.pill,
            containerPadding = 3.dp,
            itemVerticalPadding = 7.5.dp,
            fontSize = 11.5.sp
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 3. GROUPED LIST WITH DIRECTIONAL TRANSITION ON FILTER SWITCH
        AnimatedContent(
            targetState = activeMacroFilter,
            label = "autoPayFilterListTransition",
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            transitionSpec = {
                val fromIdx = CommitmentMacroFilter.entries.indexOf(initialState)
                val toIdx = CommitmentMacroFilter.entries.indexOf(targetState)
                AppMotion.directionalSlide(
                    isForward = toIdx >= fromIdx,
                    slideFraction = 0.14f,
                    durationMillis = 300
                )
            }
        ) { targetMacroFilter ->
            val targetFilteredBills = remember(uiState.fixedBills, targetMacroFilter, hideSettledCommitments) {
                uiState.fixedBills.filter { bill ->
                    val matchesSettledVisibility = !hideSettledCommitments || !bill.isPaid
                    val matchesMacro = when (targetMacroFilter) {
                        CommitmentMacroFilter.ALL -> true
                        CommitmentMacroFilter.OUTFLOW -> isOutflow(bill)
                        CommitmentMacroFilter.INFLOW -> isInflow(bill)
                        CommitmentMacroFilter.INTERNAL -> isInternal(bill)
                    }
                    matchesSettledVisibility && matchesMacro
                }
            }
            val targetOverdue = remember(targetFilteredBills, currentDayOfMonth, isCurrentMonth, isPastMonth) {
                targetFilteredBills.filter { bill ->
                    if (bill.isPaid) false
                    else when {
                        isPastMonth -> true
                        isCurrentMonth -> bill.dueDay != null && bill.dueDay <= currentDayOfMonth
                        else -> false
                    }
                }.sortedWith(compareBy({ it.dueDay ?: 0 }, { it.title.lowercase(Locale.ROOT) }))
            }
            val targetUpcoming = remember(targetFilteredBills, currentDayOfMonth, isCurrentMonth, isPastMonth) {
                targetFilteredBills.filter { bill ->
                    if (bill.isPaid) false
                    else when {
                        isPastMonth -> false
                        isCurrentMonth -> bill.dueDay == null || bill.dueDay > currentDayOfMonth
                        else -> true
                    }
                }.sortedWith(compareBy({ it.dueDay ?: 99 }, { it.title.lowercase(Locale.ROOT) }))
            }
            val targetSettled = remember(targetFilteredBills) {
                targetFilteredBills.filter { it.isPaid }
                    .sortedWith(compareBy({ it.dueDay ?: 99 }, { it.title.lowercase(Locale.ROOT) }))
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 2.dp, bottom = 140.dp)
            ) {
                if (targetFilteredBills.isEmpty()) {
                item(key = "empty_commitments") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 20.dp),
                        shape = AppShapes.card,
                        color = CardWhite,
                        border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.7f))
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(28.dp)
                                .fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val emptyTitle = when {
                                hideSettledCommitments && targetMacroFilter != CommitmentMacroFilter.ALL ->
                                    "No pending ${targetMacroFilter.label.lowercase(Locale.ROOT)} commitments"
                                hideSettledCommitments ->
                                    "No pending commitments in this filter"
                                targetMacroFilter != CommitmentMacroFilter.ALL ->
                                    "No ${targetMacroFilter.label.lowercase(Locale.ROOT)} commitments recorded"
                                else ->
                                    "No recurring commitments recorded"
                            }
                            Text(
                                text = emptyTitle,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextDark
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Try clearing active filters or add a new commitment",
                                fontSize = 11.5.sp,
                                color = TextMuted
                            )
                            if (activeMacroFilter != CommitmentMacroFilter.ALL || hideSettledCommitments) {
                                Spacer(modifier = Modifier.height(10.dp))
                                TextButton(onClick = {
                                    activeMacroFilter = CommitmentMacroFilter.ALL
                                    onResetFilters()
                                }) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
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
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = onAddAutoPay,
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
                                        text = "Add Commitment",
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
                // SECTION 1: ACTION NEEDED / OVERDUE
                if (targetOverdue.isNotEmpty()) {
                    item(key = "header_action_needed") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 6.dp, start = 2.dp, end = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "ACTION NEEDED",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Error700,
                                    letterSpacing = 0.6.sp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "• ${targetOverdue.size}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = subtextColor
                                )
                            }
                        }
                    }

                    item(key = "container_action_needed") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(if (AppThemeState.isPitchBlack) 0.dp else 2.dp, AppShapes.card),
                            shape = AppShapes.card,
                            color = CardWhite,
                            border = BorderStroke(0.9.dp, Error500.copy(alpha = 0.35f))
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                targetOverdue.forEachIndexed { index, bill ->
                                    key(bill.id) {
                                        AutoPayCommitmentRow(
                                            bill = bill,
                                            currencySymbol = userProfile.currencySymbol,
                                            isDiscreetMode = isDiscreetMode,
                                            isOutflow = isOutflow(bill),
                                            isInflow = isInflow(bill),
                                            currentDayOfMonth = currentDayOfMonth,
                                            isCurrentMonth = isCurrentMonth,
                                            isPastMonth = isPastMonth,
                                            onTap = { onTapBill(bill) },
                                            onEdit = { onEditBill(bill) },
                                            onDelete = { onDeleteBill(bill) },
                                            onSettle = {
                                                onSettleBill(bill, bill.amount, resolveMonthAnchorDateMillis(bill.year, bill.month, bill.dueDay ?: 1))
                                            }
                                        )
                                    }
                                    if (index < targetOverdue.lastIndex) {
                                        HorizontalDivider(
                                            color = BorderLight.copy(alpha = 0.5f),
                                            thickness = 0.6.dp,
                                            modifier = Modifier.padding(start = 54.dp, end = 14.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                }

                // SECTION 2: UPCOMING
                if (targetUpcoming.isNotEmpty()) {
                    item(key = "header_upcoming") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 6.dp, start = 2.dp, end = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "UPCOMING SCHEDULE",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = headingColor,
                                    letterSpacing = 0.6.sp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "• ${targetUpcoming.size}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = subtextColor
                                )
                            }
                        }
                    }

                    item(key = "container_upcoming") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(if (AppThemeState.isPitchBlack) 0.dp else 1.5.dp, AppShapes.card),
                            shape = AppShapes.card,
                            color = CardWhite,
                            border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.7f))
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                targetUpcoming.forEachIndexed { index, bill ->
                                    key(bill.id) {
                                        AutoPayCommitmentRow(
                                            bill = bill,
                                            currencySymbol = userProfile.currencySymbol,
                                            isDiscreetMode = isDiscreetMode,
                                            isOutflow = isOutflow(bill),
                                            isInflow = isInflow(bill),
                                            currentDayOfMonth = currentDayOfMonth,
                                            isCurrentMonth = isCurrentMonth,
                                            isPastMonth = isPastMonth,
                                            onTap = { onTapBill(bill) },
                                            onEdit = { onEditBill(bill) },
                                            onDelete = { onDeleteBill(bill) },
                                            onSettle = {
                                                onSettleBill(bill, bill.amount, resolveMonthAnchorDateMillis(bill.year, bill.month, bill.dueDay ?: 1))
                                            }
                                        )
                                    }
                                    if (index < targetUpcoming.lastIndex) {
                                        HorizontalDivider(
                                            color = BorderLight.copy(alpha = 0.5f),
                                            thickness = 0.6.dp,
                                            modifier = Modifier.padding(start = 54.dp, end = 14.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                }

                // SECTION 3: SETTLED & COMPLETED
                if (targetSettled.isNotEmpty() && !hideSettledCommitments) {
                    item(key = "header_settled") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(AppShapes.pill)
                                .clickable { isSettledSectionExpanded = !isSettledSectionExpanded }
                                .padding(vertical = 4.dp),
                            color = Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = Success700,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "SETTLED & COMPLETED",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Success700,
                                        letterSpacing = 0.5.sp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "• ${targetSettled.size}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = subtextColor
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (isSettledSectionExpanded) "Hide" else "Show",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = subtextColor
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Toggle Settled",
                                        tint = subtextColor,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .rotate(chevronRotation)
                                    )
                                }
                            }
                        }
                    }

                    item(key = "container_settled") {
                        AnimatedVisibility(
                            visible = isSettledSectionExpanded,
                            enter = expandVertically(tween(300, easing = AppMotion.EmphasizedDecelerate)) + fadeIn(tween(240)),
                            exit = shrinkVertically(tween(240, easing = AppMotion.EmphasizedDecelerate)) + fadeOut(tween(180))
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .shadow(if (AppThemeState.isPitchBlack) 0.dp else 1.dp, AppShapes.card),
                                    shape = AppShapes.card,
                                    color = CardWhite.copy(alpha = 0.92f),
                                    border = BorderStroke(0.7.dp, BorderLight.copy(alpha = 0.6f))
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        targetSettled.forEachIndexed { index, bill ->
                                            key(bill.id) {
                                                AutoPayCommitmentRow(
                                                    bill = bill,
                                                    currencySymbol = userProfile.currencySymbol,
                                                    isDiscreetMode = isDiscreetMode,
                                                    isOutflow = isOutflow(bill),
                                                    isInflow = isInflow(bill),
                                                    currentDayOfMonth = currentDayOfMonth,
                                                    isCurrentMonth = isCurrentMonth,
                                                    isPastMonth = isPastMonth,
                                                    onTap = { onTapBill(bill) },
                                                    onEdit = { onEditBill(bill) },
                                                    onDelete = { onDeleteBill(bill) },
                                                    onSettle = {
                                                        onSettleBill(bill, bill.amount, resolveMonthAnchorDateMillis(bill.year, bill.month, bill.dueDay ?: 1))
                                                    }
                                                )
                                            }
                                            if (index < targetSettled.lastIndex) {
                                                HorizontalDivider(
                                                    color = BorderLight.copy(alpha = 0.5f),
                                                    thickness = 0.6.dp,
                                                    modifier = Modifier.padding(start = 54.dp, end = 14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun AutoPayCommitmentRow(
    bill: FixedBillEntity,
    currencySymbol: String,
    isDiscreetMode: Boolean,
    isOutflow: Boolean,
    isInflow: Boolean,
    currentDayOfMonth: Int,
    isCurrentMonth: Boolean,
    isPastMonth: Boolean,
    onTap: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSettle: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val currentOnEdit by rememberUpdatedState(onEdit)
    val currentOnDelete by rememberUpdatedState(onDelete)

    var lastTargetValue by remember { mutableStateOf(SwipeToDismissBoxValue.Settled) }

    val dismissState = rememberSwipeToDismissBoxState(
        positionalThreshold = { totalDistance -> totalDistance * 0.35f },
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnEdit()
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnDelete()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    LaunchedEffect(dismissState.targetValue) {
        if (dismissState.targetValue != lastTargetValue && dismissState.targetValue != SwipeToDismissBoxValue.Settled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        lastTargetValue = dismissState.targetValue
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = !bill.isPaid,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val backgroundColor by animateColorAsState(
                targetValue = when (dismissState.targetValue) {
                    SwipeToDismissBoxValue.StartToEnd -> Primary600
                    SwipeToDismissBoxValue.EndToStart -> Error500
                    SwipeToDismissBoxValue.Settled -> Color.Transparent
                },
                animationSpec = tween(200),
                label = "swipeBg"
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(backgroundColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                if (direction == SwipeToDismissBoxValue.StartToEnd) {
                    val editInk = contrastOnColor(Primary600)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit", tint = editInk, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Edit", color = editInk, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                } else if (direction == SwipeToDismissBoxValue.EndToStart) {
                    val deleteInk = contrastOnColor(Error500)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "Delete", color = deleteInk, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = deleteInk, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    ) {
        val cleanTitle = remember(bill.title, bill.subcategory, bill.type) {
            val raw = bill.title.trim()
            val firstParen = raw.indexOf('(')
            val secondParen = if (firstParen >= 0) raw.indexOf('(', firstParen + 1) else -1
            val normalizedRawTitle = if (secondParen > firstParen) {
                raw.substring(0, secondParen).trim()
            } else {
                raw
            }
            formatEntryDisplayTitle(
                rawTitle = normalizedRawTitle,
                rawSubcategory = bill.subcategory,
                type = bill.type,
                fallbackTitle = "Commitment"
            )
        }

        val subline = remember(bill.category, bill.accountName, bill.toAccountName, bill.type) {
            val accountRoute = if (bill.type == TransactionType.TRANSFER && !bill.toAccountName.isNullOrBlank()) {
                "${bill.accountName} ➔ ${bill.toAccountName}"
            } else bill.accountName
            if (bill.category.isNotBlank() && accountRoute.isNotBlank()) {
                "${bill.category} • $accountRoute"
            } else bill.category.ifBlank { accountRoute }
        }

        val (statusText, statusBg, statusTint) = remember(
            bill.isPaid,
            bill.dueDay,
            currentDayOfMonth,
            isCurrentMonth,
            isPastMonth,
            isOutflow,
            isInflow,
            AppThemeState.isPitchBlack,
            AppThemeState.lightTheme
        ) {
            if (bill.isPaid) {
                Triple("Settled ✓", Success100, Success700)
            } else {
                val due = bill.dueDay
                when {
                    due == null -> Triple("Scheduled", Neutral100, TextMuted)
                    isPastMonth -> {
                        val dueOrd = formatOrdinalDay(due)
                        if (isInflow) Triple("Awaiting Deposit (Due $dueOrd)", SoftTealLight, SoftTealTextOnSoft)
                        else Triple("Overdue (Due $dueOrd)", Error100, Error700)
                    }
                    isCurrentMonth -> {
                        val dueOrd = formatOrdinalDay(due)
                        when {
                            due < currentDayOfMonth -> {
                                if (isInflow) Triple("Awaiting Deposit (Due $dueOrd)", SoftTealLight, SoftTealTextOnSoft)
                                else Triple("Overdue (Due $dueOrd)", Error100, Error700)
                            }
                            due == currentDayOfMonth -> Triple("Due Today", Warning100, Warning700)
                            due - currentDayOfMonth <= 3 -> Triple("Due in ${due - currentDayOfMonth}d", Warning100, Warning700)
                            else -> Triple("Due $dueOrd", Neutral100, TextMuted)
                        }
                    }
                    else -> {
                        // Future month
                        Triple("Scheduled (${formatOrdinalDay(due)})", Neutral100, TextMuted)
                    }
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .tactilePressScale(pressedScale = 0.985f)
                .semantics {
                    customActions = buildList {
                        if (!bill.isPaid) {
                            add(
                                CustomAccessibilityAction("Edit $cleanTitle") {
                                    currentOnEdit()
                                    true
                                }
                            )
                        }
                        add(
                            CustomAccessibilityAction("Delete $cleanTitle") {
                                currentOnDelete()
                                true
                            }
                        )
                    }
                }
                .clickable(onClick = onTap),
            color = CardWhite
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .then(
                            if (!bill.isPaid) {
                                Modifier.clickable(
                                    role = Role.Checkbox,
                                    onClickLabel = "Settle $cleanTitle"
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSettle()
                                }
                            } else {
                                Modifier.semantics(mergeDescendants = true) {
                                    role = Role.Checkbox
                                    contentDescription = "$cleanTitle settled"
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (bill.isPaid) Success500 else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        if (bill.isPaid) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Settled",
                                tint = contrastOnColor(Success500),
                                modifier = Modifier.size(15.dp)
                            )
                        } else {
                            Surface(
                                modifier = Modifier.size(22.dp),
                                shape = CircleShape,
                                color = Color.Transparent,
                                border = BorderStroke(1.5.dp, Neutral300)
                            ) {}
                        }
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.5.dp)
                ) {
                    Text(
                        text = cleanTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = if (bill.isPaid) TextDark.copy(alpha = 0.55f) else TextDark,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .basicMarquee(
                                iterations = 1,
                                delayMillis = 1500,
                                initialDelayMillis = 1500,
                                velocity = 30.dp
                            )
                    )

                    Text(
                        text = subline,
                        fontSize = 11.sp,
                        color = if (bill.isPaid) TextMuted.copy(alpha = 0.6f) else TextMuted,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .basicMarquee(
                                iterations = 1,
                                delayMillis = 2000,
                                initialDelayMillis = 2000,
                                velocity = 25.dp
                            )
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.Center
                ) {
                    val amountColor = when {
                        bill.isPaid -> TextDark.copy(alpha = 0.45f)
                        isInflow -> Success700
                        bill.type == TransactionType.ASSET -> SoftTeal
                        bill.type == TransactionType.TRANSFER -> PrimaryAccent
                        isPastMonth || (isCurrentMonth && bill.dueDay != null && bill.dueDay < currentDayOfMonth) -> Error700
                        else -> TextDark
                    }

                    Text(
                        text = if (isDiscreetMode) "••••" else "${if (isInflow) "+" else if (isOutflow) "-" else ""}$currencySymbol${String.format(Locale.US, "%,.0f", bill.amount)}",
                        fontWeight = FontWeight.Black,
                        fontSize = 14.5.sp,
                        color = amountColor,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )

                    Spacer(modifier = Modifier.height(3.dp))

                    Surface(
                        shape = AppShapes.pill,
                        color = statusBg,
                        border = BorderStroke(0.5.dp, statusTint.copy(alpha = 0.30f))
                    ) {
                        Text(
                            text = statusText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusTint,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
