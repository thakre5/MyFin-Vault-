package com.example.myfin.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.data.CategoryEntity
import com.example.myfin.data.TransactionType
import com.example.myfin.domain.DomainMathAndDates
import com.example.myfin.ui.FilterCriteria
import com.example.myfin.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

private enum class DatePreset(val label: String) {
    ALL_TIME("All Time"),
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    THIS_MONTH("This Month"),
    LAST_MONTH("Last Month"),
    CUSTOM("Custom Range")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterBottomSheet(
    currentFilter: FilterCriteria,
    accountList: List<String>,
    categoryList: List<String> = emptyList(),
    masterCategories: List<CategoryEntity> = emptyList(),
    currencySymbol: String = "₹",
    onDismiss: () -> Unit,
    onApply: (types: Set<TransactionType>, account: String, startDate: Long?, endDate: Long?) -> Unit = { _, _, _, _ -> },
    onApplyEnhanced: ((
        types: Set<TransactionType>,
        account: String,
        startDate: Long?,
        endDate: Long?,
        category: String,
        minAmount: Double?,
        maxAmount: Double?
    ) -> Unit)? = null,
    onReset: () -> Unit
) {
    var selectedTypes by remember(currentFilter) { mutableStateOf(currentFilter.types) }
    var selectedAccount by remember(currentFilter) {
        mutableStateOf(currentFilter.account.trim().ifBlank { "ALL" })
    }
    var selectedCategory by remember(currentFilter) {
        mutableStateOf(currentFilter.category.trim().ifBlank { "ALL" })
    }
    var minAmountText by remember(currentFilter) {
        mutableStateOf(currentFilter.minAmount?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }.orEmpty())
    }
    var maxAmountText by remember(currentFilter) {
        mutableStateOf(currentFilter.maxAmount?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }.orEmpty())
    }
    var filterStartDate by remember(currentFilter) { mutableStateOf(currentFilter.startDate) }
    var filterEndDate by remember(currentFilter) { mutableStateOf(currentFilter.endDate) }

    var showDateRangePicker by remember { mutableStateOf(false) }
    var amountRangeError by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accountListState = rememberLazyListState()
    val categoryListState = rememberLazyListState()

    val filteredCategoryList = remember(selectedTypes, masterCategories, categoryList) {
        if (masterCategories.isNotEmpty()) {
            DomainMathAndDates.filterCategoryNamesForTypes(masterCategories, selectedTypes)
        } else {
            categoryList
        }
    }

    LaunchedEffect(selectedAccount, accountList) {
        if (selectedAccount.equals("ALL", ignoreCase = true)) {
            accountListState.animateScrollToItem(0)
        } else {
            val idx = accountList.indexOfFirst { it.equals(selectedAccount, ignoreCase = true) }
            if (idx >= 0) accountListState.animateScrollToItem(idx + 1)
        }
    }

    LaunchedEffect(filteredCategoryList) {
        if (!selectedCategory.equals("ALL", ignoreCase = true) &&
            filteredCategoryList.none { it.equals(selectedCategory, ignoreCase = true) }
        ) {
            selectedCategory = "ALL"
        }
    }

    LaunchedEffect(selectedCategory, filteredCategoryList) {
        if (selectedCategory.equals("ALL", ignoreCase = true)) {
            categoryListState.animateScrollToItem(0)
        } else {
            val idx = filteredCategoryList.indexOfFirst { it.equals(selectedCategory, ignoreCase = true) }
            if (idx >= 0) categoryListState.animateScrollToItem(idx + 1)
        }
    }

    val activePreset = remember(filterStartDate, filterEndDate) {
        when {
            filterStartDate == null && filterEndDate == null -> DatePreset.ALL_TIME
            isPresetRange(filterStartDate, filterEndDate, DatePreset.TODAY) -> DatePreset.TODAY
            isPresetRange(filterStartDate, filterEndDate, DatePreset.YESTERDAY) -> DatePreset.YESTERDAY
            isPresetRange(filterStartDate, filterEndDate, DatePreset.THIS_MONTH) -> DatePreset.THIS_MONTH
            isPresetRange(filterStartDate, filterEndDate, DatePreset.LAST_MONTH) -> DatePreset.LAST_MONTH
            else -> DatePreset.CUSTOM
        }
    }

    val activeRangeText = remember(filterStartDate, filterEndDate) {
        val sdf = SimpleDateFormat("dd MMM yyyy", Locale.US)
        val start = filterStartDate
        val end = filterEndDate
        when {
            start != null && end != null -> {
                val startStr = sdf.format(Date(start))
                val endStr = sdf.format(Date(end))
                if (startStr == endStr) startStr else "$startStr – $endStr"
            }
            start != null -> "From ${sdf.format(Date(start))}"
            end != null -> "Until ${sdf.format(Date(end))}"
            else -> null
        }
    }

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filter Ledger Entries",
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp,
                    color = TextDark
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = TextMuted)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Flow Type Filter (Multi-Select)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Flow Type", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                Text(
                    text = if (selectedTypes.isEmpty()) "Multi-select" else "${selectedTypes.size} selected",
                    fontSize = 10.sp,
                    color = if (selectedTypes.isEmpty()) TextMuted else PrimaryTextOnSoft,
                    fontWeight = if (selectedTypes.isEmpty()) FontWeight.Normal else FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedTypes.isEmpty(),
                        onClick = { selectedTypes = emptySet() },
                        label = { Text("All Flows", fontSize = 11.5.sp, fontWeight = if (selectedTypes.isEmpty()) FontWeight.Bold else FontWeight.Medium) },
                        shape = AppShapes.pill,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Primary50,
                            selectedLabelColor = PrimaryTextOnSoft
                        )
                    )
                }
                items(
                    listOf(
                        TransactionType.EXPENSE to "Expense",
                        TransactionType.INCOME to "Income",
                        TransactionType.ASSET to "Asset / SIP",
                        TransactionType.CORPORATE to "Corporate",
                        TransactionType.TRANSFER to "Transfer"
                    )
                ) { (type, label) ->
                    val isSelected = type in selectedTypes
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedTypes = if (isSelected) selectedTypes - type else selectedTypes + type
                        },
                        label = { Text(label, fontSize = 11.5.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium) },
                        shape = AppShapes.pill,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Primary50,
                            selectedLabelColor = PrimaryTextOnSoft
                        )
                    )
                }
            }

            // Category Filter (dynamically scoped to selected Flow Type)
            if (filteredCategoryList.isNotEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                Text("Category", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(
                    state = categoryListState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        val isAllCat = selectedCategory.equals("ALL", ignoreCase = true)
                        FilterChip(
                            selected = isAllCat,
                            onClick = { selectedCategory = "ALL" },
                            label = { Text("All Categories", fontSize = 11.5.sp, fontWeight = if (isAllCat) FontWeight.Bold else FontWeight.Medium) },
                            shape = AppShapes.pill,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Primary50,
                                selectedLabelColor = PrimaryTextOnSoft
                            )
                        )
                    }
                    items(filteredCategoryList, key = { it }) { cat ->
                        val isSelected = selectedCategory.equals(cat, ignoreCase = true)
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat, fontSize = 11.5.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium) },
                            shape = AppShapes.pill,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Primary50,
                                selectedLabelColor = PrimaryTextOnSoft
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Vault Account Filter
            Text("Vault Account", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(
                state = accountListState,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    val isAllSelected = selectedAccount.equals("ALL", ignoreCase = true)
                    FilterChip(
                        selected = isAllSelected,
                        onClick = { selectedAccount = "ALL" },
                        label = { Text("All Vaults", fontSize = 11.5.sp, fontWeight = if (isAllSelected) FontWeight.Bold else FontWeight.Medium) },
                        shape = AppShapes.pill,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Primary50,
                            selectedLabelColor = PrimaryTextOnSoft
                        )
                    )
                }
                items(accountList) { acc ->
                    val isSelected = selectedAccount.equals(acc, ignoreCase = true)
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedAccount = acc },
                        label = { Text(acc, fontSize = 11.5.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium) },
                        shape = AppShapes.pill,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Primary50,
                            selectedLabelColor = PrimaryTextOnSoft
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Amount Range Filter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Amount Range ($currencySymbol)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("1000" to "> ${currencySymbol}1k", "5000" to "> ${currencySymbol}5k").forEach { (valStr, label) ->
                        val isSel = minAmountText == valStr && maxAmountText.isBlank()
                        FilterChip(
                            selected = isSel,
                            onClick = {
                                if (isSel) {
                                    minAmountText = ""
                                } else {
                                    minAmountText = valStr
                                    maxAmountText = ""
                                }
                            },
                            label = { Text(label, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold) },
                            shape = AppShapes.pill,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Primary50,
                                selectedLabelColor = PrimaryTextOnSoft
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = minAmountText,
                    onValueChange = { input ->
                        val filtered = input.filter { it.isDigit() || it == '.' }
                        val parts = filtered.split('.')
                        minAmountText = if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
                        amountRangeError = null
                    },
                    label = { Text("Min ($currencySymbol)", fontSize = 11.5.sp) },
                    isError = amountRangeError != null,
                    textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Right) }
                    ),
                    shape = AppShapes.inputField,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Primary600,
                        unfocusedBorderColor = BorderLight,
                        errorBorderColor = Error700
                    )
                )
                OutlinedTextField(
                    value = maxAmountText,
                    onValueChange = { input ->
                        val filtered = input.filter { it.isDigit() || it == '.' }
                        val parts = filtered.split('.')
                        maxAmountText = if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
                        amountRangeError = null
                    },
                    label = { Text("Max ($currencySymbol)", fontSize = 11.5.sp) },
                    isError = amountRangeError != null,
                    textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { focusManager.clearFocus() }
                    ),
                    shape = AppShapes.inputField,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Primary600,
                        unfocusedBorderColor = BorderLight,
                        errorBorderColor = Error700
                    )
                )
            }
            if (amountRangeError != null) {
                Text(
                    text = amountRangeError.orEmpty(),
                    fontSize = 11.sp,
                    color = Error700,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Date Range Presets
            Text("Date Window", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = activePreset == DatePreset.ALL_TIME,
                        onClick = {
                            filterStartDate = null
                            filterEndDate = null
                        },
                        label = { Text("All Time", fontSize = 11.5.sp) },
                        shape = AppShapes.pill,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Primary50,
                            selectedLabelColor = PrimaryTextOnSoft
                        )
                    )
                }
                item {
                    FilterChip(
                        selected = activePreset == DatePreset.TODAY,
                        onClick = {
                            val range = calculatePresetRange(DatePreset.TODAY)
                            filterStartDate = range.first
                            filterEndDate = range.second
                        },
                        label = { Text("Today", fontSize = 11.5.sp) },
                        shape = AppShapes.pill,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Primary50,
                            selectedLabelColor = PrimaryTextOnSoft
                        )
                    )
                }
                item {
                    FilterChip(
                        selected = activePreset == DatePreset.YESTERDAY,
                        onClick = {
                            val range = calculatePresetRange(DatePreset.YESTERDAY)
                            filterStartDate = range.first
                            filterEndDate = range.second
                        },
                        label = { Text("Yesterday", fontSize = 11.5.sp) },
                        shape = AppShapes.pill,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Primary50,
                            selectedLabelColor = PrimaryTextOnSoft
                        )
                    )
                }
                item {
                    FilterChip(
                        selected = activePreset == DatePreset.THIS_MONTH,
                        onClick = {
                            val range = calculatePresetRange(DatePreset.THIS_MONTH)
                            filterStartDate = range.first
                            filterEndDate = range.second
                        },
                        label = { Text("This Month", fontSize = 11.5.sp) },
                        shape = AppShapes.pill,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Primary50,
                            selectedLabelColor = PrimaryTextOnSoft
                        )
                    )
                }
                item {
                    FilterChip(
                        selected = activePreset == DatePreset.LAST_MONTH,
                        onClick = {
                            val range = calculatePresetRange(DatePreset.LAST_MONTH)
                            filterStartDate = range.first
                            filterEndDate = range.second
                        },
                        label = { Text("Last Month", fontSize = 11.5.sp) },
                        shape = AppShapes.pill,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Primary50,
                            selectedLabelColor = PrimaryTextOnSoft
                        )
                    )
                }
                item {
                    FilterChip(
                        selected = activePreset == DatePreset.CUSTOM,
                        onClick = { showDateRangePicker = true },
                        label = { Text("Custom Range", fontSize = 11.5.sp) },
                        leadingIcon = {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(14.dp))
                        },
                        shape = AppShapes.pill,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Primary50,
                            selectedLabelColor = PrimaryTextOnSoft
                        )
                    )
                }
            }

            if (activeRangeText != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = AppShapes.panel,
                    color = Primary50,
                    border = BorderStroke(0.8.dp, Primary200),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.DateRange, contentDescription = null, tint = PrimaryTextOnSoft, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = activeRangeText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryTextOnSoft
                            )
                        }
                        IconButton(
                            onClick = {
                                filterStartDate = null
                                filterEndDate = null
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Clear Dates", tint = PrimaryTextOnSoft, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onReset()
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = AppShapes.pill,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextDark)
                ) {
                    Text("Reset All", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                Button(
                    onClick = {
                        val parsedMin = minAmountText.toDoubleOrNull()
                        val parsedMax = maxAmountText.toDoubleOrNull()
                        if (parsedMin != null && parsedMax != null && parsedMin > parsedMax) {
                            amountRangeError = "Min amount cannot exceed Max amount."
                            return@Button
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (onApplyEnhanced != null) {
                            onApplyEnhanced(
                                selectedTypes,
                                selectedAccount,
                                filterStartDate,
                                filterEndDate,
                                selectedCategory,
                                parsedMin,
                                parsedMax
                            )
                        } else {
                            onApply(selectedTypes, selectedAccount, filterStartDate, filterEndDate)
                        }
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp),
                    shape = AppShapes.pill,
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text("Apply Filter", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = contrastOnColor(Primary600))
                }
            }
        }
    }

    if (showDateRangePicker) {
        val initialUtcStart = remember(filterStartDate) {
            filterStartDate?.let { localMillis ->
                val localCal = Calendar.getInstance().apply { timeInMillis = localMillis }
                val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                    set(localCal.get(Calendar.YEAR), localCal.get(Calendar.MONTH), localCal.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                utcCal.timeInMillis
            }
        }
        val initialUtcEnd = remember(filterEndDate) {
            filterEndDate?.let { localMillis ->
                val localCal = Calendar.getInstance().apply { timeInMillis = localMillis }
                val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                    set(localCal.get(Calendar.YEAR), localCal.get(Calendar.MONTH), localCal.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                utcCal.timeInMillis
            }
        }

        val dateRangePickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = initialUtcStart,
            initialSelectedEndDateMillis = initialUtcEnd
        )

        val pickerColors = DatePickerDefaults.colors(containerColor = PopupSurface)
        DatePickerDialog(
            onDismissRequest = { showDateRangePicker = false },
            colors = pickerColors,
            confirmButton = {
                TextButton(
                    onClick = {
                        val startMillis = dateRangePickerState.selectedStartDateMillis
                        val endMillis = dateRangePickerState.selectedEndDateMillis ?: startMillis

                        if (startMillis != null) {
                            val utcCalStart = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = startMillis
                            }
                            val localStart = Calendar.getInstance().apply {
                                set(utcCalStart.get(Calendar.YEAR), utcCalStart.get(Calendar.MONTH), utcCalStart.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            filterStartDate = localStart.timeInMillis

                            val utcCalEnd = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = endMillis ?: startMillis
                            }
                            val localEnd = Calendar.getInstance().apply {
                                set(utcCalEnd.get(Calendar.YEAR), utcCalEnd.get(Calendar.MONTH), utcCalEnd.get(Calendar.DAY_OF_MONTH), 23, 59, 59)
                                set(Calendar.MILLISECOND, 999)
                            }
                            filterEndDate = localEnd.timeInMillis
                        }
                        showDateRangePicker = false
                    }
                ) {
                    Text("Apply Range", fontWeight = FontWeight.Bold, color = PrimaryTextOnSoft)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangePicker = false }) {
                    Text("Cancel", color = TextDark)
                }
            }
        ) {
            DateRangePicker(
                state = dateRangePickerState,
                colors = pickerColors,
                title = {
                    Text(
                        text = "Select Date Range",
                        modifier = Modifier.padding(start = 24.dp, top = 16.dp),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            )
        }
    }
}

private fun calculatePresetRange(preset: DatePreset): Pair<Long, Long> {
    val cal = Calendar.getInstance()
    return when (preset) {
        DatePreset.TODAY -> {
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val start = cal.timeInMillis
            cal.set(Calendar.HOUR_OF_DAY, 23)
            cal.set(Calendar.MINUTE, 59)
            cal.set(Calendar.SECOND, 59)
            cal.set(Calendar.MILLISECOND, 999)
            Pair(start, cal.timeInMillis)
        }
        DatePreset.YESTERDAY -> {
            cal.add(Calendar.DAY_OF_YEAR, -1)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val start = cal.timeInMillis
            cal.set(Calendar.HOUR_OF_DAY, 23)
            cal.set(Calendar.MINUTE, 59)
            cal.set(Calendar.SECOND, 59)
            cal.set(Calendar.MILLISECOND, 999)
            Pair(start, cal.timeInMillis)
        }
        DatePreset.THIS_MONTH -> {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val start = cal.timeInMillis
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            cal.set(Calendar.DAY_OF_MONTH, maxDay)
            cal.set(Calendar.HOUR_OF_DAY, 23)
            cal.set(Calendar.MINUTE, 59)
            cal.set(Calendar.SECOND, 59)
            cal.set(Calendar.MILLISECOND, 999)
            Pair(start, cal.timeInMillis)
        }
        DatePreset.LAST_MONTH -> {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.add(Calendar.MONTH, -1)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val start = cal.timeInMillis
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            cal.set(Calendar.DAY_OF_MONTH, maxDay)
            cal.set(Calendar.HOUR_OF_DAY, 23)
            cal.set(Calendar.MINUTE, 59)
            cal.set(Calendar.SECOND, 59)
            cal.set(Calendar.MILLISECOND, 999)
            Pair(start, cal.timeInMillis)
        }
        else -> Pair(0L, 0L)
    }
}

private fun isPresetRange(start: Long?, end: Long?, preset: DatePreset): Boolean {
    if (start == null || end == null) return false
    val (expectedStart, expectedEnd) = calculatePresetRange(preset)
    return abs(start - expectedStart) < 1000 && abs(end - expectedEnd) < 1000
}
