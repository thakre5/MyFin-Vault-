@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.myfin.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.data.BackupEnvelopeInfo
import com.example.myfin.data.BackupKeyMode
import com.example.myfin.data.SecurityManager
import com.example.myfin.ui.onboarding.components.OnboardingDateVisualTransformation
import com.example.myfin.ui.onboarding.components.sanitizeDobDigits
import com.example.myfin.ui.theme.*

/**
 * Shared bottom sheet used by BOTH Manual Encrypted Backup Export AND Enabling Weekly Auto-Backup.
 * Always enforces encryption (no unencrypted exports), allowing either a Custom Restore Key
 * or the user's Recovery Date of Birth.
 */
@Composable
fun BackupKeySetupBottomSheet(
    title: String,
    subtitle: String,
    confirmButtonText: String,
    existingDob: String,
    initialMode: BackupKeyMode = if (SecurityManager.normalizeDobString(existingDob) != null) BackupKeyMode.DOB else BackupKeyMode.CUSTOM,
    onDismiss: () -> Unit,
    onConfirm: (keyMode: BackupKeyMode, customPassphrase: String, dobInputIfUpdated: String?) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    val validExistingDob = remember(existingDob) { SecurityManager.formatDobDmyWithSlashes(existingDob) }

    var selectedMode by remember(initialMode) { mutableStateOf(initialMode) }
    var customKey by remember { mutableStateOf("") }
    var confirmCustomKey by remember { mutableStateOf("") }
    var showCustomKey by remember { mutableStateOf(false) }
    var showConfirmCustomKey by remember { mutableStateOf(false) }
    var dobDigits by remember(existingDob) {
        mutableStateOf(SecurityManager.normalizeDobString(existingDob).orEmpty())
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 26.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 22.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(shape = CircleShape, color = Primary50, modifier = Modifier.size(38.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = Primary600, modifier = Modifier.size(20.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = title, fontWeight = FontWeight.Black, fontSize = 17.sp, color = TextDark)
                    Text(text = subtitle, fontSize = 11.5.sp, color = TextMuted)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            // Option 1: Use Recovery DOB
            val dobSelected = selectedMode == BackupKeyMode.DOB
            Surface(
                shape = AppShapes.card,
                color = if (dobSelected) Primary50.copy(alpha = 0.55f) else CanvasLight,
                border = BorderStroke(if (dobSelected) 1.4.dp else 0.8.dp, if (dobSelected) Primary600 else BorderLight),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppShapes.card)
                    .selectable(
                        selected = dobSelected,
                        role = Role.RadioButton,
                        onClick = {
                            selectedMode = BackupKeyMode.DOB
                            errorMsg = null
                        }
                    )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RadioButton(
                            selected = dobSelected,
                            onClick = null
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Use Current Recovery Key (DOB)", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = TextDark)
                            Text(
                                text = if (validExistingDob != null) {
                                    "Uses your saved DOB ($validExistingDob)"
                                } else {
                                    "No DOB saved yet — enter below to save & encrypt"
                                },
                                fontSize = 11.sp,
                                color = if (validExistingDob != null) PrimaryTextOnSoft else Warning700
                            )
                        }
                    }

                    if (dobSelected) {
                        if (validExistingDob == null) {
                            OutlinedTextField(
                                value = dobDigits,
                                onValueChange = {
                                    dobDigits = sanitizeDobDigits(it)
                                    errorMsg = null
                                },
                                label = { Text("Set Recovery DOB (DD/MM/YYYY)") },
                                placeholder = { Text("DD/MM/YYYY") },
                                visualTransformation = OnboardingDateVisualTransformation,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = AppShapes.inputField,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Surface(
                            shape = AppShapes.panel,
                            color = Warning100,
                            border = BorderStroke(0.7.dp, Warning500.copy(alpha = 0.7f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Warning700, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Your Date of Birth will be used to decrypt & restore this backup. If lost or forgotten, this backup cannot be recovered.",
                                    fontSize = 11.sp,
                                    color = Warning700,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    }
                }
            }

            // Option 2: Custom Restore Key
            val customSelected = selectedMode == BackupKeyMode.CUSTOM
            Surface(
                shape = AppShapes.card,
                color = if (customSelected) Primary50.copy(alpha = 0.55f) else CanvasLight,
                border = BorderStroke(if (customSelected) 1.4.dp else 0.8.dp, if (customSelected) Primary600 else BorderLight),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppShapes.card)
                    .selectable(
                        selected = customSelected,
                        role = Role.RadioButton,
                        onClick = {
                            selectedMode = BackupKeyMode.CUSTOM
                            errorMsg = null
                        }
                    )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RadioButton(
                            selected = customSelected,
                            onClick = null
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Set Custom Restore Key (Strongest)", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = TextDark)
                            Text("Protects your vault with a dedicated passphrase (min 6 chars)", fontSize = 11.sp, color = TextMuted)
                        }
                    }

                    if (customSelected) {
                        OutlinedTextField(
                            value = customKey,
                            onValueChange = {
                                customKey = it
                                errorMsg = null
                            },
                            label = { Text("Restore Key (min 6 chars)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            visualTransformation = if (showCustomKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showCustomKey = !showCustomKey }) {
                                    Icon(
                                        imageVector = if (showCustomKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showCustomKey) "Hide Restore Key" else "Show Restore Key",
                                        tint = TextMuted
                                    )
                                }
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            shape = AppShapes.inputField,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = confirmCustomKey,
                            onValueChange = {
                                confirmCustomKey = it
                                errorMsg = null
                            },
                            label = { Text("Confirm Restore Key", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            visualTransformation = if (showConfirmCustomKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showConfirmCustomKey = !showConfirmCustomKey }) {
                                    Icon(
                                        imageVector = if (showConfirmCustomKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showConfirmCustomKey) "Hide Confirm Key" else "Show Confirm Key",
                                        tint = TextMuted
                                    )
                                }
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            shape = AppShapes.inputField,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            }

            if (errorMsg != null) {
                Text(
                    text = errorMsg.orEmpty(),
                    color = Error700,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = AppShapes.pill
                ) {
                    Text("Cancel", color = TextDark)
                }
                Button(
                    onClick = {
                        if (selectedMode == BackupKeyMode.CUSTOM) {
                            val clean = customKey.trim()
                            when {
                                clean.length < 6 -> errorMsg = "Custom Restore Key must be at least 6 characters."
                                clean != confirmCustomKey.trim() -> errorMsg = "Restore keys do not match."
                                else -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onConfirm(BackupKeyMode.CUSTOM, clean, null)
                                }
                            }
                        } else {
                            val resolvedDob = validExistingDob ?: SecurityManager.formatDobDmyWithSlashes(dobDigits)
                            if (resolvedDob == null) {
                                errorMsg = "Enter a valid past calendar Date of Birth (DD/MM/YYYY)."
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onConfirm(
                                    BackupKeyMode.DOB,
                                    resolvedDob,
                                    if (validExistingDob == null) resolvedDob else null
                                )
                            }
                        }
                    },
                    modifier = Modifier.weight(1.4f).heightIn(min = 48.dp),
                    shape = AppShapes.pill,
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text(confirmButtonText, fontWeight = FontWeight.Bold, color = contrastOnColor(Primary600), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

/**
 * Shared Bottom Sheet for decrypting & restoring a vault snapshot across Settings and Onboarding.
 * Supports step-2 mandatory Recovery DOB + App PIN capture BEFORE any Room DB write commits.
 */
@Composable
fun RestoreBackupBottomSheet(
    envelopeInfo: BackupEnvelopeInfo,
    isOnboardingRestore: Boolean,
    needsMandatoryDob: Boolean,
    needsMandatoryPin: Boolean,
    passphrase: String,
    onPassphraseChange: (String) -> Unit,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onAttemptRestore: (passphraseUsed: String?, overrideDob: String?, newPin: String?) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    var mandatoryDobDigits by remember { mutableStateOf("") }
    var newPinInput by remember { mutableStateOf("") }
    var confirmPinInput by remember { mutableStateOf("") }
    var showNewPin by remember { mutableStateOf(false) }
    var showConfirmPin by remember { mutableStateOf(false) }
    var showPassphrase by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val inSecuritySetupStep = needsMandatoryDob || needsMandatoryPin
    val isDobProtected = envelopeInfo.keyMode == BackupKeyMode.DOB

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 26.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 22.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(shape = CircleShape, color = Primary50, modifier = Modifier.size(38.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (inSecuritySetupStep) Icons.Default.VerifiedUser else Icons.Default.Backup,
                            contentDescription = null,
                            tint = Primary600,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            inSecuritySetupStep -> "Set Mandatory Vault Recovery Key"
                            envelopeInfo.isEncrypted -> "Unlock & Restore Backup"
                            else -> "Restore Vault Snapshot?"
                        },
                        fontWeight = FontWeight.Black,
                        fontSize = 17.sp,
                        color = TextDark
                    )
                    Text(
                        text = when {
                            inSecuritySetupStep -> "Required before your backup is restored into this device"
                            isDobProtected -> "Encrypted with your Recovery Date of Birth"
                            envelopeInfo.isEncrypted -> "Encrypted with a Custom Restore Key"
                            else -> "Replaces current ledger & settings"
                        },
                        fontSize = 11.5.sp,
                        color = TextMuted
                    )
                }
            }

            if (inSecuritySetupStep) {
                Surface(
                    shape = AppShapes.panel,
                    color = Primary50,
                    border = BorderStroke(0.8.dp, Primary200),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = buildString {
                            append("Why this is required: Your Recovery Date of Birth secures future encrypted backups and lets you reset a forgotten App PIN offline without losing data. ")
                            if (needsMandatoryDob) {
                                append("Your backup file does not contain a valid DOB yet — set it now before the restore completes.")
                            } else {
                                append("Set a 4–6 digit App PIN for this device before entering your restored vault.")
                            }
                        },
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = TextDark,
                        modifier = Modifier.padding(14.dp)
                    )
                }

                if (needsMandatoryDob) {
                    OutlinedTextField(
                        value = mandatoryDobDigits,
                        onValueChange = {
                            mandatoryDobDigits = sanitizeDobDigits(it)
                            localError = null
                        },
                        label = { Text("Recovery Date of Birth (DD/MM/YYYY)") },
                        placeholder = { Text("DD/MM/YYYY") },
                        visualTransformation = OnboardingDateVisualTransformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = AppShapes.inputField,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (needsMandatoryPin) {
                    OutlinedTextField(
                        value = newPinInput,
                        onValueChange = {
                            newPinInput = it.filter(Char::isDigit).take(6)
                            localError = null
                        },
                        label = { Text("Create App PIN (4–6 digits)") },
                        singleLine = true,
                        visualTransformation = if (showNewPin) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showNewPin = !showNewPin }) {
                                Icon(
                                    imageVector = if (showNewPin) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showNewPin) "Hide PIN" else "Show PIN",
                                    tint = TextMuted
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        shape = AppShapes.inputField,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPinInput,
                        onValueChange = {
                            confirmPinInput = it.filter(Char::isDigit).take(6)
                            localError = null
                        },
                        label = { Text("Confirm App PIN") },
                        singleLine = true,
                        visualTransformation = if (showConfirmPin) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showConfirmPin = !showConfirmPin }) {
                                Icon(
                                    imageVector = if (showConfirmPin) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showConfirmPin) "Hide PIN" else "Show PIN",
                                    tint = TextMuted
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        shape = AppShapes.inputField,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Text(
                    text = if (isOnboardingRestore) {
                        "Your backup will only be restored once the key is verified."
                    } else {
                        "All existing transactions, accounts, notes, and plans will be replaced with this verified snapshot."
                    },
                    fontSize = 12.sp,
                    color = TextMuted,
                    lineHeight = 17.sp
                )

                if (envelopeInfo.isEncrypted) {
                    if (isDobProtected) {
                        OutlinedTextField(
                            value = passphrase,
                            onValueChange = {
                                onPassphraseChange(sanitizeDobDigits(it))
                                localError = null
                            },
                            label = { Text("Recovery DOB (DD/MM/YYYY)") },
                            placeholder = { Text("DD/MM/YYYY") },
                            visualTransformation = OnboardingDateVisualTransformation,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = AppShapes.inputField,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        OutlinedTextField(
                            value = passphrase,
                            onValueChange = {
                                onPassphraseChange(it)
                                localError = null
                            },
                            label = { Text("Restore Key / Passphrase", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showPassphrase = !showPassphrase }) {
                                    Icon(
                                        imageVector = if (showPassphrase) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showPassphrase) "Hide Restore Key" else "Show Restore Key",
                                        tint = TextMuted
                                    )
                                }
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            shape = AppShapes.inputField,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            val shownError = localError ?: errorMessage
            if (!shownError.isNullOrBlank()) {
                Text(
                    text = shownError,
                    color = Error700,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = AppShapes.pill
                ) {
                    Text("Cancel", color = TextDark)
                }
                Button(
                    onClick = {
                        if (inSecuritySetupStep) {
                            val resolvedDob = if (needsMandatoryDob) {
                                SecurityManager.formatDobDmyWithSlashes(mandatoryDobDigits).also {
                                    if (it == null) {
                                        localError = "Enter a valid past calendar Date of Birth (DD/MM/YYYY)."
                                    }
                                }
                            } else null
                            if (needsMandatoryDob && resolvedDob == null) return@Button

                            val resolvedPin = if (needsMandatoryPin) {
                                when {
                                    newPinInput.length !in 4..6 -> {
                                        localError = "App PIN must be 4 to 6 digits."
                                        null
                                    }
                                    newPinInput != confirmPinInput -> {
                                        localError = "App PINs do not match."
                                        null
                                    }
                                    else -> newPinInput
                                }
                            } else null
                            if (needsMandatoryPin && resolvedPin == null) return@Button

                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAttemptRestore(
                                if (envelopeInfo.isEncrypted) passphrase else null,
                                resolvedDob,
                                resolvedPin
                            )
                        } else {
                            if (envelopeInfo.isEncrypted && passphrase.isBlank()) {
                                localError = if (isDobProtected) {
                                    "Enter the Recovery Date of Birth used for this backup."
                                } else {
                                    "Enter the Restore Key for this backup."
                                }
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onAttemptRestore(
                                    if (envelopeInfo.isEncrypted) passphrase else null,
                                    null,
                                    null
                                )
                            }
                        }
                    },
                    modifier = Modifier.weight(1.4f).heightIn(min = 48.dp),
                    shape = AppShapes.pill,
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text(
                        text = when {
                            inSecuritySetupStep -> "Save & Restore Vault"
                            envelopeInfo.isEncrypted -> "Verify & Restore"
                            else -> "Restore Snapshot"
                        },
                        fontWeight = FontWeight.Bold,
                        color = contrastOnColor(Primary600),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

/**
 * Non-dismissible full-screen recovery DOB gate shown if a user ever reaches MainActivity
 * without a valid Recovery DOB on their profile. Blocks main vault entry until completed.
 */
@Composable
fun MandatoryRecoveryDobGateScreen(
    requiresPin: Boolean,
    onSaveDobAndPin: (dob: String, pin: String?, onDone: (Boolean, String) -> Unit) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { false }
    )
    val haptic = LocalHapticFeedback.current
    var dobDigits by remember { mutableStateOf("") }
    var pinInput by remember { mutableStateOf("") }
    var confirmPinInput by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var showConfirmPin by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasLight)
    ) {
        AppModalBottomSheet(
            onDismissRequest = { /* Non-dismissible security requirement */ },
            sheetState = sheetState,
            showDragHandle = false,
            cornerRadius = 26.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 22.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(shape = CircleShape, color = Primary50, modifier = Modifier.size(40.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = Primary600, modifier = Modifier.size(20.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Recovery DOB Required", fontWeight = FontWeight.Black, fontSize = 18.sp, color = TextDark)
                        Text("Mandatory offline vault safeguard", fontSize = 11.5.sp, color = TextMuted)
                    }
                }

                Surface(
                    shape = AppShapes.panel,
                    color = Primary50,
                    border = BorderStroke(0.8.dp, Primary200),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Your Date of Birth acts as your master offline recovery key. It lets you reset a forgotten App PIN without wiping your data and encrypts backups when you skip setting a separate Restore Key. You must set it before accessing your vault.",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = TextDark,
                        modifier = Modifier.padding(14.dp)
                    )
                }

                OutlinedTextField(
                    value = dobDigits,
                    onValueChange = {
                        dobDigits = sanitizeDobDigits(it)
                        errorMsg = null
                    },
                    label = { Text("Date of Birth (DD/MM/YYYY)") },
                    placeholder = { Text("DD/MM/YYYY") },
                    visualTransformation = OnboardingDateVisualTransformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = AppShapes.inputField,
                    modifier = Modifier.fillMaxWidth()
                )

                if (requiresPin) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = {
                            pinInput = it.filter(Char::isDigit).take(6)
                            errorMsg = null
                        },
                        label = { Text("App PIN (4–6 digits)") },
                        singleLine = true,
                        visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPin = !showPin }) {
                                Icon(
                                    imageVector = if (showPin) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showPin) "Hide PIN" else "Show PIN",
                                    tint = TextMuted
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        shape = AppShapes.inputField,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPinInput,
                        onValueChange = {
                            confirmPinInput = it.filter(Char::isDigit).take(6)
                            errorMsg = null
                        },
                        label = { Text("Confirm App PIN") },
                        singleLine = true,
                        visualTransformation = if (showConfirmPin) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showConfirmPin = !showConfirmPin }) {
                                Icon(
                                    imageVector = if (showConfirmPin) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showConfirmPin) "Hide PIN" else "Show PIN",
                                    tint = TextMuted
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        shape = AppShapes.inputField,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = Error700,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    onClick = {
                        val formatted = SecurityManager.formatDobDmyWithSlashes(dobDigits)
                        if (formatted == null) {
                            errorMsg = "Enter a valid past calendar Date of Birth (DD/MM/YYYY)."
                            return@Button
                        }
                        if (requiresPin) {
                            if (pinInput.length !in 4..6) {
                                errorMsg = "App PIN must be 4 to 6 digits."
                                return@Button
                            }
                            if (pinInput != confirmPinInput) {
                                errorMsg = "App PINs do not match."
                                return@Button
                            }
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSaveDobAndPin(formatted, if (requiresPin) pinInput else null) { ok, msg ->
                            if (!ok) errorMsg = msg
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = AppShapes.pill,
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text("Save Recovery Key & Enter Vault", fontWeight = FontWeight.Bold, color = contrastOnColor(Primary600))
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}
