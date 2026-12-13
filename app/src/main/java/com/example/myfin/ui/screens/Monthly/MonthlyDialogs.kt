package com.example.myfin.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.myfin.data.AccountBalanceResult
import com.example.myfin.data.BillVarianceAlert
import com.example.myfin.data.FixedBillEntity
import com.example.myfin.data.TransactionClassifier
import com.example.myfin.data.TransactionEntity
import com.example.myfin.data.TransactionType
import com.example.myfin.data.UserProfile
import com.example.myfin.ui.MonthlyUiState
import com.example.myfin.ui.components.AppModalBottomSheet
import com.example.myfin.ui.components.SharedMonthYearPickerSheet
import com.example.myfin.ui.components.currentAndPastMonthsSelectableDates
import com.example.myfin.ui.components.formatEntryDisplayTitle
import com.example.myfin.ui.components.isDateMillisInFutureMonth
import com.example.myfin.ui.components.resolveMonthAnchorDateMillis
import com.example.myfin.ui.theme.*
import com.example.myfin.ui.util.CurrencyFormatter
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

private val MONTH_NAMES = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

// ============================================================================
// 1. SETTLE FIXED BILL DIALOG
// ============================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettleFixedBillDialog(
    bill: FixedBillEntity,
    activeAccounts: List<AccountBalanceResult>,
    currencySymbol: String,
    onCheckVariance: (suspend (FixedBillEntity, Double) -> BillVarianceAlert?)? = null,
    onDismiss: () -> Unit,
    onConfirm: (Double, Long, Boolean) -> Unit
) {
    val context = LocalContext.current
    val displayBillName = remember(bill.title, bill.subcategory, bill.type) {
        formatEntryDisplayTitle(
            rawTitle = bill.title,
            rawSubcategory = bill.subcategory,
            type = bill.type,
            fallbackTitle = "Commitment"
        )
    }

    val defaultSettleDateMillis = remember(bill.id, bill.month, bill.year, bill.dueDay) {
        resolveMonthAnchorDateMillis(
            year = bill.year,
            month = bill.month,
            preferredDay = bill.dueDay ?: 1
        )
    }

    val formattedDefaultAmount = if (bill.amount % 1.0 == 0.0) bill.amount.toLong().toString() else bill.amount.toString()
    var finalAmountText by remember(bill.id) { mutableStateOf(formattedDefaultAmount) }
    var selectedSettleDateMillis by remember(bill.id) { mutableStateOf(defaultSettleDateMillis) }
    var showSettleDatePicker by remember { mutableStateOf(false) }
    var varianceAlert by remember(bill.id) { mutableStateOf<BillVarianceAlert?>(null) }
    val isBaseSalaryBill = remember(bill) { TransactionClassifier.isBaseSalary(bill) }
    val enteredAmount = finalAmountText.toDoubleOrNull() ?: 0.0
    val isSalaryAmountChanged = isBaseSalaryBill && enteredAmount > 0.0 && abs(enteredAmount - bill.amount) > 0.009
    var baselineUpdateOverride by remember(bill.id) { mutableStateOf<Boolean?>(null) }
    val effectiveUpdateSalaryBaseline = baselineUpdateOverride ?: (enteredAmount > bill.amount)

    LaunchedEffect(finalAmountText, bill) {
        delay(200L)
        val entered = finalAmountText.toDoubleOrNull() ?: 0.0
        if (entered > 0.0 && bill.type == TransactionType.EXPENSE) {
            varianceAlert = if (onCheckVariance != null) {
                onCheckVariance(bill, entered)
            } else if (bill.amount > 0.0) {
                val pct = (((entered - bill.amount) / bill.amount) * 100.0).toInt()
                if (pct >= 15) {
                    BillVarianceAlert(
                        billTitle = displayBillName,
                        enteredAmount = entered,
                        baselineAmount = bill.amount,
                        variancePct = pct
                    )
                } else null
            } else null
        } else {
            varianceAlert = null
        }
    }

    val isToday = remember(selectedSettleDateMillis) {
        val calSelected = Calendar.getInstance().apply { timeInMillis = selectedSettleDateMillis }
        val calNow = Calendar.getInstance()
        calSelected.get(Calendar.YEAR) == calNow.get(Calendar.YEAR) &&
                calSelected.get(Calendar.DAY_OF_YEAR) == calNow.get(Calendar.DAY_OF_YEAR)
    }

    val isYesterday = remember(selectedSettleDateMillis) {
        val calSelected = Calendar.getInstance().apply { timeInMillis = selectedSettleDateMillis }
        val calYesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        calSelected.get(Calendar.YEAR) == calYesterday.get(Calendar.YEAR) &&
                calSelected.get(Calendar.DAY_OF_YEAR) == calYesterday.get(Calendar.DAY_OF_YEAR)
    }

    val formattedDateLabel = remember(selectedSettleDateMillis, isToday, isYesterday) {
        when {
            isToday -> "Today"
            isYesterday -> "Yesterday"
            else -> SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(selectedSettleDateMillis))
        }
    }

    val fundingAccount = remember(bill.accountName, activeAccounts) {
        activeAccounts.find { it.accountName.equals(bill.accountName, ignoreCase = true) }
    }
    val amt = finalAmountText.toDoubleOrNull() ?: bill.amount
    val willBreachMab = bill.type != TransactionType.INCOME &&
            !bill.category.equals("Reimbursements & Claims", ignoreCase = true) &&
            fundingAccount != null && fundingAccount.minBalance > 0.0 &&
            (fundingAccount.currentBalance - amt) < fundingAccount.minBalance

    val destVaultName = bill.toAccountName ?: "Destination"
    val descPrompt = when (bill.type) {
        TransactionType.INCOME -> "Credits ${bill.accountName} vault and logs inflow entry."
        TransactionType.ASSET -> "Deducts from ${bill.accountName} and records under Asset Wealth."
        TransactionType.TRANSFER -> "Sweeps funds from ${bill.accountName} \u2794 $destVaultName."
        TransactionType.CORPORATE -> if (bill.category.equals("Reimbursements & Claims", ignoreCase = true))
            "Credits ${bill.accountName} vault as employer claim reimbursement."
        else
            "Deducts from ${bill.accountName} and records corporate float outlay."
        TransactionType.EXPENSE -> "Deducts from ${bill.accountName} and records expense entry."
    }

    val settleSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    var settleAmountError by remember(bill.id) { mutableStateOf<String?>(null) }
    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = settleSheetState,
        cornerRadius = 26.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 8.dp)
        ) {
                Text(
                    text = "Settle $displayBillName",
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp,
                    color = TextDark
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = descPrompt, fontSize = 12.sp, color = TextMuted)

                if (fundingAccount != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = AppShapes.chip,
                        color = CanvasLight,
                        border = BorderStroke(0.6.dp, BorderLight)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Available in ${fundingAccount.accountName}:",
                                fontSize = 11.sp,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp)
                            )
                            Text(
                                text = "$currencySymbol${String.format(Locale.US, "%,.2f", fundingAccount.currentBalance)}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = TextDark,
                                maxLines = 1,
                                softWrap = false,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }

                if (willBreachMab) {
                    val mabMinFormatted = CurrencyFormatter.formatWhole(
                        amount = fundingAccount?.minBalance ?: 0.0,
                        currencySymbol = currencySymbol
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = AppShapes.panel,
                        color = Error100,
                        border = BorderStroke(0.6.dp, Error500.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "⚠️ MAB Risk: Settling this bill will reduce balance below $mabMinFormatted minimum balance threshold.",
                            fontSize = 10.5.sp,
                            color = Error700,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                OutlinedTextField(
                    value = finalAmountText,
                    onValueChange = { input ->
                        val filtered = input.filter { it.isDigit() || it == '.' }
                        val parts = filtered.split('.')
                        finalAmountText = if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
                        settleAmountError = null
                    },
                    label = { Text(text = "Actual Amount ($currencySymbol)") },
                    isError = settleAmountError != null,
                    supportingText = settleAmountError?.let { msg -> { Text(msg, color = Error700, fontSize = 11.sp) } },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { focusManager.clearFocus() }
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = AppShapes.inputField,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = if (varianceAlert != null) Warning700 else Primary600,
                        unfocusedBorderColor = if (varianceAlert != null) Warning500 else BorderLight,
                        focusedLabelColor = if (varianceAlert != null) Warning700 else Primary600,
                        errorBorderColor = Error700
                    )
                )

                AnimatedVisibility(visible = varianceAlert != null) {
                    varianceAlert?.let { alert ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            shape = AppShapes.panel,
                            color = Warning100,
                            border = BorderStroke(0.7.dp, Warning500.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = "Price Spike",
                                    tint = Warning700,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "+${alert.variancePct}% above typical ($currencySymbol${String.format(Locale.US, "%,.0f", alert.baselineAmount)})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Warning700
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = isSalaryAmountChanged) {
                    val formattedNewAmt = if (enteredAmount % 1.0 == 0.0) {
                        String.format(Locale.US, "%,d", enteredAmount.toLong())
                    } else {
                        String.format(Locale.US, "%,.2f", enteredAmount)
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .clip(AppShapes.card)
                            .clickable { baselineUpdateOverride = !effectiveUpdateSalaryBaseline },
                        shape = AppShapes.card,
                        color = if (effectiveUpdateSalaryBaseline) Primary50 else CanvasLight,
                        border = BorderStroke(
                            0.8.dp,
                            if (effectiveUpdateSalaryBaseline) Primary600.copy(alpha = 0.55f) else BorderLight
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Update monthly salary to $currencySymbol$formattedNewAmt",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Syncs Settings & future AutoPay (turn off for one-time bonus or arrear variance)",
                                    fontSize = 10.5.sp,
                                    color = TextMuted,
                                    lineHeight = 14.sp
                                )
                            }
                            Switch(
                                checked = effectiveUpdateSalaryBaseline,
                                onCheckedChange = { baselineUpdateOverride = it }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text("Payment Date", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = isToday,
                        onClick = { selectedSettleDateMillis = System.currentTimeMillis() },
                        label = { Text("Today", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) },
                        shape = AppShapes.pill,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Primary50,
                            selectedLabelColor = PrimaryTextOnSoft
                        )
                    )

                    FilterChip(
                        selected = isYesterday,
                        onClick = {
                            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
                            selectedSettleDateMillis = cal.timeInMillis
                        },
                        label = { Text("Yesterday", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) },
                        shape = AppShapes.pill,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Primary50,
                            selectedLabelColor = PrimaryTextOnSoft
                        )
                    )

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 32.dp)
                            .clip(AppShapes.pill)
                            .clickable { showSettleDatePicker = true },
                        shape = AppShapes.pill,
                        color = if (!isToday && !isYesterday) Primary50 else CanvasLight,
                        border = BorderStroke(0.8.dp, if (!isToday && !isYesterday) Primary600 else BorderLight)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (!isToday && !isYesterday) formattedDateLabel else "Date",
                                fontSize = 11.sp,
                                fontWeight = if (!isToday && !isYesterday) FontWeight.Bold else FontWeight.Medium,
                                color = if (!isToday && !isYesterday) PrimaryTextOnSoft else TextDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false).padding(end = 4.dp)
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

                val isCrossMonthSettle = remember(selectedSettleDateMillis, bill.month, bill.year) {
                    val cal = Calendar.getInstance().apply { timeInMillis = selectedSettleDateMillis }
                    (cal.get(Calendar.MONTH) + 1) != bill.month || cal.get(Calendar.YEAR) != bill.year
                }
                if (isCrossMonthSettle) {
                    val cal = Calendar.getInstance().apply { timeInMillis = selectedSettleDateMillis }
                    val txMonthLabel = "${MONTH_NAMES[cal.get(Calendar.MONTH)]} ${cal.get(Calendar.YEAR)}"
                    val billMonthLabel = "${MONTH_NAMES[(bill.month - 1).coerceIn(0, 11)]} ${bill.year}"
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = AppShapes.panel,
                        color = Warning100,
                        border = BorderStroke(0.6.dp, Warning500.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = Warning700, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Transaction will be logged in $txMonthLabel while marking $billMonthLabel's AutoPay paid.",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Warning700
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextDark)
                    ) {
                        Text("Cancel", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }

                    Button(
                        onClick = {
                            val parsedAmt = finalAmountText.toDoubleOrNull() ?: 0.0
                            if (parsedAmt <= 0.0) {
                                settleAmountError = "Please enter an amount greater than 0"
                                return@Button
                            }
                            if (isDateMillisInFutureMonth(selectedSettleDateMillis)) {
                                Toast.makeText(context, "Settling in upcoming months is not allowed.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onConfirm(
                                parsedAmt,
                                selectedSettleDateMillis,
                                isSalaryAmountChanged && effectiveUpdateSalaryBaseline
                            )
                        },
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 48.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                    ) {
                        Text("Confirm & Settle", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = contrastOnColor(Primary600))
                    }
                }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    if (showSettleDatePicker) {
        val selectableDates = remember { currentAndPastMonthsSelectableDates() }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedSettleDateMillis,
            selectableDates = selectableDates
        )
        val pickerColors = DatePickerDefaults.colors(containerColor = PopupSurface)
        DatePickerDialog(
            onDismissRequest = { showSettleDatePicker = false },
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
                                Toast.makeText(context, "Upcoming months are blocked for settlement dates.", Toast.LENGTH_SHORT).show()
                                return@TextButton
                            }
                            selectedSettleDateMillis = localCal.timeInMillis
                        }
                        showSettleDatePicker = false
                    }
                ) {
                    Text("Select", fontWeight = FontWeight.Bold, color = PrimaryTextOnSoft)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSettleDatePicker = false }) {
                    Text("Cancel", color = TextDark)
                }
            }
        ) {
            DatePicker(state = datePickerState, colors = pickerColors)
        }
    }
}

