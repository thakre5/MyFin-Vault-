@file:OptIn(
    ExperimentalFoundationApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalLayoutApi::class
)

package com.example.myfin.ui.onboarding.steps

import android.util.Patterns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.data.DebtEntity
import com.example.myfin.data.InvestmentEntity
import com.example.myfin.data.SecurityManager
import com.example.myfin.data.TransactionType
import com.example.myfin.ui.components.AppModalBottomSheet
import com.example.myfin.ui.components.CorporateFloatSelectorBlock
import com.example.myfin.ui.components.DebtFormBottomSheet
import com.example.myfin.ui.components.InvestmentFormBottomSheet
import com.example.myfin.ui.components.MyFinBrandHeader
import com.example.myfin.ui.components.SwipeEditDeleteContainer
import com.example.myfin.ui.onboarding.CountryCurrencyMapping
import com.example.myfin.ui.onboarding.InitialAccountSetup
import com.example.myfin.ui.onboarding.InitialCommitmentPreset
import com.example.myfin.ui.onboarding.SupportedCountries
import com.example.myfin.ui.onboarding.WelcomeCarouselSlides
import com.example.myfin.ui.onboarding.components.MyFinTiltedCardsHero
import com.example.myfin.ui.onboarding.components.OnboardingDateVisualTransformation
import com.example.myfin.ui.onboarding.components.sanitizeDobDigits
import com.example.myfin.ui.theme.*
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale

enum class GatewayStage {
    CAROUSEL,
    IDENTITY,
    SECURITY,
    STRATEGY,
    ACCOUNTS,
    COMMITMENTS,
    PRE_MYFIN
}

private fun sanitizeDecimalInput(input: String): String {
    val filtered = input.filter { it.isDigit() || it == '.' }
    val parts = filtered.split('.')
    return if (parts.size > 1) {
        "${parts[0]}.${parts.drop(1).joinToString("")}"
    } else {
        filtered
    }
}

