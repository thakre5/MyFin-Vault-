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
}
