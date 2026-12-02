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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.myfin.data.AccountBalanceResult
import com.example.myfin.data.AccountEntity
import com.example.myfin.data.TransactionType
import com.example.myfin.data.TransferSubtype
import com.example.myfin.ui.BudgetViewModel
import com.example.myfin.ui.components.*
import com.example.myfin.ui.theme.*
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
            FORTRESS -> SoftTeal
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

data class PendingEditConfirmation(
    val originalAccount: AccountBalanceResult,
    val updatedName: String,
    val updatedRole: VaultTier,
    val targetBalance: Double,
    val minBalance: Double,
    val isArchived: Boolean
)

private fun getVaultTier(accountType: String): VaultTier {
    return when {
        accountType.equals("Operating", ignoreCase = true) -> VaultTier.OPERATING
        accountType.equals("Commitments", ignoreCase = true) -> VaultTier.COMMITMENTS
        accountType.equals("Fortress", ignoreCase = true) -> VaultTier.FORTRESS
        accountType.equals("Cash", ignoreCase = true) -> VaultTier.CASH
        else -> VaultTier.OPERATING
    }
}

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

    var editingAccount by remember { mutableStateOf<AccountBalanceResult?>(null) }
    var pendingEditConfirmation by remember { mutableStateOf<PendingEditConfirmation?>(null) }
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

    LaunchedEffect(focusedCardIndex) {
        if (displayAccounts.isNotEmpty()) {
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
        displayAccounts.filter { getVaultTier(it.accountType) == VaultTier.OPERATING }.sumOf { it.currentBalance }
    }
    val comTotal = remember(displayAccounts) {
        displayAccounts.filter { getVaultTier(it.accountType) == VaultTier.COMMITMENTS }.sumOf { it.currentBalance }
    }
    val fortTotal = remember(displayAccounts) {
        displayAccounts.filter { getVaultTier(it.accountType) == VaultTier.FORTRESS }.sumOf { it.currentBalance }
    }
    val cashTotal = remember(displayAccounts) {
        displayAccounts.filter { getVaultTier(it.accountType) == VaultTier.CASH }.sumOf { it.currentBalance }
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
            tx.accountName.equals(name, ignoreCase = true) || tx.toAccountName?.equals(name, ignoreCase = true) == true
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
            it.type == TransactionType.CORPORATE &&
            it.accountName.equals(name, ignoreCase = true) &&
            !it.category.equals("Reimbursements & Claims", ignoreCase = true)
        }.sumOf { it.amount }
    }
    val activeCorporateInflows = remember(activeAccountTxs, activeAccount?.accountName) {
        val name = activeAccount?.accountName.orEmpty()
        activeAccountTxs.filter {
            it.type == TransactionType.CORPORATE &&
            it.accountName.equals(name, ignoreCase = true) &&
            it.category.equals("Reimbursements & Claims", ignoreCase = true)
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
        uiState.fixedBills.filter {
            !it.isPaid &&
            it.type != TransactionType.INCOME &&
            !(it.type == TransactionType.CORPORATE && it.category.equals("Reimbursements & Claims", ignoreCase = true)) &&
            it.accountName.equals(name, ignoreCase = true)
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(38.dp)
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
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center)
                )

                Surface(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .height(38.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = CardWhite,
                    border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.7f)),
                    shadowElevation = 2.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    ) {
                        IconButton(
                            onClick = onNavigateToVaultAnalytics,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Default.Insights,
                                contentDescription = "Reports & Analytics",
                                tint = TextDark,
                                modifier = Modifier.size(17.dp)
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
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = "Vault Settings",
                                tint = Primary600,
                                modifier = Modifier.size(17.dp)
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
                contentPadding = PaddingValues(top = 8.dp, bottom = 125.dp)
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
                                    .width(320.dp)
                                    .height(222.dp)
                                    .shadow(3.dp, RoundedCornerShape(22.dp)),
                                shape = RoundedCornerShape(22.dp),
                                color = CardWhite,
                                border = BorderStroke(0.8.dp, Primary200)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(HeroCardGradient)
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = "Vault Asset Allocation",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.5.sp,
                                                color = TextDark
                                            )
                                            Text(
                                                text = "Capital distribution across 4 vault tiers",
                                                fontSize = 10.5.sp,
                                                color = TextMuted
                                            )
                                        }

                                        IconButton(
                                            onClick = { showHelpDialog = true },
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(Primary50)
                                        ) {
                                            Icon(
                                                Icons.Default.HelpOutline,
                                                contentDescription = "Help Guide",
                                                tint = Primary600,
                                                modifier = Modifier.size(15.dp)
                                            )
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
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text("Net Vault", fontSize = 8.5.sp, color = TextMuted, fontWeight = FontWeight.Medium)
                                                Text(
                                                    text = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", netVaultCapital)}",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = TextDark
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            AllocationStatPill(
                                                title = "Operating",
                                                percentage = if (netVaultCapital > 0) ((opTotal / netVaultCapital) * 100).toInt() else 0,
                                                color = VaultTier.OPERATING.color,
                                                amount = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", opTotal)}"
                                            )
                                            AllocationStatPill(
                                                title = "Commitments",
                                                percentage = if (netVaultCapital > 0) ((comTotal / netVaultCapital) * 100).toInt() else 0,
                                                color = VaultTier.COMMITMENTS.color,
                                                amount = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", comTotal)}"
                                            )
                                            AllocationStatPill(
                                                title = "Fortress",
                                                percentage = if (netVaultCapital > 0) ((fortTotal / netVaultCapital) * 100).toInt() else 0,
                                                color = VaultTier.FORTRESS.color,
                                                amount = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", fortTotal)}"
                                            )
                                            AllocationStatPill(
                                                title = "Cash",
                                                percentage = if (netVaultCapital > 0) ((cashTotal / netVaultCapital) * 100).toInt() else 0,
                                                color = VaultTier.CASH.color,
                                                amount = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", cashTotal)}"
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
                                    .width(320.dp)
                                    .height(222.dp)
                                    .shadow(3.dp, RoundedCornerShape(22.dp)),
                                shape = RoundedCornerShape(22.dp),
                                color = CardWhite,
                                border = BorderStroke(0.8.dp, SoftTeal.copy(alpha = 0.28f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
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
                                        Row(verticalAlignment = Alignment.CenterVertically) {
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
                                                    tint = SoftTeal,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column {
                                                Text(
                                                    text = "Fortress Vault Split",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.5.sp,
                                                    color = TextDark
                                                )
                                                Text(
                                                    text = "Liquid Cushion vs. Emergency FD",
                                                    fontSize = 10.sp,
                                                    color = TextMuted
                                                )
                                            }
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(7.dp),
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
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = when {
                                                    fortressCushionDeficit > 0 -> Warning700
                                                    emergencyTarget > 0 && fdDeficit <= 0 -> SoftTeal
                                                    fortressFd > 0 -> SoftTeal
                                                    else -> Success700
                                                },
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
                                                    text = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", fortressSavings)}",
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TextDark
                                                )
                                                Text(
                                                    text = if (sweepThreshold > 0.0) "Cap: ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", sweepThreshold)}" else "No Cap Set",
                                                    fontSize = 9.sp,
                                                    color = TextMuted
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
                                                    Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(Primary700))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Emergency FD", fontSize = 10.5.sp, color = TextMuted, fontWeight = FontWeight.SemiBold)
                                                }
                                                Spacer(modifier = Modifier.height(1.5.dp))
                                                Text(
                                                    text = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", fortressFd)}",
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (fortressFd > 0) Primary700 else TextMuted
                                                )
                                                Text(
                                                    text = if (emergencyTarget > 0.0) "Goal: ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", emergencyTarget)} ($targetLabel)" else "Target Unset",
                                                    fontSize = 9.sp,
                                                    color = TextMuted
                                                )
                                            }
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (fortressCushionDeficit > 0) Warning100 else SoftTealLight,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        val targetDesc = if (userProfile.fortressManualTarget > 0.0) "manual" else "${userProfile.fortressEmergencyMonths}M"
                                        val statusNotice = when {
                                            fortressCushionDeficit > 0 ->
                                                "• Needs ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", fortressCushionDeficit)} to fill cushion before auto-booking FDs"
                                            emergencyTarget > 0.0 && fdDeficit > 0 ->
                                                "• Cushion full. FDs need ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", fdDeficit)} for $targetDesc target."
                                            emergencyTarget > 0.0 && fdDeficit <= 0 ->
                                                "• Cushion full & $targetDesc Emergency FD target 100% funded!"
                                            else ->
                                                "• Liquid cushion full. Surplus actively sweeps to Emergency FDs."
                                        }
                                        Text(
                                            text = statusNotice,
                                            fontSize = 9.5.sp,
                                            color = if (fortressCushionDeficit > 0) Warning700 else SoftTeal,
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Connected Bank Accounts",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                                color = TextDark
                            )
                            if (displayAccounts.size > 1) {
                                Spacer(modifier = Modifier.width(6.dp))
                                IconButton(
                                    onClick = { showReorderSheet = true },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(Icons.Default.SwapVert, contentDescription = "Reorder", tint = Primary600, modifier = Modifier.size(17.dp))
                                }
                            }
                        }

                        Text(
                            text = "Scroll or tap to focus",
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Physical Bank Cards Horizontal Carousel
                if (displayAccounts.isEmpty()) {
                    item(key = "empty_accounts") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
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
                                val tier = getVaultTier(acc.accountType)
                                val isSelected = activeSelectedCardIndex == idx

                                BankAccountPhysicalCard(
                                    account = acc,
                                    currencySymbol = userProfile.currencySymbol,
                                    tier = tier,
                                    isSelected = isSelected,
                                    showRole = true,
                                    pendingBillsAmount = totalPendingBillsAmount,
                                    onSelect = {
                                        activeSelectedCardIndex = idx
                                        coroutineScope.launch {
                                            val layoutInfo = bankCardsListState.layoutInfo
                                            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }
                                            if (itemInfo != null) {
                                                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                                                val itemCenter = itemInfo.offset + itemInfo.size / 2
                                                bankCardsListState.animateScrollBy((itemCenter - viewportCenter).toFloat())
                                            } else {
                                                bankCardsListState.animateScrollToItem(idx)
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
                        val activeTier = getVaultTier(acc.accountType)
                        val effectiveAvailableBalance = acc.currentBalance - totalPendingBillsAttribute(acc.accountName, uiState.fixedBills)
                        val isMabBreached = acc.minBalance > 0 && effectiveAvailableBalance < acc.minBalance
                        val deficit = (acc.minBalance - effectiveAvailableBalance).coerceAtLeast(0.0)

                        // Title on Line 1
                        Text(
                            text = "Account Cashflow Matrix (${acc.accountName})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            color = TextDark
                        )

                        // Dedicated Alert Banner on Line 2
                        if (isMabBreached) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                color = Error100,
                                border = BorderStroke(0.7.dp, Error500.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = Error700,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "MAB Shortfall: -${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", deficit)} below minimum required balance",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Error700
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(2.dp, RoundedCornerShape(18.dp)),
                            shape = RoundedCornerShape(18.dp),
                            color = CardWhite,
                            border = BorderStroke(0.8.dp, if (isMabBreached) Error500.copy(alpha = 0.45f) else BorderLight.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    MatrixMetricCell(
                                        title = "Normalized Daily Burn",
                                        value = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", normalizedDailyBurn)}/day",
                                        icon = Icons.Default.Whatshot,
                                        iconColor = Error500,
                                        subtitle = "Baseline spend velocity",
                                        modifier = Modifier.weight(1f)
                                    )

                                    Spacer(modifier = Modifier.width(12.dp))

                                    MatrixMetricCell(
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
                                    MatrixMetricCell(
                                        title = "Ring-Fenced AutoPay",
                                        value = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", totalPendingBillsAttribute(acc.accountName, uiState.fixedBills))}",
                                        icon = Icons.Default.Schedule,
                                        iconColor = Primary600,
                                        subtitle = "${pendingBillsForAccount.size} queued obligations",
                                        modifier = Modifier.weight(1f)
                                    )

                                    Spacer(modifier = Modifier.width(12.dp))

                                    val netDelta = (activeIncome + activeTransfersIn + activeCorporateInflows) -
                                            (activeExpenses + activeAssets + activeTransfersOut + activeCorporateOutlays)
                                    MatrixMetricCell(
                                        title = "Net Cashflow",
                                        value = "${if (netDelta >= 0) "+" else "-"}${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", abs(netDelta))}",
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
                                .shadow(2.dp, RoundedCornerShape(18.dp))
                                .clickable { showRoutingDetailsSheet = true },
                            shape = RoundedCornerShape(18.dp),
                            color = CardWhite,
                            border = BorderStroke(1.dp, activeTier.color.copy(alpha = 0.28f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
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
                                            color = TextDark
                                        )
                                    }

                                    Surface(shape = RoundedCornerShape(6.dp), color = activeTier.bgTint) {
                                        Text(
                                            text = when (activeTier) {
                                                VaultTier.OPERATING -> if (calculatedSweepSurplus > 0) "Surplus Available" else "Buffer Protected"
                                                VaultTier.COMMITMENTS -> if (isMabBreached) "Shortfall Warning" else "Fully Shielded"
                                                VaultTier.FORTRESS -> if (fortressFd > 0) "FD Active" else "Cushion Filling"
                                                VaultTier.CASH -> "Micro Buffer"
                                            },
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = activeTier.color,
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
                                            Box(modifier = Modifier.weight((activeGeneralTransfers / totalOut).toFloat().coerceAtLeast(0.05f)).fillMaxHeight().background(BorderLight))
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
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(CanvasLight)
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = when (activeTier) {
                                                VaultTier.OPERATING -> if (calculatedSweepSurplus > 0) "Sweepable: ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", calculatedSweepSurplus)}" else "Zero Leakage Protected"
                                                VaultTier.COMMITMENTS -> if (isMabBreached) "Deposit ${userProfile.currencySymbol}${deficit.toInt()} to avoid bounce" else "All queued obligations funded"
                                                VaultTier.FORTRESS -> if (fortressFd > 0) "FD Sweep: ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", fortressFd)}" else "Cushion: ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", fortressSavings)}"
                                                VaultTier.CASH -> "Physical cash reserved"
                                            },
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (activeTier == VaultTier.COMMITMENTS && isMabBreached) Error700 else TextDark
                                        )
                                        Text("Tap to view complete mathematical breakdown", fontSize = 10.sp, color = TextMuted)
                                    }

                                    Button(
                                        onClick = { showTransferSheet = true },
                                        enabled = when (activeTier) {
                                            VaultTier.OPERATING -> calculatedSweepSurplus > 0
                                            VaultTier.COMMITMENTS -> isMabBreached
                                            VaultTier.FORTRESS -> fortressFd > 0
                                            VaultTier.CASH -> true
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (activeTier == VaultTier.COMMITMENTS && isMabBreached) Error500 else Primary600
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(30.dp)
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
                                            color = Color.White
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
                                    shape = RoundedCornerShape(14.dp),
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
                                        Column {
                                            Text(
                                                text = acc.accountName,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = TextMuted
                                            )
                                            Text(
                                                text = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", acc.currentBalance)}",
                                                fontSize = 12.sp,
                                                color = TextMuted
                                            )
                                        }

                                        TextButton(
                                            onClick = {
                                                viewModel.unarchiveAccount(acc.accountName)
                                                Toast.makeText(context, "Account unarchived", Toast.LENGTH_SHORT).show()
                                            }
                                        ) {
                                            Icon(Icons.Default.Unarchive, contentDescription = null, tint = Primary600, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Restore", fontSize = 12.sp, color = Primary600, fontWeight = FontWeight.Bold)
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
            var nameText by remember(acc) { mutableStateOf(acc.accountName) }
            var selectedRole by remember(acc) { mutableStateOf(getVaultTier(acc.accountType)) }
            var balanceText by remember(acc) { mutableStateOf(String.format(Locale.US, "%.2f", acc.currentBalance)) }
            var minBalanceText by remember(acc) { mutableStateOf(if (acc.minBalance % 1.0 == 0.0) acc.minBalance.toLong().toString() else acc.minBalance.toString()) }
            var isArchivedState by remember(acc) { mutableStateOf(acc.isArchived) }
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

            AppModalBottomSheet(
                onDismissRequest = { editingAccount = null },
                sheetState = sheetState,
                cornerRadius = 24.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 22.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Edit: ${acc.accountName}", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextDark)

                        IconButton(
                            onClick = {
                                accountToDelete = AccountEntity(
                                    accountName = acc.accountName,
                                    startingBalance = acc.startingBalance,
                                    accountType = acc.accountType,
                                    minBalance = acc.minBalance,
                                    isArchived = acc.isArchived,
                                    sortOrder = acc.sortOrder
                                )
                            }
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Account", tint = Error500, modifier = Modifier.size(20.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = nameText,
                        onValueChange = { nameText = it },
                        label = { Text("Account Name", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary600, unfocusedBorderColor = BorderLight)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text("Strategic Vault Role", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VaultTier.entries.forEach { tier ->
                            val isSel = selectedRole == tier
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { selectedRole = tier },
                                shape = RoundedCornerShape(9.dp),
                                color = if (isSel) tier.bgTint else CanvasLight,
                                border = BorderStroke(0.7.dp, if (isSel) tier.color else BorderLight)
                            ) {
                                Text(
                                    text = tier.title,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) tier.color else TextDark,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 7.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = balanceText,
                        onValueChange = { input ->
                            val filtered = input.filter { it.isDigit() || it == '.' }
                            val parts = filtered.split('.')
                            balanceText = if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
                        },
                        label = { Text("Current Balance (${userProfile.currencySymbol})", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary600, unfocusedBorderColor = BorderLight)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = minBalanceText,
                        onValueChange = { input ->
                            val filtered = input.filter { it.isDigit() || it == '.' }
                            val parts = filtered.split('.')
                            minBalanceText = if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
                        },
                        label = { Text("Minimum Balance Threshold / MAB (${userProfile.currencySymbol})", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary600, unfocusedBorderColor = BorderLight)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CanvasLight)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Archive Account", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = TextDark)
                            Text("Hide from active vaults and transactions", fontSize = 10.5.sp, color = TextMuted)
                        }
                        Switch(
                            checked = isArchivedState,
                            onCheckedChange = { isArchivedState = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Primary600)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = Primary50,
                        border = BorderStroke(0.7.dp, Primary200)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = PrimaryTextOnSoft, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Modification Impact", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = PrimaryTextOnSoft)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "• Renaming will automatically update all linked transactions and fixed bills.\n• Role changes reallocate this balance in your asset allocation chart.\n• Balance adjustments update starting balances directly without polluting personal cashflow ledgers.",
                                fontSize = 10.5.sp,
                                color = TextDark,
                                lineHeight = 15.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = {
                            val cleanName = nameText.trim().uppercase()
                            val targetBal = balanceText.toDoubleOrNull() ?: acc.currentBalance
                            val minBal = minBalanceText.toDoubleOrNull() ?: acc.minBalance

                            // Check duplicate name guard (if renaming to a different name)
                            if (cleanName.isNotBlank()) {
                                val nameExists = (displayAccounts.any { it.accountName.equals(cleanName, ignoreCase = true) } ||
                                        archivedAccounts.any { it.accountName.equals(cleanName, ignoreCase = true) }) &&
                                        !cleanName.equals(acc.accountName, ignoreCase = true)
                                if (nameExists) {
                                    Toast.makeText(context, "An account named '$cleanName' already exists", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }

                                pendingEditConfirmation = PendingEditConfirmation(
                                    originalAccount = acc,
                                    updatedName = cleanName,
                                    updatedRole = selectedRole,
                                    targetBalance = targetBal,
                                    minBalance = minBal,
                                    isArchived = isArchivedState
                                )
                            }
                        },
                        enabled = nameText.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                    ) {
                        Text("Save Changes", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color.White)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }

        // Confirmation Modal
        pendingEditConfirmation?.let { conf ->
            val isNameChanged = !conf.originalAccount.accountName.equals(conf.updatedName, ignoreCase = true)
            val isRoleChanged = !conf.originalAccount.accountType.equals(conf.updatedRole.title, ignoreCase = true)
            val isBalChanged = abs(conf.targetBalance - conf.originalAccount.currentBalance) >= 0.01
            val isMabChanged = abs(conf.minBalance - conf.originalAccount.minBalance) >= 0.01
            val isArchiveChanged = conf.isArchived != conf.originalAccount.isArchived

            AlertDialog(
                onDismissRequest = { pendingEditConfirmation = null },
                containerColor = PopupSurface,
                tonalElevation = 0.dp,
                title = { Text("Confirm Account Modifications?", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextDark) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (isNameChanged) {
                            Text("• Rename: '${conf.originalAccount.accountName}' ➔ '${conf.updatedName}'", color = TextDark)
                        }
                        if (isRoleChanged) {
                            Text("• Strategic Role: '${conf.originalAccount.accountType}' ➔ '${conf.updatedRole.title}'", color = TextDark)
                        }
                        if (isBalChanged) {
                            val diff = conf.targetBalance - conf.originalAccount.currentBalance
                            Text("• Balance Adjustment: ${if (diff > 0) "+" else ""}${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", diff)}", color = TextDark)
                        }
                        if (isMabChanged) {
                            Text("• Min Balance (MAB): ${userProfile.currencySymbol}${conf.minBalance.toInt()}", color = TextDark)
                        }
                        if (isArchiveChanged) {
                            Text("• Archive Status: ${if (conf.isArchived) "Archived" else "Active"}", color = TextDark)
                        }
                        if (!isNameChanged && !isRoleChanged && !isBalChanged && !isMabChanged && !isArchiveChanged) {
                            Text("No changes detected.", color = TextMuted)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val orig = conf.originalAccount
                            // Adjust starting balance directly by the balance delta so no synthetic Adjustment transaction is logged
                            val balanceDelta = conf.targetBalance - orig.currentBalance
                            val adjustedStartingBalance = orig.startingBalance + balanceDelta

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
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Primary600),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Confirm & Apply", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingEditConfirmation = null }) {
                        Text("Cancel", color = TextDark)
                    }
                }
            )
        }

        // Reorder Accounts Sheet
        if (showReorderSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            var reorderedList by remember(displayAccounts) { mutableStateOf(displayAccounts) }

            AppModalBottomSheet(
                onDismissRequest = { showReorderSheet = false },
                sheetState = sheetState,
                cornerRadius = 26.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 22.dp, vertical = 8.dp)
                ) {
                    Text("Reorder Vault Accounts", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextDark)
                    Text("Adjust card sequence in your strategy carousel", fontSize = 11.5.sp, color = TextMuted)
                    Spacer(modifier = Modifier.height(14.dp))

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            items = reorderedList,
                            key = { _, acc -> acc.accountName }
                        ) { index, account ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = CanvasLight,
                                border = BorderStroke(0.6.dp, BorderLight)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${index + 1}. ${account.accountName}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = TextDark
                                    )

                                    Row {
                                        IconButton(
                                            onClick = {
                                                if (index > 0) {
                                                    val mutable = reorderedList.toMutableList()
                                                    val temp = mutable[index]
                                                    mutable[index] = mutable[index - 1]
                                                    mutable[index - 1] = temp
                                                    reorderedList = mutable
                                                }
                                            },
                                            enabled = index > 0,
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up", tint = if (index > 0) Primary600 else TextMuted.copy(alpha = 0.4f))
                                        }

                                        IconButton(
                                            onClick = {
                                                if (index < reorderedList.size - 1) {
                                                    val mutable = reorderedList.toMutableList()
                                                    val temp = mutable[index]
                                                    mutable[index] = mutable[index + 1]
                                                    mutable[index + 1] = temp
                                                    reorderedList = mutable
                                                }
                                            },
                                            enabled = index < reorderedList.size - 1,
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down", tint = if (index < reorderedList.size - 1) Primary600 else TextMuted.copy(alpha = 0.4f))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Button(
                        onClick = {
                            val updatedEntities = reorderedList.mapIndexed { i, acc ->
                                AccountEntity(
                                    accountName = acc.accountName,
                                    startingBalance = acc.startingBalance,
                                    accountType = acc.accountType,
                                    minBalance = acc.minBalance,
                                    isArchived = acc.isArchived,
                                    sortOrder = i
                                )
                            }
                            viewModel.reorderAccounts(updatedEntities)
                            showReorderSheet = false
                            Toast.makeText(context, "Account sequence saved", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                    ) {
                        Text("Save New Order", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color.White)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }

        // Routing & Shield Details Sheet
        if (showRoutingDetailsSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val activeTier = activeAccount?.let { getVaultTier(it.accountType) } ?: VaultTier.OPERATING

            AppModalBottomSheet(
                onDismissRequest = { showRoutingDetailsSheet = false },
                sheetState = sheetState,
                cornerRadius = 26.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 22.dp, vertical = 8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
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
                                tint = activeTier.color,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "3-Vault Guard",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = activeTier.color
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

                    Text("Cycle Outflow Distribution", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                    Spacer(modifier = Modifier.height(6.dp))

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = CanvasLight,
                        border = BorderStroke(0.6.dp, BorderLight)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Warning500))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Everyday Spend & Living", fontSize = 12.sp, color = TextDark)
                                }
                                Text("${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", activeExpenses)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Primary600))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Queued AutoPay Bills", fontSize = 12.sp, color = TextDark)
                                }
                                Text("${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", totalPendingBillsAmount)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                            }

                            if (activeBillFundingTransfers > 0.0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Primary400))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Bill Funding Transfers", fontSize = 12.sp, color = TextDark)
                                    }
                                    Text("${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", activeBillFundingTransfers)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                }
                            }

                            if (activeFortressSweeps > 0.0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(SoftTeal))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Fortress Wealth Sweeps", fontSize = 12.sp, color = TextDark)
                                    }
                                    Text("${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", activeFortressSweeps)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                }
                            }

                            if (activeGeneralTransfers > 0.0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(TextMuted))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Internal Rebalances", fontSize = 12.sp, color = TextDark)
                                    }
                                    Text("${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", activeGeneralTransfers)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                }
                            }

                            if (activeCorporateOutlays > 0.0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Warning700))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Corporate Float Outlays", fontSize = 12.sp, color = TextDark)
                                    }
                                    Text("${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", activeCorporateOutlays)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text("Engine Protection Math", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                    Spacer(modifier = Modifier.height(6.dp))

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = CanvasLight,
                        border = BorderStroke(0.6.dp, BorderLight)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Current Balance", fontSize = 11.5.sp, color = TextMuted)
                                Text("${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", activeAccount?.currentBalance ?: 0.0)}", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = TextDark)
                            }
                            if (mabBuffer > 0.0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("MAB Protected Floor", fontSize = 11.5.sp, color = TextMuted)
                                    Text("-${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", mabBuffer)}", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Warning700)
                                }
                            }
                            if (totalPendingBillsAmount > 0.0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Reserved for Queued AutoPay", fontSize = 11.5.sp, color = TextMuted)
                                    Text("-${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", totalPendingBillsAmount)}", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Error700)
                                }
                            }
                                if (activeTier == VaultTier.OPERATING) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Runway Cushion (${daysRemaining}d to ${formatOrdinalDay(uiState.metrics.nextPaydayDay)})", fontSize = 11.5.sp, color = TextMuted)
                                        Text("-${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", normalizedDailyBurn * daysRemaining)}", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                                    }
                                if (excessCompanyAdvance > 0.0) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Ring-Fenced Company Advance", fontSize = 11.5.sp, color = TextMuted)
                                        Text("-${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", excessCompanyAdvance)}", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Error700)
                                    }
                                }
                                HorizontalDivider(color = BorderLight, thickness = 0.6.dp)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("True Sweepable Surplus", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                    Text("${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", calculatedSweepSurplus)}", fontSize = 13.5.sp, fontWeight = FontWeight.Black, color = Success700)
                                }
                            } else if (activeTier == VaultTier.COMMITMENTS) {
                                val effective = (activeAccount?.currentBalance ?: 0.0) - totalPendingBillsAmount - mabBuffer
                                HorizontalDivider(color = BorderLight, thickness = 0.6.dp)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(if (effective >= 0) "Surplus Commitment Margin" else "Commitment Shortfall Required", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                    Text("${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", abs(effective))}", fontSize = 13.5.sp, fontWeight = FontWeight.Black, color = if (effective >= 0) Success700 else Error700)
                                }
                            } else if (activeTier == VaultTier.FORTRESS) {
                                HorizontalDivider(color = BorderLight, thickness = 0.6.dp)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Emergency Sweep FD Volume", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                    Text("${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", fortressFd)}", fontSize = 13.5.sp, fontWeight = FontWeight.Black, color = SoftTeal)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Safety Net Runway Goal ($targetLabel)", fontSize = 12.sp, color = TextMuted)
                                    Text("${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", emergencyTarget)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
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
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = activeTier.color)
                    ) {
                        Text(
                            text = when (activeTier) {
                                VaultTier.OPERATING -> "Sweep Surplus (${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", calculatedSweepSurplus)})"
                                VaultTier.COMMITMENTS -> "Transfer / Fund Bills"
                                VaultTier.FORTRESS -> "Transfer / Rebalance"
                                VaultTier.CASH -> "Transfer Cash"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }

        // Delete Account Alert
        accountToDelete?.let { acc ->
            AlertDialog(
                onDismissRequest = { accountToDelete = null },
                containerColor = PopupSurface,
                tonalElevation = 0.dp,
                title = { Text("Delete Account?", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextDark) },
                text = { Text("Are you sure you want to remove '${acc.accountName}'? If it has linked transactions or AutoPay bills, deletion will be refused until reallocated.", fontSize = 13.sp, color = TextMuted) },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.deleteAccount(acc) { success, message ->
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                if (success) {
                                    editingAccount = null
                                }
                            }
                            accountToDelete = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Error500),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Delete", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { accountToDelete = null }) {
                        Text("Cancel", color = TextDark)
                    }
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
                        Toast.makeText(context, "Saved as recurring sweep & transferred ${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", amount)}", Toast.LENGTH_SHORT).show()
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
                            headline = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", amount)}",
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
            var name by remember { mutableStateOf("") }
            var balanceText by remember { mutableStateOf("") }
            var minBalanceText by remember { mutableStateOf("0") }
            var selectedTier by remember { mutableStateOf(VaultTier.OPERATING) }
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

            AppModalBottomSheet(
                onDismissRequest = { showAddAccountSheet = false },
                sheetState = sheetState,
                cornerRadius = 24.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 22.dp, vertical = 6.dp)
                ) {
                    Text("Add Vault Account", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextDark)
                    Text("Provision account name, strategic role, and starting balance", fontSize = 11.5.sp, color = TextMuted)

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Account Name (e.g., HDFC Salary, ICICI Bills)", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary600, unfocusedBorderColor = BorderLight)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text("Strategic Vault Role", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VaultTier.entries.forEach { tier ->
                            val isSel = selectedTier == tier
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { selectedTier = tier },
                                shape = RoundedCornerShape(9.dp),
                                color = if (isSel) tier.bgTint else CanvasLight,
                                border = BorderStroke(0.7.dp, if (isSel) tier.color else BorderLight)
                            ) {
                                Text(
                                    text = tier.title,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) tier.color else TextDark,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 7.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = balanceText,
                        onValueChange = { input ->
                            val filtered = input.filter { it.isDigit() || it == '.' }
                            val parts = filtered.split('.')
                            balanceText = if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
                        },
                        label = { Text("Initial Starting Balance (${userProfile.currencySymbol})", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary600, unfocusedBorderColor = BorderLight)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = minBalanceText,
                        onValueChange = { input ->
                            val filtered = input.filter { it.isDigit() || it == '.' }
                            val parts = filtered.split('.')
                            minBalanceText = if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
                        },
                        label = { Text("Minimum Balance Threshold / MAB (${userProfile.currencySymbol})", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Primary600, unfocusedBorderColor = BorderLight)
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Button(
                        onClick = {
                            val cleanName = name.trim().uppercase()
                            if (cleanName.isNotBlank()) {
                                val nameExists = displayAccounts.any { it.accountName.equals(cleanName, ignoreCase = true) } ||
                                        archivedAccounts.any { it.accountName.equals(cleanName, ignoreCase = true) }
                                if (nameExists) {
                                    Toast.makeText(context, "An account named '$cleanName' already exists", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }

                                val bal = balanceText.toDoubleOrNull() ?: 0.0
                                val minBal = minBalanceText.toDoubleOrNull() ?: 0.0
                                viewModel.addAccount(
                                    name = cleanName,
                                    startingBalance = bal,
                                    type = selectedTier.title,
                                    minBalance = minBal
                                )
                                showAddAccountSheet = false
                                Toast.makeText(context, "Account '$cleanName' registered", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = name.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                    ) {
                        Text("Create Account", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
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
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                    ) {
                        Text("Got it", fontWeight = FontWeight.Bold, color = Color.White)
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
                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(text = payload.subtitle, fontSize = 12.5.sp, color = TextMuted, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(text = payload.headline, fontSize = 24.sp, fontWeight = FontWeight.Black, color = TextDark, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(text = payload.description, fontSize = 12.sp, color = TextMuted, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp))

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = { receiptPayload = null },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                    ) {
                        Text(text = payload.buttonText, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

private fun totalPendingBillsAttribute(accountName: String, fixedBills: List<com.example.myfin.data.FixedBillEntity>): Double {
    return fixedBills.filter {
        !it.isPaid &&
        it.type != TransactionType.INCOME &&
        !(it.type == TransactionType.CORPORATE && it.category.equals("Reimbursements & Claims", ignoreCase = true)) &&
        it.accountName.equals(accountName, ignoreCase = true)
    }.sumOf { it.amount }
}

@Composable
private fun MatrixMetricCell(
    title: String,
    value: String,
    icon: ImageVector,
    iconColor: Color,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(title, fontSize = 11.sp, color = TextMuted, fontWeight = FontWeight.Medium)
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextDark)
        Spacer(modifier = Modifier.height(1.dp))
        Text(subtitle, fontSize = 9.5.sp, color = TextMuted)
    }
}

@Composable
private fun BankAccountPhysicalCard(
    account: AccountBalanceResult,
    currencySymbol: String,
    tier: VaultTier,
    isSelected: Boolean,
    showRole: Boolean,
    pendingBillsAmount: Double,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val maskedDigits = remember(account.accountName) {
        val safeHash = abs(account.accountName.hashCode().toLong())
        String.format(Locale.US, "%04d", safeHash % 9000 + 1000)
    }
    // Use effective MAB breach check so card badge matches Cashflow Matrix banner below it
    val isMabBreached = account.isEffectiveMabBreached(pendingBillsAmount)

    Surface(
        modifier = modifier
            .shadow(if (isSelected) 4.dp else 1.5.dp, RoundedCornerShape(20.dp))
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(20.dp),
        color = CardWhite,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 0.8.dp,
            color = if (isMabBreached) Error500 else if (isSelected) tier.color else BorderLight.copy(alpha = 0.7f)
        )
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            tier.bgTint.copy(alpha = if (isSelected) 0.5f else 0.3f),
                            CardWhite
                        )
                    )
                )
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(tier.bgTint),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = tier.icon,
                        contentDescription = null,
                        tint = tier.softTextColor,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isMabBreached) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Error100
                        ) {
                            Text(
                                text = "! MAB",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                color = Error700,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                    }

                    if (showRole) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = tier.bgTint
                        ) {
                            Text(
                                text = tier.title,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = tier.softTextColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Edit Account",
                            tint = TextMuted,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = account.accountName,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = TextDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "•••• $maskedDigits",
                    fontSize = 11.sp,
                    color = TextMuted
                )
                if (account.minBalance > 0.0) {
                    Text(
                        text = "MAB: $currencySymbol${account.minBalance.toInt()}",
                        fontSize = 10.sp,
                        color = if (isMabBreached) Error700 else TextMuted,
                        fontWeight = if (isMabBreached) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "$currencySymbol${String.format(Locale.US, "%,.2f", account.currentBalance)}",
                fontSize = 17.sp,
                fontWeight = FontWeight.Black,
                color = if (account.currentBalance >= 0) TextDark else Error700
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
        shape = RoundedCornerShape(10.dp),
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
                Spacer(modifier = Modifier.width(6.dp))
                Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
                Spacer(modifier = Modifier.width(4.dp))
                Text("$percentage%", fontSize = 10.sp, color = TextMuted)
            }
            Text(amount, fontSize = 11.sp, fontWeight = FontWeight.Black, color = TextDark)
        }
    }
}
