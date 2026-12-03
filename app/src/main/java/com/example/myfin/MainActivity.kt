package com.example.myfin

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.example.myfin.ui.theme.CanvasLight
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.myfin.data.AppDatabase
import com.example.myfin.data.ReminderReceiver
import com.example.myfin.data.ReminderScheduler
import com.example.myfin.data.SecurityManager
import com.example.myfin.ui.BudgetViewModel
import com.example.myfin.ui.components.*
import com.example.myfin.ui.onboarding.MultiStepOnboardingFlow
import com.example.myfin.ui.screens.*
import com.example.myfin.ui.theme.MyfinTheme

class MainActivity : FragmentActivity() {

    private val securityManager by lazy { SecurityManager(applicationContext) }
    private val database by lazy { AppDatabase.getDatabase(applicationContext) }

    private val viewModel: BudgetViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return BudgetViewModel(database.budgetDao(), securityManager) as T
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Initialize notification channel as early as possible
        ReminderScheduler.createNotificationChannels(applicationContext)

        fun handleDeepLinkIntent(targetIntent: Intent?) {
            val navExtra = targetIntent?.getStringExtra(ReminderReceiver.EXTRA_NAV_TARGET)
            if (navExtra == ReminderReceiver.NAV_TARGET_AUTOPAY) {
                viewModel.requestMonthlyTab(2)
            }
        }
        handleDeepLinkIntent(intent)
        addOnNewIntentListener { newIntent ->
            handleDeepLinkIntent(newIntent)
        }

