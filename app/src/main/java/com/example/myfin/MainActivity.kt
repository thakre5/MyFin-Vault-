package com.example.myfin

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.example.myfin.widget.WidgetSnapshotStore

private enum class AppGateState {
    LOADING,
    ONBOARDING,
    MANDATORY_DOB,
    PIN_LOCK,
    UNLOCKED
}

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
        val initialDark = securityManager.isPitchBlackThemeEnabled()
        if (initialDark) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            )
        } else {
            enableEdgeToEdge()
        }
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(
            ColorDrawable(if (initialDark) android.graphics.Color.BLACK else android.graphics.Color.parseColor("#F8F5FF"))
        )

        // Initialize notification channel as early as possible
        ReminderScheduler.createNotificationChannels(applicationContext)

        fun handleDeepLinkIntent(targetIntent: Intent?) {
            when (targetIntent?.getStringExtra(ReminderReceiver.EXTRA_NAV_TARGET)) {
                ReminderReceiver.NAV_TARGET_AUTOPAY -> viewModel.requestMonthlyTab(2)
                "OPEN_QUICK_LOG" -> {
                    viewModel.requestMonthlyTab(1)
                    viewModel.requestQuickLog()
                }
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
                val widgetMonthlyState by viewModel.monthlyUiState.collectAsState()
                val widgetTwinProjection by viewModel.cashflowTwinProjection.collectAsState()
                val widgetPresets by viewModel.smartContextPresets.collectAsState()
                val widgetIsDiscreet by viewModel.isDiscreetMode.collectAsState()

                LaunchedEffect(widgetMonthlyState, widgetTwinProjection, widgetPresets, userProfile.currencySymbol, widgetIsDiscreet, isProfileLoaded) {
                    if (isProfileLoaded) {
                        WidgetSnapshotStore.updateAndBroadcast(
                            context = applicationContext,
                            monthlyState = widgetMonthlyState,
                            projection = widgetTwinProjection,
                            presets = widgetPresets,
                            currencySymbol = userProfile.currencySymbol,
                            isDiscreet = widgetIsDiscreet
                        )
                    }
                }

                var isPinSet by remember { mutableStateOf(securityManager.isPinSet()) }
                LaunchedEffect(isUnlocked, isProfileLoaded, userProfile.isOnboardingCompleted) {
                    isPinSet = securityManager.isPinSet()
                }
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

                // Check permissions and arm alarms whenever unlocked and reminders are enabled
                var hasPromptedNotificationInSession by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(
                    isProfileLoaded,
                    isFirstLaunch,
                    isUnlocked,
                    userProfile.reminderEnabled,
                    userProfile.isAutoPayReminderEnabled,
                    userProfile.reminderHour,
                    userProfile.reminderMinute
                ) {
                    if (isProfileLoaded && !isFirstLaunch && isUnlocked && (userProfile.reminderEnabled || userProfile.isAutoPayReminderEnabled)) {
                        var hasPermission = true
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            hasPermission = ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED

                            if (!hasPermission && !hasPromptedNotificationInSession) {
                                hasPromptedNotificationInSession = true
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }

                        // Re-arm alarm schedule on launch or time change if permission is granted
                        if (hasPermission) {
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
                LaunchedEffect(isDrawerOpen) {
                    if (isDrawerOpen) {
                        settingsInitialSheet = SettingsActiveSheet.NONE
                    }
                }
                val dockOrder = remember {
                    mapOf(
                        NavigationTarget.MONTHLY_VIEW to 0,
                        NavigationTarget.BUDGET_PLANNER to 1,
                        NavigationTarget.VAULT_ACCOUNTS to 2,
                        NavigationTarget.REPORTS_ANALYTICS to 3
                    )
                }
                var lastTransitionKind by remember { mutableStateOf(ScreenTransitionKind.DOCK_FORWARD) }

                fun navigateTo(
                    target: NavigationTarget,
                    sheet: SettingsActiveSheet = SettingsActiveSheet.NONE,
                    fromDrawer: Boolean = false
                ) {
                    if (target == NavigationTarget.SETTINGS) {
                        settingsInitialSheet = sheet
                    }
                    if (target == currentTarget) return

                    val fromIdx = dockOrder[currentTarget]
                    val toIdx = dockOrder[target]
                    lastTransitionKind = when {
                        fromDrawer -> ScreenTransitionKind.DRAWER
                        fromIdx != null && toIdx != null -> {
                            if (toIdx >= fromIdx) ScreenTransitionKind.DOCK_FORWARD
                            else ScreenTransitionKind.DOCK_BACKWARD
                        }
                        target == NavigationTarget.MONTHLY_VIEW -> ScreenTransitionKind.POP
                        else -> ScreenTransitionKind.PUSH
                    }

                    if (target == NavigationTarget.MONTHLY_VIEW) {
                        navBackStackSerialized = NavigationTarget.MONTHLY_VIEW.name
                    } else {
                        val updated = navBackStack.filterNot { it == target } + target
                        navBackStackSerialized = updated.joinToString(",") { it.name }
                    }
                }

                fun navigateBack(): Boolean {
                    return if (navBackStack.size > 1) {
                        settingsInitialSheet = SettingsActiveSheet.NONE
                        val poppedTo = navBackStack[navBackStack.lastIndex - 1]
                        val fromIdx = dockOrder[currentTarget]
                        val toIdx = dockOrder[poppedTo]
                        lastTransitionKind = if (fromIdx != null && toIdx != null) {
                            if (toIdx >= fromIdx) ScreenTransitionKind.DOCK_FORWARD else ScreenTransitionKind.DOCK_BACKWARD
                        } else {
                            ScreenTransitionKind.POP
                        }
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

                val appGateState = when {
                    !isProfileLoaded -> AppGateState.LOADING
                    isFirstLaunch -> AppGateState.ONBOARDING
                    isDobMissingRecovery -> AppGateState.MANDATORY_DOB
                    !isUnlocked || isPinMissingRecovery -> AppGateState.PIN_LOCK
                    else -> AppGateState.UNLOCKED
                }

                AnimatedContent(
                    targetState = appGateState,
                    label = "appGateTransition",
                    transitionSpec = {
                        when {
                            targetState == AppGateState.UNLOCKED -> {
                                (fadeIn(tween(340)) +
                                    scaleIn(initialScale = 0.94f, animationSpec = tween(360, easing = AppMotion.EmphasizedDecelerate)))
                                    .togetherWith(fadeOut(tween(240)))
                            }
                            initialState == AppGateState.UNLOCKED -> {
                                fadeIn(tween(260)).togetherWith(
                                    fadeOut(tween(220)) +
                                        scaleOut(targetScale = 0.96f, animationSpec = tween(240, easing = AppMotion.EmphasizedDecelerate))
                                )
                            }
                            else -> AppMotion.fadeThrough(280)
                        }.using(SizeTransform(clip = false))
                    }
                ) { gate ->
                    when (gate) {
                        AppGateState.LOADING -> {
                            val loadingBackground = if (isPitchBlackTheme) Color.Black else CanvasLight
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(loadingBackground)
                            )
                        }

                        AppGateState.ONBOARDING -> {
                            MultiStepOnboardingFlow(
                                viewModel = viewModel,
                                onComplete = {
                                    isPinSet = securityManager.isPinSet()
                                    viewModel.unlockApp()
                                }
                            )
                        }

                        AppGateState.MANDATORY_DOB -> {
                            BackHandler(enabled = true) {
                                moveTaskToBack(true)
                            }
                            MandatoryRecoveryDobGateScreen(
                                requiresPin = isPinMissingRecovery,
                                onSaveDobAndPin = { dob, pin, onDone ->
                                    viewModel.saveMandatoryRecoveryDob(dob, pin) { ok, msg ->
                                        if (ok) {
                                            isPinSet = securityManager.isPinSet()
                                        }
                                        onDone(ok, msg)
                                    }
                                }
                            )
                        }

                        AppGateState.PIN_LOCK -> {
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
                                onUnlockSuccess = {
                                    isPinSet = securityManager.isPinSet()
                                    viewModel.unlockApp()
                                },
                                onResetPasswordOnly = { newPin ->
                                    viewModel.saveMasterPin(newPin)
                                    isPinSet = securityManager.isPinSet()
                                }
                            )
                        }

                        AppGateState.UNLOCKED -> {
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
                                                navigateTo(target, fromDrawer = true)
                                                isDrawerOpen = false
                                            },
                                            onEditProfile = {
                                                navigateTo(NavigationTarget.SETTINGS, SettingsActiveSheet.PERSONAL_INFO, fromDrawer = true)
                                                isDrawerOpen = false
                                            },
                                            onLockApp = {
                                                viewModel.lockApp()
                                                isDrawerOpen = false
                                            }
                                        )
                                    },
                                    mainContent = {
                                        AnimatedContent(
                                            targetState = currentTarget,
                                            label = "screenSwitchTransition",
                                            transitionSpec = {
                                                when (lastTransitionKind) {
                                                    ScreenTransitionKind.DOCK_FORWARD -> {
                                                        AppMotion.directionalSlide(isForward = true, slideFraction = 0.15f, durationMillis = 320)
                                                    }
                                                    ScreenTransitionKind.DOCK_BACKWARD -> {
                                                        AppMotion.directionalSlide(isForward = false, slideFraction = 0.15f, durationMillis = 320)
                                                    }
                                                    ScreenTransitionKind.PUSH -> {
                                                        (slideInHorizontally(tween(340, easing = AppMotion.EmphasizedDecelerate)) { (it * 0.22f).toInt() } +
                                                            fadeIn(tween(280)))
                                                            .togetherWith(
                                                                fadeOut(tween(240)) +
                                                                    scaleOut(targetScale = 0.95f, animationSpec = tween(280, easing = AppMotion.EmphasizedDecelerate))
                                                            )
                                                    }
                                                    ScreenTransitionKind.POP -> {
                                                        (fadeIn(tween(280)) +
                                                            scaleIn(initialScale = 0.95f, animationSpec = tween(320, easing = AppMotion.EmphasizedDecelerate)))
                                                            .togetherWith(
                                                                slideOutHorizontally(tween(300, easing = AppMotion.EmphasizedDecelerate)) { (it * 0.22f).toInt() } +
                                                                    fadeOut(tween(240))
                                                            )
                                                    }
                                                    ScreenTransitionKind.DRAWER -> {
                                                        AppMotion.fadeThrough(durationMillis = 280)
                                                    }
                                                }.using(SizeTransform(clip = false))
                                            }
                                        ) { target ->
                                            when (target) {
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
}
