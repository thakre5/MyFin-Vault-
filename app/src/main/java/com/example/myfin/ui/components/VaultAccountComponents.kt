package com.example.myfin.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.data.AccountBalanceResult
import com.example.myfin.data.AccountEntity
import com.example.myfin.data.FixedBillEntity
import com.example.myfin.data.TransactionClassifier
import com.example.myfin.data.TransactionType
import com.example.myfin.domain.AccountMabRadar
import com.example.myfin.ui.screens.VaultTier
import com.example.myfin.ui.theme.*
import com.example.myfin.ui.util.CurrencyFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class PendingAccountEditConfirmation(
    val originalAccount: AccountBalanceResult,
    val updatedName: String,
    val updatedRole: VaultTier,
    val targetBalance: Double,
    val minBalance: Double,
    val isArchived: Boolean = false
)

fun resolveAccountVaultTier(accountType: String): VaultTier {
    return when {
        accountType.equals("Operating", ignoreCase = true) -> VaultTier.OPERATING
        accountType.equals("Commitments", ignoreCase = true) -> VaultTier.COMMITMENTS
        accountType.equals("Fortress", ignoreCase = true) -> VaultTier.FORTRESS
        accountType.equals("Cash", ignoreCase = true) -> VaultTier.CASH
        else -> VaultTier.OPERATING
    }
}

fun totalPendingBillsForAccount(accountName: String, fixedBills: List<FixedBillEntity>): Double {
    return fixedBills.filter { bill ->
        !bill.isPaid &&
            bill.type != TransactionType.INCOME &&
            !(bill.type == TransactionType.CORPORATE &&
                TransactionClassifier.REIMBURSEMENT_CATEGORIES.any { it.equals(bill.category.trim(), ignoreCase = true) }) &&
            bill.accountName.equals(accountName, ignoreCase = true)
    }.sumOf { it.amount }
}

fun sanitizeSignedDecimalInput(input: String, allowNegative: Boolean = true): String {
    val trimmed = input.trimStart()
    val hasLeadingMinus = allowNegative && trimmed.startsWith('-')
    val unsignedFiltered = trimmed.filter { it.isDigit() || it == '.' }
    val parts = unsignedFiltered.split('.')
    val cleanNumber = if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else unsignedFiltered
    return if (hasLeadingMinus) "-$cleanNumber" else cleanNumber
}

@Composable
fun SharedMatrixMetricCell(
    title: String,
    value: String,
    icon: ImageVector,
    iconColor: Color,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(title, fontSize = 11.sp, color = TextMuted, fontWeight = FontWeight.Medium)
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            value,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = TextDark,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(subtitle, fontSize = 9.5.sp, color = TextMuted)
    }
}

