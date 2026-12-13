package com.example.myfin.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultBackupManagerTest {

    @Test
    fun `parseBackupSnapshot handles JSON null strings without turning into literal null`() {
        val root = JSONObject().apply {
            put(
                "userProfile",
                JSONObject().apply {
                    put("displayName", JSONObject.NULL)
                    put("email", JSONObject.NULL)
                    put("dateOfBirth", JSONObject.NULL)
                    put("currencySymbol", JSONObject.NULL)
                    put("vaultMode", JSONObject.NULL)
                    put("payCycleType", JSONObject.NULL)
                }
            )
        }
        val baseProfile = UserProfile(
            id = 1,
            displayName = "Alex",
            email = "alex@example.com",
            dateOfBirth = "15/08/1995",
            currencySymbol = "₹",
            vaultMode = "3-VAULT",
            payCycleType = "MONTHLY"
        )

        val parsed = VaultBackupManager.parseBackupSnapshot(root, baseProfile)
        val profile = parsed.userProfile!!

        assertEquals("Alex", profile.displayName)
        assertEquals("alex@example.com", profile.email)
        assertEquals("15/08/1995", profile.dateOfBirth)
        assertEquals("₹", profile.currencySymbol)
        assertEquals("3-VAULT", profile.vaultMode)
        assertEquals("MONTHLY", profile.payCycleType)
    }

    @Test
    fun `parseBackupSnapshot skips unknown TransactionType rows safely and preserves receiptUri`() {
        val root = JSONObject().apply {
            put(
                "categories",
                JSONArray().apply {
                    put(JSONObject().put("name", "Valid Food").put("type", "EXPENSE"))
                    put(JSONObject().put("name", "Future Type").put("type", "CRYPTO_SWAP"))
                }
            )
            put(
                "transactions",
                JSONArray().apply {
                    put(
                        JSONObject()
                            .put("title", "Unknown Row")
                            .put("amount", 100.0)
                            .put("category", "General")
                            .put("accountName", "PRIMARY BANK")
                            .put("type", "UNKNOWN_FLOW")
                            .put("date", 1_700_000_000_000L)
                            .put("month", 4)
                            .put("year", 2026)
                    )
                    put(
                        JSONObject()
                            .put("title", "Flight Ticket")
                            .put("amount", 8_500.0)
                            .put("category", "Work & Professional")
                            .put("subcategory", "Travel")
                            .put("accountName", "PRIMARY BANK")
                            .put("type", "CORPORATE")
                            .put("date", 1_700_000_100_000L)
                            .put("month", 4)
                            .put("year", 2026)
                            .put("receiptUri", "content://media/external/images/42")
                    )
                }
            )
        }

        val parsed = VaultBackupManager.parseBackupSnapshot(root, UserProfile())

        assertEquals(1, parsed.categories?.size)
        assertEquals("Valid Food", parsed.categories?.single()?.name)
        assertEquals(1, parsed.transactions.size)
        assertEquals("Flight Ticket", parsed.transactions.single().title)
        assertEquals("content://media/external/images/42", parsed.transactions.single().receiptUri)
    }

    @Test
    fun `inspectBackupEnvelope recognizes corporateClaims as valid backup domain key`() {
        val json = JSONObject().apply {
            put("corporateClaims", JSONArray())
        }.toString()

        val info = VaultBackupManager.inspectBackupEnvelope(json)
        assertTrue(info.isValidBackup)
        assertFalse(info.isEncrypted)
        assertNull(info.keyMode)
    }
}
