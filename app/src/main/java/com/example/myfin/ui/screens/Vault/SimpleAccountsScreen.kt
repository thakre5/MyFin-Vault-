package com.example.myfin.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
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
import com.example.myfin.ui.BudgetViewModel
import com.example.myfin.ui.components.*
import com.example.myfin.ui.theme.*
import com.example.myfin.ui.util.CurrencyFormatter
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpleAccountsScreen(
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

    val (isDockVisible, scrollConnection) = rememberAutoScrollVisibilityConnection()

    val isDiscreetMode by viewModel.isDiscreetMode.collectAsState()
    var showTransferSheet by remember { mutableStateOf(false) }
    var showAddAccountSheet by remember { mutableStateOf(false) }
    var showReorderSheet by remember { mutableStateOf(false) }
    var showDigitalTwinSheet by remember { mutableStateOf(false) }

    var editingAccount by remember { mutableStateOf<AccountBalanceResult?>(null) }
    var pendingEditConfirmation by remember { mutableStateOf<PendingAccountEditConfirmation?>(null) }
    var accountToDelete by remember { mutableStateOf<AccountEntity?>(null) }

    val cashflowTwin by viewModel.cashflowTwinProjection.collectAsState()
    val displayAccounts = remember(uiState.activeAccounts) {
        uiState.activeAccounts
    }
    val archivedAccounts = remember(uiState.archivedAccounts) {
        uiState.archivedAccounts
    }

    val accountNames = remember(displayAccounts) { displayAccounts.map { it.accountName } }
    val netVaultCapital = remember(displayAccounts) { displayAccounts.sumOf { it.currentBalance } }

    val monthInflow = uiState.metrics.actualIncome
    val corporateOutlays = uiState.metrics.workExpenses
    val monthOutflow = uiState.metrics.actualExpenses + uiState.metrics.actualAssets + corporateOutlays

    // Snapping Carousel State & Center-Focus Auto-Detection
    val bankCardsListState = rememberLazyListState()
    val bankCardsSnapBehavior = rememberSnapFlingBehavior(lazyListState = bankCardsListState)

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

    val fabActions = remember {
        listOf(
            DockFabAction(
                icon = Icons.Default.AddCard,
                label = "Add Account",
                onClick = { showAddAccountSheet = true }
            ),
            DockFabAction(
                icon = Icons.Default.SyncAlt,
                label = "Transfer",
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
            // Top Navigation Bar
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

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Unified Accounts",
                        fontWeight = FontWeight.Black,
                        fontSize = 17.sp,
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleDiscreetMode()
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = if (isDiscreetMode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Toggle Balance Privacy",
                            tint = if (isDiscreetMode) PrimaryAccent else TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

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
                                contentDescription = "Settings",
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
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Overview Net Vault Capital Card
                item(key = "overview_liquidity_card") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(if (AppThemeState.isPitchBlack) 0.dp else 3.dp, AppShapes.card),
                        shape = AppShapes.card,
                        color = CardWhite,
                        border = BorderStroke(0.8.dp, Primary200)
                    ) {
                        Column(
                            modifier = Modifier
                                .background(HeroCardGradient)
                                .padding(18.dp)
                        ) {
                            val animatedNetCapital = rememberAnimatedAmount(netVaultCapital)
                            val animatedMonthInflow = rememberAnimatedAmount(monthInflow)
                            val animatedMonthOutflow = rememberAnimatedAmount(monthOutflow)
                            Text(
                                text = "Net Vault Capital",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = TextMuted
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isDiscreetMode) "••••••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.2f", animatedNetCapital)}",
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Black,
                                color = TextDark,
                                letterSpacing = (-0.5).sp,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = AppShapes.panel,
                                    color = CanvasLight,
                                    border = BorderStroke(0.6.dp, BorderLight.copy(alpha = 0.6f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(Success100),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.TrendingUp,
                                                contentDescription = null,
                                                tint = Success700,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Month Inflow", fontSize = 10.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = if (isDiscreetMode) "••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", animatedMonthInflow)}",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TextDark,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = AppShapes.panel,
                                    color = CanvasLight,
                                    border = BorderStroke(0.6.dp, BorderLight.copy(alpha = 0.6f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(Error100),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.TrendingDown,
                                                contentDescription = null,
                                                tint = Error700,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Month Outflow", fontSize = 10.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = if (isDiscreetMode) "••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", animatedMonthOutflow)}",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TextDark,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Active Accounts List Header
                item(key = "active_accounts_header") {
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
                                    Icon(
                                        Icons.Default.SwapVert,
                                        contentDescription = "Reorder Accounts",
                                        tint = PrimaryAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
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
                }

                // Physical Bank Cards Snapping Carousel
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
                    }
                }

                // Focused Account Snapshot Card
                activeAccount?.let { acc ->
                    item(key = "focused_account_${acc.accountName}") {
                        val tier = resolveAccountVaultTier(acc.accountType)
                        val pendingBills = remember(uiState.fixedBills, acc.accountName) {
                            totalPendingBillsForAccount(acc.accountName, uiState.fixedBills)
                        }
                        val isMabBreached = acc.isEffectiveMabBreached(pendingBills)
                        val deficit = acc.effectiveMabDeficit(pendingBills)

                        val accountTxs = remember(uiState.unfilteredTransactions, acc.accountName) {
                            uiState.unfilteredTransactions.filter { tx ->
                                !TransactionClassifier.isNpaWriteOff(tx) &&
                                    (tx.accountName.equals(acc.accountName, ignoreCase = true) ||
                                        tx.toAccountName?.equals(acc.accountName, ignoreCase = true) == true)
                            }
                        }
                        val accInflows = remember(accountTxs, acc.accountName) {
                            accountTxs.filter {
                                (it.type == TransactionType.INCOME && it.accountName.equals(acc.accountName, ignoreCase = true)) ||
                                (it.type == TransactionType.TRANSFER && it.toAccountName?.equals(acc.accountName, ignoreCase = true) == true) ||
                                (it.accountName.equals(acc.accountName, ignoreCase = true) && TransactionClassifier.isCorporateReimbursement(it))
                            }.sumOf { it.amount }
                        }
                        val accOutflows = remember(accountTxs, acc.accountName) {
                            accountTxs.filter {
                                (it.type == TransactionType.EXPENSE && it.accountName.equals(acc.accountName, ignoreCase = true)) ||
                                (it.type == TransactionType.ASSET && it.accountName.equals(acc.accountName, ignoreCase = true)) ||
                                (it.type == TransactionType.TRANSFER && it.accountName.equals(acc.accountName, ignoreCase = true)) ||
                                (it.accountName.equals(acc.accountName, ignoreCase = true) && TransactionClassifier.isCorporateOutlay(it))
                            }.sumOf { it.amount }
                        }
                        val netDelta = accInflows - accOutflows

                        val simpleVaultNowAlerts = remember(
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
                            text = "Account Snapshot (${acc.accountName})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        VaultNowBar(
                            alerts = simpleVaultNowAlerts,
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
                                        title = "Base (Starting)",
                                        value = if (isDiscreetMode) "••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", acc.startingBalance)}",
                                        icon = Icons.Default.AccountBalanceWallet,
                                        iconColor = tier.color,
                                        subtitle = "Initial opening balance",
                                        modifier = Modifier.weight(1f)
                                    )

                                    Spacer(modifier = Modifier.width(12.dp))

                                    SharedMatrixMetricCell(
                                        title = "Ring-Fenced AutoPay",
                                        value = if (isDiscreetMode) "••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", pendingBills)}",
                                        icon = Icons.Default.Schedule,
                                        iconColor = PrimaryAccent,
                                        subtitle = "Queued for this account",
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                HorizontalDivider(color = BorderLight.copy(alpha = 0.6f), thickness = 0.8.dp)
                                Spacer(modifier = Modifier.height(12.dp))

                                Row(modifier = Modifier.fillMaxWidth()) {
                                    SharedMatrixMetricCell(
                                        title = "Cycle Inflow",
                                        value = if (isDiscreetMode) "••••" else "+${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", accInflows)}",
                                        icon = Icons.AutoMirrored.Filled.TrendingUp,
                                        iconColor = Success500,
                                        subtitle = "Credits & incoming transfers",
                                        modifier = Modifier.weight(1f)
                                    )

                                    Spacer(modifier = Modifier.width(12.dp))

                                    SharedMatrixMetricCell(
                                        title = "Net Flow",
                                        value = if (isDiscreetMode) "••••" else "${if (netDelta >= 0) "+" else "-"}${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", abs(netDelta))}",
                                        icon = if (netDelta >= 0) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                                        iconColor = if (netDelta >= 0) Success500 else Error500,
                                        subtitle = "Retained balance change",
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Button(
                                    onClick = { showTransferSheet = true },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                                    shape = AppShapes.pill,
                                    colors = ButtonDefaults.buttonColors(containerColor = tier.color)
                                ) {
                                    val inkColor = contrastOnColor(tier.color)
                                    Icon(Icons.Default.SyncAlt, contentDescription = null, tint = inkColor, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Transfer to / from ${acc.accountName}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = inkColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Archived Accounts Section
                if (archivedAccounts.isNotEmpty()) {
                    item(key = "archived_accounts_header") {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Archived Accounts (${archivedAccounts.size})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = TextMuted
                        )
                    }

                    items(archivedAccounts, key = { it.accountName }) { acc ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = AppShapes.card,
                            color = CardWhite,
                            border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.7f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = acc.accountName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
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

        // Edit Account Bottom Sheet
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
                title = "Reorder Accounts",
                subtitle = "Adjust display sequence across screens and quick-pick menus",
                onDismiss = { showReorderSheet = false },
                onSaveOrder = { updatedEntities ->
                    viewModel.reorderAccounts(updatedEntities)
                    showReorderSheet = false
                    Toast.makeText(context, "Account sequence saved", Toast.LENGTH_SHORT).show()
                }
            )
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

        // Instant Transfer Bottom Sheet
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
                        Toast.makeText(context, "Transferred $amtLabel to $to", Toast.LENGTH_SHORT).show()
                    }
                    showTransferSheet = false
                }
            )
        }

        // Add Account Bottom Sheet
        if (showAddAccountSheet) {
            SharedAddAccountBottomSheet(
                subtitle = "Register a new balance ledger",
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
                    Toast.makeText(context, "Account '$cleanName' added", Toast.LENGTH_SHORT).show()
                }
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
