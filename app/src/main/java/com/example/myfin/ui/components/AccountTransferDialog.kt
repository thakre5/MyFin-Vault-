package com.example.myfin.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.data.TransferSubtype
import com.example.myfin.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountTransferDialog(
    accounts: List<String>,
    accountTypes: Map<String, String> = emptyMap(),
    currencySymbol: String = "₹",
    initialDateMillis: Long? = null,
    onDismiss: () -> Unit,
    onTransfer: (
        from: String,
        to: String,
        amount: Double,
        note: String,
        subtype: TransferSubtype,
        date: Long,
        isRecurring: Boolean,
        dueDay: Int?
    ) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var amountError by remember { mutableStateOf<String?>(null) }

    var fromAccount by remember { mutableStateOf(accounts.firstOrNull().orEmpty()) }
    var toAccount by remember {
        mutableStateOf(
            accounts.firstOrNull { !it.equals(fromAccount, ignoreCase = true) }
                ?: accounts.getOrNull(1)
                ?: accounts.firstOrNull().orEmpty()
        )
    }

    LaunchedEffect(accounts) {
        if (accounts.isNotEmpty() && fromAccount.isBlank()) {
            fromAccount = accounts.first()
        }
        if (accounts.isNotEmpty() && (toAccount.isBlank() || toAccount.equals(fromAccount, ignoreCase = true))) {
            toAccount = accounts.firstOrNull { !it.equals(fromAccount, ignoreCase = true) }
                ?: accounts.getOrNull(1)
                ?: accounts.first()
        }
    }

    val fromListState = rememberLazyListState()
    val toListState = rememberLazyListState()

    LaunchedEffect(fromAccount, accounts) {
        val idx = accounts.indexOfFirst { it.equals(fromAccount, ignoreCase = true) }
        if (idx >= 0) fromListState.animateScrollToItem(idx)
    }

    LaunchedEffect(toAccount, accounts) {
        val idx = accounts.indexOfFirst { it.equals(toAccount, ignoreCase = true) }
        if (idx >= 0) toListState.animateScrollToItem(idx)
    }

    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    val resolveSubtypeForAccount = remember(accountTypes) {
        { accName: String ->
            val type = accountTypes.entries
                .firstOrNull { it.key.equals(accName, ignoreCase = true) }
                ?.value
                ?.lowercase(Locale.ROOT)
            when {
                type == "fortress" || accName.contains("FORTRESS", ignoreCase = true) || accName.contains("TERTIARY", ignoreCase = true) ->
                    TransferSubtype.WEALTH_ALLOCATION
                type == "commitments" || accName.contains("COMMITMENT", ignoreCase = true) || accName.contains("SECONDARY", ignoreCase = true) ->
                    TransferSubtype.BILL_FUNDING
                type == "cash" || accName.contains("CASH", ignoreCase = true) ->
                    TransferSubtype.CASH_WITHDRAWAL
                else -> TransferSubtype.REBALANCE
            }
        }
    }

    var selectedSubtype by remember(toAccount, resolveSubtypeForAccount) {
        mutableStateOf(resolveSubtypeForAccount(toAccount))
    }

    var isRecurringSweep by remember { mutableStateOf(false) }
    var dueDayText by remember { mutableStateOf("") }

    var selectedDateMillis by remember(initialDateMillis) {
        mutableStateOf(initialDateMillis ?: System.currentTimeMillis())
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

    val hasMultipleAccounts = accounts.size >= 2
    val isSelfTransfer = fromAccount.isNotBlank() && toAccount.isNotBlank() && fromAccount.equals(toAccount, ignoreCase = true)
    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val isTransferValid = hasMultipleAccounts && parsedAmount > 0.0 && fromAccount.isNotBlank() && toAccount.isNotBlank() && !isSelfTransfer

    val notePlaceholder = when (selectedSubtype) {
        TransferSubtype.WEALTH_ALLOCATION -> "e.g., Operating Surplus Sweep into Fortress FDs"
        TransferSubtype.BILL_FUNDING -> "e.g., Payday Funding for Scheduled AutoPay"
        TransferSubtype.CASH_WITHDRAWAL -> "e.g., ATM Cash Withdrawal for Pocket Expenses"
        TransferSubtype.REBALANCE -> "e.g., Liquidity Rebalance for Everyday Burn"
        else -> "e.g., Internal Liquidity Move"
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
                .padding(horizontal = 16.dp)
                .padding(top = 2.dp, bottom = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Internal Vault Transfer",
                        fontWeight = FontWeight.Black,
                        fontSize = 17.sp,
                        color = TextDark
                    )
                    Text(
                        text = "Reallocate cashflow with zero-leakage tracking",
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                }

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

            if (!hasMultipleAccounts) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = AppShapes.chip,
                    color = Warning100,
                    border = BorderStroke(0.6.dp, Warning500.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Warning700, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "At least 2 active accounts are required for an internal transfer.",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Warning700
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Source Account Selector
            Text("Source Vault (From)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
            Spacer(modifier = Modifier.height(5.dp))
            LazyRow(
                state = fromListState,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(accounts) { acc ->
                    val isSel = fromAccount.equals(acc, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(AppShapes.pill)
                            .clickable(role = Role.Button) {
                                fromAccount = acc
                                if (toAccount.equals(acc, ignoreCase = true)) {
                                    toAccount = accounts.firstOrNull { !it.equals(acc, ignoreCase = true) }.orEmpty()
                                    selectedSubtype = resolveSubtypeForAccount(toAccount)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier.heightIn(min = 34.dp),
                            shape = AppShapes.pill,
                            color = if (isSel) Primary50 else CardWhite,
                            border = BorderStroke(0.8.dp, if (isSel) Primary600 else BorderLight)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = acc,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) PrimaryTextOnSoft else TextDark
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Destination Account Selector
            Text("Destination Vault (To)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
            Spacer(modifier = Modifier.height(5.dp))
            LazyRow(
                state = toListState,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(accounts) { acc ->
                    val isSel = toAccount.equals(acc, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(AppShapes.pill)
                            .clickable(role = Role.Button) {
                                toAccount = acc
                                if (fromAccount.equals(acc, ignoreCase = true)) {
                                    fromAccount = accounts.firstOrNull { !it.equals(acc, ignoreCase = true) }.orEmpty()
                                }
                                selectedSubtype = resolveSubtypeForAccount(acc)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier.heightIn(min = 34.dp),
                            shape = AppShapes.pill,
                            color = if (isSel) Primary50 else CardWhite,
                            border = BorderStroke(0.8.dp, if (isSel) Primary600 else BorderLight)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = acc,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) PrimaryTextOnSoft else TextDark
                                )
                            }
                        }
                    }
                }
            }

            if (isSelfTransfer && hasMultipleAccounts) {
                Spacer(modifier = Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Error500, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Source and destination vaults must be distinct.", fontSize = 10.sp, color = Error700, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Strategic Subtype Classification Selector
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
                    val isSel = selectedSubtype == subtype
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(AppShapes.pill)
                            .clickable(role = Role.Button) { selectedSubtype = subtype },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier.heightIn(min = 34.dp),
                            shape = AppShapes.pill,
                            color = if (isSel) Primary50 else CardWhite,
                            border = BorderStroke(0.8.dp, if (isSel) Primary600 else BorderLight)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) PrimaryTextOnSoft else TextDark,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Compact Transfer Date Selector
            Text("Transfer Date", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
            Spacer(modifier = Modifier.height(5.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(AppShapes.pill)
                        .clickable(role = Role.Button) {
                            selectedDateMillis = System.currentTimeMillis()
                            if (isRecurringSweep && dueDayText.isBlank()) {
                                dueDayText = Calendar.getInstance().get(Calendar.DAY_OF_MONTH).toString()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier.heightIn(min = 34.dp),
                        shape = AppShapes.pill,
                        color = if (isToday) Primary50 else CardWhite,
                        border = BorderStroke(0.8.dp, if (isToday) Primary600 else BorderLight)
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Today",
                                fontSize = 11.sp,
                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                color = if (isToday) PrimaryTextOnSoft else TextDark
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(AppShapes.pill)
                        .clickable(role = Role.Button) {
                            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
                            selectedDateMillis = cal.timeInMillis
                            if (isRecurringSweep && dueDayText.isBlank()) {
                                dueDayText = cal.get(Calendar.DAY_OF_MONTH).toString()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier.heightIn(min = 34.dp),
                        shape = AppShapes.pill,
                        color = if (isYesterday) Primary50 else CardWhite,
                        border = BorderStroke(0.8.dp, if (isYesterday) Primary600 else BorderLight)
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Yesterday",
                                fontSize = 11.sp,
                                fontWeight = if (isYesterday) FontWeight.Bold else FontWeight.Medium,
                                color = if (isYesterday) PrimaryTextOnSoft else TextDark
                            )
                        }
                    }
                }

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

            Spacer(modifier = Modifier.height(10.dp))

            // Amount Input
            OutlinedTextField(
                value = amountText,
                onValueChange = { input ->
                    val filtered = input.filter { it.isDigit() || it == '.' }
                    val parts = filtered.split('.')
                    amountText = if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
                    amountError = null
                },
                label = { Text("Transfer Amount ($currencySymbol)", fontSize = 12.sp) },
                isError = amountError != null,
                supportingText = amountError?.let { msg -> { Text(msg, color = Error700, fontSize = 11.sp) } },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.inputField,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CardWhite,
                    unfocusedContainerColor = CardWhite,
                    focusedBorderColor = Primary600,
                    unfocusedBorderColor = BorderLight,
                    errorBorderColor = Error700
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Purpose Note Input
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("Purpose Note (Optional)", fontSize = 12.sp) },
                placeholder = { Text(notePlaceholder, fontSize = 11.5.sp, color = TextMuted) },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.inputField,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = { focusManager.clearFocus() }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CardWhite,
                    unfocusedContainerColor = CardWhite,
                    focusedBorderColor = Primary600,
                    unfocusedBorderColor = BorderLight
                )
            )

            // REPEAT AS MONTHLY SWEEP TOGGLE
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
                                text = "Set as Recurring Monthly Sweep",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                            Text(
                                text = "Saves $fromAccount \u2794 $toAccount as AutoPay",
                                fontSize = 10.sp,
                                color = TextMuted
                            )
                        }
                        Switch(
                            checked = isRecurringSweep,
                            onCheckedChange = { checked ->
                                isRecurringSweep = checked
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

                    if (isRecurringSweep) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Monthly Sweep Day (1-31):",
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

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = AppShapes.pill,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextDark)
                ) {
                    Text("Cancel", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                Button(
                    onClick = {
                        if (isDateMillisInFutureMonth(selectedDateMillis)) {
                            Toast.makeText(context, "Transfers in upcoming months are not allowed.", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        if (isTransferValid) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val parsedDueDay = if (isRecurringSweep) {
                                dueDayText.toIntOrNull()?.let { if (it in 1..31) it else null }
                                    ?: Calendar.getInstance().apply { timeInMillis = selectedDateMillis }.get(Calendar.DAY_OF_MONTH)
                            } else null

                            val cleanNote = noteText.trim().ifBlank {
                                when (selectedSubtype) {
                                    TransferSubtype.WEALTH_ALLOCATION -> "Fortress Sweep ($fromAccount \u2794 $toAccount)"
                                    TransferSubtype.BILL_FUNDING -> "Bill Funding ($fromAccount \u2794 $toAccount)"
                                    TransferSubtype.CASH_WITHDRAWAL -> "Cash ATM Withdrawal ($fromAccount \u2794 $toAccount)"
                                    TransferSubtype.REBALANCE -> "Vault Rebalance ($fromAccount \u2794 $toAccount)"
                                    else -> "Vault Transfer ($fromAccount \u2794 $toAccount)"
                                }
                            }

                            onTransfer(
                                fromAccount,
                                toAccount,
                                parsedAmount,
                                cleanNote,
                                selectedSubtype,
                                selectedDateMillis,
                                isRecurringSweep,
                                parsedDueDay
                            )
                            onDismiss()
                        } else {
                            val msg = when {
                                !hasMultipleAccounts -> "At least 2 active accounts are required."
                                isSelfTransfer -> "Source and destination vaults must be distinct."
                                else -> {
                                    amountError = "Enter an amount greater than 0"
                                    "Enter an amount > 0"
                                }
                            }
                            if (amountError == null) {
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp),
                    shape = AppShapes.pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Primary600
                    )
                ) {
                    Text(
                        text = if (isRecurringSweep) "Transfer & Save AutoPay" else "Execute Transfer",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = contrastOnColor(Primary600)
                    )
                }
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
                                Toast.makeText(context, "Upcoming months are blocked for transfers.", Toast.LENGTH_SHORT).show()
                                return@TextButton
                            }
                            selectedDateMillis = localCal.timeInMillis
                            if (isRecurringSweep && dueDayText.isBlank()) {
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
