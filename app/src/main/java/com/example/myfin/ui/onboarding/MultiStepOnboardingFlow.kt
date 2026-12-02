package com.example.myfin.ui.onboarding

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.animation.graphics.ExperimentalAnimationGraphicsApi
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.myfin.R
import com.example.myfin.data.AccountEntity
import com.example.myfin.data.DebtEntity
import com.example.myfin.data.FixedBillEntity
import com.example.myfin.data.InvestmentEntity
import com.example.myfin.data.TransactionType
import com.example.myfin.data.UserProfile
import com.example.myfin.ui.BudgetViewModel
import com.example.myfin.ui.components.AppModalBottomSheet
import com.example.myfin.ui.components.MyFinAppLogo
import com.example.myfin.ui.onboarding.steps.*
import com.example.myfin.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.absoluteValue

@OptIn(ExperimentalFoundationApi::class, ExperimentalAnimationGraphicsApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MultiStepOnboardingFlow(
    viewModel: BudgetViewModel,
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { 2 })

    var showSplashReveal by remember { mutableStateOf(true) }

    // Splash Logo Animation State
    var isLogoAtEnd by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        launch {
            while (showSplashReveal) {
                isLogoAtEnd = !isLogoAtEnd
                delay(1200L)
            }
        }
        delay(2200L)
        showSplashReveal = false
    }

    var displayName by remember { mutableStateOf("") }
    var emailAddress by remember { mutableStateOf("") }
    var rawDobDigits by remember { mutableStateOf("") }

    var masterPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var isBiometricEnabled by remember { mutableStateOf(false) }

    var selectedCountry by remember { mutableStateOf(SupportedCountries[0]) }
    var selectedStrategy by remember { mutableStateOf("3-VAULT") }

    val initialAccounts = remember {
        mutableStateListOf(
            InitialAccountSetup("Primary Bank", "Operating", "50000", "0"),
            InitialAccountSetup("Secondary Bank", "Commitments", "25000", "10000"),
            InitialAccountSetup("Tertiary Bank", "Fortress", "5000", "0"),
            InitialAccountSetup("Cash Wallet", "Cash", "0", "0")
        )
    }

    // Preservation Fix: Updates account types in-place without erasing custom added accounts
    fun syncAccountsForStrategy(strategy: String) {
        val is3Vault = strategy.equals("3-VAULT", ignoreCase = true)
        for (i in initialAccounts.indices) {
            val acc = initialAccounts[i]
            when {
                acc.name.equals("Primary Bank", ignoreCase = true) -> {
                    initialAccounts[i] = acc.copy(defaultType = "Operating")
                }
                acc.name.equals("Secondary Bank", ignoreCase = true) -> {
                    initialAccounts[i] = acc.copy(
                        defaultType = if (is3Vault) "Commitments" else "Operating",
                        minBalanceText = if (is3Vault) acc.minBalanceText.ifBlank { "10000" } else "0"
                    )
                }
                acc.name.equals("Tertiary Bank", ignoreCase = true) -> {
                    initialAccounts[i] = acc.copy(
                        defaultType = if (is3Vault) "Fortress" else "Operating",
                        minBalanceText = "0"
                    )
                }
                acc.defaultType.equals("Cash", ignoreCase = true) -> {
                    initialAccounts[i] = acc.copy(defaultType = "Cash", minBalanceText = "0")
                }
                else -> {
                    if (!is3Vault && !acc.defaultType.equals("Cash", ignoreCase = true)) {
                        initialAccounts[i] = acc.copy(defaultType = "Operating", minBalanceText = "0")
                    }
                }
            }
        }
    }

    // 5 Mapped AutoPay Commitments
    val initialCommitments = remember {
        mutableStateListOf(
            InitialCommitmentPreset("House / PG Rent", "Utilities & Living Bills", "PG Rent", TransactionType.EXPENSE, 5, "15000", true),
            InitialCommitmentPreset("Debt / Loan EMI", "Debt & Financial Obligations", "Credit Cards & EMI", TransactionType.EXPENSE, 10, "8500", true),
            InitialCommitmentPreset("Mutual Fund SIP", "Investments & Wealth", "Mutual Funds (MF)", TransactionType.ASSET, 10, "10000", true),
            InitialCommitmentPreset("Emergency Reserve", "Liquid Reserves & Receivables", "Emergency Fund", TransactionType.ASSET, 1, "5000", true),
            InitialCommitmentPreset("Monthly Salary", "Salary & Professional Inflow", "Base Salary (Pay Slip)", TransactionType.INCOME, 1, "75000", true)
        )
    }

    var corporateFloatMode by remember { mutableStateOf("SETTLED") }
    var corporateFloatAmountText by remember { mutableStateOf("") }
    var friendLoansReceivableText by remember { mutableStateOf("") }
    val initialDebts = remember { mutableStateListOf<DebtEntity>() }
    val initialInvestments = remember { mutableStateListOf<InvestmentEntity>() }

    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var restorePassphraseInput by remember { mutableStateOf("") }
    var restorePassphraseError by remember { mutableStateOf<String?>(null) }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { selectedUri ->
            coroutineScope.launch {
                val isEncrypted = viewModel.isBackupFileEncrypted(context, selectedUri)
                if (isEncrypted) {
                    restorePassphraseInput = ""
                    restorePassphraseError = null
                    pendingRestoreUri = selectedUri
                } else {
                    viewModel.restoreVaultFromEncryptedJson(context, selectedUri) { success: Boolean, msg: String ->
                        if (msg == "NEEDS_PASSPHRASE") {
                            restorePassphraseInput = ""
                            restorePassphraseError = null
                            pendingRestoreUri = selectedUri
                        } else {
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            if (success) {
                                onComplete()
                            }
                        }
                    }
                }
            }
        }
    }

    var remainingSeconds by remember { mutableIntStateOf(10) }
    var hasSealedAndLaunched by remember { mutableStateOf(false) }

    fun finalizeAndLaunchVault() {
        if (hasSealedAndLaunched) return
        hasSealedAndLaunched = true

        val cleanDigits = rawDobDigits.filter { it.isDigit() }
        val formattedDob = if (cleanDigits.length == 8) {
            "${cleanDigits.substring(0, 2)}/${cleanDigits.substring(2, 4)}/${cleanDigits.substring(4, 8)}"
        } else ""

        val salaryCommitment = initialCommitments.find { it.type == TransactionType.INCOME && it.isSelected }
        val parsedSalary = salaryCommitment?.amountText?.toDoubleOrNull() ?: 0.0

        val parsedFloatAmt = (corporateFloatAmountText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
        val initialClaimDue = if (corporateFloatMode == "CLAIM_DUE") parsedFloatAmt else 0.0
        val initialAdvanceHeld = if (corporateFloatMode == "ADVANCE_HELD") parsedFloatAmt else 0.0
        val initialFriendLoans = (friendLoansReceivableText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)

        val finalProfile = UserProfile(
            id = 1,
            displayName = displayName.trim().ifEmpty { "Vault User" },
            email = emailAddress.trim(),
            dateOfBirth = formattedDob,
            currencySymbol = selectedCountry.currencySymbol,
            vaultMode = selectedStrategy,
            isBiometricEnabled = isBiometricEnabled,
            baseMonthlyIncome = parsedSalary,
            initialReimbursementClaim = initialClaimDue,
            initialCompanyAdvance = initialAdvanceHeld,
            initialFriendLoansReceivable = initialFriendLoans,
            isOnboardingCompleted = true
        )

        val validAccounts = if (initialAccounts.isEmpty()) {
            listOf(AccountEntity("PRIMARY BANK", 50000.0, "Operating", 0.0, false, 0))
        } else {
            initialAccounts.mapIndexed { index, acc ->
                val parsedMin = acc.minBalanceText.toDoubleOrNull() ?: 0.0
                AccountEntity(
                    accountName = acc.name.trim().uppercase(),
                    startingBalance = acc.initialBalanceText.toDoubleOrNull() ?: 0.0,
                    accountType = acc.defaultType,
                    minBalance = parsedMin,
                    isArchived = false,
                    sortOrder = index
                )
            }
        }

        val defaultAccountName = validAccounts.firstOrNull()?.accountName ?: "PRIMARY BANK"
        val commitmentsAccountName = validAccounts.firstOrNull { it.accountType.equals("Commitments", ignoreCase = true) }?.accountName ?: defaultAccountName
        val operatingAccountName = validAccounts.firstOrNull { it.accountType.equals("Operating", ignoreCase = true) }?.accountName ?: defaultAccountName
        val fortressAccountName = validAccounts.firstOrNull { it.accountType.equals("Fortress", ignoreCase = true) }?.accountName ?: operatingAccountName

        val nowCal = Calendar.getInstance()
        val targetMonth = nowCal.get(Calendar.MONTH) + 1
        val targetYear = nowCal.get(Calendar.YEAR)

        val initialFixedBills = initialCommitments.filter { it.isSelected }.mapNotNull { bill ->
            val amt = bill.amountText.toDoubleOrNull() ?: 0.0
            if (amt <= 0.0) return@mapNotNull null

            when (bill.type) {
                TransactionType.INCOME -> FixedBillEntity(
                    title = bill.title,
                    amount = amt,
                    category = bill.categoryName,
                    subcategory = bill.subcategoryName,
                    accountName = operatingAccountName,
                    toAccountName = null,
                    type = bill.type,
                    isPaid = false,
                    dueDay = bill.defaultDueDay,
                    month = targetMonth,
                    year = targetYear
                )
                TransactionType.EXPENSE -> FixedBillEntity(
                    title = bill.title,
                    amount = amt,
                    category = bill.categoryName,
                    subcategory = bill.subcategoryName,
                    accountName = commitmentsAccountName,
                    toAccountName = null,
                    type = bill.type,
                    isPaid = false,
                    dueDay = bill.defaultDueDay,
                    month = targetMonth,
                    year = targetYear
                )
                TransactionType.ASSET -> {
                    val destAccount = if (bill.title.contains("Emergency", ignoreCase = true)) fortressAccountName else operatingAccountName
                    FixedBillEntity(
                        title = bill.title,
                        amount = amt,
                        category = bill.categoryName,
                        subcategory = bill.subcategoryName,
                        accountName = operatingAccountName,
                        toAccountName = destAccount,
                        type = TransactionType.TRANSFER,
                        isPaid = false,
                        dueDay = bill.defaultDueDay,
                        month = targetMonth,
                        year = targetYear
                    )
                }
                else -> null
            }
        }

        viewModel.completeOnboardingAtomic(
            profile = finalProfile,
            accounts = validAccounts,
            fixedBills = initialFixedBills,
            masterPin = masterPin.ifEmpty { "1234" },
            recoveryDob = formattedDob,
            debts = initialDebts.map { it.copy(id = 0L, updatedAt = System.currentTimeMillis()) },
            investments = initialInvestments.map { it.copy(id = 0L, updatedAt = System.currentTimeMillis()) },
            onComplete = onComplete
        )
    }

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage == 1) {
            remainingSeconds = 10
            while (remainingSeconds > 0 && !hasSealedAndLaunched) {
                delay(1000L)
                remainingSeconds -= 1
            }
            if (!hasSealedAndLaunched) {
                finalizeAndLaunchVault()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasLight)
    ) {
        // Splash Transition (Royal Cobalt Blue & Deep Navy)
        AnimatedVisibility(
            visible = showSplashReveal,
            enter = fadeIn(),
            exit = fadeOut(animationSpec = tween(500, easing = FastOutSlowInEasing)),
            modifier = Modifier
                .fillMaxSize()
                .zIndex(10f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Neutral900,
                                Primary900,
                                Primary700
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 32.dp)
                ) {
                    val animatedLogoPainter = runCatching {
                        rememberAnimatedVectorPainter(
                            animatedImageVector = AnimatedImageVector.animatedVectorResource(R.drawable.avd_logo_shield_growth),
                            atEnd = isLogoAtEnd
                        )
                    }.getOrNull()

                    if (animatedLogoPainter != null) {
                        Image(
                            painter = animatedLogoPainter,
                            contentDescription = "MyFin Vault Shield Logo",
                            modifier = Modifier.size(100.dp),
                            colorFilter = ColorFilter.tint(Color.White)
                        )
                    } else {
                        val infiniteTransition = rememberInfiniteTransition(label = "SplashLogoPulse")
                        val pulseScale by infiniteTransition.animateFloat(
                            initialValue = 0.94f,
                            targetValue = 1.06f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1200, easing = FastOutSlowInEasing),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "PulseScale"
                        )
                        MyFinAppLogo(
                            size = 96.dp,
                            tint = Color.White,
                            modifier = Modifier.graphicsLayer {
                                scaleX = pulseScale
                                scaleY = pulseScale
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        text = "MyFin Vault",
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        letterSpacing = (-0.8).sp
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Your Wealth. Your Rules. Zero Cloud.",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Primary300,
                        textAlign = TextAlign.Center,
                        letterSpacing = 0.2.sp
                    )
                }
            }
        }

        HorizontalPager(
            state = pagerState,
            userScrollEnabled = false,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
            val clampedOffset = pageOffset.coerceIn(0f, 1f)
            val scale = 1f - (0.06f * clampedOffset)
            val alpha = 1f - (0.4f * clampedOffset)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        this.alpha = alpha
                    }
            ) {
                when (page) {
                    0 -> {
                        OnboardingStep0WelcomeGateway(
                            displayName = displayName,
                            emailAddress = emailAddress,
                            rawDobDigits = rawDobDigits,
                            masterPin = masterPin,
                            confirmPin = confirmPin,
                            isBiometricEnabled = isBiometricEnabled,
                            selectedCountry = selectedCountry,
                            selectedStrategy = selectedStrategy,
                            accounts = initialAccounts,
                            commitments = initialCommitments,
                            onDisplayNameChange = { displayName = it },
                            onEmailChange = { emailAddress = it },
                            onDobChange = { rawDobDigits = it },
                            onMasterPinChange = { masterPin = it },
                            onConfirmPinChange = { confirmPin = it },
                            onBiometricToggle = { isBiometricEnabled = it },
                            onCountrySelect = { selectedCountry = it },
                            onStrategySelect = { newStrategy ->
                                selectedStrategy = newStrategy
                                syncAccountsForStrategy(newStrategy)
                            },
                            onUpdateAccountBalance = { idx, newBal ->
                                if (idx in initialAccounts.indices) {
                                    initialAccounts[idx] = initialAccounts[idx].copy(initialBalanceText = newBal)
                                }
                            },
                            onUpdateAccountMinBalance = { idx, newMin ->
                                if (idx in initialAccounts.indices) {
                                    initialAccounts[idx] = initialAccounts[idx].copy(minBalanceText = newMin)
                                }
                            },
                            onRemoveAccount = { idx ->
                                if (idx in initialAccounts.indices) {
                                    initialAccounts.removeAt(idx)
                                }
                            },
                            onAddAccount = {
                                val existingNames = initialAccounts.map { it.name }
                                var n = 1
                                var nextBankName = "Bank $n"
                                while (existingNames.any { it.equals(nextBankName, ignoreCase = true) }) {
                                    n++
                                    nextBankName = "Bank $n"
                                }
                                val defaultTypeForNew = if (selectedStrategy.equals("3-VAULT", ignoreCase = true)) "Operating" else "Operating"
                                val cashAcc = initialAccounts.firstOrNull { it.defaultType.equals("Cash", ignoreCase = true) }
                                if (cashAcc != null) {
                                    val insertIdx = initialAccounts.indexOf(cashAcc)
                                    initialAccounts.add(insertIdx, InitialAccountSetup(nextBankName, defaultTypeForNew, "10000", "0"))
                                } else {
                                    initialAccounts.add(InitialAccountSetup(nextBankName, defaultTypeForNew, "10000", "0"))
                                }
                                syncAccountsForStrategy(selectedStrategy)
                            },
                            onToggleCommitment = { idx ->
                                if (idx in initialCommitments.indices) {
                                    initialCommitments[idx] = initialCommitments[idx].copy(isSelected = !initialCommitments[idx].isSelected)
                                }
                            },
                            onUpdateCommitmentAmount = { idx, amt ->
                                if (idx in initialCommitments.indices) {
                                    initialCommitments[idx] = initialCommitments[idx].copy(amountText = amt)
                                }
                            },
                            corporateFloatMode = corporateFloatMode,
                            corporateFloatAmountText = corporateFloatAmountText,
                            friendLoansReceivableText = friendLoansReceivableText,
                            initialDebts = initialDebts,
                            initialInvestments = initialInvestments,
                            onCorporateModeChange = { corporateFloatMode = it },
                            onCorporateAmountChange = { corporateFloatAmountText = it },
                            onFriendLoansChange = { friendLoansReceivableText = it },
                            onSaveDebt = { debt ->
                                val idx = if (debt.id != 0L) initialDebts.indexOfFirst { it.id == debt.id } else -1
                                if (idx >= 0) {
                                    initialDebts[idx] = debt
                                } else {
                                    initialDebts.add(debt.copy(id = System.currentTimeMillis() + initialDebts.size))
                                }
                            },
                            onDeleteDebt = { debt ->
                                initialDebts.removeAll { it.id == debt.id }
                            },
                            onSaveInvestment = { inv ->
                                val idx = if (inv.id != 0L) initialInvestments.indexOfFirst { it.id == inv.id } else -1
                                if (idx >= 0) {
                                    initialInvestments[idx] = inv
                                } else {
                                    initialInvestments.add(inv.copy(id = System.currentTimeMillis() + initialInvestments.size))
                                }
                            },
                            onDeleteInvestment = { inv ->
                                initialInvestments.removeAll { it.id == inv.id }
                            },
                            onProceedToNextStep = {
                                coroutineScope.launch {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    pagerState.animateScrollToPage(
                                        page = 1,
                                        animationSpec = tween(450, easing = FastOutSlowInEasing)
                                    )
                                }
                            },
                            onRestoreVault = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                restoreBackupLauncher.launch(arrayOf("application/json", "*/*"))
                            }
                        )
                    }

                    1 -> {
                        OnboardingStep6VaultSealing(
                            displayName = displayName,
                            emailAddress = emailAddress,
                            profileImageUri = null,
                            country = selectedCountry,
                            strategy = selectedStrategy,
                            totalLiquidity = initialAccounts.sumOf { it.initialBalanceText.toDoubleOrNull() ?: 0.0 },
                            totalCommitments = initialCommitments.filter { it.isSelected && it.type != TransactionType.INCOME }.sumOf { it.amountText.toDoubleOrNull() ?: 0.0 },
                            remainingSeconds = remainingSeconds,
                            onSealImmediately = { finalizeAndLaunchVault() }
                        )
                    }
                }
            }
        }

        pendingRestoreUri?.let { restoreUri ->
            val decryptSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            AppModalBottomSheet(
                onDismissRequest = { pendingRestoreUri = null },
                sheetState = decryptSheetState,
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
                    Column {
                        Text(
                            text = "Decrypt Vault Snapshot",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            color = TextDark
                        )
                        Text(
                            text = "Enter the backup encryption passphrase to decrypt and restore your vault.",
                            fontSize = 12.sp,
                            color = TextMuted
                        )
                    }
                    OutlinedTextField(
                        value = restorePassphraseInput,
                        onValueChange = {
                            restorePassphraseInput = it
                            restorePassphraseError = null
                        },
                        label = { Text("Backup Passphrase", maxLines = 1) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    if (restorePassphraseError != null) {
                        Text(
                            text = restorePassphraseError.orEmpty(),
                            color = Error500,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Button(
                        onClick = {
                            if (restorePassphraseInput.isBlank()) {
                                restorePassphraseError = "Passphrase is required."
                            } else {
                                viewModel.restoreVaultFromEncryptedJson(
                                    context = context,
                                    uri = restoreUri,
                                    passphrase = restorePassphraseInput
                                ) { success, msg ->
                                    if (success) {
                                        pendingRestoreUri = null
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        onComplete()
                                    } else {
                                        restorePassphraseError = msg
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                    ) {
                        Text("Decrypt & Restore", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }
}
