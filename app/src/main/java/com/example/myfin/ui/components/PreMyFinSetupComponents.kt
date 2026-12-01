@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.myfin.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.data.DebtEntity
import com.example.myfin.data.DebtHoldingUiModel
import com.example.myfin.data.InvestmentEntity
import com.example.myfin.data.InvestmentHoldingUiModel
import com.example.myfin.ui.theme.*
import java.util.Locale

private val PRE_MYFIN_DEBT_TYPES = listOf(
    "Credit Card", "EMI", "Personal Loan", "Home Loan", "Borrowed", "Pay Later", "Other"
)

private val PRE_MYFIN_ASSET_CLASSES = listOf(
    "Mutual Fund", "Equity", "ETF", "FD/RD", "Gold", "PPF/EPF", "Other"
)

private fun sanitizePreMyFinDecimal(input: String): String {
    val filtered = input.filter { it.isDigit() || it == '.' }
    val parts = filtered.split('.')
    return if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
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
        listOf(
            Triple("SETTLED", "All Settled", "No prior claims or advance held"),
            Triple("CLAIM_DUE", "Company Owes Me", "Pending reimbursement from before MyFin"),
            Triple("ADVANCE_HELD", "Holding Advance", "Company travel/petty float held in bank")
        ).forEach { (mode, title, subtitle) ->
            val isSelected = selectedFloatMode == mode
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onModeChange(mode) },
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) Warning100.copy(alpha = 0.65f) else CanvasLight,
                border = BorderStroke(1.dp, if (isSelected) Warning500 else BorderLight)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = isSelected,
                        onClick = { onModeChange(mode) },
                        colors = RadioButtonDefaults.colors(selectedColor = Warning700),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = TextDark)
                        Text(subtitle, fontSize = 10.5.sp, color = TextMuted)
                    }
                }
            }
        }

        if (selectedFloatMode != "SETTLED") {
            OutlinedTextField(
                value = amountText,
                onValueChange = { onAmountChange(sanitizePreMyFinDecimal(it)) },
                label = {
                    Text(
                        if (selectedFloatMode == "CLAIM_DUE") "Pending Claim Amount ($currencySymbol)"
                        else "Advance Float Held ($currencySymbol)"
                    )
                },
                placeholder = { Text("e.g. 15000") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
        }
    }
}

