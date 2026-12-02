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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.ui.text.style.TextAlign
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
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .clickable { onModeChange(mode) },
                    shape = RoundedCornerShape(11.dp),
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
                onValueChange = { onAmountChange(sanitizePreMyFinDecimal(it)) },
                label = {
                    Text(
                        text = if (selectedFloatMode == "CLAIM_DUE") "Claim Amount ($currencySymbol)"
                        else "Advance Held ($currencySymbol)",
                        maxLines = 1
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                Column {
                    Text(
                        text = if (initialDebt == null) "Add Pre-MyFin Debt / Card" else "Edit Debt",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        color = TextDark
                    )
                    Text("Deducted automatically from Net Worth", fontSize = 11.sp, color = TextMuted)
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Card / Loan Name", maxLines = 1) },
                placeholder = { Text("e.g. HDFC Regalia, Car EMI") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = lender,
                onValueChange = { lender = it },
                label = { Text("Bank / Lender (Opt.)", maxLines = 1) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(PRE_MYFIN_DEBT_TYPES) { type ->
                    val selected = debtType == type
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (selected) Primary50 else CanvasLight,
                        border = BorderStroke(1.dp, if (selected) Primary600 else BorderLight),
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .clickable { debtType = type }
                    ) {
                        Text(
                            text = type,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) PrimaryTextOnSoft else TextDark,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = principalText,
                    onValueChange = { principalText = sanitizePreMyFinDecimal(it) },
                    label = { Text("Principal ($currencySymbol)", maxLines = 1) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = paidText,
                    onValueChange = { paidText = sanitizePreMyFinDecimal(it) },
                    label = { Text("Paid So Far ($currencySymbol)", maxLines = 1) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = emiText,
                onValueChange = { emiText = sanitizePreMyFinDecimal(it) },
                label = { Text("Monthly EMI (Opt.) ($currencySymbol)", maxLines = 1) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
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
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Error700),
                        border = BorderStroke(1.dp, Error500.copy(alpha = 0.5f))
                    ) {
                        Text("Delete", fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    onClick = {
                        val trimmed = name.trim()
                        val principal = principalText.toDoubleOrNull() ?: 0.0
                        if (trimmed.isBlank() || principal <= 0.0) {
                            Toast.makeText(context, "Enter debt name and valid principal amount", Toast.LENGTH_SHORT).show()
                            return@Button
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
                    },
                    modifier = Modifier.weight(1.5f).height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text(if (initialDebt == null) "Save Debt" else "Update Debt", fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                Column {
                    Text(
                        text = if (initialInvestment == null) "Add Existing Investment" else "Edit Holding",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        color = TextDark
                    )
                    Text("Included in Day-1 Portfolio & Net Worth", fontSize = 11.sp, color = TextMuted)
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Investment Name", maxLines = 1) },
                placeholder = { Text("e.g. Nifty 50 Index, PPF, Gold") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(PRE_MYFIN_ASSET_CLASSES) { cls ->
                    val selected = assetClass == cls
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (selected) SoftTealLight else CanvasLight,
                        border = BorderStroke(1.dp, if (selected) SoftTeal else BorderLight),
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .clickable { assetClass = cls }
                    ) {
                        Text(
                            text = cls,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) SoftTeal else TextDark,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = openingText,
                    onValueChange = { openingText = sanitizePreMyFinDecimal(it) },
                    label = { Text("Invested ($currencySymbol)", maxLines = 1) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = valuationText,
                    onValueChange = { valuationText = sanitizePreMyFinDecimal(it) },
                    label = { Text("Current Val ($currencySymbol)", maxLines = 1) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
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
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Error700),
                        border = BorderStroke(1.dp, Error500.copy(alpha = 0.5f))
                    ) {
                        Text("Delete", fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    onClick = {
                        val trimmed = name.trim()
                        val invested = openingText.toDoubleOrNull() ?: 0.0
                        val currentVal = valuationText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: invested
                        if (trimmed.isBlank() || (invested <= 0.0 && currentVal <= 0.0)) {
                            Toast.makeText(context, "Enter holding name and invested or current value", Toast.LENGTH_SHORT).show()
                            return@Button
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
                    },
                    modifier = Modifier.weight(1.5f).height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text(if (initialInvestment == null) "Save Holding" else "Update Holding", fontWeight = FontWeight.Bold, color = Color.White)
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
                            tint = Primary600,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text("Pre-MyFin Starting Data", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = TextDark)
                    Text("Historical starting point • Does not alter Vault cash", fontSize = 11.sp, color = TextMuted)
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
                Text("2. Friend Loans Receivable", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextDark)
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
                label = { Text("Pre-MyFin Owed by Friends ($currencySymbol)", maxLines = 1) },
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
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("+ Add Debt", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Primary600)
                }
            }
            if (activeDebts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    activeDebts.forEach { d ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    editingDebt = d.entity
                                    showDebtDialog = true
                                },
                            shape = RoundedCornerShape(10.dp),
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
                                    Text(d.entity.debtType, fontSize = 10.sp, color = TextMuted)
                                }
                                Text(
                                    text = "$currencySymbol${String.format(Locale.US, "%,.0f", d.remainingAmount)} left",
                                    fontSize = 11.5.sp,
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
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("+ Add Holding", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SoftTeal)
                }
            }
            if (activeInvestments.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    activeInvestments.forEach { inv ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    editingInvestment = inv.entity
                                    showInvestmentDialog = true
                                },
                            shape = RoundedCornerShape(10.dp),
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
                                    Text(inv.entity.assetClass, fontSize = 10.sp, color = TextMuted)
                                }
                                Text(
                                    text = "$currencySymbol${String.format(Locale.US, "%,.0f", inv.currentValue)}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SoftTeal
                                )
                            }
                        }
                    }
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
                    .height(46.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Primary600)
            ) {
                Text("Save Pre-MyFin Data", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
            }

            Spacer(modifier = Modifier.height(8.dp))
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
