@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.myfin.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.data.DebtEntity
import com.example.myfin.data.DebtHoldingUiModel
import com.example.myfin.data.InvestmentEntity
import com.example.myfin.data.InvestmentHoldingUiModel
import com.example.myfin.ui.theme.*
import java.math.BigDecimal
import java.util.Locale

val SHARED_DEBT_TYPES = listOf(
    "Credit Card", "EMI", "Personal Loan", "Home Loan", "Borrowed", "Pay Later", "Other"
)

val SHARED_ASSET_CLASSES = listOf(
    "Mutual Fund", "Equity", "ETF", "FD/RD", "Gold", "PPF/EPF", "Other"
)

val DEFAULT_DEBT_SUBCATEGORIES = listOf(
    "Credit Cards & EMI", "Pay Later", "Taxes", "Other Debts", "General"
)

val DEFAULT_ASSET_SUBCATEGORIES = listOf(
    "Mutual Funds (MF)",
    "Fixed Deposits (FD)",
    "Recurring Deposits (RD)",
    "Digital Gold & Commodities",
    "Bonds & Securities",
    "PMS & Equity",
    "General"
)

fun sanitizeCurrencyDecimalInput(input: String): String {
    val filtered = input.filter { it.isDigit() || it == '.' }
    val parts = filtered.split('.')
    return if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
}

private fun formatPreservingDecimal(value: Double): String {
    if (value <= 0.0 || !value.isFinite()) return ""
    return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
}

@Composable
fun CorporateFloatSelectorBlock(
    selectedFloatMode: String,
    amountText: String,
    currencySymbol: String,
    onModeChange: (String) -> Unit,
    onAmountChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "SETTLED" to "All Settled",
                "CLAIM_DUE" to "Co. Owes Me",
                "ADVANCE_HELD" to "Advance"
            ).forEach { (mode, label) ->
                val isSelected = selectedFloatMode == mode
                val selectedBg = when (mode) {
                    "CLAIM_DUE" -> Warning100
                    "ADVANCE_HELD" -> SoftTealLight
                    else -> Primary50
                }
                val selectedBorder = when (mode) {
                    "CLAIM_DUE" -> Warning500
                    "ADVANCE_HELD" -> SoftTeal
                    else -> Primary600
                }
                val selectedText = when (mode) {
                    "CLAIM_DUE" -> Warning700
                    "ADVANCE_HELD" -> SoftTeal
                    else -> PrimaryTextOnSoft
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(AppShapes.pill)
                        .clickable(role = Role.Button) { onModeChange(mode) },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppShapes.pill,
                        color = if (isSelected) selectedBg else CanvasLight,
                        border = BorderStroke(1.dp, if (isSelected) selectedBorder else BorderLight)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) selectedText else TextDark,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = when (selectedFloatMode) {
                "CLAIM_DUE" -> "Pending work reimbursement owed to you before starting MyFin."
                "ADVANCE_HELD" -> "Employer travel or petty float currently held inside your bank."
                else -> "No prior corporate claims or unspent company advance."
            },
            fontSize = 10.5.sp,
            color = TextMuted
        )

        if (selectedFloatMode != "SETTLED") {
            OutlinedTextField(
                value = amountText,
                onValueChange = { onAmountChange(sanitizeCurrencyDecimalInput(it)) },
                label = {
                    Text(
                        text = if (selectedFloatMode == "CLAIM_DUE") "Claim Amount ($currencySymbol)"
                        else "Advance Held ($currencySymbol)",
                        maxLines = 1
                    )
                },
                placeholder = { Text("e.g. 15000") },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.inputField,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
        }
    }
}

/**
 * Shared Debt & Liability Bottom Sheet used identically across Onboarding, Settings Pre-MyFin,
 * and Investments & Goals -> Loans & Debt.
 */
