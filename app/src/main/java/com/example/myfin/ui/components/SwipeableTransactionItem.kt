package com.example.myfin.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.data.TransactionEntity
import com.example.myfin.data.TransactionType
import com.example.myfin.data.TransferSubtype
import com.example.myfin.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

/**
 * Reusable swipe container matching [SwipeableTransactionItem]'s gesture language:
 * swipe right (`StartToEnd`) triggers Edit (`Primary600`), swipe left (`EndToStart`) triggers Delete (`Error500`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeEditDeleteContainer(
    onSwipeEdit: () -> Unit,
    onSwipeDelete: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    enableEdit: Boolean = true,
    enableDelete: Boolean = true,
    editLabel: String = "Edit",
    deleteLabel: String = "Delete",
    content: @Composable RowScope.() -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val currentOnEdit by rememberUpdatedState(onSwipeEdit)
    val currentOnDelete by rememberUpdatedState(onSwipeDelete)
    var lastTargetValue by remember { mutableStateOf(SwipeToDismissBoxValue.Settled) }

    val dismissState = rememberSwipeToDismissBoxState(
        positionalThreshold = { totalDistance -> totalDistance * 0.35f },
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (enableEdit) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnEdit()
                    }
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    if (enableDelete) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnDelete()
                    }
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    LaunchedEffect(dismissState.targetValue) {
        if (dismissState.targetValue != lastTargetValue && dismissState.targetValue != SwipeToDismissBoxValue.Settled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        lastTargetValue = dismissState.targetValue
    }

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.clip(shape),
        enableDismissFromStartToEnd = enableEdit,
        enableDismissFromEndToStart = enableDelete,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val isSwipingStart = dismissState.targetValue == SwipeToDismissBoxValue.StartToEnd
            val isSwipingEnd = dismissState.targetValue == SwipeToDismissBoxValue.EndToStart

            val backgroundColor by animateColorAsState(
                targetValue = when (dismissState.targetValue) {
                    SwipeToDismissBoxValue.StartToEnd -> if (enableEdit) Primary600 else Color.Transparent
                    SwipeToDismissBoxValue.EndToStart -> if (enableDelete) Error500 else Color.Transparent
                    SwipeToDismissBoxValue.Settled -> Color.Transparent
                },
                animationSpec = tween(200),
                label = "swipeBgColor"
            )

            val iconScale by animateFloatAsState(
                targetValue = if (isSwipingStart || isSwipingEnd) 1.15f else 0.85f,
                animationSpec = tween(150),
                label = "iconScale"
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(backgroundColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                if (direction == SwipeToDismissBoxValue.StartToEnd && enableEdit) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.scale(iconScale)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = contrastOnColor(Primary600).copy(alpha = 0.22f),
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = editLabel,
                                    tint = contrastOnColor(Primary600),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = editLabel,
                            color = contrastOnColor(Primary600),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                    }
                } else if (direction == SwipeToDismissBoxValue.EndToStart && enableDelete) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.scale(iconScale)
                    ) {
                        Text(
                            text = deleteLabel,
                            color = contrastOnColor(Error500),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = contrastOnColor(Error500).copy(alpha = 0.22f),
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = deleteLabel,
                                    tint = contrastOnColor(Error500),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SwipeableTransactionItem(
    transaction: TransactionEntity,
    currencySymbol: String,
    isDiscreet: Boolean = false,
    onTap: (TransactionEntity) -> Unit,
    onEdit: (TransactionEntity) -> Unit,
    onDelete: (TransactionEntity) -> Unit
) {
    val currentTx by rememberUpdatedState(transaction)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnEdit by rememberUpdatedState(onEdit)
    val currentOnDelete by rememberUpdatedState(onDelete)

    val txTitle = currentTx.title.trim()
    val txSubcategory = currentTx.subcategory.trim()
    val txCategory = currentTx.category.trim()
    val txAccountName = currentTx.accountName.trim()
    val txToAccountName = currentTx.toAccountName?.trim()
    val txType = currentTx.type
    val txAmount = currentTx.amount
    val txDate = currentTx.date
    val txLinkedFixedBillId = currentTx.linkedFixedBillId
    val txSubtype = currentTx.transferSubtype
    val txIsSettled = currentTx.isSettled

    val isMasked = isDiscreet || currencySymbol.contains("•")

    SwipeEditDeleteContainer(
        onSwipeEdit = { currentOnEdit(currentTx) },
        onSwipeDelete = { currentOnDelete(currentTx) },
        editLabel = "Edit",
        deleteLabel = "Delete"
    ) {
        val friendlySubcategory = remember(txSubcategory, txType, txSubtype) {
            formatFriendlySubcategory(txSubcategory, txType, txSubtype)
        }

        val displayTitle = remember(txTitle, txSubcategory, txType, txSubtype) {
            formatEntryDisplayTitle(
                rawTitle = txTitle,
                rawSubcategory = txSubcategory,
                type = txType,
                transferSubtype = txSubtype,
                fallbackTitle = "Transaction"
            )
        }

        val bankRouteText = remember(txAccountName, txToAccountName, txType) {
            if (txType == TransactionType.TRANSFER && !txToAccountName.isNullOrBlank()) {
                "${txAccountName.uppercase()} \u2794 ${txToAccountName.uppercase()}"
            } else {
                txAccountName
            }
        }

        val sublineText = remember(txCategory, bankRouteText) {
            if (txCategory.isNotBlank() && bankRouteText.isNotBlank()) {
                "$txCategory • $bankRouteText"
            } else {
                txCategory.ifBlank { bankRouteText }
            }
        }

        val isCorporateInflow = (txType == TransactionType.CORPORATE && txCategory.equals("Reimbursements & Claims", ignoreCase = true)) ||
                (txType == TransactionType.INCOME && txCategory.equals("Reimbursements & Corporate Inflow", ignoreCase = true))

        val isLegacyCorporateOutlay = txType == TransactionType.EXPENSE && txCategory.equals("Work & Professional", ignoreCase = true)
        val isCorporateOutlay = (txType == TransactionType.CORPORATE && !isCorporateInflow) || isLegacyCorporateOutlay

        val categoryIcon = getCategoryIcon(txCategory, txType, txSubtype, txSubcategory, isLegacyCorporateOutlay)

        val (iconTint, iconBg) = when (txType) {
            TransactionType.INCOME -> Success700 to Success100
            TransactionType.EXPENSE -> if (isLegacyCorporateOutlay) (Warning700 to Warning100) else (Error700 to Error100)
            TransactionType.ASSET -> SoftTeal to SoftTealLight
            TransactionType.CORPORATE -> if (isCorporateInflow) (Success700 to Success100) else (Warning700 to Warning100)
            TransactionType.TRANSFER -> TransferAccent to TransferSoft
        }

        val formattedTime = remember(txDate) {
            SimpleDateFormat("hh:mm a", Locale.US).format(Date(txDate))
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction("Edit") {
                            currentOnEdit(currentTx)
                            true
                        },
                        CustomAccessibilityAction("Delete") {
                            currentOnDelete(currentTx)
                            true
                        }
                    )
                }
                .clickable(onClickLabel = "View transaction details") { currentOnTap(currentTx) },
            color = CardWhite
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(AppShapes.chip)
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon,
                        contentDescription = txCategory,
                        tint = iconTint,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = displayTitle,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = TextDark,
                            maxLines = 1,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .basicMarquee(
                                    iterations = 1,
                                    delayMillis = 1500,
                                    initialDelayMillis = 1500,
                                    velocity = 30.dp
                                )
                        )

                        if (isCorporateInflow) {
                            val inflowTag = if (
                                txSubcategory.contains("Advance", ignoreCase = true) ||
                                txTitle.contains("Advance", ignoreCase = true)
                            ) "Advance" else "Claim"
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Success100,
                                border = BorderStroke(0.5.dp, Success500.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = inflowTag,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Success700,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        } else if (isCorporateOutlay) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (txIsSettled) Success100 else Warning100,
                                border = BorderStroke(
                                    0.5.dp,
                                    if (txIsSettled) Success500.copy(alpha = 0.4f) else Warning500.copy(alpha = 0.4f)
                                )
                            ) {
                                Text(
                                    text = if (txIsSettled) "Settled" else "Claimable",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (txIsSettled) Success700 else Warning700,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }

                        if (txLinkedFixedBillId != null) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Primary50,
                                border = BorderStroke(0.5.dp, Primary200)
                            ) {
                                Text(
                                    text = "AutoPay",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryTextOnSoft,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = sublineText,
                        fontSize = 11.sp,
                        color = TextMuted,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .basicMarquee(
                                iterations = 1,
                                delayMillis = 2000,
                                initialDelayMillis = 2000,
                                velocity = 25.dp
                            )
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.Center
                ) {
                    val amountPrefix = when (txType) {
                        TransactionType.EXPENSE -> "-"
                        TransactionType.INCOME -> "+"
                        TransactionType.ASSET -> "•"
                        TransactionType.CORPORATE -> if (isCorporateInflow) "+" else "-"
                        TransactionType.TRANSFER -> "⇄"
                    }

                    val amountColor = when (txType) {
                        TransactionType.INCOME -> Success700
                        TransactionType.EXPENSE -> if (isLegacyCorporateOutlay) Warning700 else TextDark
                        TransactionType.ASSET -> SoftTeal
                        TransactionType.CORPORATE -> if (isCorporateInflow) Success700 else Warning700
                        TransactionType.TRANSFER -> TransferAccent
                    }

                    Text(
                        text = if (isMasked) "${amountPrefix}••••" else "$amountPrefix$currencySymbol${String.format(Locale.US, "%,.2f", txAmount)}",
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        color = amountColor,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = formattedTime,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted.copy(alpha = 0.85f),
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
            }
        }
    }
}

private fun getCategoryIcon(
    category: String,
    type: TransactionType,
    transferSubtype: TransferSubtype = TransferSubtype.NONE,
    subcategory: String = "",
    isLegacyCorporateOutlay: Boolean = false
): ImageVector {
    if (isLegacyCorporateOutlay) return Icons.Default.Work
    return when (type) {
        TransactionType.INCOME -> Icons.AutoMirrored.Filled.TrendingUp
        TransactionType.ASSET -> Icons.Default.Savings
        TransactionType.TRANSFER -> {
            if (transferSubtype == TransferSubtype.CASH_WITHDRAWAL || subcategory.equals("CASH_WITHDRAWAL", ignoreCase = true)) {
                Icons.Default.AccountBalanceWallet
            } else {
                Icons.Default.SyncAlt
            }
        }
        TransactionType.CORPORATE -> when {
            category.equals("Reimbursements & Claims", ignoreCase = true) -> Icons.Default.AccountBalance
            else -> Icons.Default.Work
        }
        TransactionType.EXPENSE -> when (category) {
            "Utilities & Living Bills" -> Icons.Default.Bolt
            "Everyday Living" -> Icons.Default.ShoppingCart
            "Leisure, Trips & Media" -> Icons.Default.FlightTakeoff
            "Health & Medical" -> Icons.Default.LocalHospital
            "Family & Home Support" -> Icons.Default.Favorite
            "Debt & Financial Obligations" -> Icons.Default.CreditCard
            else -> Icons.Default.Receipt
        }
    }
}
