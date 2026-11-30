package com.example.myfin.ui.screens

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import coil.compose.SubcomposeAsyncImage
import com.example.myfin.BuildConfig
import com.example.myfin.data.AutoBackupWorker
import com.example.myfin.data.ExcelExportManager
import com.example.myfin.data.ReminderScheduler
import com.example.myfin.ui.BudgetViewModel
import com.example.myfin.ui.components.AppBrandingFooter
import com.example.myfin.ui.components.AppModalBottomSheet
import com.example.myfin.ui.components.SettingsActiveSheet
import com.example.myfin.ui.onboarding.SupportedCountries
import com.example.myfin.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

enum class SettingsAccordionSection {
    NONE,
    PROFILE,
    STRATEGY,
    SECURITY,
    REMINDERS,
    BACKUP,
    REPORTS
}

// ==========================================
// BULLETPROOF SETTINGS INTENT LAUNCHERS
// ==========================================

fun openAppDetailsSettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Could not open settings: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

fun openExactAlarmSettings(context: Context) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } else {
            openAppDetailsSettings(context)
        }
    } catch (_: Exception) {
        openAppDetailsSettings(context)
    }
}

fun openBatteryOptimizationSettings(context: Context) {
    val packageName = context.packageName
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && powerManager?.isIgnoringBatteryOptimizations(packageName) == false) {
        try {
            val requestIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(requestIntent)
            return
        } catch (_: Exception) { }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        try {
            val listIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(listIntent)
            return
        } catch (_: Exception) { }
    }

    try {
        val samsungBatteryIntent = Intent().apply {
            setClassName("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(samsungBatteryIntent)
        return
    } catch (_: Exception) { }

    openAppDetailsSettings(context)
}

fun openNotificationSettings(context: Context) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, ReminderScheduler.CHANNEL_ID_REMINDERS)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } else {
            openAppDetailsSettings(context)
        }
    } catch (_: Exception) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val appNotifIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(appNotifIntent)
            } else {
                openAppDetailsSettings(context)
            }
        } catch (_: Exception) {
            openAppDetailsSettings(context)
        }
    }
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

private fun triggerBiometricVerificationScan(
    context: Context,
    onSuccess: () -> Unit,
    onFailure: (String) -> Unit
) {
    val activity = context.findFragmentActivity()
    if (activity == null) {
        onFailure("Host window unavailable for biometric verification")
        return
    }

    try {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onFailure(errString.toString())
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    onFailure("Biometric recognition failed")
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Confirm Biometric Identity")
            .setSubtitle("Scan fingerprint or face to authenticate")
            .setNegativeButtonText("Cancel")
            .build()

        prompt.authenticate(promptInfo)
    } catch (e: Exception) {
        onFailure("Authentication error: ${e.message}")
    }
}