        // Session Auto-Lock Lifecycle Observer (60-second timeout)
        lifecycle.addObserver(LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (!isChangingConfigurations) {
                        securityManager.recordAppBackgrounded()
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (securityManager.shouldLockOnResume()) {
                        viewModel.lockApp()
                    } else {
                        securityManager.recordAppForegrounded()
                    }
                    viewModel.onAppForegrounded()
                }
                else -> {}
            }
        })

        setContent {
            val isPitchBlackTheme by viewModel.isPitchBlackTheme.collectAsState()
            val selectedLightTheme by viewModel.selectedLightTheme.collectAsState()
            MyfinTheme(
                darkTheme = isPitchBlackTheme,
                lightTheme = selectedLightTheme
            ) {
                val userProfile by viewModel.userProfile.collectAsState()
                val isProfileLoaded by viewModel.isProfileLoaded.collectAsState()
                val isUnlocked by viewModel.isAppUnlocked.collectAsState()

                val isPinSet = securityManager.isPinSet()
                // Fast-path pin check prevents flash of onboarding for returning users
                val isFirstLaunch = isProfileLoaded && !userProfile.isOnboardingCompleted && !isPinSet
                val isPinMissingRecovery = isProfileLoaded && userProfile.isOnboardingCompleted && !isPinSet
                val isDobMissingRecovery = isProfileLoaded &&
                    userProfile.isOnboardingCompleted &&
                    SecurityManager.normalizeDobString(userProfile.dateOfBirth) == null

                // Enforce FLAG_SECURE whenever app is locked or anti-spy is active
                LaunchedEffect(userProfile.isScreenCaptureAllowed, isFirstLaunch, isUnlocked) {
                    val allowCapture = isFirstLaunch || (isUnlocked && userProfile.isScreenCaptureAllowed)
                    if (allowCapture) {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.setFlags(
                            WindowManager.LayoutParams.FLAG_SECURE,
                            WindowManager.LayoutParams.FLAG_SECURE
                        )
                    }
                }

                // Arm the daily alarm immediately when permission is granted
                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { isGranted ->
                    if (isGranted && (userProfile.reminderEnabled || userProfile.isAutoPayReminderEnabled)) {
                        ReminderScheduler.scheduleDailyReminder(
                            applicationContext,
                            userProfile.reminderHour,
                            userProfile.reminderMinute
                        )
                    }
                }

                // Check permissions and arm alarms whenever reminders are enabled
                LaunchedEffect(isProfileLoaded, isFirstLaunch, userProfile.reminderEnabled, userProfile.isAutoPayReminderEnabled) {
                    if (isProfileLoaded && !isFirstLaunch && (userProfile.reminderEnabled || userProfile.isAutoPayReminderEnabled)) {
                        var hasPermission = true
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            hasPermission = ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED

                            if (!hasPermission) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }

                        // Re-arm alarm schedule on launch if permission is granted
                        if (hasPermission && (userProfile.reminderEnabled || userProfile.isAutoPayReminderEnabled)) {
                            ReminderScheduler.scheduleDailyReminder(
                                applicationContext,
                                userProfile.reminderHour,
                                userProfile.reminderMinute
                            )
                        }
                    }
                }

                var isDrawerOpen by rememberSaveable { mutableStateOf(false) }
                var navBackStackSerialized by rememberSaveable {
                    mutableStateOf(NavigationTarget.MONTHLY_VIEW.name)
                }
                val navBackStack = remember(navBackStackSerialized) {
                    navBackStackSerialized
                        .split(",")
                        .mapNotNull { name -> runCatching { NavigationTarget.valueOf(name) }.getOrNull() }
                        .ifEmpty { listOf(NavigationTarget.MONTHLY_VIEW) }
                }
                val currentTarget = navBackStack.last()
                var settingsInitialSheet by rememberSaveable { mutableStateOf(SettingsActiveSheet.NONE) }

                fun navigateTo(
                    target: NavigationTarget,
                    sheet: SettingsActiveSheet = SettingsActiveSheet.NONE
                ) {
                    settingsInitialSheet = sheet
                    if (target == NavigationTarget.MONTHLY_VIEW) {
                        navBackStackSerialized = NavigationTarget.MONTHLY_VIEW.name
                    } else if (target != currentTarget) {
                        val updated = navBackStack.filterNot { it == target } + target
                        navBackStackSerialized = updated.joinToString(",") { it.name }
                    }
                }

                fun navigateBack(): Boolean {
                    return if (navBackStack.size > 1) {
                        settingsInitialSheet = SettingsActiveSheet.NONE
                        navBackStackSerialized = navBackStack.dropLast(1).joinToString(",") { it.name }
                        true
                    } else {
                        false
                    }
                }

                val requestedMonthlyTab by viewModel.requestedMonthlyTab.collectAsState()
                LaunchedEffect(requestedMonthlyTab, isUnlocked) {
                    if (isUnlocked && requestedMonthlyTab != null && currentTarget != NavigationTarget.MONTHLY_VIEW) {
                        navigateTo(NavigationTarget.MONTHLY_VIEW)
                    }
                }

                when {
                    !isProfileLoaded -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(CanvasLight)
                        )
                    }

                    isFirstLaunch -> {
                        MultiStepOnboardingFlow(
                            viewModel = viewModel,
                            onComplete = {
                                viewModel.unlockApp()
                            }
                        )
                    }

                    isDobMissingRecovery -> {
                        BackHandler(enabled = true) {
                            moveTaskToBack(true)
                        }
                        MandatoryRecoveryDobGateScreen(
                            requiresPin = isPinMissingRecovery,
                            onSaveDobAndPin = { dob, pin, onDone ->
                                viewModel.saveMandatoryRecoveryDob(dob, pin, onDone)
                            }
                        )
                    }

                    !isUnlocked || isPinMissingRecovery -> {
                        BackHandler(enabled = true) {
                            moveTaskToBack(true)
                        }

                        PinLockScreen(
                            securityManager = viewModel.securityManager,
                            profileName = userProfile.displayName,
                            profileImageUri = userProfile.profileImageUri,
                            recoveryDob = userProfile.dateOfBirth,
                            isBiometricEnabled = userProfile.isBiometricEnabled || securityManager.isBiometricEnabled(),
                            isPinMissingRecovery = isPinMissingRecovery,
                            onUnlockSuccess = { viewModel.unlockApp() },
                            onResetPasswordOnly = { newPin ->
                                viewModel.saveMasterPin(newPin)
                            }
                        )
                    }

                    else -> {
                        BackHandler(enabled = true) {
                            if (isDrawerOpen) {
                                isDrawerOpen = false
                            } else if (!navigateBack()) {
                                moveTaskToBack(true)
                            }
                        }

                        Box(modifier = Modifier.fillMaxSize()) {
                            PerspectiveDrawer(
                                isDrawerOpen = isDrawerOpen,
                                onCloseDrawer = { isDrawerOpen = false },
                                drawerContent = {
                                    DrawerMenuContent(
                                        displayName = userProfile.displayName,
                                        profileImageUri = userProfile.profileImageUri,
                                        onUpdateProfileImageUri = { newUri ->
                                            viewModel.updateProfileImageUri(newUri)
                                        },
                                        currentSelection = currentTarget,
                                        onSelectTarget = { target ->
                                            navigateTo(target)
                                            isDrawerOpen = false
                                        },
                                        onEditProfile = {
                                            navigateTo(NavigationTarget.SETTINGS, SettingsActiveSheet.PERSONAL_INFO)
                                            isDrawerOpen = false
                                        },
                                        onLockApp = {
                                            viewModel.lockApp()
                                            isDrawerOpen = false
                                        }
                                    )
                                },
                                mainContent = {
                                    when (currentTarget) {
                                        NavigationTarget.MONTHLY_VIEW -> {
                                            MonthlyScreen(
                                                viewModel = viewModel,
                                                onOpenDrawer = { isDrawerOpen = true },
                                                onNavigateToPlanner = { navigateTo(NavigationTarget.BUDGET_PLANNER) },
                                                onNavigateToTaxonomy = { navigateTo(NavigationTarget.DATA_SET) },
                                                onNavigateToVaults = { navigateTo(NavigationTarget.VAULT_ACCOUNTS) },
                                                onNavigateToAnalytics = { navigateTo(NavigationTarget.REPORTS_ANALYTICS) },
                                                onNavigateToWealthLoans = {
                                                    viewModel.requestWealthTab(2)
                                                    navigateTo(NavigationTarget.WEALTH_GOALS)
                                                }
                                            )
                                        }
                                        NavigationTarget.BUDGET_PLANNER -> {
                                            BudgetPlannerScreen(
                                                viewModel = viewModel,
                                                onOpenDrawer = { isDrawerOpen = true },
                                                onNavigateToTaxonomy = { navigateTo(NavigationTarget.DATA_SET) },
                                                onNavigateToMonthly = { navigateTo(NavigationTarget.MONTHLY_VIEW) },
                                                onNavigateToYearly = { navigateTo(NavigationTarget.YEARLY_VIEW) },
                                                onNavigateToVaults = { navigateTo(NavigationTarget.VAULT_ACCOUNTS) },
                                                onNavigateToAnalytics = { navigateTo(NavigationTarget.REPORTS_ANALYTICS) }
                                            )
                                        }
                                        NavigationTarget.DATA_SET -> {
                                            MasterDataSetScreen(
                                                viewModel = viewModel,
                                                onOpenDrawer = { isDrawerOpen = true },
                                                onNavigateToPlanner = { navigateTo(NavigationTarget.BUDGET_PLANNER) },
                                                onNavigateToVaults = { navigateTo(NavigationTarget.VAULT_ACCOUNTS) },
                                                onNavigateToMonthly = { navigateTo(NavigationTarget.MONTHLY_VIEW) },
                                                onNavigateToAnalytics = { navigateTo(NavigationTarget.REPORTS_ANALYTICS) }
                                            )
                                        }
                                        NavigationTarget.YEARLY_VIEW -> {
                                            YearlyScreen(
                                                viewModel = viewModel,
                                                onOpenDrawer = { isDrawerOpen = true },
                                                onNavigateToMonth = { year, month ->
                                                    viewModel.setSelectedMonth(month, year)
                                                    navigateTo(NavigationTarget.MONTHLY_VIEW)
                                                },
                                                onNavigateToDashboard = { navigateTo(NavigationTarget.MONTHLY_VIEW) },
                                                onNavigateToPlanner = { navigateTo(NavigationTarget.BUDGET_PLANNER) },
                                                onNavigateToTaxonomy = { navigateTo(NavigationTarget.DATA_SET) },
                                                onNavigateToVaults = { navigateTo(NavigationTarget.VAULT_ACCOUNTS) },
                                                onNavigateToAnalytics = { navigateTo(NavigationTarget.REPORTS_ANALYTICS) }
                                            )
                                        }
                                        NavigationTarget.VAULT_ACCOUNTS -> {
                                            if (userProfile.vaultMode.equals("SIMPLE", ignoreCase = true)) {
                                                SimpleAccountsScreen(
                                                    viewModel = viewModel,
                                                    onOpenDrawer = { isDrawerOpen = true },
                                                    onNavigateToDashboard = { navigateTo(NavigationTarget.MONTHLY_VIEW) },
                                                    onNavigateToPlanner = { navigateTo(NavigationTarget.BUDGET_PLANNER) },
                                                    onNavigateToTaxonomy = { navigateTo(NavigationTarget.DATA_SET) },
                                                    onNavigateToVaultAnalytics = { navigateTo(NavigationTarget.REPORTS_ANALYTICS) },
                                                    onNavigateToVaultSettings = { navigateTo(NavigationTarget.SETTINGS) }
                                                )
                                            } else {
                                                VaultStrategyScreen(
                                                    viewModel = viewModel,
                                                    onOpenDrawer = { isDrawerOpen = true },
                                                    onNavigateToDashboard = { navigateTo(NavigationTarget.MONTHLY_VIEW) },
                                                    onNavigateToPlanner = { navigateTo(NavigationTarget.BUDGET_PLANNER) },
                                                    onNavigateToTaxonomy = { navigateTo(NavigationTarget.DATA_SET) },
                                                    onNavigateToVaultAnalytics = { navigateTo(NavigationTarget.REPORTS_ANALYTICS) },
                                                    onNavigateToVaultSettings = { navigateTo(NavigationTarget.SETTINGS) }
                                                )
                                            }
                                        }
                                        NavigationTarget.REPORTS_ANALYTICS -> {
                                            ReportsAnalyticsScreen(
                                                viewModel = viewModel,
                                                onOpenDrawer = { isDrawerOpen = true },
                                                onNavigateToDashboard = { navigateTo(NavigationTarget.MONTHLY_VIEW) },
                                                onNavigateToTaxonomy = { navigateTo(NavigationTarget.DATA_SET) },
                                                onNavigateToPlanner = { navigateTo(NavigationTarget.BUDGET_PLANNER) },
                                                onNavigateToVaults = { navigateTo(NavigationTarget.VAULT_ACCOUNTS) },
                                                onNavigateToSettings = { navigateTo(NavigationTarget.SETTINGS) }
                                            )
                                        }
                                        NavigationTarget.WEALTH_GOALS -> {
                                            WealthGoalsScreen(
                                                viewModel = viewModel,
                                                onOpenDrawer = { isDrawerOpen = true },
                                                onSelectNavTarget = { target -> navigateTo(target) }
                                            )
                                        }
                                        NavigationTarget.CALCULATOR -> {
                                            CalculatorScreen(
                                                currencySymbol = userProfile.currencySymbol,
                                                onOpenDrawer = { isDrawerOpen = true },
                                                onNavigateBack = {
                                                    if (!navigateBack()) {
                                                        navigateTo(NavigationTarget.MONTHLY_VIEW)
                                                    }
                                                }
                                            )
                                        }
                                        NavigationTarget.NOTES -> {
                                            NotesScreen(
                                                budgetDao = database.budgetDao(),
                                                currencySymbol = userProfile.currencySymbol,
                                                onOpenDrawer = { isDrawerOpen = true },
                                                onNavigateBack = {
                                                    if (!navigateBack()) {
                                                        navigateTo(NavigationTarget.MONTHLY_VIEW)
                                                    }
                                                }
                                            )
                                        }
                                        NavigationTarget.SETTINGS -> {
                                            SettingsScreen(
                                                viewModel = viewModel,
                                                initialActiveSheet = settingsInitialSheet,
                                                onOpenDrawer = { isDrawerOpen = true },
                                                onNavigateToGuide = { navigateTo(NavigationTarget.USER_GUIDE) },
                                                onNavigateToVaults = { navigateTo(NavigationTarget.VAULT_ACCOUNTS) }
                                            )
                                        }
                                        NavigationTarget.USER_GUIDE -> {
                                            UserGuideScreen(
                                                onBack = {
                                                    if (!navigateBack()) {
                                                        navigateTo(NavigationTarget.SETTINGS)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            )

                            val showFloatingBubble = !isDrawerOpen &&
                                !SharedCalculatorState.isFloatingOpen &&
                                !ModalOverlayTracker.isAnyModalOpen &&
                                currentTarget != NavigationTarget.CALCULATOR

                            FloatingCalculatorBubble(
                                visible = showFloatingBubble,
                                onClick = { SharedCalculatorState.isFloatingOpen = true }
                            )

                            FloatingCalculatorOverlay(
                                visible = SharedCalculatorState.isFloatingOpen,
                                currencySymbol = userProfile.currencySymbol,
                                onDismiss = { SharedCalculatorState.isFloatingOpen = false },
                                onOpenFullCalculator = {
                                    SharedCalculatorState.isFloatingOpen = false
                                    navigateTo(NavigationTarget.CALCULATOR)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
