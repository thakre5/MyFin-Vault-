package com.example.myfin.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myfin.data.*
import com.example.myfin.domain.CashflowDigitalTwinEngine
import com.example.myfin.domain.CashflowTwinProjection
import com.example.myfin.domain.DomainMathAndDates
import com.example.myfin.domain.MonthRolloverEngine
import com.example.myfin.domain.PayCycleMode
import com.example.myfin.domain.SmartContextPreset
import com.example.myfin.widget.WidgetSnapshotStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private val MONTH_NAMES = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

data class UnlinkedLedgerAssetUiModel(
    val key: String,
    val displayName: String,
    val subcategory: String,
    val category: String,
    val inferredAssetClass: String,
    val totalInvested: Double,
    val transactionCount: Int,
    val lastInvestedDate: Long
)

data class SubcategoryPerformance(
    val name: String,
    val amount: Double
)

data class CategoryPerformance(
    val category: String,
    val type: TransactionType,
    val plannedAmount: Double,
    val actualAmount: Double,
    val activeSubcategories: List<SubcategoryPerformance> = emptyList(),
    val isReimbursableFloat: Boolean = false,
    val averageMonthlySpend: Double = 0.0
) {
    val variance: Double get() = plannedAmount - actualAmount
    val isOverBudget: Boolean get() = !isReimbursableFloat && type == TransactionType.EXPENSE && actualAmount > plannedAmount && plannedAmount > 0

    val name: String get() = category
    val categoryName: String get() = category
}

data class CommitmentsShortfallStatus(
    val isShortfall: Boolean = false,
    val shortfallAmount: Double = 0.0,
    val unpaidBillsTotal: Double = 0.0,
    val commitmentsBalance: Double = 0.0,
    val requiredBuffer: Double = 0.0,
    val earliestDueDay: Int? = null,
    val affectedAccountName: String = "Commitments",
    val affectedAccountsCount: Int = 0
)

data class PaydayAllocationPlan(
    val salaryAmount: Double = 0.0,
    val toOperating: Double = 0.0,
    val toCommitments: Double = 0.0,
    val toFortressBase: Double = 0.0,
    val toFortressSurplus: Double = 0.0,
    val totalToFortress: Double = 0.0,
    val commitmentsShortfallCovered: Double = 0.0,
    val remainingCommitmentsShortfall: Double = 0.0,
    val isShortfallFullyFunded: Boolean = true,
    val isOperatingFullyFunded: Boolean = true,
    val pendingBillsCount: Int = 0
)

data class MonthEndSweepPlan(
    val availableOperatingCash: Double = 0.0,
    val runwayBuffer: Double = 0.0,
    val runwayDays: Int = 0,
    val targetNextPayday: Int = 0,
    val sweepAmount: Double = 0.0
)

data class ReimbursementStatus(
    val totalWorkExpenses: Double = 0.0,
    val totalClaimsReceived: Double = 0.0,
    val pendingReimbursement: Double = 0.0,
    val isSettled: Boolean = true,
    val cumulativeWorkExpenses: Double = 0.0,
    val cumulativeClaimsReceived: Double = 0.0,
    val excessAdvanceHeld: Double = 0.0
)

data class AssetWealthMetrics(
    val grossWealth: Double = 0.0,
    val totalInvestments: Double = 0.0,
    val liquidReserves: Double = 0.0,
    val activeReceivables: Double = 0.0,
    val npaWrittenOff: Double = 0.0,
    val totalDebtOwed: Double = 0.0,
    val realizableNetWorth: Double = 0.0
)

data class MultiYearAssetMetric(
    val year: Int,
    val totalAssets: Double = 0.0,
    val growthPercent: Double = 0.0
)

data class YearlyMonthData(
    val monthIndex: Int,
    val monthName: String,
    val income: Double = 0.0,
    val expenses: Double = 0.0,
    val assets: Double = 0.0,
    val personalIncome: Double = 0.0,
    val lifestyleExpenses: Double = 0.0,
    val workExpenses: Double = 0.0,
    val corporateReimbursements: Double = 0.0,
    val netSavings: Double = 0.0,
    val fixedExpenses: Double = 0.0,
    val variableExpenses: Double = 0.0,
    val isFuture: Boolean = false,
    val transactions: List<TransactionEntity> = emptyList()
)

data class DashboardMetrics(
    val plannedIncome: Double = 0.0,
    val actualIncome: Double = 0.0,
    val plannedExpenses: Double = 0.0,
    val actualExpenses: Double = 0.0,
    val plannedAssets: Double = 0.0,
    val actualAssets: Double = 0.0,
    val fixedCommitmentsTotal: Double = 0.0,
    val safeToSpend: Double = 0.0,
    val theoreticalSafeToSpend: Double = 0.0,
    val liquidOperatingCash: Double = 0.0,
    val grossLiquidAboveMab: Double = 0.0,
    val pendingAutoPayTotal: Double = 0.0,
    val runwayReserved: Double = 0.0,
    val safeToSpendPercentage: Int = 100,
    val netSavedBeforeInvest: Double = 0.0,
    val netSavedAfterInvest: Double = 0.0,
    val startLiquidBalance: Double = 0.0,
    val endLiquidBalance: Double = 0.0,
    val totalVaultBalance: Double = 0.0,
    val isOverBudget: Boolean = false,
    val dailyExpensePoints: List<Float> = emptyList(),
    val workExpenses: Double = 0.0,
    val corporateReimbursements: Double = 0.0,
    val pendingReimbursement: Double = 0.0,
    val priorClosingPendingReimbursement: Double = 0.0,
    val totalPocketOutflowInclWork: Double = 0.0,
    val netPocketCashSpent: Double = 0.0,
    val survivalCashRequired: Double = 0.0,
    val survivalCashAvailable: Double = 0.0,
    val survivalGap: Double = 0.0,
    val monthDebtPaid: Double = 0.0,
    val totalDebtOwed: Double = 0.0,
    val monthLoansGiven: Double = 0.0,
    val monthLoanPaybacks: Double = 0.0,
    val activeFriendLoansReceivable: Double = 0.0,
    val lifestyleExpenses: Double = 0.0,
    val personalIncome: Double = 0.0,
    val daysUntilPayday: Int = 0,
    val nextPaydayDay: Int = 1,
    val isSalaryDelayed: Boolean = false
)

data class MonthHandoverStatus(
    val prevMonth: Int = 0,
    val prevYear: Int = 0,
    val prevMonthLabel: String = "",
    val currentMonthLabel: String = "",
    val prevUnpaidBillsCount: Int = 0,
    val prevUnpaidBillsTotal: Double = 0.0,
    val unbudgetedHighBurnCategory: String? = null,
    val unbudgetedHighBurnAvg: Double = 0.0,
    val daysUntilBudgetLock: Int = 0,
    val isCycleHandoverVisible: Boolean = false
)

data class MonthlyUiState(
    val selectedMonth: Int = Calendar.getInstance().get(Calendar.MONTH) + 1,
    val selectedYear: Int = Calendar.getInstance().get(Calendar.YEAR),
    val metrics: DashboardMetrics = DashboardMetrics(),
    val accounts: List<AccountBalanceResult> = emptyList(),
    val activeAccounts: List<AccountBalanceResult> = emptyList(),
    val archivedAccounts: List<AccountBalanceResult> = emptyList(),
    val fixedBills: List<FixedBillEntity> = emptyList(),
    val categories: List<CategoryPerformance> = emptyList(),
    val masterCategories: List<CategoryEntity> = emptyList(),
    val masterSubcategories: List<SubcategoryEntity> = emptyList(),
    val groupedTransactions: Map<String, List<TransactionEntity>> = emptyMap(),
    val unfilteredTransactions: List<TransactionEntity> = emptyList(),
    val budgetPlans: List<BudgetPlanEntity> = emptyList(),
    val commitmentsShortfall: CommitmentsShortfallStatus = CommitmentsShortfallStatus(),
    val paydaySuggestion: PaydayAllocationPlan? = null,
    val monthEndSweepSuggestion: MonthEndSweepPlan? = null,
    val reimbursementStatus: ReimbursementStatus = ReimbursementStatus(),
    val frequentCategories: List<CategoryEntity> = emptyList(),
    val frequentSubcategories: List<SubcategoryEntity> = emptyList(),
    val frequentAccounts: List<String> = emptyList(),
    val isRolloverBannerVisible: Boolean = false,
    val rolloverBannerMessage: String = "",
    val handoverStatus: MonthHandoverStatus = MonthHandoverStatus(),
    val isTaxonomyGracePeriodActive: Boolean = false,
    val isTaxonomyBannerVisible: Boolean = false,
    val fortressTarget: Double = 0.0,
    val fortressFdBalance: Double = 0.0,
    val fortressProgressPercentage: Int = 0,
    val category3MonthAverages: Map<String, Double> = emptyMap(),
    val debtHoldings: List<DebtHoldingUiModel> = emptyList(),
    val friendLoans: List<FriendLoanPersonUiModel> = emptyList()
) {
    val subcategories: List<SubcategoryEntity> get() = frequentSubcategories.ifEmpty { masterSubcategories }
}

data class YearlyUiState(
    val selectedYear: Int = Calendar.getInstance().get(Calendar.YEAR),
    val monthlyRollups: List<MonthlySummary> = emptyList(),
    val categoryRollups: List<YearlyCategoryRollup> = emptyList(),
    val totalYearlyIncome: Double = 0.0,
    val totalYearlyExpense: Double = 0.0,
    val totalYearlyAssets: Double = 0.0,
    val annualGenuineAssets: Double = 0.0,
    val annualNetSurplus: Double = 0.0,
    val yearlyMonths: List<YearlyMonthData> = emptyList(),
    val multiYearAssets: List<MultiYearAssetMetric> = emptyList(),
    val assetWealthMetrics: AssetWealthMetrics = AssetWealthMetrics(),
    val reimbursementStatus: ReimbursementStatus = ReimbursementStatus(),
    val annualLifestyleExpenses: Double = 0.0,
    val annualPersonalIncome: Double = 0.0,
    val allYearTransactions: List<TransactionEntity> = emptyList(),
    val yearlyCategoryPlans: List<BudgetPlanEntity> = emptyList()
)

