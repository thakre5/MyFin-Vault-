@file:OptIn(
    ExperimentalFoundationApi::class,
    ExperimentalMaterial3Api::class
)

package com.example.myfin.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.example.myfin.data.*
import com.example.myfin.ui.AssetWealthMetrics
import com.example.myfin.ui.BudgetViewModel
import com.example.myfin.ui.UnlinkedLedgerAssetUiModel
import com.example.myfin.ui.components.*
import com.example.myfin.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

private val ASSET_CLASSES = listOf(
    "All", "Mutual Fund", "Equity", "ETF", "FD/RD", "Gold", "PPF/EPF", "Other"
)

private fun assetClassColor(assetClass: String): Color = when (assetClass.lowercase(Locale.ROOT)) {
    "mutual fund" -> Primary600
    "equity" -> Primary400
    "etf" -> SoftTeal
    "fd/rd" -> Success500
    "gold" -> Warning500
    "ppf/epf" -> TextMuted
    else -> Neutral400
}

@Composable
fun WealthGoalsScreen(
    viewModel: BudgetViewModel,
    onOpenDrawer: () -> Unit,
    onSelectNavTarget: (NavigationTarget) -> Unit
) {
    val holdings by viewModel.investmentHoldings.collectAsState()
    val unlinkedAssets by viewModel.unlinkedLedgerAssets.collectAsState()
    val goals by viewModel.goalProgressList.collectAsState()
    val monthlyState by viewModel.monthlyUiState.collectAsState()
    val yearlyState by viewModel.yearlyUiState.collectAsState()
    val requestedTab by viewModel.requestedWealthTab.collectAsState()
    val userProfile by viewModel.userProfile.collectAsState()
    val avgMonthlySpend by viewModel.averageMonthlySpend.collectAsState()

    val currencySymbol = userProfile.currencySymbol.ifBlank { "₹" }
    val isDiscreetMode by viewModel.isDiscreetMode.collectAsState()

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            window?.let { WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = !AppThemeState.isPitchBlack }
        }
    }

    val pagerState = rememberPagerState(
        initialPage = requestedTab?.coerceIn(0, 2) ?: 0,
        pageCount = { 3 }
    )
    LaunchedEffect(requestedTab) {
        requestedTab?.let { targetPage ->
            val safePage = targetPage.coerceIn(0, 2)
            if (pagerState.currentPage != safePage) {
                pagerState.animateScrollToPage(safePage)
            }
            viewModel.clearRequestedWealthTab()
        }
    }
    val (isDockVisible, nestedScrollConnection) = rememberAutoScrollVisibilityConnection()

    var showAddInvestmentSheet by remember { mutableStateOf(false) }
    var editingInvestment by remember { mutableStateOf<InvestmentEntity?>(null) }
    var prefillUnlinkedAsset by remember { mutableStateOf<UnlinkedLedgerAssetUiModel?>(null) }
    var quickUpdateHolding by remember { mutableStateOf<InvestmentHoldingUiModel?>(null) }

    var showAddGoalSheet by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<GoalEntity?>(null) }
    var topUpGoalTarget by remember { mutableStateOf<GoalProgressUiModel?>(null) }

    var showAddDebtSheet by remember { mutableStateOf(false) }
    var editingDebt by remember { mutableStateOf<DebtEntity?>(null) }
    var payDebtTarget by remember { mutableStateOf<DebtHoldingUiModel?>(null) }
    var topUpDebtTarget by remember { mutableStateOf<DebtHoldingUiModel?>(null) }

    var showFriendLoanSheet by remember { mutableStateOf(false) }
    var friendLoanInitialName by remember { mutableStateOf("") }
    var friendLoanInitialMode by remember { mutableStateOf("LEND") }
    var showOpeningLoansDialog by remember { mutableStateOf(false) }

    val assetSubcategories = remember(monthlyState.masterSubcategories) {
        monthlyState.masterSubcategories
            .filter { it.type == TransactionType.ASSET }
            .map { it.name }
            .distinct()
    }
    val debtSubcategories = remember(monthlyState.masterSubcategories) {
        monthlyState.masterSubcategories
            .filter {
                it.type == TransactionType.EXPENSE &&
                    (it.parentCategory.contains("Debt", ignoreCase = true) ||
                        it.name.contains("EMI", ignoreCase = true) ||
                        it.name.contains("Loan", ignoreCase = true) ||
                        it.name.contains("Credit", ignoreCase = true))
            }
            .map { it.name }
            .distinct()
            .ifEmpty { listOf("Credit Cards & EMI") }
    }
    val activeAccountNames = remember(monthlyState.activeAccounts) {
        monthlyState.activeAccounts.map { it.accountName }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasLight)
            .nestedScroll(nestedScrollConnection)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenDrawer,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(CardWhite)
                    ) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu", tint = TextDark, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Investments & Goals",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = TextDark
                        )
                        Text(
                            text = "Unified Portfolio & Milestone Tracker",
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                    }
                }

                IconButton(
                    onClick = { viewModel.toggleDiscreetMode() },
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (isDiscreetMode) Primary50 else CardWhite)
                ) {
                    Icon(
                        imageVector = if (isDiscreetMode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = "Toggle Discreet Mode",
                        tint = if (isDiscreetMode) Primary600 else TextMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { page ->
                when (page) {
                    0 -> InvestmentsPortfolioTab(
                        holdings = holdings,
                        unlinkedAssets = unlinkedAssets,
                        currencySymbol = currencySymbol,
                        isDiscreet = isDiscreetMode,
                        onAddInvestment = {
                            editingInvestment = null
                            prefillUnlinkedAsset = null
                            showAddInvestmentSheet = true
                        },
                        onEditInvestment = { inv ->
                            editingInvestment = inv
                            prefillUnlinkedAsset = null
                            showAddInvestmentSheet = true
                        },
                        onTrackUnlinkedAsset = { asset ->
                            editingInvestment = null
                            prefillUnlinkedAsset = asset
                            showAddInvestmentSheet = true
                        },
                        onQuickUpdateValuation = { model ->
                            quickUpdateHolding = model
                        }
                    )

                    1 -> FinancialGoalsTab(
                        goals = goals,
                        holdings = holdings,
                        fortressFdBalance = monthlyState.fortressFdBalance,
                        fortressTarget = monthlyState.fortressTarget,
                        fortressProgressPct = monthlyState.fortressProgressPercentage,
                        fortressMonths = userProfile.fortressEmergencyMonths.takeIf { it > 0 } ?: 6,
                        isManualFortressTarget = userProfile.fortressManualTarget > 0.0,
                        avgMonthlyBurn = avgMonthlySpend,
                        currencySymbol = currencySymbol,
                        isDiscreet = isDiscreetMode,
                        onSelectFortressMonths = { months ->
                            viewModel.updateFortressEmergencyMonths(months)
                        },
                        onAddGoal = {
                            editingGoal = null
                            showAddGoalSheet = true
                        },
                        onEditGoal = { goal ->
                            editingGoal = goal
                            showAddGoalSheet = true
                        },
                        onTopUpGoal = { model ->
                            topUpGoalTarget = model
                        },
                        onToggleComplete = { goal ->
                            viewModel.toggleGoalCompleted(goal)
                        }
                    )

                    2 -> LoansAndDebtTab(
                        assetWealth = yearlyState.assetWealthMetrics,
                        friendLoans = monthlyState.friendLoans,
                        debtHoldings = monthlyState.debtHoldings,
                        totalPendingFriendLoans = monthlyState.metrics.activeFriendLoansReceivable,
                        openingFriendLoans = userProfile.initialFriendLoansReceivable,
                        totalDebtOwed = monthlyState.metrics.totalDebtOwed,
                        currencySymbol = currencySymbol,
                        isDiscreet = isDiscreetMode,
                        onOpenLendSheet = { friendName ->
                            friendLoanInitialName = friendName
                            friendLoanInitialMode = "LEND"
                            showFriendLoanSheet = true
                        },
                        onOpenPaybackSheet = { friendName ->
                            friendLoanInitialName = friendName
                            friendLoanInitialMode = "PAYBACK"
                            showFriendLoanSheet = true
                        },
                        onOpenNpaSheet = { friendName ->
                            friendLoanInitialName = friendName
                            friendLoanInitialMode = "NPA"
                            showFriendLoanSheet = true
                        },
                        onEditOpeningLoans = { showOpeningLoansDialog = true },
                        onAddDebt = {
                            editingDebt = null
                            showAddDebtSheet = true
                        },
                        onEditDebt = { debt ->
                            editingDebt = debt
                            showAddDebtSheet = true
                        },
                        onPayDebt = { model -> payDebtTarget = model },
                        onTopUpDebt = { model -> topUpDebtTarget = model }
                    )
                }
            }
        }

        // Floating Pager Indicator (Bottom-Left to match other screens)
        FloatingPagerIndicator(
            pagerState = pagerState,
            pageTitles = listOf("Portfolio", "Goals", "Loans & Debt"),
            isVisible = isDockVisible.value,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 16.dp, bottom = 80.dp)
        )

        // Bottom Dock
        AppBottomDock(
            currentSelection = NavigationTarget.WEALTH_GOALS,
            onSelectTarget = onSelectNavTarget,
            isVisible = isDockVisible.value,
            fabActions = listOf(
                DockFabAction(
                    icon = Icons.AutoMirrored.Filled.TrendingUp,
                    label = "Add Investment",
                    onClick = {
                        editingInvestment = null
                        prefillUnlinkedAsset = null
                        showAddInvestmentSheet = true
                    }
                ),
                DockFabAction(
                    icon = Icons.Default.Flag,
                    label = "Add Financial Goal",
                    onClick = {
                        editingGoal = null
                        showAddGoalSheet = true
                    }
                ),
                DockFabAction(
                    icon = Icons.Default.CreditCard,
                    label = "Add Debt / Liability",
                    onClick = {
                        editingDebt = null
                        showAddDebtSheet = true
                    }
                ),
                DockFabAction(
                    icon = Icons.Default.People,
                    label = "Log Friend Loan",
                    onClick = {
                        friendLoanInitialName = ""
                        friendLoanInitialMode = "LEND"
                        showFriendLoanSheet = true
                    }
                )
            ),
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    if (showAddInvestmentSheet) {
        AddEditInvestmentSheet(
            initialInvestment = editingInvestment,
            prefillAsset = prefillUnlinkedAsset,
            currencySymbol = currencySymbol,
            assetSubcategories = assetSubcategories,
            onDismiss = {
                showAddInvestmentSheet = false
                editingInvestment = null
                prefillUnlinkedAsset = null
            },
            onSave = { inv ->
                viewModel.saveInvestment(inv)
                showAddInvestmentSheet = false
                editingInvestment = null
                prefillUnlinkedAsset = null
            },
            onDelete = { inv ->
                viewModel.deleteInvestment(inv)
                showAddInvestmentSheet = false
                editingInvestment = null
                prefillUnlinkedAsset = null
            }
        )
    }

    quickUpdateHolding?.let { model ->
        QuickUpdateValuationDialog(
            holding = model,
            currencySymbol = currencySymbol,
            onDismiss = { quickUpdateHolding = null },
            onSave = { newVal ->
                viewModel.updateInvestmentValuation(model.entity, newVal)
                quickUpdateHolding = null
            }
        )
    }

    topUpGoalTarget?.let { model ->
        QuickTopUpGoalDialog(
            goalModel = model,
            currencySymbol = currencySymbol,
            onDismiss = { topUpGoalTarget = null },
            onSave = { added ->
                viewModel.topUpGoal(model.entity, added)
                topUpGoalTarget = null
            }
        )
    }

    if (showAddGoalSheet) {
        AddEditGoalSheet(
            initialGoal = editingGoal,
            currencySymbol = currencySymbol,
            activeAccounts = activeAccountNames,
            holdings = holdings,
            unlinkedAssets = unlinkedAssets,
            onDismiss = {
                showAddGoalSheet = false
                editingGoal = null
            },
            onSave = { goal, selectedUnlinked ->
                if (selectedUnlinked != null) {
                    viewModel.saveGoalWithUnlinkedAsset(goal, selectedUnlinked)
                } else {
                    viewModel.saveGoal(goal)
                }
                showAddGoalSheet = false
                editingGoal = null
            },
            onDelete = { goal ->
                viewModel.deleteGoal(goal)
                showAddGoalSheet = false
                editingGoal = null
            }
        )
    }

    if (showAddDebtSheet) {
        AddEditDebtSheet(
            initialDebt = editingDebt,
            currencySymbol = currencySymbol,
            debtSubcategories = debtSubcategories,
            onDismiss = {
                showAddDebtSheet = false
                editingDebt = null
            },
            onSave = { debt ->
                viewModel.saveDebt(debt)
                showAddDebtSheet = false
                editingDebt = null
            },
            onDelete = { debt ->
                viewModel.deleteDebt(debt)
                showAddDebtSheet = false
                editingDebt = null
            }
        )
    }

    payDebtTarget?.let { targetDebt ->
        RecordDebtPaymentDialog(
            debtModel = targetDebt,
            currencySymbol = currencySymbol,
            activeAccounts = activeAccountNames,
            onDismiss = { payDebtTarget = null },
            onConfirm = { amount, accountName, logToLedger ->
                viewModel.recordDebtPayment(targetDebt.entity, amount, accountName, logToLedger)
                payDebtTarget = null
            }
        )
    }

    topUpDebtTarget?.let { targetDebt ->
        QuickTopUpDebtDialog(
            debtModel = targetDebt,
            currencySymbol = currencySymbol,
            onDismiss = { topUpDebtTarget = null },
            onSave = { added ->
                viewModel.recordDebtTopUp(targetDebt.entity, added)
                topUpDebtTarget = null
            }
        )
    }

    if (showFriendLoanSheet) {
        FriendLoanActionSheet(
            initialName = friendLoanInitialName,
            initialMode = friendLoanInitialMode,
            existingFriends = monthlyState.friendLoans,
            activeAccounts = activeAccountNames,
            currencySymbol = currencySymbol,
            onDismiss = { showFriendLoanSheet = false },
            onSubmit = { name, amount, accountName, mode ->
                viewModel.recordFriendLoanEntry(name, amount, accountName, mode)
                showFriendLoanSheet = false
            }
        )
    }

    if (showOpeningLoansDialog) {
        OpeningFriendLoansDialog(
            initialAmount = userProfile.initialFriendLoansReceivable,
            currencySymbol = currencySymbol,
            onDismiss = { showOpeningLoansDialog = false },
            onSave = { amount ->
                viewModel.saveOpeningFriendLoans(amount)
                showOpeningLoansDialog = false
            }
        )
    }
}

@Composable
private fun InvestmentsPortfolioTab(
    holdings: List<InvestmentHoldingUiModel>,
    unlinkedAssets: List<UnlinkedLedgerAssetUiModel>,
    currencySymbol: String,
    isDiscreet: Boolean,
    onAddInvestment: () -> Unit,
    onEditInvestment: (InvestmentEntity) -> Unit,
    onTrackUnlinkedAsset: (UnlinkedLedgerAssetUiModel) -> Unit,
    onQuickUpdateValuation: (InvestmentHoldingUiModel) -> Unit
) {
    var selectedAssetClass by remember { mutableStateOf("All") }

    val activeHoldings = remember(holdings) { holdings.filter { !it.entity.isArchived } }
    val filteredHoldings = remember(activeHoldings, selectedAssetClass) {
        if (selectedAssetClass == "All") activeHoldings
        else activeHoldings.filter { it.entity.assetClass.equals(selectedAssetClass, ignoreCase = true) }
    }
    val filteredUnlinked = remember(unlinkedAssets, selectedAssetClass) {
        if (selectedAssetClass == "All") unlinkedAssets
        else unlinkedAssets.filter { it.inferredAssetClass.equals(selectedAssetClass, ignoreCase = true) }
    }

    val trackedInvested = remember(activeHoldings) { activeHoldings.sumOf { it.totalInvested } }
    val trackedValue = remember(activeHoldings) { activeHoldings.sumOf { it.currentValue } }
    val unlinkedTotal = remember(unlinkedAssets) { unlinkedAssets.sumOf { it.totalInvested } }

    val totalInvested = trackedInvested + unlinkedTotal
    val totalValue = trackedValue + unlinkedTotal
    val totalPnL = trackedValue - trackedInvested
    val totalReturnPct = if (trackedInvested > 0.0) (totalPnL / trackedInvested) * 100.0 else 0.0

    val allocationSlices = remember(activeHoldings, unlinkedAssets) {
        val map = mutableMapOf<String, Double>()
        activeHoldings.forEach { h ->
            val cls = h.entity.assetClass.ifBlank { "Other" }
            map[cls] = (map[cls] ?: 0.0) + h.currentValue
        }
        unlinkedAssets.forEach { u ->
            val cls = u.inferredAssetClass.ifBlank { "Other" }
            map[cls] = (map[cls] ?: 0.0) + u.totalInvested
        }
        map.entries.filter { it.value > 0.0 }.sortedByDescending { it.value }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Unified Portfolio Hero Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = Primary800
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Primary900, Primary700, Primary600)
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "TOTAL PORTFOLIO VALUE",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Primary200,
                                letterSpacing = 0.8.sp
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (totalPnL >= 0.0) Success500.copy(alpha = 0.22f) else Error500.copy(alpha = 0.22f)
                            ) {
                                val sign = if (totalPnL >= 0.0) "+" else ""
                                Text(
                                    text = if (isDiscreet) "••••" else "$sign${String.format(Locale.US, "%.1f", totalReturnPct)}%",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = if (isDiscreet) "••••••" else "$currencySymbol${String.format(Locale.US, "%,.2f", totalValue)}",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            letterSpacing = (-0.5).sp
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Invested Capital", fontSize = 10.5.sp, color = Primary200)
                                Text(
                                    text = if (isDiscreet) "••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", totalInvested)}",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Unrealized P&L (Tracked)", fontSize = 10.5.sp, color = Primary200)
                                val pnlPrefix = if (totalPnL >= 0.0) "+" else "-"
                                Text(
                                    text = if (isDiscreet) "••••" else "$pnlPrefix$currencySymbol${String.format(Locale.US, "%,.0f", abs(totalPnL))}",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (totalPnL >= 0.0) Color(0xFFA7F3D0) else Color(0xFFFECACA)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Asset Allocation Split Bar
        if (allocationSlices.isNotEmpty() && totalValue > 0.0) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = CardWhite,
                    border = BorderStroke(0.8.dp, BorderLight)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "ASSET ALLOCATION",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            color = TextMuted,
                            letterSpacing = 0.6.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(Neutral200)
                        ) {
                            allocationSlices.forEach { (cls, value) ->
                                val weight = (value / totalValue).toFloat().coerceAtLeast(0.02f)
                                Box(
                                    modifier = Modifier
                                        .weight(weight)
                                        .fillMaxHeight()
                                        .background(assetClassColor(cls))
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(allocationSlices) { (cls, value) ->
                                val pct = ((value / totalValue) * 100.0).toInt()
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(assetClassColor(cls))
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "$cls $pct%",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextDark
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Asset Class Filter Row
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ASSET_CLASSES) { assetClass ->
                    val isSel = selectedAssetClass == assetClass
                    FilterChip(
                        selected = isSel,
                        onClick = { selectedAssetClass = assetClass },
                        label = {
                            Text(
                                text = assetClass,
                                fontSize = 11.5.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Primary50,
                            selectedLabelColor = PrimaryTextOnSoft
                        )
                    )
                }
            }
        }

        if (filteredHoldings.isEmpty() && filteredUnlinked.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = CardWhite,
                    border = BorderStroke(0.8.dp, BorderLight)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                            contentDescription = null,
                            tint = Primary600,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (selectedAssetClass == "All") "Track Old & New Investments" else "No $selectedAssetClass Holdings",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Log historical Mutual Funds, Stocks, FDs, or Gold without affecting your current bank balances, or log ASSET entries in your ledger to see them auto-detected here.",
                            fontSize = 12.sp,
                            color = TextMuted,
                            lineHeight = 16.sp
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onAddInvestment,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Holding", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        } else {
            // Section 1: Tracked Holdings
            if (filteredHoldings.isNotEmpty()) {
                item {
                    Text(
                        text = "TRACKED HOLDINGS (${filteredHoldings.size})",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = TextMuted,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(top = 2.dp, start = 2.dp)
                    )
                }

                items(filteredHoldings, key = { "holding_${it.entity.id}" }) { model ->
                    val inv = model.entity
                    val isPositive = model.unrealizedPnL >= 0.0

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onEditInvestment(inv) },
                        shape = RoundedCornerShape(18.dp),
                        color = CardWhite,
                        border = BorderStroke(0.8.dp, BorderLight)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = inv.name,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(shape = RoundedCornerShape(5.dp), color = Primary50) {
                                            Text(
                                                text = inv.assetClass,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Primary700,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        if (inv.institution.isNotBlank()) {
                                            Text(
                                                text = inv.institution,
                                                fontSize = 10.5.sp,
                                                color = TextMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = if (isDiscreet) "••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", model.currentValue)}",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Black,
                                        color = TextDark
                                    )
                                    val pnlSign = if (isPositive) "+" else "-"
                                    Text(
                                        text = if (isDiscreet) "••••" else "$pnlSign$currencySymbol${String.format(Locale.US, "%,.0f", abs(model.unrealizedPnL))} (${String.format(Locale.US, "%.1f", model.returnPct)}%)",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPositive) Success700 else Error700
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = BorderLight.copy(alpha = 0.6f), thickness = 0.6.dp)
                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = if (isDiscreet) "Invested: ••••" else "Invested: $currencySymbol${String.format(Locale.US, "%,.0f", model.totalInvested)}",
                                        fontSize = 11.sp,
                                        color = TextMuted,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (!inv.linkedSubcategory.isNullOrBlank()) {
                                        Text(
                                            text = "Auto-synced: ${inv.linkedSubcategory}",
                                            fontSize = 9.5.sp,
                                            color = SoftTeal,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onQuickUpdateValuation(model) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = Primary50,
                                    border = BorderStroke(0.6.dp, Primary200)
                                ) {
                                    Text(
                                        text = "Update Value",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryTextOnSoft,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Section 2: Auto-Detected from Ledger
            if (filteredUnlinked.isNotEmpty()) {
                item {
                    Text(
                        text = "DETECTED FROM LEDGER (${filteredUnlinked.size})",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = TextMuted,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                    )
                }

                items(filteredUnlinked, key = { "unlinked_${it.key}" }) { asset ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onTrackUnlinkedAsset(asset) },
                        shape = RoundedCornerShape(18.dp),
                        color = CardWhite,
                        border = BorderStroke(0.8.dp, SoftTeal.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = asset.displayName,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(shape = RoundedCornerShape(5.dp), color = SoftTealLight) {
                                            Text(
                                                text = asset.inferredAssetClass,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = SoftTeal,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text(
                                            text = asset.subcategory,
                                            fontSize = 10.5.sp,
                                            color = TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = if (isDiscreet) "••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", asset.totalInvested)}",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Black,
                                        color = TextDark
                                    )
                                    Text(
                                        text = "${asset.transactionCount} ${if (asset.transactionCount == 1) "entry" else "entries"}",
                                        fontSize = 10.sp,
                                        color = TextMuted
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = BorderLight.copy(alpha = 0.6f), thickness = 0.6.dp)
                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Ledger Cost Basis (No P&L yet)",
                                    fontSize = 10.5.sp,
                                    color = TextMuted
                                )
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onTrackUnlinkedAsset(asset) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = SoftTealLight,
                                    border = BorderStroke(0.6.dp, SoftTeal.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = "Track Value",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = SoftTeal,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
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

@Composable
private fun FinancialGoalsTab(
    goals: List<GoalProgressUiModel>,
    holdings: List<InvestmentHoldingUiModel>,
    fortressFdBalance: Double,
    fortressTarget: Double,
    fortressProgressPct: Int,
    fortressMonths: Int,
    isManualFortressTarget: Boolean,
    avgMonthlyBurn: Double,
    currencySymbol: String,
    isDiscreet: Boolean,
    onSelectFortressMonths: (Int) -> Unit,
    onAddGoal: () -> Unit,
    onEditGoal: (GoalEntity) -> Unit,
    onTopUpGoal: (GoalProgressUiModel) -> Unit,
    onToggleComplete: (GoalEntity) -> Unit
) {
    val totalTarget = remember(goals) { goals.sumOf { it.entity.targetAmount } }
    val totalSaved = remember(goals) { goals.sumOf { it.currentSaved } }
    val overallPct = if (totalTarget > 0.0) ((totalSaved / totalTarget) * 100.0).toInt().coerceIn(0, 100) else 0
    val combinedMonthlyPace = remember(goals) {
        goals.filter { !it.entity.isCompleted && it.progressFraction < 1f }
            .sumOf { it.requiredMonthlyContribution }
    }
    val dateFmt = remember { SimpleDateFormat("MMM yyyy", Locale.US) }
    val nowMillis = remember { System.currentTimeMillis() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Goals Hero Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = Primary800
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Neutral900, Primary900, Primary700)
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "FINANCIAL MILESTONES",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Primary200,
                                letterSpacing = 0.8.sp
                            )
                            Text(
                                text = "$overallPct% Funded",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column {
                                Text(
                                    text = if (isDiscreet) "••••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", totalSaved)}",
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                                Text(
                                    text = if (isDiscreet) "of •••••• target" else "of $currencySymbol${String.format(Locale.US, "%,.0f", totalTarget)} combined target",
                                    fontSize = 11.5.sp,
                                    color = Primary200
                                )
                            }

                            if (combinedMonthlyPace > 0.0) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Monthly Pace", fontSize = 10.sp, color = Primary200)
                                    Text(
                                        text = if (isDiscreet) "••••/mo" else "$currencySymbol${String.format(Locale.US, "%,.0f", combinedMonthlyPace)}/mo",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFFA7F3D0)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        LinearProgressIndicator(
                            progress = { overallPct / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(CircleShape),
                            color = SoftTeal,
                            trackColor = Color.White.copy(alpha = 0.18f)
                        )
                    }
                }
            }
        }

        // Pinned Fortress Emergency Fund Card (Auto-Synced to Sweep FDs & Monthly Burn)
        item {
            val effectiveTarget = if (fortressTarget > 0.0) fortressTarget else (avgMonthlyBurn * fortressMonths)
            val shortfall = (effectiveTarget - fortressFdBalance).coerceAtLeast(0.0)
            val pct = fortressProgressPct.coerceIn(0, 100)
            val isFunded = pct >= 100 && effectiveTarget > 0.0

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = CardWhite,
                border = BorderStroke(1.dp, if (isFunded) Success500.copy(alpha = 0.5f) else Primary200)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(if (isFunded) Success100 else Primary50),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Shield,
                                    contentDescription = null,
                                    tint = if (isFunded) Success700 else Primary600,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Emergency Fund (Fortress FDs)",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark
                                )
                                Text(
                                    text = if (isManualFortressTarget) "Manual target override"
                                    else "Auto-calculated: ${fortressMonths}M × ${if (isDiscreet) "••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", avgMonthlyBurn)}"}/mo",
                                    fontSize = 10.5.sp,
                                    color = TextMuted
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isFunded) Success100 else Primary50
                        ) {
                            Text(
                                text = "$pct%",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = if (isFunded) Success700 else Primary700,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LinearProgressIndicator(
                        progress = { pct / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = if (isFunded) Success500 else SoftTeal,
                        trackColor = Neutral200
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isDiscreet) "•••• / ••••"
                            else "$currencySymbol${String.format(Locale.US, "%,.0f", fortressFdBalance)} / $currencySymbol${String.format(Locale.US, "%,.0f", effectiveTarget)}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Text(
                            text = if (isFunded) "Safety Net Funded"
                            else if (isDiscreet) "Gap: ••••"
                            else "Gap: $currencySymbol${String.format(Locale.US, "%,.0f", shortfall)}",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isFunded) Success700 else Warning700
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 1-Tap Runway Multiplier Chips (3M / 6M / 9M / 12M)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(3, 6, 9, 12).forEach { months ->
                            val isSel = !isManualFortressTarget && fortressMonths == months
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSelectFortressMonths(months) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSel) Primary600 else CanvasLight,
                                border = BorderStroke(0.8.dp, if (isSel) Primary600 else BorderLight)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${months}M",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSel) Color.White else TextDark
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (goals.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = CardWhite,
                    border = BorderStroke(0.8.dp, BorderLight)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Flag,
                            contentDescription = null,
                            tint = Primary600,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Set Your First Financial Goal",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Link a Vault account or any ongoing SIP/Investment to track live progress and calculate your exact required monthly savings pace.",
                            fontSize = 12.sp,
                            color = TextMuted,
                            lineHeight = 16.sp
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onAddGoal,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Create Goal", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        } else {
            items(goals, key = { it.entity.id }) { model ->
                val goal = model.entity
                val pct = (model.progressFraction * 100f).toInt()
                val isDone = goal.isCompleted || pct >= 100
                val isOverdue = !isDone && goal.targetDateMillis < nowMillis

                val linkedSourceLabel = remember(goal, holdings) {
                    val invName = goal.linkedInvestmentId?.let { id ->
                        holdings.firstOrNull { it.entity.id == id }?.entity?.name
                    }
                    when {
                        !invName.isNullOrBlank() && !goal.linkedAccountName.isNullOrBlank() -> "Synced: $invName + ${goal.linkedAccountName}"
                        !invName.isNullOrBlank() -> "Synced: $invName"
                        !goal.linkedAccountName.isNullOrBlank() -> "Vault: ${goal.linkedAccountName}"
                        else -> null
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onEditGoal(goal) },
                    shape = RoundedCornerShape(18.dp),
                    color = CardWhite,
                    border = BorderStroke(
                        0.8.dp,
                        when {
                            isDone -> Success500.copy(alpha = 0.5f)
                            isOverdue -> Warning500.copy(alpha = 0.55f)
                            else -> BorderLight
                        }
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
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
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(if (isDone) Success100 else Primary50)
                                        .clickable { onToggleComplete(goal) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isDone) Icons.Default.Check else Icons.Default.Flag,
                                        contentDescription = null,
                                        tint = if (isDone) Success700 else Primary600,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = goal.title,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (isOverdue) "Past Target (${dateFmt.format(Date(goal.targetDateMillis))})"
                                            else "Target: ${dateFmt.format(Date(goal.targetDateMillis))} (${model.monthsRemaining}m left)",
                                            fontSize = 10.5.sp,
                                            color = if (isOverdue) Warning700 else TextMuted,
                                            fontWeight = if (isOverdue) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isDone) Success100 else Primary50
                            ) {
                                Text(
                                    text = "$pct%",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (isDone) Success700 else Primary700,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        if (linkedSourceLabel != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = SoftTealLight
                            ) {
                                Text(
                                    text = linkedSourceLabel,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SoftTeal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        LinearProgressIndicator(
                            progress = { model.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = if (isDone) Success500 else Primary600,
                            trackColor = Neutral200
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = if (isDiscreet) "•••• / ••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", model.currentSaved)} / $currencySymbol${String.format(Locale.US, "%,.0f", goal.targetAmount)}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark
                                )
                                if (!isDone && model.requiredMonthlyContribution > 0.0) {
                                    Text(
                                        text = if (isDiscreet) "Need ••••/mo" else "Need $currencySymbol${String.format(Locale.US, "%,.0f", model.requiredMonthlyContribution)}/mo",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Primary600
                                    )
                                } else if (isDone) {
                                    Text(
                                        text = "Goal Achieved",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Success700
                                    )
                                }
                            }

                            if (!isDone) {
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onTopUpGoal(model) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = Primary50,
                                    border = BorderStroke(0.6.dp, Primary200)
                                ) {
                                    Text(
                                        text = "+ Top Up",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryTextOnSoft,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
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

@Composable
private fun QuickUpdateValuationDialog(
    holding: InvestmentHoldingUiModel,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var valText by remember(holding.entity.id) {
        mutableStateOf(
            if (holding.currentValue % 1.0 == 0.0) holding.currentValue.toLong().toString()
            else holding.currentValue.toString()
        )
    }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 26.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text("Update Valuation", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = TextDark)
                Text(
                    text = "${holding.entity.name} • Invested: $currencySymbol${String.format(Locale.US, "%,.0f", holding.totalInvested)}",
                    fontSize = 12.sp,
                    color = TextMuted
                )
            }
            OutlinedTextField(
                value = valText,
                onValueChange = { valText = sanitizeDecimalAmount(it) },
                label = { Text("Current Market Value ($currencySymbol)", maxLines = 1) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    val parsed = valText.toDoubleOrNull()
                    if (parsed == null || parsed < 0.0) {
                        Toast.makeText(context, "Enter a valid valuation", Toast.LENGTH_SHORT).show()
                    } else {
                        onSave(parsed)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Primary600)
            ) {
                Text("Save Valuation", fontWeight = FontWeight.Bold, color = Color.White)
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun QuickTopUpGoalDialog(
    goalModel: GoalProgressUiModel,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var addText by remember(goalModel.entity.id) { mutableStateOf("") }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 26.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text("Top Up ${goalModel.entity.title}", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = TextDark)
                Text(
                    text = "Current saved: $currencySymbol${String.format(Locale.US, "%,.0f", goalModel.currentSaved)} / $currencySymbol${String.format(Locale.US, "%,.0f", goalModel.entity.targetAmount)}",
                    fontSize = 12.sp,
                    color = TextMuted
                )
            }
            OutlinedTextField(
                value = addText,
                onValueChange = { addText = sanitizeDecimalAmount(it) },
                label = { Text("Contribution to Add ($currencySymbol)", maxLines = 1) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    val parsed = addText.toDoubleOrNull()
                    if (parsed == null || parsed <= 0.0) {
                        Toast.makeText(context, "Enter a valid contribution amount", Toast.LENGTH_SHORT).show()
                    } else {
                        onSave(parsed)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Primary600)
            ) {
                Text("Add Contribution", fontWeight = FontWeight.Bold, color = Color.White)
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun AddEditInvestmentSheet(
    initialInvestment: InvestmentEntity?,
    prefillAsset: UnlinkedLedgerAssetUiModel?,
    currencySymbol: String,
    assetSubcategories: List<String>,
    onDismiss: () -> Unit,
    onSave: (InvestmentEntity) -> Unit,
    onDelete: (InvestmentEntity) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val invKey = "${initialInvestment?.id ?: -1L}_${prefillAsset?.key.orEmpty()}"

    var name by remember(invKey) {
        mutableStateOf(initialInvestment?.name ?: prefillAsset?.displayName.orEmpty())
    }
    var assetClass by remember(invKey) {
        mutableStateOf(initialInvestment?.assetClass ?: prefillAsset?.inferredAssetClass ?: "Mutual Fund")
    }
    var openingInvestedText by remember(invKey) {
        mutableStateOf(
            initialInvestment?.openingInvestedAmount?.takeIf { it > 0.0 }?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
            }.orEmpty()
        )
    }
    var currentValText by remember(invKey) {
        val preVal = initialInvestment?.currentValuation ?: prefillAsset?.totalInvested
        mutableStateOf(
            preVal?.takeIf { it > 0.0 }?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
            }.orEmpty()
        )
    }
    var linkedSubcategory by remember(invKey) {
        mutableStateOf(initialInvestment?.linkedSubcategory ?: prefillAsset?.subcategory)
    }
    var institution by remember(invKey) { mutableStateOf(initialInvestment?.institution.orEmpty()) }
    var notes by remember(invKey) { mutableStateOf(initialInvestment?.notes.orEmpty()) }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 24.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        initialInvestment != null -> "Edit Holding"
                        prefillAsset != null -> "Track ${prefillAsset.displayName}"
                        else -> "Add Investment Holding"
                    },
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp,
                    color = TextDark
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = TextMuted)
                }
            }

            if (prefillAsset != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = SoftTealLight,
                    border = BorderStroke(0.6.dp, SoftTeal.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "Auto-syncing $currencySymbol${String.format(Locale.US, "%,.0f", prefillAsset.totalInvested)} from your ledger (${prefillAsset.subcategory}). Leave Prior Invested blank unless you invested before using MyFin.",
                        fontSize = 11.sp,
                        color = TextDark,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Holding Name (e.g. Nifty Next 50 SIP, Silver)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text("Asset Class", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(ASSET_CLASSES.drop(1)) { cls ->
                    val isSel = assetClass.equals(cls, ignoreCase = true)
                    FilterChip(
                        selected = isSel,
                        onClick = { assetClass = cls },
                        label = { Text(cls, fontSize = 11.5.sp) },
                        shape = RoundedCornerShape(8.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Primary50,
                            selectedLabelColor = PrimaryTextOnSoft
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = openingInvestedText,
                    onValueChange = { input ->
                        val f = input.filter { it.isDigit() || it == '.' }
                        openingInvestedText = f
                    },
                    label = { Text("Prior Invested ($currencySymbol)", fontSize = 11.5.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )

                OutlinedTextField(
                    value = currentValText,
                    onValueChange = { input ->
                        val f = input.filter { it.isDigit() || it == '.' }
                        currentValText = f
                    },
                    label = { Text("Current Value ($currencySymbol)", fontSize = 11.5.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            if (assetSubcategories.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text("Auto-Sync Monthly SIPs (Optional)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = linkedSubcategory == null,
                            onClick = { linkedSubcategory = null },
                            label = { Text("None (Manual)", fontSize = 11.sp) },
                            shape = RoundedCornerShape(8.dp)
                        )
                    }
                    items(assetSubcategories) { sub ->
                        val isSel = linkedSubcategory.equals(sub, ignoreCase = true)
                        FilterChip(
                            selected = isSel,
                            onClick = { linkedSubcategory = sub },
                            label = { Text(sub, fontSize = 11.sp) },
                            shape = RoundedCornerShape(8.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SoftTealLight,
                                selectedLabelColor = SoftTeal
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = institution,
                onValueChange = { institution = it },
                label = { Text("Broker / Bank (Optional)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes / Folio (Optional)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (initialInvestment != null) {
                    OutlinedButton(
                        onClick = { onDelete(initialInvestment) },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Error700),
                        border = BorderStroke(1.dp, Error500.copy(alpha = 0.5f))
                    ) {
                        Text("Delete", fontWeight = FontWeight.Bold)
                    }
                }

                Button(
                    onClick = {
                        val trimmedName = name.trim()
                        if (trimmedName.isBlank()) {
                            Toast.makeText(context, "Please enter a holding name", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val opening = openingInvestedText.toDoubleOrNull() ?: 0.0
                        val current = currentValText.toDoubleOrNull() ?: (opening + (prefillAsset?.totalInvested ?: 0.0))
                        onSave(
                            InvestmentEntity(
                                id = initialInvestment?.id ?: 0L,
                                name = trimmedName,
                                assetClass = assetClass,
                                openingInvestedAmount = opening,
                                currentValuation = current,
                                linkedSubcategory = linkedSubcategory,
                                institution = institution.trim(),
                                notes = notes.trim()
                            )
                        )
                    },
                    modifier = Modifier.weight(1.4f).height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text(
                        text = if (initialInvestment == null) "Save Holding" else "Update Holding",
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun AddEditGoalSheet(
    initialGoal: GoalEntity?,
    currencySymbol: String,
    activeAccounts: List<String>,
    holdings: List<InvestmentHoldingUiModel>,
    unlinkedAssets: List<UnlinkedLedgerAssetUiModel>,
    onDismiss: () -> Unit,
    onSave: (GoalEntity, UnlinkedLedgerAssetUiModel?) -> Unit,
    onDelete: (GoalEntity) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val goalKey = initialGoal?.id ?: -1L

    var title by remember(goalKey) { mutableStateOf(initialGoal?.title.orEmpty()) }
    var targetText by remember(goalKey) {
        mutableStateOf(
            initialGoal?.targetAmount?.takeIf { it > 0.0 }?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
            }.orEmpty()
        )
    }
    var initialSavedText by remember(goalKey) {
        mutableStateOf(
            initialGoal?.initialSavedAmount?.takeIf { it > 0.0 }?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
            }.orEmpty()
        )
    }
    var targetDateMillis by remember(goalKey) {
        mutableStateOf(
            initialGoal?.targetDateMillis ?: Calendar.getInstance().apply { add(Calendar.YEAR, 1) }.timeInMillis
        )
    }
    var selectedHorizonMonths by remember(goalKey) { mutableStateOf<Int?>(if (initialGoal == null) 12 else null) }
    var showDatePicker by remember { mutableStateOf(false) }

    var linkedAccount by remember(goalKey) { mutableStateOf(initialGoal?.linkedAccountName) }
    var linkedInvestmentId by remember(goalKey) { mutableStateOf(initialGoal?.linkedInvestmentId) }
    var selectedUnlinkedAsset by remember(goalKey) { mutableStateOf<UnlinkedLedgerAssetUiModel?>(null) }

    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.US) }
    val activeHoldings = remember(holdings) { holdings.filter { !it.entity.isArchived } }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 24.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialGoal == null) "Create Financial Goal" else "Edit Goal",
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp,
                    color = TextDark
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = TextMuted)
                }
            }

            // Quick Start from Ongoing Investments (Tracked + Auto-Detected Ledger Assets)
            if (initialGoal == null && (activeHoldings.isNotEmpty() || unlinkedAssets.isNotEmpty())) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Quick Start from Ongoing Investments",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Primary700
                )
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(activeHoldings, key = { "qs_h_${it.entity.id}" }) { model ->
                        val isSel = linkedInvestmentId == model.entity.id && selectedUnlinkedAsset == null
                        FilterChip(
                            selected = isSel,
                            onClick = {
                                if (isSel) {
                                    linkedInvestmentId = null
                                } else {
                                    linkedInvestmentId = model.entity.id
                                    selectedUnlinkedAsset = null
                                    if (title.isBlank() || title.endsWith(" Goal")) {
                                        title = "${model.entity.name} Goal"
                                    }
                                    initialSavedText = ""
                                }
                            },
                            label = {
                                Text(
                                    text = "${model.entity.name} • $currencySymbol${String.format(Locale.US, "%,.0f", model.currentValue)}",
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            shape = RoundedCornerShape(8.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SoftTealLight,
                                selectedLabelColor = SoftTeal
                            )
                        )
                    }

                    items(unlinkedAssets, key = { "qs_u_${it.key}" }) { asset ->
                        val isSel = selectedUnlinkedAsset?.key == asset.key
                        FilterChip(
                            selected = isSel,
                            onClick = {
                                if (isSel) {
                                    selectedUnlinkedAsset = null
                                } else {
                                    selectedUnlinkedAsset = asset
                                    linkedInvestmentId = null
                                    if (title.isBlank() || title.endsWith(" Goal")) {
                                        title = "${asset.displayName} Goal"
                                    }
                                    initialSavedText = ""
                                }
                            },
                            label = {
                                Text(
                                    text = "${asset.displayName} • $currencySymbol${String.format(Locale.US, "%,.0f", asset.totalInvested)}",
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            shape = RoundedCornerShape(8.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Primary50,
                                selectedLabelColor = PrimaryTextOnSoft
                            )
                        )
                    }
                }

                val syncedPreviewAmount = selectedUnlinkedAsset?.totalInvested
                    ?: activeHoldings.firstOrNull { it.entity.id == linkedInvestmentId }?.currentValue
                if (syncedPreviewAmount != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = SoftTealLight,
                        border = BorderStroke(0.6.dp, SoftTeal.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = "Auto-syncing $currencySymbol${String.format(Locale.US, "%,.0f", syncedPreviewAmount)} — enter your Target Amount & Horizon below.",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SoftTeal,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Goal Name (e.g. Wedding Gold, New Bike)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Target ($currencySymbol)", fontSize = 11.5.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )

                OutlinedTextField(
                    value = initialSavedText,
                    onValueChange = { initialSavedText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Saved Manually ($currencySymbol)", fontSize = 11.5.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Target Horizon (${dateFmt.format(Date(targetDateMillis))})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextMuted
                )
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showDatePicker = true },
                    shape = RoundedCornerShape(8.dp),
                    color = Primary50,
                    border = BorderStroke(0.6.dp, Primary200)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = "Pick Date",
                            tint = PrimaryTextOnSoft,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pick Date", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = PrimaryTextOnSoft)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(6 to "6 Months", 12 to "1 Year", 36 to "3 Years", 60 to "5 Years").forEach { (months, label) ->
                    item {
                        val isSel = selectedHorizonMonths == months
                        FilterChip(
                            selected = isSel,
                            onClick = {
                                selectedHorizonMonths = months
                                targetDateMillis = Calendar.getInstance().apply { add(Calendar.MONTH, months) }.timeInMillis
                            },
                            label = { Text(label, fontSize = 11.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal) },
                            shape = RoundedCornerShape(8.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Primary50,
                                selectedLabelColor = PrimaryTextOnSoft
                            )
                        )
                    }
                }
            }

            if (activeAccounts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text("Link Vault Account (Optional)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = linkedAccount == null,
                            onClick = { linkedAccount = null },
                            label = { Text("None", fontSize = 11.sp) },
                            shape = RoundedCornerShape(8.dp)
                        )
                    }
                    items(activeAccounts) { acc ->
                        val isSel = linkedAccount.equals(acc, ignoreCase = true)
                        FilterChip(
                            selected = isSel,
                            onClick = { linkedAccount = acc },
                            label = { Text(acc, fontSize = 11.sp) },
                            shape = RoundedCornerShape(8.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Primary50,
                                selectedLabelColor = PrimaryTextOnSoft
                            )
                        )
                    }
                }
            }

            if (activeHoldings.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text("Link Tracked Holding (Optional)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = linkedInvestmentId == null && selectedUnlinkedAsset == null,
                            onClick = {
                                linkedInvestmentId = null
                                selectedUnlinkedAsset = null
                            },
                            label = { Text("None", fontSize = 11.sp) },
                            shape = RoundedCornerShape(8.dp)
                        )
                    }
                    items(activeHoldings) { model ->
                        val isSel = linkedInvestmentId == model.entity.id
                        FilterChip(
                            selected = isSel,
                            onClick = {
                                linkedInvestmentId = model.entity.id
                                selectedUnlinkedAsset = null
                            },
                            label = { Text(model.entity.name, fontSize = 11.sp) },
                            shape = RoundedCornerShape(8.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SoftTealLight,
                                selectedLabelColor = SoftTeal
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (initialGoal != null) {
                    OutlinedButton(
                        onClick = { onDelete(initialGoal) },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Error700),
                        border = BorderStroke(1.dp, Error500.copy(alpha = 0.5f))
                    ) {
                        Text("Delete", fontWeight = FontWeight.Bold)
                    }
                }

                Button(
                    onClick = {
                        val trimmed = title.trim()
                        val target = targetText.toDoubleOrNull() ?: 0.0
                        if (trimmed.isBlank() || target <= 0.0) {
                            Toast.makeText(context, "Enter a goal name and valid target amount", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        onSave(
                            GoalEntity(
                                id = initialGoal?.id ?: 0L,
                                title = trimmed,
                                targetAmount = target,
                                initialSavedAmount = initialSavedText.toDoubleOrNull() ?: 0.0,
                                targetDateMillis = targetDateMillis,
                                linkedAccountName = linkedAccount,
                                linkedInvestmentId = linkedInvestmentId,
                                isCompleted = initialGoal?.isCompleted ?: false
                            ),
                            selectedUnlinkedAsset
                        )
                    },
                    modifier = Modifier.weight(1.4f).height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text(
                        text = if (initialGoal == null) "Save Goal" else "Update Goal",
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = targetDateMillis)
        val pickerColors = DatePickerDefaults.colors(containerColor = PopupSurface)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            colors = pickerColors,
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { pickedUtc ->
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = pickedUtc
                            }
                            val localCal = Calendar.getInstance().apply {
                                set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                                set(Calendar.HOUR_OF_DAY, 12)
                                set(Calendar.MINUTE, 0)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            targetDateMillis = localCal.timeInMillis
                            selectedHorizonMonths = null
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Select", fontWeight = FontWeight.Bold, color = PrimaryTextOnSoft)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel", color = TextDark)
                }
            }
        ) {
            DatePicker(state = datePickerState, colors = pickerColors)
        }
    }
}


// ============================================================================
// TAB 3: FRIENDS LOANS RECEIVABLE & DEBT / OBLIGATIONS
// ============================================================================

private val DEBT_TYPES = listOf(
    "Credit Card", "EMI", "Personal Loan", "Home Loan", "Borrowed", "Pay Later", "Other"
)

private fun sanitizeDecimalAmount(input: String): String {
    val filtered = input.filter { it.isDigit() || it == '.' }
    val parts = filtered.split('.')
    return if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
}

@Composable
private fun LoansAndDebtTab(
    assetWealth: AssetWealthMetrics,
    friendLoans: List<FriendLoanPersonUiModel>,
    debtHoldings: List<DebtHoldingUiModel>,
    totalPendingFriendLoans: Double,
    openingFriendLoans: Double,
    totalDebtOwed: Double,
    currencySymbol: String,
    isDiscreet: Boolean,
    onOpenLendSheet: (String) -> Unit,
    onOpenPaybackSheet: (String) -> Unit,
    onOpenNpaSheet: (String) -> Unit,
    onEditOpeningLoans: () -> Unit,
    onAddDebt: () -> Unit,
    onEditDebt: (DebtEntity) -> Unit,
    onPayDebt: (DebtHoldingUiModel) -> Unit,
    onTopUpDebt: (DebtHoldingUiModel) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 136.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Net Worth Reconciliation Hero Card
        item(key = "loans_debt_net_worth_hero") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = Primary700
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PrimaryHeroGradient)
                        .padding(18.dp)
                ) {
                    Text(
                        text = "REALIZABLE NET WORTH",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White.copy(alpha = 0.8f),
                        letterSpacing = 0.8.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isDiscreet) "••••••" else "${if (assetWealth.realizableNetWorth < 0) "-" else ""}$currencySymbol${String.format(Locale.US, "%,.0f", abs(assetWealth.realizableNetWorth))}",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.24f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Cash + Invest", fontSize = 9.5.sp, color = Color.White.copy(alpha = 0.78f))
                                Text(
                                    text = if (isDiscreet) "••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", assetWealth.liquidReserves + assetWealth.totalInvestments)}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Friend Loans (+)", fontSize = 9.5.sp, color = Color.White.copy(alpha = 0.78f))
                                Text(
                                    text = if (isDiscreet) "••••" else "+$currencySymbol${String.format(Locale.US, "%,.0f", totalPendingFriendLoans)}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFA7F3D0),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Debt Owed (-)", fontSize = 9.5.sp, color = Color.White.copy(alpha = 0.78f))
                                Text(
                                    text = if (isDiscreet) "••••" else "-$currencySymbol${String.format(Locale.US, "%,.0f", totalDebtOwed)}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFCA5A5),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Friends Loans Ledger Section Header
        item(key = "friend_loans_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Friends & Personal Loans",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextDark
                    )
                    Text(
                        text = if (isDiscreet) "Receivables: ••••" else "Pending receivables: $currencySymbol${String.format(Locale.US, "%,.0f", totalPendingFriendLoans)}",
                        fontSize = 11.5.sp,
                        color = TextMuted
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onEditOpeningLoans,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        border = BorderStroke(0.8.dp, BorderLight)
                    ) {
                        Text("Opening", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TextDark)
                    }
                    Button(
                        onClick = { onOpenLendSheet("") },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SoftTeal)
                    ) {
                        Text("+ Lend", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }

        if (openingFriendLoans > 0.0) {
            item(key = "opening_friend_loans_chip") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onEditOpeningLoans() },
                    shape = RoundedCornerShape(12.dp),
                    color = SoftTealLight.copy(alpha = 0.6f),
                    border = BorderStroke(0.6.dp, SoftTeal.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Includes Pre-MyFin Opening Receivable",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SoftTeal
                        )
                        Text(
                            text = if (isDiscreet) "•••• • Edit" else "$currencySymbol${String.format(Locale.US, "%,.0f", openingFriendLoans)} • Edit",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = SoftTeal
                        )
                    }
                }
            }
        }

        if (friendLoans.isEmpty()) {
            item(key = "friend_loans_empty") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = CardWhite,
                    border = BorderStroke(0.8.dp, BorderLight)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No Friend Loans Tracked Yet",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap '+ Lend' or log transactions under 'Personal Loans (Friends & Family)' (with person name in Notes) to track balances per person.",
                            fontSize = 11.5.sp,
                            color = TextMuted
                        )
                    }
                }
            }
        } else {
            items(friendLoans, key = { "friend_${it.name}" }) { person ->
                FriendLoanPersonCard(
                    person = person,
                    currencySymbol = currencySymbol,
                    isDiscreet = isDiscreet,
                    onPayback = { onOpenPaybackSheet(person.name) },
                    onLendMore = { onOpenLendSheet(person.name) },
                    onWriteOffNpa = { onOpenNpaSheet(person.name) }
                )
            }
        }

        // 3. Debt & Financial Liabilities Section Header
        item(key = "debt_liabilities_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Debt & Liabilities",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextDark
                    )
                    Text(
                        text = if (isDiscreet) "Total Owed: ••••" else "Outstanding total: $currencySymbol${String.format(Locale.US, "%,.0f", totalDebtOwed)}",
                        fontSize = 11.5.sp,
                        color = if (totalDebtOwed > 0.0) Error700 else TextMuted
                    )
                }
                Button(
                    onClick = onAddDebt,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text("+ Add Debt", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }

        if (debtHoldings.isEmpty()) {
            item(key = "debt_empty_state") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = CardWhite,
                    border = BorderStroke(0.8.dp, BorderLight)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Debt-Free Vault",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Success700
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Track credit cards, EMIs, personal loans, or family borrowings here to deduct liabilities from Realizable Net Worth.",
                            fontSize = 11.5.sp,
                            color = TextMuted
                        )
                    }
                }
            }
        } else {
            items(debtHoldings, key = { "debt_${it.entity.id}" }) { debtModel ->
                DebtHoldingCard(
                    debtModel = debtModel,
                    currencySymbol = currencySymbol,
                    isDiscreet = isDiscreet,
                    onPay = { onPayDebt(debtModel) },
                    onTopUp = { onTopUpDebt(debtModel) },
                    onEdit = { onEditDebt(debtModel.entity) }
                )
            }
        }
    }
}

@Composable
private fun FriendLoanPersonCard(
    person: FriendLoanPersonUiModel,
    currencySymbol: String,
    isDiscreet: Boolean,
    onPayback: () -> Unit,
    onLendMore: () -> Unit,
    onWriteOffNpa: () -> Unit
) {
    val isSettled = person.pendingAmount <= 0.0
    val badgeBg = if (isSettled) Success100 else SoftTealLight
    val badgeTint = if (isSettled) Success700 else SoftTeal

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CardWhite,
        border = BorderStroke(0.8.dp, BorderLight)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        modifier = Modifier.size(34.dp),
                        shape = CircleShape,
                        color = badgeBg
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = person.name.firstOrNull()?.uppercaseChar()?.toString() ?: "F",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black,
                                color = badgeTint
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = person.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isDiscreet) "Lent •••• • Repaid ••••" else "Lent $currencySymbol${String.format(Locale.US, "%,.0f", person.totalLent)} • Repaid $currencySymbol${String.format(Locale.US, "%,.0f", person.totalRepaid)}" +
                                if (person.totalNpa > 0.0) " • NPA $currencySymbol${String.format(Locale.US, "%,.0f", person.totalNpa)}" else "",
                            fontSize = 10.5.sp,
                            color = TextMuted
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeBg
                ) {
                    Text(
                        text = when {
                            isDiscreet -> "••••"
                            isSettled -> "Settled"
                            else -> "Owes $currencySymbol${String.format(Locale.US, "%,.0f", person.pendingAmount)}"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeTint,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (!person.isOpeningBalance || person.pendingAmount > 0.0) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isSettled) {
                        OutlinedButton(
                            onClick = onPayback,
                            modifier = Modifier.weight(1f).height(34.dp),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            border = BorderStroke(0.8.dp, Success500.copy(alpha = 0.5f))
                        ) {
                            Text("Payback", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Success700)
                        }
                    }
                    OutlinedButton(
                        onClick = onLendMore,
                        modifier = Modifier.weight(1f).height(34.dp),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        border = BorderStroke(0.8.dp, SoftTeal.copy(alpha = 0.5f))
                    ) {
                        Text("Lend More", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SoftTeal)
                    }
                    if (!isSettled) {
                        OutlinedButton(
                            onClick = onWriteOffNpa,
                            modifier = Modifier.height(34.dp),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            border = BorderStroke(0.8.dp, Error500.copy(alpha = 0.45f))
                        ) {
                            Text("NPA", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Error700)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DebtHoldingCard(
    debtModel: DebtHoldingUiModel,
    currencySymbol: String,
    isDiscreet: Boolean,
    onPay: () -> Unit,
    onTopUp: () -> Unit,
    onEdit: () -> Unit
) {
    val debt = debtModel.entity
    val isPaidOff = debtModel.remainingAmount <= 0.0

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onEdit() },
        shape = RoundedCornerShape(16.dp),
        color = CardWhite,
        border = BorderStroke(0.8.dp, BorderLight)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isPaidOff) Success100 else Error100
                        ) {
                            Text(
                                text = debt.debtType,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isPaidOff) Success700 else Error700,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (debt.lenderOrCard.isNotBlank()) {
                            Text(
                                text = debt.lenderOrCard,
                                fontSize = 10.5.sp,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = debt.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (debt.monthlyEmi > 0.0 || !debt.linkedSubcategory.isNullOrBlank()) {
                        val subtitleParts = buildList {
                            if (debt.monthlyEmi > 0.0 && !isDiscreet) {
                                add("EMI $currencySymbol${String.format(Locale.US, "%,.0f", debt.monthlyEmi)}/mo")
                            }
                            debt.linkedSubcategory?.takeIf { it.isNotBlank() }?.let { add("Linked: $it") }
                        }
                        if (subtitleParts.isNotEmpty()) {
                            Text(
                                text = subtitleParts.joinToString(" • "),
                                fontSize = 10.5.sp,
                                color = TextMuted
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (isDiscreet) "••••" else if (isPaidOff) "Paid Off" else "$currencySymbol${String.format(Locale.US, "%,.0f", debtModel.remainingAmount)}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        color = if (isPaidOff) Success700 else Error700
                    )
                    Text(
                        text = "remaining",
                        fontSize = 9.5.sp,
                        color = TextMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(BorderLight.copy(alpha = 0.7f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(debtModel.progressFraction)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(if (isPaidOff) Success500 else Primary500)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isDiscreet) "Paid •••• of ••••" else "Paid $currencySymbol${String.format(Locale.US, "%,.0f", debtModel.totalPaid)} of $currencySymbol${String.format(Locale.US, "%,.0f", debt.totalPrincipal)}",
                    fontSize = 10.5.sp,
                    color = TextMuted
                )
                Text(
                    text = "${(debtModel.progressFraction * 100f).toInt()}%",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Primary700
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPay,
                    modifier = Modifier.weight(1.2f).height(34.dp),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text("Pay / EMI", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                OutlinedButton(
                    onClick = onTopUp,
                    modifier = Modifier.weight(1f).height(34.dp),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    border = BorderStroke(0.8.dp, BorderLight)
                ) {
                    Text("Top-Up", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TextDark)
                }
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.height(34.dp),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    border = BorderStroke(0.8.dp, BorderLight)
                ) {
                    Text("Edit", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TextMuted)
                }
            }
        }
    }
}

@Composable
private fun AddEditDebtSheet(
    initialDebt: DebtEntity?,
    currencySymbol: String,
    debtSubcategories: List<String>,
    onDismiss: () -> Unit,
    onSave: (DebtEntity) -> Unit,
    onDelete: (DebtEntity) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(initialDebt) { mutableStateOf(initialDebt?.name ?: "") }
    var lenderOrCard by remember(initialDebt) { mutableStateOf(initialDebt?.lenderOrCard ?: "") }
    var debtType by remember(initialDebt) { mutableStateOf(initialDebt?.debtType ?: "EMI") }
    var totalPrincipalText by remember(initialDebt) {
        mutableStateOf(
            if ((initialDebt?.totalPrincipal ?: 0.0) > 0.0) String.format(Locale.US, "%.0f", initialDebt?.totalPrincipal ?: 0.0) else ""
        )
    }
    var manualPaidText by remember(initialDebt) {
        mutableStateOf(
            if ((initialDebt?.manualPaidOffset ?: 0.0) > 0.0) String.format(Locale.US, "%.0f", initialDebt?.manualPaidOffset ?: 0.0) else ""
        )
    }
    var monthlyEmiText by remember(initialDebt) {
        mutableStateOf(
            if ((initialDebt?.monthlyEmi ?: 0.0) > 0.0) String.format(Locale.US, "%.0f", initialDebt?.monthlyEmi ?: 0.0) else ""
        )
    }
    var linkedSubcategory by remember(initialDebt) { mutableStateOf(initialDebt?.linkedSubcategory ?: "Credit Cards & EMI") }
    var notes by remember(initialDebt) { mutableStateOf(initialDebt?.notes ?: "") }
    var showSubcatMenu by remember { mutableStateOf(false) }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 26.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 22.dp, vertical = 10.dp)
        ) {
            Text(
                text = if (initialDebt == null) "Add Debt / Liability" else "Edit Debt",
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextDark
            )
            Text(
                text = "Deducted from Realizable Net Worth automatically",
                fontSize = 11.5.sp,
                color = TextMuted
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Debt / Card / Loan Name") },
                placeholder = { Text("e.g. HDFC Regalia Card, Car EMI") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = lenderOrCard,
                onValueChange = { lenderOrCard = it },
                label = { Text("Lender / Bank (Optional)") },
                placeholder = { Text("e.g. HDFC Bank, Friend Name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text("Type", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = TextDark)
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DEBT_TYPES) { typeOption ->
                    val selected = debtType == typeOption
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) Primary50 else CanvasLight,
                        border = BorderStroke(1.dp, if (selected) Primary600 else BorderLight),
                        modifier = Modifier.clickable { debtType = typeOption }
                    ) {
                        Text(
                            text = typeOption,
                            fontSize = 11.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) PrimaryTextOnSoft else TextDark,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = totalPrincipalText,
                    onValueChange = { totalPrincipalText = sanitizeDecimalAmount(it) },
                    label = { Text("Principal ($currencySymbol)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = manualPaidText,
                    onValueChange = { manualPaidText = sanitizeDecimalAmount(it) },
                    label = { Text("Paid So Far ($currencySymbol)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                OutlinedTextField(
                    value = monthlyEmiText,
                    onValueChange = { monthlyEmiText = sanitizeDecimalAmount(it) },
                    label = { Text("EMI / mo (Opt.)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )

                Box(modifier = Modifier.weight(1f).padding(top = 6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CanvasLight,
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showSubcatMenu = true }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Sync Category", fontSize = 9.5.sp, color = TextMuted, maxLines = 1)
                                Text(
                                    text = linkedSubcategory.ifBlank { "None" },
                                    fontSize = 12.5.sp,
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
                        expanded = showSubcatMenu,
                        onDismissRequest = { showSubcatMenu = false },
                        modifier = Modifier.background(PopupSurface)
                    ) {
                        (debtSubcategories + "None").distinct().forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option, color = TextDark, fontSize = 13.sp) },
                                onClick = {
                                    linkedSubcategory = if (option == "None") "" else option
                                    showSubcatMenu = false
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (Optional)") },
                placeholder = { Text("Account last 4 digits, due date, etc.") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (initialDebt != null) {
                    OutlinedButton(
                        onClick = { onDelete(initialDebt) },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Error700),
                        border = BorderStroke(1.dp, Error500.copy(alpha = 0.5f))
                    ) {
                        Text("Delete", fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    onClick = {
                        val trimmed = name.trim()
                        val principal = totalPrincipalText.toDoubleOrNull() ?: 0.0
                        if (trimmed.isBlank() || principal <= 0.0) {
                            Toast.makeText(context, "Enter debt name and valid principal amount", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        onSave(
                            DebtEntity(
                                id = initialDebt?.id ?: 0L,
                                name = trimmed,
                                lenderOrCard = lenderOrCard.trim(),
                                debtType = debtType,
                                totalPrincipal = principal,
                                manualPaidOffset = manualPaidText.toDoubleOrNull() ?: 0.0,
                                monthlyEmi = monthlyEmiText.toDoubleOrNull() ?: 0.0,
                                linkedSubcategory = linkedSubcategory.takeIf { it.isNotBlank() },
                                notes = notes.trim(),
                                isArchived = initialDebt?.isArchived ?: false
                            )
                        )
                    },
                    modifier = Modifier.weight(1.4f).height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text(
                        text = if (initialDebt == null) "Save Debt" else "Update Debt",
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun RecordDebtPaymentDialog(
    debtModel: DebtHoldingUiModel,
    currencySymbol: String,
    activeAccounts: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, accountName: String, logToLedger: Boolean) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var amountText by remember(debtModel.entity.id) {
        val suggested = if (debtModel.entity.monthlyEmi > 0.0) debtModel.entity.monthlyEmi else debtModel.remainingAmount
        mutableStateOf(if (suggested > 0.0) String.format(Locale.US, "%.0f", suggested) else "")
    }
    var selectedAccount by remember(activeAccounts) {
        mutableStateOf(activeAccounts.firstOrNull() ?: "Main Vault")
    }
    var logToLedger by remember { mutableStateOf(true) }
    var showAccountMenu by remember { mutableStateOf(false) }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 26.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text("Pay ${debtModel.entity.name}", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = TextDark)
                Text(
                    text = "Remaining balance: $currencySymbol${String.format(Locale.US, "%,.0f", debtModel.remainingAmount)}",
                    fontSize = 12.sp,
                    color = TextMuted
                )
            }
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = sanitizeDecimalAmount(it) },
                label = { Text("Payment Amount ($currencySymbol)", maxLines = 1) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Log transaction in Ledger", fontSize = 12.5.sp, color = TextDark, fontWeight = FontWeight.Medium)
                Switch(checked = logToLedger, onCheckedChange = { logToLedger = it })
            }
            if (logToLedger && activeAccounts.isNotEmpty()) {
                Box {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CanvasLight,
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showAccountMenu = true }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Pay From Vault", fontSize = 10.sp, color = TextMuted)
                                Text(selectedAccount, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = TextDark)
                            }
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = TextMuted)
                        }
                    }
                    DropdownMenu(
                        expanded = showAccountMenu,
                        onDismissRequest = { showAccountMenu = false },
                        modifier = Modifier.background(PopupSurface)
                    ) {
                        activeAccounts.forEach { acc ->
                            DropdownMenuItem(
                                text = { Text(acc, color = TextDark) },
                                onClick = {
                                    selectedAccount = acc
                                    showAccountMenu = false
                                }
                            )
                        }
                    }
                }
            }
            Button(
                onClick = {
                    val parsed = amountText.toDoubleOrNull()
                    if (parsed == null || parsed <= 0.0) {
                        Toast.makeText(context, "Enter a valid payment amount", Toast.LENGTH_SHORT).show()
                    } else {
                        onConfirm(parsed, selectedAccount, logToLedger)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Primary600)
            ) {
                Text("Record Payment", fontWeight = FontWeight.Bold, color = Color.White)
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun QuickTopUpDebtDialog(
    debtModel: DebtHoldingUiModel,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var addText by remember(debtModel.entity.id) { mutableStateOf("") }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 26.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text("Add to ${debtModel.entity.name}", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = TextDark)
                Text(
                    text = "Principal: $currencySymbol${String.format(Locale.US, "%,.0f", debtModel.entity.totalPrincipal)} • Left: $currencySymbol${String.format(Locale.US, "%,.0f", debtModel.remainingAmount)}",
                    fontSize = 12.sp,
                    color = TextMuted
                )
            }
            OutlinedTextField(
                value = addText,
                onValueChange = { addText = sanitizeDecimalAmount(it) },
                label = { Text("New Charge / Principal ($currencySymbol)", maxLines = 1) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    val parsed = addText.toDoubleOrNull()
                    if (parsed == null || parsed <= 0.0) {
                        Toast.makeText(context, "Enter a valid amount", Toast.LENGTH_SHORT).show()
                    } else {
                        onSave(parsed)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Primary600)
            ) {
                Text("Add Charge", fontWeight = FontWeight.Bold, color = Color.White)
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun FriendLoanActionSheet(
    initialName: String,
    initialMode: String,
    existingFriends: List<FriendLoanPersonUiModel>,
    activeAccounts: List<String>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSubmit: (friendName: String, amount: Double, accountName: String, mode: String) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var mode by remember(initialMode) { mutableStateOf(initialMode) }
    var friendName by remember(initialName) { mutableStateOf(initialName) }
    var amountText by remember { mutableStateOf("") }
    var selectedAccount by remember(activeAccounts) {
        mutableStateOf(activeAccounts.firstOrNull() ?: "Main Vault")
    }
    var showAccountMenu by remember { mutableStateOf(false) }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 26.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 22.dp, vertical = 10.dp)
        ) {
            Text(
                text = "Friend Loan Ledger Entry",
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextDark
            )
            Text(
                text = "Tracks receivables per person cleanly in Ledger & Net Worth",
                fontSize = 11.5.sp,
                color = TextMuted
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(
                    "LEND" to "Lend Out",
                    "PAYBACK" to "Payback",
                    "NPA" to "Write-off NPA"
                ).forEach { (key, label) ->
                    val selected = mode == key
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) Primary50 else CanvasLight,
                        border = BorderStroke(1.dp, if (selected) Primary600 else BorderLight),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { mode = key }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) PrimaryTextOnSoft else TextDark,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (existingFriends.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(existingFriends.filter { !it.isOpeningBalance }) { existing ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (friendName.equals(existing.name, ignoreCase = true)) SoftTealLight else CanvasLight,
                            border = BorderStroke(0.8.dp, BorderLight),
                            modifier = Modifier.clickable { friendName = existing.name }
                        ) {
                            Text(
                                text = existing.name,
                                fontSize = 11.sp,
                                color = TextDark,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = friendName,
                onValueChange = { friendName = it },
                label = { Text("Friend / Family Member Name") },
                placeholder = { Text("e.g. Rahul, Priya") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = sanitizeDecimalAmount(it) },
                label = { Text("Amount ($currencySymbol)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (activeAccounts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Box {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CanvasLight,
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showAccountMenu = true }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(if (mode == "PAYBACK") "Deposit Into Vault" else "Vault / Account", fontSize = 10.sp, color = TextMuted)
                                Text(selectedAccount, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = TextDark)
                            }
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = TextMuted)
                        }
                    }
                    DropdownMenu(
                        expanded = showAccountMenu,
                        onDismissRequest = { showAccountMenu = false },
                        modifier = Modifier.background(PopupSurface)
                    ) {
                        activeAccounts.forEach { acc ->
                            DropdownMenuItem(
                                text = { Text(acc, color = TextDark) },
                                onClick = {
                                    selectedAccount = acc
                                    showAccountMenu = false
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    val trimmedName = friendName.trim().ifBlank { "Friend" }
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (amt <= 0.0) {
                        Toast.makeText(context, "Enter a valid amount", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    onSubmit(trimmedName, amt, selectedAccount, mode)
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Primary600)
            ) {
                Text(
                    text = when (mode) {
                        "PAYBACK" -> "Record Payback Received"
                        "NPA" -> "Record NPA Write-off"
                        else -> "Record Loan Given"
                    },
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun OpeningFriendLoansDialog(
    initialAmount: Double,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var amtText by remember(initialAmount) {
        mutableStateOf(if (initialAmount > 0.0) String.format(Locale.US, "%.0f", initialAmount) else "")
    }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 26.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text("Pre-MyFin Opening Loans", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = TextDark)
                Text(
                    text = "Set money friends already owed you before Day 1 so receivables & Net Worth match reality.",
                    fontSize = 12.sp,
                    color = TextMuted
                )
            }
            OutlinedTextField(
                value = amtText,
                onValueChange = { amtText = sanitizeDecimalAmount(it) },
                label = { Text("Opening Receivable ($currencySymbol)", maxLines = 1) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    val parsed = amtText.ifBlank { "0" }.toDoubleOrNull()
                    if (parsed == null || parsed < 0.0) {
                        Toast.makeText(context, "Enter a valid non-negative amount", Toast.LENGTH_SHORT).show()
                    } else {
                        onSave(parsed)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Primary600)
            ) {
                Text("Save Opening Loans", fontWeight = FontWeight.Bold, color = Color.White)
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