// ============================================================================
// 2. DELETE & REVERT CONFIRMATION DIALOGS
// ============================================================================
@Composable
fun DeleteTransactionConfirmDialog(
    tx: TransactionEntity,
    currencySymbol: String,
    isDiscreet: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val amtText = CurrencyFormatter.format(
        amount = tx.amount,
        currencySymbol = currencySymbol,
        decimals = 2,
        isDiscreet = isDiscreet
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PopupSurface,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text("Delete Transaction?", fontWeight = FontWeight.Black, fontSize = 17.sp, color = TextDark)
        },
        text = {
            Text(
                text = "Remove '${tx.title}' ($amtText) from ${tx.accountName}? If linked to an AutoPay commitment, it will revert to Unpaid.",
                fontSize = 13.sp,
                color = TextMuted
            )
        },
        confirmButton = {
            val haptic = LocalHapticFeedback.current
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onConfirm()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Error500),
                shape = AppShapes.pill
            ) {
                Text("Delete", fontWeight = FontWeight.Bold, color = contrastOnColor(Error500))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", fontWeight = FontWeight.Bold, color = TextDark)
            }
        }
    )
}

@Composable
fun DeleteFixedBillConfirmDialog(
    bill: FixedBillEntity,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PopupSurface,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text("Remove Commitment?", fontWeight = FontWeight.Black, fontSize = 17.sp, color = TextDark)
        },
        text = {
            Text(
                text = "Delete '${bill.title.ifBlank { bill.subcategory }}'? Any linked ledger transaction for this month will also be removed.",
                fontSize = 13.sp,
                color = TextMuted
            )
        },
        confirmButton = {
            val haptic = LocalHapticFeedback.current
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onConfirm()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Error500),
                shape = AppShapes.pill
            ) {
                Text("Delete", fontWeight = FontWeight.Bold, color = contrastOnColor(Error500))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", fontWeight = FontWeight.Bold, color = TextDark)
            }
        }
    )
}