@Composable
fun SharedBankAccountPhysicalCard(
    account: AccountBalanceResult,
    currencySymbol: String,
    tier: VaultTier,
    isSelected: Boolean,
    showRole: Boolean,
    pendingBillsAmount: Double = 0.0,
    isDiscreetMode: Boolean = false,
    projectedMabRadar: AccountMabRadar? = null,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val maskedDigits = remember(account.accountName) {
        val safeHash = abs(account.accountName.hashCode().toLong())
        String.format(Locale.US, "%04d", safeHash % 9000 + 1000)
    }
    val isMabBreached = account.isEffectiveMabBreached(pendingBillsAmount)
    val isProjectedBreach = projectedMabRadar != null &&
        projectedMabRadar.firstBreachDayOffset != null &&
        projectedMabRadar.shortfallToSafeMab > 0.0
    val resolvedBank = remember(account.accountName) { resolveBankVisual(account.accountName) }
    val cardTopTint = if (AppThemeState.isPitchBlack) {
        tier.bgTint
    } else {
        resolvedBank?.softTint ?: tier.bgTint
    }
    val selectedBorderColor = resolvedBank?.accentColor ?: tier.color

    Surface(
        modifier = modifier
            .shadow(
                if (AppThemeState.isPitchBlack) 0.dp else if (isSelected) 4.dp else 1.5.dp,
                RoundedCornerShape(20.dp)
            )
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(20.dp),
        color = CardWhite,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 0.8.dp,
            color = if (isMabBreached) Error500 else if (isSelected) selectedBorderColor else BorderLight.copy(alpha = 0.7f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 150.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            cardTopTint.copy(alpha = if (isSelected) 0.55f else 0.32f),
                            CardWhite
                        )
                    )
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BankCardEmblemBadge(
                        accountName = account.accountName,
                        fallbackIcon = tier.icon,
                        fallbackTint = tier.softTextColor,
                        fallbackBgTint = tier.bgTint,
                        size = 38.dp
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (showRole) {
                            Surface(
                                shape = AppShapes.pill,
                                color = tier.bgTint
                            ) {
                                Text(
                                    text = tier.title,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tier.softTextColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "Edit Account",
                                tint = TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = account.accountName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = TextDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "•••• $maskedDigits",
                        fontSize = 11.sp,
                        color = TextMuted,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                    if (account.minBalance > 0.0) {
                        Text(
                            text = if (isDiscreetMode) "MAB: ••••" else "MAB: ${CurrencyFormatter.formatWhole(account.minBalance, currencySymbol)}",
                            fontSize = 10.sp,
                            color = if (isMabBreached || isProjectedBreach) Error700 else TextMuted,
                            fontWeight = if (isMabBreached || isProjectedBreach) FontWeight.Bold else FontWeight.Normal,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }

            val formattedBalance = remember(account.currentBalance, currencySymbol) {
                val sign = if (account.currentBalance < 0) "-" else ""
                "$sign$currencySymbol${String.format(Locale.US, "%,.2f", abs(account.currentBalance))}"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isDiscreetMode) "••••" else formattedBalance,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black,
                    color = if (account.currentBalance >= 0) TextDark else Error700,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier.weight(1f, fill = false)
                )

                if (isMabBreached || isProjectedBreach) {
                    Spacer(modifier = Modifier.width(6.dp))
                    val breachDateText = projectedMabRadar?.firstBreachDateMillis?.let { ms ->
                        SimpleDateFormat("dd MMM", Locale.US).format(Date(ms))
                    }
                    val pillLabel = when {
                        isMabBreached -> "MAB Shortfall"
                        breachDateText != null -> "Dip $breachDateText"
                        else -> "MAB Risk"
                    }
                    Surface(
                        shape = AppShapes.chip,
                        color = Error100,
                        border = BorderStroke(0.7.dp, Error500.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(Error700)
                            )
                            Text(
                                text = pillLabel,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Error700,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedEditAccountBottomSheet(
    account: AccountBalanceResult,
    currencySymbol: String,
    existingAccounts: List<AccountBalanceResult>,
    onDismiss: () -> Unit,
    onRequestDelete: (AccountEntity) -> Unit,
    onRequestConfirm: (PendingAccountEditConfirmation) -> Unit
) {
    val context = LocalContext.current
    var nameText by remember(account) { mutableStateOf(account.accountName) }
    var selectedRole by remember(account) { mutableStateOf(resolveAccountVaultTier(account.accountType)) }
    var balanceText by remember(account) { mutableStateOf(String.format(Locale.US, "%.2f", account.currentBalance)) }
    val formattedMab = remember(account.minBalance) {
        if (account.minBalance % 1.0 == 0.0) account.minBalance.toLong().toString() else account.minBalance.toString()
    }
    var minBalanceText by remember(account) { mutableStateOf(formattedMab) }
    var isArchivedState by remember(account) { mutableStateOf(account.isArchived) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val parsedBalance = balanceText.toDoubleOrNull()
    val parsedMab = if (minBalanceText.isBlank()) 0.0 else minBalanceText.toDoubleOrNull()
    val canSave = nameText.isNotBlank() && parsedBalance != null && parsedMab != null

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
                .imePadding()
                .padding(horizontal = 22.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Edit: ${account.accountName}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = TextDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = {
                        onRequestDelete(
                            AccountEntity(
                                accountName = account.accountName,
                                startingBalance = account.startingBalance,
                                accountType = account.accountType,
                                minBalance = account.minBalance,
                                isArchived = account.isArchived,
                                sortOrder = account.sortOrder
                            )
                        )
                    }
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Account", tint = Error500, modifier = Modifier.size(20.dp))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = nameText,
                onValueChange = { nameText = it },
                label = { Text("Account Name", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.inputField,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryAccent, unfocusedBorderColor = BorderLight)
            )

            resolveBankVisual(nameText)?.let { matchedBank ->
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = AppShapes.pill,
                    color = if (AppThemeState.isPitchBlack) CanvasLight else matchedBank.softTint,
                    border = BorderStroke(0.8.dp, matchedBank.accentColor.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BankCardEmblemBadge(
                            accountName = nameText,
                            fallbackIcon = selectedRole.icon,
                            fallbackTint = selectedRole.softTextColor,
                            fallbackBgTint = selectedRole.bgTint,
                            size = 24.dp
                        )
                        Text(
                            text = "Matched logo: ${matchedBank.brand.displayName} (local badge)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextDark
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text("Strategic Vault Role", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
            Spacer(modifier = Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VaultTier.entries.forEach { tier ->
                    val isSel = selectedRole == tier
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(AppShapes.pill)
                            .clickable(role = Role.Button) { selectedRole = tier },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = AppShapes.pill,
                            color = if (isSel) tier.color.copy(alpha = 0.14f) else CanvasLight,
                            border = BorderStroke(0.7.dp, if (isSel) tier.color else BorderLight)
                        ) {
                            Text(
                                text = tier.title,
                                fontSize = 11.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSel) tier.softTextColor else TextDark,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = balanceText,
                onValueChange = { balanceText = sanitizeSignedDecimalInput(it, allowNegative = true) },
                label = { Text("Current Balance ($currencySymbol)", fontSize = 12.sp) },
                isError = balanceText.isNotBlank() && parsedBalance == null,
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.inputField,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryAccent, unfocusedBorderColor = BorderLight)
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = minBalanceText,
                onValueChange = { minBalanceText = sanitizeSignedDecimalInput(it, allowNegative = false) },
                label = { Text("Minimum Balance Threshold / MAB ($currencySymbol)", fontSize = 12.sp) },
                isError = minBalanceText.isNotBlank() && parsedMab == null,
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.inputField,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryAccent, unfocusedBorderColor = BorderLight)
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppShapes.inputField)
                    .background(CanvasLight)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Archive Account", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = TextDark)
                    Text("Hide from active vaults and transactions", fontSize = 10.5.sp, color = TextMuted)
                }
                Switch(
                    checked = isArchivedState,
                    onCheckedChange = { isArchivedState = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = contrastOnColor(Primary600),
                        checkedTrackColor = Primary600,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = BorderLight
                    )
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.panel,
                color = Primary50,
                border = BorderStroke(0.7.dp, Primary200)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = PrimaryTextOnSoft, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Modification Impact", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = PrimaryTextOnSoft)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "• Renaming will automatically update all linked transactions and fixed bills.\n• Role changes reallocate this balance in your asset allocation chart.\n• Balance adjustments update starting balances directly without polluting personal cashflow ledgers.",
                        fontSize = 10.5.sp,
                        color = TextDark,
                        lineHeight = 15.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    val cleanName = nameText.trim().uppercase()
                    if (cleanName.isNotBlank() && parsedBalance != null && parsedMab != null) {
                        val nameExists = existingAccounts.any { it.accountName.equals(cleanName, ignoreCase = true) } &&
                            !cleanName.equals(account.accountName, ignoreCase = true)
                        if (nameExists) {
                            Toast.makeText(context, "An account named '$cleanName' already exists", Toast.LENGTH_SHORT).show()
                            return@Button
                        }

                        onRequestConfirm(
                            PendingAccountEditConfirmation(
                                originalAccount = account,
                                updatedName = cleanName,
                                updatedRole = selectedRole,
                                targetBalance = parsedBalance,
                                minBalance = parsedMab.coerceAtLeast(0.0),
                                isArchived = isArchivedState
                            )
                        )
                    }
                },
                enabled = canSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = AppShapes.pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Primary600,
                    contentColor = contrastOnColor(Primary600),
                    disabledContainerColor = Neutral200,
                    disabledContentColor = TextMuted
                )
            ) {
                Text("Save Changes", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
fun SharedConfirmAccountEditDialog(
    confirmation: PendingAccountEditConfirmation,
    currencySymbol: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val isNameChanged = !confirmation.originalAccount.accountName.equals(confirmation.updatedName, ignoreCase = true)
    val isRoleChanged = !confirmation.originalAccount.accountType.equals(confirmation.updatedRole.title, ignoreCase = true)
    val isBalChanged = abs(confirmation.targetBalance - confirmation.originalAccount.currentBalance) >= 0.01
    val isMabChanged = abs(confirmation.minBalance - confirmation.originalAccount.minBalance) >= 0.01
    val isArchiveChanged = confirmation.isArchived != confirmation.originalAccount.isArchived

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PopupSurface,
        tonalElevation = 0.dp,
        title = { Text("Confirm Modifications?", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextDark) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isNameChanged) {
                    Text("• Rename: '${confirmation.originalAccount.accountName}' ➔ '${confirmation.updatedName}'", color = TextDark)
                }
                if (isRoleChanged) {
                    Text("• Strategic Role: '${confirmation.originalAccount.accountType}' ➔ '${confirmation.updatedRole.title}'", color = TextDark)
                }
                if (isBalChanged) {
                    val diff = confirmation.targetBalance - confirmation.originalAccount.currentBalance
                    val sign = if (diff >= 0) "+" else "-"
                    Text(
                        "• Balance Adjustment: $sign$currencySymbol${String.format(Locale.US, "%,.2f", abs(diff))}",
                        color = TextDark,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
                if (isMabChanged) {
                    Text(
                        "• Min Balance (MAB): $currencySymbol${confirmation.minBalance.toInt()}",
                        color = TextDark,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
                if (isArchiveChanged) {
                    Text("• Archive Status: ${if (confirmation.isArchived) "Archived" else "Active"}", color = TextDark)
                }
                if (!isNameChanged && !isRoleChanged && !isBalChanged && !isMabChanged && !isArchiveChanged) {
                    Text("No changes detected.", color = TextMuted)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Primary600),
                shape = AppShapes.pill
            ) {
                Text("Confirm & Apply", fontWeight = FontWeight.Bold, color = contrastOnColor(Primary600))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextDark)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedReorderAccountsBottomSheet(
    accounts: List<AccountBalanceResult>,
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    onSaveOrder: (List<AccountEntity>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    var reorderedList by remember(accounts) { mutableStateOf(accounts) }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 26.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 8.dp)
        ) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextDark)
            Text(subtitle, fontSize = 11.5.sp, color = TextMuted)
            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(
                    items = reorderedList,
                    key = { _, acc -> acc.accountName }
                ) { index, account ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppShapes.panel,
                        color = CanvasLight,
                        border = BorderStroke(0.6.dp, BorderLight)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}. ${account.accountName}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = TextDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            Row {
                                IconButton(
                                    onClick = {
                                        if (index > 0) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val mutable = reorderedList.toMutableList()
                                            val temp = mutable[index]
                                            mutable[index] = mutable[index - 1]
                                            mutable[index - 1] = temp
                                            reorderedList = mutable
                                        }
                                    },
                                    enabled = index > 0,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Default.ArrowUpward,
                                        contentDescription = "Move Up",
                                        tint = if (index > 0) PrimaryAccent else TextMuted.copy(alpha = 0.4f)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        if (index < reorderedList.size - 1) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val mutable = reorderedList.toMutableList()
                                            val temp = mutable[index]
                                            mutable[index] = mutable[index + 1]
                                            mutable[index + 1] = temp
                                            reorderedList = mutable
                                        }
                                    },
                                    enabled = index < reorderedList.size - 1,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Default.ArrowDownward,
                                        contentDescription = "Move Down",
                                        tint = if (index < reorderedList.size - 1) PrimaryAccent else TextMuted.copy(alpha = 0.4f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = {
                    val updatedEntities = reorderedList.mapIndexed { i, acc ->
                        AccountEntity(
                            accountName = acc.accountName,
                            startingBalance = acc.startingBalance,
                            accountType = acc.accountType,
                            minBalance = acc.minBalance,
                            isArchived = acc.isArchived,
                            sortOrder = i
                        )
                    }
                    onSaveOrder(updatedEntities)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = AppShapes.pill,
                colors = ButtonDefaults.buttonColors(containerColor = Primary600)
            ) {
                Text("Save New Order", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = contrastOnColor(Primary600))
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
fun SharedDeleteAccountConfirmDialog(
    account: AccountEntity,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PopupSurface,
        tonalElevation = 0.dp,
        title = { Text("Delete Account?", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextDark) },
        text = {
            Text(
                text = "Are you sure you want to remove '${account.accountName}'? Accounts with linked transactions or AutoPay bills cannot be removed without reassigning.",
                fontSize = 13.sp,
                color = TextMuted
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Error500,
                    contentColor = contrastOnColor(Error500)
                ),
                shape = AppShapes.pill
            ) {
                Text("Delete", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextDark)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedAddAccountBottomSheet(
    subtitle: String,
    currencySymbol: String,
    existingAccounts: List<AccountBalanceResult>,
    onDismiss: () -> Unit,
    onCreate: (name: String, startingBalance: Double, type: String, minBalance: Double) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var selectedTier by remember { mutableStateOf(VaultTier.OPERATING) }
    var balanceText by remember { mutableStateOf("") }
    var minBalanceText by remember { mutableStateOf("0") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val parsedBalance = if (balanceText.isBlank()) 0.0 else balanceText.toDoubleOrNull()
    val parsedMinBalance = if (minBalanceText.isBlank()) 0.0 else minBalanceText.toDoubleOrNull()
    val canCreate = name.isNotBlank() && parsedBalance != null && parsedMinBalance != null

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
                .imePadding()
                .padding(horizontal = 22.dp, vertical = 6.dp)
        ) {
            Text("Add Account", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextDark)
            Spacer(modifier = Modifier.height(2.dp))
            Text(subtitle, fontSize = 11.5.sp, color = TextMuted)

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Account Name (e.g., Primary Salary, Cash Wallet)", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.inputField,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryAccent, unfocusedBorderColor = BorderLight)
            )

            resolveBankVisual(name)?.let { matchedBank ->
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = AppShapes.pill,
                    color = if (AppThemeState.isPitchBlack) CanvasLight else matchedBank.softTint,
                    border = BorderStroke(0.8.dp, matchedBank.accentColor.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BankCardEmblemBadge(
                            accountName = name,
                            fallbackIcon = selectedTier.icon,
                            fallbackTint = selectedTier.softTextColor,
                            fallbackBgTint = selectedTier.bgTint,
                            size = 24.dp
                        )
                        Text(
                            text = "Matched logo: ${matchedBank.brand.displayName} (local badge)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextDark
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text("Strategic Vault Role", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
            Spacer(modifier = Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VaultTier.entries.forEach { tier ->
                    val isSel = selectedTier == tier
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(AppShapes.pill)
                            .clickable(role = Role.Button) { selectedTier = tier },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = AppShapes.pill,
                            color = if (isSel) tier.color.copy(alpha = 0.14f) else CanvasLight,
                            border = BorderStroke(0.7.dp, if (isSel) tier.color else BorderLight)
                        ) {
                            Text(
                                text = tier.title,
                                fontSize = 11.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSel) tier.softTextColor else TextDark,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = balanceText,
                onValueChange = { balanceText = sanitizeSignedDecimalInput(it, allowNegative = true) },
                label = { Text("Starting Balance ($currencySymbol)", fontSize = 12.sp) },
                isError = balanceText.isNotBlank() && parsedBalance == null,
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.inputField,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryAccent, unfocusedBorderColor = BorderLight)
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = minBalanceText,
                onValueChange = { minBalanceText = sanitizeSignedDecimalInput(it, allowNegative = false) },
                label = { Text("Minimum Balance (MAB)", fontSize = 12.sp) },
                isError = minBalanceText.isNotBlank() && parsedMinBalance == null,
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.inputField,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryAccent, unfocusedBorderColor = BorderLight)
            )

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = {
                    val cleanName = name.trim().uppercase()
                    if (cleanName.isNotBlank() && parsedBalance != null && parsedMinBalance != null) {
                        val nameExists = existingAccounts.any { it.accountName.equals(cleanName, ignoreCase = true) }
                        if (nameExists) {
                            Toast.makeText(context, "An account named '$cleanName' already exists", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        onCreate(cleanName, parsedBalance, selectedTier.title, parsedMinBalance.coerceAtLeast(0.0))
                    }
                },
                enabled = canCreate,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = AppShapes.pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Primary600,
                    contentColor = contrastOnColor(Primary600),
                    disabledContainerColor = Neutral200,
                    disabledContentColor = TextMuted
                )
            ) {
                Text("Create Account", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
