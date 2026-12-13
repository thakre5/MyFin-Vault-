package com.example.myfin.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import com.example.myfin.data.FixedBillEntity
import com.example.myfin.data.TransactionEntity
import com.example.myfin.data.TransactionType
import com.example.myfin.data.TransferSubtype
import com.example.myfin.domain.AccountMabRadar
import com.example.myfin.ui.BudgetViewModel
import com.example.myfin.ui.components.*
import com.example.myfin.ui.theme.*
import com.example.myfin.ui.util.CurrencyFormatter
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

private val MONTH_NAMES = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

private sealed interface PendingPastMonthAction {
    data object OpenAddTransaction : PendingPastMonthAction
    data object OpenTransfer : PendingPastMonthAction
    data class OpenSettleBill(val bill: FixedBillEntity) : PendingPastMonthAction
    data class QuickSettleBill(val bill: FixedBillEntity, val dateMillis: Long) : PendingPastMonthAction
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MonthlyScreen(
    viewModel: BudgetViewModel,
    onOpenDrawer: () -> Unit,
    onNavigateToPlanner: () -> Unit = {},
    onNavigateToTaxonomy: () -> Unit = {},
    onNavigateToVaults: () -> Unit = {},
    onNavigateToAnalytics: () -> Unit = {},
    onNavigateToWealthLoans: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val uiState by viewModel.monthlyUiState.collectAsState()
    val userProfile by viewModel.userProfile.collectAsState()
    val filterCriteria by viewModel.filterCriteria.collectAsState()

    val pagerState = rememberPagerState(pageCount = { 3 })
    val (isDockVisible, scrollConnection) = rememberAutoScrollVisibilityConnection()
    val pageTitles = remember { listOf("Summary", "Ledger", "AutoPay") }
    val snackbarHostState = remember { SnackbarHostState() }

    val requestedMonthlyTab by viewModel.requestedMonthlyTab.collectAsState()
    LaunchedEffect(requestedMonthlyTab) {
        requestedMonthlyTab?.let { targetTab ->
            pagerState.animateScrollToPage(targetTab.coerceIn(0, 2))
            viewModel.clearRequestedMonthlyTab()
        }
    }

    val isDiscreetMode by viewModel.isDiscreetMode.collectAsState()
    val cashflowTwin by viewModel.cashflowTwinProjection.collectAsState()
    val corporateClaims by viewModel.corporateClaims.collectAsState()
    val smartPresets by viewModel.smartContextPresets.collectAsState()
    val requestedQuickLog by viewModel.requestedQuickLog.collectAsState()

    var showDigitalTwinSheet by remember { mutableStateOf(false) }
    var showPaydayRitualSheet by remember { mutableStateOf(false) }
    var showCorporateCommandSheet by remember { mutableStateOf(false) }

    var showStsInfoSheet by remember { mutableStateOf(false) }
    var showThreePillarInfoSheet by remember { mutableStateOf(false) }
    var showFortressInfoSheet by remember { mutableStateOf(false) }
    var balanceFlowMode by remember { mutableStateOf<Int?>(null) }
    var dismissedWaterfallMonth by remember { mutableIntStateOf(0) }
    var dismissedSweepMonth by remember { mutableIntStateOf(0) }

    var showAddSheet by remember { mutableStateOf(false) }
    var showTransferSheet by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showMonthPicker by remember { mutableStateOf(false) }

    var hideSettledCommitments by remember { mutableStateOf(false) }

    var viewingTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var editingTx by remember { mutableStateOf<TransactionEntity?>(null) }

    LaunchedEffect(requestedQuickLog) {
        if (requestedQuickLog) {
            editingTx = null
            showAddSheet = true
            viewModel.clearRequestedQuickLog()
        }
    }
    var showAddFixedBill by remember { mutableStateOf(false) }
    var editingFixedBill by remember { mutableStateOf<FixedBillEntity?>(null) }

    var transactionToDelete by remember { mutableStateOf<TransactionEntity?>(null) }
    var billToDelete by remember { mutableStateOf<FixedBillEntity?>(null) }
    var billToRevert by remember { mutableStateOf<FixedBillEntity?>(null) }
    var settlingFixedBill by remember { mutableStateOf<FixedBillEntity?>(null) }
    var blockedFutureActionLabel by remember { mutableStateOf<String?>(null) }
    var pendingPastMonthAction by remember { mutableStateOf<PendingPastMonthAction?>(null) }

    val activeAccounts = remember(uiState.activeAccounts, uiState.accounts) {
        uiState.activeAccounts.ifEmpty { uiState.accounts.filter { !it.isArchived } }
    }
    val accountsList = remember(activeAccounts) {
        activeAccounts.map { it.accountName }
    }
    val categoryNamesList = remember(uiState.masterCategories) {
        uiState.masterCategories.map { it.name }.distinct()
    }

    val operatingAccountName = remember(activeAccounts) {
        activeAccounts.firstOrNull { it.accountType.equals("Operating", ignoreCase = true) }?.accountName
            ?: activeAccounts.firstOrNull()?.accountName ?: "PRIMARY BANK"
    }
    val commitmentsAccountName = remember(activeAccounts) {
        activeAccounts.firstOrNull { it.accountType.equals("Commitments", ignoreCase = true) }?.accountName
            ?: activeAccounts.getOrNull(1)?.accountName ?: "SECONDARY BANK"
    }
    val fortressAccountName = remember(activeAccounts) {
        activeAccounts.firstOrNull { it.accountType.equals("Fortress", ignoreCase = true) }?.accountName
            ?: activeAccounts.getOrNull(2)?.accountName ?: "TERTIARY BANK"
    }

    val todayCal = remember(uiState.selectedMonth, uiState.selectedYear) { Calendar.getInstance() }
    val sysYear = todayCal.get(Calendar.YEAR)
    val sysMonth = todayCal.get(Calendar.MONTH) + 1
    val isCurrentMonth = uiState.selectedYear == sysYear && uiState.selectedMonth == sysMonth
    val isPastMonth = (uiState.selectedYear < sysYear) ||
            (uiState.selectedYear == sysYear && uiState.selectedMonth < sysMonth)
    val isFutureMonth = isYearMonthFuture(uiState.selectedYear, uiState.selectedMonth, todayCal)
    val viewedMonthAnchorDateMillis = remember(uiState.selectedYear, uiState.selectedMonth, isCurrentMonth) {
        if (isCurrentMonth) null else resolveMonthAnchorDateMillis(uiState.selectedYear, uiState.selectedMonth)
    }

    val isLedgerTab = pagerState.currentPage == 1
    val isPitchBlack = AppThemeState.isPitchBlack
    val deckBackground = LedgerCockpitSurface

    // Dynamic OS Status Bar Contrast Adapter
    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(isLedgerTab, isPitchBlack) {
            val window = (view.context as? Activity)?.window
            val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }

            // Dark deck or global Pitch Black AMOLED -> white icons (false); Light canvas -> dark icons (true)
            insetsController?.isAppearanceLightStatusBars = !(isLedgerTab || isPitchBlack)

            onDispose {
                insetsController?.isAppearanceLightStatusBars = !AppThemeState.isPitchBlack
            }
        }
    }

    val topBarBg by animateColorAsState(
        targetValue = if (isLedgerTab) deckBackground else CanvasLight,
        animationSpec = tween(220),
        label = "topBarBg"
    )
    val topBarContentColor by animateColorAsState(
        targetValue = if (isLedgerTab) Color.White else TextDark,
        animationSpec = tween(220),
        label = "topBarContentColor"
    )

    fun notifyAutoPaySettledWithUndo(
        settledBill: FixedBillEntity,
        settledAmount: Double,
        settledDateMillis: Long,
        updatedSalaryBaseline: Boolean,
        previousSalaryBaseline: Double
    ) {
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val cleanName = settledBill.title.ifBlank { settledBill.subcategory }.ifBlank { "Commitment" }
            val result = snackbarHostState.showSnackbar(
                message = "Settled \"$cleanName\"",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.toggleFixedBillPaid(
                    bill = settledBill.copy(isPaid = true, amount = settledAmount),
                    customAmount = settledAmount,
                    customDateMillis = settledDateMillis,
                    updateSalaryBaseline = false
                )
                if (updatedSalaryBaseline && previousSalaryBaseline > 0.0) {
                    viewModel.saveUserProfile(
                        userProfile.copy(id = 1, baseMonthlyIncome = previousSalaryBaseline),
                        syncBaseSalaryAutoPay = true
                    )
                }
            }
        }
    }

    val performPastAction: (PendingPastMonthAction) -> Unit = { action ->
        when (action) {
            PendingPastMonthAction.OpenAddTransaction -> {
                editingTx = null
                showAddSheet = true
            }
            PendingPastMonthAction.OpenTransfer -> {
                showTransferSheet = true
            }
            is PendingPastMonthAction.OpenSettleBill -> {
                settlingFixedBill = action.bill
            }
            is PendingPastMonthAction.QuickSettleBill -> {
                val prevSalary = userProfile.baseMonthlyIncome
                viewModel.toggleFixedBillPaid(
                    bill = action.bill,
                    customAmount = action.bill.amount,
                    customDateMillis = action.dateMillis
                )
                notifyAutoPaySettledWithUndo(action.bill, action.bill.amount, action.dateMillis, false, prevSalary)
            }
        }
    }

    val requestOpenAddSheet: () -> Unit = {
        when {
            isFutureMonth -> blockedFutureActionLabel = "log a new transaction"
            isPastMonth -> pendingPastMonthAction = PendingPastMonthAction.OpenAddTransaction
            else -> performPastAction(PendingPastMonthAction.OpenAddTransaction)
        }
    }

    val requestOpenTransferSheet: () -> Unit = {
        when {
            isFutureMonth -> blockedFutureActionLabel = "record a vault transfer"
            isPastMonth -> pendingPastMonthAction = PendingPastMonthAction.OpenTransfer
            else -> performPastAction(PendingPastMonthAction.OpenTransfer)
        }
    }

    val requestTapUnpaidBill: (FixedBillEntity) -> Unit = { bill ->
        when {
            isFutureMonth -> blockedFutureActionLabel = "settle an AutoPay commitment"
            isPastMonth -> pendingPastMonthAction = PendingPastMonthAction.OpenSettleBill(bill)
            else -> performPastAction(PendingPastMonthAction.OpenSettleBill(bill))
        }
    }

    val requestQuickSettleBill: (FixedBillEntity, Long) -> Unit = { bill, dateMillis ->
        val effectiveDate = if (isPastMonth) {
            resolveMonthAnchorDateMillis(bill.year, bill.month, bill.dueDay ?: 1)
        } else {
            dateMillis
        }
        when {
            isFutureMonth || isDateMillisInFutureMonth(effectiveDate) -> {
                blockedFutureActionLabel = "settle an AutoPay commitment"
            }
            isPastMonth -> {
                pendingPastMonthAction = PendingPastMonthAction.QuickSettleBill(bill, effectiveDate)
            }
            else -> {
                val prevSalary = userProfile.baseMonthlyIncome
                viewModel.toggleFixedBillPaid(
                    bill = bill,
                    customAmount = bill.amount,
                    customDateMillis = effectiveDate
                )
                notifyAutoPaySettledWithUndo(bill, bill.amount, effectiveDate, false, prevSalary)
            }
        }
    }

    val latestRequestAdd by rememberUpdatedState(requestOpenAddSheet)
    val latestRequestTransfer by rememberUpdatedState(requestOpenTransferSheet)

    val fabActions = remember {
        listOf(
            DockFabAction(
                icon = Icons.Default.Add,
                label = "Add Entry",
                onClick = { latestRequestAdd() }
            ),
            DockFabAction(
                icon = Icons.Default.SyncAlt,
                label = "Transfer",
                onClick = { latestRequestTransfer() }
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasLight)
            .nestedScroll(scrollConnection)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. PINNED TOP BAR
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(2f)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(topBarBg)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                ) {
                    IconButton(
                        onClick = onOpenDrawer,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = "Drawer / Navigation",
                            tint = topBarContentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .defaultMinSize(minHeight = 44.dp)
                            .clip(AppShapes.pill)
                            .clickable { showMonthPicker = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = AppShapes.pill,
                            color = if (isLedgerTab) Color.White.copy(alpha = 0.10f) else CardWhite,
                            border = BorderStroke(
                                0.8.dp,
                                if (isLedgerTab) Color.White.copy(alpha = 0.18f) else BorderLight
                            ),
                            shadowElevation = if (isLedgerTab || isPitchBlack) 0.dp else 1.5.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${MONTH_NAMES[(uiState.selectedMonth - 1).coerceIn(0, 11)]} ${uiState.selectedYear}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = topBarContentColor
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Icon(
                                    Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                    tint = if (isLedgerTab) Primary300 else PrimaryAccent,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.align(Alignment.CenterEnd),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AnimatedVisibility(
                            visible = pagerState.currentPage == 2,
                            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.85f, animationSpec = tween(180)),
                            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.85f, animationSpec = tween(150))
                        ) {
                            IconButton(
                                onClick = { hideSettledCommitments = !hideSettledCommitments },
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) {
                                Icon(
                                    imageVector = if (hideSettledCommitments) Icons.Default.CheckCircle else Icons.Default.CheckCircleOutline,
                                    contentDescription = "Toggle Settled Visibility",
                                    tint = if (hideSettledCommitments) PrimaryAccent else if (isLedgerTab) Neutral400 else TextMuted,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.toggleDiscreetMode()
                            },
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        ) {
                            Icon(
                                imageVector = if (isDiscreetMode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle Balance Privacy",
                                tint = if (isLedgerTab) Color.White else if (isDiscreetMode) PrimaryAccent else TextMuted,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            // 2. HORIZONTAL PAGER (Summary | Ledger | AutoPay)
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                when (page) {
                    0 -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(CanvasLight)
                            .padding(horizontal = 20.dp)
                    ) {
                        MonthlySummaryTab(
                            viewModel = viewModel,
                            uiState = uiState,
                            userProfile = userProfile,
                            filterCriteria = filterCriteria,
                            isDiscreetMode = isDiscreetMode,
                            isCurrentMonth = isCurrentMonth,
                            isPastMonth = isPastMonth,
                            dismissedWaterfallMonth = dismissedWaterfallMonth,
                            dismissedSweepMonth = dismissedSweepMonth,
                            operatingAccountName = operatingAccountName,
                            commitmentsAccountName = commitmentsAccountName,
                            fortressAccountName = fortressAccountName,
                            onOpenStsInfo = { showStsInfoSheet = true },
                            onOpenThreePillarInfo = { showThreePillarInfoSheet = true },
                            onOpenFortressInfo = { showFortressInfoSheet = true },
                            onOpenBalanceFlowInfo = { mode -> balanceFlowMode = mode },
                            onOpenTransferSheet = requestOpenTransferSheet,
                            onDismissWaterfall = { dismissedWaterfallMonth = uiState.selectedYear * 12 + uiState.selectedMonth },
                            onDismissSweep = { dismissedSweepMonth = uiState.selectedYear * 12 + uiState.selectedMonth },
                            onNavigateToLedgerWithFilter = { type ->
                                coroutineScope.launch {
                                    viewModel.updateFilter(
                                        types = setOf(type),
                                        account = filterCriteria.account,
                                        start = filterCriteria.startDate,
                                        end = filterCriteria.endDate,
                                        category = filterCriteria.category,
                                        minAmount = filterCriteria.minAmount,
                                        maxAmount = filterCriteria.maxAmount
                                    )
                                    pagerState.animateScrollToPage(1)
                                }
                            },
                            onNavigateToCommitments = {
                                coroutineScope.launch { pagerState.animateScrollToPage(2) }
                            },
                            onNavigateToPlanner = onNavigateToPlanner,
                            onNavigateToWealthLoans = onNavigateToWealthLoans,
                            onOpenDrawer = onOpenDrawer,
                            onOpenAddSheet = requestOpenAddSheet,
                            cashflowTwin = cashflowTwin,
                            onOpenDigitalTwin = { showDigitalTwinSheet = true },
                            onOpenPaydayRitual = { showPaydayRitualSheet = true },
                            onOpenCorporateCommand = { showCorporateCommandSheet = true },
                            onDefendMab = { _: AccountMabRadar -> requestOpenTransferSheet() }
                        )
                    }

                    1 -> MonthlyLedgerTab(
                        viewModel = viewModel,
                        uiState = uiState,
                        userProfile = userProfile,
                        filterCriteria = filterCriteria,
                        accountsList = accountsList,
                        isDiscreetMode = isDiscreetMode,
                        onOpenFilterSheet = { showFilterSheet = true },
                        onViewTx = { viewingTx = it },
                        onEditTx = { editingTx = it; showAddSheet = true },
                        onDeleteTx = { transactionToDelete = it },
                        onAddTx = requestOpenAddSheet
                    )

                    2 -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(CanvasLight)
                            .padding(horizontal = 20.dp)
                    ) {
                        MonthlyAutoPayTab(
                            uiState = uiState,
                            userProfile = userProfile,
                            isDiscreetMode = isDiscreetMode,
                            isCurrentMonth = isCurrentMonth,
                            isPastMonth = isPastMonth,
                            hideSettledCommitments = hideSettledCommitments,
                            onResetFilters = { hideSettledCommitments = false },
                            onAddAutoPay = { showAddFixedBill = true },
                            onTapBill = { bill ->
                                if (!bill.isPaid) requestTapUnpaidBill(bill) else billToRevert = bill
                            },
                            onEditBill = { bill ->
                                if (bill.isPaid) {
                                    Toast.makeText(context, "Cannot edit settled commitment. Tap card to revert to Unpaid first.", Toast.LENGTH_LONG).show()
                                } else {
                                    editingFixedBill = bill
                                }
                            },
                            onDeleteBill = { billToDelete = it },
                            onSettleBill = { bill, _, dateMillis ->
                                requestQuickSettleBill(bill, dateMillis)
                            }
                        )
                    }
                }
            }
        }

        // 3. FLOATING PAGER INDICATOR PILL
        FloatingPagerIndicator(
            pagerState = pagerState,
            pageTitles = pageTitles,
            isVisible = isDockVisible.value,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 22.dp, bottom = 78.dp)
                .zIndex(3.5f)
        )

        // 4. FLOATING BOTTOM NAVIGATION DOCK WITH FAB
        AppBottomDock(
            currentSelection = NavigationTarget.MONTHLY_VIEW,
            onSelectTarget = { target ->
                when (target) {
                    NavigationTarget.BUDGET_PLANNER -> onNavigateToPlanner()
                    NavigationTarget.VAULT_ACCOUNTS -> onNavigateToVaults()
                    NavigationTarget.REPORTS_ANALYTICS -> onNavigateToAnalytics()
                    NavigationTarget.DATA_SET -> onNavigateToTaxonomy()
                    NavigationTarget.MONTHLY_VIEW -> {}
                    else -> {}
                }
            },
            fabActions = fabActions,
            isVisible = isDockVisible.value,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(4f)
        )

        // 4.5. IN-APP UNDO SNACKBAR HOST
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 128.dp)
                .zIndex(5f)
        )

        // 5. MODALS, SHEETS & CONFIRMATION DIALOGS
        viewingTx?.let { tx ->
            TransactionDetailBottomSheet(
                transaction = tx,
                currencySymbol = userProfile.currencySymbol,
                isDiscreet = isDiscreetMode,
                onDismiss = { viewingTx = null },
                onEdit = {
                    viewingTx = null
                    editingTx = it
                    showAddSheet = true
                },
                onDelete = {
                    viewingTx = null
                    transactionToDelete = it
                },
                onToggleSettled = { txId, settled ->
                    viewModel.toggleTransactionSettled(txId, settled)
                }
            )
        }

        transactionToDelete?.let { tx ->
            DeleteTransactionConfirmDialog(
                tx = tx,
                currencySymbol = userProfile.currencySymbol,
                isDiscreet = isDiscreetMode,
                onConfirm = {
                    val deletedTx = tx
                    viewModel.deleteTransaction(deletedTx)
                    transactionToDelete = null
                    coroutineScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        val result = snackbarHostState.showSnackbar(
                            message = "Deleted \"${deletedTx.title}\"",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Short
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            viewModel.restoreDeletedTransaction(deletedTx)
                        }
                    }
                },
                onDismiss = { transactionToDelete = null }
            )
        }

        billToDelete?.let { bill ->
            DeleteFixedBillConfirmDialog(
                bill = bill,
                onConfirm = {
                    viewModel.deleteFixedBill(bill)
                    billToDelete = null
                },
                onDismiss = { billToDelete = null }
            )
        }

        billToRevert?.let { bill ->
            RevertFixedBillConfirmDialog(
                bill = bill,
                onConfirm = {
                    viewModel.toggleFixedBillPaid(bill)
                    billToRevert = null
                },
                onDismiss = { billToRevert = null }
            )
        }

        settlingFixedBill?.let { bill ->
            SettleFixedBillDialog(
                bill = bill,
                activeAccounts = activeAccounts,
                currencySymbol = userProfile.currencySymbol,
                onCheckVariance = viewModel::checkBillVariance,
                onDismiss = { settlingFixedBill = null },
                onConfirm = { amt, dateMillis, updateSalaryBaseline ->
                    val prevSalary = userProfile.baseMonthlyIncome
                    viewModel.toggleFixedBillPaid(
                        bill = bill,
                        customAmount = amt,
                        customDateMillis = dateMillis,
                        updateSalaryBaseline = updateSalaryBaseline
                    )
                    settlingFixedBill = null
                    notifyAutoPaySettledWithUndo(bill, amt, dateMillis, updateSalaryBaseline, prevSalary)
                }
            )
        }

        if (showTransferSheet) {
            val accountTypesMap = remember(activeAccounts) {
                activeAccounts.associate { it.accountName to it.accountType }
            }
            AccountTransferDialog(
                accounts = accountsList,
                accountTypes = accountTypesMap,
                currencySymbol = userProfile.currencySymbol,
                initialDateMillis = viewedMonthAnchorDateMillis,
                onDismiss = { showTransferSheet = false },
                onTransfer = { from, to, amount, note, subtype, date, isRecurring, dueDay ->
                    if (isDateMillisInFutureMonth(date)) {
                        showTransferSheet = false
                        blockedFutureActionLabel = "record a vault transfer"
                        return@AccountTransferDialog
                    }
                    val amtLabel = CurrencyFormatter.format(
                        amount = amount,
                        currencySymbol = userProfile.currencySymbol,
                        decimals = 2,
                        isDiscreet = isDiscreetMode
                    )
                    if (isRecurring) {
                        viewModel.addFixedBill(
                            title = note.ifBlank { "Vault Transfer ($from \u2794 $to)" },
                            amount = amount,
                            category = "Transfer",
                            subcategory = subtype.name,
                            account = from,
                            toAccount = to,
                            type = TransactionType.TRANSFER,
                            dueDay = dueDay,
                            isPaid = true,
                            paidDateMillis = date
                        )
                        Toast.makeText(context, "Saved as recurring sweep & transferred $amtLabel", Toast.LENGTH_SHORT).show()
                    } else {
                        viewModel.executeInstantTransfer(
                            fromAccount = from,
                            toAccount = to,
                            amount = amount,
                            note = note,
                            subtype = subtype,
                            date = date
                        )
                        val cal = Calendar.getInstance().apply { timeInMillis = date }
                        val txMonth = cal.get(Calendar.MONTH) + 1
                        val txYear = cal.get(Calendar.YEAR)
                        val isOtherMonth = txMonth != uiState.selectedMonth || txYear != uiState.selectedYear
                        if (isOtherMonth) {
                            coroutineScope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val res = snackbarHostState.showSnackbar(
                                    message = "Transferred $amtLabel in ${MONTH_NAMES[(txMonth - 1).coerceIn(0, 11)]} $txYear",
                                    actionLabel = "View",
                                    duration = SnackbarDuration.Short
                                )
                                if (res == SnackbarResult.ActionPerformed) {
                                    viewModel.setSelectedMonth(txMonth, txYear)
                                    pagerState.animateScrollToPage(1)
                                }
                            }
                        } else {
                            Toast.makeText(context, "Transferred $amtLabel to $to", Toast.LENGTH_SHORT).show()
                        }
                    }
                    showTransferSheet = false
                    val calAfter = Calendar.getInstance().apply { timeInMillis = date }
                    if (!isRecurring &&
                        calAfter.get(Calendar.MONTH) + 1 == uiState.selectedMonth &&
                        calAfter.get(Calendar.YEAR) == uiState.selectedYear &&
                        pagerState.currentPage != 1
                    ) {
                        coroutineScope.launch { pagerState.animateScrollToPage(1) }
                    }
                }
            )
        }

        if (showMonthPicker) {
            MonthYearPickerDialog(
                selectedYear = uiState.selectedYear,
                selectedMonth = uiState.selectedMonth,
                onSelectYear = { viewModel.selectYear(it) },
                onSelectMonth = {
                    viewModel.selectMonth(it)
                    showMonthPicker = false
                },
                onDismiss = { showMonthPicker = false }
            )
        }

        if (showFilterSheet) {
            FilterBottomSheet(
                currentFilter = filterCriteria,
                accountList = accountsList,
                categoryList = categoryNamesList,
                masterCategories = uiState.masterCategories,
                currencySymbol = userProfile.currencySymbol,
                onDismiss = { showFilterSheet = false },
                onApply = { types, acc, start, end ->
                    viewModel.updateFilter(types, acc, start, end)
                },
                onApplyEnhanced = { types, acc, start, end, category, minAmt, maxAmt ->
                    viewModel.updateFilter(
                        types = types,
                        account = acc,
                        start = start,
                        end = end,
                        category = category,
                        minAmount = minAmt,
                        maxAmount = maxAmt
                    )
                },
                onReset = {
                    viewModel.resetFilters()
                }
            )
        }

        if (showAddSheet) {
            AddTransactionBottomSheet(
                editingTransaction = editingTx,
                initialDateMillis = if (editingTx == null) viewedMonthAnchorDateMillis else null,
                currencySymbol = userProfile.currencySymbol,
                accountList = accountsList,
                masterCategories = uiState.masterCategories,
                masterSubcategories = uiState.masterSubcategories,
                smartPresets = smartPresets,
                onSearchMerchants = viewModel::getMerchantSuggestions,
                onDismiss = {
                    showAddSheet = false
                    editingTx = null
                },
                onSave = { id, title, amount, category, subcat, acc, toAcc, type, date, isRecurring, dueDay ->
                    if (isDateMillisInFutureMonth(date)) {
                        showAddSheet = false
                        editingTx = null
                        blockedFutureActionLabel = "log a transaction"
                        return@AddTransactionBottomSheet
                    }
                    val resolvedSubtype = if (type == TransactionType.TRANSFER) {
                        try {
                            TransferSubtype.valueOf(subcat)
                        } catch (_: Exception) {
                            TransferSubtype.NONE
                        }
                    } else TransferSubtype.NONE

                    val existingLinkedBillId = editingTx?.linkedFixedBillId

                    val cal = Calendar.getInstance().apply { timeInMillis = date }
                    val txMonth = cal.get(Calendar.MONTH) + 1
                    val txYear = cal.get(Calendar.YEAR)
                    val isOtherMonth = txMonth != uiState.selectedMonth || txYear != uiState.selectedYear

                    if (isRecurring && existingLinkedBillId == null) {
                        // If converting an existing unlinked transaction into a recurring commitment, remove the unlinked copy first
                        editingTx?.let { oldTx ->
                            if (id != 0L) viewModel.deleteTransaction(oldTx)
                        }
                        viewModel.addFixedBill(
                            title = title,
                            amount = amount,
                            category = category,
                            subcategory = subcat,
                            account = acc,
                            toAccount = toAcc,
                            type = type,
                            dueDay = dueDay,
                            isPaid = true,
                            paidDateMillis = date
                        )
                        if (!isOtherMonth) {
                            Toast.makeText(context, "Saved as recurring AutoPay commitment & settled", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        viewModel.saveTransaction(
                            id = id,
                            title = title,
                            amount = amount,
                            category = category,
                            subcategory = subcat,
                            accountName = acc,
                            type = type,
                            date = date,
                            toAccountName = if (type == TransactionType.TRANSFER) toAcc ?: editingTx?.toAccountName else null,
                            transferSubtype = resolvedSubtype
                        )
                    }

                    showAddSheet = false
                    editingTx = null
                    if (isOtherMonth) {
                        coroutineScope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            val msg = if (isRecurring && existingLinkedBillId == null) {
                                "Saved AutoPay & logged to ${MONTH_NAMES[(txMonth - 1).coerceIn(0, 11)]} $txYear ledger"
                            } else {
                                "Logged to ${MONTH_NAMES[(txMonth - 1).coerceIn(0, 11)]} $txYear ledger"
                            }
                            val res = snackbarHostState.showSnackbar(
                                message = msg,
                                actionLabel = "View",
                                duration = SnackbarDuration.Short
                            )
                            if (res == SnackbarResult.ActionPerformed) {
                                viewModel.setSelectedMonth(txMonth, txYear)
                                pagerState.animateScrollToPage(1)
                            }
                        }
                    } else if (pagerState.currentPage != 1) {
                        coroutineScope.launch { pagerState.animateScrollToPage(1) }
                    }
                }
            )
        }

        if (showAddFixedBill) {
            AddEditFixedBillDialog(
                viewedMonth = uiState.selectedMonth,
                viewedYear = uiState.selectedYear,
                isFutureMonth = isFutureMonth,
                currencySymbol = userProfile.currencySymbol,
                accountList = accountsList,
                masterCategories = uiState.masterCategories,
                masterSubcategories = uiState.masterSubcategories,
                onAddNewCategory = { name, type -> viewModel.addCategory(name, type) },
                onAddNewSubcategory = { parent, name, type -> viewModel.addSubcategory(parent, name, type) },
                onDismiss = { showAddFixedBill = false },
                onSave = { title, amt, cat, subcat, acc, toAcc, type, dueDay, isPaid, paidDate ->
                    if (isPaid && (isFutureMonth || isDateMillisInFutureMonth(paidDate))) {
                        showAddFixedBill = false
                        blockedFutureActionLabel = "settle an AutoPay commitment"
                        return@AddEditFixedBillDialog
                    }
                    viewModel.addFixedBill(title, amt, cat, subcat, acc, toAcc, type, dueDay, isPaid, paidDate)
                    if (isPaid) {
                        val cal = Calendar.getInstance().apply { timeInMillis = paidDate }
                        val txMonth = cal.get(Calendar.MONTH) + 1
                        val txYear = cal.get(Calendar.YEAR)
                        if (txMonth != uiState.selectedMonth || txYear != uiState.selectedYear) {
                            Toast.makeText(context, "Settled in ${MONTH_NAMES[(txMonth - 1).coerceIn(0, 11)]} $txYear ledger", Toast.LENGTH_SHORT).show()
                        }
                    }
                    showAddFixedBill = false
                }
            )
        }

        editingFixedBill?.let { bill ->
            AddEditFixedBillDialog(
                initialBill = bill,
                viewedMonth = uiState.selectedMonth,
                viewedYear = uiState.selectedYear,
                isFutureMonth = isFutureMonth,
                currencySymbol = userProfile.currencySymbol,
                accountList = accountsList,
                masterCategories = uiState.masterCategories,
                masterSubcategories = uiState.masterSubcategories,
                onAddNewCategory = { name, type -> viewModel.addCategory(name, type) },
                onAddNewSubcategory = { parent, name, type -> viewModel.addSubcategory(parent, name, type) },
                onDismiss = { editingFixedBill = null },
                onSave = { title, amt, cat, subcat, acc, toAcc, type, dueDay, isPaid, paidDate ->
                    if (isPaid && !bill.isPaid && (isFutureMonth || isDateMillisInFutureMonth(paidDate))) {
                        editingFixedBill = null
                        blockedFutureActionLabel = "settle an AutoPay commitment"
                        return@AddEditFixedBillDialog
                    }
                    viewModel.updateFixedBill(
                        id = bill.id,
                        title = title,
                        amount = amt,
                        category = cat,
                        subcategory = subcat,
                        account = acc,
                        toAccount = toAcc,
                        type = type,
                        dueDay = dueDay,
                        targetIsPaid = isPaid,
                        paidDateMillis = paidDate
                    )
                    editingFixedBill = null
                }
            )
        }

        blockedFutureActionLabel?.let { actionLabel ->
            FutureMonthBlockedDialog(
                targetMonthName = MONTH_NAMES[(uiState.selectedMonth - 1).coerceIn(0, 11)],
                targetYear = uiState.selectedYear,
                actionLabel = actionLabel,
                onSwitchToCurrentMonth = {
                    val now = Calendar.getInstance()
                    viewModel.setSelectedMonth(
                        month = now.get(Calendar.MONTH) + 1,
                        year = now.get(Calendar.YEAR)
                    )
                    blockedFutureActionLabel = null
                },
                onDismiss = { blockedFutureActionLabel = null }
            )
        }

        pendingPastMonthAction?.let { pendingAction ->
            val actionDesc = when (pendingAction) {
                PendingPastMonthAction.OpenAddTransaction -> "log a transaction"
                PendingPastMonthAction.OpenTransfer -> "record a vault transfer"
                is PendingPastMonthAction.OpenSettleBill,
                is PendingPastMonthAction.QuickSettleBill -> "settle an AutoPay commitment"
            }
            PastMonthConfirmDialog(
                targetMonthName = MONTH_NAMES[(uiState.selectedMonth - 1).coerceIn(0, 11)],
                targetYear = uiState.selectedYear,
                actionDescription = actionDesc,
                onConfirm = {
                    val toRun = pendingAction
                    pendingPastMonthAction = null
                    performPastAction(toRun)
                },
                onDismiss = { pendingPastMonthAction = null }
            )
        }

        if (showStsInfoSheet) {
            SafeToSpendInfoBottomSheet(
                uiState = uiState,
                userProfile = userProfile,
                isDiscreet = isDiscreetMode,
                onDismiss = { showStsInfoSheet = false }
            )
        }

        if (showThreePillarInfoSheet) {
            ThreePillarInfoBottomSheet(
                uiState = uiState,
                userProfile = userProfile,
                isDiscreet = isDiscreetMode,
                onDismiss = { showThreePillarInfoSheet = false }
            )
        }

        if (showFortressInfoSheet) {
            FortressInfoBottomSheet(
                uiState = uiState,
                userProfile = userProfile,
                isDiscreet = isDiscreetMode,
                onDismiss = { showFortressInfoSheet = false }
            )
        }

        balanceFlowMode?.let { mode ->
            BalanceFlowInfoBottomSheet(
                uiState = uiState,
                userProfile = userProfile,
                initialMode = mode,
                isDiscreet = isDiscreetMode,
                onDismiss = { balanceFlowMode = null }
            )
        }

        if (showDigitalTwinSheet) {
            CashflowDigitalTwinSheet(
                projection = cashflowTwin,
                userProfile = userProfile,
                currencySymbol = userProfile.currencySymbol,
                isDiscreet = isDiscreetMode,
                onDefendMab = { _ ->
                    showDigitalTwinSheet = false
                    requestOpenTransferSheet()
                },
                onSavePayCycle = { mode, baseline ->
                    viewModel.updatePayCycleConfig(mode, baseline)
                },
                onDismiss = { showDigitalTwinSheet = false }
            )
        }

        if (showPaydayRitualSheet && uiState.paydaySuggestion != null) {
            PaydayRitualBottomSheet(
                plan = uiState.paydaySuggestion!!,
                projection = cashflowTwin,
                operatingAccountName = operatingAccountName,
                commitmentsAccountName = commitmentsAccountName,
                fortressAccountName = fortressAccountName,
                currencySymbol = userProfile.currencySymbol,
                isDiscreet = isDiscreetMode,
                onExecute = { toCommitments, toFortress, extraSip ->
                    viewModel.executePaydayRitual(
                        toCommitments = toCommitments,
                        toFortress = toFortress,
                        operatingAccount = operatingAccountName,
                        commitmentsAccount = commitmentsAccountName,
                        fortressAccount = fortressAccountName,
                        extraSipOrDebtAmount = extraSip
                    )
                    dismissedWaterfallMonth = uiState.selectedYear * 12 + uiState.selectedMonth
                },
                onDismiss = { showPaydayRitualSheet = false }
            )
        }

        if (showCorporateCommandSheet) {
            CorporateCommandCenterSheet(
                claims = corporateClaims,
                allTransactions = uiState.unfilteredTransactions,
                activeAccounts = accountsList,
                userProfile = userProfile,
                currencySymbol = userProfile.currencySymbol,
                isDiscreet = isDiscreetMode,
                onCreateClaim = { claim, onSaved -> viewModel.saveCorporateClaim(claim, onSaved) },
                onUpdateStatus = { claim, status, acct, total ->
                    viewModel.updateCorporateClaimStatus(claim, status, acct, total)
                },
                onDeleteClaim = { claim -> viewModel.deleteCorporateClaim(claim) },
                onAssignTxsToClaim = { ids, claimId -> viewModel.assignTransactionsToClaim(ids, claimId) },
                onAttachReceipt = { txId, uri, cb -> viewModel.attachReceiptToTransaction(context, txId, uri, cb) },
                onRemoveReceipt = { txId -> viewModel.removeTransactionReceipt(txId) },
                onDismiss = { showCorporateCommandSheet = false }
            )
        }
    }
}
