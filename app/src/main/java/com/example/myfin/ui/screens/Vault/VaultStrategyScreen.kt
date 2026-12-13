package com.example.myfin.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.myfin.data.AccountBalanceResult
import com.example.myfin.data.AccountEntity
import com.example.myfin.data.TransactionClassifier
import com.example.myfin.data.TransactionType
import com.example.myfin.data.TransferSubtype
import com.example.myfin.ui.BudgetViewModel
import com.example.myfin.ui.components.*
import com.example.myfin.ui.theme.*
import com.example.myfin.ui.util.CurrencyFormatter
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

enum class VaultTier(
    val title: String,
    val description: String,
    val icon: ImageVector
) {
    OPERATING("Operating", "Daily living & UPI spending", Icons.Default.AccountBalance),
    COMMITMENTS("Commitments", "AutoPay ring-fence & fixed bills", Icons.Default.CreditCard),
    FORTRESS("Fortress", "Emergency savings & sweep FDs", Icons.Default.Security),
    CASH("Cash", "Physical wallet & micro-spend", Icons.Default.Payments);

    val color: Color
        get() = when (this) {
            OPERATING -> Warning500
            COMMITMENTS -> Primary600
            FORTRESS -> SoftTeal
            CASH -> Success500
        }

    val softTextColor: Color
        get() = when (this) {
            OPERATING -> Warning700
            COMMITMENTS -> PrimaryTextOnSoft
            FORTRESS -> SoftTealTextOnSoft
            CASH -> Success700
        }

    val bgTint: Color
        get() = when (this) {
            OPERATING -> Warning100
            COMMITMENTS -> Primary100
            FORTRESS -> SoftTealLight
            CASH -> Success100
        }
}