@Composable
fun OnboardingStep0WelcomeGateway(
    displayName: String,
    emailAddress: String,
    rawDobDigits: String,
    masterPin: String,
    confirmPin: String,
    isBiometricEnabled: Boolean,
    selectedCountry: CountryCurrencyMapping,
    selectedStrategy: String,
    accounts: SnapshotStateList<InitialAccountSetup>,
    commitments: SnapshotStateList<InitialCommitmentPreset>,
    onDisplayNameChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onDobChange: (String) -> Unit,
    onMasterPinChange: (String) -> Unit,
    onConfirmPinChange: (String) -> Unit,
    onBiometricToggle: (Boolean) -> Unit,
    onCountrySelect: (CountryCurrencyMapping) -> Unit,
    onStrategySelect: (String) -> Unit,
    onUpdateAccountBalance: (Int, String) -> Unit,
    onUpdateAccountMinBalance: (Int, String) -> Unit,
    onRemoveAccount: (Int) -> Unit,
    onAddAccount: () -> Unit,
    onToggleCommitment: (Int) -> Unit,
    onUpdateCommitmentAmount: (Int, String) -> Unit,
    corporateFloatMode: String = "SETTLED",
    corporateFloatAmountText: String = "",
    friendLoansReceivableText: String = "",
    initialDebts: SnapshotStateList<DebtEntity> = mutableStateListOf(),
    initialInvestments: SnapshotStateList<InvestmentEntity> = mutableStateListOf(),
    onCorporateModeChange: (String) -> Unit = {},
    onCorporateAmountChange: (String) -> Unit = {},
    onFriendLoansChange: (String) -> Unit = {},
    onSaveDebt: (DebtEntity) -> Unit = {},
    onDeleteDebt: (DebtEntity) -> Unit = {},
    onSaveInvestment: (InvestmentEntity) -> Unit = {},
    onDeleteInvestment: (InvestmentEntity) -> Unit = {},
    onProceedToNextStep: () -> Unit,
    onRestoreVault: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scrollState = rememberScrollState()
    val securityManager = remember { SecurityManager(context) }

    var currentStage by remember { mutableStateOf(GatewayStage.CAROUSEL) }
    val isImeVisible = WindowInsets.isImeVisible

    var showMasterPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }

    var showCountryPickerSheet by remember { mutableStateOf(false) }
    var showRestoreConfirmationSheet by remember { mutableStateOf(false) }
    var showBiometricSheet by remember { mutableStateOf(false) }
    var strategyDetailTarget by remember { mutableStateOf<String?>(null) }
    var editingMabAccountIndex by remember { mutableStateOf<Int?>(null) }
    var showDraftDebtDialog by remember { mutableStateOf(false) }
    var editingDraftDebt by remember { mutableStateOf<DebtEntity?>(null) }
    var showDraftInvestmentDialog by remember { mutableStateOf(false) }
    var editingDraftInvestment by remember { mutableStateOf<InvestmentEntity?>(null) }

    val countrySheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val restoreSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val biometricSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val strategySheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val mabSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val cleanDob = remember(rawDobDigits) { sanitizeDobDigits(rawDobDigits) }
    val formattedDob = remember(cleanDob) {
        if (cleanDob.length == 8) {
            "${cleanDob.substring(0, 2)}/${cleanDob.substring(2, 4)}/${cleanDob.substring(4, 8)}"
        } else if (cleanDob.isNotBlank()) {
            cleanDob
        } else {
            "DD/MM/YYYY"
        }
    }

    BackHandler(enabled = currentStage != GatewayStage.CAROUSEL) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        focusManager.clearFocus()
        keyboardController?.hide()
        currentStage = when (currentStage) {
            GatewayStage.PRE_MYFIN -> GatewayStage.COMMITMENTS
            GatewayStage.COMMITMENTS -> GatewayStage.ACCOUNTS
            GatewayStage.ACCOUNTS -> GatewayStage.STRATEGY
            GatewayStage.STRATEGY -> GatewayStage.SECURITY
            GatewayStage.SECURITY -> GatewayStage.IDENTITY
            GatewayStage.IDENTITY -> GatewayStage.CAROUSEL
            GatewayStage.CAROUSEL -> GatewayStage.CAROUSEL
        }
    }

    val virtualPageCount = 3000
    val initialPage = (virtualPageCount / 2) - ((virtualPageCount / 2) % WelcomeCarouselSlides.size)
    val carouselPagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { virtualPageCount }
    )

    // Reset scroll position to top whenever switching stages, and auto-advance carousel on CAROUSEL stage
    LaunchedEffect(currentStage) {
        scrollState.animateScrollTo(0)
        while (currentStage == GatewayStage.CAROUSEL) {
            delay(3500L)
            if (carouselPagerState.pageCount > 0 && !carouselPagerState.isScrollInProgress) {
                val nextPage = (carouselPagerState.currentPage + 1) % virtualPageCount
                carouselPagerState.animateScrollToPage(
                    page = nextPage,
                    animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    val isCompactHero = currentStage == GatewayStage.ACCOUNTS ||
        currentStage == GatewayStage.COMMITMENTS ||
        currentStage == GatewayStage.PRE_MYFIN

    // Hide tilted hero when keyboard is open or on dense Pre-MyFin step
    val isHeroVisible = (!isImeVisible && currentStage != GatewayStage.PRE_MYFIN) || currentStage == GatewayStage.CAROUSEL

    val heroAlpha by animateFloatAsState(
        targetValue = if (isHeroVisible) 1f else 0f,
        animationSpec = tween(280, easing = FastOutSlowInEasing),
        label = "heroAlpha"
    )

    val heroScale by animateFloatAsState(
        targetValue = when {
            !isHeroVisible -> 0f
            isCompactHero -> 0.54f
            currentStage != GatewayStage.CAROUSEL -> 0.88f
            else -> 1.0f
        },
        animationSpec = tween(300, easing = FastOutSlowInEasing),
        label = "heroScale"
    )

    val heroHeight by animateDpAsState(
        targetValue = when {
            !isHeroVisible -> 0.dp
            isCompactHero -> 128.dp
            currentStage != GatewayStage.CAROUSEL -> 208.dp
            else -> 235.dp
        },
        animationSpec = tween(300, easing = FastOutSlowInEasing),
        label = "heroHeight"
    )

    val primaryButtonWidthFraction by animateFloatAsState(
        targetValue = 1.0f,
        animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
        label = "primaryWidth"
    )
    val restoreButtonWidthFraction by animateFloatAsState(
        targetValue = if (currentStage == GatewayStage.IDENTITY) 0.72f else 1.0f,
        animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
        label = "restoreWidth"
    )
    val restoreButtonHeight by animateDpAsState(
        targetValue = 48.dp,
        animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
        label = "restoreHeight"
    )

    val totalLiquidBalance by remember {
        derivedStateOf {
            accounts.sumOf { it.initialBalanceText.toDoubleOrNull() ?: 0.0 }
        }
    }

    val totalIncome by remember {
        derivedStateOf {
            commitments.filter { it.isSelected && it.type == TransactionType.INCOME }
                .sumOf { it.amountText.toDoubleOrNull() ?: 0.0 }
        }
    }
    val totalExpenses by remember {
        derivedStateOf {
            commitments.filter { it.isSelected && it.type == TransactionType.EXPENSE }
                .sumOf { it.amountText.toDoubleOrNull() ?: 0.0 }
        }
    }
    val totalAssets by remember {
        derivedStateOf {
            commitments.filter { it.isSelected && it.type == TransactionType.ASSET }
                .sumOf { it.amountText.toDoubleOrNull() ?: 0.0 }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Primary100.copy(alpha = 0.75f),
                        Primary50.copy(alpha = 0.85f),
                        Neutral50,
                        CanvasLight
                    )
                )
            )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Fixed Non-Overlapping Header Bar (clips scroll cleanly below)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp)
            ) {
                MyFinBrandHeader(
                    logoSize = 34.dp,
                    showVaultBadge = true,
                    subtitle = "OFFLINE 3-TIER WEALTH LEDGER"
                )
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds()
            ) {
                val minScreenHeight = maxHeight

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 24.dp)
                        .defaultMinSize(minHeight = minScreenHeight),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Spacer(modifier = Modifier.height(if (!isHeroVisible) 4.dp else 8.dp))

                if (heroHeight > 0.dp) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(heroHeight)
                            .clipToBounds()
                            .graphicsLayer { alpha = heroAlpha },
                        contentAlignment = Alignment.Center
                    ) {
                        MyFinTiltedCardsHero(
                            currencySymbol = selectedCountry.currencySymbol,
                            modifier = Modifier.graphicsLayer {
                                scaleX = heroScale
                                scaleY = heroScale
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (!isHeroVisible) 6.dp else if (isCompactHero) 8.dp else 16.dp))

                AnimatedContent(
                    targetState = currentStage,
                    transitionSpec = {
                        val isForward = targetState.ordinal > initialState.ordinal
                        if (isForward) {
                            (slideInHorizontally(tween(420, easing = FastOutSlowInEasing)) { fullWidth -> fullWidth } + fadeIn(tween(420)))
                                .togetherWith(slideOutHorizontally(tween(420, easing = FastOutSlowInEasing)) { fullWidth -> -fullWidth } + fadeOut(tween(420)))
                        } else {
                            (slideInHorizontally(tween(420, easing = FastOutSlowInEasing)) { fullWidth -> -fullWidth } + fadeIn(tween(420)))
                                .togetherWith(slideOutHorizontally(tween(420, easing = FastOutSlowInEasing)) { fullWidth -> fullWidth } + fadeOut(tween(420)))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = "gatewayStageTransition"
                ) { stage ->
                    when (stage) {
                        GatewayStage.CAROUSEL -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                HorizontalPager(
                                    state = carouselPagerState,
                                    userScrollEnabled = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 130.dp)
                                ) { page ->
                                    val actualIndex = page % WelcomeCarouselSlides.size
                                    val slide = WelcomeCarouselSlides[actualIndex]
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = slide.title,
                                            fontSize = 28.sp,
                                            fontWeight = FontWeight.Black,
                                            color = TextDark,
                                            textAlign = TextAlign.Center,
                                            lineHeight = 34.sp,
                                            letterSpacing = (-0.6).sp
                                        )

                                        Spacer(modifier = Modifier.height(10.dp))

                                        Text(
                                            text = slide.subtitle,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = TextMuted,
                                            textAlign = TextAlign.Center,
                                            lineHeight = 18.sp
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                val activeIndex = carouselPagerState.currentPage % WelcomeCarouselSlides.size
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    repeat(WelcomeCarouselSlides.size) { idx ->
                                        val isSelected = activeIndex == idx
                                        val width by animateDpAsState(if (isSelected) 18.dp else 5.dp, label = "dotWidth")
                                        Box(
                                            modifier = Modifier
                                                .width(width)
                                                .height(4.dp)
                                                .clip(CircleShape)
                                                .background(if (isSelected) Primary600 else BorderLight)
                                        )
                                    }
                                }
                            }
                        }

                        GatewayStage.IDENTITY -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Create Vault Account",
                                    fontSize = if (isImeVisible) 19.sp else 22.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextDark,
                                    textAlign = TextAlign.Center,
                                    letterSpacing = (-0.5).sp
                                )
                                if (!isImeVisible) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "Enter your offline profile credentials",
                                        fontSize = 12.sp,
                                        color = TextMuted,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                Spacer(modifier = Modifier.height(if (isImeVisible) 8.dp else 14.dp))

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = displayName,
                                        onValueChange = onDisplayNameChange,
                                        placeholder = { Text("Username", fontSize = 13.5.sp, color = TextMuted) },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.Person, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(18.dp))
                                        },
                                        singleLine = true,
                                        textStyle = TextStyle(fontSize = 14.sp, color = TextDark),
                                        shape = RoundedCornerShape(26.dp),
                                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
                                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = CardWhite,
                                            unfocusedContainerColor = CardWhite,
                                            focusedBorderColor = AccentPurple,
                                            unfocusedBorderColor = BorderLight.copy(alpha = 0.9f)
                                        )
                                    )

                                    OutlinedTextField(
                                        value = emailAddress,
                                        onValueChange = onEmailChange,
                                        placeholder = { Text("Email Address (Optional)", fontSize = 13.5.sp, color = TextMuted) },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.Mail, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(18.dp))
                                        },
                                        singleLine = true,
                                        textStyle = TextStyle(fontSize = 14.sp, color = TextDark),
                                        shape = RoundedCornerShape(26.dp),
                                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = CardWhite,
                                            unfocusedContainerColor = CardWhite,
                                            focusedBorderColor = AccentPurple,
                                            unfocusedBorderColor = BorderLight.copy(alpha = 0.9f)
                                        )
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = cleanDob,
                                            onValueChange = { onDobChange(sanitizeDobDigits(it)) },
                                            placeholder = { Text("DD/MM/YYYY", fontSize = 12.sp, color = TextMuted) },
                                            leadingIcon = {
                                                Icon(Icons.Default.CalendarToday, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(15.dp))
                                            },
                                            visualTransformation = OnboardingDateVisualTransformation,
                                            singleLine = true,
                                            textStyle = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = TextDark, letterSpacing = 0.5.sp, fontFeatureSettings = "tnum"),
                                            shape = RoundedCornerShape(26.dp),
                                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 52.dp),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedContainerColor = CardWhite,
                                                unfocusedContainerColor = CardWhite,
                                                focusedBorderColor = AccentPurple,
                                                unfocusedBorderColor = BorderLight.copy(alpha = 0.9f)
                                            )
                                        )

                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 52.dp)
                                                .clip(RoundedCornerShape(26.dp))
                                                .clickable {
                                                    focusManager.clearFocus()
                                                    keyboardController?.hide()
                                                    showCountryPickerSheet = true
                                                },
                                            shape = RoundedCornerShape(26.dp),
                                            color = CardWhite,
                                            border = BorderStroke(1.dp, BorderLight.copy(alpha = 0.9f))
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 14.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f, fill = false)) {
                                                    Text(selectedCountry.flagEmoji, fontSize = 15.sp)
                                                    Spacer(modifier = Modifier.width(5.dp))
                                                    Text(
                                                        text = "${selectedCountry.currencySymbol} ${selectedCountry.currencyCode}",
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = TextDark,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Icon(Icons.Default.ArrowDropDown, contentDescription = "Select Currency", tint = TextMuted, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        GatewayStage.SECURITY -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Vault Security Lock",
                                    fontSize = if (isImeVisible) 19.sp else 22.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextDark,
                                    textAlign = TextAlign.Center,
                                    letterSpacing = (-0.5).sp
                                )
                                if (!isImeVisible) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "Create your 4 to 6-digit numeric Vault PIN",
                                        fontSize = 12.sp,
                                        color = TextMuted,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                Spacer(modifier = Modifier.height(if (isImeVisible) 8.dp else 14.dp))

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = masterPin,
                                        onValueChange = { input ->
                                            val digits = input.filter { it.isDigit() }.take(6)
                                            onMasterPinChange(digits)
                                        },
                                        placeholder = { Text("Master PIN (4-6 digits)", fontSize = 13.sp, color = TextMuted) },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.Lock, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(18.dp))
                                        },
                                        trailingIcon = {
                                            IconButton(onClick = { showMasterPassword = !showMasterPassword }) {
                                                Icon(
                                                    imageVector = if (showMasterPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                    contentDescription = if (showMasterPassword) "Hide PIN" else "Show PIN",
                                                    tint = TextMuted,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        },
                                        visualTransformation = if (showMasterPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                        singleLine = true,
                                        textStyle = TextStyle(fontSize = 14.sp, color = TextDark),
                                        shape = RoundedCornerShape(26.dp),
                                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = CardWhite,
                                            unfocusedContainerColor = CardWhite,
                                            focusedBorderColor = AccentPurple,
                                            unfocusedBorderColor = BorderLight.copy(alpha = 0.9f)
                                        )
                                    )

                                    val isPinMatching = confirmPin.isNotEmpty() && confirmPin == masterPin
                                    OutlinedTextField(
                                        value = confirmPin,
                                        onValueChange = { input ->
                                            val digits = input.filter { it.isDigit() }.take(6)
                                            onConfirmPinChange(digits)
                                        },
                                        placeholder = { Text("Confirm Master PIN", fontSize = 13.sp, color = TextMuted) },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.Lock, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(18.dp))
                                        },
                                        trailingIcon = {
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 4.dp)) {
                                                if (isPinMatching) {
                                                    Icon(Icons.Default.CheckCircle, contentDescription = "Matched", tint = SoftGreen, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                }
                                                IconButton(onClick = { showConfirmPassword = !showConfirmPassword }) {
                                                    Icon(
                                                        imageVector = if (showConfirmPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                        contentDescription = if (showConfirmPassword) "Hide PIN" else "Show PIN",
                                                        tint = TextMuted,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        },
                                        visualTransformation = if (showConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                        singleLine = true,
                                        textStyle = TextStyle(fontSize = 14.sp, color = TextDark),
                                        shape = RoundedCornerShape(26.dp),
                                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = CardWhite,
                                            unfocusedContainerColor = CardWhite,
                                            focusedBorderColor = if (isPinMatching) SoftGreen else AccentPurple,
                                            unfocusedBorderColor = BorderLight.copy(alpha = 0.9f)
                                        )
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                                            shape = RoundedCornerShape(26.dp),
                                            color = CardWhite,
                                            border = BorderStroke(1.dp, BorderLight.copy(alpha = 0.9f))
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Default.CalendarToday, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                                                    Text(
                                                        text = formattedDob,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = TextDark,
                                                        lineHeight = 15.sp,
                                                        maxLines = 1,
                                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                    )
                                                    Text(text = "Recovery Key Bound", fontSize = 9.sp, fontWeight = FontWeight.Medium, color = AccentPurple, lineHeight = 11.sp, maxLines = 1)
                                                }
                                            }
                                        }

                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 52.dp)
                                                .clip(RoundedCornerShape(26.dp))
                                                .clickable {
                                                    focusManager.clearFocus()
                                                    keyboardController?.hide()
                                                    if (!isBiometricEnabled) {
                                                        if (securityManager.canAuthenticateWithBiometrics(context)) {
                                                            showBiometricSheet = true
                                                        } else {
                                                            Toast.makeText(context, "Biometrics not available on this device", Toast.LENGTH_SHORT).show()
                                                        }
                                                    } else {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onBiometricToggle(false)
                                                    }
                                                },
                                            shape = RoundedCornerShape(26.dp),
                                            color = CardWhite,
                                            border = BorderStroke(1.dp, if (isBiometricEnabled) AccentPurple.copy(alpha = 0.6f) else BorderLight.copy(alpha = 0.9f))
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(Icons.Default.Fingerprint, contentDescription = null, tint = if (isBiometricEnabled) AccentPurple else TextMuted, modifier = Modifier.size(17.dp))
                                                    Spacer(modifier = Modifier.width(5.dp))
                                                    Text(text = "Biometric", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                                }
                                                Switch(
                                                    checked = isBiometricEnabled,
                                                    onCheckedChange = { checked ->
                                                        focusManager.clearFocus()
                                                        keyboardController?.hide()
                                                        if (checked) {
                                                            if (securityManager.canAuthenticateWithBiometrics(context)) {
                                                                showBiometricSheet = true
                                                            } else {
                                                                Toast.makeText(context, "Biometrics not available on this device", Toast.LENGTH_SHORT).show()
                                                            }
                                                        } else {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            onBiometricToggle(false)
                                                        }
                                                    },
                                                    modifier = Modifier.scale(0.7f),
                                                    colors = SwitchDefaults.colors(
                                                        checkedThumbColor = contrastOnColor(AccentPurple),
                                                        checkedTrackColor = AccentPurple,
                                                        uncheckedThumbColor = TextMuted,
                                                        uncheckedTrackColor = BorderLight
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        GatewayStage.STRATEGY -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Choose Vault Strategy",
                                    fontSize = if (isImeVisible) 19.sp else 22.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextDark,
                                    textAlign = TextAlign.Center,
                                    letterSpacing = (-0.5).sp
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "Configure how your money flows across accounts",
                                    fontSize = 12.sp,
                                    color = TextMuted,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .selectableGroup(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    val is3Tier = selectedStrategy == "3-VAULT"
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 64.dp)
                                            .clip(RoundedCornerShape(26.dp))
                                            .selectable(
                                                selected = is3Tier,
                                                role = Role.RadioButton,
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    keyboardController?.hide()
                                                    strategyDetailTarget = "3-VAULT"
                                                }
                                            ),
                                        shape = RoundedCornerShape(26.dp),
                                        color = if (is3Tier) Primary50 else CardWhite,
                                        border = BorderStroke(
                                            width = if (is3Tier) 1.5.dp else 1.dp,
                                            color = if (is3Tier) AccentPurple else BorderLight.copy(alpha = 0.9f)
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                Surface(
                                                    modifier = Modifier.size(36.dp),
                                                    shape = CircleShape,
                                                    color = if (is3Tier) Primary100 else CanvasLight
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(Icons.Outlined.AccountBalance, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(19.dp))
                                                    }
                                                }
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column {
                                                    Text(text = "Smart 3-Tier Wealth Strategy", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                                    Text(text = "Operating • Commitments • Fortress", fontSize = 11.sp, color = TextMuted)
                                                }
                                            }
                                            RadioButton(
                                                selected = is3Tier,
                                                onClick = null,
                                                colors = RadioButtonDefaults.colors(selectedColor = AccentPurple, unselectedColor = BorderLight)
                                            )
                                        }
                                    }

                                    val isSimple = selectedStrategy == "SIMPLE"
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 64.dp)
                                            .clip(RoundedCornerShape(26.dp))
                                            .selectable(
                                                selected = isSimple,
                                                role = Role.RadioButton,
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    keyboardController?.hide()
                                                    strategyDetailTarget = "SIMPLE"
                                                }
                                            ),
                                        shape = RoundedCornerShape(26.dp),
                                        color = if (isSimple) Primary50 else CardWhite,
                                        border = BorderStroke(
                                            width = if (isSimple) 1.5.dp else 1.dp,
                                            color = if (isSimple) AccentPurple else BorderLight.copy(alpha = 0.9f)
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                Surface(
                                                    modifier = Modifier.size(36.dp),
                                                    shape = CircleShape,
                                                    color = if (isSimple) Primary100 else CanvasLight
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(19.dp))
                                                    }
                                                }
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column {
                                                    Text(text = "Simple Unified Vault", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                                    Text(text = "Single ledger for all cash flow", fontSize = 11.sp, color = TextMuted)
                                                }
                                            }
                                            RadioButton(
                                                selected = isSimple,
                                                onClick = null,
                                                colors = RadioButtonDefaults.colors(selectedColor = AccentPurple, unselectedColor = BorderLight)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        GatewayStage.ACCOUNTS -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Configure Accounts",
                                    fontSize = if (isImeVisible) 19.sp else 22.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextDark,
                                    textAlign = TextAlign.Center,
                                    letterSpacing = (-0.5).sp
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "Set initial balances & tap MAB to set bank rules",
                                    fontSize = 12.sp,
                                    color = TextMuted,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 44.dp),
                                    shape = RoundedCornerShape(22.dp),
                                    color = Primary50,
                                    border = BorderStroke(0.8.dp, Primary200)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Total Liquid Balance",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TextDark
                                        )
                                        Text(
                                            text = "${selectedCountry.currencySymbol} ${String.format(Locale.US, "%,.2f", totalLiquidBalance)}",
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Black,
                                            color = AccentPurple,
                                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    accounts.forEachIndexed { index, account ->
                                        val isCash = account.defaultType == "Cash"
                                        val isSimpleStrategy = selectedStrategy == "SIMPLE"
                                        val canDelete = isSimpleStrategy && !isCash && accounts.count { it.defaultType != "Cash" } > 1 && index > 0
                                        val currentBal = account.initialBalanceText.toDoubleOrNull() ?: 0.0
                                        val currentMinBal = account.minBalanceText.toDoubleOrNull() ?: 0.0
                                        val isMabShortfall = currentMinBal > 0.0 && currentBal < currentMinBal

                                        val mabPrefix = if (isMabShortfall) "! MAB:" else "MAB:"
                                        val mabDisplay = when {
                                            currentMinBal <= 0.0 -> "MAB: 0 ▾"
                                            currentMinBal >= 1000.0 && currentMinBal % 1000.0 == 0.0 -> "$mabPrefix ${selectedCountry.currencySymbol}${(currentMinBal / 1000).toInt()}k"
                                            currentMinBal >= 1000.0 -> "$mabPrefix ${selectedCountry.currencySymbol}${String.format(Locale.US, "%,.0f", currentMinBal)}"
                                            else -> "$mabPrefix ${selectedCountry.currencySymbol}${currentMinBal.toInt()}"
                                        }

                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 60.dp),
                                            shape = RoundedCornerShape(27.dp),
                                            color = CardWhite,
                                            border = BorderStroke(1.dp, if (isMabShortfall) Error500.copy(alpha = 0.5f) else BorderLight.copy(alpha = 0.9f))
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 6.dp)
                                                ) {
                                                    Surface(
                                                        modifier = Modifier.size(32.dp),
                                                        shape = CircleShape,
                                                        color = Primary50
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                imageVector = if (isCash) Icons.Outlined.Payments else Icons.Outlined.AccountBalance,
                                                                contentDescription = null,
                                                                tint = AccentPurple,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Column(
                                                        modifier = Modifier.weight(1f, fill = false),
                                                        verticalArrangement = Arrangement.Center
                                                    ) {
                                                        Text(
                                                            text = account.name,
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = TextDark,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )

                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            modifier = Modifier.fillMaxWidth()
                                                        ) {
                                                            Text(
                                                                text = account.defaultType,
                                                                fontSize = 9.5.sp,
                                                                fontWeight = FontWeight.Medium,
                                                                color = AccentPurple,
                                                                lineHeight = 11.sp,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )

                                                            if (!isCash) {
                                                                Spacer(modifier = Modifier.width(4.dp))
                                                                Box(
                                                                    modifier = Modifier
                                                                        .heightIn(min = 40.dp)
                                                                        .widthIn(min = 48.dp)
                                                                        .clip(RoundedCornerShape(8.dp))
                                                                        .clickable(
                                                                            role = Role.Button,
                                                                            onClickLabel = "Edit minimum balance"
                                                                        ) {
                                                                            focusManager.clearFocus()
                                                                            keyboardController?.hide()
                                                                            editingMabAccountIndex = index
                                                                        },
                                                                    contentAlignment = Alignment.CenterStart
                                                                ) {
                                                                    Surface(
                                                                        shape = RoundedCornerShape(6.dp),
                                                                        color = when {
                                                                            isMabShortfall -> Error100
                                                                            currentMinBal > 0.0 -> Primary50
                                                                            else -> CanvasLight
                                                                        },
                                                                        border = BorderStroke(
                                                                            0.5.dp,
                                                                            when {
                                                                                isMabShortfall -> Error500.copy(alpha = 0.4f)
                                                                                currentMinBal > 0.0 -> Primary200
                                                                                else -> BorderLight
                                                                            }
                                                                        )
                                                                    ) {
                                                                        Row(
                                                                            verticalAlignment = Alignment.CenterVertically,
                                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                                                        ) {
                                                                            Text(
                                                                                text = mabDisplay,
                                                                                fontSize = 8.5.sp,
                                                                                fontWeight = FontWeight.Bold,
                                                                                color = when {
                                                                                    isMabShortfall -> Error700
                                                                                    currentMinBal > 0.0 -> AccentPurple
                                                                                    else -> TextMuted
                                                                                },
                                                                                maxLines = 1,
                                                                                softWrap = false,
                                                                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }

                                                Surface(
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .widthIn(min = 118.dp, max = 152.dp),
                                                    shape = RoundedCornerShape(24.dp),
                                                    color = CanvasLight,
                                                    border = BorderStroke(0.8.dp, BorderLight)
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .padding(start = 10.dp, end = 2.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(
                                                            text = selectedCountry.currencySymbol,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = TextMuted
                                                        )

                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .padding(horizontal = 4.dp),
                                                            contentAlignment = Alignment.CenterEnd
                                                        ) {
                                                            if (account.initialBalanceText.isEmpty()) {
                                                                Text(
                                                                    text = "0",
                                                                    fontSize = 13.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = TextMuted,
                                                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                                )
                                                            }
                                                            BasicTextField(
                                                                value = account.initialBalanceText,
                                                                onValueChange = { newVal ->
                                                                    onUpdateAccountBalance(index, sanitizeDecimalInput(newVal))
                                                                },
                                                                singleLine = true,
                                                                textStyle = TextStyle(
                                                                    fontSize = 13.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = TextDark,
                                                                    textAlign = TextAlign.End,
                                                                    fontFeatureSettings = "tnum"
                                                                ),
                                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                                cursorBrush = SolidColor(AccentPurple),
                                                                modifier = Modifier.fillMaxWidth()
                                                            )
                                                        }

                                                        if (canDelete) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(48.dp)
                                                                    .clip(CircleShape)
                                                                    .clickable(
                                                                        role = Role.Button,
                                                                        onClickLabel = "Remove ${account.name}"
                                                                    ) {
                                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                        onRemoveAccount(index)
                                                                    },
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Default.Close,
                                                                    contentDescription = "Remove Bank",
                                                                    tint = TextMuted,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                            }
                                                        } else {
                                                            Box(
                                                                modifier = Modifier.size(36.dp),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Outlined.Lock,
                                                                    contentDescription = "Locked Tier",
                                                                    tint = TextMuted.copy(alpha = 0.5f),
                                                                    modifier = Modifier.size(13.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (selectedStrategy == "SIMPLE" && accounts.count { it.defaultType != "Cash" } < 3) {
                                        TextButton(
                                            onClick = onAddAccount,
                                            modifier = Modifier
                                                .align(Alignment.End)
                                                .heightIn(min = 48.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Add Bank", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = AccentPurple)
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Info,
                                        contentDescription = null,
                                        tint = AccentPurple.copy(alpha = 0.8f),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Tip: Tap the 'MAB' badge to customize non-maintenance penalty limits per bank.",
                                        fontSize = 10.sp,
                                        color = TextMuted,
                                        lineHeight = 13.sp
                                    )
                                }
                            }
                        }

                        GatewayStage.COMMITMENTS -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Recurring Cash Flow",
                                    fontSize = if (isImeVisible) 19.sp else 22.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextDark,
                                    textAlign = TextAlign.Center,
                                    letterSpacing = (-0.5).sp
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "Seed monthly income, essential expenses & asset transfers",
                                    fontSize = 12.sp,
                                    color = TextMuted,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 46.dp),
                                    shape = RoundedCornerShape(23.dp),
                                    color = CardWhite,
                                    border = BorderStroke(1.dp, BorderLight.copy(alpha = 0.9f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(Success700)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Column(verticalArrangement = Arrangement.Center) {
                                                Text("Inflow", fontSize = 10.sp, fontWeight = FontWeight.Medium, color = TextMuted, lineHeight = 12.sp)
                                                Text(
                                                    text = "${selectedCountry.currencySymbol} ${String.format(Locale.US, "%,.0f", totalIncome)}",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Success700,
                                                    lineHeight = 13.sp,
                                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                )
                                            }
                                        }

                                        Box(modifier = Modifier.width(1.dp).height(18.dp).background(BorderLight))

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(Error700)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Column(verticalArrangement = Arrangement.Center) {
                                                Text("Outflow", fontSize = 10.sp, fontWeight = FontWeight.Medium, color = TextMuted, lineHeight = 12.sp)
                                                Text(
                                                    text = "${selectedCountry.currencySymbol} ${String.format(Locale.US, "%,.0f", totalExpenses)}",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Error700,
                                                    lineHeight = 13.sp,
                                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                )
                                            }
                                        }

                                        Box(modifier = Modifier.width(1.dp).height(18.dp).background(BorderLight))

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(SoftTeal)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Column(verticalArrangement = Arrangement.Center) {
                                                Text("Assets", fontSize = 10.sp, fontWeight = FontWeight.Medium, color = TextMuted, lineHeight = 12.sp)
                                                Text(
                                                    text = "${selectedCountry.currencySymbol} ${String.format(Locale.US, "%,.0f", totalAssets)}",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = SoftTeal,
                                                    lineHeight = 13.sp,
                                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    commitments.forEachIndexed { index, item ->
                                        val isSelected = item.isSelected
                                        val typeColor = when (item.type) {
                                            TransactionType.INCOME -> Success700
                                            TransactionType.EXPENSE -> Error700
                                            TransactionType.ASSET -> SoftTeal
                                            else -> TextDark
                                        }
                                        val typeBg = when (item.type) {
                                            TransactionType.INCOME -> Success100
                                            TransactionType.EXPENSE -> Error100
                                            TransactionType.ASSET -> SoftTealLight
                                            else -> CanvasLight
                                        }

                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 54.dp)
                                                .graphicsLayer { alpha = if (isSelected) 1f else 0.45f },
                                            shape = RoundedCornerShape(27.dp),
                                            color = CardWhite,
                                            border = BorderStroke(1.dp, if (isSelected) BorderLight.copy(alpha = 0.9f) else BorderLight.copy(alpha = 0.4f))
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clickable {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            onToggleCommitment(index)
                                                        }
                                                        .padding(end = 6.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                                        contentDescription = "Toggle",
                                                        tint = if (isSelected) AccentPurple else BorderLight,
                                                        modifier = Modifier.size(20.dp)
                                                    )

                                                    Spacer(modifier = Modifier.width(8.dp))

                                                    Surface(
                                                        modifier = Modifier.size(30.dp),
                                                        shape = CircleShape,
                                                        color = CanvasLight
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                imageVector = when (item.subcategoryName) {
                                                                    "Rent & Housing", "PG Rent" -> Icons.Default.Home
                                                                    "Credit Cards & EMI" -> Icons.Default.CreditCard
                                                                    "Mutual Funds (MF)" -> Icons.Default.TrendingUp
                                                                    "Emergency Fund" -> Icons.Default.Shield
                                                                    "Base Salary (Pay Slip)" -> Icons.Default.Payments
                                                                    else -> Icons.Default.AccountBalance
                                                                },
                                                                contentDescription = null,
                                                                tint = typeColor,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    }

                                                    Spacer(modifier = Modifier.width(8.dp))

                                                    Column(verticalArrangement = Arrangement.Center) {
                                                        Text(
                                                            text = item.title,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = TextDark,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Surface(
                                                            shape = RoundedCornerShape(4.dp),
                                                            color = typeBg
                                                        ) {
                                                            Text(
                                                                text = item.type.name,
                                                                fontSize = 8.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = typeColor,
                                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                    }
                                                }

                                                Surface(
                                                    modifier = Modifier
                                                        .heightIn(min = 46.dp)
                                                        .widthIn(min = 115.dp, max = 148.dp),
                                                    shape = RoundedCornerShape(23.dp),
                                                    color = CanvasLight,
                                                    border = BorderStroke(0.8.dp, BorderLight)
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(
                                                            text = selectedCountry.currencySymbol,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = TextMuted
                                                        )

                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .padding(horizontal = 4.dp),
                                                            contentAlignment = Alignment.CenterEnd
                                                        ) {
                                                            if (item.amountText.isEmpty()) {
                                                                Text(
                                                                    text = "0",
                                                                    fontSize = 13.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = TextMuted,
                                                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                                )
                                                            }
                                                            BasicTextField(
                                                                value = item.amountText,
                                                                onValueChange = { newVal ->
                                                                    onUpdateCommitmentAmount(index, sanitizeDecimalInput(newVal))
                                                                },
                                                                singleLine = true,
                                                                textStyle = TextStyle(
                                                                    fontSize = 13.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = TextDark,
                                                                    textAlign = TextAlign.End,
                                                                    fontFeatureSettings = "tnum"
                                                                ),
                                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                                cursorBrush = SolidColor(AccentPurple),
                                                                modifier = Modifier.fillMaxWidth()
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Info,
                                        contentDescription = null,
                                        tint = AccentPurple.copy(alpha = 0.8f),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Note: Due days, frequencies & custom categories can be fine-tuned later in Vault Rules.",
                                        fontSize = 10.sp,
                                        color = TextMuted,
                                        lineHeight = 13.sp
                                    )
                                }
                            }
                        }

                        GatewayStage.PRE_MYFIN -> {
                            val curr = selectedCountry.currencySymbol
                            val debtRemainingTotal = initialDebts.sumOf { (it.totalPrincipal - it.manualPaidOffset).coerceAtLeast(0.0) }
                            val invTotal = initialInvestments.sumOf { if (it.currentValuation > 0.0) it.currentValuation else it.openingInvestedAmount }
                            val friendLoanVal = friendLoansReceivableText.toDoubleOrNull() ?: 0.0

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Pre-MyFin Balances (Optional)",
                                        fontSize = if (isImeVisible) 18.sp else 20.sp,
                                        fontWeight = FontWeight.Black,
                                        color = TextDark,
                                        textAlign = TextAlign.Center,
                                        letterSpacing = (-0.5).sp
                                    )
                                    if (!isImeVisible) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Carryover work float, friend loans, active EMIs & holdings",
                                            fontSize = 11.sp,
                                            color = TextMuted,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }

                                // 1. Corporate Float
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = CardWhite,
                                    border = BorderStroke(0.9.dp, BorderLight.copy(alpha = 0.9f))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Corporate Travel / Expense Float", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                            Icon(Icons.Default.Work, contentDescription = null, tint = Warning700, modifier = Modifier.size(16.dp))
                                        }
                                        CorporateFloatSelectorBlock(
                                            selectedFloatMode = corporateFloatMode,
                                            amountText = corporateFloatAmountText,
                                            currencySymbol = curr,
                                            onModeChange = onCorporateModeChange,
                                            onAmountChange = onCorporateAmountChange
                                        )
                                    }
                                }

                                // 2. Friends Loans Receivable
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = CardWhite,
                                    border = BorderStroke(0.9.dp, BorderLight.copy(alpha = 0.9f))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Money Friends Owe You", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                            if (friendLoanVal > 0.0) {
                                                Text(
                                                    "+$curr${String.format(Locale.US, "%,.0f", friendLoanVal)}",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = SoftTeal,
                                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                )
                                            }
                                        }
                                        OutlinedTextField(
                                            value = friendLoansReceivableText,
                                            onValueChange = { onFriendLoansChange(sanitizeDecimalInput(it)) },
                                            label = { Text("Pre-MyFin Friend Loans ($curr)", maxLines = 1) },
                                            placeholder = { Text("0 if none") },
                                            singleLine = true,
                                            textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            shape = AppShapes.inputField,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }

                                // 3. Active Debts / Credit Cards / EMIs
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = CardWhite,
                                    border = BorderStroke(0.9.dp, BorderLight.copy(alpha = 0.9f))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Existing Debts & EMIs", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                                Text(
                                                    text = if (debtRemainingTotal > 0.0) "Owed: $curr${String.format(Locale.US, "%,.0f", debtRemainingTotal)}" else "Credit cards, loans, borrowings",
                                                    fontSize = 10.5.sp,
                                                    color = if (debtRemainingTotal > 0.0) Error700 else TextMuted,
                                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    editingDraftDebt = null
                                                    showDraftDebtDialog = true
                                                },
                                                shape = AppShapes.pill,
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("+ Add Debt", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PrimaryAccent)
                                            }
                                        }
                                        initialDebts.forEach { d ->
                                            val rem = (d.totalPrincipal - d.manualPaidOffset).coerceAtLeast(0.0)
                                            SwipeEditDeleteContainer(
                                                shape = RoundedCornerShape(10.dp),
                                                onSwipeEdit = {
                                                    editingDraftDebt = d
                                                    showDraftDebtDialog = true
                                                },
                                                onSwipeDelete = { onDeleteDebt(d) }
                                            ) {
                                                Surface(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable {
                                                            editingDraftDebt = d
                                                            showDraftDebtDialog = true
                                                        },
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = CanvasLight,
                                                    border = BorderStroke(0.6.dp, BorderLight)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(d.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                                            val sub = listOfNotNull(
                                                                d.debtType.takeIf { it.isNotBlank() },
                                                                d.linkedSubcategory?.takeIf { it.isNotBlank() }?.let { "Live Sync: $it" } ?: "Pre-MyFin / Manual"
                                                            ).joinToString(" • ")
                                                            Text(sub, fontSize = 10.sp, color = TextMuted)
                                                        }
                                                        Text(
                                                            "$curr${String.format(Locale.US, "%,.0f", rem)}",
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Error700,
                                                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // 4. Existing Investments (Optional)
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    color = CardWhite,
                                    border = BorderStroke(0.9.dp, BorderLight.copy(alpha = 0.9f))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Existing Investments", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                                Text(
                                                    text = if (invTotal > 0.0) "Portfolio: $curr${String.format(Locale.US, "%,.0f", invTotal)}" else "MF, Stocks, FD, Gold (Optional)",
                                                    fontSize = 10.5.sp,
                                                    color = if (invTotal > 0.0) SoftTeal else TextMuted,
                                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    editingDraftInvestment = null
                                                    showDraftInvestmentDialog = true
                                                },
                                                shape = AppShapes.pill,
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("+ Add Asset", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SoftTeal)
                                            }
                                        }
                                        initialInvestments.forEach { inv ->
                                            val valAmt = if (inv.currentValuation > 0.0) inv.currentValuation else inv.openingInvestedAmount
                                            SwipeEditDeleteContainer(
                                                shape = RoundedCornerShape(10.dp),
                                                onSwipeEdit = {
                                                    editingDraftInvestment = inv
                                                    showDraftInvestmentDialog = true
                                                },
                                                onSwipeDelete = { onDeleteInvestment(inv) }
                                            ) {
                                                Surface(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable {
                                                            editingDraftInvestment = inv
                                                            showDraftInvestmentDialog = true
                                                        },
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = CanvasLight,
                                                    border = BorderStroke(0.6.dp, BorderLight)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(inv.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                                            val sub = listOfNotNull(
                                                                inv.assetClass.takeIf { it.isNotBlank() },
                                                                inv.linkedSubcategory?.takeIf { it.isNotBlank() }?.let { "SIP: $it" } ?: "Pre-MyFin"
                                                            ).joinToString(" • ")
                                                            Text(sub, fontSize = 10.sp, color = TextMuted)
                                                        }
                                                        Text(
                                                            "$curr${String.format(Locale.US, "%,.0f", valAmt)}",
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = SoftTeal,
                                                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Text(
                                    text = "Swipe right to edit or left to delete items • Update anytime from Settings.",
                                    fontSize = 10.5.sp,
                                    color = TextMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (isImeVisible) 10.dp else 16.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            when (currentStage) {
                                GatewayStage.CAROUSEL -> {
                                    currentStage = GatewayStage.IDENTITY
                                }
                                GatewayStage.IDENTITY -> {
                                    val clean = sanitizeDobDigits(rawDobDigits)
                                    val day = if (clean.length >= 2) clean.substring(0, 2).toIntOrNull() ?: 0 else 0
                                    val month = if (clean.length >= 4) clean.substring(2, 4).toIntOrNull() ?: 0 else 0
                                    val year = if (clean.length == 8) clean.substring(4, 8).toIntOrNull() ?: 0 else 0
                                    val trimmedEmail = emailAddress.trim()

                                    if (displayName.trim().isEmpty()) {
                                        Toast.makeText(context, "Please enter your username", Toast.LENGTH_SHORT).show()
                                    } else if (trimmedEmail.isNotEmpty() && !Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches()) {
                                        Toast.makeText(context, "Please enter a valid email address or leave it blank", Toast.LENGTH_SHORT).show()
                                    } else if (clean.length < 8 || !SecurityManager.isValidCalendarDate(day, month, year)) {
                                        Toast.makeText(context, "Enter a valid past calendar date (DDMMYYYY) for recovery", Toast.LENGTH_SHORT).show()
                                    } else {
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        currentStage = GatewayStage.SECURITY
                                    }
                                }
                                GatewayStage.SECURITY -> {
                                    if (masterPin.trim().length < 4) {
                                        Toast.makeText(context, "PIN must be between 4 and 6 numeric digits", Toast.LENGTH_SHORT).show()
                                    } else if (confirmPin != masterPin) {
                                        Toast.makeText(context, "PINs do not match. Please re-enter.", Toast.LENGTH_SHORT).show()
                                    } else {
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        currentStage = GatewayStage.STRATEGY
                                    }
                                }
                                GatewayStage.STRATEGY -> {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    strategyDetailTarget = selectedStrategy
                                }
                                GatewayStage.ACCOUNTS -> {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    currentStage = GatewayStage.COMMITMENTS
                                }
                                GatewayStage.COMMITMENTS -> {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    currentStage = GatewayStage.PRE_MYFIN
                                }
                                GatewayStage.PRE_MYFIN -> {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    onProceedToNextStep()
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth(primaryButtonWidthFraction)
                            .heightIn(min = 52.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                    ) {
                        AnimatedContent(
                            targetState = currentStage,
                            transitionSpec = {
                                fadeIn(tween(250)).togetherWith(fadeOut(tween(250)))
                            },
                            label = "primaryButtonText"
                        ) { stage ->
                            Text(
                                text = when (stage) {
                                    GatewayStage.CAROUSEL -> "Get Started"
                                    GatewayStage.IDENTITY -> "Register Vault"
                                    GatewayStage.SECURITY -> "Lock Vault"
                                    GatewayStage.STRATEGY -> "Set Strategy"
                                    GatewayStage.ACCOUNTS -> "Save & Continue"
                                    GatewayStage.COMMITMENTS -> "Next: Prior Data"
                                    GatewayStage.PRE_MYFIN -> "Seal & Lock"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                                color = contrastOnColor(Primary600)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = currentStage == GatewayStage.CAROUSEL || currentStage == GatewayStage.IDENTITY,
                        enter = fadeIn(tween(300)) + expandVertically(tween(300)),
                        exit = fadeOut(tween(300)) + shrinkVertically(tween(300))
                    ) {
                        OutlinedButton(
                            onClick = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                showRestoreConfirmationSheet = true
                            },
                            modifier = Modifier
                                .fillMaxWidth(restoreButtonWidthFraction)
                                .heightIn(min = restoreButtonHeight),
                            shape = AppShapes.pill,
                            border = BorderStroke(1.dp, BorderLight.copy(alpha = 0.9f)),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = CardWhite),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            Text(
                                text = "Restore Vault",
                                fontWeight = if (currentStage == GatewayStage.IDENTITY) FontWeight.SemiBold else FontWeight.Bold,
                                fontSize = if (currentStage == GatewayStage.IDENTITY) 13.sp else 14.5.sp,
                                color = TextDark,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

        editingMabAccountIndex?.let { accIdx ->
            val targetAccount = accounts.getOrNull(accIdx)
            if (targetAccount != null) {
                var customMabText by remember(targetAccount) { mutableStateOf(targetAccount.minBalanceText) }
                val presets = listOf("0", "2000", "3000", "5000", "10000", "25000")

                AppModalBottomSheet(
                    onDismissRequest = { editingMabAccountIndex = null },
                    sheetState = mabSheetState,
                    cornerRadius = 26.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 24.dp)
                            .padding(bottom = 28.dp, top = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                modifier = Modifier.size(38.dp),
                                shape = CircleShape,
                                color = Primary50
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Shield, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(20.dp))
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Minimum Balance (MAB)",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextDark
                                )
                                Text(
                                    text = "Protected floor for ${targetAccount.name}",
                                    fontSize = 11.5.sp,
                                    color = TextMuted
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Quick Presets",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextMuted
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            presets.forEach { preset ->
                                val isSel = customMabText.toDoubleOrNull() == preset.toDoubleOrNull()
                                val label = if (preset == "0") "Zero" else "${selectedCountry.currencySymbol}${if (preset.length > 3) "${preset.dropLast(3)}k" else preset}"
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(role = Role.Button) { customMabText = preset },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSel) Primary50 else CanvasLight,
                                        border = BorderStroke(0.8.dp, if (isSel) AccentPurple else BorderLight)
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 11.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSel) PrimaryTextOnSoft else TextDark,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        OutlinedTextField(
                            value = customMabText,
                            onValueChange = { customMabText = sanitizeDecimalInput(it) },
                            label = { Text("Custom MAB (${selectedCountry.currencySymbol})", fontSize = 12.sp) },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextDark, fontFeatureSettings = "tnum"),
                            shape = AppShapes.inputField,
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AccentPurple,
                                unfocusedBorderColor = BorderLight
                            )
                        )

                        Spacer(modifier = Modifier.height(18.dp))

                        Button(
                            onClick = {
                                onUpdateAccountMinBalance(accIdx, customMabText.ifBlank { "0" })
                                editingMabAccountIndex = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = AppShapes.pill,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AccentPurple,
                                contentColor = contrastOnColor(AccentPurple)
                            )
                        ) {
                            Text("Set Minimum Balance", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                        }
                    }
                }
            }
        }

        strategyDetailTarget?.let { target ->
            AppModalBottomSheet(
                onDismissRequest = { strategyDetailTarget = null },
                sheetState = strategySheetState,
                cornerRadius = 26.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 32.dp, top = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        modifier = Modifier.size(60.dp),
                        shape = CircleShape,
                        color = Primary50,
                        border = BorderStroke(1.dp, Primary200)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (target == "3-VAULT") Icons.Outlined.AccountBalance else Icons.Outlined.AccountBalanceWallet,
                                contentDescription = null,
                                tint = AccentPurple,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = if (target == "3-VAULT") "Smart 3-Tier Wealth Strategy" else "Simple Unified Vault",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        color = TextDark,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = if (target == "3-VAULT")
                            "Automates cash flow between daily spending, bills, and emergency reserves with zero leakage."
                        else
                            "Classic single-account ledger for all income and daily expense tracking.",
                        fontSize = 12.5.sp,
                        color = TextMuted,
                        textAlign = TextAlign.Center,
                        lineHeight = 17.sp
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    if (target == "3-VAULT") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = CanvasLight,
                            border = BorderStroke(0.8.dp, BorderLight)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CreditCard, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text("Primary Operating Vault", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                        Text("Daily liquid spending, UPI, groceries, and leisure.", fontSize = 11.sp, color = TextMuted)
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Shield, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text("Bills & Autopay Commitments", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                        Text("Ring-fenced funds for rent, EMIs, utilities & SIPs.", fontSize = 11.sp, color = TextMuted)
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Security, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text("Emergency Fortress", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                        Text("High-security untouchable reserve cushion.", fontSize = 11.sp, color = TextMuted)
                                    }
                                }
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = CanvasLight,
                            border = BorderStroke(0.8.dp, BorderLight)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text("Unified Cash Flow", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                        Text("All incoming income and expenses live in a single ledger.", fontSize = 11.sp, color = TextMuted)
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircleOutline, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text("Zero Transfer Management", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
                                        Text("No need to allocate money across separate sub-vaults.", fontSize = 11.sp, color = TextMuted)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = {
                            onStrategySelect(target)
                            strategyDetailTarget = null
                            currentStage = GatewayStage.ACCOUNTS
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                    ) {
                        Text(
                            text = if (target == "3-VAULT") "Apply 3-Tier Strategy" else "Apply Simple Strategy",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = contrastOnColor(Primary600)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    TextButton(
                        onClick = { strategyDetailTarget = null },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Cancel", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = TextMuted)
                    }
                }
            }
        }

        if (showCountryPickerSheet) {
            AppModalBottomSheet(
                onDismissRequest = { showCountryPickerSheet = false },
                sheetState = countrySheetState,
                cornerRadius = 26.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 32.dp, top = 8.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Surface(modifier = Modifier.size(38.dp), shape = CircleShape, color = Primary50) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Public, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Country & Currency", fontSize = 18.sp, fontWeight = FontWeight.Black, color = TextDark)
                            Text("Select region for local denomination formats", fontSize = 11.5.sp, color = TextMuted)
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(SupportedCountries) { item ->
                            val isSelected = selectedCountry.countryName == item.countryName
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        onCountrySelect(item)
                                        showCountryPickerSheet = false
                                    },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) Primary50 else CanvasLight,
                                border = BorderStroke(0.8.dp, if (isSelected) AccentPurple else BorderLight)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(item.flagEmoji, fontSize = 20.sp)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(item.countryName, fontSize = 13.5.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium, color = TextDark)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isSelected) AccentPurple else CardWhite,
                                        border = BorderStroke(0.6.dp, BorderLight)
                                    ) {
                                        Text(
                                            text = "${item.currencySymbol}  (${item.currencyCode})",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) contrastOnColor(AccentPurple) else TextDark,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showRestoreConfirmationSheet) {
            AppModalBottomSheet(
                onDismissRequest = { showRestoreConfirmationSheet = false },
                sheetState = restoreSheetState,
                cornerRadius = 26.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 32.dp, top = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(modifier = Modifier.size(60.dp), shape = CircleShape, color = Primary50, border = BorderStroke(1.dp, Primary200)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(30.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Restore from Local Backup", fontSize = 20.sp, fontWeight = FontWeight.Black, color = TextDark, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Import your offline encrypted snapshot to restore your accounts, budget plans, and historical records.", fontSize = 12.5.sp, color = TextMuted, textAlign = TextAlign.Center, lineHeight = 17.sp)
                    Spacer(modifier = Modifier.height(20.dp))
                    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = CanvasLight, border = BorderStroke(0.8.dp, BorderLight)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.LockReset, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Requires the Master PIN used when creating the backup.", fontSize = 11.5.sp, color = TextDark, fontWeight = FontWeight.Medium)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircleOutline, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Restores all bank accounts, taxonomies, and fixed bills.", fontSize = 11.5.sp, color = TextDark, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = {
                            showRestoreConfirmationSheet = false
                            onRestoreVault()
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                    ) {
                        Text("Choose Backup File (.json)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = contrastOnColor(Primary600))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = { showRestoreConfirmationSheet = false }, modifier = Modifier.fillMaxWidth()) {
                        Text("Cancel", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = TextMuted)
                    }
                }
            }
        }

        if (showBiometricSheet) {
            AppModalBottomSheet(
                onDismissRequest = { showBiometricSheet = false },
                sheetState = biometricSheetState,
                cornerRadius = 26.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 32.dp, top = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(modifier = Modifier.size(60.dp), shape = CircleShape, color = Primary50, border = BorderStroke(1.dp, Primary200)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Fingerprint, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(32.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Biometric Authentication", fontSize = 20.sp, fontWeight = FontWeight.Black, color = TextDark, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Unlock your offline personal ledger instantly using your device's biometric sensor (Fingerprint / Face ID).", fontSize = 12.5.sp, color = TextMuted, textAlign = TextAlign.Center, lineHeight = 17.sp)
                    Spacer(modifier = Modifier.height(18.dp))
                    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = CanvasLight, border = BorderStroke(0.8.dp, BorderLight)) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Protected by Android Hardware Keystore. Biometrics never leave your physical device.", fontSize = 11.5.sp, color = TextDark, fontWeight = FontWeight.Medium, lineHeight = 15.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = {
                            onBiometricToggle(true)
                            showBiometricSheet = false
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Primary600,
                            contentColor = contrastOnColor(Primary600)
                        )
                    ) {
                        Text("Enable Biometric Unlock", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            onBiometricToggle(false)
                            showBiometricSheet = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Keep PIN Only", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = TextMuted)
                    }
                }
            }
        }
    }

    if (showDraftDebtDialog) {
        DebtFormBottomSheet(
            initialDebt = editingDraftDebt,
            currencySymbol = selectedCountry.currencySymbol,
            onDismiss = {
                showDraftDebtDialog = false
                editingDraftDebt = null
            },
            onSave = { debt ->
                onSaveDebt(debt)
                showDraftDebtDialog = false
                editingDraftDebt = null
            },
            onDelete = if (editingDraftDebt != null) {
                { debt ->
                    onDeleteDebt(debt)
                    showDraftDebtDialog = false
                    editingDraftDebt = null
                }
            } else null
        )
    }

    if (showDraftInvestmentDialog) {
        InvestmentFormBottomSheet(
            initialInvestment = editingDraftInvestment,
            currencySymbol = selectedCountry.currencySymbol,
            onDismiss = {
                showDraftInvestmentDialog = false
                editingDraftInvestment = null
            },
            onSave = { inv ->
                onSaveInvestment(inv)
                showDraftInvestmentDialog = false
                editingDraftInvestment = null
            },
            onDelete = if (editingDraftInvestment != null) {
                { inv ->
                    onDeleteInvestment(inv)
                    showDraftInvestmentDialog = false
                    editingDraftInvestment = null
                }
            } else null
        )
    }
}