@Composable
fun DebtFormBottomSheet(
    initialDebt: DebtEntity?,
    currencySymbol: String,
    debtSubcategories: List<String> = DEFAULT_DEBT_SUBCATEGORIES,
    onDismiss: () -> Unit,
    onSave: (DebtEntity) -> Unit,
    onDelete: ((DebtEntity) -> Unit)? = null
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val resolvedSubcats = remember(debtSubcategories) {
        debtSubcategories.ifEmpty { DEFAULT_DEBT_SUBCATEGORIES }.distinct()
    }

    var name by remember(initialDebt) { mutableStateOf(initialDebt?.name.orEmpty()) }
    var lenderOrCard by remember(initialDebt) { mutableStateOf(initialDebt?.lenderOrCard.orEmpty()) }
    var debtType by remember(initialDebt) { mutableStateOf(initialDebt?.debtType ?: "EMI") }
    var totalPrincipalText by remember(initialDebt) {
        mutableStateOf(formatPreservingDecimal(initialDebt?.totalPrincipal ?: 0.0))
    }
    var manualPaidText by remember(initialDebt) {
        mutableStateOf(formatPreservingDecimal(initialDebt?.manualPaidOffset ?: 0.0))
    }
    var monthlyEmiText by remember(initialDebt) {
        mutableStateOf(formatPreservingDecimal(initialDebt?.monthlyEmi ?: 0.0))
    }
    var linkedSubcategory by remember(initialDebt) {
        mutableStateOf(
            if (initialDebt != null) initialDebt.linkedSubcategory.orEmpty()
            else ""
        )
    }
    var notes by remember(initialDebt) { mutableStateOf(initialDebt?.notes.orEmpty()) }
    var showSubcatMenu by remember { mutableStateOf(false) }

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
                .padding(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(modifier = Modifier.size(36.dp), shape = CircleShape, color = Error100) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.CreditCard, contentDescription = null, tint = Error700, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (initialDebt == null) "Add Debt / Liability" else "Edit Debt",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        color = TextDark
                    )
                    Text("Deducted automatically from Realizable Net Worth", fontSize = 11.sp, color = TextMuted)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = TextMuted)
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Debt / Card / Loan Name", maxLines = 1) },
                placeholder = { Text("e.g. Platinum Rewards Card, Car EMI") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = AppShapes.inputField,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = lenderOrCard,
                onValueChange = { lenderOrCard = it },
                label = { Text("Lender / Bank (Optional)", maxLines = 1) },
                placeholder = { Text("e.g. Primary Bank, Friend Name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = AppShapes.inputField,
                modifier = Modifier.fillMaxWidth()
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(SHARED_DEBT_TYPES) { typeOption ->
                    val selected = debtType == typeOption
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(AppShapes.pill)
                            .clickable(role = Role.Button) { debtType = typeOption },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = AppShapes.pill,
                            color = if (selected) Primary50 else CanvasLight,
                            border = BorderStroke(1.dp, if (selected) Primary600 else BorderLight)
                        ) {
                            Text(
                                text = typeOption,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) PrimaryTextOnSoft else TextDark,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = totalPrincipalText,
                    onValueChange = { totalPrincipalText = sanitizeCurrencyDecimalInput(it) },
                    label = { Text("Principal ($currencySymbol)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = AppShapes.inputField,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = manualPaidText,
                    onValueChange = { manualPaidText = sanitizeCurrencyDecimalInput(it) },
                    label = { Text("Paid So Far ($currencySymbol)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = AppShapes.inputField,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                OutlinedTextField(
                    value = monthlyEmiText,
                    onValueChange = { monthlyEmiText = sanitizeCurrencyDecimalInput(it) },
                    label = { Text("EMI / mo (Opt.)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = AppShapes.inputField,
                    modifier = Modifier.weight(1f)
                )

                Box(modifier = Modifier.weight(1f).padding(top = 6.dp)) {
                    Surface(
                        shape = AppShapes.inputField,
                        color = CanvasLight,
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(AppShapes.inputField)
                            .clickable(role = Role.Button) { showSubcatMenu = true }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Sync Category", fontSize = 9.5.sp, color = TextMuted, maxLines = 1)
                                Text(
                                    text = linkedSubcategory.ifBlank { "None (Manual)" },
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = TextMuted)
                        }
                    }
                    DropdownMenu(
                        expanded = showSubcatMenu,
                        onDismissRequest = { showSubcatMenu = false },
                        modifier = Modifier.background(PopupSurface)
                    ) {
                        (resolvedSubcats + "None").distinct().forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option, color = TextDark, fontSize = 13.sp) },
                                onClick = {
                                    linkedSubcategory = if (option == "None") "" else option
                                    showSubcatMenu = false
                                }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (Optional)", maxLines = 1) },
                placeholder = { Text("Card last 4 digits, due day, etc.") },
                singleLine = true,
                shape = AppShapes.inputField,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (initialDebt != null && onDelete != null) {
                    OutlinedButton(
                        onClick = { onDelete(initialDebt) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Error700),
                        border = BorderStroke(1.dp, Error500.copy(alpha = 0.5f))
                    ) {
                        Text("Delete", fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    onClick = {
                        val trimmed = name.trim()
                        val principal = totalPrincipalText.toDoubleOrNull() ?: 0.0
                        if (trimmed.isBlank() || principal <= 0.0) {
                            Toast.makeText(context, "Enter debt name and valid principal amount", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        onSave(
                            DebtEntity(
                                id = initialDebt?.id ?: 0L,
                                name = trimmed,
                                lenderOrCard = lenderOrCard.trim(),
                                debtType = debtType,
                                totalPrincipal = principal,
                                manualPaidOffset = manualPaidText.toDoubleOrNull() ?: 0.0,
                                monthlyEmi = monthlyEmiText.toDoubleOrNull() ?: 0.0,
                                linkedSubcategory = linkedSubcategory.takeIf { it.isNotBlank() },
                                notes = notes.trim(),
                                isArchived = initialDebt?.isArchived ?: false
                            )
                        )
                    },
                    modifier = Modifier.weight(1.5f).heightIn(min = 48.dp),
                    shape = AppShapes.pill,
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text(if (initialDebt == null) "Save Debt" else "Update Debt", fontWeight = FontWeight.Bold, color = contrastOnColor(Primary600))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

/**
 * Shared Investment Holding Bottom Sheet used identically across Onboarding, Settings Pre-MyFin,
 * and Investments & Goals -> Portfolio (with optional unlinked ledger asset prefill).
 */
@Composable
fun InvestmentFormBottomSheet(
    initialInvestment: InvestmentEntity?,
    currencySymbol: String,
    assetSubcategories: List<String> = DEFAULT_ASSET_SUBCATEGORIES,
    prefillKey: String = "",
    prefillDisplayName: String? = null,
    prefillAssetClass: String? = null,
    prefillSubcategory: String? = null,
    prefillSyncedTotal: Double = 0.0,
    existingHoldings: List<InvestmentHoldingUiModel> = emptyList(),
    onLinkToExisting: ((InvestmentEntity) -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (InvestmentEntity) -> Unit,
    onDelete: ((InvestmentEntity) -> Unit)? = null
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val resolvedSubcats = remember(assetSubcategories) {
        assetSubcategories.ifEmpty { DEFAULT_ASSET_SUBCATEGORIES }.distinct()
    }
    val invKey = "${initialInvestment?.id ?: -1L}_$prefillKey"

    var name by remember(invKey) {
        mutableStateOf(initialInvestment?.name ?: prefillDisplayName.orEmpty())
    }
    var assetClass by remember(invKey) {
        mutableStateOf(initialInvestment?.assetClass ?: prefillAssetClass ?: "Mutual Fund")
    }
    var openingInvestedText by remember(invKey) {
        mutableStateOf(
            initialInvestment?.openingInvestedAmount?.takeIf { it > 0.0 }?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
            }.orEmpty()
        )
    }
    var currentValText by remember(invKey) {
        val preVal = initialInvestment?.currentValuation
        mutableStateOf(
            preVal?.takeIf { it > 0.0 }?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
            }.orEmpty()
        )
    }
    var linkedSubcategory by remember(invKey) {
        mutableStateOf(initialInvestment?.linkedSubcategory ?: prefillSubcategory)
    }
    var institution by remember(invKey) { mutableStateOf(initialInvestment?.institution.orEmpty()) }
    var notes by remember(invKey) { mutableStateOf(initialInvestment?.notes.orEmpty()) }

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
                .padding(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(modifier = Modifier.size(36.dp), shape = CircleShape, color = SoftTealLight) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = SoftTeal, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            initialInvestment != null -> "Edit Holding"
                            prefillDisplayName != null -> "Track $prefillDisplayName"
                            else -> "Add Investment Holding"
                        },
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        color = TextDark
                    )
                    Text("Included in Portfolio & Realizable Net Worth", fontSize = 11.sp, color = TextMuted)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = TextMuted)
                }
            }

            if (prefillDisplayName != null && prefillSubcategory != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = AppShapes.panel,
                    color = SoftTealLight,
                    border = BorderStroke(0.6.dp, SoftTeal.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "Auto-syncing $currencySymbol${String.format(Locale.US, "%,.0f", prefillSyncedTotal)} from ledger ($prefillSubcategory). Leave Prior Invested blank unless invested before MyFin.",
                        fontSize = 11.sp,
                        color = TextDark,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                val mergeCandidates = remember(existingHoldings) {
                    existingHoldings.filter { !it.entity.isArchived }
                }
                if (initialInvestment == null && mergeCandidates.isNotEmpty() && onLinkToExisting != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "Already tracked? Tap to merge into existing holding",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextMuted
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(mergeCandidates, key = { it.entity.id }) { existingModel ->
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(AppShapes.pill)
                                        .clickable(role = Role.Button) {
                                            onLinkToExisting(existingModel.entity)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = AppShapes.pill,
                                        color = Primary50,
                                        border = BorderStroke(0.8.dp, Primary200)
                                    ) {
                                        Text(
                                            text = "Link to ${existingModel.entity.name}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryTextOnSoft,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Holding Name", maxLines = 1) },
                placeholder = { Text("e.g. Nifty Next 50 SIP, PPF, Silver") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = AppShapes.inputField,
                modifier = Modifier.fillMaxWidth()
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(SHARED_ASSET_CLASSES) { cls ->
                    val isSel = assetClass.equals(cls, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(AppShapes.pill)
                            .clickable(role = Role.Button) { assetClass = cls },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = AppShapes.pill,
                            color = if (isSel) SoftTealLight else CanvasLight,
                            border = BorderStroke(1.dp, if (isSel) SoftTeal else BorderLight)
                        ) {
                            Text(
                                text = cls,
                                fontSize = 11.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSel) SoftTeal else TextDark,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = openingInvestedText,
                    onValueChange = { openingInvestedText = sanitizeCurrencyDecimalInput(it) },
                    label = { Text("Prior Invested ($currencySymbol)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = AppShapes.inputField,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = currentValText,
                    onValueChange = { currentValText = sanitizeCurrencyDecimalInput(it) },
                    label = { Text("Current Val ($currencySymbol)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    placeholder = { Text("Auto = Invested", fontSize = 11.sp) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = AppShapes.inputField,
                    modifier = Modifier.weight(1f)
                )
            }

            if (resolvedSubcats.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Auto-Sync Monthly SIPs (Optional)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            val manualSel = linkedSubcategory.isNullOrBlank()
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(AppShapes.pill)
                                    .clickable(role = Role.Button) { linkedSubcategory = null },
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = AppShapes.pill,
                                    color = if (manualSel) Primary50 else CanvasLight,
                                    border = BorderStroke(0.8.dp, if (manualSel) Primary600 else BorderLight)
                                ) {
                                    Text(
                                        text = "None (Manual)",
                                        fontSize = 11.sp,
                                        fontWeight = if (manualSel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (manualSel) PrimaryTextOnSoft else TextDark,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                        items(resolvedSubcats) { sub ->
                            val isSel = linkedSubcategory.equals(sub, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(AppShapes.pill)
                                    .clickable(role = Role.Button) { linkedSubcategory = sub },
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = AppShapes.pill,
                                    color = if (isSel) SoftTealLight else CanvasLight,
                                    border = BorderStroke(0.8.dp, if (isSel) SoftTeal else BorderLight)
                                ) {
                                    Text(
                                        text = sub,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSel) SoftTeal else TextDark,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = institution,
                    onValueChange = { institution = it },
                    label = { Text("Broker / Bank (Opt.)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = AppShapes.inputField,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Folio / Note (Opt.)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = AppShapes.inputField,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (initialInvestment != null && onDelete != null) {
                    OutlinedButton(
                        onClick = { onDelete(initialInvestment) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Error700),
                        border = BorderStroke(1.dp, Error500.copy(alpha = 0.5f))
                    ) {
                        Text("Delete", fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    onClick = {
                        val trimmedName = name.trim()
                        if (trimmedName.isBlank()) {
                            Toast.makeText(context, "Please enter a holding name", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val opening = openingInvestedText.toDoubleOrNull() ?: 0.0
                        val current = if (currentValText.isNotBlank()) {
                            currentValText.toDoubleOrNull() ?: 0.0
                        } else {
                            // Leave 0.0 so Auto = Prior Invested + Live SIPs keeps tracking seamlessly
                            0.0
                        }
                        if (opening <= 0.0 && current <= 0.0 && linkedSubcategory.isNullOrBlank()) {
                            Toast.makeText(context, "Enter prior invested, current valuation, or link a SIP", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        onSave(
                            InvestmentEntity(
                                id = initialInvestment?.id ?: 0L,
                                name = trimmedName,
                                assetClass = assetClass,
                                openingInvestedAmount = opening,
                                currentValuation = current,
                                linkedSubcategory = linkedSubcategory?.takeIf { it.isNotBlank() },
                                institution = institution.trim(),
                                notes = notes.trim(),
                                isArchived = initialInvestment?.isArchived ?: false
                            )
                        )
                    },
                    modifier = Modifier.weight(1.5f).heightIn(min = 48.dp),
                    shape = AppShapes.pill,
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text(if (initialInvestment == null) "Save Holding" else "Update Holding", fontWeight = FontWeight.Bold, color = contrastOnColor(Primary600))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
fun PreMyFinOpeningSheet(
    currencySymbol: String,
    initialClaimDue: Double,
    initialAdvanceHeld: Double,
    liveCorpPending: Double,
    liveCorpAdvanceHeld: Double,
    initialFriendLoans: Double,
    liveTotalFriendLoans: Double,
    isDiscreet: Boolean = false,
    debtHoldings: List<DebtHoldingUiModel>,
    investmentHoldings: List<InvestmentHoldingUiModel>,
    debtSubcategories: List<String> = DEFAULT_DEBT_SUBCATEGORIES,
    assetSubcategories: List<String> = DEFAULT_ASSET_SUBCATEGORIES,
    onDismiss: () -> Unit,
    onSaveProfileOpenings: (claimDue: Double, advanceHeld: Double, friendLoans: Double) -> Unit,
    onSaveDebt: (DebtEntity) -> Unit,
    onDeleteDebt: (DebtEntity) -> Unit,
    onSaveInvestment: (InvestmentEntity) -> Unit,
    onDeleteInvestment: (InvestmentEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedFloatMode by remember(initialClaimDue, initialAdvanceHeld) {
        mutableStateOf(
            when {
                initialAdvanceHeld > 0.0 -> "ADVANCE_HELD"
                initialClaimDue > 0.0 -> "CLAIM_DUE"
                else -> "SETTLED"
            }
        )
    }
    var floatAmountText by remember(initialClaimDue, initialAdvanceHeld) {
        val initAmt = if (initialAdvanceHeld > 0.0) initialAdvanceHeld else initialClaimDue
        mutableStateOf(formatPreservingDecimal(initAmt))
    }
    var friendLoansText by remember(initialFriendLoans) {
        mutableStateOf(formatPreservingDecimal(initialFriendLoans))
    }

    var showDebtDialog by remember { mutableStateOf(false) }
    var editingDebt by remember { mutableStateOf<DebtEntity?>(null) }
    var pendingDeleteDebt by remember { mutableStateOf<DebtEntity?>(null) }

    var showInvestmentDialog by remember { mutableStateOf(false) }
    var editingInvestment by remember { mutableStateOf<InvestmentEntity?>(null) }
    var pendingDeleteInvestment by remember { mutableStateOf<InvestmentEntity?>(null) }

    val activeDebts = remember(debtHoldings) { debtHoldings.filter { !it.entity.isArchived } }
    val activeInvestments = remember(investmentHoldings) { investmentHoldings.filter { !it.entity.isArchived } }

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
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(36.dp),
                    shape = CircleShape,
                    color = Primary50
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = PrimaryTextOnSoft,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pre-MyFin Starting Data", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = TextDark)
                    Text("Historical starting point • Does not alter Vault cash", fontSize = 11.sp, color = TextMuted)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = TextMuted)
                }
            }

            // 1. Corporate Float
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("1. Corporate Float", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextDark)
                Text(
                    text = when {
                        liveCorpPending > 0.0 -> if (isDiscreet) "Live: Co. owes ••••" else "Live: Co. owes $currencySymbol${String.format(Locale.US, "%,.0f", liveCorpPending)}"
                        liveCorpAdvanceHeld > 0.0 -> if (isDiscreet) "Live: Advance ••••" else "Live: Advance $currencySymbol${String.format(Locale.US, "%,.0f", liveCorpAdvanceHeld)}"
                        else -> "Live: Settled"
                    },
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Warning700,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
            CorporateFloatSelectorBlock(
                selectedFloatMode = selectedFloatMode,
                amountText = floatAmountText,
                currencySymbol = currencySymbol,
                onModeChange = { selectedFloatMode = it },
                onAmountChange = { floatAmountText = it }
            )

            HorizontalDivider(color = BorderLight.copy(alpha = 0.6f))

            // 2. Friend Loans Receivable
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("2. Friend Loans Receivable", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextDark)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if ((friendLoansText.toDoubleOrNull() ?: 0.0) > 0.0) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(AppShapes.pill)
                                .clickable(role = Role.Button) { friendLoansText = "" },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Clear",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Error700,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Text(
                        text = if (isDiscreet) "Live Pending: ••••" else "Live Pending: $currencySymbol${String.format(Locale.US, "%,.0f", liveTotalFriendLoans)}",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = SoftTeal,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
            }
            OutlinedTextField(
                value = friendLoansText,
                onValueChange = { friendLoansText = sanitizeCurrencyDecimalInput(it) },
                label = { Text("Pre-MyFin Owed by Friends ($currencySymbol)", maxLines = 1) },
                placeholder = { Text("e.g. 8000 (0 if none)") },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = AppShapes.inputField,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider(color = BorderLight.copy(alpha = 0.6f))

            // 3. Existing Debts & Liabilities
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("3. Existing Debts & Cards", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextDark)
                    Text(
                        text = "${activeDebts.size} active • Deducted from Net Worth",
                        fontSize = 10.5.sp,
                        color = TextMuted
                    )
                }
                OutlinedButton(
                    onClick = {
                        editingDebt = null
                        showDebtDialog = true
                    },
                    shape = AppShapes.pill,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("+ Add Debt", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Primary600)
                }
            }
            if (activeDebts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    activeDebts.forEach { d ->
                        SwipeEditDeleteContainer(
                            shape = AppShapes.panel,
                            onSwipeEdit = {
                                editingDebt = d.entity
                                showDebtDialog = true
                            },
                            onSwipeDelete = { pendingDeleteDebt = d.entity }
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(AppShapes.panel)
                                    .semantics {
                                        customActions = listOf(
                                            CustomAccessibilityAction("Edit") {
                                                editingDebt = d.entity
                                                showDebtDialog = true
                                                true
                                            },
                                            CustomAccessibilityAction("Delete") {
                                                pendingDeleteDebt = d.entity
                                                true
                                            }
                                        )
                                    }
                                    .clickable(onClickLabel = "Edit ${d.entity.name}") {
                                        editingDebt = d.entity
                                        showDebtDialog = true
                                    },
                                shape = AppShapes.panel,
                                color = CanvasLight,
                                border = BorderStroke(0.7.dp, BorderLight)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 11.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(d.entity.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val subLabel = listOfNotNull(
                                            d.entity.debtType.takeIf { it.isNotBlank() },
                                            d.entity.linkedSubcategory?.takeIf { it.isNotBlank() }?.let { "Live Sync: $it" } ?: "Pre-MyFin / Manual"
                                        ).joinToString(" • ")
                                        Text(subLabel, fontSize = 10.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(
                                        text = if (isDiscreet) "•••• left" else "$currencySymbol${String.format(Locale.US, "%,.0f", d.remainingAmount)} left",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Error700,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = "Swipe right to edit • Swipe left to delete",
                        fontSize = 10.sp,
                        color = TextMuted
                    )
                }
            }

            HorizontalDivider(color = BorderLight.copy(alpha = 0.6f))

            // 4. Existing Investments / Portfolio
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("4. Existing Investments (Opt.)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextDark)
                    Text(
                        text = "${activeInvestments.size} holdings • Added to Portfolio",
                        fontSize = 10.5.sp,
                        color = TextMuted
                    )
                }
                OutlinedButton(
                    onClick = {
                        editingInvestment = null
                        showInvestmentDialog = true
                    },
                    shape = AppShapes.pill,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("+ Add Holding", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SoftTeal)
                }
            }
            if (activeInvestments.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    activeInvestments.forEach { inv ->
                        SwipeEditDeleteContainer(
                            shape = AppShapes.panel,
                            onSwipeEdit = {
                                editingInvestment = inv.entity
                                showInvestmentDialog = true
                            },
                            onSwipeDelete = { pendingDeleteInvestment = inv.entity }
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(AppShapes.panel)
                                    .semantics {
                                        customActions = listOf(
                                            CustomAccessibilityAction("Edit") {
                                                editingInvestment = inv.entity
                                                showInvestmentDialog = true
                                                true
                                            },
                                            CustomAccessibilityAction("Delete") {
                                                pendingDeleteInvestment = inv.entity
                                                true
                                            }
                                        )
                                    }
                                    .clickable(onClickLabel = "Edit ${inv.entity.name}") {
                                        editingInvestment = inv.entity
                                        showInvestmentDialog = true
                                    },
                                shape = AppShapes.panel,
                                color = CanvasLight,
                                border = BorderStroke(0.7.dp, BorderLight)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 11.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(inv.entity.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val subLabel = listOfNotNull(
                                            inv.entity.assetClass.takeIf { it.isNotBlank() },
                                            inv.entity.linkedSubcategory?.takeIf { it.isNotBlank() }?.let { "SIP: $it" } ?: "Pre-MyFin"
                                        ).joinToString(" • ")
                                        Text(subLabel, fontSize = 10.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(
                                        text = if (isDiscreet) "••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", inv.currentValue)}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = SoftTeal,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = "Swipe right to edit • Swipe left to delete",
                        fontSize = 10.sp,
                        color = TextMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    val parsedFloatAmt = (floatAmountText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                    val initialClaim = if (selectedFloatMode == "CLAIM_DUE") parsedFloatAmt else 0.0
                    val initialAdvance = if (selectedFloatMode == "ADVANCE_HELD") parsedFloatAmt else 0.0
                    val parsedFriendLoans = (friendLoansText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                    onSaveProfileOpenings(initialClaim, initialAdvance, parsedFriendLoans)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = AppShapes.pill,
                colors = ButtonDefaults.buttonColors(containerColor = Primary600)
            ) {
                Text("Save Pre-MyFin Data", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = contrastOnColor(Primary600))
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showDebtDialog) {
        DebtFormBottomSheet(
            initialDebt = editingDebt,
            currencySymbol = currencySymbol,
            debtSubcategories = debtSubcategories,
            onDismiss = {
                showDebtDialog = false
                editingDebt = null
            },
            onSave = { debt ->
                onSaveDebt(debt)
                showDebtDialog = false
                editingDebt = null
            },
            onDelete = if (editingDebt != null) {
                { debt ->
                    pendingDeleteDebt = debt
                    showDebtDialog = false
                    editingDebt = null
                }
            } else null
        )
    }

    if (showInvestmentDialog) {
        InvestmentFormBottomSheet(
            initialInvestment = editingInvestment,
            currencySymbol = currencySymbol,
            assetSubcategories = assetSubcategories,
            onDismiss = {
                showInvestmentDialog = false
                editingInvestment = null
            },
            onSave = { inv ->
                onSaveInvestment(inv)
                showInvestmentDialog = false
                editingInvestment = null
            },
            onDelete = if (editingInvestment != null) {
                { inv ->
                    pendingDeleteInvestment = inv
                    showInvestmentDialog = false
                    editingInvestment = null
                }
            } else null
        )
    }

    pendingDeleteDebt?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteDebt = null },
            containerColor = PopupSurface,
            tonalElevation = 0.dp,
            title = { Text("Delete Debt Entry?", fontWeight = FontWeight.Bold, color = TextDark) },
            text = {
                Text(
                    "Remove \"${target.name}\"? Live bank balances and ledger transactions remain untouched.",
                    color = TextMuted,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteDebt(target)
                        pendingDeleteDebt = null
                    }
                ) {
                    Text("Delete", color = Error700, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteDebt = null }) {
                    Text("Cancel", color = TextMuted)
                }
            }
        )
    }

    pendingDeleteInvestment?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteInvestment = null },
            containerColor = PopupSurface,
            tonalElevation = 0.dp,
            title = { Text("Delete Investment Holding?", fontWeight = FontWeight.Bold, color = TextDark) },
            text = {
                Text(
                    "Remove \"${target.name}\"? Live bank balances and ledger transactions remain untouched.",
                    color = TextMuted,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteInvestment(target)
                        pendingDeleteInvestment = null
                    }
                ) {
                    Text("Delete", color = Error700, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteInvestment = null }) {
                    Text("Cancel", color = TextMuted)
                }
            }
        )
    }
}
