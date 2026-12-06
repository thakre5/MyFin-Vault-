package com.example.myfin.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.security.SecureRandom
import java.util.Base64
import java.util.Calendar
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class BackupKeyMode { CUSTOM, DOB }

data class BackupEnvelopeInfo(
    val isValidBackup: Boolean,
    val isEncrypted: Boolean,
    val keyMode: BackupKeyMode? = null
)

sealed class BackupDecodeResult {
    data class Success(val root: JSONObject, val wasEncrypted: Boolean) : BackupDecodeResult()
    data object NeedsPassphrase : BackupDecodeResult()
    data object WrongPassphrase : BackupDecodeResult()
    data class InvalidFormat(val reason: String) : BackupDecodeResult()
}

data class ParsedVaultSnapshot(
    val userProfile: UserProfile?,
    val categories: List<CategoryEntity>?,
    val subcategories: List<SubcategoryEntity>?,
    val accounts: List<AccountEntity>?,
    val fixedBills: List<FixedBillEntity>,
    val budgetPlans: List<BudgetPlanEntity>,
    val transactions: List<TransactionEntity>,
    val notes: List<NoteEntity>,
    val investments: List<InvestmentEntity>,
    val goals: List<GoalEntity>,
    val debts: List<DebtEntity> = emptyList(),
    val corporateClaims: List<CorporateClaimEntity> = emptyList()
)

object VaultBackupManager {

