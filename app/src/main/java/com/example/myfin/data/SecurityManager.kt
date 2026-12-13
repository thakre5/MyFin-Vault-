package com.example.myfin.data

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.File
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

sealed class PinVerifyResult {
    data object Success : PinVerifyResult()
    data class Invalid(val failedAttempts: Int, val attemptsUntilLockout: Int) : PinVerifyResult()
    data class LockedOut(val remainingSeconds: Long) : PinVerifyResult()
}

class SecurityManager(private val context: Context) {

    @Volatile
    var isUsingFallbackStorage: Boolean = false
        private set

    @Volatile
    var wasKeystoreResetDetected: Boolean = false
        private set

    private val sharedPreferences: SharedPreferences = createEncryptedPreferences(context.applicationContext).also { prefs ->
        if (wasKeystoreResetDetected) {
            prefs.edit().putBoolean(KEY_KEYSTORE_RESET_PENDING, true).apply()
        } else if (prefs.getBoolean(KEY_KEYSTORE_RESET_PENDING, false)) {
            wasKeystoreResetDetected = true
        }
    }

    private fun createEncryptedPreferences(appContext: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            EncryptedSharedPreferences.create(
                appContext,
                PREFS_FILE_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            if (e is GeneralSecurityException || e is java.io.IOException) {
                try {
                    val parentDir = appContext.filesDir.parentFile
                    val prefsFile = File(parentDir, "shared_prefs/$PREFS_FILE_NAME.xml")
                    if (prefsFile.exists()) {
                        wasKeystoreResetDetected = true
                        prefsFile.delete()
                    }

                    try {
                        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                        if (keyStore.containsAlias(MasterKey.DEFAULT_MASTER_KEY_ALIAS)) {
                            wasKeystoreResetDetected = true
                            keyStore.deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)
                        }
                    } catch (_: Exception) {}

                    val masterKey = MasterKey.Builder(appContext)
                        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                        .build()

                    EncryptedSharedPreferences.create(
                        appContext,
                        PREFS_FILE_NAME,
                        masterKey,
                        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                    )
                } catch (_: Exception) {
                    isUsingFallbackStorage = true
                    appContext.getSharedPreferences(FALLBACK_PREFS_NAME, Context.MODE_PRIVATE)
                }
            } else {
                isUsingFallbackStorage = true
                appContext.getSharedPreferences(FALLBACK_PREFS_NAME, Context.MODE_PRIVATE)
            }
        }
    }

    // ========================================================================
    // 1. PBKDF2 PIN HASHING, LENGTH METADATA & RATE-LIMITED AUTHENTICATION
    // ========================================================================

    fun isPinSet(): Boolean {
        val hasHash = sharedPreferences.getString(KEY_PIN_HASH, null) != null
        val hasLegacyPin = sharedPreferences.getString(KEY_PIN_LEGACY, null) != null
        return hasHash || hasLegacyPin
    }

    fun getPinLength(): Int {
        return sharedPreferences.getInt(KEY_PIN_LENGTH, 0)
    }

    fun setPin(pin: String): Boolean {
        val trimmed = pin.trim()
        if (trimmed.length !in 4..6 || !trimmed.all { it.isDigit() }) return false

        val salt = generateSalt()
        val iterations = CURRENT_HASH_ITERATIONS
        val hash = hashPinWithSalt(trimmed, salt, iterations)
        val saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashBase64 = Base64.encodeToString(hash, Base64.NO_WRAP)

        return sharedPreferences.edit()
            .putString(KEY_PIN_HASH, hashBase64)
            .putString(KEY_PIN_SALT, saltBase64)
            .putInt(KEY_PIN_LENGTH, trimmed.length)
            .putInt(KEY_PIN_ITERATIONS, iterations)
            .remove(KEY_PIN_LEGACY)
            .putInt(KEY_FAILED_PIN_ATTEMPTS, 0)
            .putLong(KEY_PIN_LOCKOUT_UNTIL_ELAPSED, 0L)
            .putBoolean(KEY_IS_SESSION_LOCKED, false)
            .putLong(KEY_LAST_BACKGROUND_ELAPSED, 0L)
            .commit()
    }

    fun getRemainingPinLockoutSeconds(): Long {
        val lockoutUntil = sharedPreferences.getLong(KEY_PIN_LOCKOUT_UNTIL_ELAPSED, 0L)
        if (lockoutUntil <= 0L) return 0L
        val now = SystemClock.elapsedRealtime()
        // If device rebooted (elapsedRealtime reset below previous lockout), do not trap forever; enforce short cooldown
        if (lockoutUntil - now > MAX_LOCKOUT_MILLIS) {
            sharedPreferences.edit()
                .putLong(KEY_PIN_LOCKOUT_UNTIL_ELAPSED, now + 30_000L)
                .commit()
            return 30L
        }
        val remainingMs = lockoutUntil - now
        return if (remainingMs > 0L) ((remainingMs + 999L) / 1000L) else 0L
    }

    fun verifyPinResult(enteredPin: String): PinVerifyResult {
        val remainingLockout = getRemainingPinLockoutSeconds()
        if (remainingLockout > 0L) {
            return PinVerifyResult.LockedOut(remainingLockout)
        }

        val trimmedEntered = enteredPin.trim()
        val storedHashBase64 = sharedPreferences.getString(KEY_PIN_HASH, null)
        val storedSaltBase64 = sharedPreferences.getString(KEY_PIN_SALT, null)
        val storedIterations = sharedPreferences.getInt(KEY_PIN_ITERATIONS, LEGACY_HASH_ITERATIONS)

        if (storedHashBase64 != null && storedSaltBase64 != null) {
            val salt = Base64.decode(storedSaltBase64, Base64.NO_WRAP)
            val computedHash = hashPinWithSalt(trimmedEntered, salt, storedIterations)
            val computedHashBase64 = Base64.encodeToString(computedHash, Base64.NO_WRAP)
            val isValid = constantTimeEquals(storedHashBase64, computedHashBase64)
            if (isValid) {
                // Transparently upgrade iteration count & record PIN length on successful verify
                val currentLength = sharedPreferences.getInt(KEY_PIN_LENGTH, 0)
                if (storedIterations < CURRENT_HASH_ITERATIONS || currentLength == 0) {
                    setPin(trimmedEntered)
                } else {
                    resetPinFailuresAndUnlock()
                }
                return PinVerifyResult.Success
            }
            return recordFailedPinAttempt()
        }

        // Migration for unhashed legacy PINs
        val legacyPin = sharedPreferences.getString(KEY_PIN_LEGACY, null)
        if (legacyPin != null && constantTimeEquals(legacyPin, trimmedEntered)) {
            setPin(trimmedEntered)
            return PinVerifyResult.Success
        }

        if (!isPinSet()) {
            return PinVerifyResult.Invalid(failedAttempts = 0, attemptsUntilLockout = 5)
        }

        return recordFailedPinAttempt()
    }

    fun verifyPin(enteredPin: String): Boolean {
        return verifyPinResult(enteredPin) is PinVerifyResult.Success
    }

    private fun resetPinFailuresAndUnlock() {
        sharedPreferences.edit()
            .putInt(KEY_FAILED_PIN_ATTEMPTS, 0)
            .putLong(KEY_PIN_LOCKOUT_UNTIL_ELAPSED, 0L)
            .putBoolean(KEY_IS_SESSION_LOCKED, false)
            .putLong(KEY_LAST_BACKGROUND_ELAPSED, 0L)
            .commit()
    }

    private fun recordFailedPinAttempt(): PinVerifyResult {
        val attempts = sharedPreferences.getInt(KEY_FAILED_PIN_ATTEMPTS, 0) + 1
        val lockoutMs = when {
            attempts >= 10 -> MAX_LOCKOUT_MILLIS // 5 minutes
            attempts >= 8 -> 120_000L            // 2 minutes
            attempts >= 5 -> 30_000L             // 30 seconds
            else -> 0L
        }

        val editor = sharedPreferences.edit().putInt(KEY_FAILED_PIN_ATTEMPTS, attempts)
        if (lockoutMs > 0L) {
            editor.putLong(KEY_PIN_LOCKOUT_UNTIL_ELAPSED, SystemClock.elapsedRealtime() + lockoutMs)
            editor.commit()
            return PinVerifyResult.LockedOut(lockoutMs / 1000L)
        }
        editor.commit()
        val nextThreshold = 5
        return PinVerifyResult.Invalid(
            failedAttempts = attempts,
            attemptsUntilLockout = (nextThreshold - attempts).coerceAtLeast(1)
        )
    }

    private fun generateSalt(): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(16)
        random.nextBytes(salt)
        return salt
    }

    private fun hashPinWithSalt(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val chars = pin.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, HASH_KEY_LENGTH)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('0')
        }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
    }

    // ========================================================================
    // 2. RECOVERY DOB KEYS, STRICT VALIDATION & RATE LIMITING
    // ========================================================================

    fun setRecoveryDob(dob: String): Boolean {
        val normalized = normalizeDobToDmy(dob) ?: return false
        return sharedPreferences.edit()
            .putString(KEY_RECOVERY_DOB, normalized)
            .putInt(KEY_FAILED_DOB_ATTEMPTS, 0)
            .putLong(KEY_DOB_LOCKOUT_UNTIL_ELAPSED, 0L)
            .commit()
    }

    fun getRecoveryDob(): String? {
        return sharedPreferences.getString(KEY_RECOVERY_DOB, null)
    }

    fun getRemainingDobLockoutSeconds(): Long {
        val lockoutUntil = sharedPreferences.getLong(KEY_DOB_LOCKOUT_UNTIL_ELAPSED, 0L)
        if (lockoutUntil <= 0L) return 0L
        val now = SystemClock.elapsedRealtime()
        if (lockoutUntil - now > MAX_LOCKOUT_MILLIS) {
            sharedPreferences.edit().putLong(KEY_DOB_LOCKOUT_UNTIL_ELAPSED, now + 30_000L).commit()
            return 30L
        }
        val remainingMs = lockoutUntil - now
        return if (remainingMs > 0L) ((remainingMs + 999L) / 1000L) else 0L
    }

    fun verifyRecoveryDob(enteredDob: String, fallbackProfileDob: String? = null): Boolean {
        if (getRemainingDobLockoutSeconds() > 0L) return false

        val storedRaw = getRecoveryDob()?.takeIf { it.isNotBlank() } ?: fallbackProfileDob
        if (storedRaw.isNullOrBlank()) return false

        val normalizedStored = normalizeDobToDmy(storedRaw) ?: return false
        val normalizedEntered = normalizeDobToDmy(enteredDob)

        val matched = normalizedEntered != null && constantTimeEquals(normalizedStored, normalizedEntered)
        if (matched) {
            sharedPreferences.edit()
                .putInt(KEY_FAILED_DOB_ATTEMPTS, 0)
                .putLong(KEY_DOB_LOCKOUT_UNTIL_ELAPSED, 0L)
                .commit()
            return true
        }

        val attempts = sharedPreferences.getInt(KEY_FAILED_DOB_ATTEMPTS, 0) + 1
        val lockoutMs = when {
            attempts >= 8 -> MAX_LOCKOUT_MILLIS
            attempts >= 5 -> 60_000L
            else -> 0L
        }
        val editor = sharedPreferences.edit().putInt(KEY_FAILED_DOB_ATTEMPTS, attempts)
        if (lockoutMs > 0L) {
            editor.putLong(KEY_DOB_LOCKOUT_UNTIL_ELAPSED, SystemClock.elapsedRealtime() + lockoutMs)
        }
        editor.commit()
        return false
    }

    fun acknowledgeKeystoreReset() {
        wasKeystoreResetDetected = false
        sharedPreferences.edit().remove(KEY_KEYSTORE_RESET_PENDING).apply()
    }

    fun setAutoBackupKey(useDob: Boolean, customKey: String? = null): Boolean {
        val editor = sharedPreferences.edit()
        if (useDob) {
            editor.putString(KEY_AUTO_BACKUP_KEY_MODE, "DOB")
            editor.remove(KEY_AUTO_BACKUP_CUSTOM_KEY)
        } else {
            // Never persist a user's custom encryption passphrase in unencrypted fallback storage.
            if (isUsingFallbackStorage) return false
            val clean = customKey?.trim().orEmpty()
            if (clean.length < 6) return false
            editor.putString(KEY_AUTO_BACKUP_KEY_MODE, "CUSTOM")
            editor.putString(KEY_AUTO_BACKUP_CUSTOM_KEY, clean)
        }
        return editor.commit()
    }

    fun getAutoBackupKeyMode(): String {
        return sharedPreferences.getString(KEY_AUTO_BACKUP_KEY_MODE, "DOB") ?: "DOB"
    }

    fun hasCustomAutoBackupKey(): Boolean {
        if (isUsingFallbackStorage) return false
        return getAutoBackupKeyMode() == "CUSTOM" &&
            !sharedPreferences.getString(KEY_AUTO_BACKUP_CUSTOM_KEY, null).isNullOrBlank()
    }

    fun resolveAutoBackupPassphrase(profileDob: String): Pair<String, String>? {
        if (getAutoBackupKeyMode() == "CUSTOM") {
            val custom = sharedPreferences.getString(KEY_AUTO_BACKUP_CUSTOM_KEY, null)?.trim()
            if (!custom.isNullOrBlank()) return custom to "CUSTOM"
        }
        val effectiveDob = normalizeDobString(profileDob)
            ?: getRecoveryDob()?.let { normalizeDobString(it) }
        return effectiveDob?.let { it to "DOB" }
    }

    fun normalizeDobToDmy(rawDob: String): String? = normalizeDobString(rawDob)

    fun resetPinWithDob(enteredDob: String, newPin: String, fallbackProfileDob: String? = null): Boolean {
        val cleanPin = newPin.trim()
        if (cleanPin.length !in 4..6 || !cleanPin.all { it.isDigit() }) return false
        if (verifyRecoveryDob(enteredDob, fallbackProfileDob)) {
            return setPin(cleanPin)
        }
        return false
    }

    // ========================================================================
    // 3. BIOMETRIC AUTHENTICATION (Class 3 Strong Preferred / Fallback Safe)
    // ========================================================================

    fun isBiometricEnabled(): Boolean {
        return sharedPreferences.getBoolean(KEY_BIOMETRIC_ENABLED, false)
    }

    fun setBiometricEnabled(enabled: Boolean): Boolean {
        return sharedPreferences.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).commit()
    }

    fun canAuthenticateWithBiometrics(targetContext: Context = context): Boolean {
        val biometricManager = BiometricManager.from(targetContext)
        return biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS ||
            biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    fun showBiometricPrompt(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onError: () -> Unit
    ) {
        val biometricManager = BiometricManager.from(activity)
        val allowedAuthenticators = if (
            biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS
        ) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                resetPinFailuresAndUnlock()
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                    errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                    errorCode != BiometricPrompt.ERROR_CANCELED) {
                    onError()
                }
            }
        })

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock MyFin Vault")
            .setSubtitle("Authenticate using biometrics")
            .setNegativeButtonText("Use PIN")
            .setAllowedAuthenticators(allowedAuthenticators)
            .build()

        prompt.authenticate(promptInfo)
    }

    // ========================================================================
    // 4. MONOTONIC SESSION AUTO-LOCK TIMEOUT ENGINE (60s)
    // ========================================================================

    fun recordAppBackgrounded() {
        if (!isPinSet()) return
        if (sharedPreferences.getBoolean(KEY_IS_SESSION_LOCKED, false)) return
        val existingElapsed = sharedPreferences.getLong(KEY_LAST_BACKGROUND_ELAPSED, 0L)
        if (existingElapsed == 0L) {
            sharedPreferences.edit()
                .putLong(KEY_LAST_BACKGROUND_ELAPSED, SystemClock.elapsedRealtime())
                .commit()
        }
    }

    fun recordAppForegrounded() {
        if (!shouldLockOnResume()) {
            clearSessionLock()
        }
    }

    fun shouldLockOnResume(timeoutMillis: Long = DEFAULT_LOCK_TIMEOUT_MILLIS): Boolean {
        if (!isPinSet()) return false
        if (sharedPreferences.getBoolean(KEY_IS_SESSION_LOCKED, false)) return true

        val lastBackgroundElapsed = sharedPreferences.getLong(KEY_LAST_BACKGROUND_ELAPSED, 0L)
        if (lastBackgroundElapsed == 0L) return false

        val nowElapsed = SystemClock.elapsedRealtime()
        // If nowElapsed < lastBackgroundElapsed, device rebooted while backgrounded -> lock immediately
        val isLocked = nowElapsed < lastBackgroundElapsed || (nowElapsed - lastBackgroundElapsed) >= timeoutMillis
        if (isLocked) {
            sharedPreferences.edit()
                .putBoolean(KEY_IS_SESSION_LOCKED, true)
                .commit()
            return true
        }
        return false
    }

    fun clearSessionLock() {
        sharedPreferences.edit()
            .putBoolean(KEY_IS_SESSION_LOCKED, false)
            .putLong(KEY_LAST_BACKGROUND_ELAPSED, 0L)
            .commit()
    }

    fun isDiscreetModeEnabled(): Boolean {
        return sharedPreferences.getBoolean(KEY_DISCREET_MODE, false)
    }

    fun setDiscreetModeEnabled(enabled: Boolean) {
        sharedPreferences.edit()
            .putBoolean(KEY_DISCREET_MODE, enabled)
            .apply()
    }

    fun isPitchBlackThemeEnabled(): Boolean {
        return sharedPreferences.getBoolean(KEY_PITCH_BLACK_THEME, false)
    }

    fun setPitchBlackThemeEnabled(enabled: Boolean) {
        sharedPreferences.edit()
            .putBoolean(KEY_PITCH_BLACK_THEME, enabled)
            .apply()
    }

    fun getLightThemeId(): String {
        return sharedPreferences.getString(KEY_LIGHT_THEME_ID, DEFAULT_LIGHT_THEME_ID) ?: DEFAULT_LIGHT_THEME_ID
    }

    fun setLightThemeId(themeId: String) {
        sharedPreferences.edit()
            .putString(KEY_LIGHT_THEME_ID, themeId)
            .apply()
    }

    fun isRolloverBannerDismissed(year: Int, month: Int): Boolean {
        val dismissedYm = sharedPreferences.getString(KEY_DISMISSED_ROLLOVER_BANNER_YM, null)
        return dismissedYm == "$year-$month"
    }

    fun setRolloverBannerDismissed(year: Int, month: Int) {
        sharedPreferences.edit()
            .putString(KEY_DISMISSED_ROLLOVER_BANNER_YM, "$year-$month")
            .apply()
    }

    fun clearRolloverBannerDismissed(year: Int, month: Int) {
        val current = sharedPreferences.getString(KEY_DISMISSED_ROLLOVER_BANNER_YM, null)
        if (current == "$year-$month") {
            sharedPreferences.edit()
                .remove(KEY_DISMISSED_ROLLOVER_BANNER_YM)
                .apply()
        }
    }

    fun getSuppressedRolloverBillSignatures(year: Int, month: Int): Set<String> {
        val prefix = "$year-$month::"
        val stored = sharedPreferences.getStringSet(KEY_SUPPRESSED_ROLLOVER_BILLS, emptySet()).orEmpty()
        return stored.mapNotNull { entry ->
            if (entry.startsWith(prefix)) entry.removePrefix(prefix) else null
        }.toSet()
    }

    fun addSuppressedRolloverBillSignature(year: Int, month: Int, signature: String) {
        val calNow = Calendar.getInstance()
        val sysKey = calNow.get(Calendar.YEAR) * 12 + (calNow.get(Calendar.MONTH) + 1)
        val existing = sharedPreferences.getStringSet(KEY_SUPPRESSED_ROLLOVER_BILLS, emptySet()).orEmpty()
        val updated = existing.filterTo(mutableSetOf()) { entry ->
            val ym = entry.substringBefore("::", "")
            val parts = ym.split("-")
            val entryYear = parts.getOrNull(0)?.toIntOrNull()
            val entryMonth = parts.getOrNull(1)?.toIntOrNull()
            entryYear != null && entryMonth != null && (entryYear * 12 + entryMonth) >= sysKey
        }
        updated.add("$year-$month::$signature")
        sharedPreferences.edit()
            .putStringSet(KEY_SUPPRESSED_ROLLOVER_BILLS, updated)
            .apply()
    }

    fun removeSuppressedRolloverBillSignature(year: Int, month: Int, signature: String) {
        val existing = sharedPreferences.getStringSet(KEY_SUPPRESSED_ROLLOVER_BILLS, emptySet()).orEmpty()
        val targetEntry = "$year-$month::$signature"
        if (targetEntry in existing) {
            val updated = existing.toMutableSet().apply { remove(targetEntry) }
            sharedPreferences.edit()
                .putStringSet(KEY_SUPPRESSED_ROLLOVER_BILLS, updated)
                .apply()
        }
    }

    fun isBudgetAutoRolloverCompleted(year: Int, month: Int): Boolean {
        val rolled = sharedPreferences.getStringSet(KEY_BUDGET_AUTO_ROLLED_YMS, emptySet()).orEmpty()
        return "$year-$month" in rolled
    }

    fun markBudgetAutoRolloverCompleted(year: Int, month: Int) {
        val existing = sharedPreferences.getStringSet(KEY_BUDGET_AUTO_ROLLED_YMS, emptySet()).orEmpty()
        val key = "$year-$month"
        if (key !in existing) {
            val updated = existing.toMutableSet().apply { add(key) }
            sharedPreferences.edit()
                .putStringSet(KEY_BUDGET_AUTO_ROLLED_YMS, updated)
                .apply()
        }
    }

    fun isHandoverBannerDismissed(year: Int, month: Int): Boolean {
        return sharedPreferences.getString(KEY_DISMISSED_HANDOVER_BANNER_YM, null) == "$year-$month"
    }

    fun setHandoverBannerDismissed(year: Int, month: Int) {
        sharedPreferences.edit()
            .putString(KEY_DISMISSED_HANDOVER_BANNER_YM, "$year-$month")
            .apply()
    }

    fun isPrevUnpaidBannerDismissed(year: Int, month: Int): Boolean {
        return sharedPreferences.getString(KEY_DISMISSED_PREV_UNPAID_YM, null) == "$year-$month"
    }

    fun setPrevUnpaidBannerDismissed(year: Int, month: Int) {
        sharedPreferences.edit()
            .putString(KEY_DISMISSED_PREV_UNPAID_YM, "$year-$month")
            .apply()
    }

    fun clearSecurity(): Boolean {
        return sharedPreferences.edit().clear().commit()
    }

    fun clearAll(): Boolean {
        return clearSecurity()
    }

    companion object {
        private const val PREFS_FILE_NAME = "myfin_secure_prefs"
        private const val FALLBACK_PREFS_NAME = "myfin_fallback_prefs"

        private const val KEY_PIN_HASH = "secure_vault_pin_hash_v2"
        private const val KEY_PIN_SALT = "secure_vault_pin_salt_v2"
        private const val KEY_PIN_LENGTH = "secure_vault_pin_length_v3"
        private const val KEY_PIN_ITERATIONS = "secure_vault_pin_iterations_v3"
        private const val KEY_PIN_LEGACY = "secure_vault_pin"
        private const val KEY_RECOVERY_DOB = "recovery_dob"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_auth_enabled"
        private const val KEY_LAST_BACKGROUND_ELAPSED = "last_background_elapsed_v2"
        private const val KEY_IS_SESSION_LOCKED = "is_session_locked"
        private const val KEY_FAILED_PIN_ATTEMPTS = "failed_pin_attempts"
        private const val KEY_PIN_LOCKOUT_UNTIL_ELAPSED = "pin_lockout_until_elapsed"
        private const val KEY_FAILED_DOB_ATTEMPTS = "failed_dob_attempts"
        private const val KEY_DOB_LOCKOUT_UNTIL_ELAPSED = "dob_lockout_until_elapsed"
        private const val KEY_DISCREET_MODE = "ui_discreet_mode"
        private const val KEY_PITCH_BLACK_THEME = "ui_pitch_black_theme"
        private const val KEY_LIGHT_THEME_ID = "ui_light_theme_id"
        private const val KEY_DISMISSED_ROLLOVER_BANNER_YM = "ui_dismissed_rollover_banner_ym"
        private const val KEY_SUPPRESSED_ROLLOVER_BILLS = "ui_suppressed_rollover_bills_v1"
        private const val KEY_BUDGET_AUTO_ROLLED_YMS = "ui_budget_auto_rolled_yms_v1"
        private const val KEY_DISMISSED_HANDOVER_BANNER_YM = "ui_dismissed_handover_banner_ym"
        private const val KEY_DISMISSED_PREV_UNPAID_YM = "ui_dismissed_prev_unpaid_ym"
        private const val KEY_AUTO_BACKUP_KEY_MODE = "auto_backup_key_mode_v1"
        private const val KEY_AUTO_BACKUP_CUSTOM_KEY = "auto_backup_custom_key_v1"
        private const val KEY_KEYSTORE_RESET_PENDING = "keystore_reset_pending_v1"
        private const val DEFAULT_LIGHT_THEME_ID = "royal_violet"

        fun normalizeDobString(rawDob: String): String? {
            val trimmed = rawDob.trim()
            if (trimmed.isBlank()) return null

            val dateFormats = listOf(
                "dd-MM-yyyy", "dd/MM/yyyy", "dd.MM.yyyy",
                "d/M/yyyy", "d-M-yyyy", "d.M.yyyy",
                "yyyy-MM-dd", "yyyy/MM/dd", "yyyyMMdd", "ddMMyyyy"
            )

            val now = Calendar.getInstance()
            val currentYear = now.get(Calendar.YEAR)

            for (pattern in dateFormats) {
                try {
                    val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                    val parsePos = ParsePosition(0)
                    val parsedDate = sdf.parse(trimmed, parsePos) ?: continue
                    if (parsePos.index != trimmed.length || parsePos.errorIndex != -1) continue
                    val cal = sdf.calendar.apply { time = parsedDate }
                    val year = cal.get(Calendar.YEAR)
                    if (year in 1900..currentYear && !cal.after(now)) {
                        val outSdf = SimpleDateFormat("ddMMyyyy", Locale.US)
                        return outSdf.format(parsedDate)
                    }
                } catch (_: Exception) {}
            }

            val digits = trimmed.replace("[^0-9]".toRegex(), "")
            if (digits.length != 8) return null

            val dmyDay = digits.substring(0, 2).toIntOrNull() ?: 0
            val dmyMonth = digits.substring(2, 4).toIntOrNull() ?: 0
            val dmyYear = digits.substring(4, 8).toIntOrNull() ?: 0
            if (isValidCalendarDate(dmyDay, dmyMonth, dmyYear)) {
                return String.format(Locale.US, "%02d%02d%04d", dmyDay, dmyMonth, dmyYear)
            }

            val ymdYear = digits.substring(0, 4).toIntOrNull() ?: 0
            val ymdMonth = digits.substring(4, 6).toIntOrNull() ?: 0
            val ymdDay = digits.substring(6, 8).toIntOrNull() ?: 0
            if (isValidCalendarDate(ymdDay, ymdMonth, ymdYear)) {
                return String.format(Locale.US, "%02d%02d%04d", ymdDay, ymdMonth, ymdYear)
            }

            return null
        }

        fun formatDobDmyWithSlashes(rawDob: String): String? {
            val dmy = normalizeDobString(rawDob) ?: return null
            return "${dmy.substring(0, 2)}/${dmy.substring(2, 4)}/${dmy.substring(4, 8)}"
        }

        fun isValidCalendarDate(day: Int, month: Int, year: Int): Boolean {
            val now = Calendar.getInstance()
            val currentYear = now.get(Calendar.YEAR)
            if (year !in 1900..currentYear || month !in 1..12) return false
            val cal = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month - 1)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            if (day !in 1..maxDay) return false
            cal.set(Calendar.DAY_OF_MONTH, day)
            return !cal.after(now)
        }

        private const val LEGACY_HASH_ITERATIONS = 10_000
        private const val CURRENT_HASH_ITERATIONS = 120_000
        private const val HASH_KEY_LENGTH = 256
        private const val MAX_LOCKOUT_MILLIS = 300_000L
        const val DEFAULT_LOCK_TIMEOUT_MILLIS = 60_000L
    }
}