@Composable
fun PreMyFinDebtDraftDialog(
    initialDebt: DebtEntity?,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (DebtEntity) -> Unit,
    onDelete: ((DebtEntity) -> Unit)? = null
) {
    val context = LocalContext.current
    var name by remember(initialDebt) { mutableStateOf(initialDebt?.name.orEmpty()) }
    var lender by remember(initialDebt) { mutableStateOf(initialDebt?.lenderOrCard.orEmpty()) }
    var debtType by remember(initialDebt) { mutableStateOf(initialDebt?.debtType ?: "Credit Card") }
    var principalText by remember(initialDebt) {
        mutableStateOf(
            if ((initialDebt?.totalPrincipal ?: 0.0) > 0.0) String.format(Locale.US, "%.0f", initialDebt!!.totalPrincipal) else ""
        )
    }
    var paidText by remember(initialDebt) {
        mutableStateOf(
            if ((initialDebt?.manualPaidOffset ?: 0.0) > 0.0) String.format(Locale.US, "%.0f", initialDebt!!.manualPaidOffset) else ""
        )
    }
    var emiText by remember(initialDebt) {
        mutableStateOf(
            if ((initialDebt?.monthlyEmi ?: 0.0) > 0.0) String.format(Locale.US, "%.0f", initialDebt!!.monthlyEmi) else ""
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PopupSurface,
        tonalElevation = 0.dp,
        title = {
            Text(
                text = if (initialDebt == null) "Add Pre-MyFin Debt / Card" else "Edit Debt",
                fontWeight = FontWeight.Bold,
                color = TextDark
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Card / Loan Name") },
                    placeholder = { Text("e.g. HDFC Regalia, Car EMI") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lender,
                    onValueChange = { lender = it },
                    label = { Text("Bank / Lender (Opt.)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PRE_MYFIN_DEBT_TYPES) { type ->
                        val selected = debtType == type
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) Primary50 else CanvasLight,
                            border = BorderStroke(1.dp, if (selected) Primary600 else BorderLight),
                            modifier = Modifier.clickable { debtType = type }
                        ) {
                            Text(
                                text = type,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) PrimaryTextOnSoft else TextDark,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = principalText,
                        onValueChange = { principalText = sanitizePreMyFinDecimal(it) },
                        label = { Text("Total ($currencySymbol)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = paidText,
                        onValueChange = { paidText = sanitizePreMyFinDecimal(it) },
                        label = { Text("Already Paid") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = emiText,
                    onValueChange = { emiText = sanitizePreMyFinDecimal(it) },
                    label = { Text("Monthly EMI (Opt.) ($currencySymbol)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (initialDebt != null && onDelete != null) {
                    TextButton(onClick = { onDelete(initialDebt) }) {
                        Text("Delete", color = Error700, fontWeight = FontWeight.Bold)
                    }
                }
                TextButton(onClick = {
                    val trimmed = name.trim()
                    val principal = principalText.toDoubleOrNull() ?: 0.0
                    if (trimmed.isBlank() || principal <= 0.0) {
                        Toast.makeText(context, "Enter debt name and valid principal amount", Toast.LENGTH_SHORT).show()
                        return@TextButton
                    }
                    onSave(
                        DebtEntity(
                            id = initialDebt?.id ?: 0L,
                            name = trimmed,
                            lenderOrCard = lender.trim(),
                            debtType = debtType,
                            totalPrincipal = principal,
                            manualPaidOffset = paidText.toDoubleOrNull() ?: 0.0,
                            monthlyEmi = emiText.toDoubleOrNull() ?: 0.0,
                            linkedSubcategory = initialDebt?.linkedSubcategory ?: "Credit Cards & EMI",
                            notes = initialDebt?.notes ?: "",
                            isArchived = initialDebt?.isArchived ?: false
                        )
                    )
                }) {
                    Text("Save", fontWeight = FontWeight.Bold, color = Primary600)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextMuted)
            }
        }
    )
}

@Composable
fun PreMyFinInvestmentDraftDialog(
    initialInvestment: InvestmentEntity?,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (InvestmentEntity) -> Unit,
    onDelete: ((InvestmentEntity) -> Unit)? = null
) {
    val context = LocalContext.current
    var name by remember(initialInvestment) { mutableStateOf(initialInvestment?.name.orEmpty()) }
    var assetClass by remember(initialInvestment) { mutableStateOf(initialInvestment?.assetClass ?: "Mutual Fund") }
    var openingText by remember(initialInvestment) {
        mutableStateOf(
            if ((initialInvestment?.openingInvestedAmount ?: 0.0) > 0.0) String.format(Locale.US, "%.0f", initialInvestment!!.openingInvestedAmount) else ""
        )
    }
    var valuationText by remember(initialInvestment) {
        mutableStateOf(
            if ((initialInvestment?.currentValuation ?: 0.0) > 0.0) String.format(Locale.US, "%.0f", initialInvestment!!.currentValuation) else ""
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PopupSurface,
        tonalElevation = 0.dp,
        title = {
            Text(
                text = if (initialInvestment == null) "Add Existing Investment" else "Edit Holding",
                fontWeight = FontWeight.Bold,
                color = TextDark
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Investment Name") },
                    placeholder = { Text("e.g. Nifty 50 Index, PPF, Gold") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PRE_MYFIN_ASSET_CLASSES) { cls ->
                        val selected = assetClass == cls
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) SoftTealLight else CanvasLight,
                            border = BorderStroke(1.dp, if (selected) SoftTeal else BorderLight),
                            modifier = Modifier.clickable { assetClass = cls }
                        ) {
                            Text(
                                text = cls,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) SoftTeal else TextDark,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = openingText,
                        onValueChange = { openingText = sanitizePreMyFinDecimal(it) },
                        label = { Text("Invested ($currencySymbol)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = valuationText,
                        onValueChange = { valuationText = sanitizePreMyFinDecimal(it) },
                        label = { Text("Current Value") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (initialInvestment != null && onDelete != null) {
                    TextButton(onClick = { onDelete(initialInvestment) }) {
                        Text("Delete", color = Error700, fontWeight = FontWeight.Bold)
                    }
                }
                TextButton(onClick = {
                    val trimmed = name.trim()
                    val invested = openingText.toDoubleOrNull() ?: 0.0
                    val currentVal = valuationText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: invested
                    if (trimmed.isBlank() || (invested <= 0.0 && currentVal <= 0.0)) {
                        Toast.makeText(context, "Enter holding name and invested or current value", Toast.LENGTH_SHORT).show()
                        return@TextButton
                    }
                    onSave(
                        InvestmentEntity(
                            id = initialInvestment?.id ?: 0L,
                            name = trimmed,
                            assetClass = assetClass,
                            openingInvestedAmount = invested,
                            currentValuation = currentVal,
                            linkedSubcategory = initialInvestment?.linkedSubcategory,
                            institution = initialInvestment?.institution.orEmpty(),
                            notes = initialInvestment?.notes.orEmpty(),
                            isArchived = initialInvestment?.isArchived ?: false
                        )
                    )
                }) {
                    Text("Save", fontWeight = FontWeight.Bold, color = Primary600)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextMuted)
            }
        }
    )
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
    debtHoldings: List<DebtHoldingUiModel>,
    investmentHoldings: List<InvestmentHoldingUiModel>,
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
        mutableStateOf(if (initAmt > 0.0) String.format(Locale.US, "%.0f", initAmt) else "")
    }
    var friendLoansText by remember(initialFriendLoans) {
        mutableStateOf(if (initialFriendLoans > 0.0) String.format(Locale.US, "%.0f", initialFriendLoans) else "")
    }

    var showDebtDialog by remember { mutableStateOf(false) }
    var editingDebt by remember { mutableStateOf<DebtEntity?>(null) }

    var showInvestmentDialog by remember { mutableStateOf(false) }
    var editingInvestment by remember { mutableStateOf<InvestmentEntity?>(null) }

    val activeDebts = remember(debtHoldings) { debtHoldings.filter { !it.entity.isArchived } }
    val activeInvestments = remember(investmentHoldings) { investmentHoldings.filter { !it.entity.isArchived } }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 28.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    color = Primary50
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = Primary600,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("Pre-MyFin Starting Data", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = TextDark)
                    Text("Configure prior balances without altering Vault cash", fontSize = 11.5.sp, color = TextMuted)
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = CanvasLight,
                border = BorderStroke(0.6.dp, BorderLight)
            ) {
                Text(
                    text = "Only used for balances that existed BEFORE you started logging in MyFin. New trips, loans & EMI payments stay tracked in your ledger.",
                    fontSize = 11.sp,
                    color = TextMuted,
                    lineHeight = 15.sp,
                    modifier = Modifier.padding(10.dp)
                )
            }

            // 1. Corporate Float
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("1. Corporate Float", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = TextDark)
                Text(
                    text = when {
                        liveCorpPending > 0.0 -> "Live: Co. owes $currencySymbol${String.format(Locale.US, "%,.0f", liveCorpPending)}"
                        liveCorpAdvanceHeld > 0.0 -> "Live: Advance $currencySymbol${String.format(Locale.US, "%,.0f", liveCorpAdvanceHeld)}"
                        else -> "Live: Settled"
                    },
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Warning700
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
                Text("2. Friend Loans Receivable", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = TextDark)
                Text(
                    text = "Live Pending: $currencySymbol${String.format(Locale.US, "%,.0f", liveTotalFriendLoans)}",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = SoftTeal
                )
            }
            OutlinedTextField(
                value = friendLoansText,
                onValueChange = { friendLoansText = sanitizePreMyFinDecimal(it) },
                label = { Text("Pre-MyFin Owed by Friends ($currencySymbol)") },
                placeholder = { Text("e.g. 8000 (0 if none)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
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
                    Text("3. Existing Debts & Cards", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = TextDark)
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
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("+ Add Debt", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Primary600)
                }
            }
            if (activeDebts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    activeDebts.forEach { d ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .clickable {
                                    editingDebt = d.entity
                                    showDebtDialog = true
                                },
                            shape = RoundedCornerShape(11.dp),
                            color = CanvasLight,
                            border = BorderStroke(0.7.dp, BorderLight)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(d.entity.name, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(d.entity.debtType, fontSize = 10.sp, color = TextMuted)
                                }
                                Text(
                                    text = "$currencySymbol${String.format(Locale.US, "%,.0f", d.remainingAmount)} left",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Error700
                                )
                            }
                        }
                    }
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
                    Text("4. Existing Investments (Opt.)", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = TextDark)
                    Text(
                        text = "${activeInvestments.size} holdings • Added to Portfolio Net Worth",
                        fontSize = 10.5.sp,
                        color = TextMuted
                    )
                }
                OutlinedButton(
                    onClick = {
                        editingInvestment = null
                        showInvestmentDialog = true
                    },
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("+ Add Holding", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SoftTeal)
                }
            }
            if (activeInvestments.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    activeInvestments.forEach { inv ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .clickable {
                                    editingInvestment = inv.entity
                                    showInvestmentDialog = true
                                },
                            shape = RoundedCornerShape(11.dp),
                            color = CanvasLight,
                            border = BorderStroke(0.7.dp, BorderLight)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(inv.entity.name, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(inv.entity.assetClass, fontSize = 10.sp, color = TextMuted)
                                }
                                Text(
                                    text = "$currencySymbol${String.format(Locale.US, "%,.0f", inv.currentValue)}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SoftTeal
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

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
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Primary600)
            ) {
                Text("Save Pre-MyFin Data", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    if (showDebtDialog) {
        PreMyFinDebtDraftDialog(
            initialDebt = editingDebt,
            currencySymbol = currencySymbol,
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
                    onDeleteDebt(debt)
                    showDebtDialog = false
                    editingDebt = null
                }
            } else null
        )
    }

    if (showInvestmentDialog) {
        PreMyFinInvestmentDraftDialog(
            initialInvestment = editingInvestment,
            currencySymbol = currencySymbol,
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
                    onDeleteInvestment(inv)
                    showInvestmentDialog = false
                    editingInvestment = null
                }
            } else null
        )
    }
}