    const val ENCRYPTED_FORMAT_V1 = "MYFIN_VAULT_ENC_V1"
    private const val KDF_NAME = "PBKDF2WithHmacSHA256"
    private const val KDF_ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    suspend fun buildFullBackupJson(dao: BudgetDao, currentProfile: UserProfile): JSONObject {
        val root = JSONObject()
        val allTxs = dao.getAllTransactions()
        val allCats = dao.getAllCategoriesDirect()
        val allSubcats = dao.getAllSubcategoriesDirect()
        val allAccounts = dao.getAllAccountsDirect()
        val allFixedBills = dao.getAllFixedBills()
        val allBudgetPlans = dao.getAllBudgetPlans()
        val allNotes = dao.getAllNotesDirect()
        val allInvestments = dao.getAllInvestmentsDirect()
        val allGoals = dao.getAllGoalsDirect()
        val allDebts = dao.getAllDebtsDirect()
        val allCorporateClaims = dao.getAllCorporateClaimsDirect()

        val profileObj = JSONObject().apply {
            put("displayName", currentProfile.displayName)
            put("email", currentProfile.email)
            put("dateOfBirth", currentProfile.dateOfBirth)
            put("baseMonthlyIncome", currentProfile.baseMonthlyIncome)
            put("currencySymbol", currentProfile.currencySymbol)
            put("profileImageUri", currentProfile.profileImageUri ?: JSONObject.NULL)
            put("coverImageUri", currentProfile.coverImageUri ?: JSONObject.NULL)
            put("fortressSweepThreshold", currentProfile.fortressSweepThreshold)
            put("fortressEmergencyMonths", currentProfile.fortressEmergencyMonths)
            put("fortressManualTarget", currentProfile.fortressManualTarget)
            put("taxonomyGraceMonth", currentProfile.taxonomyGraceMonth)
            put("taxonomyGraceYear", currentProfile.taxonomyGraceYear)
            put("isTaxonomyBannerDismissed", currentProfile.isTaxonomyBannerDismissed)
            put("isOnboardingCompleted", currentProfile.isOnboardingCompleted)
            put("isBiometricEnabled", currentProfile.isBiometricEnabled)
            put("isScreenCaptureAllowed", currentProfile.isScreenCaptureAllowed)
            put("isAutoPayReminderEnabled", currentProfile.isAutoPayReminderEnabled)
            put("isOverrunWarningEnabled", currentProfile.isOverrunWarningEnabled)
            put("reminderEnabled", currentProfile.reminderEnabled)
            put("reminderHour", currentProfile.reminderHour)
            put("reminderMinute", currentProfile.reminderMinute)
            put("vaultMode", currentProfile.vaultMode)
            put("initialReimbursementClaim", currentProfile.initialReimbursementClaim)
            put("initialCompanyAdvance", currentProfile.initialCompanyAdvance)
            put("initialFriendLoansReceivable", currentProfile.initialFriendLoansReceivable)
            put("autoBackupEnabled", currentProfile.autoBackupEnabled)
            put("autoBackupTreeUri", currentProfile.autoBackupTreeUri ?: JSONObject.NULL)
            put("lastAutoBackupAt", currentProfile.lastAutoBackupAt)
            put("payCycleType", currentProfile.payCycleType)
            put("variableIncomeBaseline", currentProfile.variableIncomeBaseline)
        }
        root.put("userProfile", profileObj)

        root.put("transactions", JSONArray().apply {
            allTxs.forEach { tx ->
                put(JSONObject().apply {
                    put("id", tx.id)
                    put("title", tx.title)
                    put("amount", tx.amount)
                    put("category", tx.category)
                    put("subcategory", tx.subcategory)
                    put("accountName", tx.accountName)
                    put("toAccountName", tx.toAccountName ?: "")
                    put("type", tx.type.name)
                    put("date", tx.date)
                    put("month", tx.month)
                    put("year", tx.year)
                    put("linkedFixedBillId", tx.linkedFixedBillId ?: JSONObject.NULL)
                    put("transferSubtype", tx.transferSubtype.name)
                    put("isSettled", tx.isSettled)
                    put("claimId", tx.claimId ?: JSONObject.NULL)
                })
            }
        })

        root.put("categories", JSONArray().apply {
            allCats.forEach { c ->
                put(JSONObject().apply {
                    put("name", c.name)
                    put("type", c.type.name)
                    put("isLegacy", c.isLegacy)
                    put("isNew", c.isNew)
                })
            }
        })

        root.put("subcategories", JSONArray().apply {
            allSubcats.forEach { s ->
                put(JSONObject().apply {
                    put("parentCategory", s.parentCategory)
                    put("name", s.name)
                    put("type", s.type.name)
                    put("isLegacy", s.isLegacy)
                    put("isNew", s.isNew)
                })
            }
        })

        root.put("accounts", JSONArray().apply {
            allAccounts.forEach { a ->
                put(JSONObject().apply {
                    put("accountName", a.accountName)
                    put("startingBalance", a.startingBalance)
                    put("accountType", a.accountType)
                    put("minBalance", a.minBalance)
                    put("isArchived", a.isArchived)
                    put("sortOrder", a.sortOrder)
                })
            }
        })

        root.put("fixedBills", JSONArray().apply {
            allFixedBills.forEach { b ->
                put(JSONObject().apply {
                    put("id", b.id)
                    put("title", b.title)
                    put("amount", b.amount)
                    put("category", b.category)
                    put("subcategory", b.subcategory)
                    put("accountName", b.accountName)
                    put("toAccountName", b.toAccountName ?: "")
                    put("type", b.type.name)
                    put("isPaid", b.isPaid)
                    put("dueDay", b.dueDay ?: JSONObject.NULL)
                    put("month", b.month)
                    put("year", b.year)
                })
            }
        })

        root.put("budgetPlans", JSONArray().apply {
            allBudgetPlans.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id)
                    put("category", p.category)
                    put("plannedAmount", p.plannedAmount)
                    put("type", p.type.name)
                    put("month", p.month)
                    put("year", p.year)
                })
            }
        })

        root.put("notes", JSONArray().apply {
            allNotes.forEach { n ->
                put(JSONObject().apply {
                    put("id", n.id)
                    put("title", n.title)
                    put("content", n.content)
                    put("tag", n.tag)
                    put("isPinned", n.isPinned)
                    put("isChecklist", n.isChecklist)
                    put("checklistJson", n.checklistJson)
                    put("updatedAt", n.updatedAt)
                })
            }
        })

        root.put("investments", JSONArray().apply {
            allInvestments.forEach { inv ->
                put(JSONObject().apply {
                    put("id", inv.id)
                    put("name", inv.name)
                    put("assetClass", inv.assetClass)
                    put("openingInvestedAmount", inv.openingInvestedAmount)
                    put("currentValuation", inv.currentValuation)
                    put("linkedSubcategory", inv.linkedSubcategory ?: JSONObject.NULL)
                    put("institution", inv.institution)
                    put("notes", inv.notes)
                    put("isArchived", inv.isArchived)
                    put("updatedAt", inv.updatedAt)
                })
            }
        })

        root.put("goals", JSONArray().apply {
            allGoals.forEach { g ->
                put(JSONObject().apply {
                    put("id", g.id)
                    put("title", g.title)
                    put("targetAmount", g.targetAmount)
                    put("initialSavedAmount", g.initialSavedAmount)
                    put("targetDateMillis", g.targetDateMillis)
                    put("linkedAccountName", g.linkedAccountName ?: JSONObject.NULL)
                    put("linkedInvestmentId", g.linkedInvestmentId ?: JSONObject.NULL)
                    put("iconName", g.iconName)
                    put("isCompleted", g.isCompleted)
                    put("createdAt", g.createdAt)
                })
            }
        })

        root.put("debts", JSONArray().apply {
            allDebts.forEach { d ->
                put(JSONObject().apply {
                    put("id", d.id)
                    put("name", d.name)
                    put("lenderOrCard", d.lenderOrCard)
                    put("debtType", d.debtType)
                    put("totalPrincipal", d.totalPrincipal)
                    put("manualPaidOffset", d.manualPaidOffset)
                    put("monthlyEmi", d.monthlyEmi)
                    put("linkedSubcategory", d.linkedSubcategory ?: JSONObject.NULL)
                    put("notes", d.notes)
                    put("isArchived", d.isArchived)
                    put("updatedAt", d.updatedAt)
                })
            }
        })

        root.put("corporateClaims", JSONArray().apply {
            allCorporateClaims.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("title", c.title)
                    put("tripCode", c.tripCode)
                    put("status", c.status)
                    put("submittedAt", c.submittedAt ?: JSONObject.NULL)
                    put("reimbursedAt", c.reimbursedAt ?: JSONObject.NULL)
                    put("notes", c.notes)
                    put("createdAt", c.createdAt)
                })
            }
        })

        return root
    }

    fun encryptBackupJson(
        plainJson: String,
        passphrase: String,
        keyMode: BackupKeyMode = BackupKeyMode.CUSTOM
    ): String {
        val cleanPass = if (keyMode == BackupKeyMode.DOB) {
            SecurityManager.normalizeDobString(passphrase)
                ?: throw IllegalArgumentException("A valid Recovery Date of Birth (DD/MM/YYYY) is required.")
        } else {
            passphrase.trim()
        }
        require(cleanPass.isNotEmpty()) { "Restore key must not be empty" }

        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val keyBytes = deriveAesKey(cleanPass, salt, KDF_ITERATIONS)

        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            val encrypted = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

            JSONObject().apply {
                put("format", ENCRYPTED_FORMAT_V1)
                put("keyType", keyMode.name)
                put("kdf", KDF_NAME)
                put("iterations", KDF_ITERATIONS)
                put("salt", Base64.getEncoder().encodeToString(salt))
                put("iv", Base64.getEncoder().encodeToString(iv))
                put("ciphertext", Base64.getEncoder().encodeToString(encrypted))
            }.toString(2)
        } finally {
            keyBytes.fill(0)
        }
    }

    private val EXPECTED_DOMAIN_KEYS = listOf(
        "userProfile",
        "accounts",
        "transactions",
        "fixedBills",
        "budgetPlans",
        "categories",
        "subcategories",
        "notes",
        "investments",
        "goals",
        "debts"
    )

    private fun hasMyFinDomainKeys(obj: JSONObject): Boolean =
        EXPECTED_DOMAIN_KEYS.any { obj.has(it) }

    fun inspectBackupEnvelope(rawText: String): BackupEnvelopeInfo {
        return try {
            val outer = JSONObject(rawText)
            val isEnc = outer.optString("format") == ENCRYPTED_FORMAT_V1
            if (!isEnc && !hasMyFinDomainKeys(outer)) {
                return BackupEnvelopeInfo(isValidBackup = false, isEncrypted = false, keyMode = null)
            }
            val keyMode = if (isEnc) {
                if (outer.optString("keyType").equals("DOB", ignoreCase = true)) {
                    BackupKeyMode.DOB
                } else {
                    BackupKeyMode.CUSTOM
                }
            } else null
            BackupEnvelopeInfo(isValidBackup = true, isEncrypted = isEnc, keyMode = keyMode)
        } catch (_: Exception) {
            BackupEnvelopeInfo(isValidBackup = false, isEncrypted = false, keyMode = null)
        }
    }

    fun readRawTextFromUri(context: Context, uri: Uri): String? {
        return context.contentResolver.openInputStream(uri)?.use { inputStream ->
            BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { reader ->
                val sb = StringBuilder()
                var line = reader.readLine()
                while (line != null) {
                    sb.append(line).append('\n')
                    line = reader.readLine()
                }
                sb.toString()
            }
        }
    }

    fun isEncryptedBackupText(rawText: String): Boolean {
        return try {
            val obj = JSONObject(rawText)
            obj.optString("format") == ENCRYPTED_FORMAT_V1
        } catch (_: Exception) {
            false
        }
    }

    fun inspectAndDecryptBackup(rawText: String, passphrase: String?): BackupDecodeResult {
        val outer = try {
            JSONObject(rawText)
        } catch (_: Exception) {
            return BackupDecodeResult.InvalidFormat("Selected file is not a valid MyFin backup.")
        }

        if (outer.optString("format") != ENCRYPTED_FORMAT_V1) {
            if (!hasMyFinDomainKeys(outer)) {
                return BackupDecodeResult.InvalidFormat("Selected JSON does not contain MyFin backup data.")
            }
            // Legacy plaintext JSON backup
            return BackupDecodeResult.Success(outer, wasEncrypted = false)
        }

        val keyMode = if (outer.optString("keyType").equals("DOB", ignoreCase = true)) {
            BackupKeyMode.DOB
        } else {
            BackupKeyMode.CUSTOM
        }

        val cleanPass = passphrase?.trim().orEmpty()
        if (cleanPass.isEmpty()) {
            return BackupDecodeResult.NeedsPassphrase
        }

        val iterations = outer.optInt("iterations", KDF_ITERATIONS).coerceIn(10_000, 1_000_000)
        val salt = try {
            Base64.getDecoder().decode(outer.getString("salt"))
        } catch (_: Exception) {
            return BackupDecodeResult.InvalidFormat("Corrupted backup salt metadata.")
        }
        if (salt.isEmpty()) {
            return BackupDecodeResult.InvalidFormat("Corrupted backup salt metadata.")
        }
        val iv = try {
            Base64.getDecoder().decode(outer.getString("iv"))
        } catch (_: Exception) {
            return BackupDecodeResult.InvalidFormat("Corrupted backup IV metadata.")
        }
        if (iv.size != IV_BYTES) {
            return BackupDecodeResult.InvalidFormat("Corrupted backup IV metadata.")
        }
        val ciphertext = try {
            Base64.getDecoder().decode(outer.getString("ciphertext"))
        } catch (_: Exception) {
            return BackupDecodeResult.InvalidFormat("Corrupted backup payload.")
        }
        if (ciphertext.isEmpty()) {
            return BackupDecodeResult.InvalidFormat("Corrupted backup payload.")
        }

        val candidates = if (keyMode == BackupKeyMode.DOB) {
            listOfNotNull(
                SecurityManager.normalizeDobString(cleanPass),
                cleanPass
            ).distinct()
        } else {
            listOfNotNull(
                cleanPass,
                SecurityManager.normalizeDobString(cleanPass)
            ).distinct()
        }

        var hadBadTag = false
        for (candidate in candidates) {
            var keyBytes: ByteArray? = null
            try {
                keyBytes = deriveAesKey(candidate, salt, iterations)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
                val plainBytes = cipher.doFinal(ciphertext)
                val plainRoot = JSONObject(String(plainBytes, Charsets.UTF_8))
                return BackupDecodeResult.Success(plainRoot, wasEncrypted = true)
            } catch (_: AEADBadTagException) {
                hadBadTag = true
            } catch (_: Exception) {
                return BackupDecodeResult.InvalidFormat("Failed to decrypt backup snapshot.")
            } finally {
                keyBytes?.fill(0)
            }
        }
        return if (hadBadTag) BackupDecodeResult.WrongPassphrase
        else BackupDecodeResult.InvalidFormat("Failed to decrypt backup snapshot.")
    }

    fun parseBackupSnapshot(root: JSONObject, baseProfile: UserProfile): ParsedVaultSnapshot {
        val categories: List<CategoryEntity>? = if (root.has("categories")) {
            val catArray = root.getJSONArray("categories")
            buildList<CategoryEntity>(catArray.length()) {
                for (i in 0 until catArray.length()) {
                    val c = catArray.getJSONObject(i)
                    add(
                        CategoryEntity(
                            name = c.getString("name"),
                            type = TransactionType.valueOf(c.getString("type")),
                            isLegacy = c.optBoolean("isLegacy", false),
                            isNew = c.optBoolean("isNew", false)
                        )
                    )
                }
            }
        } else null

        val subcategories: List<SubcategoryEntity>? = if (root.has("subcategories")) {
            val subArray = root.getJSONArray("subcategories")
            buildList<SubcategoryEntity>(subArray.length()) {
                for (i in 0 until subArray.length()) {
                    val s = subArray.getJSONObject(i)
                    add(
                        SubcategoryEntity(
                            parentCategory = s.getString("parentCategory"),
                            name = s.getString("name"),
                            type = TransactionType.valueOf(s.getString("type")),
                            isLegacy = s.optBoolean("isLegacy", false),
                            isNew = s.optBoolean("isNew", false)
                        )
                    )
                }
            }
        } else null

        val accounts: List<AccountEntity>? = if (root.has("accounts")) {
            val accArray = root.getJSONArray("accounts")
            buildList<AccountEntity>(accArray.length()) {
                for (i in 0 until accArray.length()) {
                    val a = accArray.getJSONObject(i)
                    val accType = if (a.has("accountType")) a.getString("accountType") else a.optString("type", "Operating")
                    add(
                        AccountEntity(
                            accountName = a.getString("accountName"),
                            startingBalance = a.getDouble("startingBalance"),
                            accountType = accType,
                            minBalance = a.optDouble("minBalance", 0.0),
                            isArchived = a.optBoolean("isArchived", false),
                            sortOrder = a.optInt("sortOrder", i)
                        )
                    )
                }
            }
        } else null

        val fixedBills: List<FixedBillEntity> = if (root.has("fixedBills")) {
            val billsArray = root.getJSONArray("fixedBills")
            buildList<FixedBillEntity>(billsArray.length()) {
                for (i in 0 until billsArray.length()) {
                    val b = billsArray.getJSONObject(i)
                    add(
                        FixedBillEntity(
                            id = b.optLong("id", 0L),
                            title = b.getString("title"),
                            amount = b.getDouble("amount"),
                            category = b.getString("category"),
                            subcategory = b.optString("subcategory", "General"),
                            accountName = b.getString("accountName"),
                            toAccountName = if (b.isNull("toAccountName") || b.optString("toAccountName").isBlank()) null else b.getString("toAccountName"),
                            type = TransactionType.valueOf(b.getString("type")),
                            isPaid = b.optBoolean("isPaid", false),
                            dueDay = if (b.isNull("dueDay")) null else b.optInt("dueDay"),
                            month = b.getInt("month"),
                            year = b.getInt("year")
                        )
                    )
                }
            }
        } else emptyList()

        val budgetPlans: List<BudgetPlanEntity> = if (root.has("budgetPlans")) {
            val plansArray = root.getJSONArray("budgetPlans")
            buildList<BudgetPlanEntity>(plansArray.length()) {
                for (i in 0 until plansArray.length()) {
                    val p = plansArray.getJSONObject(i)
                    add(
                        BudgetPlanEntity(
                            id = p.optLong("id", 0L),
                            category = p.getString("category"),
                            plannedAmount = p.getDouble("plannedAmount"),
                            type = TransactionType.valueOf(p.getString("type")),
                            month = p.getInt("month"),
                            year = p.getInt("year")
                        )
                    )
                }
            }
        } else emptyList()

        val transactions: List<TransactionEntity> = if (root.has("transactions")) {
            val txArray = root.getJSONArray("transactions")
            buildList<TransactionEntity>(txArray.length()) {
                for (i in 0 until txArray.length()) {
                    val obj = txArray.getJSONObject(i)
                    val subTypeStr = obj.optString("transferSubtype", "NONE")
                    val subType = try {
                        TransferSubtype.valueOf(subTypeStr)
                    } catch (_: Exception) {
                        TransferSubtype.NONE
                    }
                    add(
                        TransactionEntity(
                            id = obj.optLong("id", 0L),
                            title = obj.getString("title"),
                            amount = obj.getDouble("amount"),
                            category = obj.getString("category"),
                            subcategory = obj.optString("subcategory", "General"),
                            accountName = obj.getString("accountName"),
                            toAccountName = if (obj.isNull("toAccountName") || obj.optString("toAccountName").isBlank()) null else obj.getString("toAccountName"),
                            type = TransactionType.valueOf(obj.getString("type")),
                            date = obj.getLong("date"),
                            month = obj.getInt("month"),
                            year = obj.getInt("year"),
                            linkedFixedBillId = if (obj.isNull("linkedFixedBillId")) null else obj.optLong("linkedFixedBillId"),
                            transferSubtype = subType,
                            isSettled = obj.optBoolean("isSettled", false),
                            claimId = if (obj.isNull("claimId")) null else obj.optLong("claimId")
                        )
                    )
                }
            }
        } else emptyList()

        val notes: List<NoteEntity> = if (root.has("notes")) {
            val notesArray = root.getJSONArray("notes")
            buildList<NoteEntity>(notesArray.length()) {
                for (i in 0 until notesArray.length()) {
                    val n = notesArray.getJSONObject(i)
                    add(
                        NoteEntity(
                            id = n.optLong("id", 0L),
                            title = n.getString("title"),
                            content = n.optString("content", ""),
                            tag = n.optString("tag", "General"),
                            isPinned = n.optBoolean("isPinned", false),
                            isChecklist = n.optBoolean("isChecklist", false),
                            checklistJson = n.optString("checklistJson", "[]"),
                            updatedAt = n.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        } else emptyList()

        val investments: List<InvestmentEntity> = if (root.has("investments")) {
            val invArray = root.getJSONArray("investments")
            buildList<InvestmentEntity>(invArray.length()) {
                for (i in 0 until invArray.length()) {
                    val inv = invArray.getJSONObject(i)
                    val linkedSub = if (inv.isNull("linkedSubcategory")) null else inv.optString("linkedSubcategory").takeIf { it.isNotBlank() }
                    add(
                        InvestmentEntity(
                            id = inv.optLong("id", 0L),
                            name = inv.getString("name"),
                            assetClass = inv.optString("assetClass", "Mutual Fund"),
                            openingInvestedAmount = inv.optDouble("openingInvestedAmount", 0.0),
                            currentValuation = inv.optDouble("currentValuation", 0.0),
                            linkedSubcategory = linkedSub,
                            institution = inv.optString("institution", ""),
                            notes = inv.optString("notes", ""),
                            isArchived = inv.optBoolean("isArchived", false),
                            updatedAt = inv.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        } else emptyList()

        val goals: List<GoalEntity> = if (root.has("goals")) {
            val goalsArray = root.getJSONArray("goals")
            buildList<GoalEntity>(goalsArray.length()) {
                for (i in 0 until goalsArray.length()) {
                    val g = goalsArray.getJSONObject(i)
                    val linkedAcc = if (g.isNull("linkedAccountName")) null else g.optString("linkedAccountName").takeIf { it.isNotBlank() }
                    val linkedInv = if (g.isNull("linkedInvestmentId")) null else g.optLong("linkedInvestmentId")
                    add(
                        GoalEntity(
                            id = g.optLong("id", 0L),
                            title = g.getString("title"),
                            targetAmount = g.getDouble("targetAmount"),
                            initialSavedAmount = g.optDouble("initialSavedAmount", 0.0),
                            targetDateMillis = g.getLong("targetDateMillis"),
                            linkedAccountName = linkedAcc,
                            linkedInvestmentId = linkedInv,
                            iconName = g.optString("iconName", "Flag"),
                            isCompleted = g.optBoolean("isCompleted", false),
                            createdAt = g.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        } else emptyList()

        val debts: List<DebtEntity> = if (root.has("debts")) {
            val debtsArray = root.getJSONArray("debts")
            buildList<DebtEntity>(debtsArray.length()) {
                for (i in 0 until debtsArray.length()) {
                    val d = debtsArray.getJSONObject(i)
                    val linkedSub = if (d.isNull("linkedSubcategory")) null else d.optString("linkedSubcategory").takeIf { it.isNotBlank() }
                    add(
                        DebtEntity(
                            id = d.optLong("id", 0L),
                            name = d.getString("name"),
                            lenderOrCard = d.optString("lenderOrCard", ""),
                            debtType = d.optString("debtType", "EMI"),
                            totalPrincipal = d.optDouble("totalPrincipal", 0.0),
                            manualPaidOffset = d.optDouble("manualPaidOffset", 0.0),
                            monthlyEmi = d.optDouble("monthlyEmi", 0.0),
                            linkedSubcategory = linkedSub,
                            notes = d.optString("notes", ""),
                            isArchived = d.optBoolean("isArchived", false),
                            updatedAt = d.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        } else emptyList()

        val corporateClaims: List<CorporateClaimEntity> = if (root.has("corporateClaims")) {
            val claimsArray = root.getJSONArray("corporateClaims")
            buildList<CorporateClaimEntity>(claimsArray.length()) {
                for (i in 0 until claimsArray.length()) {
                    val c = claimsArray.getJSONObject(i)
                    add(
                        CorporateClaimEntity(
                            id = c.optLong("id", 0L),
                            title = c.getString("title"),
                            tripCode = c.optString("tripCode", ""),
                            status = c.optString("status", "PENDING"),
                            submittedAt = if (c.isNull("submittedAt")) null else c.optLong("submittedAt"),
                            reimbursedAt = if (c.isNull("reimbursedAt")) null else c.optLong("reimbursedAt"),
                            notes = c.optString("notes", ""),
                            createdAt = c.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        } else emptyList()

        val cal = Calendar.getInstance()
        val fallbackGraceMonth = cal.get(Calendar.MONTH) + 1
        val fallbackGraceYear = cal.get(Calendar.YEAR)

        var updatedProfile = baseProfile.copy(
            id = 1,
            isOnboardingCompleted = true,
            taxonomyGraceMonth = if (baseProfile.taxonomyGraceMonth > 0) baseProfile.taxonomyGraceMonth else fallbackGraceMonth,
            taxonomyGraceYear = if (baseProfile.taxonomyGraceYear > 0) baseProfile.taxonomyGraceYear else fallbackGraceYear
        )

        if (root.has("userProfile")) {
            val p = root.getJSONObject("userProfile")
            val parsedProfileImg = if (p.isNull("profileImageUri")) null else p.optString("profileImageUri").takeIf { it.isNotBlank() }
            val parsedCoverImg = if (p.isNull("coverImageUri")) null else p.optString("coverImageUri").takeIf { it.isNotBlank() }
            val restoredDob = p.optString("dateOfBirth", updatedProfile.dateOfBirth)

            val parsedGraceMonth = p.optInt("taxonomyGraceMonth", -1)
            val parsedGraceYear = p.optInt("taxonomyGraceYear", -1)

            updatedProfile = updatedProfile.copy(
                id = 1,
                displayName = p.optString("displayName", updatedProfile.displayName),
                email = p.optString("email", updatedProfile.email),
                dateOfBirth = restoredDob,
                baseMonthlyIncome = p.optDouble("baseMonthlyIncome", updatedProfile.baseMonthlyIncome),
                currencySymbol = p.optString("currencySymbol", updatedProfile.currencySymbol),
                profileImageUri = parsedProfileImg ?: updatedProfile.profileImageUri,
                coverImageUri = parsedCoverImg ?: updatedProfile.coverImageUri,
                fortressSweepThreshold = p.optDouble("fortressSweepThreshold", 0.0),
                fortressEmergencyMonths = p.optInt("fortressEmergencyMonths", 6),
                fortressManualTarget = p.optDouble("fortressManualTarget", 0.0),
                taxonomyGraceMonth = if (parsedGraceMonth > 0) parsedGraceMonth else fallbackGraceMonth,
                taxonomyGraceYear = if (parsedGraceYear > 0) parsedGraceYear else fallbackGraceYear,
                isTaxonomyBannerDismissed = p.optBoolean("isTaxonomyBannerDismissed", false),
                isBiometricEnabled = p.optBoolean("isBiometricEnabled", updatedProfile.isBiometricEnabled),
                isScreenCaptureAllowed = p.optBoolean("isScreenCaptureAllowed", updatedProfile.isScreenCaptureAllowed),
                isAutoPayReminderEnabled = p.optBoolean("isAutoPayReminderEnabled", updatedProfile.isAutoPayReminderEnabled),
                isOverrunWarningEnabled = p.optBoolean("isOverrunWarningEnabled", updatedProfile.isOverrunWarningEnabled),
                reminderEnabled = p.optBoolean("reminderEnabled", updatedProfile.reminderEnabled),
                reminderHour = p.optInt("reminderHour", updatedProfile.reminderHour),
                reminderMinute = p.optInt("reminderMinute", updatedProfile.reminderMinute),
                vaultMode = p.optString("vaultMode", updatedProfile.vaultMode),
                initialReimbursementClaim = p.optDouble("initialReimbursementClaim", 0.0),
                initialCompanyAdvance = p.optDouble("initialCompanyAdvance", 0.0),
                initialFriendLoansReceivable = p.optDouble("initialFriendLoansReceivable", 0.0),
                // Preserve local device's SAF auto-backup folder configuration rather than importing a stale external URI
                autoBackupEnabled = baseProfile.autoBackupEnabled,
                autoBackupTreeUri = baseProfile.autoBackupTreeUri,
                lastAutoBackupAt = p.optLong("lastAutoBackupAt", 0L),
                payCycleType = p.optString("payCycleType", updatedProfile.payCycleType),
                variableIncomeBaseline = p.optDouble("variableIncomeBaseline", updatedProfile.variableIncomeBaseline)
            )
        }

        return ParsedVaultSnapshot(
            userProfile = updatedProfile,
            categories = categories,
            subcategories = subcategories,
            accounts = accounts,
            fixedBills = fixedBills,
            budgetPlans = budgetPlans,
            transactions = transactions,
            notes = notes,
            investments = investments,
            goals = goals,
            debts = debts,
            corporateClaims = corporateClaims
        )
    }

    private fun deriveAesKey(passphrase: String, salt: ByteArray, iterations: Int): ByteArray {
        val chars = passphrase.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(KDF_NAME)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('0')
        }
    }
}
