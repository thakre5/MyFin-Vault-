package com.example.myfin.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultBackupCryptoTest {

    @Test
    fun `encrypt and decrypt roundtrip preserves payload`() {
        val sampleJson = JSONObject().apply {
            put("userProfile", JSONObject().apply {
                put("displayName", "Test Vault")
                put("currencySymbol", "₹")
                put("vaultMode", "3-VAULT")
            })
            put("transactions", JSONArray())
        }.toString()

        val encrypted = VaultBackupManager.encryptBackupJson(sampleJson, "VaultSecret#2026")
        assertTrue(VaultBackupManager.isEncryptedBackupText(encrypted))
        assertFalse(encrypted.contains("Test Vault"))

        val needsPass = VaultBackupManager.inspectAndDecryptBackup(encrypted, null)
        assertTrue(needsPass is BackupDecodeResult.NeedsPassphrase)

        val wrongPass = VaultBackupManager.inspectAndDecryptBackup(encrypted, "wrong-password")
        assertTrue(wrongPass is BackupDecodeResult.WrongPassphrase)

        val decoded = VaultBackupManager.inspectAndDecryptBackup(encrypted, "VaultSecret#2026")
        assertTrue(decoded is BackupDecodeResult.Success)
        val success = decoded as BackupDecodeResult.Success
        assertTrue(success.wasEncrypted)
        assertEquals("Test Vault", success.root.getJSONObject("userProfile").getString("displayName"))
    }

    @Test
    fun `legacy plaintext backup decodes cleanly and sets non-negative taxonomy grace`() {
        val legacyJson = JSONObject().apply {
            put("userProfile", JSONObject().apply {
                put("displayName", "Legacy User")
            })
        }.toString()

        assertFalse(VaultBackupManager.isEncryptedBackupText(legacyJson))
        val decoded = VaultBackupManager.inspectAndDecryptBackup(legacyJson, null) as BackupDecodeResult.Success
        assertFalse(decoded.wasEncrypted)

        val parsed = VaultBackupManager.parseBackupSnapshot(decoded.root, UserProfile(id = 1))
        assertEquals("Legacy User", parsed.userProfile?.displayName)
        assertTrue((parsed.userProfile?.taxonomyGraceMonth ?: -1) in 1..12)
        assertTrue((parsed.userProfile?.taxonomyGraceYear ?: -1) >= 2024)
    }

    @Test
    fun `parseBackupSnapshot preserves local autoBackupTreeUri over stale external backup uri`() {
        val backupJson = JSONObject().apply {
            put("userProfile", JSONObject().apply {
                put("displayName", "Restored User")
                put("autoBackupEnabled", false)
                put("autoBackupTreeUri", "content://stale.device/tree/old")
            })
        }

        val currentProfile = UserProfile(
            id = 1,
            autoBackupEnabled = true,
            autoBackupTreeUri = "content://local.device/tree/current"
        )
        val parsed = VaultBackupManager.parseBackupSnapshot(backupJson, currentProfile)
        assertTrue(parsed.userProfile?.autoBackupEnabled == true)
        assertEquals("content://local.device/tree/current", parsed.userProfile?.autoBackupTreeUri)
    }

    @Test
    fun `dob-encrypted backup accepts normalized date variants and tampered ciphertext fails safely`() {
        val sampleJson = JSONObject().apply {
            put("userProfile", JSONObject().apply { put("displayName", "Cipher Check") })
        }.toString()
        val encrypted = VaultBackupManager.encryptBackupJson(sampleJson, "15/08/1995", BackupKeyMode.DOB)

        val decodedVariant = VaultBackupManager.inspectAndDecryptBackup(encrypted, "1995-08-15")
        assertTrue(decodedVariant is BackupDecodeResult.Success)

        val envelope = JSONObject(encrypted)
        val originalCipher = envelope.getString("ciphertext")
        val flippedChar = if (originalCipher[4] == 'A') 'B' else 'A'
        val tamperedCipher = originalCipher.substring(0, 4) + flippedChar + originalCipher.substring(5)
        envelope.put("ciphertext", tamperedCipher)

        val decodedTampered = VaultBackupManager.inspectAndDecryptBackup(envelope.toString(), "15/08/1995")
        assertTrue(decodedTampered is BackupDecodeResult.WrongPassphrase)
    }
}
