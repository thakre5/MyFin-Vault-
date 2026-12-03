package com.example.myfin.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myfin.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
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
    val spentAmount: Double get() = actualAmount
    val budgetedAmount: Double get() = plannedAmount
    val averageSpent: Double get() = averageMonthlySpend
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
) {
    val toFortress: Double get() = totalToFortress
    val remainingOperating: Double get() = toOperating
}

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

typealias MonthDataSummary = YearlyMonthData
typealias MonthlyMetrics = DashboardMetrics
typealias CategoryProgressItem = CategoryPerformance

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
) {
    val totalAssetAllocated: Double get() = actualAssets
    val personalBurn: Double get() = lifestyleExpenses
    val netSaved: Double get() = netSavedBeforeInvest
}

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
    val categoryBreakdowns: List<CategoryPerformance> get() = categories
    val accountList: List<String> get() = frequentAccounts.ifEmpty { activeAccounts.map { it.accountName } }
    val subcategories: List<SubcategoryEntity> get() = frequentSubcategories.ifEmpty { masterSubcategories }
    val monthEndSweepPlan: MonthEndSweepPlan? get() = monthEndSweepSuggestion
}

data class YearlyUiState(
    val selectedYear: Int = Calendar.getInstance().get(Calendar.YEAR),
    val monthlyRollups: List<MonthlySummary> = emptyList(),
    val categoryRollups: List<YearlyCategoryRollup> = emptyList(),
    val totalYearlyIncome: Double = 0.0,
    val totalYearlyExpense: Double = 0.0,
    val totalYearlyAssets: Double = 0.0,
    val annualNetSurplus: Double = 0.0,
    val yearlyMonths: List<YearlyMonthData> = emptyList(),
    val multiYearAssets: List<MultiYearAssetMetric> = emptyList(),
    val assetWealthMetrics: AssetWealthMetrics = AssetWealthMetrics(),
    val reimbursementStatus: ReimbursementStatus = ReimbursementStatus(),
    val annualLifestyleExpenses: Double = 0.0,
    val annualPersonalIncome: Double = 0.0,
    val allYearTransactions: List<TransactionEntity> = emptyList()
) {
    val totalAnnualIncome: Double get() = totalYearlyIncome
    val totalAnnualExpense: Double get() = totalYearlyExpense
    val netAnnualSavings: Double get() = annualNetSurplus
    val monthlySummaries: List<MonthlySummary> get() = monthlyRollups
    val yearlyMonthsData: List<YearlyMonthData> get() = yearlyMonths
}