data class SuccessReceiptPayload(
    val subtitle: String,
    val headline: String,
    val description: String,
    val buttonText: String = "Done"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultStrategyScreen(
    viewModel: BudgetViewModel,
    onOpenDrawer: () -> Unit,
    onNavigateToDashboard: () -> Unit = {},
    onNavigateToPlanner: () -> Unit = {},
    onNavigateToTaxonomy: () -> Unit = {},
    onNavigateToVaultAnalytics: () -> Unit = {},
    onNavigateToVaultSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val uiState by viewModel.monthlyUiState.collectAsState()
    val userProfile by viewModel.userProfile.collectAsState()
    val avgMonthlySpend by viewModel.averageMonthlySpend.collectAsState()

    val (isDockVisible, scrollConnection) = rememberAutoScrollVisibilityConnection()

    var showHelpDialog by remember { mutableStateOf(false) }
    var receiptPayload by remember { mutableStateOf<SuccessReceiptPayload?>(null) }

    var showTransferSheet by remember { mutableStateOf(false) }
    var showAddAccountSheet by remember { mutableStateOf(false) }
    var showRoutingDetailsSheet by remember { mutableStateOf(false) }
    var showReorderSheet by remember { mutableStateOf(false) }
    var showDigitalTwinSheet by remember { mutableStateOf(false) }
    val isDiscreetMode by viewModel.isDiscreetMode.collectAsState()
    val cashflowTwin by viewModel.cashflowTwinProjection.collectAsState()

    var editingAccount by remember { mutableStateOf<AccountBalanceResult?>(null) }
    var pendingEditConfirmation by remember { mutableStateOf<PendingAccountEditConfirmation?>(null) }
    var accountToDelete by remember { mutableStateOf<AccountEntity?>(null) }

    val displayAccounts = remember(uiState.activeAccounts) {
        uiState.activeAccounts
    }
    val archivedAccounts = remember(uiState.archivedAccounts) {
        uiState.archivedAccounts
    }

    // Bank Cards Carousel Scroll & Snap State
    val bankCardsListState = rememberLazyListState()
    val bankCardsSnapBehavior = rememberSnapFlingBehavior(lazyListState = bankCardsListState)

    // Automatically detect which card is centered in focus
    val focusedCardIndex by remember {
        derivedStateOf {
            val layoutInfo = bankCardsListState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) {
                0
            } else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                visibleItems.minByOrNull { item ->
                    val itemCenter = item.offset + item.size / 2
                    abs(itemCenter - viewportCenter)
                }?.index ?: 0
            }
        }
    }

    var activeSelectedCardIndex by remember { mutableIntStateOf(0) }
    var isProgrammaticScroll by remember { mutableStateOf(false) }

    LaunchedEffect(focusedCardIndex, isProgrammaticScroll) {
        if (!isProgrammaticScroll && displayAccounts.isNotEmpty()) {
            activeSelectedCardIndex = focusedCardIndex.coerceIn(0, displayAccounts.size - 1)
        }
    }

    LaunchedEffect(displayAccounts.size) {
        if (displayAccounts.isNotEmpty() && activeSelectedCardIndex >= displayAccounts.size) {
            activeSelectedCardIndex = displayAccounts.size - 1
        }
    }

    val activeAccount = remember(displayAccounts, activeSelectedCardIndex) {
        displayAccounts.getOrNull(activeSelectedCardIndex.coerceIn(0, (displayAccounts.size - 1).coerceAtLeast(0)))
    }

    val accountNames = remember(displayAccounts) { displayAccounts.map { it.accountName } }

    // Net Vault Capital scope
    val netVaultCapital = remember(displayAccounts) { displayAccounts.sumOf { it.currentBalance } }
    val opTotal = remember(displayAccounts) {
        displayAccounts.filter { resolveAccountVaultTier(it.accountType) == VaultTier.OPERATING }.sumOf { it.currentBalance }
    }
    val comTotal = remember(displayAccounts) {
        displayAccounts.filter { resolveAccountVaultTier(it.accountType) == VaultTier.COMMITMENTS }.sumOf { it.currentBalance }
    }
    val fortTotal = remember(displayAccounts) {
        displayAccounts.filter { resolveAccountVaultTier(it.accountType) == VaultTier.FORTRESS }.sumOf { it.currentBalance }
    }
    val cashTotal = remember(displayAccounts) {
        displayAccounts.filter { resolveAccountVaultTier(it.accountType) == VaultTier.CASH }.sumOf { it.currentBalance }
    }

    // Unified Fortress split tied directly to ViewModel metrics
    val fortressFd = uiState.fortressFdBalance
    val emergencyTarget = uiState.fortressTarget
    val sweepThreshold = userProfile.fortressSweepThreshold
    val fortressSavings = remember(fortTotal, fortressFd) {
        (fortTotal - fortressFd).coerceAtLeast(0.0)
    }
    val fortressCushionDeficit = remember(fortressSavings, sweepThreshold) {
        if (sweepThreshold > 0.0) (sweepThreshold - fortressSavings).coerceAtLeast(0.0) else 0.0
    }
    val fdDeficit = remember(fortressFd, emergencyTarget) {
        if (emergencyTarget > 0.0) (emergencyTarget - fortressFd).coerceAtLeast(0.0) else 0.0
    }
    val targetLabel = if (userProfile.fortressManualTarget > 0.0) "Manual" else "${userProfile.fortressEmergencyMonths}M"

    // Complete transaction stream for the active account (unaffected by Monthly Ledger search/filters)
    val activeAccountTxs = remember(uiState.unfilteredTransactions, activeAccount?.accountName) {
        val name = activeAccount?.accountName.orEmpty()
        uiState.unfilteredTransactions.filter { tx ->
            !TransactionClassifier.isNpaWriteOff(tx) &&
                (tx.accountName.equals(name, ignoreCase = true) ||
                    tx.toAccountName?.equals(name, ignoreCase = true) == true)
        }
    }

    val activeExpenses = remember(activeAccountTxs, activeAccount?.accountName) {
        val name = activeAccount?.accountName.orEmpty()
        activeAccountTxs.filter { it.type == TransactionType.EXPENSE && it.accountName.equals(name, ignoreCase = true) }
            .sumOf { it.amount }
    }
    val activeAssets = remember(activeAccountTxs, activeAccount?.accountName) {
        val name = activeAccount?.accountName.orEmpty()
        activeAccountTxs.filter { it.type == TransactionType.ASSET && it.accountName.equals(name, ignoreCase = true) }
            .sumOf { it.amount }
    }
    val activeIncome = remember(activeAccountTxs, activeAccount?.accountName) {
        val name = activeAccount?.accountName.orEmpty()
        activeAccountTxs.filter { it.type == TransactionType.INCOME && it.accountName.equals(name, ignoreCase = true) }
            .sumOf { it.amount }
    }

    val activeTransfersOut = remember(activeAccountTxs, activeAccount?.accountName) {
        val name = activeAccount?.accountName.orEmpty()
        activeAccountTxs.filter { it.type == TransactionType.TRANSFER && it.accountName.equals(name, ignoreCase = true) }
            .sumOf { it.amount }
    }
    val activeFortressSweeps = remember(activeAccountTxs, activeAccount?.accountName) {
        val name = activeAccount?.accountName.orEmpty()
        activeAccountTxs.filter {
            it.type == TransactionType.TRANSFER &&
            it.accountName.equals(name, ignoreCase = true) &&
            it.transferSubtype == TransferSubtype.WEALTH_ALLOCATION
        }.sumOf { it.amount }
    }
    val activeBillFundingTransfers = remember(activeAccountTxs, activeAccount?.accountName) {
        val name = activeAccount?.accountName.orEmpty()
        activeAccountTxs.filter {
            it.type == TransactionType.TRANSFER &&
            it.accountName.equals(name, ignoreCase = true) &&
            it.transferSubtype == TransferSubtype.BILL_FUNDING
        }.sumOf { it.amount }
    }
    val activeGeneralTransfers = remember(activeTransfersOut, activeFortressSweeps, activeBillFundingTransfers) {
        (activeTransfersOut - activeFortressSweeps - activeBillFundingTransfers).coerceAtLeast(0.0)
    }

    val activeTransfersIn = remember(activeAccountTxs, activeAccount?.accountName) {
        val name = activeAccount?.accountName.orEmpty()
        activeAccountTxs.filter { it.type == TransactionType.TRANSFER && it.toAccountName?.equals(name, ignoreCase = true) == true }
            .sumOf { it.amount }
    }

    val activeCorporateOutlays = remember(activeAccountTxs, activeAccount?.accountName) {
        val name = activeAccount?.accountName.orEmpty()
        activeAccountTxs.filter {
            it.accountName.equals(name, ignoreCase = true) && TransactionClassifier.isCorporateOutlay(it)
        }.sumOf { it.amount }
    }
    val activeCorporateInflows = remember(activeAccountTxs, activeAccount?.accountName) {
        val name = activeAccount?.accountName.orEmpty()
        activeAccountTxs.filter {
            it.accountName.equals(name, ignoreCase = true) && TransactionClassifier.isCorporateReimbursement(it)
        }.sumOf { it.amount }
    }

    val daysRemaining = remember(uiState.metrics.daysUntilPayday) {
        uiState.metrics.daysUntilPayday.coerceAtLeast(1)
    }

    val normalizedDailyBurn = remember(avgMonthlySpend) {
        max(avgMonthlySpend / 30.0, 100.0)
    }

    val runwayDays = remember(activeAccount?.currentBalance, normalizedDailyBurn) {
        val bal = activeAccount?.currentBalance ?: 0.0
        if (bal > 0) (bal / normalizedDailyBurn).toInt() else 0
    }

    val pendingBillsForAccount = remember(uiState.fixedBills, activeAccount?.accountName) {
        val name = activeAccount?.accountName.orEmpty()
        uiState.fixedBills.filter { bill ->
            !bill.isPaid &&
                bill.type != TransactionType.INCOME &&
                !(bill.type == TransactionType.CORPORATE &&
                    TransactionClassifier.REIMBURSEMENT_CATEGORIES.any { it.equals(bill.category.trim(), ignoreCase = true) }) &&
                bill.accountName.equals(name, ignoreCase = true)
        }
    }
    val totalPendingBillsAmount = remember(pendingBillsForAccount) {
        pendingBillsForAccount.sumOf { it.amount }
    }

    val mabBuffer = remember(activeAccount) { activeAccount?.minBalance ?: 0.0 }
    val excessCompanyAdvance = uiState.reimbursementStatus.excessAdvanceHeld

    // Account-specific sweep surplus calculation (prevents global pool surplus bleed onto small balance accounts)
    val calculatedSweepSurplus = remember(
        activeAccount?.currentBalance,
        totalPendingBillsAmount,
        normalizedDailyBurn,
        daysRemaining,
        mabBuffer,
        excessCompanyAdvance
    ) {
        val bal = activeAccount?.currentBalance ?: 0.0
        val spendProtection = normalizedDailyBurn * daysRemaining
        (bal - mabBuffer - totalPendingBillsAmount - spendProtection - excessCompanyAdvance).coerceAtLeast(0.0)
    }

    val fabActions = remember {
        listOf(
            DockFabAction(
                icon = Icons.Default.AddCard,
                label = "Add Account",
                onClick = { showAddAccountSheet = true }
            ),
            DockFabAction(
                icon = Icons.Default.SyncAlt,
                label = "Sweep / Transfer",
                onClick = { showTransferSheet = true }
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasLight)
            .nestedScroll(scrollConnection)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = "Drawer",
                        tint = TextDark,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Text(
                    text = "3-Vault Strategy",
                    fontWeight = FontWeight.Black,
                    fontSize = 17.sp,
                    color = TextDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                )

                Surface(
                    modifier = Modifier.heightIn(min = 44.dp),
                    shape = AppShapes.pill,
                    color = CardWhite,
                    border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.7f)),
                    shadowElevation = if (AppThemeState.isPitchBlack) 0.dp else 2.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.toggleDiscreetMode()
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = if (isDiscreetMode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (isDiscreetMode) "Disable discreet mode" else "Enable discreet mode",
                                tint = if (isDiscreetMode) PrimaryAccent else TextDark,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .width(0.8.dp)
                                .height(16.dp)
                                .background(BorderLight.copy(alpha = 0.8f))
                        )

                        IconButton(
                            onClick = onNavigateToVaultAnalytics,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.Default.Insights,
                                contentDescription = "Reports & Analytics",
                                tint = TextDark,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .width(0.8.dp)
                                .height(16.dp)
                                .background(BorderLight.copy(alpha = 0.8f))
                        )

                        IconButton(
                            onClick = onNavigateToVaultSettings,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = "Vault Settings",
                                tint = PrimaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                contentPadding = PaddingValues(
                    top = 8.dp,
                    bottom = 116.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                )
            ) {
                // Top Strategy Carousel
                item(key = "top_strategy_carousel") {
                    val strategyCarouselState = rememberLazyListState()
                    val strategySnapBehavior = rememberSnapFlingBehavior(lazyListState = strategyCarouselState)

                    LazyRow(
                        state = strategyCarouselState,
                        flingBehavior = strategySnapBehavior,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(start = 4.dp, end = 4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // Card 1: Vault Asset Allocation
                        item {
                            val opFraction = if (netVaultCapital > 0) (opTotal / netVaultCapital).toFloat().coerceIn(0f, 1f) else 0f
                            val comFraction = if (netVaultCapital > 0) (comTotal / netVaultCapital).toFloat().coerceIn(0f, 1f) else 0f
                            val fortFraction = if (netVaultCapital > 0) (fortTotal / netVaultCapital).toFloat().coerceIn(0f, 1f) else 0f
                            val cashFraction = if (netVaultCapital > 0) (cashTotal / netVaultCapital).toFloat().coerceIn(0f, 1f) else 0f

                            Surface(
                                modifier = Modifier
                                    .fillParentMaxWidth(0.92f)
                                    .widthIn(max = 320.dp)
                                    .heightIn(min = 222.dp)
                                    .shadow(if (AppThemeState.isPitchBlack) 0.dp else 3.dp, AppShapes.card),
                                shape = AppShapes.card,
                                color = CardWhite,
                                border = BorderStroke(0.8.dp, Primary200)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 222.dp)
                                        .background(HeroCardGradient)
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(
                                                text = "Vault Asset Allocation",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.5.sp,
                                                color = TextDark,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Capital distribution across 4 vault tiers",
                                                fontSize = 10.5.sp,
                                                color = TextMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        IconButton(
                                            onClick = { showHelpDialog = true },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .background(Primary50),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Default.HelpOutline,
                                                    contentDescription = "Help Guide",
                                                    tint = PrimaryTextOnSoft,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier.size(100.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            FourWayDonutAllocationChart(
                                                opFraction = opFraction,
                                                comFraction = comFraction,
                                                fortFraction = fortFraction,
                                                cashFraction = cashFraction,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier.padding(horizontal = 10.dp)
                                            ) {
                                                val animatedNetVault = rememberAnimatedAmount(netVaultCapital)
                                                Text("Net Vault", fontSize = 10.sp, color = TextMuted, fontWeight = FontWeight.Medium)
                                                Text(
                                                    text = if (isDiscreetMode) "••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", animatedNetVault)}",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = TextDark,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            val maskAmt = { v: Double -> if (isDiscreetMode) "••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", v)}" }
                                            AllocationStatPill(
                                                title = "Operating",
                                                percentage = if (netVaultCapital > 0) ((opTotal / netVaultCapital) * 100).toInt() else 0,
                                                color = VaultTier.OPERATING.color,
                                                amount = maskAmt(opTotal)
                                            )
                                            AllocationStatPill(
                                                title = "Commitments",
                                                percentage = if (netVaultCapital > 0) ((comTotal / netVaultCapital) * 100).toInt() else 0,
                                                color = VaultTier.COMMITMENTS.color,
                                                amount = maskAmt(comTotal)
                                            )
                                            AllocationStatPill(
                                                title = "Fortress",
                                                percentage = if (netVaultCapital > 0) ((fortTotal / netVaultCapital) * 100).toInt() else 0,
                                                color = VaultTier.FORTRESS.color,
                                                amount = maskAmt(fortTotal)
                                            )
                                            AllocationStatPill(
                                                title = "Cash",
                                                percentage = if (netVaultCapital > 0) ((cashTotal / netVaultCapital) * 100).toInt() else 0,
                                                color = VaultTier.CASH.color,
                                                amount = maskAmt(cashTotal)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Card 2: Fortress Vault Split
                        item {
                            Surface(
                                modifier = Modifier
                                    .fillParentMaxWidth(0.92f)
                                    .widthIn(max = 320.dp)
                                    .heightIn(min = 222.dp)
                                    .shadow(if (AppThemeState.isPitchBlack) 0.dp else 3.dp, AppShapes.card),
                                shape = AppShapes.card,
                                color = CardWhite,
                                border = BorderStroke(0.8.dp, SoftTeal.copy(alpha = 0.28f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 222.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    CardWhite,
                                                    SoftTealLight.copy(alpha = 0.45f)
                                                )
                                            )
                                        )
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .background(SoftTealLight),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Default.Security,
                                                    contentDescription = null,
                                                    tint = SoftTealTextOnSoft,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Fortress Vault Split",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.5.sp,
                                                    color = TextDark,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "Liquid Cushion vs. Emergency FD",
                                                    fontSize = 10.sp,
                                                    color = TextMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        Surface(
                                            shape = AppShapes.pill,
                                            color = when {
                                                fortressCushionDeficit > 0 -> Warning100
                                                emergencyTarget > 0 && fdDeficit <= 0 -> SoftTealLight
                                                fortressFd > 0 -> SoftTealLight
                                                else -> Success100
                                            }
                                        ) {
                                            Text(
                                                text = when {
                                                    fortressCushionDeficit > 0 -> "Filling Cushion"
                                                    emergencyTarget > 0 && fdDeficit <= 0 -> "Goal 100%"
                                                    fortressFd > 0 -> "FD Active"
                                                    else -> "Cushion Full"
                                                },
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = when {
                                                    fortressCushionDeficit > 0 -> Warning700
                                                    emergencyTarget > 0 && fdDeficit <= 0 -> SoftTealTextOnSoft
                                                    fortressFd > 0 -> SoftTealTextOnSoft
                                                    else -> Success700
                                                },
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Column {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.5.dp)
                                                .clip(RoundedCornerShape(3.5.dp))
                                                .background(CanvasLight)
                                        ) {
                                            if (fortTotal > 0.0) {
                                                val cushionRatio = (fortressSavings / fortTotal).toFloat().coerceIn(0f, 1f)
                                                val fdRatio = (fortressFd / fortTotal).toFloat().coerceIn(0f, 1f)
                                                if (cushionRatio > 0f) {
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(cushionRatio.coerceAtLeast(0.01f))
                                                            .fillMaxHeight()
                                                            .background(SoftTeal)
                                                    )
                                                }
                                                if (fdRatio > 0f) {
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(fdRatio.coerceAtLeast(0.01f))
                                                            .fillMaxHeight()
                                                            .background(Primary700)
                                                    )
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(10.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(SoftTeal))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Liquid Cushion", fontSize = 10.5.sp, color = TextMuted, fontWeight = FontWeight.SemiBold)
                                                }
                                                Spacer(modifier = Modifier.height(1.5.dp))
                                                Text(
                                                    text = if (isDiscreetMode) "••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", fortressSavings)}",
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TextDark,
                                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                )
                                                Text(
                                                    text = if (sweepThreshold > 0.0) {
                                                        if (isDiscreetMode) "Cap: ••••" else "Cap: ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", sweepThreshold)}"
                                                    } else "No Cap Set",
                                                    fontSize = 10.sp,
                                                    color = TextMuted,
                                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                )
                                            }

                                            Box(
                                                modifier = Modifier
                                                    .height(28.dp)
                                                    .width(1.dp)
                                                    .background(BorderLight.copy(alpha = 0.7f))
                                            )

                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(start = 10.dp)
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(PrimaryAccent))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Emergency FD", fontSize = 10.5.sp, color = TextMuted, fontWeight = FontWeight.SemiBold)
                                                }
                                                Spacer(modifier = Modifier.height(1.5.dp))
                                                Text(
                                                    text = if (isDiscreetMode) "••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", fortressFd)}",
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (fortressFd > 0) PrimaryAccent else TextMuted,
                                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                )
                                                Text(
                                                    text = if (emergencyTarget > 0.0) {
                                                        if (isDiscreetMode) "Goal: •••• ($targetLabel)" else "Goal: ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", emergencyTarget)} ($targetLabel)"
                                                    } else "Target Unset",
                                                    fontSize = 10.sp,
                                                    color = TextMuted,
                                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                )
                                            }
                                        }
                                    }

                                    Surface(
                                        shape = AppShapes.pill,
                                        color = if (fortressCushionDeficit > 0) Warning100 else SoftTealLight,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        val targetDesc = if (userProfile.fortressManualTarget > 0.0) "manual" else "${userProfile.fortressEmergencyMonths}M"
                                        val statusNotice = when {
                                            fortressCushionDeficit > 0 ->
                                                if (isDiscreetMode) "• Needs •••• to fill cushion before auto-booking FDs"
                                                else "• Needs ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", fortressCushionDeficit)} to fill cushion before auto-booking FDs"
                                            emergencyTarget > 0.0 && fdDeficit > 0 ->
                                                if (isDiscreetMode) "• Cushion full. FDs need •••• for $targetDesc target."
                                                else "• Cushion full. FDs need ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", fdDeficit)} for $targetDesc target."
                                            emergencyTarget > 0.0 && fdDeficit <= 0 ->
                                                "• Cushion full & $targetDesc Emergency FD target 100% funded!"
                                            else ->
                                                "• Liquid cushion full. Surplus actively sweeps to Emergency FDs."
                                        }
                                        Text(
                                            text = statusNotice,
                                            fontSize = 10.sp,
                                            color = if (fortressCushionDeficit > 0) Warning700 else SoftTealTextOnSoft,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Connected Bank Accounts Header
                item(key = "connected_accounts_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Text(
                                text = "Connected Bank Accounts",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                                color = TextDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (displayAccounts.size > 1) {
                                Spacer(modifier = Modifier.width(2.dp))
                                IconButton(
                                    onClick = { showReorderSheet = true },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Default.SwapVert, contentDescription = "Reorder", tint = PrimaryAccent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Text(
                            text = "Scroll or tap to focus",
                            fontSize = 11.sp,
                            color = TextMuted,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Physical Bank Cards Horizontal Carousel
                if (displayAccounts.isEmpty()) {
                    item(key = "empty_accounts") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = AppShapes.card,
                            color = CardWhite,
                            border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.6f))
                        ) {
                            Box(modifier = Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
                                Text("No active accounts found. Tap '+' to create one.", fontSize = 12.sp, color = TextMuted)
                            }
                        }
                    }
                } else {
                    item(key = "accounts_carousel") {
                        LazyRow(
                            state = bankCardsListState,
                            flingBehavior = bankCardsSnapBehavior,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp)
                        ) {
                            itemsIndexed(
                                items = displayAccounts,
                                key = { _, acc -> acc.accountName }
                            ) { idx, acc ->
                                val tier = resolveAccountVaultTier(acc.accountType)
                                val isSelected = activeSelectedCardIndex == idx
                                val cardPendingBills = remember(uiState.fixedBills, acc.accountName) {
                                    totalPendingBillsForAccount(acc.accountName, uiState.fixedBills)
                                }
                                val cardMabRadar = remember(cashflowTwin.accountRadars, acc.accountName) {
                                    cashflowTwin.accountRadars.firstOrNull {
                                        it.accountName.equals(acc.accountName, ignoreCase = true)
                                    }
                                }

                                SharedBankAccountPhysicalCard(
                                    account = acc,
                                    currencySymbol = userProfile.currencySymbol,
                                    tier = tier,
                                    isSelected = isSelected,
                                    showRole = true,
                                    pendingBillsAmount = cardPendingBills,
                                    isDiscreetMode = isDiscreetMode,
                                    projectedMabRadar = cardMabRadar,
                                    onSelect = {
                                        activeSelectedCardIndex = idx
                                        coroutineScope.launch {
                                            isProgrammaticScroll = true
                                            try {
                                                val layoutInfo = bankCardsListState.layoutInfo
                                                val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }
                                                if (itemInfo != null) {
                                                    val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                                                    val itemCenter = itemInfo.offset + itemInfo.size / 2
                                                    bankCardsListState.animateScrollBy((itemCenter - viewportCenter).toFloat())
                                                } else {
                                                    bankCardsListState.animateScrollToItem(idx)
                                                }
                                            } finally {
                                                isProgrammaticScroll = false
                                            }
                                        }
                                    },
                                    onEdit = { editingAccount = acc },
                                    modifier = Modifier.width(260.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(18.dp))
                    }
                }

                // Focused Account Cashflow Matrix & MAB Protection
                activeAccount?.let { acc ->
                    item(key = "focused_account_${acc.accountName}") {
                        val activeTier = resolveAccountVaultTier(acc.accountType)
                        val effectiveAvailableBalance = acc.currentBalance - totalPendingBillsForAccount(acc.accountName, uiState.fixedBills)
                        val isMabBreached = acc.minBalance > 0 && effectiveAvailableBalance < acc.minBalance
                        val deficit = (acc.minBalance - effectiveAvailableBalance).coerceAtLeast(0.0)
                        val vaultNowAlerts = remember(
                            acc.accountName,
                            acc.currentBalance,
                            isMabBreached,
                            deficit,
                            cashflowTwin,
                            isDiscreetMode,
                            userProfile.currencySymbol,
                            AppThemeState.isPitchBlack,
                            AppThemeState.lightTheme
                        ) {
                            buildVaultFocusedNowBarAlerts(
                                accountName = acc.accountName,
                                currentBalance = acc.currentBalance,
                                isImmediateBreach = isMabBreached,
                                immediateDeficit = deficit,
                                projection = cashflowTwin,
                                currencySymbol = userProfile.currencySymbol,
                                isDiscreet = isDiscreetMode,
                                onDefend = { showTransferSheet = true },
                                onInspectTwin = { showDigitalTwinSheet = true }
                            )
                        }

                        Text(
                            text = "Account Cashflow Matrix (${acc.accountName})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        VaultNowBar(
                            alerts = vaultNowAlerts,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(if (AppThemeState.isPitchBlack) 0.dp else 2.dp, AppShapes.card),
                            shape = AppShapes.card,
                            color = CardWhite,
                            border = BorderStroke(0.8.dp, if (isMabBreached) Error500.copy(alpha = 0.45f) else BorderLight.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    SharedMatrixMetricCell(
                                        title = "Normalized Daily Burn",
                                        value = if (isDiscreetMode) "••••/day" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", normalizedDailyBurn)}/day",
                                        icon = Icons.Default.Whatshot,
                                        iconColor = Error500,
                                        subtitle = "Baseline spend velocity",
                                        modifier = Modifier.weight(1f)
                                    )

                                    Spacer(modifier = Modifier.width(12.dp))

                                    SharedMatrixMetricCell(
                                        title = "Runway Buffer",
                                        value = "$runwayDays Days",
                                        icon = Icons.Default.Timer,
                                        iconColor = if (runwayDays >= 30) Success500 else Warning500,
                                        subtitle = "Coverage at baseline burn",
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                HorizontalDivider(color = BorderLight.copy(alpha = 0.6f), thickness = 0.8.dp)
                                Spacer(modifier = Modifier.height(12.dp))

                                Row(modifier = Modifier.fillMaxWidth()) {
                                    SharedMatrixMetricCell(
                                        title = "Ring-Fenced AutoPay",
                                        value = if (isDiscreetMode) "••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", totalPendingBillsForAccount(acc.accountName, uiState.fixedBills))}",
                                        icon = Icons.Default.Schedule,
                                        iconColor = PrimaryAccent,
                                        subtitle = "${pendingBillsForAccount.size} queued obligations",
                                        modifier = Modifier.weight(1f)
                                    )

                                    Spacer(modifier = Modifier.width(12.dp))

                                    val netDelta = (activeIncome + activeTransfersIn + activeCorporateInflows) -
                                            (activeExpenses + activeAssets + activeTransfersOut + activeCorporateOutlays)
                                    SharedMatrixMetricCell(
                                        title = "Net Cashflow",
                                        value = if (isDiscreetMode) "••••" else "${if (netDelta >= 0) "+" else "-"}${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", abs(netDelta))}",
                                        icon = if (netDelta >= 0) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                                        iconColor = if (netDelta >= 0) Success500 else Error500,
                                        subtitle = "Retained ledger delta",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Role-Adaptive Strategy Engine Card
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(if (AppThemeState.isPitchBlack) 0.dp else 2.dp, AppShapes.card)
                                .clip(AppShapes.card)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showRoutingDetailsSheet = true
                                },
                            shape = AppShapes.card,
                            color = CardWhite,
                            border = BorderStroke(1.dp, activeTier.color.copy(alpha = 0.28f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = when (activeTier) {
                                                VaultTier.OPERATING -> Icons.Default.Savings
                                                VaultTier.COMMITMENTS -> Icons.Default.CreditCard
                                                VaultTier.FORTRESS -> Icons.Default.Security
                                                VaultTier.CASH -> Icons.Default.Payments
                                            },
                                            contentDescription = null,
                                            tint = activeTier.color,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = when (activeTier) {
                                                VaultTier.OPERATING -> "Surplus Routing Engine"
                                                VaultTier.COMMITMENTS -> "AutoPay Commitment Shield"
                                                VaultTier.FORTRESS -> "Emergency Cushion & Sweep FD"
                                                VaultTier.CASH -> "Physical Wallet Buffer"
                                            },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = TextDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Surface(shape = AppShapes.pill, color = activeTier.bgTint) {
                                        Text(
                                            text = when (activeTier) {
                                                VaultTier.OPERATING -> if (calculatedSweepSurplus > 0) "Surplus Available" else "Buffer Protected"
                                                VaultTier.COMMITMENTS -> if (isMabBreached) "Shortfall Warning" else "Fully Shielded"
                                                VaultTier.FORTRESS -> if (fortressFd > 0) "FD Active" else "Cushion Filling"
                                                VaultTier.CASH -> "Micro Buffer"
                                            },
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = activeTier.softTextColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                val hasAnyOutflow = (activeExpenses + activeAssets + totalPendingBillsAmount + activeTransfersOut + activeCorporateOutlays) > 0.0
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(7.dp)
                                        .clip(CircleShape)
                                        .background(CanvasLight)
                                ) {
                                    if (!hasAnyOutflow) {
                                        Box(modifier = Modifier.fillMaxSize().background(BorderLight.copy(alpha = 0.5f)))
                                    } else {
                                        val totalOut = (activeExpenses + activeAssets + totalPendingBillsAmount + activeTransfersOut + activeCorporateOutlays).coerceAtLeast(1.0)
                                        if (activeExpenses + activeAssets > 0.0) {
                                            Box(modifier = Modifier.weight(((activeExpenses + activeAssets) / totalOut).toFloat().coerceAtLeast(0.05f)).fillMaxHeight().background(Warning500))
                                        }
                                        if (totalPendingBillsAmount > 0.0) {
                                            Box(modifier = Modifier.weight((totalPendingBillsAmount / totalOut).toFloat().coerceAtLeast(0.05f)).fillMaxHeight().background(Primary600))
                                        }
                                        if (activeBillFundingTransfers > 0.0) {
                                            Box(modifier = Modifier.weight((activeBillFundingTransfers / totalOut).toFloat().coerceAtLeast(0.05f)).fillMaxHeight().background(Primary400))
                                        }
                                        if (activeFortressSweeps > 0.0) {
                                            Box(modifier = Modifier.weight((activeFortressSweeps / totalOut).toFloat().coerceAtLeast(0.05f)).fillMaxHeight().background(SoftTeal))
                                        }
                                        if (activeGeneralTransfers > 0.0) {
                                            Box(modifier = Modifier.weight((activeGeneralTransfers / totalOut).toFloat().coerceAtLeast(0.05f)).fillMaxHeight().background(TextMuted))
                                        }
                                        if (activeCorporateOutlays > 0.0) {
                                            Box(modifier = Modifier.weight((activeCorporateOutlays / totalOut).toFloat().coerceAtLeast(0.05f)).fillMaxHeight().background(Warning700))
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(AppShapes.panel)
                                        .background(CanvasLight)
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = when (activeTier) {
                                                VaultTier.OPERATING -> if (calculatedSweepSurplus > 0) {
                                                    if (isDiscreetMode) "Sweepable: ••••" else "Sweepable: ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", calculatedSweepSurplus)}"
                                                } else "Zero Leakage Protected"
                                                VaultTier.COMMITMENTS -> if (isMabBreached) {
                                                    if (isDiscreetMode) "Deposit •••• to avoid bounce" else "Deposit ${userProfile.currencySymbol}${deficit.toInt()} to avoid bounce"
                                                } else "All queued obligations funded"
                                                VaultTier.FORTRESS -> if (fortressFd > 0) {
                                                    if (isDiscreetMode) "FD Sweep: ••••" else "FD Sweep: ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", fortressFd)}"
                                                } else {
                                                    if (isDiscreetMode) "Cushion: ••••" else "Cushion: ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", fortressSavings)}"
                                                }
                                                VaultTier.CASH -> "Physical cash reserved"
                                            },
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (activeTier == VaultTier.COMMITMENTS && isMabBreached) Error700 else TextDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text("Tap to view complete mathematical breakdown", fontSize = 10.sp, color = TextMuted)
                                    }

                                    val ctaColor = if (activeTier == VaultTier.COMMITMENTS && isMabBreached) Error500 else Primary600
                                    val isActionEnabled = when (activeTier) {
                                        VaultTier.OPERATING -> calculatedSweepSurplus > 0
                                        VaultTier.COMMITMENTS -> isMabBreached
                                        VaultTier.FORTRESS -> fortressFd > 0
                                        VaultTier.CASH -> true
                                    }
                                    Button(
                                        onClick = { showTransferSheet = true },
                                        enabled = isActionEnabled,
                                        shape = AppShapes.pill,
                                        border = if (isActionEnabled) null else BorderStroke(0.8.dp, BorderLight),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ctaColor,
                                            contentColor = contrastOnColor(ctaColor),
                                            disabledContainerColor = Neutral100,
                                            disabledContentColor = TextMuted
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.heightIn(min = 38.dp)
                                    ) {
                                        Text(
                                            text = when (activeTier) {
                                                VaultTier.OPERATING -> "Sweep Now"
                                                VaultTier.COMMITMENTS -> "Fund Vault"
                                                VaultTier.FORTRESS -> "Manage FD"
                                                VaultTier.CASH -> "Withdraw"
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = LocalContentColor.current
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Archived Accounts Section
                if (archivedAccounts.isNotEmpty()) {
                    item(key = "archived_accounts_section") {
                        Spacer(modifier = Modifier.height(20.dp))
                        Text(
                            text = "Archived Accounts (${archivedAccounts.size})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = TextMuted
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            archivedAccounts.forEach { acc ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = AppShapes.panel,
                                    color = CardWhite,
                                    border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.7f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = acc.accountName,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = TextMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (isDiscreetMode) "••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", acc.currentBalance)}",
                                                fontSize = 12.sp,
                                                color = TextMuted,
                                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                            )
                                        }

                                        TextButton(
                                            onClick = {
                                                viewModel.unarchiveAccount(acc.accountName)
                                                Toast.makeText(context, "Account unarchived", Toast.LENGTH_SHORT).show()
                                            }
                                        ) {
                                            Icon(Icons.Default.Unarchive, contentDescription = null, tint = PrimaryAccent, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Restore", fontSize = 12.sp, color = PrimaryAccent, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Bottom Navigation Dock
        AppBottomDock(
            currentSelection = NavigationTarget.VAULT_ACCOUNTS,
            onSelectTarget = { target ->
                when (target) {
                    NavigationTarget.MONTHLY_VIEW -> onNavigateToDashboard()
                    NavigationTarget.BUDGET_PLANNER -> onNavigateToPlanner()
                    NavigationTarget.DATA_SET -> onNavigateToTaxonomy()
                    NavigationTarget.REPORTS_ANALYTICS -> onNavigateToVaultAnalytics()
                    NavigationTarget.VAULT_ACCOUNTS -> {}
                    else -> {}
                }
            },
            fabActions = fabActions,
            isVisible = isDockVisible.value,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(4f)
        )

        // Edit Account Sheet
        editingAccount?.let { acc ->
            SharedEditAccountBottomSheet(
                account = acc,
                currencySymbol = userProfile.currencySymbol,
                existingAccounts = displayAccounts + archivedAccounts,
                onDismiss = { editingAccount = null },
                onRequestDelete = { accountToDelete = it },
                onRequestConfirm = { pendingEditConfirmation = it }
            )
        }

        // Confirmation Modal
        pendingEditConfirmation?.let { conf ->
            SharedConfirmAccountEditDialog(
                confirmation = conf,
                currencySymbol = userProfile.currencySymbol,
                onDismiss = { pendingEditConfirmation = null },
                onConfirm = {
                    val orig = conf.originalAccount
                    val adjustedStartingBalance = orig.startingBalance + (conf.targetBalance - orig.currentBalance)
                    viewModel.updateAccountDetails(
                        oldName = orig.accountName,
                        newName = conf.updatedName,
                        startingBalance = adjustedStartingBalance,
                        accountType = conf.updatedRole.title,
                        minBalance = conf.minBalance,
                        isArchived = conf.isArchived,
                        sortOrder = orig.sortOrder
                    )
                    pendingEditConfirmation = null
                    editingAccount = null
                    Toast.makeText(context, "Account '${conf.updatedName}' updated", Toast.LENGTH_SHORT).show()
                }
            )
        }

        // Reorder Accounts Sheet
        if (showReorderSheet) {
            SharedReorderAccountsBottomSheet(
                accounts = displayAccounts,
                title = "Reorder Vault Accounts",
                subtitle = "Adjust card sequence in your strategy carousel",
                onDismiss = { showReorderSheet = false },
                onSaveOrder = { updatedEntities ->
                    viewModel.reorderAccounts(updatedEntities)
                    showReorderSheet = false
                    Toast.makeText(context, "Account sequence saved", Toast.LENGTH_SHORT).show()
                }
            )
        }

        // Routing & Shield Details Sheet
        if (showRoutingDetailsSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val activeTier = activeAccount?.let { resolveAccountVaultTier(it.accountType) } ?: VaultTier.OPERATING

            AppModalBottomSheet(
                onDismissRequest = { showRoutingDetailsSheet = false },
                sheetState = sheetState,
                cornerRadius = 26.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 22.dp, vertical = 8.dp)
                ) {
                    Surface(
                        shape = AppShapes.pill,
                        color = activeTier.bgTint,
                        modifier = Modifier.padding(bottom = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                tint = activeTier.softTextColor,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "3-Vault Guard",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = activeTier.softTextColor
                            )
                        }
                    }

                    Text(
                        text = when (activeTier) {
                            VaultTier.OPERATING -> "Surplus Engine Breakdown"
                            VaultTier.COMMITMENTS -> "AutoPay Shield Math"
                            VaultTier.FORTRESS -> "Emergency Cushion & Sweep Breakdown"
                            VaultTier.CASH -> "Wallet Cash Reserve"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = TextDark
                    )
                    Text(
                        text = "${activeAccount?.accountName} (${activeTier.title} Tier)",
                        fontSize = 11.5.sp,
                        color = TextMuted
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    val sheetCurr = userProfile.currencySymbol
                    val sheetMask = { v: Double, dec: Int ->
                        if (isDiscreetMode) "$sheetCurr ••••" else "$sheetCurr${String.format(Locale.US, "%,.${dec}f", v)}"
                    }
                    val sheetMaskNeg = { v: Double, dec: Int ->
                        if (isDiscreetMode) "$sheetCurr ••••" else "-$sheetCurr${String.format(Locale.US, "%,.${dec}f", v)}"
                    }

                    Text("Cycle Outflow Distribution", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                    Spacer(modifier = Modifier.height(6.dp))

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppShapes.panel,
                        color = CanvasLight,
                        border = BorderStroke(0.6.dp, BorderLight)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Warning500))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Everyday Spend & Living", fontSize = 12.sp, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(sheetMask(activeExpenses, 2), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1, softWrap = false, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Primary600))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Queued AutoPay Bills", fontSize = 12.sp, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(sheetMask(totalPendingBillsAmount, 2), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1, softWrap = false, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                            }

                            if (activeBillFundingTransfers > 0.0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Primary400))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Bill Funding Transfers", fontSize = 12.sp, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(sheetMask(activeBillFundingTransfers, 2), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1, softWrap = false, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                                }
                            }

                            if (activeFortressSweeps > 0.0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(SoftTeal))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Fortress Wealth Sweeps", fontSize = 12.sp, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(sheetMask(activeFortressSweeps, 2), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1, softWrap = false, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                                }
                            }

                            if (activeGeneralTransfers > 0.0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(TextMuted))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Internal Rebalances", fontSize = 12.sp, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(sheetMask(activeGeneralTransfers, 2), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1, softWrap = false, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                                }
                            }

                            if (activeCorporateOutlays > 0.0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Warning700))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Corporate Float Outlays", fontSize = 12.sp, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(sheetMask(activeCorporateOutlays, 2), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1, softWrap = false, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text("Engine Protection Math", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                    Spacer(modifier = Modifier.height(6.dp))

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppShapes.panel,
                        color = CanvasLight,
                        border = BorderStroke(0.6.dp, BorderLight)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Current Balance", fontSize = 11.5.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 10.dp))
                                Text(sheetMask(activeAccount?.currentBalance ?: 0.0, 2), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1, softWrap = false, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                            }
                            if (mabBuffer > 0.0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("MAB Protected Floor", fontSize = 11.5.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 10.dp))
                                    Text(sheetMaskNeg(mabBuffer, 2), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Warning700, maxLines = 1, softWrap = false, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                                }
                            }
                            if (totalPendingBillsAmount > 0.0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Reserved for Queued AutoPay", fontSize = 11.5.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 10.dp))
                                    Text(sheetMaskNeg(totalPendingBillsAmount, 2), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Error700, maxLines = 1, softWrap = false, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                                }
                            }
                                if (activeTier == VaultTier.OPERATING) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Runway Cushion (${daysRemaining}d to ${formatOrdinalDay(uiState.metrics.nextPaydayDay)})", fontSize = 11.5.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 10.dp))
                                        Text(sheetMaskNeg(normalizedDailyBurn * daysRemaining, 2), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = TextMuted, maxLines = 1, softWrap = false, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                                    }
                                if (excessCompanyAdvance > 0.0) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Ring-Fenced Company Advance", fontSize = 11.5.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 10.dp))
                                        Text(sheetMaskNeg(excessCompanyAdvance, 2), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Error700, maxLines = 1, softWrap = false, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                                    }
                                }
                                HorizontalDivider(color = BorderLight, thickness = 0.6.dp)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("True Sweepable Surplus", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 10.dp))
                                    Text(sheetMask(calculatedSweepSurplus, 2), fontSize = 13.5.sp, fontWeight = FontWeight.Black, color = Success700, maxLines = 1, softWrap = false, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                                }
                            } else if (activeTier == VaultTier.COMMITMENTS) {
                                val effective = (activeAccount?.currentBalance ?: 0.0) - totalPendingBillsAmount - mabBuffer
                                HorizontalDivider(color = BorderLight, thickness = 0.6.dp)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(if (effective >= 0) "Surplus Commitment Margin" else "Commitment Shortfall Required", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 10.dp))
                                    Text(sheetMask(abs(effective), 2), fontSize = 13.5.sp, fontWeight = FontWeight.Black, color = if (effective >= 0) Success700 else Error700, maxLines = 1, softWrap = false, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                                }
                            } else if (activeTier == VaultTier.FORTRESS) {
                                HorizontalDivider(color = BorderLight, thickness = 0.6.dp)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Emergency Sweep FD Volume", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 10.dp))
                                    Text(sheetMask(fortressFd, 2), fontSize = 13.5.sp, fontWeight = FontWeight.Black, color = SoftTeal, maxLines = 1, softWrap = false, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Safety Net Runway Goal ($targetLabel)", fontSize = 12.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 10.dp))
                                    Text(sheetMask(emergencyTarget, 2), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1, softWrap = false, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Button(
                        onClick = {
                            showRoutingDetailsSheet = false
                            showTransferSheet = true
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.buttonColors(containerColor = activeTier.color)
                    ) {
                        Text(
                            text = when (activeTier) {
                                VaultTier.OPERATING -> if (isDiscreetMode) "Sweep Surplus" else "Sweep Surplus (${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", calculatedSweepSurplus)})"
                                VaultTier.COMMITMENTS -> "Transfer / Fund Bills"
                                VaultTier.FORTRESS -> "Transfer / Rebalance"
                                VaultTier.CASH -> "Transfer Cash"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = contrastOnColor(activeTier.color)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }

        // Delete Account Alert
        accountToDelete?.let { acc ->
            SharedDeleteAccountConfirmDialog(
                account = acc,
                onDismiss = { accountToDelete = null },
                onConfirm = {
                    viewModel.deleteAccount(acc) { success, message ->
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        if (success) {
                            editingAccount = null
                        }
                    }
                    accountToDelete = null
                }
            )
        }

        // Transfer Bottom Sheet
        if (showTransferSheet) {
            val accountTypesMap = remember(displayAccounts) {
                displayAccounts.associate { it.accountName to it.accountType }
            }
            AccountTransferDialog(
                accounts = accountNames,
                accountTypes = accountTypesMap,
                currencySymbol = userProfile.currencySymbol,
                onDismiss = { showTransferSheet = false },
                onTransfer = { from, to, amount, note, subtype, date, isRecurring, dueDay ->
                    val transferAmtStr = CurrencyFormatter.format(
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
                        Toast.makeText(context, "Saved as recurring sweep & transferred $transferAmtStr", Toast.LENGTH_SHORT).show()
                    } else {
                        viewModel.executeInstantTransfer(
                            fromAccount = from,
                            toAccount = to,
                            amount = amount,
                            note = note,
                            subtype = subtype,
                            date = date
                        )
                        receiptPayload = SuccessReceiptPayload(
                            subtitle = "Vault Sweep Completed",
                            headline = transferAmtStr,
                            description = "$from \u2794 $to (${subtype.name})",
                            buttonText = "Done"
                        )
                    }
                    showTransferSheet = false
                }
            )
        }

        // Add Account Bottom Sheet
        if (showAddAccountSheet) {
            SharedAddAccountBottomSheet(
                subtitle = "Provision account name, strategic role, and starting balance",
                currencySymbol = userProfile.currencySymbol,
                existingAccounts = displayAccounts + archivedAccounts,
                onDismiss = { showAddAccountSheet = false },
                onCreate = { cleanName, bal, type, minBal ->
                    viewModel.addAccount(
                        name = cleanName,
                        startingBalance = bal,
                        type = type,
                        minBalance = minBal
                    )
                    showAddAccountSheet = false
                    Toast.makeText(context, "Account '$cleanName' registered", Toast.LENGTH_SHORT).show()
                }
            )
        }

        // Philosophy Guide Sheet
        if (showHelpDialog) {
            val guideSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            AppModalBottomSheet(
                onDismissRequest = { showHelpDialog = false },
                sheetState = guideSheetState,
                cornerRadius = 26.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(shape = CircleShape, color = Primary50, modifier = Modifier.size(38.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.AccountBalance, contentDescription = null, tint = Primary600, modifier = Modifier.size(20.dp))
                            }
                        }
                        Text("3-Vault Financial Architecture", fontWeight = FontWeight.Black, fontSize = 17.sp, color = TextDark)
                    }
                    Text("1. Operating Vault: Receives income, handles daily living expenses, groceries, and UPI transfers. Kept at 1-2 months runway.", fontSize = 12.5.sp, color = TextDark, lineHeight = 18.sp)
                    Text("2. Commitments Vault: Ring-fences recurring EMIs, AutoPay bills, utilities, and rent so money cannot accidentally be spent.", fontSize = 12.5.sp, color = TextDark, lineHeight = 18.sp)
                    Text("3. Fortress Vault: High-security emergency buffer. Splits automatically into liquid savings (instant cushion) and high-yield sweep FDs (excess).", fontSize = 12.5.sp, color = TextDark, lineHeight = 18.sp)
                    Text("4. Cash Wallet: Physical cash on hand for micro-payments.", fontSize = 12.5.sp, color = TextDark, lineHeight = 18.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = { showHelpDialog = false },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Primary600,
                            contentColor = contrastOnColor(Primary600)
                        )
                    ) {
                        Text("Got it", fontWeight = FontWeight.Bold, color = contrastOnColor(Primary600))
                    }
                }
            }
        }

        // Success Receipt Bottom Sheet
        receiptPayload?.let { payload ->
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

            AppModalBottomSheet(
                onDismissRequest = { receiptPayload = null },
                sheetState = sheetState,
                cornerRadius = 26.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Primary600,
                        modifier = Modifier.size(54.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = contrastOnColor(Primary600), modifier = Modifier.size(28.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(text = payload.subtitle, fontSize = 12.5.sp, color = TextMuted, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = payload.headline,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        color = TextDark,
                        textAlign = TextAlign.Center,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(text = payload.description, fontSize = 12.sp, color = TextMuted, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp))

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = { receiptPayload = null },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Primary600,
                            contentColor = contrastOnColor(Primary600)
                        )
                    ) {
                        Text(text = payload.buttonText, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = contrastOnColor(Primary600))
                    }
                }
            }
        }

        if (showDigitalTwinSheet) {
            CashflowDigitalTwinSheet(
                projection = cashflowTwin,
                userProfile = userProfile,
                currencySymbol = userProfile.currencySymbol,
                isDiscreet = isDiscreetMode,
                onDefendMab = { _ ->
                    showDigitalTwinSheet = false
                    showTransferSheet = true
                },
                onSavePayCycle = { mode, baseline ->
                    viewModel.updatePayCycleConfig(mode, baseline)
                },
                onDismiss = { showDigitalTwinSheet = false }
            )
        }
    }
}

