package com.example.myfin.ui.components

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.data.CategoryEntity
import com.example.myfin.data.MerchantSuggestion
import com.example.myfin.data.SubcategoryEntity
import com.example.myfin.data.TransactionClassifier
import com.example.myfin.data.TransactionEntity
import com.example.myfin.data.TransactionType
import com.example.myfin.data.TransferSubtype
import com.example.myfin.domain.SmartContextPreset
import com.example.myfin.ui.theme.*
import com.example.myfin.ui.util.CurrencyFormatter
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionBottomSheet(
    editingTransaction: TransactionEntity? = null,
    initialDateMillis: Long? = null,
    currencySymbol: String,
    accountList: List<String>,
    masterCategories: List<CategoryEntity>,
    masterSubcategories: List<SubcategoryEntity>,
    smartPresets: List<SmartContextPreset> = emptyList(),
    onSearchMerchants: (suspend (String, TransactionType) -> List<MerchantSuggestion>)? = null,
    onDismiss: () -> Unit,
    onSave: (
        id: Long,
        title: String,
        amount: Double,
        category: String,
        subcategory: String,
        account: String,
        toAccount: String?,
        type: TransactionType,
        date: Long,
        isRecurring: Boolean,
        dueDay: Int?
    ) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val isEditing = editingTransaction != null
    val txKey = editingTransaction?.id ?: -1L
    var amountError by remember(txKey) { mutableStateOf<String?>(null) }

    var selectedType by remember(txKey) {
        mutableStateOf(editingTransaction?.type ?: TransactionType.EXPENSE)
    }

    var isCorporateInflow by remember(txKey) {
        mutableStateOf(
            editingTransaction?.let { tx ->
                tx.type == TransactionType.CORPORATE &&
                        tx.category.trim().equals("Reimbursements & Claims", ignoreCase = true)
            } ?: false
        )
    }

    var title by remember(txKey) {
        mutableStateOf(
            editingTransaction?.let { tx ->
                val cleanTitle = tx.title.trim()
                val cleanSubcat = tx.subcategory.trim()
                val isAutoTransferLabel = cleanTitle.startsWith("Vault Transfer", ignoreCase = true) ||
                        cleanTitle.startsWith("Fortress Sweep (", ignoreCase = true) ||
                        cleanTitle.startsWith("Bill Funding (", ignoreCase = true) ||
                        cleanTitle.startsWith("Cash ATM Withdrawal (", ignoreCase = true) ||
                        cleanTitle.startsWith("Vault Rebalance (", ignoreCase = true)
                when {
                    cleanTitle.isBlank() ||
                            cleanTitle.equals(cleanSubcat, ignoreCase = true) ||
                            isAutoTransferLabel -> ""
                    cleanTitle.startsWith(cleanSubcat, ignoreCase = true) -> {
                        cleanTitle.removePrefix(cleanSubcat).trim(' ', '-', ':', '(', ')')
                    }
                    else -> cleanTitle
                }
            }.orEmpty()
        )
    }

    var merchantSuggestions by remember(txKey) { mutableStateOf<List<MerchantSuggestion>>(emptyList()) }
    var suppressedSuggestionTitle by remember(txKey) { mutableStateOf<String?>(null) }

    LaunchedEffect(title, selectedType) {
        val trimmedTitle = title.trim()
        if (onSearchMerchants == null ||
            selectedType == TransactionType.TRANSFER ||
            trimmedTitle.length < 2 ||
            trimmedTitle.equals(suppressedSuggestionTitle, ignoreCase = true)
        ) {
            merchantSuggestions = emptyList()
            return@LaunchedEffect
        }
        delay(180L)
        merchantSuggestions = onSearchMerchants(trimmedTitle, selectedType)
    }

    var amountText by remember(txKey) {
        mutableStateOf(
            editingTransaction?.amount?.let {
                if (it > 0) {
                    if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
                } else ""
            }.orEmpty()
        )
    }

    var isRecurringCommitment by remember(txKey) { mutableStateOf(false) }
    var dueDayText by remember(txKey) { mutableStateOf("") }

    var selectedTransferSubtype by remember(txKey) {
        mutableStateOf(
            editingTransaction?.transferSubtype?.takeIf { it != TransferSubtype.NONE }
                ?: when (editingTransaction?.subcategory?.trim()) {
                    TransferSubtype.WEALTH_ALLOCATION.name, "Fortress Sweep" -> TransferSubtype.WEALTH_ALLOCATION
                    TransferSubtype.CASH_WITHDRAWAL.name, "Cash ATM Withdrawal" -> TransferSubtype.CASH_WITHDRAWAL
                    TransferSubtype.REBALANCE.name, "Rebalance", "Vault Rebalance" -> TransferSubtype.REBALANCE
                    else -> TransferSubtype.BILL_FUNDING
                }
        )
    }

    var selectedAccount by remember(txKey) {
        mutableStateOf(editingTransaction?.accountName ?: accountList.firstOrNull().orEmpty())
    }

    var selectedToAccount by remember(txKey) {
        mutableStateOf(
            editingTransaction?.toAccountName
                ?: accountList.firstOrNull { !it.equals(selectedAccount, ignoreCase = true) }
                ?: accountList.firstOrNull().orEmpty()
        )
    }

    LaunchedEffect(accountList) {
        if (accountList.isNotEmpty() && selectedAccount.isBlank()) {
            selectedAccount = accountList.first()
        }
        if (accountList.isNotEmpty() && (selectedToAccount.isBlank() || selectedToAccount.equals(selectedAccount, ignoreCase = true))) {
            selectedToAccount = accountList.firstOrNull { !it.equals(selectedAccount, ignoreCase = true) }
                ?: accountList.first()
        }
    }

    var selectedDateMillis by remember(txKey, initialDateMillis) {
        mutableStateOf(editingTransaction?.date ?: initialDateMillis ?: System.currentTimeMillis())
    }
    var showDatePickerDialog by remember { mutableStateOf(false) }

    val isToday = remember(selectedDateMillis) {
        val calSelected = Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
        val calNow = Calendar.getInstance()
        calSelected.get(Calendar.YEAR) == calNow.get(Calendar.YEAR) &&
                calSelected.get(Calendar.DAY_OF_YEAR) == calNow.get(Calendar.DAY_OF_YEAR)
    }

    val isYesterday = remember(selectedDateMillis) {
        val calSelected = Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
        val calYesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        calSelected.get(Calendar.YEAR) == calYesterday.get(Calendar.YEAR) &&
                calSelected.get(Calendar.DAY_OF_YEAR) == calYesterday.get(Calendar.DAY_OF_YEAR)
    }

    val formattedDateLabel = remember(selectedDateMillis, isToday, isYesterday) {
        when {
            isToday -> "Today"
            isYesterday -> "Yesterday"
            else -> SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(selectedDateMillis))
        }
    }

    var suggestionOverride by remember(txKey) { mutableStateOf<Pair<String, String>?>(null) }
    var pendingPresetApply by remember(txKey) { mutableStateOf<SmartContextPreset?>(null) }
    val visibleSmartPresets = remember(smartPresets, selectedType, isCorporateInflow) {
        smartPresets.filter { preset ->
            when (selectedType) {
                TransactionType.TRANSFER -> false
                TransactionType.CORPORATE -> {
                    preset.type == TransactionType.CORPORATE &&
                        (TransactionClassifier.REIMBURSEMENT_CATEGORIES.any { it.equals(preset.category, ignoreCase = true) } == isCorporateInflow)
                }
                else -> preset.type == selectedType
            }
        }.take(3)
    }

    val availableCategoryEntities = remember(masterCategories, selectedType, isCorporateInflow, editingTransaction, suggestionOverride) {
        val baseCats = masterCategories.filter { it.type == selectedType }
        val cats = if (selectedType == TransactionType.CORPORATE) {
            val filtered = baseCats.filter { cat ->
                val isClaimCat = cat.name.equals("Reimbursements & Claims", ignoreCase = true)
                if (isCorporateInflow) isClaimCat else !isClaimCat
            }.toMutableList()
            if (filtered.isEmpty()) {
                val fallbackName = if (isCorporateInflow) "Reimbursements & Claims" else "Work & Professional"
                filtered.add(CategoryEntity(name = fallbackName, type = TransactionType.CORPORATE))
            }
            filtered
        } else {
            baseCats.toMutableList()
        }

        if (editingTransaction != null && editingTransaction.type == selectedType && editingTransaction.category.isNotBlank()) {
            val matchesDirection = selectedType != TransactionType.CORPORATE ||
                    (editingTransaction.category.equals("Reimbursements & Claims", ignoreCase = true) == isCorporateInflow)
            if (matchesDirection && cats.none { it.name.equals(editingTransaction.category, ignoreCase = true) }) {
                cats.add(0, CategoryEntity(name = editingTransaction.category, type = selectedType, isLegacy = true))
            }
        }
        val suggestedCat = suggestionOverride?.first?.trim().orEmpty()
        if (suggestedCat.isNotBlank() && cats.none { it.name.equals(suggestedCat, ignoreCase = true) }) {
            cats.add(0, CategoryEntity(name = suggestedCat, type = selectedType, isLegacy = true))
        }
        cats
    }

    var selectedCategory by remember(txKey, selectedType) {
        val initialMatch = if (editingTransaction != null && editingTransaction.type == selectedType && editingTransaction.category.isNotBlank()) {
            availableCategoryEntities.firstOrNull { it.name.equals(editingTransaction.category, ignoreCase = true) }?.name
                ?: editingTransaction.category
        } else null
        mutableStateOf(initialMatch ?: availableCategoryEntities.firstOrNull()?.name ?: "General")
    }

    LaunchedEffect(selectedType, isCorporateInflow, availableCategoryEntities) {
        if (selectedType != TransactionType.TRANSFER && availableCategoryEntities.isNotEmpty()) {
            val matchesExisting = availableCategoryEntities.any {
                it.name.equals(selectedCategory, ignoreCase = true)
            }
            if (!matchesExisting) {
                selectedCategory = availableCategoryEntities.first().name
            }
        }
    }

    val availableSubcategoryEntities = remember(masterSubcategories, selectedCategory, selectedType, editingTransaction, suggestionOverride) {
        val subs = masterSubcategories.filter {
            it.parentCategory.equals(selectedCategory, ignoreCase = true) && it.type == selectedType
        }.toMutableList()

        if (editingTransaction != null && editingTransaction.type == selectedType &&
            editingTransaction.category.equals(selectedCategory, ignoreCase = true) && editingTransaction.subcategory.isNotBlank()
        ) {
            if (subs.none { it.name.equals(editingTransaction.subcategory, ignoreCase = true) }) {
                subs.add(0, SubcategoryEntity(parentCategory = selectedCategory, name = editingTransaction.subcategory, type = selectedType, isLegacy = true))
            }
        }
        val sug = suggestionOverride
        if (sug != null && sug.first.equals(selectedCategory, ignoreCase = true) && sug.second.isNotBlank()) {
            if (subs.none { it.name.equals(sug.second, ignoreCase = true) }) {
                subs.add(0, SubcategoryEntity(parentCategory = selectedCategory, name = sug.second, type = selectedType, isLegacy = true))
            }
        }
        if (subs.isEmpty()) {
            subs.add(SubcategoryEntity(parentCategory = selectedCategory, name = "General", type = selectedType))
        }
        subs
    }

    var selectedSubcategory by remember(txKey, selectedCategory, selectedType) {
        val initialSubMatch = if (
            editingTransaction != null &&
            editingTransaction.type == selectedType &&
            editingTransaction.category.equals(selectedCategory, ignoreCase = true) &&
            editingTransaction.subcategory.isNotBlank()
        ) {
            availableSubcategoryEntities.firstOrNull { it.name.equals(editingTransaction.subcategory, ignoreCase = true) }?.name
                ?: editingTransaction.subcategory
        } else null
        mutableStateOf(initialSubMatch ?: availableSubcategoryEntities.firstOrNull()?.name ?: "General")
    }

    LaunchedEffect(availableSubcategoryEntities) {
        if (availableSubcategoryEntities.isNotEmpty()) {
            val matchesExisting = availableSubcategoryEntities.any {
                it.name.equals(selectedSubcategory, ignoreCase = true)
            }
            if (!matchesExisting) {
                selectedSubcategory = availableSubcategoryEntities.first().name
            }
        }
    }

    LaunchedEffect(
        pendingPresetApply,
        selectedType,
        isCorporateInflow,
        availableCategoryEntities,
        availableSubcategoryEntities
    ) {
        val preset = pendingPresetApply ?: return@LaunchedEffect
        if (selectedType == preset.type) {
            val catMatch = availableCategoryEntities
                .firstOrNull { it.name.equals(preset.category, ignoreCase = true) }
                ?.name ?: preset.category
            if (!selectedCategory.equals(catMatch, ignoreCase = true)) {
                selectedCategory = catMatch
                return@LaunchedEffect
            }
            val subMatch = availableSubcategoryEntities
                .firstOrNull { it.name.equals(preset.subcategory, ignoreCase = true) }
                ?.name ?: preset.subcategory
            selectedSubcategory = subMatch
            pendingPresetApply = null
        }
    }

    val categoryListState = rememberLazyListState()
    val subcategoryListState = rememberLazyListState()
    val accountListState = rememberLazyListState()

    LaunchedEffect(selectedCategory, availableCategoryEntities) {
        val idx = availableCategoryEntities.indexOfFirst { it.name.equals(selectedCategory, ignoreCase = true) }
        if (idx >= 0) categoryListState.animateScrollToItem(idx)
    }

    LaunchedEffect(selectedSubcategory, availableSubcategoryEntities) {
        val idx = availableSubcategoryEntities.indexOfFirst { it.name.equals(selectedSubcategory, ignoreCase = true) }
        if (idx >= 0) subcategoryListState.animateScrollToItem(idx)
    }

    LaunchedEffect(selectedAccount, accountList) {
        val idx = accountList.indexOfFirst { it.equals(selectedAccount, ignoreCase = true) }
        if (idx >= 0) accountListState.animateScrollToItem(idx)
    }

    val isSelectedCategoryLegacy = remember(availableCategoryEntities, selectedCategory) {
        availableCategoryEntities.find { it.name.equals(selectedCategory, ignoreCase = true) }?.isLegacy == true
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val hasMultipleAccounts = accountList.size >= 2
    val isSelfTransfer = selectedType == TransactionType.TRANSFER &&
            selectedAccount.isNotBlank() &&
            selectedToAccount.isNotBlank() &&
            selectedAccount.equals(selectedToAccount, ignoreCase = true)
    val isInputValid = parsedAmount > 0.0 &&
            selectedAccount.isNotBlank() &&
            (selectedType != TransactionType.TRANSFER || (hasMultipleAccounts && selectedToAccount.isNotBlank())) &&
            !isSelfTransfer

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 24.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 2.dp, bottom = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isEditing) "Edit Transaction" else "Add New Entry",
                    fontWeight = FontWeight.Black,
                    fontSize = 17.sp,
                    color = TextDark
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Close",
                            onClick = onDismiss
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier.size(32.dp),
                        shape = CircleShape,
                        color = CardWhite,
                        border = BorderStroke(0.8.dp, BorderLight)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = TextDark,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 5-Way Segment Switcher
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.panel,
                color = if (AppThemeState.isPitchBlack) CanvasLight else Neutral100,
                border = BorderStroke(0.6.dp, BorderLight.copy(alpha = 0.85f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf(
                        TransactionType.EXPENSE to "Expense",
                        TransactionType.INCOME to "Income",
                        TransactionType.ASSET to "Asset",
                        TransactionType.CORPORATE to "Corporate",
                        TransactionType.TRANSFER to "Transfer"
                    ).forEach { (type, label) ->
                        val isSelected = selectedType == type
                        Box(
                            modifier = Modifier
                                .widthIn(min = 66.dp)
                                .heightIn(min = 48.dp)
                                .clip(AppShapes.pill)
                                .background(
                                    if (isSelected) (if (AppThemeState.isPitchBlack) PopupSurface else CardWhite)
                                    else Color.Transparent
                                )
                                .semantics { selected = isSelected }
                                .clickable(role = Role.Tab) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    pendingPresetApply = null
                                    suggestionOverride = null
                                    selectedType = type
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 11.sp,
                                color = if (isSelected) {
                                    when (type) {
                                        TransactionType.EXPENSE -> Error500
                                        TransactionType.INCOME -> Success500
                                        TransactionType.ASSET -> SoftTeal
                                        TransactionType.CORPORATE -> Warning700
                                        TransactionType.TRANSFER -> TransferTextOnSoft
                                    }
                                } else TextMuted,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Explicit 2-Way Direction Toggle for Corporate Entries
            AnimatedVisibility(visible = selectedType == TransactionType.CORPORATE) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(AppShapes.pill)
                                .clickable { isCorporateInflow = false },
                            shape = AppShapes.pill,
                            color = if (!isCorporateInflow) Warning100 else CardWhite,
                            border = BorderStroke(
                                width = if (!isCorporateInflow) 1.2.dp else 0.8.dp,
                                color = if (!isCorporateInflow) Warning500 else BorderLight
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(if (!isCorporateInflow) Warning500 else BorderLight.copy(alpha = 0.7f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.NorthEast,
                                        contentDescription = null,
                                        tint = if (!isCorporateInflow) contrastOnColor(Warning500) else TextMuted,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(7.dp))
                                Column {
                                    Text(
                                        text = "Paid for Work",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (!isCorporateInflow) Warning700 else TextDark,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "Company owes you",
                                        fontSize = 9.sp,
                                        color = if (!isCorporateInflow) Warning700.copy(alpha = 0.85f) else TextMuted,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(AppShapes.pill)
                                .clickable { isCorporateInflow = true },
                            shape = AppShapes.pill,
                            color = if (isCorporateInflow) Success100 else CardWhite,
                            border = BorderStroke(
                                width = if (isCorporateInflow) 1.2.dp else 0.8.dp,
                                color = if (isCorporateInflow) Success500 else BorderLight
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(if (isCorporateInflow) Success500 else BorderLight.copy(alpha = 0.7f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SouthWest,
                                        contentDescription = null,
                                        tint = if (isCorporateInflow) contrastOnColor(Success500) else TextMuted,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(7.dp))
                                Column {
                                    Text(
                                        text = "From Company",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isCorporateInflow) Success700 else TextDark,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "Claim or advance",
                                        fontSize = 9.sp,
                                        color = if (isCorporateInflow) Success700.copy(alpha = 0.85f) else TextMuted,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isCorporateInflow) {
                            "Credits your bank vault • Excluded from personal income"
                        } else {
                            "Deducts from your bank vault • Excluded from personal expenses"
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isCorporateInflow) Success700 else Warning700
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = amountText,
                onValueChange = { input ->
                    val filtered = input.filter { it.isDigit() || it == '.' }
                    val parts = filtered.split('.')
                    amountText = if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
                    amountError = null
                },
                label = { Text("Amount ($currencySymbol)", fontSize = 12.sp) },
                isError = amountError != null,
                supportingText = amountError?.let { msg -> { Text(msg, color = Error700, fontSize = 11.sp) } },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                ),
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.inputField,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CardWhite,
                    unfocusedContainerColor = CardWhite,
                    focusedBorderColor = Primary600,
                    unfocusedBorderColor = BorderLight,
                    errorBorderColor = Error700
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = title,
                onValueChange = {
                    suppressedSuggestionTitle = null
                    title = it
                },
                label = { Text(if (selectedType == TransactionType.TRANSFER) "Transfer Note (Optional)" else "Note / Merchant (Optional)", fontSize = 12.sp) },
                placeholder = {
                    Text(
                        when {
                            selectedType == TransactionType.TRANSFER -> "e.g., Emergency Reserve"
                            selectedType == TransactionType.CORPORATE && isCorporateInflow -> "e.g., Nov Travel Claim, Site Advance"
                            selectedType == TransactionType.CORPORATE -> "e.g., Flight Ticket, Site Hotel, Courier"
                            else -> selectedSubcategory.ifBlank { "e.g., Groceries, Fuel, Coffee" }
                        },
                        fontSize = 12.sp
                    )
                },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = { focusManager.clearFocus() }
                ),
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.inputField,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CardWhite,
                    unfocusedContainerColor = CardWhite,
                    focusedBorderColor = Primary600,
                    unfocusedBorderColor = BorderLight
                )
            )

            // Smart Merchant & Subcategory Auto-Fill Suggestions
            AnimatedVisibility(visible = merchantSuggestions.isNotEmpty()) {
                Column(modifier = Modifier.padding(top = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = PrimaryTextOnSoft,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Quick Auto-Fill",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryTextOnSoft
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(merchantSuggestions) { suggestion ->
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(AppShapes.chip)
                                    .clickable(role = Role.Button) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        suppressedSuggestionTitle = suggestion.title.trim()
                                        title = suggestion.title
                                        if (selectedType == TransactionType.CORPORATE) {
                                            isCorporateInflow = TransactionClassifier.REIMBURSEMENT_CATEGORIES.any {
                                                it.equals(suggestion.category, ignoreCase = true)
                                            }
                                        }
                                        suggestionOverride = suggestion.category to suggestion.subcategory
                                        selectedCategory = suggestion.category
                                        selectedSubcategory = suggestion.subcategory
                                        if (accountList.any { it.equals(suggestion.accountName, ignoreCase = true) }) {
                                            selectedAccount = suggestion.accountName
                                        }
                                        merchantSuggestions = emptyList()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = AppShapes.chip,
                                    color = Primary50,
                                    border = BorderStroke(0.7.dp, Primary200)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = suggestion.title,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryTextOnSoft,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "${suggestion.subcategory} • ${suggestion.accountName}",
                                            fontSize = 10.sp,
                                            color = TextMuted,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!isEditing && visibleSmartPresets.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = PrimaryAccent,
                            modifier = Modifier.size(13.dp)
                        )
                        val typeFocusLabel = when {
                            selectedType == TransactionType.CORPORATE && isCorporateInflow -> "Corporate Claims"
                            selectedType == TransactionType.CORPORATE -> "Corporate Outlays"
                            else -> selectedType.name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() }
                        }
                        Text(
                            text = "2-Second Smart Presets ($typeFocusLabel)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextMuted
                        )
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(visibleSmartPresets, key = { it.id }) { preset ->
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(AppShapes.pill)
                                    .clickable(role = Role.Button) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        suppressedSuggestionTitle = preset.title.trim()
                                        merchantSuggestions = emptyList()
                                        selectedType = preset.type
                                        if (preset.type == TransactionType.CORPORATE) {
                                            isCorporateInflow = TransactionClassifier.REIMBURSEMENT_CATEGORIES.any {
                                                it.equals(preset.category, ignoreCase = true)
                                            }
                                        }
                                        title = preset.title
                                        amountText = if (preset.suggestedAmount > 0.0) {
                                            if (preset.suggestedAmount % 1.0 == 0.0) preset.suggestedAmount.toLong().toString()
                                            else preset.suggestedAmount.toString()
                                        } else ""
                                        if (accountList.any { it.equals(preset.accountName, ignoreCase = true) }) {
                                            selectedAccount = accountList.first { it.equals(preset.accountName, ignoreCase = true) }
                                        }
                                        suggestionOverride = preset.category to preset.subcategory
                                        selectedCategory = preset.category
                                        selectedSubcategory = preset.subcategory
                                        pendingPresetApply = preset
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = AppShapes.pill,
                                    color = if (AppThemeState.isPitchBlack) CardWhite else Primary50,
                                    border = BorderStroke(0.9.dp, PrimaryAccent.copy(alpha = 0.45f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = preset.title,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (preset.suggestedAmount > 0.0) {
                                            Text(
                                                text = CurrencyFormatter.formatWhole(preset.suggestedAmount, currencySymbol),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = PrimaryAccent,
                                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                            )
                                        }
                                        Text(
                                            text = "• ${preset.reasonTag}",
                                            fontSize = 10.sp,
                                            color = TextMuted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Compact Transaction Date Row
            Text("Transaction Date", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
            Spacer(modifier = Modifier.height(5.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactPillChip(
                    label = "Today",
                    selected = isToday,
                    onClick = {
                        selectedDateMillis = System.currentTimeMillis()
                        if (isRecurringCommitment && dueDayText.isBlank()) {
                            dueDayText = Calendar.getInstance().get(Calendar.DAY_OF_MONTH).toString()
                        }
                    }
                )
                CompactPillChip(
                    label = "Yesterday",
                    selected = isYesterday,
                    onClick = {
                        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
                        selectedDateMillis = cal.timeInMillis
                        if (isRecurringCommitment && dueDayText.isBlank()) {
                            dueDayText = cal.get(Calendar.DAY_OF_MONTH).toString()
                        }
                    }
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(AppShapes.pill)
                        .clickable(role = Role.Button) { showDatePickerDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 34.dp),
                        shape = AppShapes.pill,
                        color = if (!isToday && !isYesterday) Primary50 else CardWhite,
                        border = BorderStroke(0.8.dp, if (!isToday && !isYesterday) Primary600 else BorderLight)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (!isToday && !isYesterday) formattedDateLabel else "Other Date",
                                fontSize = 11.sp,
                                fontWeight = if (!isToday && !isYesterday) FontWeight.Bold else FontWeight.Medium,
                                color = if (!isToday && !isYesterday) PrimaryTextOnSoft else TextDark
                            )
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = "Pick Date",
                                tint = if (!isToday && !isYesterday) PrimaryTextOnSoft else TextMuted,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }

            if (selectedType == TransactionType.TRANSFER) {
                Spacer(modifier = Modifier.height(10.dp))
                Text("Transfer Classification", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                Spacer(modifier = Modifier.height(5.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val subtypes = listOf(
                        TransferSubtype.BILL_FUNDING to "Bill Funding",
                        TransferSubtype.WEALTH_ALLOCATION to "Fortress Sweep",
                        TransferSubtype.REBALANCE to "Rebalance",
                        TransferSubtype.CASH_WITHDRAWAL to "Cash ATM"
                    )
                    items(subtypes) { (subtype, label) ->
                        CompactPillChip(
                            label = label,
                            selected = selectedTransferSubtype == subtype,
                            onClick = { selectedTransferSubtype = subtype }
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(10.dp))
                Text("Category", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                Spacer(modifier = Modifier.height(5.dp))
                LazyRow(
                    state = categoryListState,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(
                        items = if (availableCategoryEntities.isEmpty()) listOf(CategoryEntity("General", selectedType)) else availableCategoryEntities,
                        key = { "${it.name}_${it.isLegacy}" }
                    ) { catEntity ->
                        val isSelected = selectedCategory.equals(catEntity.name, ignoreCase = true)
                        CompactPillChip(
                            label = catEntity.name,
                            selected = isSelected,
                            isLegacy = catEntity.isLegacy,
                            isNew = catEntity.isNew,
                            onClick = {
                                selectedCategory = catEntity.name
                                val subs = masterSubcategories.filter {
                                    it.parentCategory.equals(catEntity.name, ignoreCase = true) && it.type == selectedType
                                }
                                selectedSubcategory = subs.firstOrNull()?.name ?: "General"
                            }
                        )
                    }
                }

                AnimatedVisibility(visible = isSelectedCategoryLegacy) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        shape = AppShapes.pill,
                        color = Warning100.copy(alpha = 0.65f),
                        border = BorderStroke(0.6.dp, Warning500.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = Warning700, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "'$selectedCategory' is a legacy category and will be retired next month.",
                                fontSize = 10.sp,
                                color = Warning700
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Subcategory", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("(Primary Identification)", fontSize = 9.5.sp, color = TextMuted.copy(alpha = 0.7f))
                }
                Spacer(modifier = Modifier.height(5.dp))
                LazyRow(
                    state = subcategoryListState,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(availableSubcategoryEntities, key = { "${it.name}_${it.isLegacy}" }) { subEntity ->
                        val isSelected = selectedSubcategory.equals(subEntity.name, ignoreCase = true)
                        CompactPillChip(
                            label = subEntity.name,
                            selected = isSelected,
                            isLegacy = subEntity.isLegacy,
                            isNew = subEntity.isNew,
                            onClick = { selectedSubcategory = subEntity.name }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = when {
                    selectedType == TransactionType.TRANSFER -> "Source Vault (From)"
                    selectedType == TransactionType.INCOME -> "Credit Vault (Received Into)"
                    selectedType == TransactionType.CORPORATE && isCorporateInflow -> "Credit Vault (Received Into)"
                    selectedType == TransactionType.CORPORATE -> "Paid From Vault"
                    else -> "Vault Account"
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = TextMuted
            )
            Spacer(modifier = Modifier.height(5.dp))
            LazyRow(
                state = accountListState,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(accountList) { acc ->
                    val isSelected = selectedAccount.equals(acc, ignoreCase = true)
                    CompactPillChip(
                        label = acc,
                        selected = isSelected,
                        onClick = {
                            selectedAccount = acc
                            if (selectedToAccount.equals(acc, ignoreCase = true)) {
                                selectedToAccount = accountList.firstOrNull { !it.equals(acc, ignoreCase = true) }.orEmpty()
                            }
                        }
                    )
                }
            }

            if (selectedType == TransactionType.TRANSFER) {
                Spacer(modifier = Modifier.height(10.dp))
                Text("Destination Vault (To)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                Spacer(modifier = Modifier.height(5.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(accountList.filter { !it.equals(selectedAccount, ignoreCase = true) }) { acc ->
                        val isSelected = selectedToAccount.equals(acc, ignoreCase = true)
                        CompactPillChip(
                            label = acc,
                            selected = isSelected,
                            selectedBg = SoftTealLight,
                            selectedText = SoftTeal,
                            selectedBorder = SoftTeal,
                            onClick = { selectedToAccount = acc }
                        )
                    }
                }

                if (!hasMultipleAccounts) {
                    Spacer(modifier = Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Warning700, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("At least 2 active accounts are required for a transfer.", fontSize = 10.sp, color = Warning700, fontWeight = FontWeight.SemiBold)
                    }
                } else if (isSelfTransfer) {
                    Spacer(modifier = Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Error500, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Source and destination vaults must be distinct.", fontSize = 10.sp, color = Error700, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (!isEditing) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = AppShapes.panel,
                    color = CardWhite,
                    border = BorderStroke(0.7.dp, BorderLight)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (selectedType == TransactionType.TRANSFER) "Set as Recurring Monthly Sweep" else "Repeat as Monthly AutoPay",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark
                                )
                                Text(
                                    text = "Creates recurring commitment and settles this month",
                                    fontSize = 10.sp,
                                    color = TextMuted
                                )
                            }
                            Switch(
                                checked = isRecurringCommitment,
                                onCheckedChange = { checked ->
                                    isRecurringCommitment = checked
                                    if (checked && dueDayText.isBlank()) {
                                        val cal = Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
                                        dueDayText = cal.get(Calendar.DAY_OF_MONTH).toString()
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = contrastOnColor(Primary600),
                                    checkedTrackColor = Primary600,
                                    uncheckedThumbColor = TextMuted,
                                    uncheckedTrackColor = BorderLight
                                )
                            )
                        }

                        if (isRecurringCommitment) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Monthly Due Day (1-31):",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextDark
                                )
                                OutlinedTextField(
                                    value = dueDayText,
                                    onValueChange = { input ->
                                        val digits = input.filter { it.isDigit() }
                                        if (digits.isEmpty()) {
                                            dueDayText = ""
                                        } else if (digits.length <= 2) {
                                            val num = digits.toIntOrNull() ?: 0
                                            if (num in 1..31) dueDayText = digits
                                        }
                                    },
                                    placeholder = { Text("Day", fontSize = 11.sp) },
                                    singleLine = true,
                                    textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = { focusManager.clearFocus() }
                                    ),
                                    modifier = Modifier.width(72.dp),
                                    shape = AppShapes.chip,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Primary600,
                                        unfocusedBorderColor = BorderLight
                                    )
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = {
                    if (isDateMillisInFutureMonth(selectedDateMillis)) {
                        Toast.makeText(context, "Logging transactions in upcoming months is not allowed.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (isInputValid) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val resolvedCategory = if (selectedType == TransactionType.TRANSFER) "Transfer" else selectedCategory.ifBlank { "General" }
                        val resolvedSubcategory = if (selectedType == TransactionType.TRANSFER) selectedTransferSubtype.name else selectedSubcategory.ifBlank { "General" }

                        val cleanNote = title.trim()
                        val resolvedTitle = when {
                            cleanNote.isNotBlank() && !cleanNote.equals(resolvedSubcategory, ignoreCase = true) -> {
                                if (cleanNote.startsWith(resolvedSubcategory, ignoreCase = true)) {
                                    val stripped = cleanNote.removePrefix(resolvedSubcategory).trim(' ', '-', ':', '(', ')')
                                    if (stripped.isNotBlank()) stripped else resolvedSubcategory
                                } else {
                                    cleanNote
                                }
                            }
                            selectedType == TransactionType.TRANSFER -> "Vault Transfer ($selectedAccount \u2794 $selectedToAccount)"
                            else -> resolvedSubcategory
                        }

                        val parsedDueDay = if (isRecurringCommitment) {
                            dueDayText.toIntOrNull()?.let { if (it in 1..31) it else null }
                                ?: Calendar.getInstance().apply { timeInMillis = selectedDateMillis }.get(Calendar.DAY_OF_MONTH)
                        } else null

                        onSave(
                            editingTransaction?.id ?: 0L,
                            resolvedTitle,
                            parsedAmount,
                            resolvedCategory,
                            resolvedSubcategory,
                            selectedAccount.ifBlank { accountList.firstOrNull().orEmpty() },
                            if (selectedType == TransactionType.TRANSFER) selectedToAccount else null,
                            selectedType,
                            selectedDateMillis,
                            isRecurringCommitment,
                            parsedDueDay
                        )
                        onDismiss()
                    } else {
                        val msg = when {
                            selectedType == TransactionType.TRANSFER && !hasMultipleAccounts -> "At least 2 active accounts are required."
                            isSelfTransfer -> "Source and destination vaults must be distinct."
                            else -> {
                                amountError = "Enter an amount greater than 0"
                                "Please enter a valid amount > 0"
                            }
                        }
                        if (amountError == null) {
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = AppShapes.pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Primary600
                )
            ) {
                Text(
                    text = if (isEditing) "Update Entry" else if (isRecurringCommitment) "Save & Create AutoPay" else "Save Entry",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = contrastOnColor(Primary600)
                )
            }
        }
    }

    if (showDatePickerDialog) {
        val selectableDates = remember { currentAndPastMonthsSelectableDates() }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDateMillis,
            selectableDates = selectableDates
        )

        val pickerColors = DatePickerDefaults.colors(containerColor = PopupSurface)
        DatePickerDialog(
            onDismissRequest = { showDatePickerDialog = false },
            colors = pickerColors,
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { pickedUtc ->
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = pickedUtc
                            }
                            val localCal = Calendar.getInstance().apply {
                                set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                                set(Calendar.HOUR_OF_DAY, 12)
                                set(Calendar.MINUTE, 0)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            if (isDateMillisInFutureMonth(localCal.timeInMillis)) {
                                Toast.makeText(context, "Upcoming months are blocked for transactions.", Toast.LENGTH_SHORT).show()
                                return@TextButton
                            }
                            selectedDateMillis = localCal.timeInMillis
                            if (isRecurringCommitment && dueDayText.isBlank()) {
                                dueDayText = localCal.get(Calendar.DAY_OF_MONTH).toString()
                            }
                        }
                        showDatePickerDialog = false
                    }
                ) {
                    Text("Select", fontWeight = FontWeight.Bold, color = PrimaryTextOnSoft)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePickerDialog = false }) {
                    Text("Cancel", color = TextDark)
                }
            }
        ) {
            DatePicker(state = datePickerState, colors = pickerColors)
        }
    }
}

@Composable
private fun CompactPillChip(
    label: String,
    selected: Boolean,
    isLegacy: Boolean = false,
    isNew: Boolean = false,
    selectedBg: Color = Primary50,
    selectedText: Color = PrimaryTextOnSoft,
    selectedBorder: Color = Primary600,
    onClick: () -> Unit
) {
    val bgColor = when {
        selected && isLegacy -> Warning100
        selected -> selectedBg
        else -> CardWhite
    }
    val txtColor = when {
        selected && isLegacy -> Warning700
        selected -> selectedText
        else -> TextDark
    }
    val borderColor = when {
        isLegacy -> Warning500
        selected -> selectedBorder
        else -> BorderLight
    }

    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(AppShapes.pill)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.heightIn(min = 34.dp),
            shape = AppShapes.pill,
            color = bgColor,
            border = BorderStroke(0.8.dp, borderColor)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = txtColor,
                    maxLines = 1
                )
                if (isLegacy) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Legacy",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Warning700,
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(Warning100)
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                } else if (isNew) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(Success500)
                    )
                }
            }
        }
    }
}