@Composable
fun RevertFixedBillConfirmDialog(
    bill: FixedBillEntity,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PopupSurface,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text("Revert to Unpaid?", fontWeight = FontWeight.Black, fontSize = 17.sp, color = TextDark)
        },
        text = {
            Text(
                text = "Mark '${bill.title.ifBlank { bill.subcategory }}' as unpaid and remove its settled transaction from your monthly ledger?",
                fontSize = 13.sp,
                color = TextMuted
            )
        },
        confirmButton = {
            val haptic = LocalHapticFeedback.current
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onConfirm()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Warning500),
                shape = AppShapes.pill
            ) {
                Text("Revert to Unpaid", fontWeight = FontWeight.Bold, color = contrastOnColor(Warning500))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", fontWeight = FontWeight.Bold, color = TextDark)
            }
        }
    )
}

// ============================================================================
// 3. MONTH & YEAR PICKER DIALOG
// ============================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthYearPickerDialog(
    selectedYear: Int,
    selectedMonth: Int,
    onSelectYear: (Int) -> Unit,
    onSelectMonth: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    SharedMonthYearPickerSheet(
        selectedYear = selectedYear,
        selectedMonth = selectedMonth,
        onSelectYear = onSelectYear,
        onSelectMonth = onSelectMonth,
        onDismiss = onDismiss
    )
}