@Composable
private fun settingsTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Primary500,
    unfocusedBorderColor = InputBorderLight,
    focusedContainerColor = CardWhite,
    unfocusedContainerColor = CanvasLight,
    focusedLabelColor = Primary500,
    unfocusedLabelColor = TextMuted,
    focusedTextColor = TextDark,
    unfocusedTextColor = TextDark,
    cursorColor = Primary500
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: BudgetViewModel,
    initialActiveSheet: SettingsActiveSheet = SettingsActiveSheet.NONE,
    onOpenDrawer: () -> Unit,
    onNavigateToGuide: () -> Unit = {},
    onNavigateToVaults: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val userProfile by viewModel.userProfile.collectAsState()
    val uiState by viewModel.monthlyUiState.collectAsState()
    val avgMonthlySpend by viewModel.averageMonthlySpend.collectAsState()
    val isPitchBlackTheme by viewModel.isPitchBlackTheme.collectAsState()
    val selectedLightTheme by viewModel.selectedLightTheme.collectAsState()

    // Ensure status bar icons are white against the Electric Azure & Mint header wave
    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(isPitchBlackTheme) {
            val window = (view.context as? Activity)?.window
            val controller = window?.let { WindowCompat.getInsetsController(it, view) }
            controller?.isAppearanceLightStatusBars = false
            onDispose {
                controller?.isAppearanceLightStatusBars = !isPitchBlackTheme
            }
        }
    }

    var activeSheet by rememberSaveable { mutableStateOf(initialActiveSheet) }
    var showCorporateFloatSheet by remember { mutableStateOf(false) }
    var showQuickExportDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var avatarRefreshKey by remember { mutableStateOf(0L) }

    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var pendingRestoreRequiresPassphrase by remember { mutableStateOf(false) }
    var restorePassphraseInput by remember { mutableStateOf("") }
    var restorePassphraseError by remember { mutableStateOf<String?>(null) }
    var showRestoreConfirmDialog by remember { mutableStateOf(false) }

    var showExportPassphraseDialog by remember { mutableStateOf(false) }
    var pendingBackupPassphrase by remember { mutableStateOf<String?>(null) }
    var exportPassphraseInput by remember { mutableStateOf("") }
    var exportConfirmPassphraseInput by remember { mutableStateOf("") }
    var exportAsPlainJson by remember { mutableStateOf(false) }
    var exportPassphraseError by remember { mutableStateOf<String?>(null) }

    var pendingPermissionAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val alarmManager = remember { context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager }
    val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }

    var canScheduleExactAlarms by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager?.canScheduleExactAlarms() ?: true
            } else true
        )
    }

    var isIgnoringBatteryOptimizations by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: true
            } else true
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canScheduleExactAlarms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    alarmManager?.canScheduleExactAlarms() ?: true
                } else true

                isIgnoringBatteryOptimizations = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: true
                } else true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            pendingPermissionAction?.invoke()
        } else {
            Toast.makeText(context, "Notification permission is required to post reminders", Toast.LENGTH_LONG).show()
        }
        pendingPermissionAction = null
    }

    fun checkAndRequestNotificationPermission(onGranted: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val isGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

            if (isGranted) {
                onGranted()
            } else {
                pendingPermissionAction = onGranted
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            onGranted()
        }
    }

    LaunchedEffect(initialActiveSheet) {
        if (initialActiveSheet != SettingsActiveSheet.NONE) {
            activeSheet = initialActiveSheet
        }
    }

    val is3VaultActive = remember(userProfile.vaultMode) {
        !userProfile.vaultMode.equals("SIMPLE", ignoreCase = true)
    }

    val xlsxExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        uri?.let {
            coroutineScope.launch {
                val ok = ExcelExportManager.exportToUri(context, it, userProfile.currencySymbol)
                Toast.makeText(context, if (ok) "Excel statement saved!" else "Export failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        uri?.let {
            coroutineScope.launch {
                val ok = viewModel.exportCsvToUri(context, it)
                Toast.makeText(context, if (ok) "CSV Ledger exported!" else "Export failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val jsonBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val chosenPassphrase = pendingBackupPassphrase
        pendingBackupPassphrase = null
        uri?.let {
            viewModel.backupVaultToEncryptedJson(context, it, chosenPassphrase) { success: Boolean, msg: String ->
                Toast.makeText(context, msg.ifBlank { if (success) "Full backup saved!" else "Backup failed" }, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val jsonRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { selectedUri ->
            coroutineScope.launch {
                val isEncrypted = viewModel.isBackupFileEncrypted(context, selectedUri)
                pendingRestoreUri = selectedUri
                pendingRestoreRequiresPassphrase = isEncrypted
                restorePassphraseInput = ""
                restorePassphraseError = null
                showRestoreConfirmDialog = true
            }
        }
    }

    val autoBackupFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        treeUri?.let { uri ->
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }
            viewModel.updateAutoBackupConfig(
                context = context,
                enabled = true,
                treeUri = uri.toString()
            )
            Toast.makeText(context, "Weekly local auto-backup folder linked!", Toast.LENGTH_SHORT).show()
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { sourceUri ->
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    context.filesDir.listFiles { file ->
                        file.name.startsWith("profile_avatar_")
                    }?.forEach { it.delete() }

                    val timestamp = System.currentTimeMillis()
                    val newFile = File(context.filesDir, "profile_avatar_$timestamp.jpg")

                    val inputStream = context.contentResolver.openInputStream(sourceUri)
                    val outputStream = FileOutputStream(newFile)
                    inputStream?.use { input ->
                        outputStream.use { output ->
                            input.copyTo(output)
                        }
                    }

                    viewModel.updateProfileImageUri(newFile.absolutePath)
                    withContext(Dispatchers.Main) {
                        avatarRefreshKey = timestamp
                        Toast.makeText(context, "Profile picture updated", Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {
                    viewModel.updateProfileImageUri(sourceUri.toString())
                    withContext(Dispatchers.Main) {
                        avatarRefreshKey = System.currentTimeMillis()
                    }
                }
            }
        }
    }

    val autoSweepLimit = userProfile.fortressSweepThreshold
    val fortressMonths = userProfile.fortressEmergencyMonths.takeIf { it > 0 } ?: 6
    val baselineBurn = if (fortressMonths > 0 && uiState.fortressTarget > 0.0 && userProfile.fortressManualTarget <= 0.0) {
        uiState.fortressTarget / fortressMonths
    } else if (avgMonthlySpend > 0.0) {
        avgMonthlySpend
    } else if (userProfile.baseMonthlyIncome > 0.0) {
        userProfile.baseMonthlyIncome
    } else {
        1000.0
    }
    val fortressTarget = if (userProfile.fortressManualTarget > 0.0) {
        userProfile.fortressManualTarget
    } else {
        uiState.fortressTarget.takeIf { it > 0.0 } ?: (baselineBurn * fortressMonths)
    }
    val fortressTargetLabel = if (userProfile.fortressManualTarget > 0.0) "Manual" else "${fortressMonths}M"

    val floatSummary = when {
        userProfile.initialCompanyAdvance > 0.0 ->
            "Advance: ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", userProfile.initialCompanyAdvance)}"
        userProfile.initialReimbursementClaim > 0.0 ->
            "Claim Due: ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", userProfile.initialReimbursementClaim)}"
        else -> "Settled"
    }

    val reminderTime = String.format(Locale.US, "%02d:%02d", userProfile.reminderHour, userProfile.reminderMinute)
    val isAutoBackupConfigured = userProfile.autoBackupEnabled && !userProfile.autoBackupTreeUri.isNullOrBlank()
    val lastAutoBackupLabel = remember(userProfile.lastAutoBackupAt) {
        if (userProfile.lastAutoBackupAt > 0L) {
            val fmt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US)
            "Last run: ${fmt.format(Date(userProfile.lastAutoBackupAt))}"
        } else {
            "Scheduled weekly • Keeps latest 5 snapshots"
        }
    }

    val securityActiveCount = 1 +
        (if (userProfile.isBiometricEnabled) 1 else 0) +
        (if (!userProfile.isScreenCaptureAllowed) 1 else 0)
    val isOsHealthy = canScheduleExactAlarms && isIgnoringBatteryOptimizations

    val normalizedQuery = searchQuery.trim().lowercase()
    fun matchesSearch(vararg terms: String): Boolean {
        return normalizedQuery.isBlank() || terms.any { it.lowercase().contains(normalizedQuery) }
    }

    val profileImageModel = remember(userProfile.profileImageUri, avatarRefreshKey) {
        val profileUri = userProfile.profileImageUri
        if (!profileUri.isNullOrBlank()) {
            try {
                if (profileUri.startsWith("/")) {
                    val file = File(profileUri)
                    if (file.exists()) file else profileUri
                } else profileUri
            } catch (_: Exception) {
                profileUri
            }
        } else null
    }

    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    var pinnedHeaderHeightPx by remember { mutableIntStateOf(0) }
    var isCompactSearchOpen by remember { mutableStateOf(false) }
    val collapseThresholdPx = with(density) { 48.dp.toPx().toInt() }
    val collapseProgress by remember(scrollState, collapseThresholdPx) {
        derivedStateOf {
            if (collapseThresholdPx > 0) {
                (scrollState.value.toFloat() / collapseThresholdPx).coerceIn(0f, 1f)
            } else 0f
        }
    }
    val isScrolledPastSearch by remember(scrollState, collapseThresholdPx) {
        derivedStateOf { scrollState.value > collapseThresholdPx }
    }
    LaunchedEffect(isScrolledPastSearch, searchQuery) {
        if (!isScrolledPastSearch && searchQuery.isEmpty()) {
            isCompactSearchOpen = false
        }
    }
    val showInlineHeaderSearch = isCompactSearchOpen || (isScrolledPastSearch && searchQuery.isNotEmpty())
    val showQuickTiles = normalizedQuery.isBlank()
    val headerSearchButtonProgress by animateFloatAsState(
        targetValue = if (showInlineHeaderSearch) 0f else ((collapseProgress - 0.25f) / 0.75f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 160),
        label = "headerSearchButtonProgress"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasLight)
    ) {
        // 1. Pinned Top Header Line ONLY (clipped cleanly so wave circles never bleed below)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
                .onSizeChanged { pinnedHeaderHeightPx = it.height }
        ) {
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .clipToBounds()
            ) {
                val w = size.width
                val totalSpanH = size.height + 168.dp.toPx()

                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Primary500, Primary700),
                        start = Offset.Zero,
                        end = Offset(w * 0.65f, totalSpanH)
                    )
                )
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = WaveAccentColors,
                        start = Offset(w * 0.62f, 0f),
                        end = Offset(w, totalSpanH * 0.92f)
                    ),
                    radius = w * 0.50f,
                    center = Offset(w * 1.03f, 88.dp.toPx())
                )
                drawCircle(
                    color = WaveOverlayColor.copy(alpha = 0.20f),
                    radius = w * 0.44f,
                    center = Offset(w * 0.14f, 28.dp.toPx())
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(top = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.20f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = "Drawer",
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }

                AnimatedContent(
                    targetState = showInlineHeaderSearch,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp),
                    transitionSpec = {
                        (fadeIn(tween(200)) + expandHorizontally(expandFrom = Alignment.End, animationSpec = tween(220))) togetherWith
                            (fadeOut(tween(140)) + shrinkHorizontally(shrinkTowards = Alignment.End, animationSpec = tween(160)))
                    },
                    label = "headerSearchSwap"
                ) { inlineSearch ->
                    if (inlineSearch) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(38.dp),
                            shape = RoundedCornerShape(19.dp),
                            color = CardWhite,
                            border = if (isPitchBlackTheme) BorderStroke(0.8.dp, BorderLight) else null
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "Search settings...",
                                            fontSize = 12.5.sp,
                                            color = TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = TextDark
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        searchQuery = ""
                                        isCompactSearchOpen = false
                                    },
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close search",
                                        tint = TextMuted,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { activeSheet = SettingsActiveSheet.PERSONAL_INFO }
                                .padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Hello, ${userProfile.displayName.ifBlank { "Vault User" }}",
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(1.dp))
                            Text(
                                text = "${if (is3VaultActive) "3-Vault Mode" else "Simple Mode"} • ${userProfile.currencySymbol}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.94f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (headerSearchButtonProgress > 0.01f) {
                        Box(
                            modifier = Modifier
                                .width((38f * headerSearchButtonProgress).dp)
                                .height(38.dp)
                                .graphicsLayer {
                                    alpha = headerSearchButtonProgress
                                    val s = 0.68f + (0.32f * headerSearchButtonProgress)
                                    scaleX = s
                                    scaleY = s
                                }
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.22f))
                                .clickable(enabled = headerSearchButtonProgress > 0.4f) {
                                    isCompactSearchOpen = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search settings",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width((8f * headerSearchButtonProgress).dp))
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clickable { imagePickerLauncher.launch("image/*") },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier.size(42.dp),
                            shape = CircleShape,
                            color = Primary50,
                            border = BorderStroke(2.dp, Color.White),
                            shadowElevation = 4.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (profileImageModel != null) {
                                    SubcomposeAsyncImage(
                                        model = profileImageModel,
                                        contentDescription = "Profile Picture",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                        error = {
                                            Text(
                                                text = userProfile.displayName.take(1).uppercase().ifBlank { "V" },
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.Black,
                                                color = Primary700
                                            )
                                        }
                                    )
                                } else {
                                    Text(
                                        text = userProfile.displayName.take(1).uppercase().ifBlank { "V" },
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Primary700
                                    )
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(15.dp),
                            shape = CircleShape,
                            color = Primary500,
                            border = BorderStroke(1.2.dp, Color.White)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.PhotoCamera,
                                    contentDescription = "Change photo",
                                    tint = Color.White,
                                    modifier = Modifier.size(9.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Scrollable Area: Search Bar + 3 Frosted Quick Tiles (scroll away naturally) + Bento Settings Cards
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
            ) {
                // 2A. Scrollable Curved Wave Continuation (clipped cleanly so wave covers only 50% of 3 Frosted Tiles)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds()
                ) {
                    Canvas(
                        modifier = Modifier
                            .matchParentSize()
                            .clipToBounds()
                    ) {
                        val w = size.width
                        val h = size.height
                        val offsetTop = pinnedHeaderHeightPx.toFloat()
                        val totalSpanH = offsetTop + 168.dp.toPx()

                        drawRect(color = CanvasLight)

                        val waveEdgeY = if (showQuickTiles) h - 57.dp.toPx() else h - 12.dp.toPx()
                        val waveDipY = if (showQuickTiles) h - 46.dp.toPx() else h - 2.dp.toPx()
                        val waveRightY = if (showQuickTiles) h - 62.dp.toPx() else h - 16.dp.toPx()

                        val wavePath = Path().apply {
                            moveTo(0f, 0f)
                            lineTo(w, 0f)
                            lineTo(w, waveRightY)
                            cubicTo(
                                w * 0.72f, waveEdgeY + 6.dp.toPx(),
                                w * 0.34f, waveDipY + 8.dp.toPx(),
                                0f, waveEdgeY
                            )
                            close()
                        }

                        clipPath(wavePath) {
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(Primary500, Primary700),
                                    start = Offset(0f, -offsetTop),
                                    end = Offset(w * 0.65f, totalSpanH - offsetTop)
                                )
                            )
                            drawCircle(
                                brush = Brush.linearGradient(
                                    colors = WaveAccentColors,
                                    start = Offset(w * 0.62f, -offsetTop),
                                    end = Offset(w, totalSpanH * 0.92f - offsetTop)
                                ),
                                radius = w * 0.50f,
                                center = Offset(w * 1.03f, 88.dp.toPx() - offsetTop)
                            )
                            drawCircle(
                                color = WaveOverlayColor.copy(alpha = 0.20f),
                                radius = w * 0.44f,
                                center = Offset(w * 0.14f, 28.dp.toPx() - offsetTop)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp)
                            .padding(top = 4.dp, bottom = if (showQuickTiles) 6.dp else 14.dp)
                    ) {
                        val searchPillProgress = (1f - collapseProgress * 1.25f).coerceIn(0f, 1f)

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .graphicsLayer {
                                    alpha = searchPillProgress
                                    val s = 1f - (1f - searchPillProgress) * 0.06f
                                    scaleX = s
                                    scaleY = s
                                }
                                .shadow(
                                    elevation = if (isPitchBlackTheme) 0.dp else (8f * searchPillProgress).dp,
                                    shape = RoundedCornerShape(22.dp),
                                    ambientColor = Primary700.copy(alpha = 0.16f),
                                    spotColor = Primary700.copy(alpha = 0.20f)
                                ),
                            shape = RoundedCornerShape(22.dp),
                            color = CardWhite,
                            border = if (isPitchBlackTheme) BorderStroke(0.9.dp, BorderLight) else null
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "Search PIN, Fortress, Backup...",
                                            fontSize = 13.sp,
                                            color = TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = TextDark
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Clear search",
                                            tint = TextMuted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (showQuickTiles) {
                            Spacer(modifier = Modifier.height(14.dp))

                            // 3 Signature Frosted Translucent Quick Action Tiles (50% over curved wave)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SettingsFrostedTile(
                                    modifier = Modifier.weight(1f),
                                    icon = Icons.Default.Lock,
                                    title = "Security",
                                    subtitle = "$securityActiveCount/3 Active",
                                    iconTint = Primary500,
                                    badgeBg = Primary50,
                                    onClick = { activeSheet = SettingsActiveSheet.BIOMETRIC_CONFIRM }
                                )
                                SettingsFrostedTile(
                                    modifier = Modifier.weight(1f),
                                    icon = Icons.Default.Backup,
                                    title = "Snapshot",
                                    subtitle = if (isAutoBackupConfigured) "Weekly On" else "Create JSON",
                                    iconTint = CyanWave,
                                    badgeBg = CyanWaveSoft,
                                    onClick = {
                                        exportPassphraseInput = ""
                                        exportConfirmPassphraseInput = ""
                                        exportAsPlainJson = false
                                        exportPassphraseError = null
                                        showExportPassphraseDialog = true
                                    }
                                )
                                SettingsFrostedTile(
                                    modifier = Modifier.weight(1f),
                                    icon = Icons.Default.TableChart,
                                    title = "Export",
                                    subtitle = "XLSX & CSV",
                                    iconTint = Success500,
                                    badgeBg = Success100,
                                    onClick = { showQuickExportDialog = true }
                                )
                            }
                        }
                    }
                }

                // 2B. Grouped Bento Cards Stack
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(top = 12.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    var renderedAnyCard = false

                // Vault & Strategy
                val strategyRows = buildList<@Composable () -> Unit> {
                    if (matchesSearch("3-vault", "strategy", "mode", "simple", "vault")) {
                        add {
                            SettingsBentoSwitchRow(
                                icon = Icons.Default.Layers,
                                iconBg = Primary50,
                                iconTint = Primary500,
                                title = "3-Vault Strategy Mode",
                                isChecked = is3VaultActive,
                                onToggle = { activeSheet = SettingsActiveSheet.VAULT_STRATEGY },
                                onClick = { activeSheet = SettingsActiveSheet.VAULT_STRATEGY }
                            )
                        }
                    }
                    if (matchesSearch("fortress", "liquid", "cap", "auto-sweep", "sweep")) {
                        add {
                            SettingsBentoNavRow(
                                icon = Icons.Default.AccountBalanceWallet,
                                iconBg = Primary50,
                                iconTint = Primary700,
                                title = "Fortress Liquid Cap",
                                value = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", autoSweepLimit)}",
                                onClick = { activeSheet = SettingsActiveSheet.AUTO_SWEEP_THRESHOLD }
                            )
                        }
                    }
                    if (matchesSearch("fortress", "safety net", "target", "runway", "emergency", "months")) {
                        add {
                            SettingsBentoNavRow(
                                icon = Icons.Default.CheckCircle,
                                iconBg = Success100,
                                iconTint = Success500,
                                title = "Safety Net Target",
                                value = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", fortressTarget)} ($fortressTargetLabel)",
                                onClick = { activeSheet = SettingsActiveSheet.FORTRESS_SAFETY_NET }
                            )
                        }
                    }
                    if (matchesSearch("corporate", "float", "advance", "claim", "reimbursement")) {
                        add {
                            SettingsBentoNavRow(
                                icon = Icons.Default.Work,
                                iconBg = Warning100,
                                iconTint = Warning700,
                                title = "Corporate Float",
                                value = floatSummary,
                                onClick = { showCorporateFloatSheet = true }
                            )
                        }
                    }
                    if (matchesSearch("connected", "accounts", "vaults", "bank")) {
                        add {
                            SettingsBentoNavRow(
                                icon = Icons.Default.AccountBalanceWallet,
                                iconBg = Primary50,
                                iconTint = CyanWave,
                                title = "Vault Accounts",
                                value = "Manage",
                                onClick = onNavigateToVaults
                            )
                        }
                    }
                }
                if (strategyRows.isNotEmpty()) {
                    renderedAnyCard = true
                    SettingsBentoSection(
                        title = "Vault & Strategy",
                        statusText = if (is3VaultActive) "Active" else "Simple",
                        statusColor = if (is3VaultActive) Success700 else TextMuted,
                        onStatusClick = { activeSheet = SettingsActiveSheet.VAULT_STRATEGY },
                        rows = strategyRows
                    )
                }

                // Security & Privacy
                val securityRows = buildList<@Composable () -> Unit> {
                    if (matchesSearch("biometric", "fingerprint", "face", "unlock", "security")) {
                        add {
                            SettingsBentoSwitchRow(
                                icon = Icons.Default.Lock,
                                iconBg = Success100,
                                iconTint = Success500,
                                title = "Biometric Authentication",
                                isChecked = userProfile.isBiometricEnabled,
                                onToggle = { shouldEnable ->
                                    if (shouldEnable) {
                                        if (!viewModel.securityManager.canAuthenticateWithBiometrics(context)) {
                                            Toast.makeText(context, "Biometrics not available on this device", Toast.LENGTH_SHORT).show()
                                        } else {
                                            triggerBiometricVerificationScan(
                                                context = context,
                                                onSuccess = {
                                                    viewModel.securityManager.setBiometricEnabled(true)
                                                    viewModel.updateBiometricEnabled(true)
                                                    Toast.makeText(context, "Biometric unlock activated", Toast.LENGTH_SHORT).show()
                                                },
                                                onFailure = { errorMsg ->
                                                    Toast.makeText(context, errorMsg, Toast.LENGTH_SHORT).show()
                                                }
                                            )
                                        }
                                    } else {
                                        viewModel.securityManager.setBiometricEnabled(false)
                                        viewModel.updateBiometricEnabled(false)
                                        Toast.makeText(context, "Biometrics disabled", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onClick = { activeSheet = SettingsActiveSheet.BIOMETRIC_CONFIRM }
                            )
                        }
                    }
                    if (matchesSearch("pin", "master pin", "passcode", "password", "modify", "security")) {
                        add {
                            SettingsBentoNavRow(
                                icon = Icons.Default.Lock,
                                iconBg = Primary50,
                                iconTint = Primary500,
                                title = "Master PIN Passcode",
                                value = "Modify PIN",
                                onClick = { activeSheet = SettingsActiveSheet.CHANGE_PIN }
                            )
                        }
                    }
                    if (matchesSearch("anti-spy", "screen", "capture", "screenshot", "privacy", "security")) {
                        add {
                            SettingsBentoSwitchRow(
                                icon = Icons.Default.Warning,
                                iconBg = Primary50,
                                iconTint = CyanWave,
                                title = "Anti-Spy Screen Protection",
                                isChecked = !userProfile.isScreenCaptureAllowed,
                                onToggle = { isAntiSpyChecked ->
                                    viewModel.updateScreenCaptureAllowed(!isAntiSpyChecked)
                                    Toast.makeText(
                                        context,
                                        if (isAntiSpyChecked) "Anti-spy protection enabled" else "Screen capture allowed",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )
                        }
                    }
                }
                if (securityRows.isNotEmpty()) {
                    renderedAnyCard = true
                    SettingsBentoSection(
                        title = "Security & Privacy",
                        statusText = if (securityActiveCount == 3) "Protected" else "$securityActiveCount/3 Active",
                        statusColor = if (securityActiveCount >= 2) Success700 else Warning700,
                        onStatusClick = { activeSheet = SettingsActiveSheet.BIOMETRIC_CONFIRM },
                        rows = securityRows
                    )
                }

                // Profile & Appearance (De-duplicated: combines profile + salary, plus Pitch Black AMOLED toggle)
                val profileRows = buildList<@Composable () -> Unit> {
                    if (matchesSearch("personal", "name", "email", "dob", "salary", "monthly", "income", "inflow", "profile", userProfile.displayName)) {
                        add {
                            SettingsBentoNavRow(
                                icon = Icons.Default.Person,
                                iconBg = Primary50,
                                iconTint = Primary500,
                                title = "Profile & Monthly Salary",
                                value = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", userProfile.baseMonthlyIncome)}/mo",
                                onClick = { activeSheet = SettingsActiveSheet.PERSONAL_INFO }
                            )
                        }
                    }
                    if (matchesSearch("country", "currency", "region", "symbol", userProfile.currencySymbol)) {
                        add {
                            SettingsBentoNavRow(
                                icon = Icons.Default.Person,
                                iconBg = Success100,
                                iconTint = Success500,
                                title = "Country & Primary Currency",
                                value = "${userProfile.currencySymbol} Currency",
                                onClick = { activeSheet = SettingsActiveSheet.COUNTRY_CURRENCY_PICKER }
                            )
                        }
                    }
                    if (matchesSearch("theme", "color", "light", "palette", "rose", "crimson", "emerald", "green", "violet", "purple", "appearance", selectedLightTheme.displayName)) {
                        add {
                            SettingsLightThemePickerRow(
                                selectedTheme = selectedLightTheme,
                                isPitchBlackActive = isPitchBlackTheme,
                                onSelectTheme = { theme ->
                                    viewModel.setLightTheme(theme, disablePitchBlack = true)
                                    Toast.makeText(
                                        context,
                                        "${theme.displayName} theme active",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )
                        }
                    }
                    if (matchesSearch("pitch", "black", "theme", "dark", "amoled", "night", "appearance", "mode")) {
                        add {
                            SettingsBentoSwitchRow(
                                icon = Icons.Default.DarkMode,
                                iconBg = Primary50,
                                iconTint = PrimaryTextOnSoft,
                                title = "Pitch Black Theme (AMOLED)",
                                isChecked = isPitchBlackTheme,
                                onToggle = { shouldEnable ->
                                    viewModel.setPitchBlackTheme(shouldEnable)
                                    Toast.makeText(
                                        context,
                                        if (shouldEnable) "Pitch Black theme active" else "${selectedLightTheme.displayName} light theme active",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )
                        }
                    }
                }
                if (profileRows.isNotEmpty()) {
                    renderedAnyCard = true
                    SettingsBentoSection(
                        title = "Profile & Appearance",
                        statusText = if (isPitchBlackTheme) "AMOLED" else selectedLightTheme.displayName,
                        statusColor = PrimaryTextOnSoft,
                        onStatusClick = { activeSheet = SettingsActiveSheet.PERSONAL_INFO },
                        rows = profileRows
                    )
                }

                // Reminders & System
                val reminderRows = buildList<@Composable () -> Unit> {
                    if (matchesSearch("daily", "review", "reminder", "time", "alert", reminderTime)) {
                        add {
                            SettingsBentoSwitchRow(
                                icon = Icons.Outlined.Notifications,
                                iconBg = Primary50,
                                iconTint = Primary500,
                                title = "Daily Review ($reminderTime)",
                                isChecked = userProfile.reminderEnabled,
                                onToggle = { shouldEnable ->
                                    if (shouldEnable) {
                                        checkAndRequestNotificationPermission {
                                            val updated = userProfile.copy(id = 1, reminderEnabled = true)
                                            viewModel.saveUserProfile(updated)
                                            ReminderScheduler.scheduleDailyReminder(
                                                context.applicationContext,
                                                updated.reminderHour,
                                                updated.reminderMinute
                                            )
                                            Toast.makeText(context, "Daily reminder active for $reminderTime", Toast.LENGTH_SHORT).show()
                                        }
                                    } else {
                                        val updated = userProfile.copy(id = 1, reminderEnabled = false)
                                        viewModel.saveUserProfile(updated)
                                        if (!updated.isAutoPayReminderEnabled) {
                                            ReminderScheduler.cancelReminder(context.applicationContext)
                                        }
                                        Toast.makeText(context, "Daily reminder turned off", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onClick = { activeSheet = SettingsActiveSheet.DAILY_REMINDER }
                            )
                        }
                    }
                    if (matchesSearch("autopay", "bill", "due", "alert", "reminder")) {
                        add {
                            SettingsBentoSwitchRow(
                                icon = Icons.Outlined.Notifications,
                                iconBg = Success100,
                                iconTint = Success500,
                                title = "AutoPay Bill Alerts (48h)",
                                isChecked = userProfile.isAutoPayReminderEnabled,
                                onToggle = { shouldEnable ->
                                    if (shouldEnable) {
                                        checkAndRequestNotificationPermission {
                                            val updated = userProfile.copy(id = 1, isAutoPayReminderEnabled = true)
                                            viewModel.saveUserProfile(updated)
                                            ReminderScheduler.scheduleDailyReminder(
                                                context.applicationContext,
                                                updated.reminderHour,
                                                updated.reminderMinute
                                            )
                                            Toast.makeText(context, "AutoPay alerts enabled", Toast.LENGTH_SHORT).show()
                                        }
                                    } else {
                                        val updated = userProfile.copy(id = 1, isAutoPayReminderEnabled = false)
                                        viewModel.saveUserProfile(updated)
                                        if (!updated.reminderEnabled) {
                                            ReminderScheduler.cancelReminder(context.applicationContext)
                                        }
                                        Toast.makeText(context, "AutoPay alerts disabled", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }
                    }
                    if (matchesSearch("overrun", "budget", "warning", "alert")) {
                        add {
                            SettingsBentoSwitchRow(
                                icon = Icons.Default.Warning,
                                iconBg = Warning100,
                                iconTint = Warning700,
                                title = "Budget Overrun Warnings",
                                isChecked = userProfile.isOverrunWarningEnabled,
                                onToggle = { shouldEnable ->
                                    val updated = userProfile.copy(id = 1, isOverrunWarningEnabled = shouldEnable)
                                    viewModel.saveUserProfile(updated)
                                    Toast.makeText(context, if (shouldEnable) "Overrun warnings enabled" else "Overrun warnings disabled", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                    if (matchesSearch("test", "notification", "trigger", "alert")) {
                        add {
                            SettingsBentoNavRow(
                                icon = Icons.Outlined.Notifications,
                                iconBg = Primary50,
                                iconTint = CyanWave,
                                title = "Send Test Notification Now",
                                value = "Trigger",
                                onClick = {
                                    checkAndRequestNotificationPermission {
                                        ReminderScheduler.triggerImmediateTestNotification(context.applicationContext)
                                        Toast.makeText(context, "Test alert sent! Check your notification shade.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }
                    }
                    if ((isIgnoringBatteryOptimizations || normalizedQuery.isNotBlank()) &&
                        matchesSearch("battery", "optimization", "unrestricted", "alarm", "os")
                    ) {
                        add {
                            SettingsBentoNavRow(
                                icon = Icons.Default.BatteryAlert,
                                iconBg = if (isIgnoringBatteryOptimizations) Success100 else Warning100,
                                iconTint = if (isIgnoringBatteryOptimizations) Success500 else Warning700,
                                title = "Battery Optimization",
                                value = if (isIgnoringBatteryOptimizations) "Unrestricted" else "Optimize",
                                valueChipBg = if (isIgnoringBatteryOptimizations) Success100 else Warning100,
                                valueChipColor = if (isIgnoringBatteryOptimizations) Success700 else Warning700,
                                onClick = { openBatteryOptimizationSettings(context) }
                            )
                        }
                    }
                    if (matchesSearch("android", "notification", "channel", "system")) {
                        add {
                            SettingsBentoNavRow(
                                icon = Icons.Outlined.Notifications,
                                iconBg = Primary50,
                                iconTint = Primary700,
                                title = "System Notification Channel",
                                value = "Android OS",
                                onClick = { openNotificationSettings(context) }
                            )
                        }
                    }
                }
                if (reminderRows.isNotEmpty()) {
                    renderedAnyCard = true
                    SettingsBentoSection(
                        title = "Reminders & System",
                        statusText = if (isOsHealthy) "OS Healthy" else "Check OS",
                        statusColor = if (isOsHealthy) Success700 else Warning700,
                        onStatusClick = { activeSheet = SettingsActiveSheet.DAILY_REMINDER },
                        rows = reminderRows,
                        extraFooter = {
                            if (!canScheduleExactAlarms && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { openExactAlarmSettings(context) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = Warning100,
                                    border = BorderStroke(0.6.dp, Warning500)
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Warning, contentDescription = null, tint = Warning700, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Exact Alarms restricted by Android OS",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TextDark
                                            )
                                            Text(
                                                text = "Tap to grant permission so alarms fire on the exact minute.",
                                                fontSize = 10.5.sp,
                                                color = TextMuted,
                                                lineHeight = 14.sp
                                            )
                                        }
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Warning700, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            if (!isIgnoringBatteryOptimizations && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { openBatteryOptimizationSettings(context) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = SoftTealLight,
                                    border = BorderStroke(0.6.dp, SoftTeal)
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.BatteryAlert, contentDescription = null, tint = SoftTeal, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Battery Optimization Active",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TextDark
                                            )
                                            Text(
                                                text = "Tap to exempt MyFin so background battery savers do not kill scheduled alarms.",
                                                fontSize = 10.5.sp,
                                                color = TextMuted,
                                                lineHeight = 14.sp
                                            )
                                        }
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = SoftTeal, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    )
                }

                // Auto-Backup & Recovery (Manual Snapshot & XLSX/CSV live cleanly on the top pinned tiles, shown here only when searching)
                val backupRows = buildList<@Composable () -> Unit> {
                    if (matchesSearch("weekly", "auto-backup", "backup", "local", "rolling")) {
                        add {
                            SettingsBentoSwitchRow(
                                icon = Icons.Default.Backup,
                                iconBg = Primary50,
                                iconTint = Primary500,
                                title = "Weekly Local Auto-Backup",
                                isChecked = isAutoBackupConfigured,
                                onToggle = { shouldEnable ->
                                    if (shouldEnable) {
                                        if (userProfile.autoBackupTreeUri.isNullOrBlank()) {
                                            autoBackupFolderLauncher.launch(null)
                                        } else {
                                            viewModel.updateAutoBackupConfig(context, true, userProfile.autoBackupTreeUri)
                                            Toast.makeText(context, "Weekly auto-backup enabled", Toast.LENGTH_SHORT).show()
                                        }
                                    } else {
                                        viewModel.updateAutoBackupConfig(context, false, userProfile.autoBackupTreeUri)
                                        Toast.makeText(context, "Weekly auto-backup paused", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }
                    }
                    if (matchesSearch("folder", "auto-backup", "backup", "directory")) {
                        add {
                            SettingsBentoNavRow(
                                icon = Icons.Default.Backup,
                                iconBg = Primary50,
                                iconTint = CyanWave,
                                title = "Auto-Backup Folder",
                                value = if (userProfile.autoBackupTreeUri.isNullOrBlank()) "Select Folder" else "Change Folder",
                                onClick = { autoBackupFolderLauncher.launch(null) }
                            )
                        }
                    }
                    if (matchesSearch("restore", "import", "snapshot", "json", "backup")) {
                        add {
                            SettingsBentoNavRow(
                                icon = Icons.Default.Backup,
                                iconBg = Primary50,
                                iconTint = Primary700,
                                title = "Restore Vault Snapshot",
                                value = "Import JSON",
                                onClick = {
                                    jsonRestoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                }
                            )
                        }
                    }
                    if (normalizedQuery.isNotBlank() && matchesSearch("snapshot", "json", "encrypted", "backup", "export")) {
                        add {
                            SettingsBentoNavRow(
                                icon = Icons.Default.Lock,
                                iconBg = Success100,
                                iconTint = Success500,
                                title = "Create Full Vault Snapshot (.json)",
                                value = "Encrypted / JSON",
                                onClick = {
                                    exportPassphraseInput = ""
                                    exportConfirmPassphraseInput = ""
                                    exportAsPlainJson = false
                                    exportPassphraseError = null
                                    showExportPassphraseDialog = true
                                }
                            )
                        }
                    }
                    if (normalizedQuery.isNotBlank() && matchesSearch("excel", "xlsx", "statement", "export", "report")) {
                        add {
                            SettingsBentoNavRow(
                                icon = Icons.Default.TableChart,
                                iconBg = Success100,
                                iconTint = Success700,
                                title = "Export Excel Statement (.xlsx)",
                                value = "All-Time",
                                onClick = {
                                    val timeStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                    xlsxExportLauncher.launch("MyFin_Statement_$timeStamp.xlsx")
                                }
                            )
                        }
                    }
                    if (normalizedQuery.isNotBlank() && matchesSearch("csv", "ledger", "export", "statement", "report")) {
                        add {
                            SettingsBentoNavRow(
                                icon = Icons.Default.TableChart,
                                iconBg = Primary50,
                                iconTint = Primary500,
                                title = "Export Universal Ledger (.csv)",
                                value = "All-Time",
                                onClick = {
                                    val timeStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                    csvExportLauncher.launch("MyFin_Ledger_$timeStamp.csv")
                                }
                            )
                        }
                    }
                }
                if (backupRows.isNotEmpty()) {
                    renderedAnyCard = true
                    SettingsBentoSection(
                        title = "Auto-Backup & Recovery",
                        statusText = if (isAutoBackupConfigured) "Protected" else "Manual",
                        statusColor = if (isAutoBackupConfigured) Success700 else TextMuted,
                        onStatusClick = {
                            exportPassphraseInput = ""
                            exportConfirmPassphraseInput = ""
                            exportAsPlainJson = false
                            exportPassphraseError = null
                            showExportPassphraseDialog = true
                        },
                        rows = backupRows,
                        extraFooter = {
                            if (isAutoBackupConfigured) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = Primary50,
                                    border = BorderStroke(0.7.dp, Primary500.copy(alpha = 0.25f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Local Rolling Backup Active",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Primary700
                                            )
                                            Text(
                                                text = lastAutoBackupLabel,
                                                fontSize = 10.5.sp,
                                                color = TextMuted
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                WorkManager.getInstance(context.applicationContext)
                                                    .enqueue(OneTimeWorkRequestBuilder<AutoBackupWorker>().build())
                                                Toast.makeText(context, "Running local backup in background...", Toast.LENGTH_SHORT).show()
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                        ) {
                                            Text("Run Now", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Primary500)
                                        }
                                    }
                                }
                            }
                        }
                    )
                }

                if (!renderedAnyCard && normalizedQuery.isNotBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = CardWhite,
                        border = BorderStroke(0.8.dp, BorderLight)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No settings match \"$searchQuery\"",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextDark,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(onClick = { searchQuery = "" }) {
                                Text("Show All Settings", color = Primary500, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                    AppBrandingFooter(
                        modifier = Modifier.fillMaxWidth(),
                        version = "v${BuildConfig.VERSION_NAME}",
                        showIcon = true
                    )
                }
            }

            // Subtle top & bottom fade scrims (top scrim appears only once scrolled past the wave hero)
            if (isScrolledPastSearch) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(CanvasLight, CanvasLight.copy(alpha = 0f))
                            )
                        )
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(CanvasLight.copy(alpha = 0f), CanvasLight)
                        )
                    )
            )
        }

        // 3. Pinned Bottom Lock Vault CTA & Utility Row
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(CanvasLight)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(top = 4.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .shadow(
                        elevation = 10.dp,
                        shape = RoundedCornerShape(25.dp),
                        ambientColor = Primary500.copy(alpha = 0.35f),
                        spotColor = Primary700.copy(alpha = 0.40f)
                    )
                    .clip(RoundedCornerShape(25.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Primary500, Primary700)
                        )
                    )
                    .clickable {
                        viewModel.lockApp()
                        Toast.makeText(context, "Vault Locked", Toast.LENGTH_SHORT).show()
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Lock Vault",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onNavigateToGuide() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "User Guide",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextMuted
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { activeSheet = SettingsActiveSheet.RESET_CONFIRM }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteForever,
                        contentDescription = null,
                        tint = Error500,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Reset Vault",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Error500
                    )
                }
            }
        }
    }

    // Compact Branded Export Format Chooser Dialog (from Frosted Export Tile)
    if (showQuickExportDialog) {
        SettingsCompactDialog(
            onDismiss = { showQuickExportDialog = false },
            icon = Icons.Default.TableChart,
            iconTint = Success500,
            iconBg = Success100,
            title = "Export Statements",
            subtitle = "Choose format for your offline ledger"
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        showQuickExportDialog = false
                        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        xlsxExportLauncher.launch("MyFin_Statement_$timeStamp.xlsx")
                    },
                shape = RoundedCornerShape(14.dp),
                color = Success100.copy(alpha = 0.7f),
                border = BorderStroke(0.9.dp, Success500.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Excel Statement (.xlsx)", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = TextDark)
                        Text("Formatted multi-sheet workbook", fontSize = 11.sp, color = Success700)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Success700, modifier = Modifier.size(18.dp))
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        showQuickExportDialog = false
                        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        csvExportLauncher.launch("MyFin_Ledger_$timeStamp.csv")
                    },
                shape = RoundedCornerShape(14.dp),
                color = Primary50,
                border = BorderStroke(0.9.dp, Primary500.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Universal Ledger (.csv)", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = TextDark)
                        Text("Lightweight spreadsheet format", fontSize = 11.sp, color = Primary700)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Primary700, modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    // Compact Branded Export Snapshot Passphrase Dialog
    if (showExportPassphraseDialog) {
        SettingsCompactDialog(
            onDismiss = { showExportPassphraseDialog = false },
            icon = Icons.Default.Lock,
            iconTint = Primary500,
            iconBg = Primary50,
            title = "Protect Vault Snapshot",
            subtitle = if (exportAsPlainJson) "Unencrypted JSON mode active" else "AES-256-GCM encrypted backup"
        ) {
            if (exportAsPlainJson) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = Warning100,
                    border = BorderStroke(0.7.dp, Warning500)
                ) {
                    Text(
                        text = "Unencrypted JSON can be read by anyone with access to the file.",
                        fontSize = 11.5.sp,
                        color = Warning700,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            } else {
                OutlinedTextField(
                    value = exportPassphraseInput,
                    onValueChange = {
                        exportPassphraseInput = it
                        exportPassphraseError = null
                    },
                    label = { Text("Passphrase (min 6 chars)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = settingsTextFieldColors()
                )
                OutlinedTextField(
                    value = exportConfirmPassphraseInput,
                    onValueChange = {
                        exportConfirmPassphraseInput = it
                        exportPassphraseError = null
                    },
                    label = { Text("Confirm Passphrase", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = settingsTextFieldColors()
                )
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        exportAsPlainJson = !exportAsPlainJson
                        exportPassphraseError = null
                    },
                shape = RoundedCornerShape(14.dp),
                color = CanvasLight,
                border = BorderStroke(0.8.dp, BorderLight)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Export unencrypted JSON",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextDark
                    )
                    Switch(
                        checked = exportAsPlainJson,
                        onCheckedChange = {
                            exportAsPlainJson = it
                            exportPassphraseError = null
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Primary500,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Neutral300,
                            uncheckedBorderColor = Color.Transparent
                        )
                    )
                }
            }

            if (exportPassphraseError != null) {
                Text(
                    text = exportPassphraseError.orEmpty(),
                    color = Error500,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            SettingsDialogActionsRow(
                cancelText = "Cancel",
                confirmText = "Choose Folder",
                onCancel = { showExportPassphraseDialog = false },
                onConfirm = {
                    val isValid = if (!exportAsPlainJson) {
                        val cleanPass = exportPassphraseInput.trim()
                        when {
                            cleanPass.length < 6 -> {
                                exportPassphraseError = "Passphrase must be at least 6 characters."
                                false
                            }
                            cleanPass != exportConfirmPassphraseInput.trim() -> {
                                exportPassphraseError = "Passphrases do not match."
                                false
                            }
                            else -> {
                                pendingBackupPassphrase = cleanPass
                                true
                            }
                        }
                    } else {
                        pendingBackupPassphrase = null
                        true
                    }
                    if (isValid) {
                        showExportPassphraseDialog = false
                        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        val prefix = if (exportAsPlainJson) "MyFin_Backup" else "MyFin_EncryptedBackup"
                        jsonBackupLauncher.launch("${prefix}_$timeStamp.json")
                    }
                }
            )
        }
    }

    // Compact Branded Restore Backup Confirmation Dialog
    if (showRestoreConfirmDialog && pendingRestoreUri != null) {
        val dismissRestore = {
            showRestoreConfirmDialog = false
            pendingRestoreUri = null
            pendingRestoreRequiresPassphrase = false
            restorePassphraseInput = ""
            restorePassphraseError = null
        }
        SettingsCompactDialog(
            onDismiss = dismissRestore,
            icon = Icons.Default.Backup,
            iconTint = Primary500,
            iconBg = Primary50,
            title = "Restore Vault Snapshot?",
            subtitle = "Replaces current ledger & settings"
        ) {
            Text(
                text = "All existing transactions, accounts, notes, and plans will be replaced with the selected snapshot.",
                fontSize = 12.sp,
                color = TextMuted,
                lineHeight = 16.sp
            )
            if (pendingRestoreRequiresPassphrase) {
                OutlinedTextField(
                    value = restorePassphraseInput,
                    onValueChange = {
                        restorePassphraseInput = it
                        restorePassphraseError = null
                    },
                    label = { Text("Decryption Passphrase", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = settingsTextFieldColors()
                )
            }
            if (restorePassphraseError != null) {
                Text(
                    text = restorePassphraseError.orEmpty(),
                    color = Error500,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            SettingsDialogActionsRow(
                cancelText = "Cancel",
                confirmText = if (pendingRestoreRequiresPassphrase) "Decrypt & Restore" else "Restore",
                onCancel = dismissRestore,
                onConfirm = {
                    val uriToRestore = pendingRestoreUri
                    if (uriToRestore != null) {
                        if (pendingRestoreRequiresPassphrase && restorePassphraseInput.isBlank()) {
                            restorePassphraseError = "Enter your backup passphrase to decrypt."
                        } else {
                            viewModel.restoreVaultFromEncryptedJson(
                                context = context,
                                uri = uriToRestore,
                                passphrase = if (pendingRestoreRequiresPassphrase) restorePassphraseInput else null
                            ) { success: Boolean, msg: String ->
                                if (success) {
                                    dismissRestore()
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                } else if (msg == "NEEDS_PASSPHRASE") {
                                    pendingRestoreRequiresPassphrase = true
                                    restorePassphraseError = "This snapshot is encrypted. Enter passphrase."
                                } else {
                                    restorePassphraseError = msg
                                }
                            }
                        }
                    }
                }
            )
        }
    }

    // Modify PIN Modal Sheet
    if (activeSheet == SettingsActiveSheet.CHANGE_PIN) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var isCurrentAuthVerified by remember { mutableStateOf(false) }
        var useDobFallback by remember { mutableStateOf(false) }

        var currentPinInput by remember { mutableStateOf("") }
        var verifyDobInput by remember { mutableStateOf("") }
        var newPinInput by remember { mutableStateOf("") }
        var confirmPinInput by remember { mutableStateOf("") }
        var pinErrorMessage by remember { mutableStateOf<String?>(null) }

        AppModalBottomSheet(
            onDismissRequest = { activeSheet = SettingsActiveSheet.NONE },
            sheetState = sheetState,
            cornerRadius = 28.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp)
            ) {
                Text("Modify Master PIN", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextDark)
                Text(
                    if (!isCurrentAuthVerified) "Verify your identity before changing passcode" else "Enter and confirm your new 4-6 digit passcode",
                    fontSize = 12.sp,
                    color = TextMuted
                )

                Spacer(modifier = Modifier.height(16.dp))

                if (!isCurrentAuthVerified) {
                    if (!useDobFallback) {
                        OutlinedTextField(
                            value = currentPinInput,
                            onValueChange = { if (it.length <= 6) { currentPinInput = it.filter { ch -> ch.isDigit() }; pinErrorMessage = null } },
                            label = { Text("Enter Current Master PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            colors = settingsTextFieldColors()
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        TextButton(
                            onClick = { useDobFallback = true; pinErrorMessage = null },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Forgot current PIN? Use DOB recovery", fontSize = 11.5.sp, color = Primary600)
                        }
                    } else {
                        OutlinedTextField(
                            value = verifyDobInput,
                            onValueChange = { verifyDobInput = it; pinErrorMessage = null },
                            label = { Text("Recovery Key (DOB: DD/MM/YYYY or YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = settingsTextFieldColors()
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        TextButton(
                            onClick = { useDobFallback = false; pinErrorMessage = null },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Verify with Current PIN instead", fontSize = 11.5.sp, color = Primary600)
                        }
                    }

                    if (pinErrorMessage != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(pinErrorMessage.orEmpty(), color = Error500, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = {
                            if (!useDobFallback) {
                                val lockout = viewModel.securityManager.getRemainingPinLockoutSeconds()
                                if (lockout > 0L) {
                                    pinErrorMessage = "Too many attempts. Try again in ${lockout}s."
                                } else if (viewModel.securityManager.verifyPin(currentPinInput)) {
                                    isCurrentAuthVerified = true
                                    pinErrorMessage = null
                                } else {
                                    pinErrorMessage = "Incorrect Master PIN."
                                }
                            } else {
                                val dobLockout = viewModel.securityManager.getRemainingDobLockoutSeconds()
                                if (dobLockout > 0L) {
                                    pinErrorMessage = "Too many attempts. Try again in ${dobLockout}s."
                                } else if (viewModel.securityManager.verifyRecoveryDob(verifyDobInput, userProfile.dateOfBirth)) {
                                    isCurrentAuthVerified = true
                                    pinErrorMessage = null
                                } else {
                                    pinErrorMessage = "DOB verification failed."
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                    ) {
                        Text("Verify Identity", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                    }
                } else {
                    OutlinedTextField(
                        value = newPinInput,
                        onValueChange = { if (it.length <= 6) { newPinInput = it.filter { ch -> ch.isDigit() }; pinErrorMessage = null } },
                        label = { Text("New Master PIN (4-6 digits)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        colors = settingsTextFieldColors()
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = confirmPinInput,
                        onValueChange = { if (it.length <= 6) { confirmPinInput = it.filter { ch -> ch.isDigit() }; pinErrorMessage = null } },
                        label = { Text("Confirm New PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        colors = settingsTextFieldColors()
                    )

                    if (pinErrorMessage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(pinErrorMessage.orEmpty(), color = Error500, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = {
                            if (newPinInput.length < 4) {
                                pinErrorMessage = "New PIN must be at least 4 digits."
                            } else if (newPinInput != confirmPinInput) {
                                pinErrorMessage = "PIN confirmation does not match."
                            } else {
                                viewModel.saveMasterPin(newPinInput)
                                activeSheet = SettingsActiveSheet.NONE
                                Toast.makeText(context, "Master PIN updated successfully", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                    ) {
                        Text("Save New PIN", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    // Daily Reminder Time Picker Bottom Sheet
    if (activeSheet == SettingsActiveSheet.DAILY_REMINDER || activeSheet == SettingsActiveSheet.REMINDERS || activeSheet == SettingsActiveSheet.NOTIFICATIONS) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var hourText by remember(userProfile) { mutableStateOf(String.format(Locale.US, "%02d", userProfile.reminderHour)) }
        var minText by remember(userProfile) { mutableStateOf(String.format(Locale.US, "%02d", userProfile.reminderMinute)) }

        AppModalBottomSheet(
            onDismissRequest = { activeSheet = SettingsActiveSheet.NONE },
            sheetState = sheetState,
            cornerRadius = 28.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp)
            ) {
                Text("Daily Expense Review Reminder", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextDark)
                Text("Configure your daily check-in notification time", fontSize = 12.sp, color = TextMuted)

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = Primary50,
                    border = BorderStroke(0.6.dp, Primary200)
                ) {
                    Text(
                        text = "• Alarms are scheduled locally on your device hardware.\n• Zero battery drain, telemetry, or network access.\n• Ensure notification permission is allowed on Android 13+.",
                        fontSize = 11.5.sp,
                        color = TextDark,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = hourText,
                        onValueChange = { input ->
                            if (input.length <= 2) {
                                hourText = input.filter { it.isDigit() }
                            }
                        },
                        label = { Text("Hour (0-23)") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = settingsTextFieldColors()
                    )

                    OutlinedTextField(
                        value = minText,
                        onValueChange = { input ->
                            if (input.length <= 2) {
                                minText = input.filter { it.isDigit() }
                            }
                        },
                        label = { Text("Minute (0-59)") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = settingsTextFieldColors()
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = {
                        val parsedHour = (hourText.toIntOrNull() ?: userProfile.reminderHour).coerceIn(0, 23)
                        val parsedMin = (minText.toIntOrNull() ?: userProfile.reminderMinute).coerceIn(0, 59)

                        checkAndRequestNotificationPermission {
                            val updated = userProfile.copy(
                                id = 1,
                                reminderEnabled = true,
                                reminderHour = parsedHour,
                                reminderMinute = parsedMin
                            )
                            viewModel.saveUserProfile(updated)
                            ReminderScheduler.scheduleDailyReminder(context.applicationContext, parsedHour, parsedMin)
                            Toast.makeText(context, "Daily reminder scheduled for ${String.format(Locale.US, "%02d:%02d", parsedHour, parsedMin)}", Toast.LENGTH_SHORT).show()
                        }
                        activeSheet = SettingsActiveSheet.NONE
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text("Save & Activate Reminder", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                }

                if (userProfile.reminderEnabled) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val updated = userProfile.copy(id = 1, reminderEnabled = false)
                            viewModel.saveUserProfile(updated)
                            if (!updated.isAutoPayReminderEnabled) {
                                ReminderScheduler.cancelReminder(context.applicationContext)
                            }
                            activeSheet = SettingsActiveSheet.NONE
                            Toast.makeText(context, "Daily reminder disabled", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Error700),
                        border = BorderStroke(1.dp, Error500.copy(alpha = 0.5f))
                    ) {
                        Text("Turn Off Daily Reminder", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    // Personal Info Modal Sheet
    if (activeSheet == SettingsActiveSheet.PERSONAL_INFO) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var nameInput by remember(userProfile) { mutableStateOf(userProfile.displayName) }
        var emailInput by remember(userProfile) { mutableStateOf(userProfile.email) }
        var dobInput by remember(userProfile) { mutableStateOf(userProfile.dateOfBirth) }
        var incomeInput by remember(userProfile) {
            mutableStateOf(if (userProfile.baseMonthlyIncome > 0.0) String.format(Locale.US, "%.0f", userProfile.baseMonthlyIncome) else "")
        }

        AppModalBottomSheet(
            onDismissRequest = { activeSheet = SettingsActiveSheet.NONE },
            sheetState = sheetState,
            cornerRadius = 28.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp)
            ) {
                Text("Personal Information", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextDark)
                Text("Configure identity & base cashflow parameters", fontSize = 12.sp, color = TextMuted)

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Display Name") },
                    placeholder = { Text("e.g. Alex Doe") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = settingsTextFieldColors()
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = emailInput,
                    onValueChange = { emailInput = it },
                    label = { Text("Email Address") },
                    placeholder = { Text("e.g. alex@example.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    colors = settingsTextFieldColors()
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = dobInput,
                    onValueChange = { dobInput = it },
                    label = { Text("Date of Birth (YYYY-MM-DD or DD/MM/YYYY)") },
                    placeholder = { Text("DD/MM/YYYY") },
                    supportingText = { Text("Your DOB serves as the immutable security key for PIN resets", fontSize = 10.5.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = settingsTextFieldColors()
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = incomeInput,
                    onValueChange = { input ->
                        val filtered = input.filter { it.isDigit() || it == '.' }
                        val parts = filtered.split('.')
                        incomeInput = if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
                    },
                    label = { Text("Expected Monthly Salary / Inflow (${userProfile.currencySymbol})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = settingsTextFieldColors()
                )

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = {
                        val parsedIncome = incomeInput.toDoubleOrNull() ?: userProfile.baseMonthlyIncome
                        val cleanDob = dobInput.trim()
                        if (cleanDob.isNotBlank()) {
                            viewModel.securityManager.setRecoveryDob(cleanDob)
                        }
                        val updated = userProfile.copy(
                            id = 1,
                            displayName = nameInput.trim().ifBlank { userProfile.displayName },
                            email = emailInput.trim(),
                            dateOfBirth = cleanDob,
                            baseMonthlyIncome = parsedIncome
                        )
                        viewModel.saveUserProfile(updated)
                        activeSheet = SettingsActiveSheet.NONE
                        Toast.makeText(context, "Profile updated successfully", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text("Save Changes", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    // Vault Strategy Sheet
    if (activeSheet == SettingsActiveSheet.VAULT_STRATEGY || activeSheet == SettingsActiveSheet.STRATEGY) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        AppModalBottomSheet(
            onDismissRequest = { activeSheet = SettingsActiveSheet.NONE },
            sheetState = sheetState,
            cornerRadius = 28.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .padding(top = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    NeoclassicalBankCanvas(modifier = Modifier.fillMaxSize())
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = if (is3VaultActive) "3-Vault Strategy Active" else "Simple Mode Active",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    color = TextDark,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = if (is3VaultActive) {
                        "Liquidity is segregated across Operating, Commitments, and Fortress tiers to prevent accidental overspending."
                    } else {
                        "All connected bank accounts are tracked as a single, flat liquidity balance without reserve locks."
                    },
                    fontSize = 12.5.sp,
                    color = TextMuted,
                    textAlign = TextAlign.Center,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )

                Spacer(modifier = Modifier.height(20.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = CanvasLight,
                    border = BorderStroke(0.8.dp, BorderLight)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = Primary600,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (is3VaultActive) Icons.Default.Layers else Icons.Default.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (is3VaultActive) "3-Vault Strategy" else "Simple Mode",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = TextDark
                                )
                                Text(
                                    text = if (is3VaultActive) "Operating • Commitments • Fortress" else "Flat accounts pool",
                                    fontSize = 11.sp,
                                    color = TextMuted
                                )
                            }
                        }

                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = Primary600,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Button(
                    onClick = {
                        val targetMode = if (is3VaultActive) "SIMPLE" else "3-VAULT"
                        val updated = userProfile.copy(id = 1, vaultMode = targetMode)
                        viewModel.saveUserProfile(updated)
                        activeSheet = SettingsActiveSheet.NONE
                        Toast.makeText(context, if (targetMode == "3-VAULT") "Switched to 3-Vault Strategy" else "Switched to Simple Mode", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text(
                        text = if (is3VaultActive) "Switch to Simple Mode" else "Enable 3-Vault Strategy",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    // Auto-Sweep Threshold Sheet
    if (activeSheet == SettingsActiveSheet.AUTO_SWEEP_THRESHOLD) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var thresholdInput by remember(userProfile) {
            mutableStateOf(
                if (userProfile.fortressSweepThreshold > 0.0) {
                    String.format(Locale.US, "%.0f", userProfile.fortressSweepThreshold)
                } else ""
            )
        }

        AppModalBottomSheet(
            onDismissRequest = { activeSheet = SettingsActiveSheet.NONE },
            sheetState = sheetState,
            cornerRadius = 28.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp)
            ) {
                Text("Fortress Liquid Savings Cap", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextDark)
                Text("Sets the liquid savings cushion in your Fortress account. Excess amounts automatically sweep into Emergency Fixed Deposits.", fontSize = 12.sp, color = TextMuted, lineHeight = 16.sp)

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = thresholdInput,
                    onValueChange = { input ->
                        val filtered = input.filter { it.isDigit() || it == '.' }
                        val parts = filtered.split('.')
                        thresholdInput = if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
                    },
                    label = { Text("Liquid Savings Cap (${userProfile.currencySymbol})") },
                    placeholder = { Text("e.g. 25000") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = settingsTextFieldColors()
                )

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = {
                        val parsed = thresholdInput.toDoubleOrNull() ?: 0.0
                        val updated = userProfile.copy(id = 1, fortressSweepThreshold = parsed)
                        viewModel.saveUserProfile(updated)
                        activeSheet = SettingsActiveSheet.NONE
                        Toast.makeText(context, "Fortress savings cap set to ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", parsed)}", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text("Save Savings Cap", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    // Fortress Safety Net Target Sheet
    if (activeSheet == SettingsActiveSheet.FORTRESS_SAFETY_NET) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var isManualMode by remember(userProfile) { mutableStateOf(userProfile.fortressManualTarget > 0.0) }
        var selectedMonths by remember(userProfile) { mutableIntStateOf(userProfile.fortressEmergencyMonths.takeIf { it > 0 } ?: 6) }
        var manualTargetInput by remember(userProfile) {
            mutableStateOf(
                if (userProfile.fortressManualTarget > 0.0) {
                    if (userProfile.fortressManualTarget % 1.0 == 0.0) userProfile.fortressManualTarget.toLong().toString()
                    else userProfile.fortressManualTarget.toString()
                } else ""
            )
        }

        val baselineBurn = if (userProfile.fortressEmergencyMonths > 0 && uiState.fortressTarget > 0.0 && userProfile.fortressManualTarget <= 0.0) {
            uiState.fortressTarget / userProfile.fortressEmergencyMonths
        } else if (avgMonthlySpend > 0.0) {
            avgMonthlySpend
        } else if (userProfile.baseMonthlyIncome > 0.0) {
            userProfile.baseMonthlyIncome
        } else {
            1000.0
        }
        val computedDynamicTarget = baselineBurn * selectedMonths
        val parsedManualTarget = manualTargetInput.toDoubleOrNull() ?: 0.0
        val effectiveGoalAmount = if (isManualMode) parsedManualTarget else computedDynamicTarget

        AppModalBottomSheet(
            onDismissRequest = { activeSheet = SettingsActiveSheet.NONE },
            sheetState = sheetState,
            cornerRadius = 28.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp)
            ) {
                Text("Fortress Safety Net Target", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextDark)
                Text("Configure your emergency reserve goal in sweep-in FDs to protect against unforeseen interruptions.", fontSize = 12.sp, color = TextMuted, lineHeight = 16.sp)

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Neutral100)
                        .padding(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (!isManualMode) CardWhite else Color.Transparent)
                            .clickable { isManualMode = false }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Runway Months",
                            fontWeight = if (!isManualMode) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 11.5.sp,
                            color = if (!isManualMode) Primary600 else TextMuted
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (isManualMode) CardWhite else Color.Transparent)
                            .clickable { isManualMode = true }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Fixed Target Amount",
                            fontWeight = if (isManualMode) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 11.5.sp,
                            color = if (isManualMode) Primary600 else TextMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = CanvasLight,
                    border = BorderStroke(0.8.dp, BorderLight)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Emergency Fund Goal (Sweep FDs)", fontSize = 11.5.sp, color = TextMuted)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", effectiveGoalAmount)}",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Black,
                            color = Primary600
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (!isManualMode) {
                                "$selectedMonths Months × ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", baselineBurn)}/mo (Baseline spend)"
                            } else {
                                val coverageMonths = if (baselineBurn > 0.0) String.format(Locale.US, "%.1f", parsedManualTarget / baselineBurn) else "0"
                                "Provides approx. $coverageMonths Months living coverage"
                            },
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (!isManualMode) {
                    Text("Select Runway Target:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(3, 6, 9, 12).forEach { months ->
                            val isSel = selectedMonths == months
                            OutlinedButton(
                                onClick = { selectedMonths = months },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (isSel) Primary50 else Color.Transparent
                                ),
                                border = BorderStroke(1.dp, if (isSel) Primary600 else BorderLight)
                            ) {
                                Text(
                                    text = "$months M",
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) Primary700 else TextDark
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = manualTargetInput,
                        onValueChange = { input ->
                            val filtered = input.filter { it.isDigit() || it == '.' }
                            val parts = filtered.split('.')
                            manualTargetInput = if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
                        },
                        label = { Text("Fixed Emergency Goal (${userProfile.currencySymbol})") },
                        placeholder = { Text("e.g. 150000") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = settingsTextFieldColors()
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = {
                        // Single atomic save prevents updateFortressEmergencyMonths from overwriting fortressManualTarget
                        val updated = if (isManualMode) {
                            val manualAmt = manualTargetInput.toDoubleOrNull() ?: 0.0
                            val derivedMonths = if (baselineBurn > 0.0) (manualAmt / baselineBurn).toInt().coerceAtLeast(1) else 6
                            userProfile.copy(
                                id = 1,
                                fortressManualTarget = manualAmt,
                                fortressEmergencyMonths = derivedMonths
                            )
                        } else {
                            userProfile.copy(
                                id = 1,
                                fortressEmergencyMonths = selectedMonths,
                                fortressManualTarget = 0.0
                            )
                        }

                        viewModel.saveUserProfile(updated)

                        activeSheet = SettingsActiveSheet.NONE
                        Toast.makeText(context, "Fortress target set to ${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", effectiveGoalAmount)}", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text("Apply Target Goal", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    // Opening Corporate Float Modal Sheet
    if (showCorporateFloatSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var selectedFloatMode by remember(userProfile) {
            mutableStateOf(
                when {
                    userProfile.initialCompanyAdvance > 0.0 -> "ADVANCE_HELD"
                    userProfile.initialReimbursementClaim > 0.0 -> "CLAIM_DUE"
                    else -> "SETTLED"
                }
            )
        }
        var amountInput by remember(userProfile) {
            val initialAmt = when {
                userProfile.initialCompanyAdvance > 0.0 -> userProfile.initialCompanyAdvance
                userProfile.initialReimbursementClaim > 0.0 -> userProfile.initialReimbursementClaim
                else -> 0.0
            }
            mutableStateOf(if (initialAmt > 0.0) String.format(Locale.US, "%.0f", initialAmt) else "")
        }

        AppModalBottomSheet(
            onDismissRequest = { showCorporateFloatSheet = false },
            sheetState = sheetState,
            cornerRadius = 28.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        modifier = Modifier.size(38.dp),
                        shape = CircleShape,
                        color = Warning100
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Work,
                                contentDescription = null,
                                tint = Warning700,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("Opening Corporate Float", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextDark)
                        Text("Pre-existing balances before using MyFin", fontSize = 12.sp, color = TextMuted)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = CanvasLight,
                    border = BorderStroke(0.6.dp, BorderLight)
                ) {
                    Text(
                        text = "If your employer gave you an advance float or owes you money for past business trips, set it here so it doesn't distort your personal living budget.",
                        fontSize = 11.5.sp,
                        color = TextMuted,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text("Select Current Float Status:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                Spacer(modifier = Modifier.height(8.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Triple("SETTLED", "All Settled", "No prior claims or advance money held"),
                        Triple("CLAIM_DUE", "Company Owes Me", "I paid out-of-pocket and expect reimbursement"),
                        Triple("ADVANCE_HELD", "Holding Company Advance", "Company gave me float that is in my account")
                    ).forEach { (mode, title, subtitle) ->
                        val isSelected = selectedFloatMode == mode
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedFloatMode = mode },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) Warning100.copy(alpha = 0.65f) else CanvasLight,
                            border = BorderStroke(1.dp, if (isSelected) Warning500 else BorderLight)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextDark)
                                    Text(subtitle, fontSize = 11.sp, color = TextMuted)
                                }
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { selectedFloatMode = mode },
                                    colors = RadioButtonDefaults.colors(selectedColor = Warning700)
                                )
                            }
                        }
                    }
                }

                if (selectedFloatMode != "SETTLED") {
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { input ->
                            val filtered = input.filter { it.isDigit() || it == '.' }
                            val parts = filtered.split('.')
                            amountInput = if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
                        },
                        label = {
                            Text(
                                if (selectedFloatMode == "CLAIM_DUE") "Pending Claim Amount (${userProfile.currencySymbol})"
                                else "Advance Float Held (${userProfile.currencySymbol})"
                            )
                        },
                        placeholder = { Text("e.g. 15000") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = settingsTextFieldColors()
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = {
                        val parsedAmt = (amountInput.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                        val initialClaim = if (selectedFloatMode == "CLAIM_DUE") parsedAmt else 0.0
                        val initialAdvance = if (selectedFloatMode == "ADVANCE_HELD") parsedAmt else 0.0

                        val updated = userProfile.copy(
                            id = 1,
                            initialReimbursementClaim = initialClaim,
                            initialCompanyAdvance = initialAdvance
                        )
                        viewModel.saveUserProfile(updated)

                        showCorporateFloatSheet = false
                        Toast.makeText(context, "Opening float status updated", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text("Save Opening Float", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    // Biometrics Sheet
    if (activeSheet == SettingsActiveSheet.BIOMETRIC_CONFIRM || activeSheet == SettingsActiveSheet.SECURITY) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        AppModalBottomSheet(
            onDismissRequest = { activeSheet = SettingsActiveSheet.NONE },
            sheetState = sheetState,
            cornerRadius = 28.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(150.dp)
                        .padding(top = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    BiometricIllustrationCanvas(modifier = Modifier.fillMaxSize())
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = "Biometric Authentication",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    color = TextDark,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Biometric authentication encrypts your local database access using device hardware keys. Your stored data never leaves this phone.",
                    fontSize = 12.5.sp,
                    color = TextMuted,
                    textAlign = TextAlign.Center,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = {
                        val targetState = !userProfile.isBiometricEnabled
                        if (targetState) {
                            if (!viewModel.securityManager.canAuthenticateWithBiometrics(context)) {
                                Toast.makeText(context, "Biometrics not available on this device", Toast.LENGTH_SHORT).show()
                            } else {
                                triggerBiometricVerificationScan(
                                    context = context,
                                    onSuccess = {
                                        viewModel.securityManager.setBiometricEnabled(true)
                                        viewModel.updateBiometricEnabled(true)
                                        activeSheet = SettingsActiveSheet.NONE
                                        Toast.makeText(context, "Biometrics Enabled", Toast.LENGTH_SHORT).show()
                                    },
                                    onFailure = { err ->
                                        Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        } else {
                            viewModel.securityManager.setBiometricEnabled(false)
                            viewModel.updateBiometricEnabled(false)
                            activeSheet = SettingsActiveSheet.NONE
                            Toast.makeText(context, "Biometrics Disabled", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (userProfile.isBiometricEnabled) Error500 else Primary600)
                ) {
                    Text(
                        text = if (userProfile.isBiometricEnabled) "Disable Biometrics" else "Enable Biometric Unlock",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    // Currency & Country Sheet
    if (activeSheet == SettingsActiveSheet.COUNTRY_CURRENCY_PICKER || activeSheet == SettingsActiveSheet.CURRENCY) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var countrySearchQuery by remember { mutableStateOf("") }
        val filteredCountries = remember(countrySearchQuery) {
            if (countrySearchQuery.isBlank()) SupportedCountries
            else {
                val q = countrySearchQuery.trim().lowercase()
                SupportedCountries.filter {
                    it.countryName.lowercase().contains(q) ||
                            it.currencyCode.lowercase().contains(q) ||
                            it.currencySymbol.lowercase().contains(q)
                }
            }
        }

        AppModalBottomSheet(
            onDismissRequest = { activeSheet = SettingsActiveSheet.NONE },
            sheetState = sheetState,
            cornerRadius = 28.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp)
            ) {
                Text("Select Country & Currency", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextDark)
                Text("Updates formatting symbol across all vaults & reports", fontSize = 12.sp, color = TextMuted)

                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CanvasLight,
                    border = BorderStroke(0.8.dp, BorderLight),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (countrySearchQuery.isEmpty()) {
                                Text(
                                    text = "Search country, code, or symbol...",
                                    fontSize = 13.sp,
                                    color = TextMuted,
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = countrySearchQuery,
                                onValueChange = { countrySearchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextDark
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (countrySearchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { countrySearchQuery = "" },
                                modifier = Modifier.size(22.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear",
                                    tint = TextMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (filteredCountries.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("No matching countries or currencies found", fontSize = 13.sp, color = TextMuted)
                        }
                    } else {
                        filteredCountries.forEach { item ->
                            val isSel = userProfile.currencySymbol == item.currencySymbol
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        val updated = userProfile.copy(id = 1, currencySymbol = item.currencySymbol)
                                        viewModel.saveUserProfile(updated)

                                        activeSheet = SettingsActiveSheet.NONE
                                        Toast.makeText(context, "Country set to ${item.countryName} (${item.currencySymbol})", Toast.LENGTH_SHORT).show()
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSel) Primary50 else CanvasLight,
                                border = BorderStroke(0.7.dp, if (isSel) Primary600 else BorderLight)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(item.flagEmoji, fontSize = 20.sp)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(item.countryName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextDark)
                                            Text("${item.currencySymbol} - ${item.currencyCode}", fontSize = 11.5.sp, color = TextMuted)
                                        }
                                    }
                                    if (isSel) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = Primary600, modifier = Modifier.size(18.dp))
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

    // Compact Branded Reset Confirm Dialog
    if (activeSheet == SettingsActiveSheet.RESET_CONFIRM || activeSheet == SettingsActiveSheet.DATA_MANAGEMENT) {
        var resetKeywordInput by remember { mutableStateOf("") }
        val isConfirmed = resetKeywordInput.trim() == "RESET"

        SettingsCompactDialog(
            onDismiss = { activeSheet = SettingsActiveSheet.NONE },
            icon = Icons.Default.DeleteForever,
            iconTint = Error500,
            iconBg = Error100,
            title = "Reset Entire Vault?",
            subtitle = "Permanent local data wipe"
        ) {
            Text(
                text = "This permanently deletes all transactions, accounts, fixed bills, notes, and custom categories. Type RESET below to proceed.",
                fontSize = 12.sp,
                color = TextMuted,
                lineHeight = 16.sp
            )
            OutlinedTextField(
                value = resetKeywordInput,
                onValueChange = { resetKeywordInput = it },
                label = { Text("Type RESET to confirm", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = settingsTextFieldColors()
            )
            Spacer(modifier = Modifier.height(2.dp))
            SettingsDialogActionsRow(
                cancelText = "Cancel",
                confirmText = "Wipe Vault",
                confirmEnabled = isConfirmed,
                isDestructive = true,
                onCancel = { activeSheet = SettingsActiveSheet.NONE },
                onConfirm = {
                    if (isConfirmed) {
                        viewModel.resetEntireVault {
                            activeSheet = SettingsActiveSheet.NONE
                            Toast.makeText(context, "Vault reset complete", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun SettingsCompactDialog(
    onDismiss: () -> Unit,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = PopupSurface,
            shadowElevation = if (AppThemeState.isPitchBlack) 0.dp else 16.dp,
            border = BorderStroke(1.2.dp, ModalRimBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(iconBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitle,
                                fontSize = 11.5.sp,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(CanvasLight)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                HorizontalDivider(color = BorderLight.copy(alpha = 0.8f), thickness = 0.7.dp)

                content()
            }
        }
    }
}

@Composable
private fun SettingsDialogActionsRow(
    cancelText: String,
    confirmText: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    confirmEnabled: Boolean = true,
    isDestructive: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .clickable(onClick = onCancel),
            shape = RoundedCornerShape(22.dp),
            color = CanvasLight,
            border = BorderStroke(0.9.dp, BorderLight)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = cancelText,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextDark
                )
            }
        }

        val activeBrush = if (isDestructive) {
            Brush.horizontalGradient(listOf(Error500, Error700))
        } else {
            Brush.horizontalGradient(listOf(Primary500, Primary700))
        }
        val disabledBrush = Brush.horizontalGradient(
            listOf(Neutral300, Neutral300)
        )

        Box(
            modifier = Modifier
                .weight(1.3f)
                .height(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(if (confirmEnabled) activeBrush else disabledBrush)
                .clickable(enabled = confirmEnabled, onClick = onConfirm),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = confirmText,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsFrostedTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color,
    badgeBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPitchBlack = AppThemeState.isPitchBlack
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
    ) {
        // Multi-layer crystal frosted glass pane (adapts between Ice Glass & Smoked Obsidian Glass)
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val corner = 22.dp.toPx()

            drawRoundRect(
                brush = if (isPitchBlack) {
                    Brush.verticalGradient(
                        0.00f to Color(0xFF0E1728).copy(alpha = 0.42f),
                        0.48f to Color(0xFF0A1220).copy(alpha = 0.34f),
                        0.58f to Color(0xFF0A0F18).copy(alpha = 0.88f),
                        1.00f to Color(0xFF0B0F17).copy(alpha = 0.98f)
                    )
                } else {
                    Brush.verticalGradient(
                        0.00f to Color.White.copy(alpha = 0.30f),
                        0.48f to Color.White.copy(alpha = 0.22f),
                        0.58f to Color.White.copy(alpha = 0.72f),
                        1.00f to Color.White.copy(alpha = 0.95f)
                    )
                },
                cornerRadius = CornerRadius(corner, corner)
            )

            // Diagonal glass specular reflection sheen across top-left facet
            val glarePath = Path().apply {
                moveTo(0f, 0f)
                lineTo(w * 0.72f, 0f)
                lineTo(w * 0.24f, h * 0.62f)
                lineTo(0f, h * 0.44f)
                close()
            }
            drawPath(
                path = glarePath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isPitchBlack) 0.16f else 0.36f),
                        Color.White.copy(alpha = if (isPitchBlack) 0.01f else 0.04f)
                    ),
                    start = Offset.Zero,
                    end = Offset(w * 0.55f, h * 0.55f)
                )
            )

            // Outer crisp specular glass rim
            drawRoundRect(
                brush = if (isPitchBlack) {
                    Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.48f),
                            Color.White.copy(alpha = 0.16f),
                            Primary400.copy(alpha = 0.42f)
                        ),
                        start = Offset.Zero,
                        end = Offset(w, h)
                    )
                } else {
                    Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.96f),
                            Color.White.copy(alpha = 0.42f),
                            Primary100.copy(alpha = 0.88f)
                        ),
                        start = Offset.Zero,
                        end = Offset(w, h)
                    )
                },
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(width = 1.4.dp.toPx())
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 13.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                modifier = Modifier.size(38.dp),
                shape = RoundedCornerShape(13.dp),
                color = if (isPitchBlack) Color(0xFF101929) else Color.White,
                shadowElevation = if (isPitchBlack) 0.dp else 4.dp,
                border = BorderStroke(1.dp, badgeBg)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = iconTint,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = TextDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isPitchBlack) TextMuted else Neutral700,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsBentoSection(
    title: String,
    statusText: String,
    statusColor: Color,
    onStatusClick: () -> Unit,
    rows: List<@Composable () -> Unit>,
    extraFooter: (@Composable ColumnScope.() -> Unit)? = null
) {
    val isPitchBlack = AppThemeState.isPitchBlack
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                color = TextDark
            )
            Text(
                text = statusText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = statusColor,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onStatusClick)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (isPitchBlack) 0.dp else 6.dp,
                    shape = RoundedCornerShape(20.dp),
                    ambientColor = Primary500.copy(alpha = 0.08f),
                    spotColor = Primary500.copy(alpha = 0.12f)
                ),
            shape = RoundedCornerShape(20.dp),
            color = CardWhite,
            border = BorderStroke(0.8.dp, BorderLight)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                rows.forEachIndexed { index, row ->
                    row()
                    if (index < rows.lastIndex) {
                        HorizontalDivider(
                            color = BorderLight.copy(alpha = 0.8f),
                            thickness = 0.7.dp,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
                if (extraFooter != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .padding(top = 4.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        extraFooter()
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsBentoNavRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    value: String,
    valueChipBg: Color? = null,
    valueChipColor: Color = TextMuted,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (valueChipBg != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = valueChipBg
                ) {
                    Text(
                        text = value,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = valueChipColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            } else {
                Text(
                    text = value,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = TextMuted.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun SettingsLightThemePickerRow(
    selectedTheme: AppLightTheme,
    isPitchBlackActive: Boolean,
    onSelectTheme: (AppLightTheme) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 15.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Primary50),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = null,
                        tint = PrimaryTextOnSoft,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Light Theme Palette",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextDark
                    )
                    Text(
                        text = if (isPitchBlackActive) "Tap a swatch to switch from AMOLED" else "Active: ${selectedTheme.displayName}",
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppLightTheme.entries.forEach { theme ->
                val isSelected = !isPitchBlackActive && selectedTheme == theme
                val previewDots = if (theme.swatchColors.size >= 4) {
                    listOf(
                        theme.swatchColors[1],
                        theme.swatchColors[2],
                        theme.swatchColors[3],
                        theme.swatchColors.last()
                    )
                } else theme.swatchColors
                val accentColor = theme.swatchColors.getOrElse(3) { Primary600 }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectTheme(theme) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) Primary50 else CanvasLight,
                    border = BorderStroke(
                        width = if (isSelected) 1.4.dp else 0.8.dp,
                        color = if (isSelected) accentColor else BorderLight
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy((-4).dp)) {
                                previewDots.forEach { dotColor ->
                                    Surface(
                                        modifier = Modifier.size(12.dp),
                                        shape = CircleShape,
                                        color = dotColor,
                                        border = BorderStroke(1.dp, CardWhite)
                                    ) {}
                                }
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = PrimaryTextOnSoft,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Text(
                            text = theme.displayName,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (isSelected) PrimaryTextOnSoft else TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsBentoSwitchRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    isChecked: Boolean,
    onToggle: (Boolean) -> Unit,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                if (onClick != null) onClick() else onToggle(!isChecked)
            }
            .padding(horizontal = 15.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Switch(
            checked = isChecked,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Primary500,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Neutral300,
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

@Composable
private fun BiometricIllustrationCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        val blobPath = Path().apply {
            moveTo(w * 0.25f, h * 0.15f)
            cubicTo(w * 0.70f, h * 0.05f, w * 0.95f, h * 0.35f, w * 0.85f, h * 0.70f)
            cubicTo(w * 0.75f, h * 0.95f, w * 0.30f, h * 0.95f, w * 0.15f, h * 0.75f)
            cubicTo(w * 0.05f, h * 0.45f, w * 0.10f, h * 0.20f, w * 0.25f, h * 0.15f)
            close()
        }
        drawPath(blobPath, color = Primary100)

        val fpCenter = Offset(w * 0.42f, h * 0.48f)
        for (i in 1..6) {
            val rX = (i * 7.5f).dp.toPx()
            val rY = (i * 10.5f).dp.toPx()
            drawArc(
                color = Primary600,
                startAngle = -160f,
                sweepAngle = 300f,
                useCenter = false,
                topLeft = Offset(fpCenter.x - rX, fpCenter.y - rY),
                size = Size(rX * 2, rY * 2),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        val lockLeft = w * 0.52f
        val lockTop = h * 0.34f
        val lockW = 32.dp.toPx()
        val lockH = 36.dp.toPx()

        drawArc(
            color = Primary800,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(lockLeft + (lockW * 0.2f), lockTop - (lockH * 0.35f)),
            size = Size(lockW * 0.6f, lockH * 0.7f),
            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
        )

        drawRoundRect(
            color = Primary800,
            topLeft = Offset(lockLeft, lockTop),
            size = Size(lockW, lockH),
            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
        )

        drawCircle(
            color = Color.White,
            radius = 3.dp.toPx(),
            center = Offset(lockLeft + (lockW / 2f), lockTop + (lockH * 0.42f))
        )
    }
}

@Composable
private fun NeoclassicalBankCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cX = w / 2f

        drawRoundRect(
            color = Primary600.copy(alpha = 0.15f),
            topLeft = Offset(w * 0.15f, h * 0.50f),
            size = Size(w * 0.35f, h * 0.35f),
            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
        )
        drawRoundRect(
            color = Primary800.copy(alpha = 0.15f),
            topLeft = Offset(w * 0.52f, h * 0.50f),
            size = Size(w * 0.35f, h * 0.35f),
            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
        )

        val bankW = 120.dp.toPx()
        val bankLeft = cX - (bankW / 2f)

        val triangle = Path().apply {
            moveTo(cX, h * 0.15f)
            lineTo(bankLeft + bankW, h * 0.35f)
            lineTo(bankLeft, h * 0.35f)
            close()
        }
        drawPath(triangle, color = Primary600)

        drawCircle(
            color = Color.White,
            radius = 5.dp.toPx(),
            center = Offset(cX, h * 0.27f)
        )

        drawRect(
            color = Primary600.copy(alpha = 0.9f),
            topLeft = Offset(bankLeft, h * 0.35f),
            size = Size(bankW, 7.dp.toPx())
        )

        val columnW = 10.dp.toPx()
        val columnH = 45.dp.toPx()
        val columnTop = h * 0.35f + 7.dp.toPx()
        val colGap = (bankW - (columnW * 4)) / 3f

        for (i in 0..3) {
            val colX = bankLeft + (i * (columnW + colGap))
            drawRoundRect(
                color = Primary600,
                topLeft = Offset(colX, columnTop),
                size = Size(columnW, columnH),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
        }

        drawRoundRect(
            color = TextDark,
            topLeft = Offset(cX - 10.dp.toPx(), columnTop + 14.dp.toPx()),
            size = Size(20.dp.toPx(), columnH - 14.dp.toPx()),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )

        drawRect(
            color = Primary600.copy(alpha = 0.9f),
            topLeft = Offset(bankLeft - 8.dp.toPx(), columnTop + columnH),
            size = Size(bankW + 16.dp.toPx(), 8.dp.toPx())
        )
    }
}