@Composable
private fun FourWayDonutAllocationChart(
    opFraction: Float,
    comFraction: Float,
    fortFraction: Float,
    cashFraction: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 11.dp.toPx()
        val diameter = size.minDimension - strokeWidth
        val arcSize = Size(diameter, diameter)
        val topLeft = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)

        val slices = listOf(
            Triple(VaultTier.OPERATING.color, opFraction, "Operating"),
            Triple(VaultTier.COMMITMENTS.color, comFraction, "Commitments"),
            Triple(VaultTier.FORTRESS.color, fortFraction, "Fortress"),
            Triple(VaultTier.CASH.color, cashFraction, "Cash")
        ).filter { it.second > 0.001f }

        val total = slices.sumOf { it.second.toDouble() }.toFloat().coerceAtLeast(0.001f)

        if (slices.isEmpty()) {
            drawArc(
                color = Neutral200,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth)
            )
            return@Canvas
        }

        var startAngle = -90f
        val gap = if (slices.size > 1) 3f else 0f

        slices.forEach { (color, fraction, _) ->
            val angle = (fraction / total) * 360f
            val sweep = (angle - gap).coerceAtLeast(1f)
            drawArc(
                color = color,
                startAngle = startAngle + (gap / 2f),
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = if (slices.size == 1) StrokeCap.Round else StrokeCap.Butt)
            )
            startAngle += angle
        }
    }
}

@Composable
private fun AllocationStatPill(
    title: String,
    percentage: Int,
    color: Color,
    amount: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = AppShapes.chip,
        color = CanvasLight,
        border = BorderStroke(0.6.dp, BorderLight.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f).padding(end = 6.dp)
            ) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "$percentage%",
                    fontSize = 10.sp,
                    color = TextMuted,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
            Text(
                text = amount,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                color = TextDark,
                maxLines = 1,
                softWrap = false,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}