data class FilterCriteria(
    val query: String = "",
    val types: Set<TransactionType> = emptySet(),
    val account: String = "ALL",
    val category: String = "ALL",
    val minAmount: Double? = null,
    val maxAmount: Double? = null,
    val startDate: Long? = null,
    val endDate: Long? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class BudgetViewModel(
    private val dao: BudgetDao,
    val securityManager: SecurityManager
) : ViewModel() {

    private val cal = Calendar.getInstance()
    private var lastObservedSystemYear = cal.get(Calendar.YEAR)
    private var lastObservedSystemMonth = cal.get(Calendar.MONTH) + 1
    private var lastObservedSystemDay = cal.get(Calendar.DAY_OF_MONTH)
    private val activeCalendarCycle = MutableStateFlow(
        Triple(lastObservedSystemYear, lastObservedSystemMonth, lastObservedSystemDay)
    )

    private val rolloverEngine = MonthRolloverEngine(dao, securityManager)
    private val profileMutex = Mutex()
    private val billMatchMutex = Mutex()

    val currentYear = MutableStateFlow(lastObservedSystemYear)
    val currentMonth = MutableStateFlow(lastObservedSystemMonth)
    val filterCriteria = MutableStateFlow(FilterCriteria())
    val isAppUnlocked = MutableStateFlow(false)

    val showRolloverBanner = MutableStateFlow(false)
    val rolloverBannerMessage = MutableStateFlow("")
    private val handoverBannerDismissVersion = MutableStateFlow(0)

    private val _isDiscreetMode = MutableStateFlow(securityManager.isDiscreetModeEnabled())
    val isDiscreetMode: StateFlow<Boolean> = _isDiscreetMode.asStateFlow()

    private val _isProfileLoaded = MutableStateFlow(false)
    val isProfileLoaded: StateFlow<Boolean> = _isProfileLoaded.asStateFlow()

    private val _isPitchBlackTheme = MutableStateFlow(securityManager.isPitchBlackThemeEnabled())
    val isPitchBlackTheme: StateFlow<Boolean> = _isPitchBlackTheme.asStateFlow()

    private val _selectedLightTheme = MutableStateFlow(
        com.example.myfin.ui.theme.AppLightTheme.fromId(securityManager.getLightThemeId())
    )
    val selectedLightTheme: StateFlow<com.example.myfin.ui.theme.AppLightTheme> = _selectedLightTheme.asStateFlow()

    private val _requestedMonthlyTab = MutableStateFlow<Int?>(null)
    val requestedMonthlyTab: StateFlow<Int?> = _requestedMonthlyTab.asStateFlow()

    private val _requestedWealthTab = MutableStateFlow<Int?>(null)
    val requestedWealthTab: StateFlow<Int?> = _requestedWealthTab.asStateFlow()

    private val _requestedQuickLog = MutableStateFlow(false)
    val requestedQuickLog: StateFlow<Boolean> = _requestedQuickLog.asStateFlow()

    fun requestQuickLog() {
        _requestedQuickLog.value = true
    }

    fun clearRequestedQuickLog() {
        _requestedQuickLog.value = false
    }

    val allTransactionsFlow: StateFlow<List<TransactionEntity>> = dao.getAllTransactionsFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentCalendarMonthFixedBills: StateFlow<List<FixedBillEntity>> =
        activeCalendarCycle
            .map { (sysY, sysM, _) -> sysY to sysM }
            .distinctUntilChanged()
            .flatMapLatest { (sysY, sysM) ->
                dao.getFixedBillsForMonth(sysM, sysY)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun onAppForegrounded() {
        val nowCal = Calendar.getInstance()
        val sysYear = nowCal.get(Calendar.YEAR)
        val sysMonth = nowCal.get(Calendar.MONTH) + 1
        val sysDay = nowCal.get(Calendar.DAY_OF_MONTH)
        val monthOrYearChanged = sysYear != lastObservedSystemYear || sysMonth != lastObservedSystemMonth
        val dayChanged = sysDay != lastObservedSystemDay || monthOrYearChanged

        if (dayChanged) {
            val wasViewingOldCurrentMonth =
                currentYear.value == lastObservedSystemYear && currentMonth.value == lastObservedSystemMonth
            lastObservedSystemYear = sysYear
            lastObservedSystemMonth = sysMonth
            lastObservedSystemDay = sysDay
            activeCalendarCycle.value = Triple(sysYear, sysMonth, sysDay)
            if (monthOrYearChanged && wasViewingOldCurrentMonth) {
                currentYear.value = sysYear
                currentMonth.value = sysMonth
            }
            handoverBannerDismissVersion.value += 1
        }
        viewModelScope.launch(Dispatchers.IO) {
            syncMonthRollover(currentMonth.value, currentYear.value)
            checkAndExecuteMonthEndAutoRolloverSync()
        }
    }

    private fun setDiscreetMode(enabled: Boolean) {
        _isDiscreetMode.value = enabled
        securityManager.setDiscreetModeEnabled(enabled)
    }

    fun toggleDiscreetMode() {
        setDiscreetMode(!_isDiscreetMode.value)
    }

    fun setPitchBlackTheme(enabled: Boolean) {
        _isPitchBlackTheme.value = enabled
        com.example.myfin.ui.theme.AppThemeState.isPitchBlack = enabled
        securityManager.setPitchBlackThemeEnabled(enabled)
    }

    fun setLightTheme(theme: com.example.myfin.ui.theme.AppLightTheme, disablePitchBlack: Boolean = false) {
        _selectedLightTheme.value = theme
        com.example.myfin.ui.theme.AppThemeState.lightTheme = theme
        securityManager.setLightThemeId(theme.id)
        if (disablePitchBlack && _isPitchBlackTheme.value) {
            setPitchBlackTheme(false)
        }
    }

    fun requestMonthlyTab(tabIndex: Int) {
        _requestedMonthlyTab.value = tabIndex
    }

    fun clearRequestedMonthlyTab() {
        _requestedMonthlyTab.value = null
    }

    fun requestWealthTab(tabIndex: Int) {
        _requestedWealthTab.value = tabIndex
    }

    fun clearRequestedWealthTab() {
        _requestedWealthTab.value = null
    }

    val protectedCategories = setOf(
        "Utilities & Living Bills",
        "Everyday Living",
        "Leisure, Trips & Media",
        "Health & Medical",
        "Family & Home Support",
        "Debt & Financial Obligations",
        "Work & Professional",
        "Reimbursements & Claims",
        "Investments & Wealth",
        "Liquid Reserves & Receivables",
        "Salary & Professional Inflow",
        "Passive & Capital Drawdowns",
        "Refunds & Recoveries",
        "General"
    )

    private val isCorporateOutlayTx: (TransactionEntity) -> Boolean = TransactionClassifier::isCorporateOutlay
    private val isCorporateReimbursementTx: (TransactionEntity) -> Boolean = TransactionClassifier::isCorporateReimbursement
    private val isLoanRepaymentTx: (TransactionEntity) -> Boolean = TransactionClassifier::isLoanRepayment
    private val isTaxOrPurchaseRefundTx: (TransactionEntity) -> Boolean = TransactionClassifier::isTaxOrPurchaseRefund
    private val isCapitalDrawdownTx: (TransactionEntity) -> Boolean = TransactionClassifier::isCapitalDrawdown
    private val isLoanGivenTx: (TransactionEntity) -> Boolean = TransactionClassifier::isLoanGiven
    private val isNpaWriteOffTx: (TransactionEntity) -> Boolean = TransactionClassifier::isNpaWriteOff
    private val isGenuineSavingsOrAssetTx: (TransactionEntity) -> Boolean = TransactionClassifier::isGenuineSavingsOrAsset

    private fun resolveAssetGroupName(tx: TransactionEntity): String = TransactionClassifier.resolveAssetGroupName(tx)

    private fun inferAssetClass(subcategory: String, name: String): String = TransactionClassifier.inferAssetClass(subcategory, name)

    private suspend inline fun updateUserProfileLocked(crossinline transform: (UserProfile) -> UserProfile): UserProfile {
        return profileMutex.withLock {
            val current = dao.getUserProfileDirect() ?: userProfile.value
            val updated = transform(current).copy(id = 1)
            dao.saveUserProfile(updated)
            updated
        }
    }

    val userProfile = dao.getUserProfile()
        .onEach { _isProfileLoaded.value = true }
        .map { it ?: UserProfile(id = 1) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserProfile(id = 1))

    init {
        com.example.myfin.ui.theme.AppThemeState.isPitchBlack = _isPitchBlackTheme.value
        com.example.myfin.ui.theme.AppThemeState.lightTheme = _selectedLightTheme.value
        viewModelScope.launch(Dispatchers.IO) {
            seedFullExcelTaxonomyIfEmpty()
            seedDefaultAccountsIfEmpty()
            syncMonthRollover(currentMonth.value, currentYear.value)
            checkAndExecuteMonthEndAutoRolloverSync()
        }
    }

    val debtHoldings: StateFlow<List<DebtHoldingUiModel>> = combine(
        dao.getAllDebts(),
        allTransactionsFlow
    ) { debts, allTxs ->
        DomainMathAndDates.aggregateDebtHoldings(debts, allTxs)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val friendLoansState: StateFlow<Pair<Double, List<FriendLoanPersonUiModel>>> = combine(
        allTransactionsFlow,
        userProfile
    ) { allTxs, profile ->
        DomainMathAndDates.aggregateFriendLoans(allTxs, profile.initialFriendLoansReceivable)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0 to emptyList())

    val corporateClaims: StateFlow<List<CorporateClaimEntity>> = dao.getAllCorporateClaims()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cashflowTwinProjection: StateFlow<CashflowTwinProjection> = combine(
        dao.getAccountBalances(),
        dao.getAllFixedBillsFlow(),
        userProfile,
        allTransactionsFlow,
        activeCalendarCycle
    ) { accounts, allBills, profile, allTxs, calCycle ->
        val todayDate = LocalDate.of(calCycle.first, calCycle.second, calCycle.third)
        val ninetyDaysAgoMs = todayDate.minusDays(90).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val trailingBurnTotal = allTxs.filter {
            it.date >= ninetyDaysAgoMs && TransactionClassifier.isPersonalExpense(it)
        }.sumOf { it.amount }
        val dailyBurn = (trailingBurnTotal / 90.0).coerceAtLeast(0.0)
        CashflowDigitalTwinEngine.simulate90DayLiquidity(
            accounts = accounts,
            allFixedBills = allBills,
            profile = profile,
            allTxs = allTxs,
            dailyVariableBurn = dailyBurn,
            today = todayDate
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CashflowTwinProjection())

    val smartContextPresets: StateFlow<List<SmartContextPreset>> = combine(
        allTransactionsFlow,
        dao.getAccountBalances(),
        activeCalendarCycle
    ) { allTxs, accounts, _ ->
        val activeNames = accounts.filter { !it.isArchived }.map { it.accountName }.toSet()
        CashflowDigitalTwinEngine.computeContextSmartPresetsPerType(
            allTxs = allTxs,
            activeAccountNames = activeNames
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val baseMonthlyUiState: Flow<MonthlyUiState> = combine(
        currentMonth, currentYear, userProfile, activeCalendarCycle
    ) { month, year, profile, calCycle ->
        Tuple4(month, year, profile, calCycle)
    }.flatMapLatest { (month, year, profile, _) ->
        val targetMonthKey = year * 12 + month
        val prevMonth = if (month == 1) 12 else month - 1
        val prevYear = if (month == 1) year - 1 else year

        val coreDataFlow = combine(
            dao.getTransactionsForMonth(month, year),
            dao.getFixedBillsForMonth(month, year),
            dao.getAccountBalances(),
            allTransactionsFlow
        ) { transactions, fixedBills, accounts, allTimeTxs ->
            Tuple4(transactions, fixedBills, accounts, allTimeTxs)
        }

        val metadataFlow = combine(
            dao.getBudgetPlansForMonth(month, year),
            dao.getAllCategories(),
            dao.getAllSubcategories(),
            dao.getTrailing3MonthCategoryTotals(targetMonthKey)
        ) { plans, masterCats, masterSubcats, trailingRollups ->
            Tuple4(plans, masterCats, masterSubcats, trailingRollups)
        }

        val bannerFlow = combine(
            showRolloverBanner,
            rolloverBannerMessage,
            dao.getFixedBillsForMonth(prevMonth, prevYear),
            handoverBannerDismissVersion
        ) { show, msg, prevBills, _ ->
            Tuple4(show, msg, prevBills, Unit)
        }

        val wealthAndDebtFlow = combine(debtHoldings, friendLoansState) { debts, friendState ->
            debts to friendState
        }

        combine(coreDataFlow, metadataFlow, bannerFlow, wealthAndDebtFlow) { coreData, metaData, bannerInfo, wealthDebt ->
            val (transactions, fixedBills, allAccounts, allTimeTxs) = coreData
            val (plans, masterCats, masterSubcats, trailingRollups) = metaData
            val (isBannerVisible, bannerMsg, prevMonthBills, _) = bannerInfo
            val (allDebtsList, friendLoanPair) = wealthDebt

            val earliestKey = allTimeTxs
                .filter { it.type != TransactionType.TRANSFER }
                .minOfOrNull { it.year * 12 + it.month } ?: targetMonthKey
            val completedMonths = (targetMonthKey - earliestKey).coerceIn(1, 3)

            val averagesMap = trailingRollups
                .filter { it.type == TransactionType.EXPENSE && !it.category.equals("Work & Professional", ignoreCase = true) }
                .associate { it.category to (it.totalAmount / completedMonths.toDouble()) }

            val todayCal = Calendar.getInstance()
            val sysMonth = todayCal.get(Calendar.MONTH) + 1
            val sysYear = todayCal.get(Calendar.YEAR)

            val isGracePeriodActive = (profile.taxonomyGraceYear == sysYear && profile.taxonomyGraceMonth == sysMonth)
            val isTaxonomyBannerVisible = isGracePeriodActive && !profile.isTaxonomyBannerDismissed

            val activeTaxonomyCats = if (isGracePeriodActive) {
                masterCats
            } else {
                masterCats.filter { !it.isLegacy }
            }

            val activeTaxonomySubcats = if (isGracePeriodActive) {
                masterSubcats
            } else {
                masterSubcats.filter { !it.isLegacy }
            }

            val ninetyDaysAgo = System.currentTimeMillis() - 90L * 24 * 60 * 60 * 1000L

            val categoryScores = mutableMapOf<String, Int>()
            val subcategoryScores = mutableMapOf<String, Int>()
            val accountScores = mutableMapOf<String, Int>()

            allTimeTxs.forEach { tx ->
                val weight = if (tx.date >= ninetyDaysAgo) 3 else 1
                categoryScores[tx.category] = (categoryScores[tx.category] ?: 0) + weight

                val subKey = "${tx.category.trim().lowercase()}:::${tx.subcategory.trim().lowercase()}"
                subcategoryScores[subKey] = (subcategoryScores[subKey] ?: 0) + weight

                accountScores[tx.accountName] = (accountScores[tx.accountName] ?: 0) + weight
                if (!tx.toAccountName.isNullOrBlank()) {
                    accountScores[tx.toAccountName] = (accountScores[tx.toAccountName] ?: 0) + weight
                }
            }

            val sortedMasterCats = activeTaxonomyCats.sortedWith(
                compareByDescending<CategoryEntity> { categoryScores[it.name] ?: 0 }
                    .thenBy { it.name }
            )

            val sortedMasterSubcats = activeTaxonomySubcats.sortedWith(
                compareByDescending<SubcategoryEntity> {
                    subcategoryScores["${it.parentCategory.trim().lowercase()}:::${it.name.trim().lowercase()}"] ?: 0
                }.thenBy { it.name }
            )

            val activeAccounts = allAccounts.filter { !it.isArchived }.sortedBy { it.sortOrder }
            val archivedAccounts = allAccounts.filter { it.isArchived }.sortedBy { it.sortOrder }

            val frequentAccounts = activeAccounts.sortedWith(
                compareByDescending<AccountBalanceResult> { accountScores[it.accountName] ?: 0 }
                    .thenBy { it.sortOrder }
            ).map { it.accountName }

            val regularTxs = transactions.filter { it.type != TransactionType.TRANSFER }

            val actualIncome = regularTxs.filter { it.type == TransactionType.INCOME && !isCorporateReimbursementTx(it) }.sumOf { it.amount }
            val actualExpenses = regularTxs.filter { it.type == TransactionType.EXPENSE && !isCorporateOutlayTx(it) }.sumOf { it.amount }
            val actualSavingsAndInvestments = regularTxs.filter(isGenuineSavingsOrAssetTx).sumOf { it.amount }
            // Genuine SIP/investment asset flows (friend loans are tracked in friendLoansState, NPA in npaWrittenOff)
            val actualAssets = actualSavingsAndInvestments

            val workExpenses = regularTxs.filter(isCorporateOutlayTx).sumOf { it.amount }
            val corporateReimbursements = regularTxs.filter(isCorporateReimbursementTx).sumOf { it.amount }

            val allTimeWorkExpenses = allTimeTxs.filter(isCorporateOutlayTx).sumOf { it.amount }
            val allTimeClaimsReceived = allTimeTxs.filter(isCorporateReimbursementTx).sumOf { it.amount }

            val effectiveAllTimeWorkExpenses = allTimeWorkExpenses + profile.initialReimbursementClaim
            val effectiveAllTimeClaimsReceived = allTimeClaimsReceived + profile.initialCompanyAdvance

            val cumulativePending = (effectiveAllTimeWorkExpenses - effectiveAllTimeClaimsReceived).coerceAtLeast(0.0)
            val excessAdvanceHeld = (effectiveAllTimeClaimsReceived - effectiveAllTimeWorkExpenses).coerceAtLeast(0.0)

            val priorMonthTxs = allTimeTxs.filter { (it.year < year) || (it.year == year && it.month < month) }
            val priorClosingWork = priorMonthTxs.filter(isCorporateOutlayTx).sumOf { it.amount } + profile.initialReimbursementClaim
            val priorClosingClaims = priorMonthTxs.filter(isCorporateReimbursementTx).sumOf { it.amount } + profile.initialCompanyAdvance
            val priorClosingPendingReimbursement = (priorClosingWork - priorClosingClaims).coerceAtLeast(0.0)

            val monthReimbursementStatus = ReimbursementStatus(
                totalWorkExpenses = workExpenses,
                totalClaimsReceived = corporateReimbursements,
                pendingReimbursement = cumulativePending,
                isSettled = cumulativePending <= 0.0 && excessAdvanceHeld <= 0.0,
                cumulativeWorkExpenses = effectiveAllTimeWorkExpenses,
                cumulativeClaimsReceived = effectiveAllTimeClaimsReceived,
                excessAdvanceHeld = excessAdvanceHeld
            )

            val nonPersonalInflow = regularTxs.filter {
                !isCorporateReimbursementTx(it) &&
                (isLoanRepaymentTx(it) || isTaxOrPurchaseRefundTx(it) || isCapitalDrawdownTx(it))
            }.sumOf { it.amount }

            val lifestyleExpenses = actualExpenses
            val personalIncome = (actualIncome - nonPersonalInflow).coerceAtLeast(0.0)

            val allCategoryNames = (sortedMasterCats.map { it.name to it.type } +
                    plans.map { it.category to it.type } +
                    fixedBills.map { it.category to it.type } +
                    regularTxs.map { it.category to it.type }).distinctBy { "${it.first.trim().lowercase()}:::${it.second.name}" }

            val matrixList = allCategoryNames.mapNotNull { (catName, catType) ->
                if (catType == TransactionType.TRANSFER) return@mapNotNull null

                val isCorporateCat = catType == TransactionType.CORPORATE ||
                        (catType == TransactionType.EXPENSE && catName.equals("Work & Professional", ignoreCase = true)) ||
                        (catType == TransactionType.INCOME && catName.equals("Reimbursements & Corporate Inflow", ignoreCase = true))

                val catTxs = regularTxs.filter { tx ->
                    tx.category.equals(catName, ignoreCase = true) && tx.type == catType
                }

                val actualTotal = catTxs.sumOf { it.amount }

                val manualPlan = plans.find { it.category.equals(catName, ignoreCase = true) && it.type == catType }?.plannedAmount ?: 0.0
                val fixedForCat = fixedBills.filter { it.category.equals(catName, ignoreCase = true) && it.type == catType }.sumOf { it.amount }
                val effectivePlanned = when {
                    manualPlan > 0.0 || fixedForCat > 0.0 -> max(manualPlan, fixedForCat)
                    catType == TransactionType.CORPORATE &&
                        catName.equals("Reimbursements & Claims", ignoreCase = true) &&
                        priorClosingPendingReimbursement > 0.0 -> priorClosingPendingReimbursement
                    catType == TransactionType.INCOME &&
                        catName.equals("Salary & Professional Inflow", ignoreCase = true) &&
                        profile.baseMonthlyIncome > 0.0 -> profile.baseMonthlyIncome
                    else -> 0.0
                }

                if (actualTotal == 0.0 && effectivePlanned == 0.0) return@mapNotNull null

                val activeSubs = catTxs.groupBy { it.subcategory }
                    .map { (subName, txs) -> SubcategoryPerformance(subName, txs.sumOf { it.amount }) }
                    .filter { it.amount != 0.0 }

                val catAvg = if (catType == TransactionType.EXPENSE && !isCorporateCat) {
                    averagesMap.entries.firstOrNull { it.key.equals(catName, ignoreCase = true) }?.value ?: 0.0
                } else 0.0

                CategoryPerformance(
                    category = catName,
                    type = catType,
                    plannedAmount = effectivePlanned,
                    actualAmount = actualTotal,
                    activeSubcategories = activeSubs,
                    isReimbursableFloat = isCorporateCat,
                    averageMonthlySpend = catAvg
                )
            }

            val plannedIncome = matrixList.filter { it.type == TransactionType.INCOME && !it.isReimbursableFloat }.sumOf { it.plannedAmount }
            val plannedExpenses = matrixList.filter { it.type == TransactionType.EXPENSE && !it.isReimbursableFloat }.sumOf { it.plannedAmount }
            val plannedAssets = matrixList.filter { it.type == TransactionType.ASSET }.sumOf { it.plannedAmount }

            val allFixedCommitments = fixedBills.filter {
                it.type == TransactionType.EXPENSE || it.type == TransactionType.TRANSFER || it.type == TransactionType.ASSET
            }
            val fixedExpenseTotal = allFixedCommitments.sumOf { it.amount }

            val baseIncome = when {
                max(plannedIncome, personalIncome) > 0.0 -> max(plannedIncome, personalIncome)
                profile.baseMonthlyIncome > 0.0 -> profile.baseMonthlyIncome
                else -> 0.0
            }

            val salaryTxsInCurrentMonth = regularTxs.filter(TransactionClassifier::isBaseSalary)
            val currentMonthSalaryTx = salaryTxsInCurrentMonth.maxByOrNull { it.amount }

            val historicalSalaryTxs = allTimeTxs.filter(TransactionClassifier::isBaseSalary)
            val lastKnownSalaryTx = currentMonthSalaryTx ?: historicalSalaryTxs.maxByOrNull { it.date }

            val dynamicSalaryDay = lastKnownSalaryTx?.let {
                val c = Calendar.getInstance().apply { timeInMillis = it.date }
                c.get(Calendar.DAY_OF_MONTH)
            } ?: fixedBills.firstOrNull {
                TransactionClassifier.isBaseSalary(it) && it.dueDay != null
            }?.dueDay ?: 1

            val todayMidnight = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val currentDayOfMonth = todayMidnight.get(Calendar.DAY_OF_MONTH)
            val isCurrentSystemMonth = (month == sysMonth) && (year == sysYear)
            val isPastMonth = (year < sysYear) || (year == sysYear && month < sysMonth)

            var isSalaryDelayed = false
            val daysUntilUpcomingSalary: Int

            if (isPastMonth) {
                daysUntilUpcomingSalary = 0
            } else if (!isCurrentSystemMonth) {
                daysUntilUpcomingSalary = 30
            } else {
                val hasHistoricalSalary = lastKnownSalaryTx != null
                val daysPastPayday = currentDayOfMonth - dynamicSalaryDay
                val shouldCountToNextMonth = currentMonthSalaryTx != null ||
                        (!hasHistoricalSalary && currentDayOfMonth > dynamicSalaryDay) ||
                        (daysPastPayday > 5)

                if (shouldCountToNextMonth) {
                    val todayDate = LocalDate.of(sysYear, sysMonth, currentDayOfMonth)
                    val nextMonthFirst = todayDate.withDayOfMonth(1).plusMonths(1)
                    val nextPaydayDate = nextMonthFirst.withDayOfMonth(min(dynamicSalaryDay, nextMonthFirst.lengthOfMonth()))
                    daysUntilUpcomingSalary = ChronoUnit.DAYS.between(todayDate, nextPaydayDate).toInt().coerceAtLeast(1)
                } else if (currentDayOfMonth <= dynamicSalaryDay) {
                    daysUntilUpcomingSalary = max(1, dynamicSalaryDay - currentDayOfMonth)
                } else {
                    daysUntilUpcomingSalary = 1
                    isSalaryDelayed = true
                }
            }

            val completedHistoricalMonthsSpend = allTimeTxs.filter { tx ->
                tx.type == TransactionType.EXPENSE &&
                !isCorporateOutlayTx(tx) &&
                ((tx.year < sysYear) || (tx.year == sysYear && tx.month < sysMonth))
            }.groupBy { "${it.year}-${it.month}" }
             .values
             .map { it.sumOf { tx -> tx.amount } }
             .filter { it > 0.0 }

            val historicalMonthsSpend = allTimeTxs.filter {
                it.type == TransactionType.EXPENSE && !isCorporateOutlayTx(it)
            }.groupBy { "${it.year}-${it.month}" }
             .values
             .map { it.sumOf { tx -> tx.amount } }
             .filter { it > 0.0 }

            val livingBufferTarget = when {
                completedHistoricalMonthsSpend.isNotEmpty() -> completedHistoricalMonthsSpend.average()
                historicalMonthsSpend.isNotEmpty() -> historicalMonthsSpend.average()
                plannedExpenses > 0.0 -> plannedExpenses
                profile.baseMonthlyIncome > 0.0 -> profile.baseMonthlyIncome
                else -> fixedExpenseTotal.coerceAtLeast(1000.0)
            }

            val dailyBurnVelocity = livingBufferTarget / 30.0
            val runwayProtectionUntilSalary = dailyBurnVelocity * daysUntilUpcomingSalary

            val futureMonthTxs = allTimeTxs.filter { tx ->
                (tx.year > year) || (tx.year == year && tx.month > month)
            }

            fun accountNetMovement(accountName: String, list: List<TransactionEntity>): Double {
                val cleanAcc = accountName.trim()
                return list.sumOf { tx ->
                    when (tx.type) {
                        TransactionType.INCOME ->
                            if (tx.accountName.trim().equals(cleanAcc, ignoreCase = true)) tx.amount else 0.0
                        TransactionType.CORPORATE ->
                            if (tx.accountName.trim().equals(cleanAcc, ignoreCase = true)) {
                                if (tx.category.equals("Reimbursements & Claims", ignoreCase = true)) tx.amount else -tx.amount
                            } else 0.0
                        TransactionType.EXPENSE ->
                            if (tx.accountName.trim().equals(cleanAcc, ignoreCase = true)) -tx.amount else 0.0
                        TransactionType.ASSET ->
                            if (!TransactionClassifier.isNpaWriteOff(tx) && tx.accountName.trim().equals(cleanAcc, ignoreCase = true)) -tx.amount else 0.0
                        TransactionType.TRANSFER -> {
                            var delta = 0.0
                            if (tx.accountName.trim().equals(cleanAcc, ignoreCase = true)) delta -= tx.amount
                            if (tx.toAccountName?.trim()?.equals(cleanAcc, ignoreCase = true) == true) delta += tx.amount
                            delta
                        }
                    }
                }
            }

            fun effectiveAccountBalance(acc: AccountBalanceResult): Double =
                if (isPastMonth) acc.currentBalance - accountNetMovement(acc.accountName, futureMonthTxs) else acc.currentBalance

            val periodExcessAdvanceHeld = if (isPastMonth) {
                val periodTxs = allTimeTxs.filter { it.year < year || (it.year == year && it.month <= month) }
                val periodWork = periodTxs.filter(isCorporateOutlayTx).sumOf { it.amount } + profile.initialReimbursementClaim
                val periodClaims = periodTxs.filter(isCorporateReimbursementTx).sumOf { it.amount } + profile.initialCompanyAdvance
                (periodClaims - periodWork).coerceAtLeast(0.0)
            } else {
                excessAdvanceHeld
            }

            val isFortressAccount = { acc: AccountBalanceResult ->
                acc.accountType.equals("Fortress", ignoreCase = true)
            }

            val liquidPoolAccounts = activeAccounts.filter { !isFortressAccount(it) }

            val totalLiquidAboveMab = liquidPoolAccounts.sumOf { acc ->
                (effectiveAccountBalance(acc) - acc.minBalance).coerceAtLeast(0.0)
            }.coerceAtLeast(0.0)

            val pendingFixedBills = allFixedCommitments.filter { !it.isPaid }.sumOf { it.amount }

            val option2SafeToSpend = (totalLiquidAboveMab - pendingFixedBills - periodExcessAdvanceHeld - runwayProtectionUntilSalary)
                .coerceAtLeast(0.0)

            val plannedOrSpentExpensesAndAssets = matrixList
                .filter { !it.isReimbursableFloat && (it.type == TransactionType.EXPENSE || it.type == TransactionType.ASSET) }
                .sumOf { max(it.plannedAmount, it.actualAmount) }
            val unpaidTransferBills = allFixedCommitments
                .filter { !it.isPaid && it.type == TransactionType.TRANSFER }
                .sumOf { it.amount }

            val rawTheoreticalSafeToSpend = baseIncome - plannedOrSpentExpensesAndAssets - unpaidTransferBills
            val theoreticalSafeToSpend = if (baseIncome > 0) rawTheoreticalSafeToSpend.coerceAtLeast(0.0) else 0.0

            val safeToSpendPercentage = if (totalLiquidAboveMab > 0.0) {
                ((option2SafeToSpend / totalLiquidAboveMab) * 100).toInt().coerceIn(0, 100)
            } else 0

            val allTimeLiquidEndBalance = liquidPoolAccounts.sumOf { it.currentBalance }
            val liquidAccountNames = liquidPoolAccounts.map { it.accountName.trim().lowercase() }.toSet()
            val isLiquidAcc = { name: String? -> name != null && liquidAccountNames.contains(name.trim().lowercase()) }

            fun liquidInflowSum(list: List<TransactionEntity>): Double = list.filter { tx ->
                when (tx.type) {
                    TransactionType.INCOME -> isLiquidAcc(tx.accountName)
                    TransactionType.CORPORATE -> tx.category.equals("Reimbursements & Claims", ignoreCase = true) && isLiquidAcc(tx.accountName)
                    TransactionType.TRANSFER -> !isLiquidAcc(tx.accountName) && isLiquidAcc(tx.toAccountName)
                    else -> false
                }
            }.sumOf { it.amount }

            fun liquidOutflowSum(list: List<TransactionEntity>): Double = list.filter { tx ->
                when (tx.type) {
                    TransactionType.EXPENSE -> isLiquidAcc(tx.accountName)
                    TransactionType.ASSET -> !TransactionClassifier.isNpaWriteOff(tx) && isLiquidAcc(tx.accountName)
                    TransactionType.CORPORATE -> !tx.category.equals("Reimbursements & Claims", ignoreCase = true) && isLiquidAcc(tx.accountName)
                    TransactionType.TRANSFER -> isLiquidAcc(tx.accountName) && !isLiquidAcc(tx.toAccountName)
                    else -> false
                }
            }.sumOf { it.amount }

            val monthLiquidCashMovement = liquidInflowSum(transactions) - liquidOutflowSum(transactions)
            val futureLiquidMovement = liquidInflowSum(futureMonthTxs) - liquidOutflowSum(futureMonthTxs)
            val currentLiquidEndBalance = allTimeLiquidEndBalance - futureLiquidMovement
            val currentLiquidStartBalance = currentLiquidEndBalance - monthLiquidCashMovement

            val netSavedBeforeAssets = personalIncome - lifestyleExpenses
            val netSavedAfterAssets = netSavedBeforeAssets - actualAssets

            val isOverBudget = rawTheoreticalSafeToSpend < 0.0 || (plannedExpenses > 0 && lifestyleExpenses > plannedExpenses)
            val totalVault = allAccounts.sumOf { it.currentBalance }
            val dailyPoints = calculateDailySparklinePoints(regularTxs, month, year)

            val is3VaultMode = profile.vaultMode.contains("3", ignoreCase = true)
            val commitmentAccounts = activeAccounts.filter {
                it.accountType.equals("Commitments", ignoreCase = true)
            }

            var totalCommitmentsShortfall = 0.0
            var totalUnpaidCommitmentsSum = 0.0
            var totalCommitmentsBalance = 0.0
            var totalCommitmentsRequiredBuffer = 0.0
            var earliestDueDay: Int? = null
            val affectedAccountNames = mutableListOf<String>()

            commitmentAccounts.forEach { acc ->
                val accBills = allFixedCommitments.filter { bill ->
                    !bill.isPaid && bill.accountName.equals(acc.accountName, ignoreCase = true)
                }
                val accBal = effectiveAccountBalance(acc)
                val accUnpaidTotal = accBills.sumOf { it.amount }
                val accNet = accBal - accUnpaidTotal - acc.minBalance

                totalUnpaidCommitmentsSum += accUnpaidTotal
                totalCommitmentsBalance += accBal
                totalCommitmentsRequiredBuffer += acc.minBalance

                if (accNet < 0.0) {
                    totalCommitmentsShortfall += abs(accNet)
                    affectedAccountNames.add(acc.accountName)
                }

                val minDue = accBills.mapNotNull { it.dueDay }.minOrNull()
                if (minDue != null) {
                    earliestDueDay = if (earliestDueDay == null) minDue else min(earliestDueDay!!, minDue)
                }
            }

            val isShortfall = is3VaultMode && (totalCommitmentsShortfall > 0.0)
            val affectedAccountLabel = when {
                affectedAccountNames.isEmpty() -> if (commitmentAccounts.isNotEmpty()) commitmentAccounts.first().accountName else "Commitments"
                affectedAccountNames.size == 1 -> affectedAccountNames.first()
                else -> "${affectedAccountNames.size} Commitments Vaults"
            }

            val shortfallStatus = CommitmentsShortfallStatus(
                isShortfall = isShortfall,
                shortfallAmount = if (isShortfall) totalCommitmentsShortfall else 0.0,
                unpaidBillsTotal = totalUnpaidCommitmentsSum,
                commitmentsBalance = totalCommitmentsBalance,
                requiredBuffer = totalCommitmentsRequiredBuffer,
                earliestDueDay = earliestDueDay,
                affectedAccountName = affectedAccountLabel,
                affectedAccountsCount = affectedAccountNames.size
            )

            val totalDaysInCurrentMonth = todayCal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val salaryTx = currentMonthSalaryTx

            val isPaydayAllocated = transactions.any { tx ->
                tx.type == TransactionType.TRANSFER &&
                salaryTx != null && tx.date >= salaryTx.date &&
                (tx.transferSubtype == TransferSubtype.BILL_FUNDING || tx.title.contains("Payday Allocation", ignoreCase = true)) &&
                tx.month == month && tx.year == year
            }

            val fortressTotalBalance = activeAccounts
                .filter { isFortressAccount(it) }
                .sumOf { effectiveAccountBalance(it) }

            val paydaySuggestion = if (salaryTx != null && is3VaultMode && isCurrentSystemMonth && !isPaydayAllocated) {
                val salaryAmt = salaryTx.amount

                val toOperating = min(salaryAmt, livingBufferTarget)
                val remainingAfterOperating = max(0.0, salaryAmt - toOperating)

                val toCommitments = min(remainingAfterOperating, totalCommitmentsShortfall)
                val remainingAfterCommitments = max(0.0, remainingAfterOperating - toCommitments)

                val fortressAccountNames = activeAccounts
                    .filter { isFortressAccount(it) }
                    .map { it.accountName.lowercase() }
                    .toSet()

                val transferredToFortressThisMonth = transactions.filter { tx ->
                    tx.type == TransactionType.TRANSFER &&
                    (tx.transferSubtype == TransferSubtype.WEALTH_ALLOCATION ||
                     (tx.toAccountName != null && fortressAccountNames.contains(tx.toAccountName.lowercase()))) &&
                    tx.month == month && tx.year == year
                }.sumOf { it.amount }

                val cushionDeficit = if (profile.fortressSweepThreshold > 0.0) {
                    (profile.fortressSweepThreshold - fortressTotalBalance).coerceAtLeast(0.0)
                } else 0.0
                val baselineMonthlyFortressTarget = max(salaryAmt * 0.20, cushionDeficit.coerceAtMost(salaryAmt * 0.30))
                val pendingFortressBase = max(0.0, baselineMonthlyFortressTarget - transferredToFortressThisMonth)
                val toFortressBase = min(remainingAfterCommitments, pendingFortressBase)

                val totalOperatingRetained = toOperating + max(0.0, remainingAfterCommitments - toFortressBase)

                PaydayAllocationPlan(
                    salaryAmount = salaryAmt,
                    toOperating = totalOperatingRetained,
                    toCommitments = toCommitments,
                    toFortressBase = toFortressBase,
                    toFortressSurplus = 0.0,
                    totalToFortress = toFortressBase,
                    commitmentsShortfallCovered = toCommitments,
                    remainingCommitmentsShortfall = max(0.0, totalCommitmentsShortfall - toCommitments),
                    isShortfallFullyFunded = toCommitments >= totalCommitmentsShortfall,
                    isOperatingFullyFunded = toOperating >= livingBufferTarget,
                    pendingBillsCount = fixedBills.count {
                        !it.isPaid &&
                        it.type != TransactionType.INCOME &&
                        !(it.type == TransactionType.CORPORATE && it.category.equals("Reimbursements & Claims", ignoreCase = true))
                    }
                )
            } else null

            val isMonthEndWindow = currentDayOfMonth >= 28 && isCurrentSystemMonth

            val isOperatingOrCashAccount = { acc: AccountBalanceResult ->
                acc.accountType.equals("Operating", ignoreCase = true) ||
                acc.accountType.equals("Cash", ignoreCase = true)
            }

            val operatingAccountsList = activeAccounts.filter(isOperatingOrCashAccount)

            val operatingLiquidCash = operatingAccountsList.sumOf {
                it.spendableBalance
            }.coerceAtLeast(0.0)

            val unpaidOperatingBills = fixedBills.filter { bill ->
                !bill.isPaid &&
                bill.type != TransactionType.INCOME &&
                !(bill.type == TransactionType.CORPORATE && bill.category.equals("Reimbursements & Claims", ignoreCase = true)) &&
                operatingAccountsList.any { it.accountName.equals(bill.accountName, ignoreCase = true) }
            }.sumOf { it.amount }

            val nextMonthCal = Calendar.getInstance().apply {
                timeInMillis = todayMidnight.timeInMillis
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, 1)
            }
            val maxDaysInNextMonth = nextMonthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val targetNextPayday = min(dynamicSalaryDay, maxDaysInNextMonth)

            val daysLeftInCurrentMonth = max(0, totalDaysInCurrentMonth - currentDayOfMonth)
            val runwayDays = daysLeftInCurrentMonth + targetNextPayday
            val dailyBurn = livingBufferTarget / 30.0
            val runwayBuffer = runwayDays * dailyBurn

            val sweepableSurplus = (operatingLiquidCash - unpaidOperatingBills - excessAdvanceHeld - runwayBuffer).coerceAtLeast(0.0)

            val isMonthEndSweepDone = transactions.any { tx ->
                tx.type == TransactionType.TRANSFER &&
                tx.transferSubtype == TransferSubtype.WEALTH_ALLOCATION &&
                tx.title.contains("Month-End", ignoreCase = true) &&
                tx.month == month && tx.year == year
            }

            val monthEndSweepSuggestion = if (isMonthEndWindow && is3VaultMode && sweepableSurplus > 50.0 && !isMonthEndSweepDone) {
                MonthEndSweepPlan(
                    availableOperatingCash = operatingLiquidCash,
                    runwayBuffer = runwayBuffer,
                    runwayDays = runwayDays,
                    targetNextPayday = targetNextPayday,
                    sweepAmount = sweepableSurplus
                )
            } else null

            val currentFdReserve = max(0.0, fortressTotalBalance - profile.fortressSweepThreshold)

            val computedFortressTarget = if (profile.fortressManualTarget > 0.0) {
                profile.fortressManualTarget
            } else {
                val months = if (profile.fortressEmergencyMonths > 0) profile.fortressEmergencyMonths else 6
                livingBufferTarget * months
            }

            val fortressProgress = if (computedFortressTarget > 0.0) {
                ((currentFdReserve / computedFortressTarget) * 100).toInt().coerceIn(0, 100)
            } else 0

            val prevUnpaidBills = if (isCurrentSystemMonth && currentDayOfMonth <= 10 && !securityManager.isPrevUnpaidBannerDismissed(year, month)) {
                prevMonthBills.filter { bill ->
                    !bill.isPaid &&
                    bill.type != TransactionType.INCOME &&
                    !(bill.type == TransactionType.CORPORATE && bill.category.equals("Reimbursements & Claims", ignoreCase = true))
                }
            } else emptyList()

            val highestUnbudgetedAvg = if (isCurrentSystemMonth && currentDayOfMonth in 1..5) {
                averagesMap.entries
                    .filter { (catName, avg) ->
                        avg > 0.0 &&
                        matrixList.none { it.type == TransactionType.EXPENSE && it.category.equals(catName, ignoreCase = true) && it.plannedAmount > 0.0 }
                    }
                    .maxByOrNull { it.value }
            } else null

            val isCycleHandoverVisible = isCurrentSystemMonth &&
                currentDayOfMonth in 1..5 &&
                !securityManager.isHandoverBannerDismissed(year, month) &&
                (highestUnbudgetedAvg != null || plans.isNotEmpty() || fixedBills.isNotEmpty())

            val handoverStatus = MonthHandoverStatus(
                prevMonth = prevMonth,
                prevYear = prevYear,
                prevMonthLabel = MONTH_NAMES[prevMonth - 1],
                currentMonthLabel = MONTH_NAMES[month - 1],
                prevUnpaidBillsCount = prevUnpaidBills.size,
                prevUnpaidBillsTotal = prevUnpaidBills.sumOf { it.amount },
                unbudgetedHighBurnCategory = highestUnbudgetedAvg?.key,
                unbudgetedHighBurnAvg = highestUnbudgetedAvg?.value ?: 0.0,
                daysUntilBudgetLock = (5 - currentDayOfMonth).coerceAtLeast(0),
                isCycleHandoverVisible = isCycleHandoverVisible
            )

            val totalPocketOutflowInclWork = lifestyleExpenses + workExpenses
            val netPocketCashSpent = (lifestyleExpenses + workExpenses - corporateReimbursements).coerceAtLeast(0.0)
            val survivalCashRequired = pendingFixedBills + runwayProtectionUntilSalary
            val survivalCashAvailable = totalLiquidAboveMab + periodExcessAdvanceHeld
            val survivalGap = (survivalCashRequired - survivalCashAvailable).coerceAtLeast(0.0)

            val monthDebtPaid = regularTxs.filter {
                it.type == TransactionType.EXPENSE &&
                    it.category.equals("Debt & Financial Obligations", ignoreCase = true)
            }.sumOf { it.amount }
            val totalDebtOwed = allDebtsList.filter { !it.entity.isArchived }.sumOf { it.remainingAmount }

            val monthLoansGiven = regularTxs.filter(isLoanGivenTx).sumOf { it.amount }
            val monthLoanPaybacks = regularTxs.filter(isLoanRepaymentTx).sumOf { it.amount }
            val (activeFriendLoansReceivable, friendLoansList) = friendLoanPair

            MonthlyUiState(
                selectedMonth = month,
                selectedYear = year,
                metrics = DashboardMetrics(
                    plannedIncome = plannedIncome,
                    actualIncome = actualIncome,
                    plannedExpenses = plannedExpenses,
                    actualExpenses = actualExpenses,
                    plannedAssets = plannedAssets,
                    actualAssets = actualAssets,
                    fixedCommitmentsTotal = fixedExpenseTotal,
                    safeToSpend = option2SafeToSpend,
                    theoreticalSafeToSpend = theoreticalSafeToSpend,
                    liquidOperatingCash = (totalLiquidAboveMab - pendingFixedBills - periodExcessAdvanceHeld).coerceAtLeast(0.0),
                    grossLiquidAboveMab = totalLiquidAboveMab,
                    pendingAutoPayTotal = pendingFixedBills,
                    runwayReserved = runwayProtectionUntilSalary,
                    safeToSpendPercentage = safeToSpendPercentage,
                    netSavedBeforeInvest = netSavedBeforeAssets,
                    netSavedAfterInvest = netSavedAfterAssets,
                    startLiquidBalance = currentLiquidStartBalance,
                    endLiquidBalance = currentLiquidEndBalance,
                    totalVaultBalance = totalVault,
                    isOverBudget = isOverBudget,
                    dailyExpensePoints = dailyPoints,
                    workExpenses = workExpenses,
                    corporateReimbursements = corporateReimbursements,
                    pendingReimbursement = cumulativePending,
                    priorClosingPendingReimbursement = priorClosingPendingReimbursement,
                    totalPocketOutflowInclWork = totalPocketOutflowInclWork,
                    netPocketCashSpent = netPocketCashSpent,
                    survivalCashRequired = survivalCashRequired,
                    survivalCashAvailable = survivalCashAvailable,
                    survivalGap = survivalGap,
                    monthDebtPaid = monthDebtPaid,
                    totalDebtOwed = totalDebtOwed,
                    monthLoansGiven = monthLoansGiven,
                    monthLoanPaybacks = monthLoanPaybacks,
                    activeFriendLoansReceivable = activeFriendLoansReceivable,
                    lifestyleExpenses = lifestyleExpenses,
                    personalIncome = personalIncome,
                    daysUntilPayday = daysUntilUpcomingSalary,
                    nextPaydayDay = dynamicSalaryDay,
                    isSalaryDelayed = isSalaryDelayed
                ),
                accounts = allAccounts,
                activeAccounts = activeAccounts,
                archivedAccounts = archivedAccounts,
                fixedBills = fixedBills,
                categories = matrixList,
                masterCategories = sortedMasterCats,
                masterSubcategories = sortedMasterSubcats,
                groupedTransactions = emptyMap(),
                unfilteredTransactions = transactions,
                budgetPlans = plans,
                commitmentsShortfall = shortfallStatus,
                paydaySuggestion = paydaySuggestion,
                monthEndSweepSuggestion = monthEndSweepSuggestion,
                reimbursementStatus = monthReimbursementStatus,
                frequentCategories = sortedMasterCats,
                frequentSubcategories = sortedMasterSubcats,
                frequentAccounts = frequentAccounts,
                isRolloverBannerVisible = isBannerVisible,
                rolloverBannerMessage = bannerMsg,
                handoverStatus = handoverStatus,
                isTaxonomyGracePeriodActive = isGracePeriodActive,
                isTaxonomyBannerVisible = isTaxonomyBannerVisible,
                fortressTarget = computedFortressTarget,
                fortressFdBalance = currentFdReserve,
                fortressProgressPercentage = fortressProgress,
                category3MonthAverages = averagesMap,
                debtHoldings = allDebtsList,
                friendLoans = friendLoansList
            )
        }
    }.flowOn(Dispatchers.Default)

    val monthlyUiState = combine(
        baseMonthlyUiState,
        filterCriteria
    ) { state, filter ->
        val filtered = state.unfilteredTransactions.filter { tx ->
            val matchesQuery = filter.query.isBlank() ||
                    tx.title.contains(filter.query, ignoreCase = true) ||
                    tx.category.contains(filter.query, ignoreCase = true) ||
                    tx.subcategory.contains(filter.query, ignoreCase = true)
            val matchesType = filter.types.isEmpty() || tx.type in filter.types
            val matchesAccount = filter.account.equals("ALL", ignoreCase = true) ||
                    tx.accountName.equals(filter.account, ignoreCase = true) ||
                    tx.toAccountName.equals(filter.account, ignoreCase = true)
            val matchesCategory = filter.category.equals("ALL", ignoreCase = true) ||
                    tx.category.equals(filter.category, ignoreCase = true)
            val matchesAmount = (filter.minAmount == null || tx.amount >= filter.minAmount) &&
                    (filter.maxAmount == null || tx.amount <= filter.maxAmount)
            val matchesDate = (filter.startDate == null || tx.date >= filter.startDate) &&
                    (filter.endDate == null || tx.date <= filter.endDate)

            matchesQuery && matchesType && matchesAccount && matchesCategory && matchesAmount && matchesDate
        }
        state.copy(groupedTransactions = filtered.groupBy { formatDateHeader(it.date) })
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MonthlyUiState())

    val category3MonthAverages = monthlyUiState
        .map { it.category3MonthAverages }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val unifiedInvestmentsState: StateFlow<Pair<List<InvestmentHoldingUiModel>, List<UnlinkedLedgerAssetUiModel>>> =
        combine(
            dao.getAllInvestments(),
            allTransactionsFlow
        ) { investments, allTxs ->
            DomainMathAndDates.aggregateUnifiedInvestments(investments, allTxs)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList<InvestmentHoldingUiModel>() to emptyList())

    val investmentHoldings: StateFlow<List<InvestmentHoldingUiModel>> = unifiedInvestmentsState
        .map { it.first }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unlinkedLedgerAssets: StateFlow<List<UnlinkedLedgerAssetUiModel>> = unifiedInvestmentsState
        .map { it.second }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val goalProgressList: StateFlow<List<GoalProgressUiModel>> = combine(
        dao.getAllGoals(),
        dao.getAccountBalances(),
        investmentHoldings,
        activeCalendarCycle
    ) { goals, allAccounts, holdings, _ ->
        val nowMillis = System.currentTimeMillis()
        goals.map { goal ->
            val accountSynced = goal.linkedAccountName?.let { accName ->
                allAccounts.firstOrNull { it.accountName.equals(accName, ignoreCase = true) }?.currentBalance
            }
            val investmentSynced = goal.linkedInvestmentId?.let { invId ->
                holdings.firstOrNull { it.entity.id == invId }?.currentValue
            }
            val resolvedSynced = DomainMathAndDates.resolveGoalSyncedAmount(
                linkedInvestmentId = goal.linkedInvestmentId,
                linkedAccountName = goal.linkedAccountName,
                investmentValue = investmentSynced,
                accountBalance = accountSynced
            )

            val diffMonths = DomainMathAndDates.monthsRemainingCeiling(nowMillis, goal.targetDateMillis)
            GoalProgressUiModel(
                entity = goal,
                syncedAmount = resolvedSynced,
                monthsRemaining = diffMonths
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val yearlyUiState = combine(
        currentYear,
        dao.getAccountBalances(),
        userProfile,
        combine(investmentHoldings, debtHoldings) { holdings, debts -> holdings to debts },
        activeCalendarCycle
    ) { year, accounts, profile, holdingsDebts, calCycle ->
        Tuple5(year, accounts, profile, holdingsDebts, calCycle)
    }.flatMapLatest { (year, allAccounts, profile, holdingsDebts, _) ->
        val (holdings, debts) = holdingsDebts
        combine(
            dao.getYearlySummary(year),
            dao.getYearlyCategoryBreakdown(year),
            allTransactionsFlow,
            dao.getBudgetPlansForYear(year)
        ) { rollups, categoryRollups, allTransactions, yearBudgetPlans ->

            val nowCal = Calendar.getInstance()
            val thisYear = nowCal.get(Calendar.YEAR)
            val thisMonth = nowCal.get(Calendar.MONTH) + 1

            val allYearTransactions = allTransactions.filter { tx ->
                tx.year == year && tx.type != TransactionType.TRANSFER
            }

            val yearlyMonths = (1..12).map { m ->
                val isFutureMonth = (year == thisYear && m > thisMonth) || (year > thisYear)
                val monthTxs = allYearTransactions.filter { tx -> tx.month == m }

                val inc = monthTxs.filter { it.type == TransactionType.INCOME && !isCorporateReimbursementTx(it) }.sumOf { it.amount }
                val exp = monthTxs.filter { it.type == TransactionType.EXPENSE && !isCorporateOutlayTx(it) }.sumOf { it.amount }

                val fixedExp = monthTxs.filter {
                    it.type == TransactionType.EXPENSE &&
                    !isCorporateOutlayTx(it) &&
                    (it.linkedFixedBillId != null ||
                     it.category.equals("Utilities & Living Bills", ignoreCase = true) ||
                     it.category.equals("Debt & Financial Obligations", ignoreCase = true))
                }.sumOf { it.amount }

                val varExp = (exp - fixedExp).coerceAtLeast(0.0)
                val workExp = monthTxs.filter(isCorporateOutlayTx).sumOf { it.amount }
                val corpReimb = monthTxs.filter(isCorporateReimbursementTx).sumOf { it.amount }
                val lifestyleExp = exp

                val monthNonPersonalInflows = monthTxs.filter {
                    !isCorporateReimbursementTx(it) &&
                    (isLoanRepaymentTx(it) || isTaxOrPurchaseRefundTx(it) || isCapitalDrawdownTx(it))
                }.sumOf { it.amount }
                val monthPersonalIncome = (inc - monthNonPersonalInflows).coerceAtLeast(0.0)
                val monthGenuineAssets = monthTxs.filter(isGenuineSavingsOrAssetTx).sumOf { it.amount }

                val truePersonalNetSavings = monthPersonalIncome - lifestyleExp - monthGenuineAssets

                YearlyMonthData(
                    monthIndex = m,
                    monthName = MONTH_NAMES[m - 1],
                    income = inc,
                    expenses = exp,
                    assets = monthGenuineAssets,
                    personalIncome = monthPersonalIncome,
                    lifestyleExpenses = lifestyleExp,
                    workExpenses = workExp,
                    corporateReimbursements = corpReimb,
                    netSavings = truePersonalNetSavings,
                    fixedExpenses = fixedExp,
                    variableExpenses = varExp,
                    isFuture = isFutureMonth,
                    transactions = monthTxs
                )
            }

            val totalIncome = allYearTransactions.filter { it.type == TransactionType.INCOME && !isCorporateReimbursementTx(it) }.sumOf { it.amount }
            val totalExpense = allYearTransactions.filter { it.type == TransactionType.EXPENSE && !isCorporateOutlayTx(it) }.sumOf { it.amount }
            val annualGenuineAssets = allYearTransactions.filter(isGenuineSavingsOrAssetTx).sumOf { it.amount }
            val totalAssets = annualGenuineAssets

            val allTxYears = allTransactions.map { it.year }.distinct()
            val minYearInHistory = allTxYears.minOrNull() ?: (year - 2)
            val startYear = min(minYearInHistory, year - 2)

            val annualNetAssetMap = mutableMapOf<Int, Double>()
            for (y in startYear..year) {
                annualNetAssetMap[y] = 0.0
            }

            allTransactions.forEach { tx ->
                val txYear = tx.year
                if (txYear in startYear..year) {
                    if (isGenuineSavingsOrAssetTx(tx)) {
                        annualNetAssetMap[txYear] = (annualNetAssetMap[txYear] ?: 0.0) + tx.amount
                    } else if (isCapitalDrawdownTx(tx)) {
                        annualNetAssetMap[txYear] = (annualNetAssetMap[txYear] ?: 0.0) - tx.amount
                    }
                }
            }

            var runningCumulativeAssets = allTransactions.filter { tx ->
                tx.year < startYear
            }.sumOf { tx ->
                if (isGenuineSavingsOrAssetTx(tx)) tx.amount
                else if (isCapitalDrawdownTx(tx)) -tx.amount
                else 0.0
            }.coerceAtLeast(0.0)

            val cumulativeAssetMap = sortedMapOf<Int, Double>()
            cumulativeAssetMap[startYear - 1] = runningCumulativeAssets
            annualNetAssetMap.toSortedMap().forEach { (y, netAmt) ->
                runningCumulativeAssets = (runningCumulativeAssets + netAmt).coerceAtLeast(0.0)
                cumulativeAssetMap[y] = runningCumulativeAssets
            }

            val displayYears = ((year - 2)..year).toList()
            val multiYearAssetList = displayYears.map { y ->
                val currentCum = cumulativeAssetMap[y] ?: 0.0
                val prevCum = cumulativeAssetMap[y - 1] ?: 0.0
                val growth = if (prevCum > 0.0) {
                    ((currentCum - prevCum) / prevCum) * 100.0
                } else 0.0
                MultiYearAssetMetric(year = y, totalAssets = currentCum, growthPercent = growth)
            }

            val allTimeInvestmentsInflow = allTransactions.filter(isGenuineSavingsOrAssetTx).sumOf { it.amount }
            val allTimeCapitalDrawdowns = allTransactions.filter(isCapitalDrawdownTx).sumOf { it.amount }
            val ledgerNetInvestments = (allTimeInvestmentsInflow - allTimeCapitalDrawdowns).coerceAtLeast(0.0)

            // Add historical opening holdings + offline valuation adjustments without double-counting linked SIPs
            val portfolioAdjustment = holdings
                .filter { !it.entity.isArchived }
                .sumOf { it.currentValue - it.linkedSipTotal }
            val totalActiveInvestments = (ledgerNetInvestments + portfolioAdjustment).coerceAtLeast(0.0)

            val activeLoanedReceivables = allTransactions.filter(isLoanGivenTx).sumOf { it.amount } + profile.initialFriendLoansReceivable
            val npaWrittenOff = allTransactions.filter(isNpaWriteOffTx).sumOf { it.amount }
            val repaymentsReceived = allTransactions.filter(isLoanRepaymentTx).sumOf { it.amount }

            val effectiveReceivables = (activeLoanedReceivables - repaymentsReceived - npaWrittenOff).coerceAtLeast(0.0)
            val liquidReserves = allAccounts.filter { !it.isArchived }.sumOf { it.currentBalance }
            val totalDebtOwed = debts.filter { !it.entity.isArchived }.sumOf { it.remainingAmount }

            val grossWealth = liquidReserves + totalActiveInvestments + effectiveReceivables + npaWrittenOff
            val realizableNetWorth = liquidReserves + totalActiveInvestments + effectiveReceivables - totalDebtOwed

            val wealthMetrics = AssetWealthMetrics(
                grossWealth = grossWealth,
                totalInvestments = totalActiveInvestments,
                liquidReserves = liquidReserves,
                activeReceivables = effectiveReceivables,
                npaWrittenOff = npaWrittenOff,
                totalDebtOwed = totalDebtOwed,
                realizableNetWorth = realizableNetWorth
            )

            val annualWorkExpenses = allYearTransactions.filter(isCorporateOutlayTx).sumOf { it.amount }
            val annualReimbursements = allYearTransactions.filter(isCorporateReimbursementTx).sumOf { it.amount }
            val annualLifestyleExpenses = totalExpense

            val annualNonPersonalInflows = allYearTransactions.filter {
                !isCorporateReimbursementTx(it) &&
                (isLoanRepaymentTx(it) || isTaxOrPurchaseRefundTx(it) || isCapitalDrawdownTx(it))
            }.sumOf { it.amount }
            val annualPersonalIncome = (totalIncome - annualNonPersonalInflows).coerceAtLeast(0.0)

            val annualNetSurplus = annualPersonalIncome - annualLifestyleExpenses - annualGenuineAssets

            val allTimeWork = allTransactions.filter(isCorporateOutlayTx).sumOf { it.amount }
            val allTimeReimb = allTransactions.filter(isCorporateReimbursementTx).sumOf { it.amount }

            val effectiveAllTimeWork = allTimeWork + profile.initialReimbursementClaim
            val effectiveAllTimeReimb = allTimeReimb + profile.initialCompanyAdvance
            val allTimePending = (effectiveAllTimeWork - effectiveAllTimeReimb).coerceAtLeast(0.0)
            val allTimeExcessAdvance = (effectiveAllTimeReimb - effectiveAllTimeWork).coerceAtLeast(0.0)

            val annualReimbursementStatus = ReimbursementStatus(
                totalWorkExpenses = annualWorkExpenses,
                totalClaimsReceived = annualReimbursements,
                pendingReimbursement = allTimePending,
                isSettled = allTimePending <= 0.0 && allTimeExcessAdvance <= 0.0,
                cumulativeWorkExpenses = effectiveAllTimeWork,
                cumulativeClaimsReceived = effectiveAllTimeReimb,
                excessAdvanceHeld = allTimeExcessAdvance
            )

            YearlyUiState(
                selectedYear = year,
                monthlyRollups = rollups,
                categoryRollups = categoryRollups,
                totalYearlyIncome = totalIncome,
                totalYearlyExpense = totalExpense,
                totalYearlyAssets = totalAssets,
                annualGenuineAssets = annualGenuineAssets,
                annualNetSurplus = annualNetSurplus,
                yearlyMonths = yearlyMonths,
                multiYearAssets = multiYearAssetList,
                assetWealthMetrics = wealthMetrics,
                reimbursementStatus = annualReimbursementStatus,
                annualLifestyleExpenses = annualLifestyleExpenses,
                annualPersonalIncome = annualPersonalIncome,
                allYearTransactions = allYearTransactions,
                yearlyCategoryPlans = yearBudgetPlans
            )
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), YearlyUiState())

    val averageMonthlySpend = combine(allTransactionsFlow, monthlyUiState, activeCalendarCycle) { allTxs, monthly, calCycle ->
        val (sysYear, sysMonth, _) = calCycle
        val completedHistoricalMonths = allTxs
            .filter { tx ->
                tx.type == TransactionType.EXPENSE &&
                    !isCorporateOutlayTx(tx) &&
                    ((tx.year < sysYear) || (tx.year == sysYear && tx.month < sysMonth))
            }
            .groupBy { "${it.year}-${it.month}" }
            .values
            .map { monthTxs -> monthTxs.sumOf { it.amount } }
            .filter { it > 0.0 }

        if (completedHistoricalMonths.isNotEmpty()) {
            completedHistoricalMonths.average()
        } else {
            val curActual = monthly.metrics.lifestyleExpenses
            val planned = monthly.metrics.plannedExpenses
            val fixedLiving = monthly.categories.filter { it.type == TransactionType.EXPENSE && !it.isReimbursableFloat }.sumOf { it.plannedAmount }
            when {
                curActual > 0.0 -> curActual
                planned > 0.0 -> planned
                fixedLiving > 0.0 -> fixedLiving
                else -> 0.0
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    suspend fun getMerchantSuggestions(query: String, type: TransactionType): List<MerchantSuggestion> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.length < 2 || type == TransactionType.TRANSFER) return@withContext emptyList()
            dao.getMerchantSuggestions(DomainMathAndDates.escapeSqlLikeQuery(trimmed), type)
        }

    suspend fun checkBillVariance(bill: FixedBillEntity, enteredAmount: Double): BillVarianceAlert? =
        withContext(Dispatchers.IO) {
            if (bill.type != TransactionType.EXPENSE || enteredAmount <= 0.0) return@withContext null
            val targetMonthKey = bill.year * 12 + bill.month
            val trailingAvg = dao.getTrailing3MonthBillAverage(
                category = bill.category,
                subcategory = bill.subcategory,
                type = bill.type,
                targetMonthKey = targetMonthKey
            )
            val baseline = trailingAvg?.takeIf { it > 0.0 } ?: bill.amount
            if (baseline <= 0.0) return@withContext null

            val variancePct = (((enteredAmount - baseline) / baseline) * 100.0).toInt()
            if (variancePct >= 15) {
                BillVarianceAlert(
                    billTitle = bill.title.ifBlank { bill.subcategory },
                    enteredAmount = enteredAmount,
                    baselineAmount = baseline,
                    variancePct = variancePct
                )
            } else null
        }

    fun toggleTransactionSettled(txId: Long, isSettled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.updateTransactionSettled(txId, isSettled)
        }
    }

    fun updateAutoBackupConfig(context: Context, enabled: Boolean, treeUri: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.updateAutoBackupConfig(enabled, treeUri)
            if (enabled && !treeUri.isNullOrBlank()) {
                AutoBackupWorker.scheduleWeekly(context.applicationContext)
            } else {
                AutoBackupWorker.cancel(context.applicationContext)
            }
        }
    }

    fun configureAutoBackup(
        context: Context,
        enabled: Boolean,
        treeUri: String?,
        useDobFallback: Boolean,
        customKey: String? = null,
        overrideDob: String? = null,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!enabled) {
                dao.updateAutoBackupConfig(false, treeUri)
                AutoBackupWorker.cancel(context.applicationContext)
                withContext(Dispatchers.Main) {
                    onResult?.invoke(true, "Weekly auto-backup paused")
                }
                return@launch
            }

            if (treeUri.isNullOrBlank()) {
                withContext(Dispatchers.Main) {
                    onResult?.invoke(false, "Please select an auto-backup folder first.")
                }
                return@launch
            }

            var currentProfile = dao.getUserProfileDirect() ?: userProfile.value
            val formattedOverrideDob = overrideDob?.let { SecurityManager.formatDobDmyWithSlashes(it) }
            if (overrideDob != null && formattedOverrideDob == null) {
                withContext(Dispatchers.Main) {
                    onResult?.invoke(false, "Enter a valid calendar Date of Birth (DD/MM/YYYY).")
                }
                return@launch
            }

            if (formattedOverrideDob != null) {
                securityManager.setRecoveryDob(formattedOverrideDob)
                currentProfile = updateUserProfileLocked { it.copy(dateOfBirth = formattedOverrideDob) }
            }

            if (useDobFallback) {
                val effectiveDob = SecurityManager.normalizeDobString(currentProfile.dateOfBirth)
                if (effectiveDob == null) {
                    withContext(Dispatchers.Main) {
                        onResult?.invoke(false, "Set a valid Recovery DOB or create a Custom Restore Key.")
                    }
                    return@launch
                }
                securityManager.setAutoBackupKey(useDob = true)
            } else {
                val cleanCustom = customKey?.trim().orEmpty()
                if (cleanCustom.length < 6) {
                    withContext(Dispatchers.Main) {
                        onResult?.invoke(false, "Custom Restore Key must be at least 6 characters.")
                    }
                    return@launch
                }
                val saved = securityManager.setAutoBackupKey(useDob = false, customKey = cleanCustom)
                if (!saved) {
                    withContext(Dispatchers.Main) {
                        onResult?.invoke(false, "Hardware keystore unavailable on this device. Use Recovery DOB for encrypted auto-backup.")
                    }
                    return@launch
                }
            }

            dao.updateAutoBackupConfig(true, treeUri)
            AutoBackupWorker.scheduleWeekly(context.applicationContext)
            withContext(Dispatchers.Main) {
                val label = if (useDobFallback) "Recovery DOB" else "Custom Restore Key"
                onResult?.invoke(true, "Encrypted weekly auto-backup enabled ($label)")
            }
        }
    }

    fun saveMandatoryRecoveryDob(
        rawDob: String,
        newPin: String? = null,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val formattedDob = SecurityManager.formatDobDmyWithSlashes(rawDob)
            if (formattedDob == null) {
                withContext(Dispatchers.Main) {
                    onResult(false, "Enter a valid past calendar Date of Birth (DD/MM/YYYY).")
                }
                return@launch
            }

            val cleanPin = newPin?.trim()
            if (cleanPin != null && (cleanPin.length !in 4..6 || !cleanPin.all { it.isDigit() })) {
                withContext(Dispatchers.Main) {
                    onResult(false, "App PIN must be 4 to 6 digits.")
                }
                return@launch
            }

            securityManager.setRecoveryDob(formattedDob)
            if (cleanPin != null) {
                securityManager.setPin(cleanPin)
            }
            updateUserProfileLocked { it.copy(dateOfBirth = formattedDob) }
            isAppUnlocked.value = true
            withContext(Dispatchers.Main) {
                onResult(true, "Recovery Date of Birth saved.")
            }
        }
    }

    // --- Investments CRUD ---
    fun saveInvestment(investment: InvestmentEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.insertInvestment(investment.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    fun linkUnlinkedAssetToHolding(
        holding: InvestmentEntity,
        asset: UnlinkedLedgerAssetUiModel
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val alias = asset.displayName.trim()
            val existingAliases = holding.notes
                .split(',', ';', '|', '\n')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val needsAlias = alias.isNotBlank() &&
                !alias.equals(asset.subcategory.trim(), ignoreCase = true) &&
                !alias.equals(holding.name.trim(), ignoreCase = true) &&
                existingAliases.none { it.equals(alias, ignoreCase = true) }
            val updatedNotes = when {
                !needsAlias -> holding.notes
                holding.notes.isBlank() -> alias
                else -> "${holding.notes.trim()}, $alias"
            }
            val updatedSubcat = holding.linkedSubcategory?.takeIf { it.isNotBlank() }
                ?: asset.subcategory.trim().takeIf { it.isNotBlank() }
            dao.updateInvestment(
                holding.copy(
                    linkedSubcategory = updatedSubcat,
                    notes = updatedNotes,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun updateInvestmentValuation(investment: InvestmentEntity, newValuation: Double) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.updateInvestment(
                investment.copy(
                    currentValuation = newValuation.coerceAtLeast(0.0),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun deleteInvestment(investment: InvestmentEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteInvestmentSafely(investment)
        }
    }

    // --- Goals CRUD ---
    fun saveGoal(goal: GoalEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val normalizedGoal = if (goal.linkedInvestmentId != null) {
                goal.copy(linkedAccountName = null)
            } else {
                goal
            }
            dao.insertGoal(normalizedGoal)
        }
    }

    fun saveGoalWithUnlinkedAsset(goal: GoalEntity, asset: UnlinkedLedgerAssetUiModel) {
        viewModelScope.launch(Dispatchers.IO) {
            val newInv = InvestmentEntity(
                name = asset.displayName,
                assetClass = asset.inferredAssetClass,
                openingInvestedAmount = 0.0,
                currentValuation = 0.0,
                linkedSubcategory = asset.subcategory,
                institution = "",
                notes = "Auto-linked from ledger for goal: ${goal.title}",
                updatedAt = System.currentTimeMillis()
            )
            val insertedInvId = dao.insertInvestment(newInv)
            dao.insertGoal(goal.copy(linkedInvestmentId = insertedInvId, linkedAccountName = null))
        }
    }

    fun topUpGoal(goal: GoalEntity, addedAmount: Double) {
        if (addedAmount <= 0.0) return
        viewModelScope.launch(Dispatchers.IO) {
            dao.updateGoal(
                goal.copy(initialSavedAmount = (goal.initialSavedAmount + addedAmount).coerceAtLeast(0.0))
            )
        }
    }

    fun toggleGoalCompleted(goal: GoalEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.updateGoal(goal.copy(isCompleted = !goal.isCompleted))
        }
    }

    fun deleteGoal(goal: GoalEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteGoal(goal)
        }
    }

    // --- Debt & Liabilities CRUD ---
    fun saveDebt(debt: DebtEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.insertDebt(debt.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    fun deleteDebt(debt: DebtEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteDebt(debt)
        }
    }

    fun recordDebtTopUp(debt: DebtEntity, addedAmount: Double) {
        if (addedAmount <= 0.0) return
        viewModelScope.launch(Dispatchers.IO) {
            dao.updateDebt(
                debt.copy(
                    totalPrincipal = (debt.totalPrincipal + addedAmount).coerceAtLeast(0.0),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun recordDebtPayment(
        debt: DebtEntity,
        amount: Double,
        accountName: String,
        logToLedger: Boolean
    ) {
        if (amount <= 0.0) return
        viewModelScope.launch(Dispatchers.IO) {
            if (logToLedger) {
                val cleanSubcat = debt.linkedSubcategory?.takeIf { it.isNotBlank() } ?: "Credit Cards & EMI"
                val nowMillis = System.currentTimeMillis()
                insertTransactionDirect(
                    title = debt.name.trim(),
                    amount = amount,
                    category = "Debt & Financial Obligations",
                    subcategory = cleanSubcat,
                    accountName = accountName,
                    type = TransactionType.EXPENSE,
                    date = nowMillis
                )
                // If debt isn't auto-linked to an active subcategory/name match, offset directly
                val willAutoMatch = !debt.isArchived &&
                    (!debt.linkedSubcategory.isNullOrBlank() || debt.name.trim().isNotBlank())
                if (!willAutoMatch) {
                    dao.updateDebt(
                        debt.copy(
                            manualPaidOffset = debt.manualPaidOffset + amount,
                            updatedAt = nowMillis
                        )
                    )
                }
            } else {
                dao.updateDebt(
                    debt.copy(
                        manualPaidOffset = debt.manualPaidOffset + amount,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    // --- Friend Loans Ledger Actions ---
    fun saveOpeningFriendLoans(amount: Double) {
        viewModelScope.launch(Dispatchers.IO) {
            updateUserProfileLocked {
                it.copy(initialFriendLoansReceivable = amount.coerceAtLeast(0.0))
            }
        }
    }

    fun recordFriendLoanEntry(
        friendName: String,
        amount: Double,
        accountName: String,
        mode: String // "LEND", "PAYBACK", "NPA"
    ) {
        if (amount <= 0.0) return
        viewModelScope.launch(Dispatchers.IO) {
            val cleanFriend = friendName.trim().ifBlank { "Friend" }
            val nowMillis = System.currentTimeMillis()
            when (mode) {
                "LEND" -> {
                    insertTransactionDirect(
                        title = cleanFriend,
                        amount = amount,
                        category = "Liquid Reserves & Receivables",
                        subcategory = "Personal Loans (Friends & Family)",
                        accountName = accountName,
                        type = TransactionType.ASSET,
                        date = nowMillis
                    )
                }
                "PAYBACK" -> {
                    insertTransactionDirect(
                        title = "Loan Payback - $cleanFriend",
                        amount = amount,
                        category = "Refunds & Recoveries",
                        subcategory = "Loan Paybacks Received",
                        accountName = accountName,
                        type = TransactionType.INCOME,
                        date = nowMillis
                    )
                }
                "NPA" -> {
                    insertTransactionDirect(
                        title = cleanFriend,
                        amount = amount,
                        category = "Liquid Reserves & Receivables",
                        subcategory = "NPA / Bad Debt Write-off",
                        accountName = accountName,
                        type = TransactionType.ASSET,
                        date = nowMillis
                    )
                }
            }
        }
    }

    fun selectMonth(month: Int) {
        currentMonth.value = month
        viewModelScope.launch(Dispatchers.IO) {
            syncMonthRollover(month, currentYear.value)
        }
    }

    fun selectYear(year: Int) {
        currentYear.value = year
        viewModelScope.launch(Dispatchers.IO) {
            syncMonthRollover(currentMonth.value, year)
        }
    }

    fun setSelectedMonth(month: Int, year: Int) {
        currentMonth.value = month
        currentYear.value = year
        viewModelScope.launch(Dispatchers.IO) {
            syncMonthRollover(month, year)
        }
    }

    fun updateSearchQuery(query: String) {
        filterCriteria.value = filterCriteria.value.copy(query = query)
    }

    fun updateFilter(
        types: Set<TransactionType>,
        account: String,
        start: Long?,
        end: Long?,
        category: String = filterCriteria.value.category,
        minAmount: Double? = filterCriteria.value.minAmount,
        maxAmount: Double? = filterCriteria.value.maxAmount
    ) {
        filterCriteria.value = filterCriteria.value.copy(
            types = types,
            account = account,
            category = category,
            minAmount = minAmount,
            maxAmount = maxAmount,
            startDate = start,
            endDate = end
        )
    }

    fun resetFilters() {
        filterCriteria.value = FilterCriteria()
    }

    fun unlockApp() { isAppUnlocked.value = true }
    fun lockApp() { isAppUnlocked.value = false }

    fun dismissRolloverBanner() {
        val nextMonthCal = Calendar.getInstance().apply { add(Calendar.MONTH, 1) }
        val nMonth = nextMonthCal.get(Calendar.MONTH) + 1
        val nYear = nextMonthCal.get(Calendar.YEAR)
        securityManager.setRolloverBannerDismissed(nYear, nMonth)
        showRolloverBanner.value = false
    }

    fun dismissHandoverBanner() {
        val nowCal = Calendar.getInstance()
        securityManager.setHandoverBannerDismissed(
            nowCal.get(Calendar.YEAR),
            nowCal.get(Calendar.MONTH) + 1
        )
        handoverBannerDismissVersion.value += 1
    }

    fun dismissPrevUnpaidBanner() {
        val nowCal = Calendar.getInstance()
        securityManager.setPrevUnpaidBannerDismissed(
            nowCal.get(Calendar.YEAR),
            nowCal.get(Calendar.MONTH) + 1
        )
        handoverBannerDismissVersion.value += 1
    }

    fun dismissTaxonomyBanner() {
        viewModelScope.launch(Dispatchers.IO) {
            dao.dismissTaxonomyBanner()
        }
    }

    fun checkAndExecuteMonthEndAutoRollover() {
        viewModelScope.launch(Dispatchers.IO) {
            checkAndExecuteMonthEndAutoRolloverSync()
        }
    }

    private suspend fun checkAndExecuteMonthEndAutoRolloverSync() {
        val nowCal = Calendar.getInstance()
        val day = nowCal.get(Calendar.DAY_OF_MONTH)
        val maxDayInMonth = nowCal.getActualMaximum(Calendar.DAY_OF_MONTH)

        if (day >= 28 || day == maxDayInMonth) {
            val nextMonthCal = Calendar.getInstance().apply { add(Calendar.MONTH, 1) }
            val nMonth = nextMonthCal.get(Calendar.MONTH) + 1
            val nYear = nextMonthCal.get(Calendar.YEAR)

            val (clonedBills, clonedBudgets) = syncMonthRollover(nMonth, nYear)
            if (clonedBills > 0 || clonedBudgets > 0) {
                securityManager.clearRolloverBannerDismissed(nYear, nMonth)
            }

            updateMonthEndBannerIfEligible(nMonth, nYear)
        }
    }

    fun saveUserProfile(profile: UserProfile, syncBaseSalaryAutoPay: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            var incomeChanged = false
            val cleanProfile = updateUserProfileLocked { prev ->
                incomeChanged = abs(prev.baseMonthlyIncome - profile.baseMonthlyIncome) > 0.009
                profile.copy(id = 1)
            }

            if (cleanProfile.baseMonthlyIncome > 0.0 && (syncBaseSalaryAutoPay || incomeChanged)) {
                rolloverEngine.rolloverMutex.withLock {
                    rolloverEngine.syncBaseSalaryFixedBillLocked(
                        salaryAmount = cleanProfile.baseMonthlyIncome,
                        selectedMonth = currentMonth.value,
                        selectedYear = currentYear.value
                    )
                }
            }
        }
    }

    fun saveMasterPin(pin: String) {
        securityManager.setPin(pin)
    }

    fun updateProfileImageUri(uriString: String) {
        viewModelScope.launch(Dispatchers.IO) {
            updateUserProfileLocked { it.copy(profileImageUri = uriString) }
        }
    }

    fun updateFortressEmergencyMonths(months: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            updateUserProfileLocked {
                it.copy(fortressEmergencyMonths = months, fortressManualTarget = 0.0)
            }
        }
    }

    fun updateBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            securityManager.setBiometricEnabled(enabled)
            updateUserProfileLocked { it.copy(isBiometricEnabled = enabled) }
        }
    }

    fun updateScreenCaptureAllowed(allowed: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            updateUserProfileLocked { it.copy(isScreenCaptureAllowed = allowed) }
        }
    }

    fun completeOnboardingAtomic(
        profile: UserProfile,
        accounts: List<AccountEntity>,
        fixedBills: List<FixedBillEntity>,
        masterPin: String,
        recoveryDob: String,
        debts: List<DebtEntity> = emptyList(),
        investments: List<InvestmentEntity> = emptyList(),
        onComplete: () -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val nowCal = Calendar.getInstance()
            val stampedProfile = profile.copy(
                id = 1,
                isOnboardingCompleted = true,
                taxonomyGraceMonth = if (profile.taxonomyGraceMonth > 0) profile.taxonomyGraceMonth else (nowCal.get(Calendar.MONTH) + 1),
                taxonomyGraceYear = if (profile.taxonomyGraceYear > 0) profile.taxonomyGraceYear else nowCal.get(Calendar.YEAR)
            )
            if (recoveryDob.isNotBlank()) {
                securityManager.setRecoveryDob(recoveryDob)
            }
            securityManager.setPin(masterPin)
            securityManager.setBiometricEnabled(stampedProfile.isBiometricEnabled)
            profileMutex.withLock {
                dao.completeOnboardingAtomic(stampedProfile, accounts, fixedBills, debts, investments)
            }
            isAppUnlocked.value = true
            withContext(Dispatchers.Main) {
                onComplete()
            }
        }
    }

    fun backupVaultToEncryptedJson(
        context: Context,
        uri: Uri,
        passphrase: String? = null,
        keyMode: BackupKeyMode = BackupKeyMode.CUSTOM,
        overrideDob: String? = null,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val formattedOverrideDob = overrideDob?.let { SecurityManager.formatDobDmyWithSlashes(it) }
            if (overrideDob != null && formattedOverrideDob == null) {
                withContext(Dispatchers.Main) {
                    onResult(false, "Enter a valid calendar Date of Birth (DD/MM/YYYY).")
                }
                return@launch
            }
            if (formattedOverrideDob != null) {
                securityManager.setRecoveryDob(formattedOverrideDob)
                updateUserProfileLocked { it.copy(dateOfBirth = formattedOverrideDob) }
            }

            val appContext = context.applicationContext
            val resolvedKey = when (keyMode) {
                BackupKeyMode.DOB -> {
                    val profileDob = formattedOverrideDob
                        ?: dao.getUserProfileDirect()?.dateOfBirth
                        ?: userProfile.value.dateOfBirth
                    SecurityManager.normalizeDobString(profileDob)
                }
                BackupKeyMode.CUSTOM -> passphrase?.trim()?.takeIf { it.length >= 6 }
            }

            if (resolvedKey.isNullOrBlank()) {
                withContext(Dispatchers.Main) {
                    val err = if (keyMode == BackupKeyMode.DOB) {
                        "Set a valid Recovery DOB before exporting."
                    } else {
                        "Restore Key must be at least 6 characters."
                    }
                    onResult(false, err)
                }
                return@launch
            }

            val success = exportJsonBackupToUri(appContext, uri, resolvedKey, keyMode)
            withContext(Dispatchers.Main) {
                val msg = when {
                    !success -> "Encrypted export failed"
                    keyMode == BackupKeyMode.DOB -> "Encrypted vault snapshot saved (Recovery DOB key)!"
                    else -> "Encrypted vault snapshot saved (Custom Restore Key)!"
                }
                onResult(success, msg)
            }
        }
    }

    fun restoreVaultFromEncryptedJson(
        context: Context,
        uri: Uri,
        passphrase: String? = null,
        overrideDob: String? = null,
        newPin: String? = null,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val outcome = restoreFromJsonUriDetailed(
                context = context.applicationContext,
                uri = uri,
                wipeExisting = true,
                passphrase = passphrase,
                overrideDob = overrideDob,
                newPin = newPin
            )
            withContext(Dispatchers.Main) {
                when (outcome) {
                    is RestoreOutcome.Success -> onResult(true, "Vault restored successfully.")
                    is RestoreOutcome.NeedsPassphrase -> onResult(false, "NEEDS_PASSPHRASE")
                    is RestoreOutcome.WrongPassphrase -> onResult(false, "Incorrect Restore Key / Recovery DOB.")
                    is RestoreOutcome.NeedsMandatoryDob -> onResult(false, "NEEDS_MANDATORY_DOB")
                    is RestoreOutcome.NeedsMandatoryPin -> onResult(false, "NEEDS_MANDATORY_PIN")
                    is RestoreOutcome.Failure -> onResult(false, outcome.message)
                }
            }
        }
    }

    suspend fun inspectBackupEnvelope(context: Context, uri: Uri): BackupEnvelopeInfo = withContext(Dispatchers.IO) {
        try {
            val raw = VaultBackupManager.readRawTextFromUri(context.applicationContext, uri)
                ?: return@withContext BackupEnvelopeInfo(isValidBackup = false, isEncrypted = false)
            VaultBackupManager.inspectBackupEnvelope(raw)
        } catch (_: Exception) {
            BackupEnvelopeInfo(isValidBackup = false, isEncrypted = false)
        }
    }

    suspend fun exportCsvToUri(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val transactions = dao.getAllTransactions()
            val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            val builder = StringBuilder()

            builder.append('\uFEFF')
            builder.append("Date,Title,Flow Type,Category,Subcategory,Amount,Source Vault,Destination Vault\n")

            transactions.forEach { tx ->
                val escapedTitle = tx.title.replace("\"", "\"\"")
                val escapedCat = tx.category.replace("\"", "\"\"")
                val escapedSub = tx.subcategory.replace("\"", "\"\"")
                val escapedAcc = tx.accountName.replace("\"", "\"\"")
                val escapedToAcc = (tx.toAccountName ?: "").replace("\"", "\"\"")
                val dateStr = dateFormat.format(Date(tx.date))

                builder.append("\"$dateStr\",")
                builder.append("\"$escapedTitle\",")
                builder.append("\"${tx.type.name}\",")
                builder.append("\"$escapedCat\",")
                builder.append("\"$escapedSub\",")
                builder.append("${tx.amount},")
                builder.append("\"$escapedAcc\",")
                builder.append("\"$escapedToAcc\"\n")
            }

            val wrote = context.contentResolver.openOutputStream(uri)?.use { os ->
                os.write(builder.toString().toByteArray(Charsets.UTF_8))
                true
            } ?: false
            wrote
        } catch (e: Exception) {
            false
        }
    }

    private suspend fun seedFullExcelTaxonomyIfEmpty() = withContext(Dispatchers.IO) {
        val existingCats = dao.getAllCategoriesDirect()
        if (existingCats.isEmpty()) {
            dao.insertCategories(CategoryEntity.defaultCategories)
            dao.insertSubcategories(SubcategoryEntity.defaultSubcategories)
        }
    }

    private suspend fun seedDefaultAccountsIfEmpty() = withContext(Dispatchers.IO) {
        val isCompleted = dao.getUserProfileDirect()?.isOnboardingCompleted ?: false
        val count = dao.getAccountCount()
        if (count == 0 && isCompleted) {
            dao.insertAccounts(
                listOf(
                    AccountEntity(accountName = "PRIMARY BANK", startingBalance = 0.0, accountType = "Operating", minBalance = 0.0, sortOrder = 0),
                    AccountEntity(accountName = "SECONDARY BANK", startingBalance = 0.0, accountType = "Commitments", minBalance = 0.0, sortOrder = 1),
                    AccountEntity(accountName = "TERTIARY BANK", startingBalance = 0.0, accountType = "Fortress", minBalance = 0.0, sortOrder = 2),
                    AccountEntity(accountName = "CASH WALLET", startingBalance = 0.0, accountType = "Cash", minBalance = 0.0, sortOrder = 3)
                )
            )
        }
    }

    fun resetEntireVault(context: Context? = null, onComplete: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            context?.applicationContext?.let { appCtx ->
                ReminderScheduler.cancelReminder(appCtx)
                AutoBackupWorker.cancel(appCtx)
                appCtx.filesDir.listFiles()?.forEach { f ->
                    if (f.name.startsWith("profile_avatar") && f.isFile) {
                        runCatching { f.delete() }
                    }
                }
                File(appCtx.filesDir, "receipts").takeIf { it.exists() }?.deleteRecursively()
                WidgetSnapshotStore.clearAndBroadcast(appCtx)
            }
            profileMutex.withLock {
                dao.clearAllTransactions()
                dao.clearAllFixedBills()
                dao.clearAllBudgetPlans()
                dao.clearAllNotes()
                dao.clearAllInvestments()
                dao.clearAllGoals()
                dao.clearAllDebts()
                dao.clearAllCorporateClaims()
                dao.clearAllAccounts()
                dao.clearUserProfile()
                dao.clearAllCategories()
                dao.clearAllSubcategories()
                seedFullExcelTaxonomyIfEmpty()
                seedDefaultAccountsIfEmpty()
                securityManager.clearAll()
            }
            isAppUnlocked.value = false
            withContext(Dispatchers.Main) {
                onComplete()
            }
        }
    }

    fun copyPreviousMonthBudget(onComplete: (Int) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val targetMonth = currentMonth.value
            val targetYear = currentYear.value
            val insertedCount = rolloverEngine.rolloverMutex.withLock {
                val prevMonth = if (targetMonth == 1) 12 else targetMonth - 1
                val prevYear = if (targetMonth == 1) targetYear - 1 else targetYear
                val previousPlans = dao.getBudgetPlansForMonthDirect(prevMonth, prevYear)

                val todayCal = Calendar.getInstance()
                val validCategoryKeys = rolloverEngine.getActiveCategoryKeys(
                    sysMonth = todayCal.get(Calendar.MONTH) + 1,
                    sysYear = todayCal.get(Calendar.YEAR)
                )
                val inserted = rolloverEngine.cloneMissingBudgetsToMonth(
                    sourcePlans = previousPlans,
                    validCategoryKeys = validCategoryKeys,
                    targetMonth = targetMonth,
                    targetYear = targetYear,
                    requirePositiveAmount = false
                )
                if (inserted > 0) {
                    syncInitializedFutureMonthsLocked(fromMonth = targetMonth, fromYear = targetYear)
                }
                inserted
            }
            withContext(Dispatchers.Main) {
                onComplete(insertedCount)
            }
        }
    }

    fun updateCategoryBudget(category: String, amount: Double, type: TransactionType) {
        viewModelScope.launch(Dispatchers.IO) {
            rolloverEngine.rolloverMutex.withLock {
                val cleanCategory = category.trim()
                val targetMonth = currentMonth.value
                val targetYear = currentYear.value
                val currentPlans = dao.getBudgetPlansForMonthDirect(targetMonth, targetYear)
                val existing = currentPlans.find {
                    it.category.equals(cleanCategory, ignoreCase = true) && it.type == type
                }
                if (existing != null) {
                    dao.insertBudgetPlan(existing.copy(category = cleanCategory, plannedAmount = amount))
                } else {
                    dao.insertBudgetPlan(
                        BudgetPlanEntity(
                            category = cleanCategory,
                            plannedAmount = amount,
                            type = type,
                            month = targetMonth,
                            year = targetYear
                        )
                    )
                }
                rolloverEngine.propagateUpdatedBudgetPlanToFutureLocked(
                    category = cleanCategory,
                    type = type,
                    plannedAmount = amount,
                    fromMonth = targetMonth,
                    fromYear = targetYear
                )
                syncInitializedFutureMonthsLocked(fromMonth = targetMonth, fromYear = targetYear)
            }
        }
    }

    private suspend fun findMatchingUnpaidBill(
        txMonth: Int,
        txYear: Int,
        resolvedTitle: String,
        amount: Double,
        category: String,
        subcategory: String,
        accountName: String,
        toAccountName: String?,
        type: TransactionType
    ): FixedBillEntity? {
        if (type == TransactionType.INCOME) return null

        val unpaidBills = dao.getFixedBillsForMonthDirect(txMonth, txYear).filter { !it.isPaid }

        val candidates = unpaidBills.filter { bill ->
            if (bill.type != type) return@filter false

            if (type == TransactionType.TRANSFER) {
                val matchesSubtype = bill.subcategory.equals(subcategory, ignoreCase = true)
                val matchesDestination = !toAccountName.isNullOrBlank() &&
                        !bill.toAccountName.isNullOrBlank() &&
                        bill.toAccountName.equals(toAccountName, ignoreCase = true)
                val matchesTitle = bill.title.isNotBlank() && (
                        resolvedTitle.contains(bill.title, ignoreCase = true) ||
                        bill.title.contains(resolvedTitle, ignoreCase = true)
                )
                matchesSubtype && (matchesDestination || matchesTitle)
            } else {
                bill.category.equals(category, ignoreCase = true) &&
                bill.subcategory.equals(subcategory, ignoreCase = true)
            }
        }

        return candidates.map { bill ->
            var score = 0
            val billTitleClean = bill.title.trim()
            val hasDistinctBillTitle = billTitleClean.isNotBlank() && !billTitleClean.equals(bill.subcategory, ignoreCase = true)
            val hasDistinctTxTitle = resolvedTitle.isNotBlank() && !resolvedTitle.equals(subcategory, ignoreCase = true)

            if (hasDistinctBillTitle && hasDistinctTxTitle) {
                if (resolvedTitle.equals(billTitleClean, ignoreCase = true)) {
                    score += 100
                } else if (resolvedTitle.contains(billTitleClean, ignoreCase = true) || billTitleClean.contains(resolvedTitle, ignoreCase = true)) {
                    score += 50
                }
            } else if (bill.subcategory.equals(subcategory, ignoreCase = true) && bill.category.equals(category, ignoreCase = true)) {
                score += 35
            }

            if (bill.accountName.equals(accountName, ignoreCase = true)) {
                score += 20
            }
            if (type == TransactionType.TRANSFER && !toAccountName.isNullOrBlank() && toAccountName.equals(bill.toAccountName, ignoreCase = true)) {
                score += 20
            }

            val diff = abs(bill.amount - amount)
            if (diff < 0.01) {
                score += 30
            } else if (diff <= bill.amount * 0.1) {
                score += 10
            }

            bill to score
        }.filter { it.second >= 50 }
         .maxByOrNull { it.second }
         ?.first
    }

    private suspend fun insertTransactionDirect(
        id: Long = 0,
        title: String,
        amount: Double,
        category: String,
        subcategory: String,
        accountName: String,
        type: TransactionType,
        date: Long = System.currentTimeMillis(),
        toAccountName: String? = null,
        transferSubtype: TransferSubtype = TransferSubtype.NONE,
        isSettled: Boolean = false,
        claimId: Long? = null
    ) = billMatchMutex.withLock {
        val cleanTitle = title.trim()
        val cleanSubcat = subcategory.trim()
        val resolvedTitle = if (cleanTitle.isBlank()) cleanSubcat else cleanTitle

        val calTx = Calendar.getInstance().apply { timeInMillis = date }
        val txMonth = calTx.get(Calendar.MONTH) + 1
        val txYear = calTx.get(Calendar.YEAR)

        var resolvedLinkedBillId: Long? = null
        var preservedSettledState = isSettled
        var preservedClaimId = claimId
        var preservedReceiptUri: String? = null

        if (id == 0L) {
            val matchingBill = findMatchingUnpaidBill(
                txMonth, txYear, resolvedTitle, amount, category, subcategory, accountName, toAccountName, type
            )
            if (matchingBill != null) {
                resolvedLinkedBillId = matchingBill.id
                dao.updateFixedBill(matchingBill.copy(isPaid = true, amount = amount))
            }
        } else {
            val existingTx = dao.getTransactionById(id)
            resolvedLinkedBillId = existingTx?.linkedFixedBillId
            preservedSettledState = existingTx?.isSettled ?: isSettled
            preservedClaimId = existingTx?.claimId ?: claimId
            preservedReceiptUri = existingTx?.receiptUri

            if (resolvedLinkedBillId != null) {
                val linkedBill = dao.getFixedBillById(resolvedLinkedBillId)
                if (linkedBill != null) {
                    val sameCycle = linkedBill.month == txMonth && linkedBill.year == txYear
                    val stillMatches = sameCycle && if (type == TransactionType.TRANSFER) {
                        linkedBill.type == TransactionType.TRANSFER &&
                            linkedBill.subcategory.equals(subcategory, ignoreCase = true)
                    } else {
                        linkedBill.type == type &&
                            linkedBill.category.equals(category, ignoreCase = true)
                    }

                    if (stillMatches) {
                        dao.updateFixedBill(
                            linkedBill.copy(
                                title = resolvedTitle,
                                amount = amount,
                                subcategory = subcategory,
                                accountName = accountName,
                                toAccountName = toAccountName
                            )
                        )
                    } else {
                        dao.updateFixedBill(linkedBill.copy(isPaid = false))
                        resolvedLinkedBillId = null

                        val newMatchingBill = findMatchingUnpaidBill(
                            txMonth, txYear, resolvedTitle, amount, category, subcategory, accountName, toAccountName, type
                        )
                        if (newMatchingBill != null) {
                            resolvedLinkedBillId = newMatchingBill.id
                            dao.updateFixedBill(newMatchingBill.copy(isPaid = true, amount = amount))
                        }
                    }
                }
            } else if (type != TransactionType.INCOME) {
                val matchingBill = findMatchingUnpaidBill(
                    txMonth, txYear, resolvedTitle, amount, category, subcategory, accountName, toAccountName, type
                )
                if (matchingBill != null) {
                    resolvedLinkedBillId = matchingBill.id
                    dao.updateFixedBill(matchingBill.copy(isPaid = true, amount = amount))
                }
            }
        }

        val entity = TransactionEntity(
            id = id,
            title = resolvedTitle,
            amount = amount,
            category = category,
            subcategory = subcategory,
            accountName = accountName,
            toAccountName = toAccountName,
            type = type,
            date = date,
            month = txMonth,
            year = txYear,
            linkedFixedBillId = resolvedLinkedBillId,
            transferSubtype = transferSubtype,
            isSettled = preservedSettledState,
            claimId = preservedClaimId,
            receiptUri = preservedReceiptUri
        )
        if (id == 0L) dao.insertTransaction(entity) else dao.updateTransaction(entity)
    }

    fun saveTransaction(
        id: Long = 0,
        title: String,
        amount: Double,
        category: String,
        subcategory: String,
        accountName: String,
        type: TransactionType,
        date: Long = System.currentTimeMillis(),
        toAccountName: String? = null,
        transferSubtype: TransferSubtype = TransferSubtype.NONE
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            insertTransactionDirect(
                id = id,
                title = title,
                amount = amount,
                category = category,
                subcategory = subcategory,
                accountName = accountName,
                type = type,
                date = date,
                toAccountName = toAccountName,
                transferSubtype = transferSubtype
            )
        }
    }

    fun executeInstantTransfer(
        fromAccount: String,
        toAccount: String,
        amount: Double,
        note: String = "",
        subtype: TransferSubtype = TransferSubtype.NONE,
        date: Long = System.currentTimeMillis()
    ) {
        val resolvedNote = if (note.isBlank()) "Vault Transfer ($fromAccount \u2794 $toAccount)" else note.trim()
        saveTransaction(
            title = resolvedNote,
            amount = amount,
            category = "Transfer",
            subcategory = subtype.name,
            accountName = fromAccount,
            toAccountName = toAccount,
            type = TransactionType.TRANSFER,
            date = date,
            transferSubtype = subtype
        )
    }

    fun applyPaydayAllocation(
        plan: PaydayAllocationPlan,
        operatingAccount: String,
        commitmentsAccount: String,
        fortressAccount: String
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            if (plan.toCommitments > 0.0) {
                insertTransactionDirect(
                    title = "Payday Allocation \u2794 Commitments Bill Funding",
                    amount = plan.toCommitments,
                    category = "Transfer",
                    subcategory = TransferSubtype.BILL_FUNDING.name,
                    accountName = operatingAccount,
                    toAccountName = commitmentsAccount,
                    type = TransactionType.TRANSFER,
                    transferSubtype = TransferSubtype.BILL_FUNDING
                )
            }
            if (plan.totalToFortress > 0.0) {
                insertTransactionDirect(
                    title = "Payday Allocation \u2794 Fortress Emergency Base",
                    amount = plan.totalToFortress,
                    category = "Transfer",
                    subcategory = TransferSubtype.WEALTH_ALLOCATION.name,
                    accountName = operatingAccount,
                    toAccountName = fortressAccount,
                    type = TransactionType.TRANSFER,
                    transferSubtype = TransferSubtype.WEALTH_ALLOCATION
                )
            }
        }
    }

    fun applyMonthEndSweep(
        plan: MonthEndSweepPlan,
        operatingAccount: String,
        fortressAccount: String
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            if (plan.sweepAmount > 0.0) {
                executeInstantTransfer(
                    fromAccount = operatingAccount,
                    toAccount = fortressAccount,
                    amount = plan.sweepAmount,
                    note = "Month-End Wealth Sweep \u2794 Fortress Extra",
                    subtype = TransferSubtype.WEALTH_ALLOCATION
                )
            }
        }
    }

    fun deleteTransaction(transaction: TransactionEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteTransaction(transaction)
            transaction.linkedFixedBillId?.let { billId ->
                val linkedBill = dao.getFixedBillById(billId)
                if (linkedBill != null) {
                    dao.updateFixedBill(linkedBill.copy(isPaid = false))
                }
            }
        }
    }

    fun restoreDeletedTransaction(transaction: TransactionEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.restoreTransactionAtomic(transaction)
        }
    }

    fun addCategory(name: String, type: TransactionType) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.insertCategory(CategoryEntity(name = name.trim(), type = type, isLegacy = false, isNew = false))
        }
    }

    fun updateCategory(category: CategoryEntity, newName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.updateCategoryAndCascade(category, newName)
        }
    }

    fun deleteCategory(category: CategoryEntity, onResult: (Boolean, String) -> Unit) {
        if (!category.isLegacy && DomainMathAndDates.isProtectedSystemCategory(category.name, protectedCategories)) {
            onResult(false, "'${category.name}' is an active system default and cannot be deleted.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteCategoryAndCascade(category)
            val nowCal = Calendar.getInstance()
            val sysMonth = nowCal.get(Calendar.MONTH) + 1
            val sysYear = nowCal.get(Calendar.YEAR)
            val (fromMonth, fromYear) = if (currentYear.value < sysYear || (currentYear.value == sysYear && currentMonth.value < sysMonth)) {
                sysMonth to sysYear
            } else {
                currentMonth.value to currentYear.value
            }
            dao.deleteFutureUnpaidFixedBillsByCategoryAndType(category.name, category.type, fromMonth, fromYear)
            withContext(Dispatchers.Main) {
                onResult(true, "Category deleted. Historical logs safely preserved.")
            }
        }
    }

    fun addSubcategory(parentCategory: String, name: String, type: TransactionType = TransactionType.EXPENSE) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.insertSubcategory(SubcategoryEntity(parentCategory = parentCategory, name = name.trim(), type = type, isLegacy = false, isNew = false))
        }
    }

    fun updateSubcategory(sub: SubcategoryEntity, newName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.updateSubcategoryAndCascade(sub, newName)
        }
    }

    fun deleteSubcategory(sub: SubcategoryEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteSubcategory(sub)
            val nowCal = Calendar.getInstance()
            val sysMonth = nowCal.get(Calendar.MONTH) + 1
            val sysYear = nowCal.get(Calendar.YEAR)
            val (fromMonth, fromYear) = if (currentYear.value < sysYear || (currentYear.value == sysYear && currentMonth.value < sysMonth)) {
                sysMonth to sysYear
            } else {
                currentMonth.value to currentYear.value
            }
            dao.deleteFutureUnpaidFixedBillsBySubcategoryAndType(sub.parentCategory, sub.name, sub.type, fromMonth, fromYear)
        }
    }

    fun addFixedBill(
        title: String,
        amount: Double,
        category: String,
        subcategory: String,
        account: String = "Primary Bank",
        toAccount: String? = null,
        type: TransactionType = TransactionType.EXPENSE,
        dueDay: Int? = null,
        isPaid: Boolean = false,
        paidDateMillis: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            rolloverEngine.rolloverMutex.withLock {
                val cleanTitle = title.trim()
                val cleanSubcat = subcategory.trim()
                val finalTitle = if (cleanTitle.isBlank()) cleanSubcat else cleanTitle

                val calTx = Calendar.getInstance().apply { timeInMillis = paidDateMillis }
                val targetMonth = if (isPaid) calTx.get(Calendar.MONTH) + 1 else currentMonth.value
                val targetYear = if (isPaid) calTx.get(Calendar.YEAR) else currentYear.value

                val bill = FixedBillEntity(
                    title = finalTitle,
                    amount = amount,
                    category = category,
                    subcategory = subcategory,
                    accountName = account,
                    toAccountName = toAccount,
                    type = type,
                    isPaid = isPaid,
                    dueDay = dueDay,
                    month = targetMonth,
                    year = targetYear
                )
                val insertedId = dao.insertFixedBill(bill)
                rolloverEngine.clearRolloverSuppressionForBill(bill)

                if (TransactionClassifier.isBaseSalary(bill) && amount > 0.0) {
                    val nowCal = Calendar.getInstance()
                    val sysKey = nowCal.get(Calendar.YEAR) * 12 + nowCal.get(Calendar.MONTH)
                    val targetKey = targetYear * 12 + (targetMonth - 1)
                    if (targetKey >= sysKey) {
                        updateUserProfileLocked { prev ->
                            if (prev.baseMonthlyIncome <= 0.0) prev.copy(baseMonthlyIncome = amount) else prev
                        }
                    }
                }

                if (isPaid) {
                    val subtype = if (type == TransactionType.TRANSFER) {
                        try {
                            TransferSubtype.valueOf(cleanSubcat.uppercase(Locale.ROOT))
                        } catch (_: Exception) {
                            TransferSubtype.BILL_FUNDING
                        }
                    } else TransferSubtype.NONE

                    dao.insertTransaction(
                        TransactionEntity(
                            title = bill.title.ifBlank { subcategory },
                            amount = amount,
                            category = category,
                            subcategory = subcategory.ifBlank { bill.title },
                            accountName = account,
                            toAccountName = toAccount,
                            type = type,
                            date = paidDateMillis,
                            month = targetMonth,
                            year = targetYear,
                            linkedFixedBillId = insertedId,
                            transferSubtype = subtype
                        )
                    )
                }

                syncInitializedFutureMonthsLocked(fromMonth = targetMonth, fromYear = targetYear)
            }
        }
    }

    fun updateFixedBill(
        id: Long,
        title: String,
        amount: Double,
        category: String,
        subcategory: String,
        account: String,
        toAccount: String?,
        type: TransactionType,
        dueDay: Int?,
        targetIsPaid: Boolean? = null,
        paidDateMillis: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            rolloverEngine.rolloverMutex.withLock {
                val existing = dao.getFixedBillById(id) ?: return@withLock
                val cleanTitle = title.trim()
                val cleanSubcat = subcategory.trim()
                val finalTitle = if (cleanTitle.isBlank()) cleanSubcat else cleanTitle

                val oldSig = rolloverEngine.getBillSignature(existing)
                val updatedBill = existing.copy(
                    title = finalTitle,
                    amount = amount,
                    category = category,
                    subcategory = subcategory,
                    accountName = account,
                    toAccountName = toAccount,
                    type = type,
                    dueDay = dueDay
                )
                val newSig = rolloverEngine.getBillSignature(updatedBill)
                dao.updateFixedBill(updatedBill)
                rolloverEngine.clearRolloverSuppressionForBill(updatedBill)

                val nowCal = Calendar.getInstance()
                val sysKey = nowCal.get(Calendar.YEAR) * 12 + nowCal.get(Calendar.MONTH)
                if (oldSig != newSig && (existing.year * 12 + (existing.month - 1)) >= sysKey) {
                    securityManager.addSuppressedRolloverBillSignature(existing.year, existing.month, oldSig)
                }
                if (oldSig != newSig || !existing.isPaid) {
                    val futureMatchingBills = dao.getAllFixedBills().filter { candidate ->
                        !candidate.isPaid &&
                            (candidate.year > existing.year || (candidate.year == existing.year && candidate.month > existing.month)) &&
                            rolloverEngine.getBillSignature(candidate) == oldSig
                    }
                    futureMatchingBills.forEach { futureBill ->
                        dao.updateFixedBill(
                            futureBill.copy(
                                title = finalTitle,
                                amount = amount,
                                category = category,
                                subcategory = subcategory,
                                accountName = account,
                                toAccountName = toAccount,
                                type = type,
                                dueDay = dueDay
                            )
                        )
                        if (oldSig != newSig && (futureBill.year * 12 + (futureBill.month - 1)) >= sysKey) {
                            securityManager.addSuppressedRolloverBillSignature(futureBill.year, futureBill.month, oldSig)
                            securityManager.removeSuppressedRolloverBillSignature(futureBill.year, futureBill.month, newSig)
                        }
                    }
                }
                if (!existing.isPaid && TransactionClassifier.isBaseSalary(updatedBill) &&
                    (existing.year * 12 + (existing.month - 1)) >= sysKey && amount > 0.0
                ) {
                    updateUserProfileLocked { prev ->
                        if (abs(prev.baseMonthlyIncome - amount) > 0.009) prev.copy(baseMonthlyIncome = amount) else prev
                    }
                }

                val linkedTx = dao.getTransactionByLinkedBill(id)
                if (linkedTx != null) {
                    dao.updateTransaction(
                        linkedTx.copy(
                            title = finalTitle.ifBlank { subcategory },
                            amount = amount,
                            category = category,
                            subcategory = subcategory,
                            accountName = account,
                            toAccountName = toAccount,
                            type = type
                        )
                    )
                }

                if (targetIsPaid != null && targetIsPaid != existing.isPaid) {
                    dao.toggleFixedBillPaidAtomic(
                        billId = id,
                        customAmount = amount,
                        customDateMillis = paidDateMillis
                    )
                }

                syncInitializedFutureMonthsLocked(fromMonth = existing.month, fromYear = existing.year)
            }
        }
    }

    fun toggleFixedBillPaid(
        bill: FixedBillEntity,
        customAmount: Double = bill.amount,
        customDateMillis: Long = System.currentTimeMillis(),
        updateSalaryBaseline: Boolean = false
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            rolloverEngine.rolloverMutex.withLock {
                dao.toggleFixedBillPaidAtomic(
                    billId = bill.id,
                    customAmount = customAmount,
                    customDateMillis = customDateMillis
                )
                if (!bill.isPaid && updateSalaryBaseline && TransactionClassifier.isBaseSalary(bill) && customAmount > 0.0) {
                    updateUserProfileLocked { prev ->
                        if (abs(prev.baseMonthlyIncome - customAmount) > 0.009) prev.copy(baseMonthlyIncome = customAmount) else prev
                    }
                    rolloverEngine.syncBaseSalaryFixedBillLocked(
                        salaryAmount = customAmount,
                        selectedMonth = currentMonth.value,
                        selectedYear = currentYear.value
                    )
                } else if (bill.isPaid && TransactionClassifier.isBaseSalary(bill)) {
                    val baseline = (dao.getUserProfileDirect() ?: userProfile.value).baseMonthlyIncome
                    if (baseline > 0.0 && abs(bill.amount - baseline) > 0.009) {
                        val reverted = dao.getFixedBillById(bill.id)
                        if (reverted != null && !reverted.isPaid) {
                            dao.updateFixedBill(reverted.copy(amount = baseline))
                        }
                    }
                }
            }
        }
    }

    fun deleteFixedBill(bill: FixedBillEntity, cascadeFuture: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO) {
            rolloverEngine.rolloverMutex.withLock {
                dao.deleteFixedBill(bill)
                dao.deleteTransactionByLinkedBill(bill.id)

                val nowCal = Calendar.getInstance()
                val sysKey = nowCal.get(Calendar.YEAR) * 12 + nowCal.get(Calendar.MONTH)
                val sig = rolloverEngine.getBillSignature(bill)
                if ((bill.year * 12 + (bill.month - 1)) >= sysKey) {
                    securityManager.addSuppressedRolloverBillSignature(bill.year, bill.month, sig)
                }

                if (cascadeFuture) {
                    val allBills = dao.getAllFixedBills()
                    val futureBills = allBills.filter { candidate ->
                        !candidate.isPaid &&
                            (candidate.year > bill.year || (candidate.year == bill.year && candidate.month > bill.month)) &&
                            rolloverEngine.getBillSignature(candidate) == sig
                    }
                    futureBills.forEach { futureBill ->
                        dao.deleteFixedBill(futureBill)
                        dao.deleteTransactionByLinkedBill(futureBill.id)
                        if ((futureBill.year * 12 + (futureBill.month - 1)) >= sysKey) {
                            securityManager.addSuppressedRolloverBillSignature(futureBill.year, futureBill.month, sig)
                        }
                    }
                }
            }
        }
    }

    fun addAccount(
        name: String,
        startingBalance: Double,
        type: String = "Operating",
        minBalance: Double = 0.0,
        sortOrder: Int = 0
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val existingAccounts = dao.getAllAccountsDirect()
            val effectiveOrder = if (sortOrder == 0 && existingAccounts.isNotEmpty()) {
                existingAccounts.maxOf { it.sortOrder } + 1
            } else sortOrder

            dao.insertAccount(
                AccountEntity(
                    accountName = name.trim().uppercase(),
                    startingBalance = startingBalance,
                    accountType = type,
                    minBalance = minBalance,
                    isArchived = false,
                    sortOrder = effectiveOrder
                )
            )
        }
    }

    fun updateAccountDetails(
        oldName: String,
        newName: String,
        startingBalance: Double,
        accountType: String,
        minBalance: Double? = null,
        isArchived: Boolean? = null,
        sortOrder: Int? = null,
        onError: ((String) -> Unit)? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val existing = dao.getAccountByName(oldName)
                val resolvedMinBal = minBalance ?: existing?.minBalance ?: 0.0
                val resolvedArchived = isArchived ?: existing?.isArchived ?: false
                val resolvedSortOrder = sortOrder ?: existing?.sortOrder ?: 0

                dao.updateAccountAndCascade(
                    oldName = oldName,
                    newName = newName,
                    startingBalance = startingBalance,
                    accountType = accountType,
                    minBalance = resolvedMinBal,
                    isArchived = resolvedArchived,
                    sortOrder = resolvedSortOrder
                )
            } catch (e: IllegalStateException) {
                withContext(Dispatchers.Main) {
                    onError?.invoke(e.message ?: "Account name conflict.")
                }
            }
        }
    }

    fun archiveAccount(accountName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.archiveAccount(accountName)
        }
    }

    fun unarchiveAccount(accountName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.unarchiveAccount(accountName)
        }
    }

    fun reorderAccounts(orderedAccounts: List<AccountEntity>) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.reorderAccounts(orderedAccounts)
        }
    }

    fun deleteAccount(account: AccountEntity, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val txCount = dao.getTransactionCountForAccount(account.accountName)
            val billCount = dao.getLinkedBillCountForAccount(account.accountName)

            if (txCount > 0 || billCount > 0) {
                val reasons = mutableListOf<String>()
                if (txCount > 0) reasons.add("$txCount linked transactions")
                if (billCount > 0) reasons.add("$billCount scheduled bills")
                withContext(Dispatchers.Main) {
                    onResult(false, "Cannot delete account with ${reasons.joinToString(" and ")}. Archive it instead.")
                }
            } else {
                dao.deleteAccountSafely(account)
                withContext(Dispatchers.Main) {
                    onResult(true, "Account removed successfully.")
                }
            }
        }
    }

    sealed class RestoreOutcome {
        data object Success : RestoreOutcome()
        data object NeedsPassphrase : RestoreOutcome()
        data object WrongPassphrase : RestoreOutcome()
        data object NeedsMandatoryDob : RestoreOutcome()
        data object NeedsMandatoryPin : RestoreOutcome()
        data class Failure(val message: String) : RestoreOutcome()
    }

    private suspend fun exportJsonBackupToUri(
        context: Context,
        uri: Uri,
        passphrase: String? = null,
        keyMode: BackupKeyMode = BackupKeyMode.CUSTOM
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val currentProfile = dao.getUserProfileDirect() ?: userProfile.value
            val cleanPass = when (keyMode) {
                BackupKeyMode.DOB -> SecurityManager.normalizeDobString(passphrase?.takeIf { it.isNotBlank() } ?: currentProfile.dateOfBirth)
                BackupKeyMode.CUSTOM -> passphrase?.trim()?.takeIf { it.isNotEmpty() }
            } ?: return@withContext false

            val root = VaultBackupManager.buildFullBackupJson(dao, currentProfile)
            val plainJson = root.toString()
            val payload = VaultBackupManager.encryptBackupJson(plainJson, cleanPass, keyMode)

            val wrote = context.contentResolver.openOutputStream(uri)?.use { os ->
                os.write(payload.toByteArray(Charsets.UTF_8))
                os.flush()
                true
            } ?: false
            wrote
        } catch (e: Exception) {
            false
        }
    }

    private suspend fun restoreFromJsonUriDetailed(
        context: Context,
        uri: Uri,
        wipeExisting: Boolean = false,
        passphrase: String? = null,
        overrideDob: String? = null,
        newPin: String? = null
    ): RestoreOutcome = withContext(Dispatchers.IO) {
        try {
            val rawText = VaultBackupManager.readRawTextFromUri(context, uri)
                ?: return@withContext RestoreOutcome.Failure("Unable to read selected backup file.")

            when (val decodeResult = VaultBackupManager.inspectAndDecryptBackup(rawText, passphrase)) {
                is BackupDecodeResult.NeedsPassphrase -> RestoreOutcome.NeedsPassphrase
                is BackupDecodeResult.WrongPassphrase -> RestoreOutcome.WrongPassphrase
                is BackupDecodeResult.InvalidFormat -> RestoreOutcome.Failure(decodeResult.reason)
                is BackupDecodeResult.Success -> {
                    val baseProfile = dao.getUserProfileDirect() ?: userProfile.value
                    val snapshot = VaultBackupManager.parseBackupSnapshot(decodeResult.root, baseProfile)

                    val resolvedDobFormatted = overrideDob?.let { SecurityManager.formatDobDmyWithSlashes(it) }
                        ?: snapshot.userProfile?.dateOfBirth?.let { SecurityManager.formatDobDmyWithSlashes(it) }

                    // Hard guarantee: NEVER write the backup into Room until a valid Recovery DOB exists
                    if (resolvedDobFormatted == null) {
                        return@withContext RestoreOutcome.NeedsMandatoryDob
                    }

                    val cleanNewPin = newPin?.trim()?.takeIf { it.length in 4..6 && it.all(Char::isDigit) }
                    if (!securityManager.isPinSet() && cleanNewPin == null) {
                        return@withContext RestoreOutcome.NeedsMandatoryPin
                    }

                    val finalSnapshot = snapshot.copy(
                        userProfile = (snapshot.userProfile ?: baseProfile).copy(
                            id = 1,
                            dateOfBirth = resolvedDobFormatted,
                            isOnboardingCompleted = true
                        )
                    )
                    profileMutex.withLock {
                        dao.restoreVaultSnapshotAtomic(finalSnapshot, wipeExisting = wipeExisting)
                    }

                    securityManager.setRecoveryDob(resolvedDobFormatted)
                    if (cleanNewPin != null) {
                        securityManager.setPin(cleanNewPin)
                    }
                    finalSnapshot.userProfile?.let { restoredProfile ->
                        securityManager.setBiometricEnabled(restoredProfile.isBiometricEnabled)
                    }
                    isAppUnlocked.value = true
                    RestoreOutcome.Success
                }
            }
        } catch (e: Exception) {
            RestoreOutcome.Failure("Failed to restore backup snapshot.")
        }
    }

    private suspend fun updateMonthEndBannerIfEligible(nMonth: Int, nYear: Int) {
        val totalNextBills = dao.getFixedBillCount(nMonth, nYear)
        val totalNextBudgets = dao.getBudgetPlansForMonthDirect(nMonth, nYear).count { it.plannedAmount > 0.0 }
        val hasScheduledItems = totalNextBills > 0 || totalNextBudgets > 0

        if (hasScheduledItems && !securityManager.isRolloverBannerDismissed(nYear, nMonth)) {
            val monthName = MONTH_NAMES[nMonth - 1]
            rolloverBannerMessage.value = when {
                totalNextBills > 0 && totalNextBudgets > 0 ->
                    "$monthName: $totalNextBills AutoPay bills & $totalNextBudgets planned budgets ready."
                totalNextBills > 0 ->
                    "$monthName recurring bills ($totalNextBills) automatically scheduled."
                else ->
                    "$monthName planned budgets ($totalNextBudgets) automatically scheduled."
            }
            showRolloverBanner.value = true
        }
    }

    private suspend fun syncMonthRollover(targetMonth: Int, targetYear: Int): Pair<Int, Int> =
        rolloverEngine.syncMonthRollover(targetMonth, targetYear)

    private suspend fun syncInitializedFutureMonthsLocked(fromMonth: Int, fromYear: Int) {
        rolloverEngine.syncInitializedFutureMonthsLocked(fromMonth, fromYear) { nextMonth, nextYear ->
            updateMonthEndBannerIfEligible(nextMonth, nextYear)
        }
    }

    private fun calculateDailySparklinePoints(
        transactions: List<TransactionEntity>,
        month: Int,
        year: Int
    ): List<Float> {
        val daysInMonth = Calendar.getInstance().apply { set(year, month - 1, 1) }.getActualMaximum(Calendar.DAY_OF_MONTH)
        val dataMap = FloatArray(daysInMonth) { 0f }
        val calTx = Calendar.getInstance()

        transactions.filter { it.type == TransactionType.EXPENSE && !isCorporateOutlayTx(it) }.forEach { tx ->
            calTx.timeInMillis = tx.date
            val day = calTx.get(Calendar.DAY_OF_MONTH)
            if (day in 1..daysInMonth) {
                dataMap[day - 1] += tx.amount.toFloat()
            }
        }

        var runningTotal = 0f
        return dataMap.map { amt ->
            runningTotal += amt
            runningTotal
        }
    }

    private fun formatDateHeader(timestamp: Long): String =
        DomainMathAndDates.formatDateHeader(timestamp)

    // ========================================================================
    // Cashflow Digital Twin, Corporate Command Center & Payday Ritual Actions
    // ========================================================================

    fun updatePayCycleConfig(mode: PayCycleMode, variableBaseline: Double = 0.0) {
        viewModelScope.launch(Dispatchers.IO) {
            updateUserProfileLocked {
                it.copy(
                    payCycleType = mode.name,
                    variableIncomeBaseline = variableBaseline.coerceAtLeast(0.0)
                )
            }
        }
    }

    fun executePaydayRitual(
        toCommitments: Double,
        toFortress: Double,
        operatingAccount: String,
        commitmentsAccount: String,
        fortressAccount: String,
        extraSipOrDebtAmount: Double = 0.0,
        extraCategory: String = "Investments & Wealth",
        extraSubcategory: String = "Mutual Funds (MF)",
        extraTitle: String = "Payday Wealth Boost",
        extraType: TransactionType = TransactionType.ASSET
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            if (toCommitments > 0.0 && !operatingAccount.equals(commitmentsAccount, ignoreCase = true)) {
                insertTransactionDirect(
                    title = "Payday Ritual ➔ Commitments Bills",
                    amount = toCommitments,
                    category = "Transfer",
                    subcategory = TransferSubtype.BILL_FUNDING.name,
                    accountName = operatingAccount,
                    toAccountName = commitmentsAccount,
                    type = TransactionType.TRANSFER,
                    transferSubtype = TransferSubtype.BILL_FUNDING
                )
            }
            if (toFortress > 0.0 && !operatingAccount.equals(fortressAccount, ignoreCase = true)) {
                insertTransactionDirect(
                    title = "Payday Ritual ➔ Fortress Reserve",
                    amount = toFortress,
                    category = "Transfer",
                    subcategory = TransferSubtype.WEALTH_ALLOCATION.name,
                    accountName = operatingAccount,
                    toAccountName = fortressAccount,
                    type = TransactionType.TRANSFER,
                    transferSubtype = TransferSubtype.WEALTH_ALLOCATION
                )
            }
            if (extraSipOrDebtAmount > 0.0) {
                insertTransactionDirect(
                    title = extraTitle,
                    amount = extraSipOrDebtAmount,
                    category = extraCategory,
                    subcategory = extraSubcategory,
                    accountName = operatingAccount,
                    type = extraType
                )
            }
        }
    }

    fun saveCorporateClaim(claim: CorporateClaimEntity, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val savedId = dao.insertCorporateClaim(claim)
            withContext(Dispatchers.Main) {
                onSaved(savedId)
            }
        }
    }

    fun updateCorporateClaimStatus(
        claim: CorporateClaimEntity,
        newStatus: String,
        reimburseToAccountName: String? = null,
        claimTotalAmount: Double = 0.0
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val updated = when (newStatus.uppercase(Locale.ROOT)) {
                "SUBMITTED" -> claim.copy(status = "SUBMITTED", submittedAt = claim.submittedAt ?: now)
                "REIMBURSED" -> claim.copy(
                    status = "REIMBURSED",
                    submittedAt = claim.submittedAt ?: now,
                    reimbursedAt = claim.reimbursedAt ?: now
                )
                else -> claim.copy(status = "PENDING", submittedAt = null, reimbursedAt = null)
            }
            dao.updateCorporateClaim(updated)

            if (newStatus.equals("REIMBURSED", ignoreCase = true) && !reimburseToAccountName.isNullOrBlank() && claimTotalAmount > 0.0) {
                insertTransactionDirect(
                    title = "Claim Settled: ${claim.title}",
                    amount = claimTotalAmount,
                    category = "Reimbursements & Claims",
                    subcategory = "Expense Reimbursement Received",
                    accountName = reimburseToAccountName,
                    type = TransactionType.CORPORATE,
                    isSettled = true,
                    claimId = claim.id
                )
            }
        }
    }

    fun deleteCorporateClaim(claim: CorporateClaimEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.unassignTransactionsFromClaim(claim.id)
            dao.deleteCorporateClaim(claim)
        }
    }

    fun assignTransactionsToClaim(txIds: List<Long>, claimId: Long?) {
        if (txIds.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            dao.assignTransactionsToClaim(txIds, claimId)
        }
    }

    fun attachReceiptToTransaction(
        context: Context,
        txId: Long,
        sourceUri: Uri,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val appCtx = context.applicationContext
                val receiptsDir = File(appCtx.filesDir, "receipts").apply { mkdirs() }
                val rawBytes = appCtx.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                    ?: run {
                        withContext(Dispatchers.Main) { onResult(false, "Unable to read selected receipt image.") }
                        return@launch
                    }

                // Decode with downsampling & re-encode as compact JPEG in app-private storage
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
                var sampleSize = 1
                while (boundsOpts.outWidth / sampleSize > 1400 || boundsOpts.outHeight / sampleSize > 1400) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                    ?: run {
                        withContext(Dispatchers.Main) { onResult(false, "Selected file is not a supported image.") }
                        return@launch
                    }

                val existingTx = dao.getTransactionById(txId)
                existingTx?.receiptUri?.let { oldPath -> runCatching { File(oldPath).delete() } }

                val outFile = File(receiptsDir, "rcpt_${txId}_${System.currentTimeMillis()}.jpg")
                FileOutputStream(outFile).use { fos ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                    fos.flush()
                }
                bmp.recycle()

                dao.updateTransactionReceiptUri(txId, outFile.absolutePath)
                withContext(Dispatchers.Main) { onResult(true, "Receipt attached privately to transaction.") }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { onResult(false, e.localizedMessage ?: "Failed to attach receipt.") }
            }
        }
    }

    fun removeTransactionReceipt(txId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val existing = dao.getTransactionById(txId)
            existing?.receiptUri?.let { oldPath -> runCatching { File(oldPath).delete() } }
            dao.updateTransactionReceiptUri(txId, null)
        }
    }
}

private data class Tuple4<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
private data class Tuple5<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)