@Composable
private fun DetailItemRow(
    label: String,
    value: String,
    valueColor: Color = TextDark
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp)
        )
        Text(
            text = value,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            softWrap = false,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
    }
}

// ============================================================================
// 4. INFO & ANALYTICS EXPLAINER BOTTOM SHEETS
// ============================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SafeToSpendInfoBottomSheet(
    uiState: MonthlyUiState,
    userProfile: UserProfile,
    isDiscreet: Boolean = false,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val curr = userProfile.currencySymbol
    val mask = { amt: Double -> if (isDiscreet) "$curr ••••" else "$curr${String.format(Locale.US, "%,.0f", amt)}" }
    val maskNeg = { amt: Double -> if (isDiscreet) "$curr ••••" else "-$curr${String.format(Locale.US, "%,.0f", amt)}" }
    val m = uiState.metrics
    val excessAdvanceHeld = uiState.reimbursementStatus.excessAdvanceHeld
    val grossLiquidAboveMab = if (m.grossLiquidAboveMab > 0.0 || m.pendingAutoPayTotal > 0.0) {
        m.grossLiquidAboveMab
    } else {
        m.liquidOperatingCash + excessAdvanceHeld
    }
    val runwayReserved = if (m.runwayReserved > 0.0) {
        m.runwayReserved
    } else {
        (m.liquidOperatingCash - m.safeToSpend).coerceAtLeast(0.0)
    }
    val dailyBurn = if (m.daysUntilPayday > 0 && runwayReserved > 0.0) {
        runwayReserved / m.daysUntilPayday
    } else 0.0

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 24.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 12.dp)
        ) {
            Text("Safe-to-Spend Engine", fontSize = 18.sp, fontWeight = FontWeight.Black, color = TextDark)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Real-time discretionary liquidity after protecting MAB floors, pending AutoPay bills, company advances, and daily runway until payday.",
                fontSize = 12.sp,
                color = TextMuted
            )

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.panel,
                color = CanvasLight,
                border = BorderStroke(0.8.dp, BorderLight)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DetailItemRow("Liquid Cash (Above MAB)", mask(grossLiquidAboveMab))
                    if (m.pendingAutoPayTotal > 0.0) {
                        DetailItemRow(
                            label = "Pending AutoPay Bills",
                            value = maskNeg(m.pendingAutoPayTotal),
                            valueColor = Error700
                        )
                    }
                    if (excessAdvanceHeld > 0.0) {
                        DetailItemRow(
                            label = "Company Advance Held",
                            value = maskNeg(excessAdvanceHeld),
                            valueColor = Warning700
                        )
                    }
                    if (m.daysUntilPayday > 0 && runwayReserved > 0.0) {
                        DetailItemRow(
                            label = "${m.daysUntilPayday}-Day Runway Reserved",
                            value = if (isDiscreet) "$curr ••••" else "-$curr${String.format(Locale.US, "%,.0f", runwayReserved)} ($curr${String.format(Locale.US, "%,.0f", dailyBurn)}/d)",
                            valueColor = Error700
                        )
                    }
                    HorizontalDivider(color = BorderLight.copy(alpha = 0.7f), thickness = 0.6.dp)
                    DetailItemRow(
                        label = "Safe-to-Spend Now",
                        value = mask(m.safeToSpend),
                        valueColor = PrimaryAccent
                    )
                    if (m.safeToSpend <= 0.0 && m.survivalCashRequired > 0.0) {
                        DetailItemRow("Survival Cash Needed", mask(m.survivalCashRequired))
                        DetailItemRow("Available Cash Held", mask(m.survivalCashAvailable))
                        if (m.survivalGap > 0.0) {
                            DetailItemRow(
                                label = "Shortfall Until Payday",
                                value = maskNeg(m.survivalGap),
                                valueColor = SoftRedDark
                            )
                        }
                    }
                    DetailItemRow(
                        label = "Days Until Next Payday",
                        value = if (m.daysUntilPayday == 1) "1 Day" else "${m.daysUntilPayday} Days"
                    )
                    DetailItemRow("Theoretical Budget Cap", mask(m.theoreticalSafeToSpend))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = AppShapes.pill,
                colors = ButtonDefaults.buttonColors(containerColor = Primary600)
            ) {
                Text("Got It", fontWeight = FontWeight.Bold, color = contrastOnColor(Primary600))
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreePillarInfoBottomSheet(
    uiState: MonthlyUiState,
    userProfile: UserProfile,
    isDiscreet: Boolean = false,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val curr = userProfile.currencySymbol
    val mask = { amt: Double -> if (isDiscreet) "$curr ••••" else "$curr${String.format(Locale.US, "%,.0f", amt)}" }
    val maskNeg = { amt: Double -> if (isDiscreet) "$curr ••••" else "-$curr${String.format(Locale.US, "%,.0f", amt)}" }
    val m = uiState.metrics

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 24.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 12.dp)
        ) {
            Text("3-Pillar Cash Flow Breakdown", fontSize = 18.sp, fontWeight = FontWeight.Black, color = TextDark)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Your monthly capital partitioned across Personal Inflow, Lifestyle Burn, and Wealth Allocation.",
                fontSize = 12.sp,
                color = TextMuted
            )

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.panel,
                color = CanvasLight,
                border = BorderStroke(0.8.dp, BorderLight)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DetailItemRow("Pure Personal Inflow", mask(m.personalIncome))
                    DetailItemRow("Lifestyle Expenses", mask(m.lifestyleExpenses))
                    DetailItemRow("Wealth & SIP Assets", mask(m.actualAssets))
                    DetailItemRow("Net Saved After Invest", mask(m.netSavedAfterInvest))
                    if (m.workExpenses > 0.0 || m.corporateReimbursements > 0.0) {
                        HorizontalDivider(color = BorderLight.copy(alpha = 0.7f), thickness = 0.6.dp)
                        DetailItemRow("Paid for Work (Out-of-Pocket)", mask(m.workExpenses))
                        DetailItemRow("Total Cash Out (incl. Work)", mask(m.totalPocketOutflowInclWork))
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = AppShapes.pill,
                colors = ButtonDefaults.buttonColors(containerColor = Primary600)
            ) {
                Text("Close", fontWeight = FontWeight.Bold, color = contrastOnColor(Primary600))
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FortressInfoBottomSheet(
    uiState: MonthlyUiState,
    userProfile: UserProfile,
    isDiscreet: Boolean = false,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val curr = userProfile.currencySymbol
    val mask = { amt: Double -> if (isDiscreet) "$curr ••••" else "$curr${String.format(Locale.US, "%,.0f", amt)}" }
    val maskNeg = { amt: Double -> if (isDiscreet) "$curr ••••" else "-$curr${String.format(Locale.US, "%,.0f", amt)}" }
    val targetDesc = if (userProfile.fortressManualTarget > 0.0) {
        "fixed emergency corpus goal"
    } else {
        "${userProfile.fortressEmergencyMonths.takeIf { it > 0 } ?: 6}-month runway target"
    }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 24.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 12.dp)
        ) {
            Text("Emergency Fortress Reserve", fontSize = 18.sp, fontWeight = FontWeight.Black, color = TextDark)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Tracks your ring-fenced emergency corpus against your $targetDesc.",
                fontSize = 12.sp,
                color = TextMuted
            )

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.panel,
                color = CanvasLight,
                border = BorderStroke(0.8.dp, BorderLight)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DetailItemRow("Fortress Reserve Balance", mask(uiState.fortressFdBalance))
                    DetailItemRow("Target Runway Corpus", mask(uiState.fortressTarget))
                    DetailItemRow("Completion Progress", "${uiState.fortressProgressPercentage}%")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = AppShapes.pill,
                colors = ButtonDefaults.buttonColors(containerColor = Primary600)
            ) {
                Text("Close", fontWeight = FontWeight.Bold, color = contrastOnColor(Primary600))
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BalanceFlowInfoBottomSheet(
    uiState: MonthlyUiState,
    userProfile: UserProfile,
    initialMode: Int = 0,
    isDiscreet: Boolean = false,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val curr = userProfile.currencySymbol
    val mask = { amt: Double -> if (isDiscreet) "$curr ••••" else "$curr${String.format(Locale.US, "%,.0f", amt)}" }
    val maskNeg = { amt: Double -> if (isDiscreet) "$curr ••••" else "-$curr${String.format(Locale.US, "%,.0f", amt)}" }
    val m = uiState.metrics

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 24.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 12.dp)
        ) {
            Text(
                text = if (initialMode == 0) "Opening vs Closing Liquidity" else "Total Vault Net Worth",
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                color = TextDark
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Reconciles your month-start liquid balance with current active bank and cash vaults.",
                fontSize = 12.sp,
                color = TextMuted
            )

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.panel,
                color = CanvasLight,
                border = BorderStroke(0.8.dp, BorderLight)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DetailItemRow("Opening Liquid Balance", mask(m.startLiquidBalance))
                    DetailItemRow("Current Liquid Balance", mask(m.endLiquidBalance))
                    DetailItemRow("Total All-Vault Balance", mask(m.totalVaultBalance))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = AppShapes.pill,
                colors = ButtonDefaults.buttonColors(containerColor = Primary600)
            ) {
                Text("Close", fontWeight = FontWeight.Bold, color = contrastOnColor(Primary600))
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

// ============================================================================
// 5. MONTH-GUARD DIALOGS (FUTURE BLOCK + PAST CONFIRMATION)
// ============================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FutureMonthBlockedDialog(
    targetMonthName: String,
    targetYear: Int,
    actionLabel: String = "log a transaction",
    onSwitchToCurrentMonth: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 26.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 8.dp)
        ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = AppShapes.panel,
                        color = Error100,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.EventBusy,
                                contentDescription = "Blocked",
                                tint = Error700,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Upcoming Month Locked",
                            fontWeight = FontWeight.Black,
                            fontSize = 17.sp,
                            color = TextDark
                        )
                        Text(
                            text = "$targetMonthName $targetYear",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Error700
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "You cannot $actionLabel for $targetMonthName $targetYear yet. Logging realized transactions in upcoming months is blocked.",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = TextDark
                )

                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    shape = AppShapes.panel,
                    color = CanvasLight,
                    border = BorderStroke(0.8.dp, BorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "WHY IT'S BLOCKED",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Black,
                            color = TextMuted,
                            letterSpacing = 0.6.sp
                        )
                        Text(
                            text = "• Live Vault Accuracy: Realized entries immediately change your current bank & vault balances, which reflect actual cash movement today.",
                            fontSize = 11.5.sp,
                            lineHeight = 16.5.sp,
                            color = TextMuted
                        )
                        Text(
                            text = "• Runway & Rollovers: Future-dated entries distort this month's Safe-to-Spend runway and month-end surplus rollovers.",
                            fontSize = 11.5.sp,
                            lineHeight = 16.5.sp,
                            color = TextMuted
                        )
                        Text(
                            text = "• Plan Ahead Safely: Use Budgets in Planner or schedule pending items in AutoPay—then settle them once $targetMonthName $targetYear starts.",
                            fontSize = 11.5.sp,
                            lineHeight = 16.5.sp,
                            color = TextMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(0.9f)
                            .heightIn(min = 48.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextDark)
                    ) {
                        Text("Got It", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }

                    Button(
                        onClick = onSwitchToCurrentMonth,
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 48.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                    ) {
                        Text("Go to Current Month", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = contrastOnColor(Primary600))
                    }
                }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PastMonthConfirmDialog(
    targetMonthName: String,
    targetYear: Int,
    actionDescription: String = "log a transaction",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                .padding(horizontal = 22.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = AppShapes.panel,
                    color = Warning100,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Past Month",
                            tint = Warning700,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Log in Past Month?",
                        fontWeight = FontWeight.Black,
                        fontSize = 17.sp,
                        color = TextDark
                    )
                    Text(
                        text = "$targetMonthName $targetYear (Closed Cycle)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Warning700
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "You are about to $actionDescription inside $targetMonthName $targetYear, which is a past month.",
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = TextDark
            )

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = AppShapes.panel,
                color = CanvasLight,
                border = BorderStroke(0.8.dp, BorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "• The entry date will automatically default to $targetMonthName $targetYear so it lands in this cycle's ledger.",
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = TextMuted
                    )
                    Text(
                        text = "• Saving will recalculate $targetMonthName $targetYear metrics and adjust your current vault balances.",
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = TextMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = AppShapes.pill,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextDark)
                ) {
                    Text("Cancel", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                Button(
                    onClick = onConfirm,
                    modifier = Modifier
                        .weight(1.2f)
                        .heightIn(min = 48.dp),
                    shape = AppShapes.pill,
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text("Continue", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = contrastOnColor(Primary600))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
