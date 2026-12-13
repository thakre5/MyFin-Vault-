package com.example.myfin.ui.screens

import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import coil.compose.SubcomposeAsyncImage
import com.example.myfin.data.PinVerifyResult
import com.example.myfin.data.SecurityManager
import com.example.myfin.ui.components.AppModalBottomSheet
import com.example.myfin.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PinLockScreen(
    securityManager: SecurityManager,
    profileName: String = "Vault User",
    profileImageUri: String? = null,
    recoveryDob: String = "",
    isBiometricEnabled: Boolean = false,
    isPinMissingRecovery: Boolean = false,
    onUnlockSuccess: () -> Unit,
    onResetPasswordOnly: (String) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val activity = remember(context) { context.findFragmentActivity() }

    val storedPinLength = remember(securityManager) { securityManager.getPinLength() }
    val hasKnownLength = storedPinLength in 4..6

    var enteredPin by remember { mutableStateOf("") }
    var isPinError by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var lockoutSeconds by remember { mutableLongStateOf(securityManager.getRemainingPinLockoutSeconds()) }
    var dobLockoutSeconds by remember { mutableLongStateOf(securityManager.getRemainingDobLockoutSeconds()) }
    var showKeystoreResetNotice by remember { mutableStateOf(securityManager.wasKeystoreResetDetected) }

    val hasInitialRecoveryDob = remember(securityManager, recoveryDob) {
        !securityManager.getRecoveryDob().isNullOrBlank() ||
            (securityManager.normalizeDobToDmy(recoveryDob) != null)
    }

    var showResetDialog by remember { mutableStateOf(isPinMissingRecovery) }
    var recoveryStep by remember { mutableIntStateOf(if (isPinMissingRecovery && !hasInitialRecoveryDob) 2 else 1) }
    var recoveryDobInput by remember { mutableStateOf("") }
    var newMasterPinInput by remember { mutableStateOf("") }
    var confirmNewPinInput by remember { mutableStateOf("") }

    // Live countdown during PIN brute-force lockout
    LaunchedEffect(lockoutSeconds) {
        while (lockoutSeconds > 0L) {
            delay(1000L)
            lockoutSeconds = securityManager.getRemainingPinLockoutSeconds()
        }
    }

    // Live countdown during Recovery DOB lockout
    LaunchedEffect(dobLockoutSeconds) {
        while (dobLockoutSeconds > 0L) {
            delay(1000L)
            dobLockoutSeconds = securityManager.getRemainingDobLockoutSeconds()
        }
    }

    fun triggerBiometricPrompt() {
        if (isPinMissingRecovery || lockoutSeconds > 0L) return
        if (activity != null && isBiometricEnabled && securityManager.canAuthenticateWithBiometrics(context)) {
            securityManager.showBiometricPrompt(
                activity = activity,
                onSuccess = { onUnlockSuccess() },
                onError = { /* Fallback to keypad */ }
            )
        }
    }

    fun submitPinForVerification(pinCandidate: String) {
        if (isVerifying || lockoutSeconds > 0L || pinCandidate.length < 4) return
        isVerifying = true
        coroutineScope.launch {
            val result = withContext(Dispatchers.Default) {
                securityManager.verifyPinResult(pinCandidate)
            }
            isVerifying = false
            when (result) {
                is PinVerifyResult.Success -> {
                    enteredPin = ""
                    statusMessage = null
                    onUnlockSuccess()
                }
                is PinVerifyResult.Invalid -> {
                    isPinError = true
                    statusMessage = "Incorrect PIN (${result.attemptsUntilLockout} left before cooldown)"
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    delay(450L)
                    enteredPin = ""
                    isPinError = false
                }
                is PinVerifyResult.LockedOut -> {
                    isPinError = true
                    lockoutSeconds = result.remainingSeconds
                    statusMessage = "Too many attempts. Try again in ${result.remainingSeconds}s"
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    delay(350L)
                    enteredPin = ""
                    isPinError = false
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!isPinMissingRecovery) {
            delay(300L)
            triggerBiometricPrompt()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasLight)
    ) {
        // Ambient Royal Blue Top Wash
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Primary100.copy(alpha = 0.70f),
                            Primary50.copy(alpha = 0.40f),
                            Color.Transparent
                        )
                    )
                )
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Profile & Lock Emblem Section
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = 28.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(76.dp),
                        shape = CircleShape,
                        color = CardWhite,
                        border = BorderStroke(2.dp, Primary200),
                        shadowElevation = if (AppThemeState.isPitchBlack) 0.dp else 4.dp
                    ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                            .clip(CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        val imageModel = remember(profileImageUri) {
                            if (!profileImageUri.isNullOrBlank()) {
                                try {
                                    if (profileImageUri.startsWith("/")) {
                                        val file = File(profileImageUri)
                                        if (file.exists()) file else profileImageUri
                                    } else profileImageUri
                                } catch (_: Exception) {
                                    profileImageUri
                                }
                            } else null
                        }

                        if (imageModel != null) {
                            SubcomposeAsyncImage(
                                model = imageModel,
                                contentDescription = "Profile Avatar",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                                error = {
                                    Surface(
                                        modifier = Modifier.fillMaxSize(),
                                        shape = CircleShape,
                                        color = Primary50
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = profileName.take(1).uppercase().ifBlank { "M" },
                                                fontSize = 28.sp,
                                                fontWeight = FontWeight.Black,
                                                color = PrimaryTextOnSoft
                                            )
                                        }
                                    }
                                }
                            )
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                shape = CircleShape,
                                color = Primary50
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "Vault Locked",
                                        tint = PrimaryTextOnSoft,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = profileName.ifBlank { "MyFin Vault" },
                    fontWeight = FontWeight.Black,
                    fontSize = 20.sp,
                    color = TextDark,
                    letterSpacing = (-0.3).sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                val helperLabel = when {
                    isPinMissingRecovery -> "Security credentials need recovery to unlock"
                    lockoutSeconds > 0L -> "Vault locked for ${lockoutSeconds}s due to failed attempts"
                    isPinError && !statusMessage.isNullOrBlank() -> statusMessage!!
                    !statusMessage.isNullOrBlank() -> statusMessage!!
                    else -> "Enter Master PIN to unlock vault"
                }

                Text(
                    text = helperLabel,
                    fontSize = 12.5.sp,
                    fontWeight = if (isPinError || lockoutSeconds > 0L) FontWeight.Bold else FontWeight.Normal,
                    color = if (isPinError || lockoutSeconds > 0L) Error700 else TextMuted,
                    textAlign = TextAlign.Center,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )

                if (securityManager.isUsingFallbackStorage) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = AppShapes.pill,
                        color = Warning100,
                        border = BorderStroke(0.6.dp, Warning500.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Warning700, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Device keystore unavailable; using app-private lock storage.",
                                fontSize = 10.5.sp,
                                color = Warning700,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                if (showKeystoreResetNotice) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = AppShapes.panel,
                        color = Warning100,
                        border = BorderStroke(0.6.dp, Warning500.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(0.92f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Warning700, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Device keystore reset detected; lock settings were re-initialized. Your database remains intact.",
                                fontSize = 11.sp,
                                color = Warning700,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 15.sp,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    securityManager.acknowledgeKeystoreReset()
                                    showKeystoreResetNotice = false
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("Dismiss", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Warning700)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                val dotCount = when {
                    hasKnownLength -> storedPinLength
                    enteredPin.length > 4 -> 6
                    else -> 4
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.semantics(mergeDescendants = true) {
                        contentDescription = "${enteredPin.length} of $dotCount digits entered"
                    }
                ) {
                    repeat(dotCount) { index ->
                        val isFilled = index < enteredPin.length
                        val dotSize by animateDpAsState(
                            targetValue = if (isFilled) 15.dp else 13.dp,
                            animationSpec = tween(150),
                            label = "dotSize"
                        )
                        val dotColor by animateColorAsState(
                            targetValue = when {
                                isPinError || lockoutSeconds > 0L -> Error500
                                isFilled -> PrimaryAccent
                                else -> Neutral200
                            },
                            animationSpec = tween(150),
                            label = "dotColor"
                        )

                        Box(
                            modifier = Modifier
                                .size(dotSize)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }

                // For legacy PINs whose exact length isn't recorded yet, allow explicit submission at 4–5 digits
                AnimatedVisibility(visible = !hasKnownLength && enteredPin.length in 4..5 && !isPinMissingRecovery) {
                    Column {
                        Spacer(modifier = Modifier.height(14.dp))
                        FilledTonalButton(
                            onClick = { submitPinForVerification(enteredPin) },
                            enabled = !isVerifying && lockoutSeconds == 0L,
                            shape = AppShapes.pill
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Unlock", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        }
                    }
                }
            }

            // Keypad Grid
            Column(
                modifier = Modifier.fillMaxWidth(0.85f),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                val keys = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("BIO", "0", "DEL")
                )

                val maxLen = if (hasKnownLength) storedPinLength else 6
                val keypadEnabled = !isPinError && !isVerifying && lockoutSeconds == 0L && !isPinMissingRecovery

                keys.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        row.forEach { key ->
                            when (key) {
                                "DEL" -> {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                            .combinedClickable(
                                                enabled = keypadEnabled,
                                                role = Role.Button,
                                                onClick = {
                                                    if (enteredPin.isNotEmpty()) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        enteredPin = enteredPin.dropLast(1)
                                                    }
                                                },
                                                onLongClick = {
                                                    if (enteredPin.isNotEmpty()) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        enteredPin = ""
                                                    }
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Backspace,
                                            contentDescription = "Delete (Long-press to clear)",
                                            tint = if (keypadEnabled) TextDark else Neutral400,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                "BIO" -> {
                                    if (isBiometricEnabled && !isPinMissingRecovery) {
                                        IconButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                triggerBiometricPrompt()
                                            },
                                            enabled = lockoutSeconds == 0L,
                                            modifier = Modifier
                                                .size(64.dp)
                                                .clip(CircleShape)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Fingerprint,
                                                contentDescription = "Unlock with Biometrics",
                                                tint = if (lockoutSeconds == 0L) PrimaryAccent else Neutral400,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.size(64.dp))
                                    }
                                }
                                else -> {
                                    Surface(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .shadow(if (AppThemeState.isPitchBlack) 0.dp else 2.dp, CircleShape)
                                            .clip(CircleShape)
                                            .clickable(enabled = keypadEnabled, role = Role.Button) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                if (enteredPin.length < maxLen) {
                                                    val newPin = enteredPin + key
                                                    enteredPin = newPin
                                                    statusMessage = null

                                                    val shouldVerify = if (hasKnownLength) {
                                                        newPin.length == storedPinLength
                                                    } else {
                                                        newPin.length == 6
                                                    }
                                                    if (shouldVerify) {
                                                        submitPinForVerification(newPin)
                                                    }
                                                }
                                            },
                                        shape = CircleShape,
                                        color = if (keypadEnabled) CardWhite else Neutral100,
                                        border = BorderStroke(0.8.dp, BorderLight)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = key,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 22.sp,
                                                color = if (keypadEnabled) TextDark else Neutral400,
                                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Forgot PIN / Recovery Trigger
            TextButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    recoveryStep = if (isPinMissingRecovery && recoveryDob.isBlank() && securityManager.getRecoveryDob().isNullOrBlank()) 2 else 1
                    recoveryDobInput = ""
                    newMasterPinInput = ""
                    confirmNewPinInput = ""
                    showResetDialog = true
                },
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                Text(
                    text = if (isPinMissingRecovery) "Restore Master PIN" else "Forgot Master PIN?",
                    fontSize = 13.sp,
                    color = PrimaryAccent,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        }

        if (showResetDialog) {
            BackHandler(enabled = isPinMissingRecovery) {}
            val hasRecoveryDob = !securityManager.getRecoveryDob().isNullOrBlank() ||
                (securityManager.normalizeDobToDmy(recoveryDob) != null)
            val recoverySheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
                confirmValueChange = { targetValue ->
                    !isPinMissingRecovery || targetValue != SheetValue.Hidden
                }
            )

            AppModalBottomSheet(
                onDismissRequest = {
                    if (!isPinMissingRecovery) {
                        showResetDialog = false
                        enteredPin = ""
                    }
                },
                sheetState = recoverySheetState,
                cornerRadius = 26.dp,
                properties = ModalBottomSheetDefaults.properties(
                    shouldDismissOnBackPress = !isPinMissingRecovery
                )
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Primary50,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.LockReset,
                                    contentDescription = null,
                                    tint = PrimaryAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Text(
                            text = if (recoveryStep == 1) "Verify Recovery Key" else "Set New Master PIN",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = TextDark
                        )
                    }

                    val submitRecoveryDob: () -> Unit = {
                        val dobLockout = securityManager.getRemainingDobLockoutSeconds()
                        if (dobLockout > 0L) {
                            dobLockoutSeconds = dobLockout
                            Toast.makeText(context, "Too many attempts. Try again in ${dobLockout}s", Toast.LENGTH_SHORT).show()
                        } else {
                            val isDobMatched = securityManager.verifyRecoveryDob(recoveryDobInput, recoveryDob)
                            if (isDobMatched) {
                                dobLockoutSeconds = 0L
                                recoveryStep = 2
                            } else {
                                dobLockoutSeconds = securityManager.getRemainingDobLockoutSeconds()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                Toast.makeText(context, "Recovery Date of Birth does not match", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }

                    if (recoveryStep == 1) {
                        Text(
                            text = if (hasRecoveryDob) {
                                "Enter the Date of Birth bound during setup to verify ownership. Your account data will remain 100% intact."
                            } else {
                                "No recovery Date of Birth was configured for this vault. Set a recovery DOB in Settings after unlocking with your PIN or biometrics."
                            },
                            fontSize = 12.sp,
                            color = TextMuted,
                            lineHeight = 17.sp
                        )
                        if (hasRecoveryDob) {
                            if (dobLockoutSeconds > 0L) {
                                Surface(
                                    shape = AppShapes.panel,
                                    color = Error100,
                                    border = BorderStroke(0.6.dp, Error500.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Recovery verification locked. Try again in ${dobLockoutSeconds}s",
                                        fontSize = 11.5.sp,
                                        color = Error700,
                                        fontWeight = FontWeight.SemiBold,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = recoveryDobInput,
                                onValueChange = { recoveryDobInput = it },
                                placeholder = { Text("DD/MM/YYYY or YYYY-MM-DD", fontSize = 12.5.sp) },
                                singleLine = true,
                                enabled = dobLockoutSeconds == 0L,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { submitRecoveryDob() }),
                                modifier = Modifier.fillMaxWidth(),
                                shape = AppShapes.inputField,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = PrimaryAccent,
                                    unfocusedBorderColor = BorderLight
                                )
                            )
                        }
                    } else {
                        Text(
                            text = "Choose a new 4–6 digit Master PIN to secure your vault.",
                            fontSize = 12.sp,
                            color = TextMuted,
                            lineHeight = 17.sp
                        )
                        OutlinedTextField(
                            value = newMasterPinInput,
                            onValueChange = { if (it.length <= 6) newMasterPinInput = it.filter { ch -> ch.isDigit() } },
                            placeholder = { Text("New Master PIN (4-6 digits)", fontSize = 12.5.sp) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth(),
                            shape = AppShapes.inputField,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PrimaryAccent,
                                unfocusedBorderColor = BorderLight
                            )
                        )
                        OutlinedTextField(
                            value = confirmNewPinInput,
                            onValueChange = { if (it.length <= 6) confirmNewPinInput = it.filter { ch -> ch.isDigit() } },
                            placeholder = { Text("Confirm New Master PIN", fontSize = 12.5.sp) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth(),
                            shape = AppShapes.inputField,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PrimaryAccent,
                                unfocusedBorderColor = BorderLight
                            )
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!isPinMissingRecovery && !(recoveryStep == 1 && !hasRecoveryDob)) {
                            OutlinedButton(
                                onClick = {
                                    showResetDialog = false
                                    enteredPin = ""
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp),
                                shape = AppShapes.pill
                            ) {
                                Text("Cancel", color = TextDark)
                            }
                        }

                        if (recoveryStep == 1 && !hasRecoveryDob) {
                            Button(
                                onClick = { showResetDialog = false },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Primary600,
                                    contentColor = contrastOnColor(Primary600)
                                ),
                                shape = AppShapes.pill,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                            ) {
                                Text("OK", fontWeight = FontWeight.Bold, color = contrastOnColor(Primary600))
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (recoveryStep == 1) {
                                        submitRecoveryDob()
                                    } else {
                                        if (newMasterPinInput.length !in 4..6) {
                                            Toast.makeText(context, "PIN must be 4 to 6 digits", Toast.LENGTH_SHORT).show()
                                        } else if (newMasterPinInput != confirmNewPinInput) {
                                            Toast.makeText(context, "PINs do not match", Toast.LENGTH_SHORT).show()
                                        } else {
                                            onResetPasswordOnly(newMasterPinInput)
                                            Toast.makeText(context, "Master PIN updated successfully", Toast.LENGTH_SHORT).show()
                                            showResetDialog = false
                                            enteredPin = ""
                                            statusMessage = null
                                            lockoutSeconds = 0L
                                            onUnlockSuccess()
                                        }
                                    }
                                },
                                enabled = recoveryStep != 1 || dobLockoutSeconds == 0L,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Primary600,
                                    contentColor = contrastOnColor(Primary600)
                                ),
                                shape = AppShapes.pill,
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(46.dp)
                            ) {
                                Text(
                                    text = if (recoveryStep == 1) "Verify DOB" else "Update PIN & Unlock",
                                    fontWeight = FontWeight.Bold,
                                    color = contrastOnColor(Primary600)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }
}
