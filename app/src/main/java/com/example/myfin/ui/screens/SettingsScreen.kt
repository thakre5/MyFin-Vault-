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
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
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
    focusedBorderColor = Primary600,
    unfocusedBorderColor = BorderLight,
    focusedLabelColor = Primary600,
    unfocusedLabelColor = TextMuted,
    cursorColor = Primary600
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

    // Ensure status bar icons are white against the Royal Cobalt Blue header banner
    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(Unit) {
            val window = (view.context as? Activity)?.window
            val controller = window?.let { WindowCompat.getInsetsController(it, view) }
            controller?.isAppearanceLightStatusBars = false
            onDispose {
                controller?.isAppearanceLightStatusBars = true
            }
        }
    }

    var activeSheet by rememberSaveable { mutableStateOf(initialActiveSheet) }
    var showCorporateFloatSheet by remember { mutableStateOf(false) }
    var expandedSection by rememberSaveable { mutableStateOf(SettingsAccordionSection.NONE) }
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasLight)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Pinned Profile Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(2f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CanvasLight)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(125.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Primary800,
                                            Primary600,
                                            Primary100
                                        )
                                    )
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = onOpenDrawer,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.22f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Menu,
                                        contentDescription = "Drawer",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }

                                Text(
                                    text = "Edit Profile",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White.copy(alpha = 0.16f))
                                        .clickable { activeSheet = SettingsActiveSheet.PERSONAL_INFO }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 24.dp)
                                .size(80.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(CircleShape)
                                    .clickable { imagePickerLauncher.launch("image/*") },
                                shape = CircleShape,
                                color = Primary50,
                                border = BorderStroke(3.dp, CardWhite),
                                shadowElevation = 3.dp
                            ) {
                                val profileUri = userProfile.profileImageUri
                                val imageModel = remember(profileUri, avatarRefreshKey) {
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

                                Box(contentAlignment = Alignment.Center) {
                                    if (imageModel != null) {
                                        SubcomposeAsyncImage(
                                            model = imageModel,
                                            contentDescription = "Profile Picture",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                            error = {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(Primary50),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = userProfile.displayName.take(1).uppercase().ifBlank { "V" },
                                                        fontSize = 30.sp,
                                                        fontWeight = FontWeight.Black,
                                                        color = Primary600
                                                    )
                                                }
                                            }
                                        )
                                    } else {
                                        Text(
                                            text = userProfile.displayName.take(1).uppercase().ifBlank { "V" },
                                            fontSize = 30.sp,
                                            fontWeight = FontWeight.Black,
                                            color = Primary600
                                        )
                                    }
                                }
                            }

                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .clickable { imagePickerLauncher.launch("image/*") },
                                shape = CircleShape,
                                color = Primary600,
                                border = BorderStroke(1.5.dp, CardWhite)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.PhotoCamera,
                                        contentDescription = "Change photo",
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .padding(top = 4.dp, bottom = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .wrapContentWidth()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    activeSheet = SettingsActiveSheet.PERSONAL_INFO
                                }
                        ) {
                            Text(
                                text = userProfile.displayName.ifBlank { "Vault User" },
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                color = TextDark
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = userProfile.email.ifBlank { "No email set" },
                                fontSize = 13.sp,
                                color = TextMuted
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    CanvasLight,
                                    CanvasLight.copy(alpha = 0f)
                                )
                            )
                        )
                )
            }

            // Accordion Sections
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Profile & Regional
                ExpandableSettingsCard(
                    icon = Icons.Default.Person,
                    title = "Profile & Regional",
                    isExpanded = expandedSection == SettingsAccordionSection.PROFILE,
                    onToggleExpand = {
                        expandedSection = if (expandedSection == SettingsAccordionSection.PROFILE) SettingsAccordionSection.NONE else SettingsAccordionSection.PROFILE
                    }
                ) {
                    SettingsChildNavRow(
                        title = "Country & Primary Currency",
                        value = "${userProfile.currencySymbol} Currency",
                        onClick = { activeSheet = SettingsActiveSheet.COUNTRY_CURRENCY_PICKER }
                    )
                    SettingsChildNavRow(
                        title = "Personal Information",
                        value = "DOB & Inflow",
                        onClick = { activeSheet = SettingsActiveSheet.PERSONAL_INFO }
                    )
                    SettingsChildNavRow(
                        title = "Expected Monthly Salary",
                        value = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", userProfile.baseMonthlyIncome)}",
                        onClick = { activeSheet = SettingsActiveSheet.PERSONAL_INFO }
                    )
                }

                // Strategy & Architecture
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
                    else -> "Fully Settled"
                }

                ExpandableSettingsCard(
                    icon = Icons.Default.Layers,
                    title = "Strategy & Architecture",
                    isExpanded = expandedSection == SettingsAccordionSection.STRATEGY,
                    onToggleExpand = {
                        expandedSection = if (expandedSection == SettingsAccordionSection.STRATEGY) SettingsAccordionSection.NONE else SettingsAccordionSection.STRATEGY
                    }
                ) {
                    SettingsChildSwitchRow(
                        title = "3-Vault Strategy Mode",
                        isChecked = is3VaultActive,
                        onToggle = { activeSheet = SettingsActiveSheet.VAULT_STRATEGY },
                        onClick = { activeSheet = SettingsActiveSheet.VAULT_STRATEGY }
                    )
                    SettingsChildNavRow(
                        title = "Fortress Liquid Savings Cap (Auto-Sweep)",
                        value = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", autoSweepLimit)}",
                        onClick = { activeSheet = SettingsActiveSheet.AUTO_SWEEP_THRESHOLD }
                    )
                    SettingsChildNavRow(
                        title = "Fortress Safety Net Target",
                        value = "${userProfile.currencySymbol}${String.format(Locale.US, "%,.0f", fortressTarget)} ($fortressTargetLabel)",
                        onClick = { activeSheet = SettingsActiveSheet.FORTRESS_SAFETY_NET }
                    )
                    SettingsChildNavRow(
                        title = "Opening Corporate Float",
                        value = floatSummary,
                        onClick = { showCorporateFloatSheet = true }
                    )
                    SettingsChildNavRow(
                        title = "Connected Vault Accounts",
                        value = "Manage Vaults",
                        onClick = onNavigateToVaults
                    )
                }

                // Security & Privacy
                ExpandableSettingsCard(
                    icon = Icons.Default.Lock,
                    title = "Security & Privacy",
                    isExpanded = expandedSection == SettingsAccordionSection.SECURITY,
                    onToggleExpand = {
                        expandedSection = if (expandedSection == SettingsAccordionSection.SECURITY) SettingsAccordionSection.NONE else SettingsAccordionSection.SECURITY
                    }
                ) {
                    SettingsChildSwitchRow(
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
                    SettingsChildNavRow(
                        title = "Master PIN Passcode",
                        value = "Modify PIN",
                        onClick = { activeSheet = SettingsActiveSheet.CHANGE_PIN }
                    )
                    SettingsChildSwitchRow(
                        title = "Anti-Spy Screen Protection",
                        isChecked = !userProfile.isScreenCaptureAllowed,
                        onToggle = { isAntiSpyChecked ->
                            viewModel.updateScreenCaptureAllowed(!isAntiSpyChecked)
                            Toast.makeText(context, if (isAntiSpyChecked) "Anti-spy protection enabled" else "Screen capture allowed", Toast.LENGTH_SHORT).show()
                        }
                    )
                }

                // Reminders & Alerts
                val reminderTime = String.format(Locale.US, "%02d:%02d", userProfile.reminderHour, userProfile.reminderMinute)
                ExpandableSettingsCard(
                    icon = Icons.Outlined.Notifications,
                    title = "Reminders & Alerts",
                    isExpanded = expandedSection == SettingsAccordionSection.REMINDERS,
                    onToggleExpand = {
                        expandedSection = if (expandedSection == SettingsAccordionSection.REMINDERS) SettingsAccordionSection.NONE else SettingsAccordionSection.REMINDERS
                    }
                ) {
                    SettingsChildSwitchRow(
                        title = "Daily Review Reminder ($reminderTime)",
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

                    SettingsChildSwitchRow(
                        title = "AutoPay Bill Due Alerts (48h)",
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

                    SettingsChildSwitchRow(
                        title = "Budget Overrun Warnings",
                        isChecked = userProfile.isOverrunWarningEnabled,
                        onToggle = { shouldEnable ->
                            val updated = userProfile.copy(id = 1, isOverrunWarningEnabled = shouldEnable)
                            viewModel.saveUserProfile(updated)
                            Toast.makeText(context, if (shouldEnable) "Overrun warnings enabled" else "Overrun warnings disabled", Toast.LENGTH_SHORT).show()
                        }
                    )

                    HorizontalDivider(color = BorderLight.copy(alpha = 0.5f), thickness = 0.7.dp)

                    SettingsChildNavRow(
                        title = "Send Test Notification Now",
                        value = "Trigger",
                        onClick = {
                            checkAndRequestNotificationPermission {
                                ReminderScheduler.triggerImmediateTestNotification(context.applicationContext)
                                Toast.makeText(context, "Test alert sent! Check your notification shade.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )

                    SettingsChildNavRow(
                        title = "Battery Optimization Status",
                        value = if (isIgnoringBatteryOptimizations) "Unrestricted" else "Optimize (May delay)",
                        onClick = { openBatteryOptimizationSettings(context) }
                    )

                    SettingsChildNavRow(
                        title = "Android Notification Settings",
                        value = "System Channel",
                        onClick = { openNotificationSettings(context) }
                    )

                    if (!canScheduleExactAlarms && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { openExactAlarmSettings(context) },
                            shape = RoundedCornerShape(8.dp),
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
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { openBatteryOptimizationSettings(context) },
                            shape = RoundedCornerShape(8.dp),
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

                // Data Backup & Recovery
                val isAutoBackupConfigured = userProfile.autoBackupEnabled && !userProfile.autoBackupTreeUri.isNullOrBlank()
                val lastAutoBackupLabel = remember(userProfile.lastAutoBackupAt) {
                    if (userProfile.lastAutoBackupAt > 0L) {
                        val fmt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US)
                        "Last run: ${fmt.format(Date(userProfile.lastAutoBackupAt))}"
                    } else {
                        "Scheduled weekly • Keeps latest 5 snapshots"
                    }
                }

                ExpandableSettingsCard(
                    icon = Icons.Default.Backup,
                    title = "Data Backup & Recovery",
                    isExpanded = expandedSection == SettingsAccordionSection.BACKUP,
                    onToggleExpand = {
                        expandedSection = if (expandedSection == SettingsAccordionSection.BACKUP) SettingsAccordionSection.NONE else SettingsAccordionSection.BACKUP
                    }
                ) {
                    SettingsChildSwitchRow(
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

                    SettingsChildNavRow(
                        title = "Auto-Backup Folder",
                        value = if (userProfile.autoBackupTreeUri.isNullOrBlank()) "Select Folder" else "Change Folder",
                        onClick = { autoBackupFolderLauncher.launch(null) }
                    )

                    if (isAutoBackupConfigured) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = Primary50,
                            border = BorderStroke(0.6.dp, Primary200)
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
                                    Text("Run Now", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Primary600)
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = BorderLight.copy(alpha = 0.5f), thickness = 0.7.dp)

                    SettingsChildNavRow(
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
                    SettingsChildNavRow(
                        title = "Restore Vault Snapshot",
                        value = "Import Backup",
                        onClick = {
                            jsonRestoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        }
                    )
                }

                // Financial Statements & Reports
                ExpandableSettingsCard(
                    icon = Icons.Default.TableChart,
                    title = "Financial Statements & Reports",
                    isExpanded = expandedSection == SettingsAccordionSection.REPORTS,
                    onToggleExpand = {
                        expandedSection = if (expandedSection == SettingsAccordionSection.REPORTS) SettingsAccordionSection.NONE else SettingsAccordionSection.REPORTS
                    }
                ) {
                    Text(
                        text = "Exports your entire lifetime ledger history across all connected vaults and categories.",
                        fontSize = 11.sp,
                        color = TextMuted,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    SettingsChildNavRow(
                        title = "Export Excel Statement (.xlsx)",
                        value = "All-Time Statement",
                        onClick = {
                            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            xlsxExportLauncher.launch("MyFin_Statement_$timeStamp.xlsx")
                        }
                    )
                    SettingsChildNavRow(
                        title = "Export Universal Ledger (.csv)",
                        value = "All-Time Ledger",
                        onClick = {
                            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            csvExportLauncher.launch("MyFin_Ledger_$timeStamp.csv")
                        }
                    )
                }

                // User Guide
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(3.dp, RoundedCornerShape(20.dp))
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onNavigateToGuide() },
                    shape = RoundedCornerShape(20.dp),
                    color = CardWhite
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Primary50),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.HelpOutline,
                                    contentDescription = null,
                                    tint = Primary600,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = "User Guide & Documentation",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Danger Zone Wipe
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(2.dp, RoundedCornerShape(20.dp))
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { activeSheet = SettingsActiveSheet.RESET_CONFIRM },
                    shape = RoundedCornerShape(20.dp),
                    color = CardWhite,
                    border = BorderStroke(0.8.dp, Error500.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Error100),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteForever,
                                    contentDescription = null,
                                    tint = Error500,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = "Reset Entire Financial Vault",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Error700
                            )
                        }
                        Text(
                            text = "Wipe",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Error500
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .shadow(4.dp, RoundedCornerShape(26.dp))
                        .clip(RoundedCornerShape(26.dp))
                        .clickable {
                            viewModel.lockApp()
                            Toast.makeText(context, "Vault Locked", Toast.LENGTH_SHORT).show()
                        },
                    shape = RoundedCornerShape(26.dp),
                    color = CardWhite,
                    border = BorderStroke(1.dp, BorderLight)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = TextDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Lock Vault",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                    }
                }

                AppBrandingFooter(
                    modifier = Modifier.fillMaxWidth(),
                    version = "v${BuildConfig.VERSION_NAME}",
                    showIcon = true
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Export Snapshot Passphrase Dialog
    if (showExportPassphraseDialog) {
        AlertDialog(
            onDismissRequest = { showExportPassphraseDialog = false },
            containerColor = CardWhite,
            icon = { Icon(Icons.Default.Lock, contentDescription = null, tint = Primary600) },
            title = { Text("Protect Vault Snapshot", fontWeight = FontWeight.Bold, color = TextDark) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (exportAsPlainJson) {
                            "Warning: Unencrypted JSON snapshots can be read by any app or person with access to the file."
                        } else {
                            "Set a passphrase to encrypt your backup with AES-256-GCM. You will need this passphrase to restore on a new device."
                        },
                        fontSize = 12.sp,
                        color = if (exportAsPlainJson) Warning700 else TextMuted,
                        lineHeight = 16.sp
                    )
                    if (!exportAsPlainJson) {
                        OutlinedTextField(
                            value = exportPassphraseInput,
                            onValueChange = {
                                exportPassphraseInput = it
                                exportPassphraseError = null
                            },
                            label = { Text("Encryption Passphrase (min 6 chars)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = settingsTextFieldColors()
                        )
                        OutlinedTextField(
                            value = exportConfirmPassphraseInput,
                            onValueChange = {
                                exportConfirmPassphraseInput = it
                                exportPassphraseError = null
                            },
                            label = { Text("Confirm Passphrase") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = settingsTextFieldColors()
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                exportAsPlainJson = !exportAsPlainJson
                                exportPassphraseError = null
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Export unencrypted JSON instead",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextDark
                        )
                        Switch(
                            checked = exportAsPlainJson,
                            onCheckedChange = {
                                exportAsPlainJson = it
                                exportPassphraseError = null
                            }
                        )
                    }
                    if (exportPassphraseError != null) {
                        Text(
                            text = exportPassphraseError.orEmpty(),
                            color = Error500,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!exportAsPlainJson) {
                            val cleanPass = exportPassphraseInput.trim()
                            if (cleanPass.length < 6) {
                                exportPassphraseError = "Passphrase must be at least 6 characters."
                                return@Button
                            }
                            if (cleanPass != exportConfirmPassphraseInput.trim()) {
                                exportPassphraseError = "Passphrases do not match."
                                return@Button
                            }
                            pendingBackupPassphrase = cleanPass
                        } else {
                            pendingBackupPassphrase = null
                        }
                        showExportPassphraseDialog = false
                        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        val prefix = if (exportAsPlainJson) "MyFin_Backup" else "MyFin_EncryptedBackup"
                        jsonBackupLauncher.launch("${prefix}_$timeStamp.json")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text("Choose Destination", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportPassphraseDialog = false }) {
                    Text("Cancel", color = TextMuted)
                }
            }
        )
    }

    // Restore Backup Confirmation Dialog
    if (showRestoreConfirmDialog && pendingRestoreUri != null) {
        AlertDialog(
            onDismissRequest = {
                showRestoreConfirmDialog = false
                pendingRestoreUri = null
                pendingRestoreRequiresPassphrase = false
                restorePassphraseInput = ""
                restorePassphraseError = null
            },
            containerColor = CardWhite,
            icon = { Icon(Icons.Default.Backup, contentDescription = null, tint = Primary600) },
            title = { Text("Restore Vault Snapshot?", fontWeight = FontWeight.Bold, color = TextDark) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Restoring this backup will replace all current ledger records, accounts, notes, and budget plans with the data from the selected snapshot. Are you sure you want to proceed?",
                        fontSize = 13.sp,
                        color = TextDark,
                        lineHeight = 17.sp
                    )
                    if (pendingRestoreRequiresPassphrase) {
                        OutlinedTextField(
                            value = restorePassphraseInput,
                            onValueChange = {
                                restorePassphraseInput = it
                                restorePassphraseError = null
                            },
                            label = { Text("Backup Decryption Passphrase") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = settingsTextFieldColors()
                        )
                    }
                    if (restorePassphraseError != null) {
                        Text(
                            text = restorePassphraseError.orEmpty(),
                            color = Error500,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val uriToRestore = pendingRestoreUri ?: return@Button
                        if (pendingRestoreRequiresPassphrase && restorePassphraseInput.isBlank()) {
                            restorePassphraseError = "Enter your backup passphrase to decrypt."
                            return@Button
                        }
                        viewModel.restoreVaultFromEncryptedJson(
                            context = context,
                            uri = uriToRestore,
                            passphrase = if (pendingRestoreRequiresPassphrase) restorePassphraseInput else null
                        ) { success: Boolean, msg: String ->
                            if (success) {
                                showRestoreConfirmDialog = false
                                pendingRestoreUri = null
                                pendingRestoreRequiresPassphrase = false
                                restorePassphraseInput = ""
                                restorePassphraseError = null
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            } else if (msg == "NEEDS_PASSPHRASE") {
                                pendingRestoreRequiresPassphrase = true
                                restorePassphraseError = "This snapshot is encrypted. Enter passphrase."
                            } else {
                                restorePassphraseError = msg
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text(
                        if (pendingRestoreRequiresPassphrase) "Decrypt & Restore" else "Restore Snapshot",
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showRestoreConfirmDialog = false
                    pendingRestoreUri = null
                    pendingRestoreRequiresPassphrase = false
                    restorePassphraseInput = ""
                    restorePassphraseError = null
                }) {
                    Text("Cancel", color = TextMuted)
                }
            }
        )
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

        ModalBottomSheet(
            onDismissRequest = { activeSheet = SettingsActiveSheet.NONE },
            sheetState = sheetState,
            containerColor = CardWhite,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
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

        ModalBottomSheet(
            onDismissRequest = { activeSheet = SettingsActiveSheet.NONE },
            sheetState = sheetState,
            containerColor = CardWhite,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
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

        ModalBottomSheet(
            onDismissRequest = { activeSheet = SettingsActiveSheet.NONE },
            sheetState = sheetState,
            containerColor = CardWhite,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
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
        ModalBottomSheet(
            onDismissRequest = { activeSheet = SettingsActiveSheet.NONE },
            sheetState = sheetState,
            containerColor = CardWhite,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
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
                    colors = ButtonDefaults.buttonColors(containerColor = TextDark)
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

        ModalBottomSheet(
            onDismissRequest = { activeSheet = SettingsActiveSheet.NONE },
            sheetState = sheetState,
            containerColor = CardWhite,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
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

        ModalBottomSheet(
            onDismissRequest = { activeSheet = SettingsActiveSheet.NONE },
            sheetState = sheetState,
            containerColor = CardWhite,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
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

        ModalBottomSheet(
            onDismissRequest = { showCorporateFloatSheet = false },
            sheetState = sheetState,
            containerColor = CardWhite,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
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
                    colors = ButtonDefaults.buttonColors(containerColor = TextDark)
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
        ModalBottomSheet(
            onDismissRequest = { activeSheet = SettingsActiveSheet.NONE },
            sheetState = sheetState,
            containerColor = CardWhite,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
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

        ModalBottomSheet(
            onDismissRequest = { activeSheet = SettingsActiveSheet.NONE },
            sheetState = sheetState,
            containerColor = CardWhite,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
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

    // Reset Confirm Modal
    if (activeSheet == SettingsActiveSheet.RESET_CONFIRM || activeSheet == SettingsActiveSheet.DATA_MANAGEMENT) {
        var resetKeywordInput by remember { mutableStateOf("") }
        val isConfirmed = resetKeywordInput.trim() == "RESET"

        AlertDialog(
            onDismissRequest = { activeSheet = SettingsActiveSheet.NONE },
            containerColor = CardWhite,
            title = { Text("Reset Entire Financial Vault?", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Error700) },
            text = {
                Column {
                    Text(
                        "This action permanently wipes all transactions, accounts, fixed bills, notes, and custom categories. To proceed, type RESET in all caps below:",
                        fontSize = 13.sp,
                        color = TextDark,
                        lineHeight = 17.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = resetKeywordInput,
                        onValueChange = { resetKeywordInput = it },
                        placeholder = { Text("Type RESET to confirm") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = settingsTextFieldColors()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isConfirmed) {
                            viewModel.resetEntireVault {
                                activeSheet = SettingsActiveSheet.NONE
                                Toast.makeText(context, "Vault reset complete", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = isConfirmed,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Error500,
                        disabledContainerColor = Error500.copy(alpha = 0.3f)
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Wipe All Data", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { activeSheet = SettingsActiveSheet.NONE }) {
                    Text("Cancel", color = TextDark)
                }
            }
        )
    }
}

@Composable
private fun ExpandableSettingsCard(
    icon: ImageVector,
    title: String,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(3.dp, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        color = CardWhite
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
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
                            .background(Primary50),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = Primary600,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = title,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                }

                val rotationState by animateFloatAsState(
                    targetValue = if (isExpanded) 90f else 0f,
                    label = "chevronRotation"
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(rotationState)
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(
                        color = BorderLight.copy(alpha = 0.5f),
                        thickness = 0.8.dp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    content()
                }
            }
        }
    }
}

@Composable
private fun SettingsChildNavRow(
    title: String,
    value: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = TextDark,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = value,
                fontSize = 12.sp,
                color = TextMuted
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = TextMuted.copy(alpha = 0.7f),
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
private fun SettingsChildSwitchRow(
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
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = TextDark,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )

        Switch(
            checked = isChecked,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Primary600,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Neutral300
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
