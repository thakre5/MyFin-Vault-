package com.example.myfin.ui.screens

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.myfin.data.CategoryEntity
import com.example.myfin.data.TransactionType
import com.example.myfin.ui.BudgetViewModel
import com.example.myfin.ui.CategoryPerformance
import com.example.myfin.ui.components.AnimatedSegmentedBar
import com.example.myfin.ui.components.AppBottomDock
import com.example.myfin.ui.components.AppModalBottomSheet
import com.example.myfin.ui.components.AppMotion
import com.example.myfin.ui.components.DockFabAction
import com.example.myfin.ui.components.NavigationTarget
import com.example.myfin.ui.components.SharedMonthYearPickerSheet
import com.example.myfin.ui.components.rememberAnimatedAmount
import com.example.myfin.ui.components.rememberAutoScrollVisibilityConnection
import com.example.myfin.ui.components.tactilePressScale
import com.example.myfin.ui.theme.*
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

private val MONTH_NAMES = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

private val EXPENSE_PRIORITY = listOf(
    "Debt & Financial Obligations",
    "Utilities & Living Bills",
    "Everyday Living",
    "Health & Medical",
    "Family & Home Support",
    "Leisure, Trips & Media",
    "General"
)

private val INCOME_PRIORITY = listOf(
    "Salary & Professional Inflow",
    "Passive & Capital Drawdowns",
    "Refunds & Recoveries",
    "General"
)

private val ASSET_PRIORITY = listOf(
    "Investments & Wealth",
    "Liquid Reserves & Receivables",
    "General"
)