data class FilterCriteria(
    val query: String = "",
    val type: TransactionType? = null,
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
    private val activeCalendarCycle = MutableStateFlow(lastObservedSystemYear to lastObservedSystemMonth)

    val currentYear = MutableStateFlow(lastObservedSystemYear)
    val currentMonth = MutableStateFlow(lastObservedSystemMonth)
    val filterCriteria = MutableStateFlow(FilterCriteria())
    val isAppUnlocked = MutableStateFlow(false)

    val showRolloverBanner = MutableStateFlow(false)
    val rolloverBannerMessage = MutableStateFlow("")
    private val handoverBannerDismissVersion = MutableStateFlow(0)

    private val _isDiscreetMode = MutableStateFlow(securityManager.isDiscreetModeEnabled())
    val isDiscreetMode: StateFlow<Boolean> = _isDiscreetMode.asStateFlow()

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

    val allTransactionsFlow: StateFlow<List<TransactionEntity>> = dao.getAllTransactionsFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentCalendarMonthFixedBills: StateFlow<List<FixedBillEntity>> =
        activeCalendarCycle.flatMapLatest { (sysY, sysM) ->
            dao.getFixedBillsForMonth(sysM, sysY)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun onAppForegrounded() {
        val nowCal = Calendar.getInstance()
        val sysYear = nowCal.get(Calendar.YEAR)
        val sysMonth = nowCal.get(Calendar.MONTH) + 1
        if (sysYear != lastObservedSystemYear || sysMonth != lastObservedSystemMonth) {
            val wasViewingOldCurrentMonth =
                currentYear.value == lastObservedSystemYear && currentMonth.value == lastObservedSystemMonth
            lastObservedSystemYear = sysYear
            lastObservedSystemMonth = sysMonth
            activeCalendarCycle.value = sysYear to sysMonth
            if (wasViewingOldCurrentMonth) {
                currentYear.value = sysYear
                currentMonth.value = sysMonth
            }
            handoverBannerDismissVersion.value += 1
        }
        viewModelScope.launch(Dispatchers.IO) {
            syncMonthRollover(currentMonth.value, currentYear.value)
            checkAndExecuteMonthEndAutoRollover()
        }
    }

    fun setDiscreetMode(enabled: Boolean) {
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

    private val rolloverMutex = Mutex()
    private val _isProfileLoaded = MutableStateFlow(false)
    val isProfileLoaded: StateFlow<Boolean> = _isProfileLoaded.asStateFlow()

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
            checkAndExecuteMonthEndAutoRollover()
        }
    }

    private fun resolveFriendLoanName(tx: TransactionEntity): String {
        var clean = tx.title.trim()
        val prefixes = listOf(
            "loan payback from", "loan payback -", "loan payback:", "loan payback",
            "payback from", "payback -", "payback:", "loan to", "lent to",
            "personal loans (friends & family)", "loan paybacks received",
            "npa / bad debt write-off", "npa write-off"
        )
        for (prefix in prefixes) {
            if (clean.startsWith(prefix, ignoreCase = true)) {
                clean = clean.removeRange(0, prefix.length).trim(' ', '-', ':', '(', ')')
            }
        }
        return if (clean.isBlank() || clean.equals("General", ignoreCase = true)) {
            "General Friend Loans"
        } else {
            clean
        }
    }

    val debtHoldings: StateFlow<List<DebtHoldingUiModel>> = combine(
        dao.getAllDebts(),
        allTransactionsFlow
    ) { debts, allTxs ->
        val activeDebts = debts.filter { !it.isArchived }
        val debtsBySubcat = activeDebts
            .filter { !it.linkedSubcategory.isNullOrBlank() }
            .groupBy { it.linkedSubcategory!!.trim().lowercase(Locale.ROOT) }

        val linkedPaidByDebtId = mutableMapOf<Long, Double>()
        val debtPaymentTxs = allTxs.filter {
            it.type == TransactionType.EXPENSE &&
                it.category.equals("Debt & Financial Obligations", ignoreCase = true)
        }

        debtPaymentTxs.forEach { tx ->
            val subKey = tx.subcategory.trim().lowercase(Locale.ROOT)
            val cleanTitle = tx.title.trim()
            val candidates = debtsBySubcat[subKey].orEmpty()
            val matched = candidates.firstOrNull { d ->
                val dName = d.name.trim()
                cleanTitle.equals(dName, ignoreCase = true) ||
                    (dName.isNotBlank() && cleanTitle.contains(dName, ignoreCase = true))
            } ?: if (candidates.size == 1 && (cleanTitle.isBlank() || cleanTitle.equals(tx.subcategory.trim(), ignoreCase = true))) {
                candidates.first()
            } else {
                activeDebts.firstOrNull { d ->
                    val dName = d.name.trim()
                    dName.isNotBlank() && cleanTitle.equals(dName, ignoreCase = true)
                }
            }
            if (matched != null) {
                linkedPaidByDebtId[matched.id] = (linkedPaidByDebtId[matched.id] ?: 0.0) + tx.amount
            }
        }

        debts.map { debt ->
            DebtHoldingUiModel(
                entity = debt,
                linkedPaidTotal = linkedPaidByDebtId[debt.id] ?: 0.0
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val friendLoansState: StateFlow<Pair<Double, List<FriendLoanPersonUiModel>>> = combine(
        allTransactionsFlow,
        userProfile
    ) { allTxs, profile ->
        val byPerson = linkedMapOf<String, MutableList<TransactionEntity>>()
        allTxs.filter { isLoanGivenTx(it) || isLoanRepaymentTx(it) || isNpaWriteOffTx(it) }.forEach { tx ->
            val personName = resolveFriendLoanName(tx)
            val key = personName.lowercase(Locale.ROOT)
            byPerson.getOrPut(key) { mutableListOf() }.add(tx)
        }

        val openingKey = "opening friend loans (pre-myfin)"
        val openingBucketTxs = byPerson.remove(openingKey).orEmpty()

        val personModels = mutableListOf<FriendLoanPersonUiModel>()
        var extraOffsetAgainstOpening = 0.0

        byPerson.values.mapTo(personModels) { txs ->
            val displayName = txs.firstOrNull { isLoanGivenTx(it) }?.let(::resolveFriendLoanName)
                ?: resolveFriendLoanName(txs.first())
            val lent = txs.filter(isLoanGivenTx).sumOf { it.amount }
            val repaid = txs.filter(isLoanRepaymentTx).sumOf { it.amount }
            val npa = txs.filter(isNpaWriteOffTx).sumOf { it.amount }
            val lastDate = txs.maxOfOrNull { it.date } ?: 0L
            // Repayments / NPAs exceeding post-MyFin lending reduce the pre-MyFin opening receivable bucket
            val excessSettled = ((repaid + npa) - lent).coerceAtLeast(0.0)
            if (profile.initialFriendLoansReceivable > 0.0 && excessSettled > 0.0) {
                extraOffsetAgainstOpening += excessSettled
            }
            FriendLoanPersonUiModel(
                name = displayName,
                totalLent = lent,
                totalRepaid = repaid,
                totalNpa = npa,
                lastDateMillis = lastDate
            )
        }

        if (profile.initialFriendLoansReceivable > 0.0 || openingBucketTxs.isNotEmpty()) {
            val openingRepaid = openingBucketTxs.filter(isLoanRepaymentTx).sumOf { it.amount } + extraOffsetAgainstOpening
            val openingNpa = openingBucketTxs.filter(isNpaWriteOffTx).sumOf { it.amount }
            val openingLent = profile.initialFriendLoansReceivable + openingBucketTxs.filter(isLoanGivenTx).sumOf { it.amount }
            val openingLastDate = openingBucketTxs.maxOfOrNull { it.date } ?: 0L
            personModels.add(
                0,
                FriendLoanPersonUiModel(
                    name = "Opening Friend Loans (Pre-MyFin)",
                    totalLent = openingLent,
                    totalRepaid = openingRepaid.coerceAtMost(openingLent),
                    totalNpa = openingNpa,
                    lastDateMillis = openingLastDate,
                    isOpeningBalance = true
                )
            )
        }

        val totalLentAll = allTxs.filter(isLoanGivenTx).sumOf { it.amount } + profile.initialFriendLoansReceivable
        val totalRepaidAll = allTxs.filter(isLoanRepaymentTx).sumOf { it.amount }
        val totalNpaAll = allTxs.filter(isNpaWriteOffTx).sumOf { it.amount }
        val totalCollectible = (totalLentAll - totalRepaidAll - totalNpaAll).coerceAtLeast(0.0)

        val sortedModels = personModels.sortedWith(
            compareByDescending<FriendLoanPersonUiModel> { it.pendingAmount }
                .thenByDescending { it.lastDateMillis }
        )
        totalCollectible to sortedModels
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0 to emptyList())

    val monthlyUiState = combine(
        currentMonth, currentYear, filterCriteria, userProfile
    ) { month, year, filter, profile ->
        Tuple4(month, year, filter, profile)
    }.flatMapLatest { (month, year, filter, profile) ->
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
            val actualAssets = regularTxs.filter { it.type == TransactionType.ASSET && !TransactionClassifier.isNpaWriteOff(it) }.sumOf { it.amount }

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

            val actualSavingsAndInvestments = regularTxs.filter(isGenuineSavingsOrAssetTx).sumOf { it.amount }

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

            val pendingNonAssetFixedCommitments = allFixedCommitments.filter {
                !it.isPaid && it.type != TransactionType.ASSET
            }.sumOf { it.amount }
            val pendingAssetFixedBills = allFixedCommitments.filter {
                !it.isPaid && it.type == TransactionType.ASSET
            }.sumOf { it.amount }

            val pendingAssetCommitment = max(
                pendingAssetFixedBills,
                (plannedAssets - actualSavingsAndInvestments).coerceAtLeast(0.0)
            )
            val totalPendingCommitments = pendingNonAssetFixedCommitments + pendingAssetCommitment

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
                    val nextPaydayCal = Calendar.getInstance().apply {
                        timeInMillis = todayMidnight.timeInMillis
                        set(Calendar.DAY_OF_MONTH, 1)
                        add(Calendar.MONTH, 1)
                        val maxDayNextMonth = getActualMaximum(Calendar.DAY_OF_MONTH)
                        set(Calendar.DAY_OF_MONTH, min(dynamicSalaryDay, maxDayNextMonth))
                    }
                    val diffMillis = nextPaydayCal.timeInMillis - todayMidnight.timeInMillis
                    daysUntilUpcomingSalary = max(1L, diffMillis / (24 * 60 * 60 * 1000L)).toInt()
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

            val pendingFixedBills = allFixedCommitments.filter { bill ->
                !bill.isPaid &&
                bill.type != TransactionType.INCOME &&
                !(bill.type == TransactionType.CORPORATE && bill.category.equals("Reimbursements & Claims", ignoreCase = true))
            }.sumOf { it.amount }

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
                val accBills = fixedBills.filter { bill ->
                    !bill.isPaid &&
                    bill.type != TransactionType.INCOME &&
                    !(bill.type == TransactionType.CORPORATE && bill.category.equals("Reimbursements & Claims", ignoreCase = true)) &&
                    bill.accountName.equals(acc.accountName, ignoreCase = true)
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
                .sumOf { it.currentBalance }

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

            val filtered = transactions.filter { tx ->
                val matchesQuery = filter.query.isBlank() ||
                        tx.title.contains(filter.query, ignoreCase = true) ||
                        tx.category.contains(filter.query, ignoreCase = true) ||
                        tx.subcategory.contains(filter.query, ignoreCase = true)
                val matchesType = filter.type == null || tx.type == filter.type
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

            val grouped = filtered.groupBy { formatDateHeader(it.date) }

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
                groupedTransactions = grouped,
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
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MonthlyUiState())

    val category3MonthAverages = monthlyUiState
        .map { it.category3MonthAverages }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    // ========================================================================
    // Phase 2: Unified Investments, Goals, Corporate Claim Matcher & Variance
    // ========================================================================

    val unsettledCorporateOutlays: StateFlow<List<TransactionEntity>> =
        dao.getUnsettledCorporateOutlays()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val unifiedInvestmentsState: StateFlow<Pair<List<InvestmentHoldingUiModel>, List<UnlinkedLedgerAssetUiModel>>> =
        combine(
            dao.getAllInvestments(),
            dao.getTotalAssetSpendBySubcategory(),
            allTransactionsFlow
        ) { investments, _, allTxs ->
            val genuineAssetTxs = allTxs.filter(isGenuineSavingsOrAssetTx)
            val activeInvestments = investments.filter { !it.isArchived }

            val holdingsBySubcat = activeInvestments
                .filter { !it.linkedSubcategory.isNullOrBlank() }
                .groupBy { it.linkedSubcategory!!.trim().lowercase(Locale.ROOT) }

            val linkedSumsByInvId = mutableMapOf<Long, Double>()
            val unlinkedTxs = mutableListOf<TransactionEntity>()

            genuineAssetTxs.forEach { tx ->
                val subKey = tx.subcategory.trim().lowercase(Locale.ROOT)
                val groupName = resolveAssetGroupName(tx)
                val candidates = holdingsBySubcat[subKey].orEmpty()

                val matchedInv = candidates.firstOrNull { inv ->
                    inv.name.trim().equals(groupName, ignoreCase = true)
                } ?: if (candidates.size == 1 && tx.title.trim().equals(tx.subcategory.trim(), ignoreCase = true)) {
                    candidates.first()
                } else null

                if (matchedInv != null) {
                    linkedSumsByInvId[matchedInv.id] = (linkedSumsByInvId[matchedInv.id] ?: 0.0) + tx.amount
                } else {
                    unlinkedTxs.add(tx)
                }
            }

            val holdingModels = investments.map { inv ->
                InvestmentHoldingUiModel(
                    entity = inv,
                    linkedSipTotal = linkedSumsByInvId[inv.id] ?: 0.0
                )
            }

            val unlinkedModels = unlinkedTxs
                .groupBy { tx ->
                    val subKey = tx.subcategory.trim().lowercase(Locale.ROOT)
                    val nameKey = resolveAssetGroupName(tx).lowercase(Locale.ROOT)
                    "$subKey:::$nameKey"
                }
                .mapNotNull { (key, txs) ->
                    val total = txs.sumOf { it.amount }
                    if (total <= 0.0) return@mapNotNull null
                    val latest = txs.maxByOrNull { it.date } ?: txs.first()
                    val displayName = resolveAssetGroupName(latest)
                    val subcat = latest.subcategory.trim().ifBlank { latest.category.trim() }
                    UnlinkedLedgerAssetUiModel(
                        key = key,
                        displayName = displayName,
                        subcategory = subcat,
                        category = latest.category.trim(),
                        inferredAssetClass = inferAssetClass(subcat, displayName),
                        totalInvested = total,
                        transactionCount = txs.size,
                        lastInvestedDate = latest.date
                    )
                }
                .sortedByDescending { it.totalInvested }

            holdingModels to unlinkedModels
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList<InvestmentHoldingUiModel>() to emptyList())

    val investmentHoldings: StateFlow<List<InvestmentHoldingUiModel>> = unifiedInvestmentsState
        .map { it.first }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unlinkedLedgerAssets: StateFlow<List<UnlinkedLedgerAssetUiModel>> = unifiedInvestmentsState
        .map { it.second }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val goalProgressList: StateFlow<List<GoalProgressUiModel>> = combine(
        dao.getAllGoals(),
        dao.getActiveAccountBalances(),
        investmentHoldings
    ) { goals, activeAccounts, holdings ->
        val nowMillis = System.currentTimeMillis()
        val millisPerMonth = 30.4375 * 24 * 60 * 60 * 1000.0

        goals.map { goal ->
            val accountSynced = goal.linkedAccountName?.let { accName ->
                activeAccounts.firstOrNull { it.accountName.equals(accName, ignoreCase = true) }?.currentBalance
            } ?: 0.0
            val investmentSynced = goal.linkedInvestmentId?.let { invId ->
                holdings.firstOrNull { it.entity.id == invId }?.currentValue
            } ?: 0.0

            val diffMonths = ((goal.targetDateMillis - nowMillis) / millisPerMonth).toInt().coerceAtLeast(1)
            GoalProgressUiModel(
                entity = goal,
                syncedAmount = accountSynced + investmentSynced,
                monthsRemaining = diffMonths
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val yearlyUiState = combine(
        currentYear,
        dao.getAccountBalances(),
        userProfile,
        combine(investmentHoldings, debtHoldings) { holdings, debts -> holdings to debts }
    ) { year, accounts, profile, holdingsDebts ->
        Tuple4(year, accounts, profile, holdingsDebts)
    }.flatMapLatest { (year, allAccounts, profile, holdingsDebts) ->
        val (holdings, debts) = holdingsDebts
        combine(
            dao.getYearlySummary(year),
            dao.getYearlyCategoryBreakdown(year),
            allTransactionsFlow
        ) { rollups, categoryRollups, allTransactions ->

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
                val ast = monthTxs.filter { it.type == TransactionType.ASSET }.sumOf { it.amount }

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
                    assets = ast,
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
            val totalAssets = allYearTransactions.filter { it.type == TransactionType.ASSET }.sumOf { it.amount }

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
            val annualGenuineAssets = allYearTransactions.filter(isGenuineSavingsOrAssetTx).sumOf { it.amount }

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
                annualNetSurplus = annualNetSurplus,
                yearlyMonths = yearlyMonths,
                multiYearAssets = multiYearAssetList,
                assetWealthMetrics = wealthMetrics,
                reimbursementStatus = annualReimbursementStatus,
                annualLifestyleExpenses = annualLifestyleExpenses,
                annualPersonalIncome = annualPersonalIncome,
                allYearTransactions = allYearTransactions
            )
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), YearlyUiState())

    val averageMonthlySpend = combine(yearlyUiState, monthlyUiState) { yearly, monthly ->
        val nowCal = Calendar.getInstance()
        val currentSysYear = nowCal.get(Calendar.YEAR)
        val currentSysMonth = nowCal.get(Calendar.MONTH) + 1

        val completedHistoricalMonths = yearly.yearlyMonthsData.filter { monthData ->
            val isPastCompletedMonth = (yearly.selectedYear < currentSysYear) ||
                    (yearly.selectedYear == currentSysYear && monthData.monthIndex < currentSysMonth)
            isPastCompletedMonth && monthData.lifestyleExpenses > 0
        }

        if (completedHistoricalMonths.isNotEmpty()) {
            completedHistoricalMonths.map { it.lifestyleExpenses }.average()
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
            dao.getMerchantSuggestions(trimmed, type)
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

    fun markCorporateOutlaysSettled(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            dao.setTransactionsSettledBatch(ids, isSettled = true)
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
                currentProfile = currentProfile.copy(id = 1, dateOfBirth = formattedOverrideDob)
                dao.saveUserProfile(currentProfile)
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
                val saved = securityManager.setAutoBackupKey(useDob = false, customKey = customKey)
                if (!saved) {
                    withContext(Dispatchers.Main) {
                        onResult?.invoke(false, "Custom Restore Key must be at least 6 characters.")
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
            val current = dao.getUserProfileDirect() ?: userProfile.value
            dao.saveUserProfile(current.copy(id = 1, dateOfBirth = formattedDob))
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
            dao.insertGoal(goal)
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
            dao.insertGoal(goal.copy(linkedInvestmentId = insertedInvId))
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
            val current = dao.getUserProfileDirect() ?: userProfile.value
            dao.saveUserProfile(
                current.copy(
                    id = 1,
                    initialFriendLoansReceivable = amount.coerceAtLeast(0.0)
                )
            )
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

    fun setYearlySelectedYear(year: Int) {
        selectYear(year)
    }

    fun updateSearchQuery(query: String) {
        filterCriteria.value = filterCriteria.value.copy(query = query)
    }

    fun updateFilter(
        type: TransactionType?,
        account: String,
        start: Long?,
        end: Long?,
        category: String = filterCriteria.value.category,
        minAmount: Double? = filterCriteria.value.minAmount,
        maxAmount: Double? = filterCriteria.value.maxAmount
    ) {
        filterCriteria.value = filterCriteria.value.copy(
            type = type,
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
    }

    fun saveUserProfile(profile: UserProfile, syncBaseSalaryAutoPay: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            val previousProfile = dao.getUserProfileDirect()
            val cleanProfile = profile.copy(id = 1)
            dao.saveUserProfile(cleanProfile)

            val incomeChanged = previousProfile != null &&
                abs(previousProfile.baseMonthlyIncome - cleanProfile.baseMonthlyIncome) > 0.009
            if (cleanProfile.baseMonthlyIncome > 0.0 && (syncBaseSalaryAutoPay || incomeChanged)) {
                syncBaseSalaryFixedBill(cleanProfile.baseMonthlyIncome)
            }
        }
    }

    private suspend fun syncBaseSalaryFixedBill(salaryAmount: Double) {
        if (salaryAmount <= 0.0) return
        rolloverMutex.withLock {
            val nowCal = Calendar.getInstance()
            val sysMonth = nowCal.get(Calendar.MONTH) + 1
            val sysYear = nowCal.get(Calendar.YEAR)
            val sysKey = sysYear * 12 + (sysMonth - 1)
            val selectedKey = currentYear.value * 12 + (currentMonth.value - 1)

            val allBills = dao.getAllFixedBills()
            val baseSalaryBills = allBills.filter(TransactionClassifier::isBaseSalary)

            baseSalaryBills.filter { bill ->
                !bill.isPaid && (bill.year * 12 + (bill.month - 1)) >= sysKey
            }.forEach { bill ->
                if (abs(bill.amount - salaryAmount) > 0.009) {
                    dao.updateFixedBill(bill.copy(amount = salaryAmount))
                }
                clearRolloverSuppressionForBill(bill)
            }

            val futureBillKeys = allBills.map { it.year * 12 + (it.month - 1) }.filter { it > sysKey }
            val futurePlanKeys = dao.getAllBudgetPlans().map { it.year * 12 + (it.month - 1) }.filter { it > sysKey }
            val targetKeys = buildSet {
                add(sysKey)
                if (selectedKey >= sysKey) add(selectedKey)
                addAll(futureBillKeys)
                addAll(futurePlanKeys)
            }

            val monthsMissingSalaryBill = targetKeys.sorted().filter { key ->
                val m = (key % 12) + 1
                val y = key / 12
                baseSalaryBills.none { it.month == m && it.year == y }
            }
            if (monthsMissingSalaryBill.isEmpty()) return@withLock

            val templateBill = baseSalaryBills.maxByOrNull { it.year * 12 + (it.month - 1) }
            val matchedSubcategory = dao.getAllSubcategoriesDirect()
                .firstOrNull { sub ->
                    TransactionClassifier.isBaseSalary(
                        type = sub.type,
                        category = sub.parentCategory,
                        subcategory = sub.name
                    )
                }?.name
                ?: templateBill?.subcategory
                ?: TransactionClassifier.BASE_SALARY_SUBCATEGORY

            val activeAccounts = dao.getAllAccountsDirect().filter { !it.isArchived }
            val preferredAccount = templateBill?.accountName?.takeIf { accName ->
                activeAccounts.any { it.accountName.equals(accName, ignoreCase = true) }
            } ?: activeAccounts.firstOrNull { it.accountType.equals("Operating", ignoreCase = true) }?.accountName
                ?: activeAccounts.firstOrNull()?.accountName
                ?: "PRIMARY BANK"

            val latestSalaryTx = dao.getAllTransactions()
                .filter(TransactionClassifier::isBaseSalary)
                .maxByOrNull { it.date }
            val preferredDueDay = templateBill?.dueDay ?: latestSalaryTx?.let { tx ->
                Calendar.getInstance().apply { timeInMillis = tx.date }.get(Calendar.DAY_OF_MONTH)
            } ?: 1

            val title = templateBill?.title?.takeIf { it.isNotBlank() } ?: "Monthly Salary"

            monthsMissingSalaryBill.forEach { key ->
                val m = (key % 12) + 1
                val y = key / 12
                val bill = FixedBillEntity(
                    title = title,
                    amount = salaryAmount,
                    category = TransactionClassifier.SALARY_CATEGORY,
                    subcategory = matchedSubcategory,
                    accountName = preferredAccount,
                    toAccountName = null,
                    type = TransactionType.INCOME,
                    isPaid = false,
                    dueDay = preferredDueDay,
                    month = m,
                    year = y
                )
                dao.insertFixedBill(bill)
                clearRolloverSuppressionForBill(bill)
            }
        }
    }

    fun finalizeOnboardingProfile(
        displayName: String,
        email: String,
        dob: String,
        currencySymbol: String,
        vaultMode: String,
        masterPin: String,
        isBiometricEnabled: Boolean
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val nowCal = Calendar.getInstance()
            securityManager.setPin(masterPin)
            if (dob.isNotBlank()) {
                securityManager.setRecoveryDob(dob)
            }
            securityManager.setBiometricEnabled(isBiometricEnabled)
            val profile = UserProfile(
                id = 1,
                displayName = displayName.trim().ifEmpty { "Vault User" },
                email = email.trim(),
                dateOfBirth = dob.trim(),
                currencySymbol = currencySymbol,
                vaultMode = vaultMode,
                isBiometricEnabled = isBiometricEnabled,
                isScreenCaptureAllowed = false,
                isOnboardingCompleted = true,
                taxonomyGraceMonth = nowCal.get(Calendar.MONTH) + 1,
                taxonomyGraceYear = nowCal.get(Calendar.YEAR)
            )
            dao.saveUserProfile(profile)
            isAppUnlocked.value = true
        }
    }

    fun updateVaultMode(mode: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = dao.getUserProfileDirect() ?: userProfile.value
            dao.saveUserProfile(current.copy(id = 1, vaultMode = mode))
        }
    }

    fun setMasterPin(pin: String, recoveryDob: String) {
        securityManager.setPin(pin)
        securityManager.setRecoveryDob(recoveryDob)
    }

    fun savePin(pin: String) {
        securityManager.setPin(pin)
    }

    fun saveMasterPin(pin: String) {
        securityManager.setPin(pin)
    }

    fun updateProfileImageUri(uriString: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = dao.getUserProfileDirect() ?: userProfile.value
            dao.saveUserProfile(current.copy(id = 1, profileImageUri = uriString))
        }
    }

    fun updateCoverImageUri(uriString: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = dao.getUserProfileDirect() ?: userProfile.value
            dao.saveUserProfile(current.copy(id = 1, coverImageUri = uriString))
        }
    }

    fun updateDisplayName(name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = dao.getUserProfileDirect() ?: userProfile.value
            dao.saveUserProfile(current.copy(id = 1, displayName = name))
        }
    }

    fun updateEmail(email: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = dao.getUserProfileDirect() ?: userProfile.value
            dao.saveUserProfile(current.copy(id = 1, email = email.trim()))
        }
    }

    fun updateDateOfBirth(dob: String) {
        viewModelScope.launch(Dispatchers.IO) {
            securityManager.setRecoveryDob(dob)
            val current = dao.getUserProfileDirect() ?: userProfile.value
            dao.saveUserProfile(current.copy(id = 1, dateOfBirth = dob.trim()))
        }
    }

    fun updateCurrencySymbol(symbol: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = dao.getUserProfileDirect() ?: userProfile.value
            dao.saveUserProfile(current.copy(id = 1, currencySymbol = symbol))
        }
    }

    fun updateFortressSweepThreshold(threshold: Double) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = dao.getUserProfileDirect() ?: userProfile.value
            dao.saveUserProfile(current.copy(id = 1, fortressSweepThreshold = threshold))
        }
    }

    fun updateFortressEmergencyMonths(months: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = dao.getUserProfileDirect() ?: userProfile.value
            dao.saveUserProfile(
                current.copy(
                    id = 1,
                    fortressEmergencyMonths = months,
                    fortressManualTarget = 0.0
                )
            )
        }
    }

    fun updateFortressManualTarget(target: Double) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = dao.getUserProfileDirect() ?: userProfile.value
            dao.saveUserProfile(current.copy(id = 1, fortressManualTarget = target))
        }
    }

    fun updateFortressTarget(months: Int, manualTarget: Double = 0.0) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = dao.getUserProfileDirect() ?: userProfile.value
            dao.saveUserProfile(
                current.copy(
                    id = 1,
                    fortressEmergencyMonths = months,
                    fortressManualTarget = manualTarget
                )
            )
        }
    }

    fun updateFortressThreshold(newThreshold: Double) {
        updateFortressSweepThreshold(newThreshold)
    }

    fun updateOpeningCorporateFloat(initialClaim: Double, initialAdvance: Double) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = dao.getUserProfileDirect() ?: userProfile.value
            dao.saveUserProfile(
                current.copy(
                    id = 1,
                    initialReimbursementClaim = initialClaim.coerceAtLeast(0.0),
                    initialCompanyAdvance = initialAdvance.coerceAtLeast(0.0)
                )
            )
        }
    }

    fun updateBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            securityManager.setBiometricEnabled(enabled)
            val current = dao.getUserProfileDirect() ?: userProfile.value
            dao.saveUserProfile(current.copy(id = 1, isBiometricEnabled = enabled))
        }
    }

    fun updateScreenCaptureAllowed(allowed: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = dao.getUserProfileDirect() ?: userProfile.value
            dao.saveUserProfile(current.copy(id = 1, isScreenCaptureAllowed = allowed))
        }
    }

    fun updateReminderSettings(context: Context, enabled: Boolean, hour: Int, minute: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = dao.getUserProfileDirect() ?: userProfile.value
            dao.saveUserProfile(
                current.copy(
                    id = 1,
                    isAutoPayReminderEnabled = enabled,
                    reminderEnabled = enabled,
                    reminderHour = hour,
                    reminderMinute = minute
                )
            )
            if (enabled) {
                ReminderScheduler.scheduleDailyReminder(context.applicationContext, hour, minute)
            } else {
                ReminderScheduler.cancelReminder(context.applicationContext)
            }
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
            dao.completeOnboardingAtomic(stampedProfile, accounts, fixedBills, debts, investments)
            isAppUnlocked.value = true
            withContext(Dispatchers.Main) {
                onComplete()
            }
        }
    }

    fun completeOnboarding(
        displayName: String,
        dob: String,
        baseIncome: Double,
        fortressSweepThreshold: Double = 0.0,
        fortressEmergencyMonths: Int = 6,
        masterPin: String,
        isBiometricEnabled: Boolean,
        vaultMode: String = "3-VAULT"
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val nowCal = Calendar.getInstance()
            securityManager.setPin(masterPin)
            securityManager.setRecoveryDob(dob)
            securityManager.setBiometricEnabled(isBiometricEnabled)
            val profile = UserProfile(
                id = 1,
                displayName = displayName,
                dateOfBirth = dob,
                baseMonthlyIncome = baseIncome,
                fortressSweepThreshold = fortressSweepThreshold,
                fortressEmergencyMonths = fortressEmergencyMonths,
                isOnboardingCompleted = true,
                isBiometricEnabled = isBiometricEnabled,
                vaultMode = vaultMode,
                taxonomyGraceMonth = nowCal.get(Calendar.MONTH) + 1,
                taxonomyGraceYear = nowCal.get(Calendar.YEAR)
            )
            dao.saveUserProfile(profile)
            isAppUnlocked.value = true
        }
    }

    fun replaceAllAccounts(accounts: List<AccountEntity>) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.clearAllAccounts()
            dao.insertAccounts(accounts)
        }
    }

    fun adjustAccountBalance(accountName: String, targetBalance: Double) {
        viewModelScope.launch(Dispatchers.IO) {
            val existing = dao.getAccountByName(accountName)
            val balances = dao.getAccountBalances().first()
            val currentBal = balances.find { it.accountName.equals(accountName, ignoreCase = true) }?.currentBalance ?: 0.0
            val diff = targetBalance - currentBal
            if (abs(diff) >= 0.01) {
                val txType = if (diff > 0.0) TransactionType.INCOME else TransactionType.EXPENSE
                val cal = Calendar.getInstance()
                dao.insertTransaction(
                    TransactionEntity(
                        title = "Balance Adjustment",
                        amount = abs(diff),
                        category = "General",
                        subcategory = existing?.accountType ?: "Adjustment",
                        accountName = accountName,
                        type = txType,
                        date = System.currentTimeMillis(),
                        month = cal.get(Calendar.MONTH) + 1,
                        year = cal.get(Calendar.YEAR)
                    )
                )
            }
        }
    }

    fun restoreVaultFromUri(
        context: Context,
        uri: Uri,
        passphrase: String? = null,
        overrideDob: String? = null,
        newPin: String? = null,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val outcome = restoreFromJsonUriDetailed(
                context = context,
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
                val current = dao.getUserProfileDirect() ?: userProfile.value
                dao.saveUserProfile(current.copy(id = 1, dateOfBirth = formattedOverrideDob))
            }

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

            val success = exportJsonBackupToUri(context, uri, resolvedKey, keyMode)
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
        restoreVaultFromUri(context, uri, passphrase, overrideDob, newPin, onResult)
    }

    suspend fun inspectBackupEnvelope(context: Context, uri: Uri): BackupEnvelopeInfo = withContext(Dispatchers.IO) {
        try {
            val raw = VaultBackupManager.readRawTextFromUri(context, uri)
                ?: return@withContext BackupEnvelopeInfo(isValidBackup = false, isEncrypted = false)
            VaultBackupManager.inspectBackupEnvelope(raw)
        } catch (_: Exception) {
            BackupEnvelopeInfo(isValidBackup = false, isEncrypted = false)
        }
    }

    suspend fun isBackupFileEncrypted(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        inspectBackupEnvelope(context, uri).isEncrypted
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

    suspend fun seedFullExcelTaxonomyIfEmpty() = withContext(Dispatchers.IO) {
        val existingCats = dao.getAllCategoriesDirect()
        if (existingCats.isEmpty()) {
            dao.insertCategories(CategoryEntity.defaultCategories)
            dao.insertSubcategories(SubcategoryEntity.defaultSubcategories)
        }
    }

    suspend fun seedDefaultAccountsIfEmpty() = withContext(Dispatchers.IO) {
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

    fun resetEntireVault(onComplete: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.clearAllTransactions()
            dao.clearAllFixedBills()
            dao.clearAllBudgetPlans()
            dao.clearAllNotes()
            dao.clearAllInvestments()
            dao.clearAllGoals()
            dao.clearAllDebts()
            dao.clearAllAccounts()
            dao.clearUserProfile()
            dao.clearAllCategories()
            dao.clearAllSubcategories()
            seedFullExcelTaxonomyIfEmpty()
            seedDefaultAccountsIfEmpty()
            securityManager.clearAll()
            isAppUnlocked.value = false
            withContext(Dispatchers.Main) {
                onComplete()
            }
        }
    }

    fun copyPreviousMonthBudget(onComplete: (Int) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val prevMonth = if (currentMonth.value == 1) 12 else currentMonth.value - 1
            val prevYear = if (currentMonth.value == 1) currentYear.value - 1 else currentYear.value
            val previousPlans = dao.getBudgetPlansForMonthDirect(prevMonth, prevYear)

            val todayCal = Calendar.getInstance()
            val validCategoryKeys = getActiveCategoryKeys(
                sysMonth = todayCal.get(Calendar.MONTH) + 1,
                sysYear = todayCal.get(Calendar.YEAR)
            )
            val insertedCount = cloneMissingBudgetsToMonth(
                sourcePlans = previousPlans,
                validCategoryKeys = validCategoryKeys,
                targetMonth = currentMonth.value,
                targetYear = currentYear.value,
                requirePositiveAmount = false
            )
            if (insertedCount > 0) {
                syncInitializedFutureMonths(fromMonth = currentMonth.value, fromYear = currentYear.value)
            }
            withContext(Dispatchers.Main) {
                onComplete(insertedCount)
            }
        }
    }

    fun updateCategoryBudget(category: String, amount: Double, type: TransactionType) {
        viewModelScope.launch(Dispatchers.IO) {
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
            syncInitializedFutureMonths(fromMonth = targetMonth, fromYear = targetYear)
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
        transferSubtype: TransferSubtype = TransferSubtype.NONE
    ) {
        val cleanTitle = title.trim()
        val cleanSubcat = subcategory.trim()
        val resolvedTitle = if (cleanTitle.isBlank()) cleanSubcat else cleanTitle

        val calTx = Calendar.getInstance().apply { timeInMillis = date }
        val txMonth = calTx.get(Calendar.MONTH) + 1
        val txYear = calTx.get(Calendar.YEAR)

        var resolvedLinkedBillId: Long? = null
        var preservedSettledState = false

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
            preservedSettledState = existingTx?.isSettled ?: false

            if (resolvedLinkedBillId != null) {
                val linkedBill = dao.getFixedBillById(resolvedLinkedBillId)
                if (linkedBill != null) {
                    val stillMatches = if (type == TransactionType.TRANSFER) {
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
                                amount = amount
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
            isSettled = preservedSettledState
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
        if (!category.isLegacy && protectedCategories.contains(category.name)) {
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
            clearRolloverSuppressionForBill(bill)

            if (TransactionClassifier.isBaseSalary(bill) && amount > 0.0) {
                val nowCal = Calendar.getInstance()
                val sysKey = nowCal.get(Calendar.YEAR) * 12 + nowCal.get(Calendar.MONTH)
                val targetKey = targetYear * 12 + (targetMonth - 1)
                val currentProfile = dao.getUserProfileDirect() ?: userProfile.value
                if (targetKey >= sysKey && currentProfile.baseMonthlyIncome <= 0.0) {
                    dao.saveUserProfile(currentProfile.copy(id = 1, baseMonthlyIncome = amount))
                }
            }

            if (isPaid) {
                val subtype = if (type == TransactionType.TRANSFER) {
                    try {
                        TransferSubtype.valueOf(subcategory)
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

            syncInitializedFutureMonths(fromMonth = targetMonth, fromYear = targetYear)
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
            val existing = dao.getFixedBillById(id)
            if (existing != null) {
                val cleanTitle = title.trim()
                val cleanSubcat = subcategory.trim()
                val finalTitle = if (cleanTitle.isBlank()) cleanSubcat else cleanTitle

                val oldSig = getBillSignature(existing)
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
                val newSig = getBillSignature(updatedBill)
                dao.updateFixedBill(updatedBill)
                clearRolloverSuppressionForBill(updatedBill)

                val nowCal = Calendar.getInstance()
                val sysKey = nowCal.get(Calendar.YEAR) * 12 + nowCal.get(Calendar.MONTH)
                if (oldSig != newSig && (existing.year * 12 + (existing.month - 1)) >= sysKey) {
                    securityManager.addSuppressedRolloverBillSignature(existing.year, existing.month, oldSig)
                }
                if (oldSig != newSig || !existing.isPaid) {
                    val futureMatchingBills = dao.getAllFixedBills().filter { candidate ->
                        !candidate.isPaid &&
                        (candidate.year > existing.year || (candidate.year == existing.year && candidate.month > existing.month)) &&
                        getBillSignature(candidate) == oldSig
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
                    val currentProfile = dao.getUserProfileDirect() ?: userProfile.value
                    if (abs(currentProfile.baseMonthlyIncome - amount) > 0.009) {
                        dao.saveUserProfile(currentProfile.copy(id = 1, baseMonthlyIncome = amount))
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

                syncInitializedFutureMonths(fromMonth = existing.month, fromYear = existing.year)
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
            dao.toggleFixedBillPaidAtomic(
                billId = bill.id,
                customAmount = customAmount,
                customDateMillis = customDateMillis
            )
            if (!bill.isPaid && updateSalaryBaseline && TransactionClassifier.isBaseSalary(bill) && customAmount > 0.0) {
                val currentProfile = dao.getUserProfileDirect() ?: userProfile.value
                if (abs(currentProfile.baseMonthlyIncome - customAmount) > 0.009) {
                    dao.saveUserProfile(currentProfile.copy(id = 1, baseMonthlyIncome = customAmount))
                }
                syncBaseSalaryFixedBill(customAmount)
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

    fun deleteFixedBill(bill: FixedBillEntity, cascadeFuture: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteFixedBill(bill)
            dao.deleteTransactionByLinkedBill(bill.id)

            val nowCal = Calendar.getInstance()
            val sysKey = nowCal.get(Calendar.YEAR) * 12 + nowCal.get(Calendar.MONTH)
            val sig = getBillSignature(bill)
            if ((bill.year * 12 + (bill.month - 1)) >= sysKey) {
                securityManager.addSuppressedRolloverBillSignature(bill.year, bill.month, sig)
            }

            if (cascadeFuture) {
                val allBills = dao.getAllFixedBills()
                val futureBills = allBills.filter { candidate ->
                    !candidate.isPaid &&
                    (candidate.year > bill.year || (candidate.year == bill.year && candidate.month > bill.month)) &&
                    getBillSignature(candidate) == sig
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

    suspend fun exportJsonBackupToUri(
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
            val plainJson = root.toString(2)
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

    suspend fun restoreFromJsonUriDetailed(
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
                    val snapshot = VaultBackupManager.parseBackupSnapshot(decodeResult.root, userProfile.value)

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
                        userProfile = (snapshot.userProfile ?: userProfile.value).copy(
                            id = 1,
                            dateOfBirth = resolvedDobFormatted,
                            isOnboardingCompleted = true
                        )
                    )
                    dao.restoreVaultSnapshotAtomic(finalSnapshot, wipeExisting = wipeExisting)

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

    suspend fun restoreFromJsonUri(
        context: Context,
        uri: Uri,
        wipeExisting: Boolean = false,
        passphrase: String? = null
    ): Boolean {
        return restoreFromJsonUriDetailed(context, uri, wipeExisting, passphrase) is RestoreOutcome.Success
    }

    private fun getBillSignature(b: FixedBillEntity): String = fixedBillRolloverSignature(b)

    private fun clearRolloverSuppressionForBill(bill: FixedBillEntity) {
        val billSig = getBillSignature(bill)
        securityManager.removeSuppressedRolloverBillSignature(bill.year, bill.month, billSig)
        val nowCal = Calendar.getInstance()
        val sysMonth = nowCal.get(Calendar.MONTH) + 1
        val sysYear = nowCal.get(Calendar.YEAR)
        if (bill.month == sysMonth && bill.year == sysYear) {
            val nextCal = Calendar.getInstance().apply { add(Calendar.MONTH, 1) }
            securityManager.removeSuppressedRolloverBillSignature(
                nextCal.get(Calendar.YEAR),
                nextCal.get(Calendar.MONTH) + 1,
                billSig
            )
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

    private suspend fun getActiveCategoryKeys(sysMonth: Int, sysYear: Int): Set<String> {
        val profile = dao.getUserProfileDirect() ?: userProfile.value
        val isGrace = profile.taxonomyGraceYear == sysYear &&
            profile.taxonomyGraceMonth == sysMonth
        return dao.getAllCategoriesDirect()
            .filter { isGrace || !it.isLegacy }
            .map { "${it.name.trim().lowercase()}:::${it.type.name}" }
            .toSet()
    }

    private suspend fun cloneMissingBillsToMonth(
        sourceBills: List<FixedBillEntity>,
        targetMonth: Int,
        targetYear: Int
    ): Int {
        if (sourceBills.isEmpty()) return 0
        val suppressedSigs = securityManager.getSuppressedRolloverBillSignatures(targetYear, targetMonth)
        val profileBaseSalary = dao.getUserProfileDirect()?.baseMonthlyIncome?.takeIf { it > 0.0 }
        val billsToClone = sourceBills
            .filter { getBillSignature(it) !in suppressedSigs }
            .map {
                val effectiveAmount = if (TransactionClassifier.isBaseSalary(it) && profileBaseSalary != null) {
                    profileBaseSalary
                } else {
                    it.amount
                }
                FixedBillEntity(
                    title = it.title,
                    amount = effectiveAmount,
                    category = it.category,
                    subcategory = it.subcategory,
                    accountName = it.accountName,
                    toAccountName = it.toAccountName,
                    type = it.type,
                    isPaid = false,
                    dueDay = it.dueDay,
                    month = targetMonth,
                    year = targetYear
                )
            }
        return dao.insertMissingClonedBills(
            month = targetMonth,
            year = targetYear,
            bills = billsToClone
        )
    }

    private suspend fun cloneMissingBudgetsToMonth(
        sourcePlans: List<BudgetPlanEntity>,
        validCategoryKeys: Set<String>,
        targetMonth: Int,
        targetYear: Int,
        requirePositiveAmount: Boolean = true
    ): Int {
        if (sourcePlans.isEmpty()) return 0
        val plansToClone = sourcePlans
            .filter {
                (!requirePositiveAmount || it.plannedAmount > 0.0) &&
                    validCategoryKeys.contains("${it.category.trim().lowercase()}:::${it.type.name}")
            }
            .map { plan ->
                BudgetPlanEntity(
                    category = plan.category.trim(),
                    plannedAmount = plan.plannedAmount,
                    type = plan.type,
                    month = targetMonth,
                    year = targetYear
                )
            }
        return dao.insertMissingClonedBudgetPlans(
            month = targetMonth,
            year = targetYear,
            plans = plansToClone
        )
    }

    /**
     * Incrementally syncs missing AutoPay bills and planned category budgets into [targetMonth]/[targetYear]
     * from prior historical months. Returns Pair(newBillsCloned, newBudgetsCloned).
     */
    private suspend fun syncMonthRollover(targetMonth: Int, targetYear: Int): Pair<Int, Int> =
        withContext(Dispatchers.IO) {
            rolloverMutex.withLock {
                val nowCal = Calendar.getInstance()
                val sysMonth = nowCal.get(Calendar.MONTH) + 1
                val sysYear = nowCal.get(Calendar.YEAR)
                val sysDayOfMonth = nowCal.get(Calendar.DAY_OF_MONTH)
                val sysKey = sysYear * 12 + (sysMonth - 1)
                val targetKey = targetYear * 12 + (targetMonth - 1)

                var totalClonedBills = 0
                val historicalBills = dao.getLatestHistoricalFixedBills(targetMonth, targetYear)
                if (historicalBills.isNotEmpty()) {
                    var currentIterMonth = historicalBills.first().month
                    var currentIterYear = historicalBills.first().year
                    var latestKnownBills: List<FixedBillEntity> = historicalBills.filter {
                        it.month == currentIterMonth && it.year == currentIterYear
                    }

                    while (currentIterYear < targetYear || (currentIterYear == targetYear && currentIterMonth < targetMonth)) {
                        val prevMonth = currentIterMonth
                        val prevYear = currentIterYear

                        if (currentIterMonth == 12) {
                            currentIterMonth = 1
                            currentIterYear += 1
                        } else {
                            currentIterMonth += 1
                        }

                        val sourceBills = dao.getFixedBillsForMonthDirect(prevMonth, prevYear).ifEmpty { latestKnownBills }
                        totalClonedBills += cloneMissingBillsToMonth(
                            sourceBills = sourceBills,
                            targetMonth = currentIterMonth,
                            targetYear = currentIterYear
                        )

                        latestKnownBills = dao.getFixedBillsForMonthDirect(currentIterMonth, currentIterYear)
                            .ifEmpty { sourceBills }
                    }
                }

                var totalClonedBudgets = 0
                val historicalPlans = dao.getAllBudgetPlans()
                    .filter { (it.year * 12 + (it.month - 1)) < targetKey }
                if (historicalPlans.isNotEmpty()) {
                    var iterMonth = historicalPlans.first().month
                    var iterYear = historicalPlans.first().year
                    var latestKnownPlans = historicalPlans.filter {
                        it.month == iterMonth && it.year == iterYear
                    }

                    val validCategoryKeys = getActiveCategoryKeys(sysMonth = sysMonth, sysYear = sysYear)

                    while (iterYear < targetYear || (iterYear == targetYear && iterMonth < targetMonth)) {
                        val prevMonth = iterMonth
                        val prevYear = iterYear

                        if (iterMonth == 12) {
                            iterMonth = 1
                            iterYear += 1
                        } else {
                            iterMonth += 1
                        }

                        val iterKey = iterYear * 12 + (iterMonth - 1)
                        val sourcePlans = dao.getBudgetPlansForMonthDirect(prevMonth, prevYear).ifEmpty { latestKnownPlans }

                        val shouldCloneBudgets = iterKey > sysKey ||
                            (iterKey == sysKey && sysDayOfMonth <= 5 && !securityManager.isBudgetAutoRolloverCompleted(iterYear, iterMonth))

                        if (shouldCloneBudgets) {
                            totalClonedBudgets += cloneMissingBudgetsToMonth(
                                sourcePlans = sourcePlans,
                                validCategoryKeys = validCategoryKeys,
                                targetMonth = iterMonth,
                                targetYear = iterYear
                            )
                            if (iterKey == sysKey) {
                                securityManager.markBudgetAutoRolloverCompleted(iterYear, iterMonth)
                            }
                        }

                        latestKnownPlans = dao.getBudgetPlansForMonthDirect(iterMonth, iterYear)
                            .ifEmpty { sourcePlans }
                    }
                }

                totalClonedBills to totalClonedBudgets
            }
        }

    /**
     * Propagates missing AutoPay bills and planned budgets from [fromMonth]/[fromYear] into
     * already-initialized upcoming months (and next month when within the month-end window).
     */
    private suspend fun syncInitializedFutureMonths(fromMonth: Int, fromYear: Int) =
        withContext(Dispatchers.IO) {
            rolloverMutex.withLock {
                val nowCal = Calendar.getInstance()
                val sysMonth = nowCal.get(Calendar.MONTH) + 1
                val sysYear = nowCal.get(Calendar.YEAR)
                val sysDay = nowCal.get(Calendar.DAY_OF_MONTH)
                val maxDayInMonth = nowCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                val sysKey = sysYear * 12 + (sysMonth - 1)
                val fromKey = fromYear * 12 + (fromMonth - 1)

                val allBills = dao.getAllFixedBills()
                val futureBillMonthKeys = allBills
                    .map { it.year * 12 + (it.month - 1) }
                    .filter { it > fromKey && it > sysKey }
                    .toSet()

                val allPlans = dao.getAllBudgetPlans()
                val futurePlanMonthKeys = allPlans
                    .map { it.year * 12 + (it.month - 1) }
                    .filter { it > fromKey && it > sysKey }
                    .toSet()

                val targetMonthKeys = (futureBillMonthKeys + futurePlanMonthKeys).toMutableSet()
                val isMonthEndWindow = sysDay >= 28 || sysDay == maxDayInMonth
                if (isMonthEndWindow && fromKey == sysKey) {
                    targetMonthKeys.add(sysKey + 1)
                }

                if (targetMonthKeys.isEmpty()) return@withLock

                val sourceBills = dao.getFixedBillsForMonthDirect(fromMonth, fromYear)
                val sourcePlans = dao.getBudgetPlansForMonthDirect(fromMonth, fromYear)
                val validCategoryKeys = getActiveCategoryKeys(sysMonth = sysMonth, sysYear = sysYear)

                for (key in targetMonthKeys.sorted()) {
                    val futureYear = key / 12
                    val futureMonth = (key % 12) + 1

                    cloneMissingBillsToMonth(
                        sourceBills = sourceBills,
                        targetMonth = futureMonth,
                        targetYear = futureYear
                    )
                    cloneMissingBudgetsToMonth(
                        sourcePlans = sourcePlans,
                        validCategoryKeys = validCategoryKeys,
                        targetMonth = futureMonth,
                        targetYear = futureYear
                    )
                }

                if (isMonthEndWindow && (sysKey + 1) in targetMonthKeys) {
                    val nextYear = (sysKey + 1) / 12
                    val nextMonth = ((sysKey + 1) % 12) + 1
                    updateMonthEndBannerIfEligible(nextMonth, nextYear)
                }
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

    private fun formatDateHeader(timestamp: Long): String {
        val nowMidnight = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val txMidnight = Calendar.getInstance().apply {
            timeInMillis = timestamp
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val diffDays = (nowMidnight.timeInMillis - txMidnight.timeInMillis) / (24 * 60 * 60 * 1000L)

        return when (diffDays) {
            0L -> "Today"
            1L -> "Yesterday"
            else -> SimpleDateFormat("dd MMMM yyyy", Locale.US).format(Date(timestamp))
        }
    }
}

private data class Tuple4<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