private val CORPORATE_PRIORITY = listOf(
    "Work & Professional",
    "Reimbursements & Claims",
    "General"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BudgetPlannerScreen(
    viewModel: BudgetViewModel,
    onOpenDrawer: () -> Unit,
    onNavigateToTaxonomy: () -> Unit = {},
    onNavigateToMonthly: () -> Unit = {},
    onNavigateToYearly: () -> Unit = {},
    onNavigateToVaults: () -> Unit = {},
    onNavigateToAnalytics: () -> Unit = {}
) {
    val context = LocalContext.current
    val uiState by viewModel.monthlyUiState.collectAsState()
    val userProfile by viewModel.userProfile.collectAsState()
    val isDiscreetMode by viewModel.isDiscreetMode.collectAsState()

    var selectedSegment by remember { mutableStateOf(TransactionType.EXPENSE) }
    var lockedCategoryAlert by remember { mutableStateOf<CategoryPerformance?>(null) }
    var editingCategory by remember { mutableStateOf<CategoryPerformance?>(null) }
    var showQuickSelectTargetSheet by remember { mutableStateOf(false) }
    var showCopyPlanDialog by remember { mutableStateOf(false) }
    var showMonthPicker by remember { mutableStateOf(false) }

    val (isDockVisible, scrollConnection) = rememberAutoScrollVisibilityConnection()

    // Discipline Timeline (5th of the month budget ceiling lock)
    val todayCal = remember(uiState.selectedMonth, uiState.selectedYear) { Calendar.getInstance() }
    val currentCalendarMonth = todayCal.get(Calendar.MONTH) + 1
    val currentCalendarYear = todayCal.get(Calendar.YEAR)
    val currentDayOfMonth = todayCal.get(Calendar.DAY_OF_MONTH)

    val isCurrentMonth = (uiState.selectedMonth == currentCalendarMonth) && (uiState.selectedYear == currentCalendarYear)
    val isPastMonth = (uiState.selectedYear < currentCalendarYear) ||
            (uiState.selectedYear == currentCalendarYear && uiState.selectedMonth < currentCalendarMonth)
    val isPastFifth = isCurrentMonth && (currentDayOfMonth > 5)

    // Financial Allocation Baseline Metrics
    val totalPlannedIncome = uiState.metrics.plannedIncome
    val effectiveIncomeBaseline = if (totalPlannedIncome > 0.0) totalPlannedIncome else userProfile.baseMonthlyIncome
    val totalPlannedExpenses = uiState.metrics.plannedExpenses
    val totalPlannedAssets = uiState.metrics.plannedAssets
    val totalAllocated = totalPlannedExpenses + totalPlannedAssets
    val unallocatedBuffer = effectiveIncomeBaseline - totalAllocated
    val allocationPercentage = if (effectiveIncomeBaseline > 0) {
        ((totalAllocated / effectiveIncomeBaseline) * 100).toInt()
    } else 0
    val isOverAllocated = effectiveIncomeBaseline > 0 && unallocatedBuffer < 0
    val isBalancedBudget = effectiveIncomeBaseline > 0 && abs(unallocatedBuffer) < 1.0

    // Prioritized Category Resolution with Type Isolation & Orphan Safety
    val displayedCategories = remember(uiState.masterCategories, uiState.categories, uiState.category3MonthAverages, selectedSegment) {
        resolveSegmentBudgetCategories(
            masterCategories = uiState.masterCategories,
            performanceList = uiState.categories,
            category3MonthAverages = uiState.category3MonthAverages,
            segment = selectedSegment
        )
    }

    val fabActions = remember(selectedSegment, isPastMonth, isPastFifth) {
        when (selectedSegment) {
            TransactionType.EXPENSE -> listOf(
                DockFabAction(
                    icon = Icons.Default.Tune,
                    label = "Set Expense Target",
                    onClick = {
                        if (isPastMonth) {
                            Toast.makeText(context, "Historical months are read-only.", Toast.LENGTH_SHORT).show()
                        } else {
                            showQuickSelectTargetSheet = true
                        }
                    }
                ),
                DockFabAction(
                    icon = Icons.Default.Autorenew,
                    label = "Manage Fixed Bills",
                    onClick = { onNavigateToMonthly() }
                ),
                DockFabAction(
                    icon = Icons.Default.History,
                    label = "Copy Last Month's Plan",
                    onClick = {
                        if (isPastMonth) {
                            Toast.makeText(context, "Cannot overwrite historical months.", Toast.LENGTH_SHORT).show()
                        } else {
                            showCopyPlanDialog = true
                        }
                    }
                )
            )
            TransactionType.INCOME -> listOf(
                DockFabAction(
                    icon = Icons.Default.TrendingUp,
                    label = "Set Income Target",
                    onClick = {
                        if (isPastMonth) {
                            Toast.makeText(context, "Historical months are read-only.", Toast.LENGTH_SHORT).show()
                        } else {
                            showQuickSelectTargetSheet = true
                        }
                    }
                ),
                DockFabAction(
                    icon = Icons.Default.History,
                    label = "Copy Last Month's Plan",
                    onClick = {
                        if (isPastMonth) {
                            Toast.makeText(context, "Cannot overwrite historical months.", Toast.LENGTH_SHORT).show()
                        } else {
                            showCopyPlanDialog = true
                        }
                    }
                )
            )
            TransactionType.ASSET -> listOf(
                DockFabAction(
                    icon = Icons.Default.PieChart,
                    label = "Set SIP Target",
                    onClick = {
                        if (isPastMonth) {
                            Toast.makeText(context, "Historical months are read-only.", Toast.LENGTH_SHORT).show()
                        } else {
                            showQuickSelectTargetSheet = true
                        }
                    }
                ),
                DockFabAction(
                    icon = Icons.Default.History,
                    label = "Copy Last Month's Plan",
                    onClick = {
                        if (isPastMonth) {
                            Toast.makeText(context, "Cannot overwrite historical months.", Toast.LENGTH_SHORT).show()
                        } else {
                            showCopyPlanDialog = true
                        }
                    }
                )
            )
            TransactionType.CORPORATE -> listOf(
                DockFabAction(
                    icon = Icons.Default.Work,
                    label = "Set Corporate Target",
                    onClick = {
                        if (isPastMonth) {
                            Toast.makeText(context, "Historical months are read-only.", Toast.LENGTH_SHORT).show()
                        } else {
                            showQuickSelectTargetSheet = true
                        }
                    }
                ),
                DockFabAction(
                    icon = Icons.Default.History,
                    label = "Copy Last Month's Plan",
                    onClick = {
                        if (isPastMonth) {
                            Toast.makeText(context, "Cannot overwrite historical months.", Toast.LENGTH_SHORT).show()
                        } else {
                            showCopyPlanDialog = true
                        }
                    }
                )
            )
            TransactionType.TRANSFER -> emptyList()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasLight)
            .nestedScroll(scrollConnection)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. PINNED TOP HEADER
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(2f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CanvasLight)
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp)
                        .padding(top = 6.dp, bottom = 8.dp)
                ) {
                    // Top Navigation Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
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
                            text = "Budget Planner",
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp,
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false).padding(horizontal = 6.dp)
                        )

                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 44.dp)
                                .clip(AppShapes.pill)
                                .clickable { showMonthPicker = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = AppShapes.pill,
                                color = CardWhite,
                                border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.7f)),
                                shadowElevation = if (AppThemeState.isPitchBlack) 0.dp else 2.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${MONTH_NAMES[(uiState.selectedMonth - 1).coerceIn(0, 11)]} ${uiState.selectedYear}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextDark
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = PrimaryAccent, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 4-Way Segment Switcher with Sliding Pill
                    val plannerSegments = remember {
                        listOf(
                            TransactionType.EXPENSE,
                            TransactionType.INCOME,
                            TransactionType.ASSET,
                            TransactionType.CORPORATE
                        )
                    }
                    AnimatedSegmentedBar(
                        items = plannerSegments,
                        selectedItem = selectedSegment,
                        onSelect = { selectedSegment = it },
                        labelProvider = { type ->
                            when (type) {
                                TransactionType.EXPENSE -> "Expenses"
                                TransactionType.INCOME -> "Income"
                                TransactionType.ASSET -> "Assets / SIP"
                                TransactionType.CORPORATE -> "Corporate"
                                TransactionType.TRANSFER -> "Transfers"
                            }
                        },
                        activeColorProvider = { type ->
                            when (type) {
                                TransactionType.EXPENSE -> Error500
                                TransactionType.INCOME -> Success500
                                TransactionType.ASSET -> SoftTeal
                                TransactionType.CORPORATE -> Warning700
                                TransactionType.TRANSFER -> TransferAccent
                            }
                        },
                        containerColor = Neutral100,
                        indicatorColor = if (AppThemeState.isPitchBlack) PopupSurface else CardWhite,
                        containerShape = AppShapes.chip,
                        indicatorShape = AppShapes.pill,
                        containerPadding = 2.5.dp,
                        itemVerticalPadding = 6.dp,
                        fontSize = 10.5.sp
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(CanvasLight, CanvasLight.copy(alpha = 0f))
                            )
                        )
                )
            }

            // 2. SCROLLABLE CATEGORY LIMITS LIST WITH DIRECTIONAL SEGMENT TRANSITION
            AnimatedContent(
                targetState = selectedSegment,
                label = "budgetPlannerSegmentTransition",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                transitionSpec = {
                    val segOrder = listOf(
                        TransactionType.EXPENSE,
                        TransactionType.INCOME,
                        TransactionType.ASSET,
                        TransactionType.CORPORATE
                    )
                    AppMotion.directionalSlide(
                        isForward = segOrder.indexOf(targetState) >= segOrder.indexOf(initialState),
                        slideFraction = 0.14f,
                        durationMillis = 300
                    )
                }
            ) { targetSeg ->
                val targetCategories = remember(uiState.masterCategories, uiState.categories, uiState.category3MonthAverages, targetSeg) {
                    resolveSegmentBudgetCategories(
                        masterCategories = uiState.masterCategories,
                        performanceList = uiState.categories,
                        category3MonthAverages = uiState.category3MonthAverages,
                        segment = targetSeg
                    )
                }
                val committedByCatMap = remember(uiState.fixedBills, targetSeg) {
                    uiState.fixedBills
                        .filter { it.type == targetSeg }
                        .groupBy { it.category.trim().lowercase(Locale.ROOT) }
                        .mapValues { (_, bills) -> bills.sumOf { it.amount } }
                }
                val masterByCatMap = remember(uiState.masterCategories, targetSeg) {
                    uiState.masterCategories
                        .filter { it.type == targetSeg }
                        .associateBy { it.name.trim().lowercase(Locale.ROOT) }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    contentPadding = PaddingValues(
                        top = 4.dp,
                        bottom = 116.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    )
                ) {
                    item(key = "inflow_baseline_hero") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(if (AppThemeState.isPitchBlack) 0.dp else 3.dp, AppShapes.card),
                            shape = AppShapes.card,
                            color = CardWhite,
                            border = BorderStroke(
                                1.dp,
                                if (isOverAllocated) Error500.copy(alpha = 0.4f) else Primary200
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                CardWhite,
                                                if (isOverAllocated) Error100.copy(alpha = 0.35f) else Primary50.copy(alpha = 0.65f)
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
                                    Text(
                                        text = "MONTHLY INFLOW BASELINE",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        color = TextMuted,
                                        letterSpacing = 0.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)
                                    )

                                    Surface(
                                        shape = AppShapes.pill,
                                        color = when {
                                            effectiveIncomeBaseline == 0.0 -> Neutral100
                                            isOverAllocated -> Error100
                                            isBalancedBudget -> Success100
                                            else -> Primary50
                                        }
                                    ) {
                                        Text(
                                            text = when {
                                                effectiveIncomeBaseline == 0.0 -> "Baseline Unset"
                                                isOverAllocated -> "Over-allocated ($allocationPercentage%)"
                                                isBalancedBudget -> "100% Balanced"
                                                else -> "$allocationPercentage% Allocated"
                                            },
                                            color = when {
                                                effectiveIncomeBaseline == 0.0 -> TextMuted
                                                isOverAllocated -> Error700
                                                isBalancedBudget -> Success700
                                                else -> PrimaryTextOnSoft
                                            },
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp),
                                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(2.dp))

                                val animatedIncomeBaseline = rememberAnimatedAmount(effectiveIncomeBaseline)
                                Text(
                                    text = if (isDiscreetMode) "${userProfile.currencySymbol} ••••" else "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", animatedIncomeBaseline)}",
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextDark,
                                    letterSpacing = (-0.4).sp,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )

                                Text(
                                    text = when {
                                        effectiveIncomeBaseline == 0.0 -> "Configure expected income in the Income tab to track allocation buffer"
                                        isOverAllocated -> if (isDiscreetMode) "Deficit: Outflows exceed income" else "Deficit: Outflows exceed income by ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", abs(unallocatedBuffer))}"
                                        isBalancedBudget -> "Zero-Based Budget achieved: Every currency unit is assigned"
                                        else -> if (isDiscreetMode) "Unallocated buffer: ••••" else "Unallocated buffer: ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", unallocatedBuffer)} available to assign"
                                    },
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isOverAllocated) Error700 else if (isBalancedBudget) Success700 else TextMuted
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                val maxDenominator = max(effectiveIncomeBaseline, totalAllocated)
                                val targetExpenseFrac = if (maxDenominator > 0) (totalPlannedExpenses / maxDenominator).toFloat().coerceIn(0f, 1f) else 0f
                                val targetAssetFrac = if (maxDenominator > 0) (totalPlannedAssets / maxDenominator).toFloat().coerceIn(0f, 1f) else 0f
                                val expenseFraction by animateFloatAsState(
                                    targetValue = targetExpenseFrac,
                                    animationSpec = tween(480, easing = AppMotion.EmphasizedDecelerate),
                                    label = "plannerExpBar"
                                )
                                val assetFraction by animateFloatAsState(
                                    targetValue = targetAssetFrac,
                                    animationSpec = tween(480, easing = AppMotion.EmphasizedDecelerate),
                                    label = "plannerAssetBar"
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Neutral200)
                                ) {
                                    if (expenseFraction >= 0.005f) {
                                        Box(
                                            modifier = Modifier
                                                .weight(expenseFraction)
                                                .fillMaxHeight()
                                                .background(Error500)
                                        )
                                    }
                                    if (assetFraction >= 0.005f) {
                                        Box(
                                            modifier = Modifier
                                                .weight(assetFraction)
                                                .fillMaxHeight()
                                                .background(SoftTeal)
                                        )
                                    }
                                    val remainder = (1f - (expenseFraction + assetFraction)).coerceAtLeast(0f)
                                    if (remainder >= 0.005f) {
                                        Box(
                                            modifier = Modifier
                                                .weight(remainder)
                                                .fillMaxHeight()
                                                .background(Color.Transparent)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(Error500))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (isDiscreetMode) "Expenses: ••••" else "Expenses: ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", totalPlannedExpenses)}",
                                            fontSize = 10.sp,
                                            color = TextDark,
                                            fontWeight = FontWeight.SemiBold,
                                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(SoftTeal))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (isDiscreetMode) "Assets/SIP: ••••" else "Assets/SIP: ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", totalPlannedAssets)}",
                                            fontSize = 10.sp,
                                            color = TextDark,
                                            fontWeight = FontWeight.SemiBold,
                                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    if (targetCategories.isEmpty()) {
                        item(key = "empty_categories") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = AppShapes.card,
                                color = CardWhite
                            ) {
                                Box(modifier = Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
                                    Text("No categories in this segment", fontSize = 12.sp, color = TextMuted)
                                }
                            }
                        }
                    } else {
                        items(targetCategories, key = { "${it.type.name}_${it.category}" }) { cat ->
                        val catKey = cat.category.trim().lowercase(Locale.ROOT)
                        val committedAmount = committedByCatMap[catKey] ?: 0.0
                        val isLocked = isPastMonth || (isCurrentMonth && isPastFifth && cat.plannedAmount > 0.0)
                        val masterEntry = masterByCatMap[catKey]
                        val isLegacy = masterEntry?.isLegacy == true
                        val isNew = masterEntry?.isNew == true

                        BudgetCategoryCleanCard(
                            category = cat,
                            committedAutoPay = committedAmount,
                            currencySymbol = userProfile.currencySymbol,
                            isDiscreet = isDiscreetMode,
                            isLocked = isLocked,
                            isLegacy = isLegacy,
                            isNew = isNew,
                            priorClosingPendingReimbursement = uiState.metrics.priorClosingPendingReimbursement,
                            expectedMonthlyIncome = userProfile.baseMonthlyIncome,
                            onClick = {
                                if (isPastMonth) {
                                    Toast.makeText(context, "Historical months cannot be modified.", Toast.LENGTH_SHORT).show()
                                } else if (isCurrentMonth && isPastFifth && cat.plannedAmount > 0.0) {
                                    lockedCategoryAlert = cat
                                } else {
                                    editingCategory = cat
                                }
                            }
                        )
                        Spacer(modifier = Modifier.height(7.dp))
                    }
                }
                }
            }
        }

        // 3. FLOATING BOTTOM DOCK
        AppBottomDock(
            currentSelection = NavigationTarget.BUDGET_PLANNER,
            onSelectTarget = { target ->
                when (target) {
                    NavigationTarget.MONTHLY_VIEW -> onNavigateToMonthly()
                    NavigationTarget.DATA_SET -> onNavigateToTaxonomy()
                    NavigationTarget.VAULT_ACCOUNTS -> onNavigateToVaults()
                    NavigationTarget.REPORTS_ANALYTICS -> onNavigateToAnalytics()
                    NavigationTarget.YEARLY_VIEW -> onNavigateToYearly()
                    NavigationTarget.BUDGET_PLANNER -> {}
                    else -> {}
                }
            },
            fabActions = fabActions,
            isVisible = isDockVisible.value,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(4f)
        )

        // Month / Year Picker Bottom Sheet
        if (showMonthPicker) {
            SharedMonthYearPickerSheet(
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

        // Alert: Locked Past the 5th
        lockedCategoryAlert?.let { cat ->
            val frozenLimitText = if (isDiscreetMode) {
                "${userProfile.currencySymbol} ••••"
            } else {
                "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", cat.plannedAmount)}"
            }
            AlertDialog(
                onDismissRequest = { lockedCategoryAlert = null },
                containerColor = PopupSurface,
                tonalElevation = 0.dp,
                title = { Text("Budget Ceiling Frozen", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextDark) },
                text = {
                    Text(
                        "Budget limits lock after the 5th of the month to preserve month-end discipline. Your planned limit of $frozenLimitText for '${cat.category}' is frozen.\n\nDo you need an emergency override?",
                        color = TextMuted
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val target = cat
                            lockedCategoryAlert = null
                            editingCategory = target
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Error500,
                            contentColor = contrastOnColor(Error500)
                        ),
                        shape = AppShapes.pill
                    ) {
                        Text("Emergency Override", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { lockedCategoryAlert = null }) {
                        Text("Keep Frozen", color = TextDark)
                    }
                }
            )
        }

        // Alert: Copy Last Month's Plan Confirmation
        if (showCopyPlanDialog) {
            AlertDialog(
                onDismissRequest = { showCopyPlanDialog = false },
                containerColor = PopupSurface,
                tonalElevation = 0.dp,
                title = { Text("Copy Last Month's Plan?", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextDark) },
                text = {
                    Text(
                        "This will copy active planned category limits from the previous month into ${MONTH_NAMES[(uiState.selectedMonth - 1).coerceIn(0, 11)]} ${uiState.selectedYear}. Retired legacy categories are excluded.",
                        fontSize = 13.sp,
                        color = TextMuted
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.copyPreviousMonthBudget { count ->
                                Toast.makeText(context, "$count active budget targets synced from previous month!", Toast.LENGTH_SHORT).show()
                            }
                            showCopyPlanDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Primary600,
                            contentColor = contrastOnColor(Primary600)
                        ),
                        shape = AppShapes.pill
                    ) {
                        Text("Copy Plan", fontWeight = FontWeight.Bold, color = contrastOnColor(Primary600))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCopyPlanDialog = false }) {
                        Text("Cancel", color = TextDark)
                    }
                }
            )
        }

        // Sheet: Quick Pick Target from FAB
        if (showQuickSelectTargetSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

            AppModalBottomSheet(
                onDismissRequest = { showQuickSelectTargetSheet = false },
                sheetState = sheetState,
                cornerRadius = 24.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 22.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Select ${selectedSegment.name.lowercase().replaceFirstChar { it.uppercase() }} Category",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = TextDark
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("Choose a category to set or modify its monthly target ceiling", fontSize = 11.5.sp, color = TextMuted)

                    Spacer(modifier = Modifier.height(14.dp))

                    LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                        items(displayedCategories, key = { "${it.type.name}_${it.category}" }) { cat ->
                            val isFrozen = isCurrentMonth && isPastFifth && (cat.plannedAmount > 0.0)
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .clip(AppShapes.pill)
                                    .clickable {
                                        showQuickSelectTargetSheet = false
                                        if (isFrozen) {
                                            lockedCategoryAlert = cat
                                        } else {
                                            editingCategory = cat
                                        }
                                    },
                                shape = AppShapes.pill,
                                color = CanvasLight,
                                border = BorderStroke(0.6.dp, BorderLight)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = cat.category,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = if (isFrozen) TextMuted else TextDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(end = 10.dp)
                                    )
                                    if (isFrozen) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Lock, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Frozen", fontSize = 11.sp, color = TextMuted)
                                        }
                                    } else {
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = if (cat.plannedAmount > 0) {
                                                    if (isDiscreetMode) "••••" else "${userProfile.currencySymbol}${cat.plannedAmount.toInt()}"
                                                } else "Unset",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = if (cat.plannedAmount > 0) PrimaryAccent else TextMuted,
                                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                            )
                                            if (cat.type == TransactionType.EXPENSE && cat.averageMonthlySpend > 0.0) {
                                                Text(
                                                    text = if (isDiscreetMode) "avg ••••" else "avg ${userProfile.currencySymbol}${cat.averageMonthlySpend.toInt()}",
                                                    fontSize = 10.sp,
                                                    color = TextMuted,
                                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }
        }

        // Sheet: Set Category Target Budget
        editingCategory?.let { cat ->
            val committedAutoPay = remember(uiState.fixedBills, cat) {
                uiState.fixedBills.filter {
                    it.category.equals(cat.category, ignoreCase = true) && it.type == cat.type
                }.sumOf { it.amount }
            }
            val avgSpend = cat.averageMonthlySpend
            var customAmountText by remember(cat) {
                mutableStateOf(
                    if (cat.plannedAmount > 0) {
                        if (cat.plannedAmount % 1.0 == 0.0) cat.plannedAmount.toLong().toString()
                        else cat.plannedAmount.toString()
                    } else ""
                )
            }
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val focusManager = LocalFocusManager.current
            val haptic = LocalHapticFeedback.current
            var amountError by remember(cat) { mutableStateOf<String?>(null) }
            var showResetConfirm by remember(cat) { mutableStateOf(false) }

            val parsedCustomAmt = customAmountText.toDoubleOrNull() ?: 0.0
            val isSignificantlyUnderBudget = cat.type == TransactionType.EXPENSE &&
                    avgSpend > 0.0 && parsedCustomAmt > 0.0 && parsedCustomAmt < (avgSpend * 0.75)

            AppModalBottomSheet(
                onDismissRequest = { editingCategory = null },
                sheetState = sheetState,
                cornerRadius = 24.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Set Budget: ${cat.category}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        IconButton(
                            onClick = { editingCategory = null },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(CanvasLight)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = TextDark, modifier = Modifier.size(16.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    val infoSubtitle = when {
                        committedAutoPay > 0 && avgSpend > 0.0 ->
                            "AutoPay Floor: ${userProfile.currencySymbol}${committedAutoPay.toInt()}  •  3M Avg: ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", avgSpend)}"
                        committedAutoPay > 0 ->
                            "Committed AutoPay Floor: ${userProfile.currencySymbol}${committedAutoPay.toInt()}"
                        avgSpend > 0.0 ->
                            "3-Month Spending Average: ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", avgSpend)}"
                        else ->
                            "Configure monthly baseline limit for this category"
                    }

                    Text(
                        text = infoSubtitle,
                        fontSize = 11.5.sp,
                        color = if (committedAutoPay > 0) PrimaryAccent else TextMuted,
                        fontWeight = if (committedAutoPay > 0) FontWeight.SemiBold else FontWeight.Normal
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = customAmountText,
                        onValueChange = { input ->
                            val filtered = input.filter { it.isDigit() || it == '.' }
                            val parts = filtered.split('.')
                            customAmountText = if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
                            amountError = null
                        },
                        label = { Text("Planned Amount (${userProfile.currencySymbol})", fontSize = 12.sp) },
                        isError = amountError != null,
                        supportingText = amountError?.let { errMsg ->
                            { Text(errMsg, fontSize = 11.sp, color = Error700) }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppShapes.inputField,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PrimaryAccent,
                            unfocusedBorderColor = BorderLight
                        )
                    )

                    // Quick-Budget Suggestions Chips
                    val showProfileSalaryChip = cat.type == TransactionType.INCOME &&
                        cat.category.equals("Salary & Professional Inflow", ignoreCase = true) &&
                        userProfile.baseMonthlyIncome > 0.0
                    if ((cat.type == TransactionType.EXPENSE && (avgSpend > 0.0 || committedAutoPay > 0.0)) || showProfileSalaryChip) {
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (showProfileSalaryChip) {
                                Surface(
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .clip(AppShapes.pill)
                                        .clickable {
                                            customAmountText = userProfile.baseMonthlyIncome.toInt().toString()
                                            amountError = null
                                        },
                                    shape = AppShapes.pill,
                                    color = Success100,
                                    border = BorderStroke(0.8.dp, Success500.copy(alpha = 0.4f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AccountBalanceWallet,
                                            contentDescription = null,
                                            tint = Success700,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "Use Profile Salary (${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", userProfile.baseMonthlyIncome)})",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Success700
                                        )
                                    }
                                }
                            }
                            if (avgSpend > 0.0) {
                                Surface(
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .clip(AppShapes.pill)
                                        .clickable {
                                            val roundedVal = avgSpend.toInt()
                                            customAmountText = roundedVal.toString()
                                        },
                                    shape = AppShapes.pill,
                                    color = Primary50,
                                    border = BorderStroke(0.8.dp, Primary200)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.TrendingUp,
                                            contentDescription = null,
                                            tint = PrimaryTextOnSoft,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "Use 3M Avg (${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", avgSpend)})",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryTextOnSoft
                                        )
                                    }
                                }
                            }

                            if (committedAutoPay > 0.0) {
                                Surface(
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .clip(AppShapes.pill)
                                        .clickable {
                                            val floorVal = committedAutoPay.toInt()
                                            customAmountText = floorVal.toString()
                                        },
                                    shape = AppShapes.pill,
                                    color = CanvasLight,
                                    border = BorderStroke(0.8.dp, BorderLight)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = null,
                                            tint = TextDark,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "Use Floor (${userProfile.currencySymbol}${committedAutoPay.toInt()})",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextDark
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Soft Warning for Significant Under-Budgeting
                    if (isSignificantlyUnderBudget) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = Warning700,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Target is lower than your 3-month average (${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", avgSpend)}).",
                                fontSize = 10.5.sp,
                                color = Warning700,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(500, 1000, 5000, 10000).forEach { inc ->
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 38.dp)
                                    .clip(AppShapes.pill)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val current = customAmountText.toDoubleOrNull() ?: 0.0
                                        val sum = current + inc
                                        customAmountText = if (sum % 1.0 == 0.0) sum.toLong().toString() else String.format(Locale.US, "%.2f", sum)
                                        amountError = null
                                    },
                                shape = AppShapes.pill,
                                color = CanvasLight,
                                border = BorderStroke(0.6.dp, BorderLight)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 9.dp)
                                ) {
                                    Text(
                                        text = "+${userProfile.currencySymbol}${if (inc >= 1000) "${inc / 1000}k" else "$inc"}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextDark,
                                        textAlign = TextAlign.Center,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showResetConfirm = true },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = AppShapes.pill,
                            border = BorderStroke(1.dp, Error500.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Error700)
                        ) {
                            Text(
                                text = if (committedAutoPay > 0 && (cat.type == TransactionType.EXPENSE || cat.type == TransactionType.ASSET)) "Reset to Floor" else "Reset",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }

                        Button(
                            onClick = {
                                val parsedInputAmt = customAmountText.toDoubleOrNull()
                                when {
                                    customAmountText.isBlank() || parsedInputAmt == null || parsedInputAmt < 0.0 -> {
                                        amountError = "Enter a valid non-negative amount"
                                    }
                                    committedAutoPay > 0 && (cat.type == TransactionType.EXPENSE || cat.type == TransactionType.ASSET) && parsedInputAmt < committedAutoPay -> {
                                        amountError = "Cannot be below committed AutoPay (${userProfile.currencySymbol}${committedAutoPay.toInt()})"
                                    }
                                    else -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.updateCategoryBudget(cat.category, parsedInputAmt, cat.type)
                                        editingCategory = null
                                    }
                                }
                            },
                            modifier = Modifier.weight(1.3f).heightIn(min = 48.dp),
                            shape = AppShapes.pill,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Primary600,
                                contentColor = contrastOnColor(Primary600)
                            )
                        ) {
                            Text("Save Plan", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            if (showResetConfirm) {
                val hasFloor = committedAutoPay > 0 && (cat.type == TransactionType.EXPENSE || cat.type == TransactionType.ASSET)
                val resetTarget = if (hasFloor) committedAutoPay else 0.0
                AlertDialog(
                    onDismissRequest = { showResetConfirm = false },
                    containerColor = PopupSurface,
                    tonalElevation = 0.dp,
                    title = {
                        Text(
                            text = if (hasFloor) "Reset to AutoPay Floor?" else "Reset Budget Target?",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = TextDark
                        )
                    },
                    text = {
                        Text(
                            text = if (hasFloor)
                                "This will reset '${cat.category}' to its committed AutoPay floor of ${userProfile.currencySymbol}${committedAutoPay.toInt()}."
                            else
                                "This will clear the planned budget for '${cat.category}' back to ${userProfile.currencySymbol}0.",
                            fontSize = 13.sp,
                            color = TextMuted
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.updateCategoryBudget(cat.category, resetTarget, cat.type)
                                showResetConfirm = false
                                editingCategory = null
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Error500,
                                contentColor = contrastOnColor(Error500)
                            ),
                            shape = AppShapes.pill
                        ) {
                            Text(if (hasFloor) "Reset to Floor" else "Reset", fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showResetConfirm = false }) {
                            Text("Cancel", color = TextDark)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun BudgetCategoryCleanCard(
    category: CategoryPerformance,
    committedAutoPay: Double,
    currencySymbol: String,
    isDiscreet: Boolean = false,
    isLocked: Boolean,
    isLegacy: Boolean = false,
    isNew: Boolean = false,
    priorClosingPendingReimbursement: Double = 0.0,
    expectedMonthlyIncome: Double = 0.0,
    onClick: () -> Unit
) {
    val (typeColor, typeBg) = when (category.type) {
        TransactionType.INCOME -> Success700 to Success100
        TransactionType.EXPENSE -> Error700 to Error100
        TransactionType.ASSET -> SoftTealTextOnSoft to SoftTealLight
        TransactionType.CORPORATE -> Warning700 to Warning100
        TransactionType.TRANSFER -> TransferTextOnSoft to TransferSoft
    }

    val barColor = when (category.type) {
        TransactionType.INCOME -> Success500
        TransactionType.EXPENSE -> Error500
        TransactionType.ASSET -> SoftTeal
        TransactionType.CORPORATE -> Warning500
        TransactionType.TRANSFER -> TransferAccent
    }

    val fmt = { v: Double -> if (isDiscreet) "••••" else "${currencySymbol}${String.format(Locale.US, "%,.0f", v)}" }
    val subtitleText = when (category.type) {
        TransactionType.EXPENSE -> when {
            committedAutoPay > 0.0 -> "AutoPay committed: ${fmt(committedAutoPay)}" +
                if (category.actualAmount > 0.0) " • Spent: ${fmt(category.actualAmount)}" else ""
            category.plannedAmount > 0.0 -> "Actual spent: ${fmt(category.actualAmount)}"
            isLegacy -> "Legacy category (retiring next month)"
            else -> "Tap to set budget target"
        }
        TransactionType.INCOME -> when {
            committedAutoPay > 0.0 -> "Recurring inflow: ${fmt(committedAutoPay)}" +
                if (category.actualAmount > 0.0) " • Received: ${fmt(category.actualAmount)}" else ""
            category.category.equals("Salary & Professional Inflow", ignoreCase = true) &&
                expectedMonthlyIncome > 0.0 &&
                category.plannedAmount > 0.0 ->
                "Profile baseline: ${fmt(expectedMonthlyIncome)}" +
                    if (category.actualAmount > 0.0) " • Received: ${fmt(category.actualAmount)}" else ""
            category.plannedAmount > 0.0 -> "Actual received: ${fmt(category.actualAmount)}"
            isLegacy -> "Legacy category (retiring next month)"
            else -> "Tap to set income target"
        }
        TransactionType.ASSET -> when {
            committedAutoPay > 0.0 -> "Recurring SIP: ${fmt(committedAutoPay)}" +
                if (category.actualAmount > 0.0) " • Invested: ${fmt(category.actualAmount)}" else ""
            category.plannedAmount > 0.0 -> "Actual invested: ${fmt(category.actualAmount)}"
            isLegacy -> "Legacy category (retiring next month)"
            else -> "Tap to set asset target"
        }
        TransactionType.CORPORATE -> when {
            committedAutoPay > 0.0 -> "Committed: ${fmt(committedAutoPay)}"
            category.category.equals("Reimbursements & Claims", ignoreCase = true) &&
                priorClosingPendingReimbursement > 0.0 &&
                category.plannedAmount > 0.0 ->
                "Carried from prior cycle: ${fmt(priorClosingPendingReimbursement)}"
            category.plannedAmount > 0.0 -> "Actual: ${fmt(category.actualAmount)}"
            isLegacy -> "Legacy category (retiring next month)"
            else -> "Tap to set corporate float ceiling"
        }
        TransactionType.TRANSFER -> "Vault sweep transfer"
    }

    val progressFraction = if (category.plannedAmount > 0.0) {
        (category.actualAmount / category.plannedAmount).toFloat().coerceIn(0f, 1f)
    } else 0f

    val isOverBudget = category.plannedAmount > 0.0 &&
            category.actualAmount > category.plannedAmount &&
            (category.type == TransactionType.EXPENSE ||
             (category.type == TransactionType.CORPORATE && !category.category.equals("Reimbursements & Claims", ignoreCase = true)))

    val isGoalAchieved = (category.type == TransactionType.INCOME ||
             category.type == TransactionType.ASSET ||
             (category.type == TransactionType.CORPORATE && category.category.equals("Reimbursements & Claims", ignoreCase = true))) &&
            category.plannedAmount > 0.0 && category.actualAmount >= category.plannedAmount

    val haptic = LocalHapticFeedback.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .tactilePressScale(pressedScale = 0.985f)
            .shadow(if (AppThemeState.isPitchBlack) 0.dp else 1.dp, AppShapes.card)
            .clip(AppShapes.card)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        shape = AppShapes.card,
        color = CardWhite,
        border = BorderStroke(
            0.8.dp,
            when {
                isOverBudget -> Error500.copy(alpha = 0.5f)
                isLegacy -> Warning500.copy(alpha = 0.7f)
                isGoalAchieved -> barColor.copy(alpha = 0.45f)
                else -> BorderLight
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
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
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (isLegacy) Warning100 else typeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = category.category.take(1).uppercase(),
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            color = if (isLegacy) Warning700 else typeColor
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = category.category,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = TextDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )

                            if (isLegacy) {
                                Spacer(modifier = Modifier.width(5.dp))
                                Surface(
                                    shape = AppShapes.pill,
                                    color = Warning100,
                                    border = BorderStroke(0.6.dp, Warning500)
                                ) {
                                    Text(
                                        text = "Legacy",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Warning700,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            } else if (isNew) {
                                Spacer(modifier = Modifier.width(5.dp))
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(Success500)
                                )
                            }

                            if (isLocked) {
                                Spacer(modifier = Modifier.width(5.dp))
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = "Locked",
                                    tint = TextMuted.copy(alpha = 0.65f),
                                    modifier = Modifier.size(12.dp)
                                )
                            }

                            if (isOverBudget) {
                                Spacer(modifier = Modifier.width(5.dp))
                                Surface(
                                    shape = AppShapes.pill,
                                    color = Error100
                                ) {
                                    Text(
                                        text = "Over",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Error700,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                    )
                                }
                            } else if (isGoalAchieved) {
                                Spacer(modifier = Modifier.width(5.dp))
                                Surface(
                                    shape = AppShapes.pill,
                                    color = typeBg
                                ) {
                                    Text(
                                        text = if (category.type == TransactionType.ASSET) "Funded" else "Achieved",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = typeColor,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        Text(
                            text = subtitleText,
                            fontSize = 11.sp,
                            color = if (isOverBudget) Error700 else if (committedAutoPay > 0.0) PrimaryAccent else TextMuted,
                            fontWeight = if (committedAutoPay > 0.0 || isOverBudget) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = if (isDiscreet) "••••" else "${currencySymbol}${String.format(Locale.US, "%,.0f", category.plannedAmount)}",
                        fontWeight = FontWeight.Black,
                        fontSize = 14.5.sp,
                        color = if (category.plannedAmount > 0) TextDark else TextMuted,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )

                    if (category.type == TransactionType.EXPENSE) {
                        Spacer(modifier = Modifier.height(1.5.dp))
                        Text(
                            text = if (isDiscreet) {
                                "avg ••••"
                            } else if (category.averageMonthlySpend > 0.0) {
                                "avg ${currencySymbol}${String.format(Locale.US, "%,.0f", category.averageMonthlySpend)}"
                            } else {
                                "avg ${currencySymbol}0"
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextMuted,
                            maxLines = 1,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }

            if (category.plannedAmount > 0.0) {
                val animatedCardProgress by animateFloatAsState(
                    targetValue = progressFraction,
                    animationSpec = tween(480, easing = AppMotion.EmphasizedDecelerate),
                    label = "plannerCardProgress"
                )
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { animatedCardProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(1.5.dp)),
                    color = if (isOverBudget) Error500 else barColor,
                    trackColor = Neutral200
                )
            }
        }
    }
}

private fun resolveSegmentBudgetCategories(
    masterCategories: List<CategoryEntity>,
    performanceList: List<CategoryPerformance>,
    category3MonthAverages: Map<String, Double>,
    segment: TransactionType
): List<CategoryPerformance> {
    val masterList = masterCategories.filter { it.type == segment }
    val performanceMap = performanceList
        .filter { it.type == segment }
        .associateBy { it.category.trim().lowercase(Locale.ROOT) }

    val priorityList = when (segment) {
        TransactionType.EXPENSE -> EXPENSE_PRIORITY
        TransactionType.INCOME -> INCOME_PRIORITY
        TransactionType.ASSET -> ASSET_PRIORITY
        TransactionType.CORPORATE -> CORPORATE_PRIORITY
        TransactionType.TRANSFER -> emptyList()
    }

    val masterNames = masterList.map { it.name.trim().lowercase(Locale.ROOT) }.toSet()
    val allResolved = masterList.map { masterCat ->
        performanceMap[masterCat.name.trim().lowercase(Locale.ROOT)] ?: CategoryPerformance(
            category = masterCat.name,
            type = segment,
            plannedAmount = 0.0,
            actualAmount = 0.0,
            averageMonthlySpend = if (segment == TransactionType.EXPENSE) {
                category3MonthAverages.entries
                    .firstOrNull { it.key.equals(masterCat.name, ignoreCase = true) }?.value ?: 0.0
            } else 0.0
        )
    } + performanceList.filter {
        it.type == segment && it.category.trim().lowercase(Locale.ROOT) !in masterNames
    }

    return allResolved.sortedWith(
        compareBy<CategoryPerformance> { cat ->
            val idx = priorityList.indexOf(cat.category)
            if (idx != -1) idx else 999
        }.thenBy { it.category }
    )
}
