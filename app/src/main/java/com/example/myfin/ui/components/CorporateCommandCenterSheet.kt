package com.example.myfin.ui.components

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.myfin.data.CorporateClaimEntity
import com.example.myfin.data.PdfExportManager
import com.example.myfin.data.TransactionClassifier
import com.example.myfin.data.TransactionEntity
import com.example.myfin.data.UserProfile
import com.example.myfin.ui.theme.*
import com.example.myfin.ui.util.CurrencyFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CorporateCommandCenterSheet(
    claims: List<CorporateClaimEntity>,
    allTransactions: List<TransactionEntity>,
    activeAccounts: List<String>,
    userProfile: UserProfile,
    currencySymbol: String,
    isDiscreet: Boolean,
    onCreateClaim: (CorporateClaimEntity, (Long) -> Unit) -> Unit,
    onUpdateStatus: (claim: CorporateClaimEntity, newStatus: String, reimburseAccount: String?, claimTotal: Double) -> Unit,
    onDeleteClaim: (CorporateClaimEntity) -> Unit,
    onAssignTxsToClaim: (txIds: List<Long>, claimId: Long?) -> Unit,
    onAttachReceipt: (txId: Long, android.net.Uri, (Boolean, String) -> Unit) -> Unit,
    onRemoveReceipt: (txId: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val corporateOutlays = remember(allTransactions) {
        allTransactions.filter(TransactionClassifier::isCorporateOutlay).sortedByDescending { it.date }
    }
    val unassignedOutlays = remember(corporateOutlays) {
        corporateOutlays.filter { it.claimId == null }
    }
    val outlaysByClaimId = remember(corporateOutlays) {
        corporateOutlays.groupBy { it.claimId }
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Claims Folders, 1 = Unassigned Outlays
    var showCreateClaimDialog by remember { mutableStateOf(false) }
    var inspectedClaim by remember { mutableStateOf<CorporateClaimEntity?>(null) }
    var receiptTargetTxId by remember { mutableStateOf<Long?>(null) }
    var previewReceiptPath by remember { mutableStateOf<String?>(null) }
    var pendingPdfExportClaim by remember { mutableStateOf<CorporateClaimEntity?>(null) }
    var reimburseConfirmClaim by remember { mutableStateOf<CorporateClaimEntity?>(null) }
    var isExportingPdf by remember { mutableStateOf(false) }
    var showGuideInfo by remember { mutableStateOf(false) }

    val selectedUnassignedIds = remember { mutableStateMapOf<Long, Boolean>() }
    var targetAssignClaimId by remember(claims) { mutableStateOf(claims.firstOrNull { it.status != "REIMBURSED" }?.id ?: claims.firstOrNull()?.id) }

    val receiptPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        val txId = receiptTargetTxId
        receiptTargetTxId = null
        if (uri != null && txId != null) {
            onAttachReceipt(txId, uri) { _, msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val claimToExport = pendingPdfExportClaim
        pendingPdfExportClaim = null
        if (uri != null && claimToExport != null) {
            val claimItems = outlaysByClaimId[claimToExport.id].orEmpty()
            coroutineScope.launch {
                isExportingPdf = true
                try {
                    val ok = PdfExportManager.exportCorporateClaimPacket(
                        context = context,
                        uri = uri,
                        claim = claimToExport,
                        items = claimItems,
                        employeeName = userProfile.displayName,
                        employeeEmail = userProfile.email,
                        currencySymbol = currencySymbol
                    )
                    Toast.makeText(
                        context,
                        if (ok) "HR Claim Packet (.pdf) exported!" else "Failed to export claim packet",
                        Toast.LENGTH_SHORT
                    ).show()
                } finally {
                    isExportingPdf = false
                }
            }
        }
    }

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
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Corporate Command Center",
                        fontSize = 18.5.sp,
                        fontWeight = FontWeight.Black,
                        color = TextDark
                    )
                    Text(
                        text = "Group trip claims, attach receipts & export HR PDF packets",
                        fontSize = 11.5.sp,
                        color = TextMuted
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showGuideInfo = !showGuideInfo }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = "How Corporate Command Center works",
                            tint = if (showGuideInfo) PrimaryAccent else TextMuted
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = TextMuted)
                    }
                }
            }

            if (showGuideInfo) {
                FeatureExplainerCard(
                    title = "How Corporate Claims & HR PDF Packets Work",
                    summary = "Isolates reimbursable work outlays from personal spending so your personal budget & Safe-to-Spend stay accurate.",
                    bullets = listOf(
                        "1. Group into Claim Folders" to "Create a folder per business trip or project and assign unassigned Corporate outlays in one batch.",
                        "2. Private Offline Receipts" to "Attach receipt photos into app-private storage (automatically wiped on vault reset, never uploaded).",
                        "3. 1-Tap HR Claim Packet (.pdf)" to "Exports an A4 summary cover sheet, itemized expense schedule, and scaled receipt image pages ready for finance submission."
                    )
                )
            }

            // Tab Switcher + New Claim Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    0 to "Claim Folders (${claims.size})",
                    1 to "Unassigned (${unassignedOutlays.size})"
                ).forEach { (tabIdx, title) ->
                    val isSel = selectedTab == tabIdx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(AppShapes.pill)
                            .semantics { selected = isSel }
                            .clickable(role = Role.Tab) { selectedTab = tabIdx },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = AppShapes.pill,
                            color = if (isSel) Primary50 else CanvasLight,
                            border = BorderStroke(1.dp, if (isSel) PrimaryAccent else BorderLight)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = title,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) PrimaryTextOnSoft else TextDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "New Claim Folder"
                        ) { showCreateClaimDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier.size(36.dp),
                        shape = CircleShape,
                        color = Primary600
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.CreateNewFolder,
                                contentDescription = "New Claim Folder",
                                tint = contrastOnColor(Primary600),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (isExportingPdf) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = PrimaryAccent)
            }

            if (selectedTab == 0) {
                if (claims.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppShapes.card,
                        color = CanvasLight,
                        border = BorderStroke(0.8.dp, BorderLight)
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.WorkOutline, contentDescription = null, tint = PrimaryAccent, modifier = Modifier.size(32.dp))
                            Text("No Claim Folders Yet", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextDark)
                            Text(
                                text = "Group work travel or client expenses into a Claim Folder, attach offline receipt photos, and export a 1-tap HR PDF packet.",
                                fontSize = 11.5.sp,
                                color = TextMuted
                            )
                            Button(
                                onClick = { showCreateClaimDialog = true },
                                shape = AppShapes.pill,
                                colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                            ) {
                                Text("Create First Claim Folder", fontWeight = FontWeight.Bold, color = contrastOnColor(Primary600))
                            }
                        }
                    }
                } else {
                    claims.forEach { claim ->
                        val claimTxs = outlaysByClaimId[claim.id].orEmpty()
                        val claimTotal = claimTxs.sumOf { it.amount }
                        val receiptCount = claimTxs.count { !it.receiptUri.isNullOrBlank() }
                        val (statusBg, statusFg) = when (claim.status) {
                            "REIMBURSED" -> Success100 to Success700
                            "SUBMITTED" -> Primary50 to PrimaryTextOnSoft
                            else -> Warning100 to Warning700
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(AppShapes.card)
                                .clickable { inspectedClaim = claim },
                            shape = AppShapes.card,
                            color = CardWhite,
                            border = BorderStroke(0.9.dp, BorderLight)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = claim.title,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${claimTxs.size} item(s) • $receiptCount receipt(s)" +
                                                if (claim.tripCode.isNotBlank()) " • ${claim.tripCode}" else "",
                                            fontSize = 11.sp,
                                            color = TextMuted
                                        )
                                    }
                                    Surface(shape = AppShapes.pill, color = statusBg) {
                                        Text(
                                            text = claim.status,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Black,
                                            color = statusFg,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isDiscreet) "$currencySymbol ••••" else CurrencyFormatter.formatWhole(claimTotal, currencySymbol),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Black,
                                        color = TextDark,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                pendingPdfExportClaim = claim
                                                val cleanName = claim.title.replace("[^A-Za-z0-9_-]".toRegex(), "_").take(24)
                                                pdfExportLauncher.launch("HR_Claim_${cleanName}.pdf")
                                            },
                                            shape = AppShapes.pill,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = PrimaryAccent, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("HR PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PrimaryAccent)
                                        }
                                        if (claim.status == "PENDING") {
                                            OutlinedButton(
                                                onClick = { onUpdateStatus(claim, "SUBMITTED", null, claimTotal) },
                                                shape = AppShapes.pill,
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text("Mark Submitted", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PrimaryTextOnSoft)
                                            }
                                        } else if (claim.status == "SUBMITTED") {
                                            Button(
                                                onClick = { reimburseConfirmClaim = claim },
                                                shape = AppShapes.pill,
                                                colors = ButtonDefaults.buttonColors(containerColor = Success500),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text("Reimbursed", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = contrastOnColor(Success500))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (unassignedOutlays.isEmpty()) {
                    Text(
                        text = "All corporate outlays are organized into Claim Folders.",
                        fontSize = 12.5.sp,
                        color = TextMuted,
                        modifier = Modifier.padding(vertical = 18.dp)
                    )
                } else {
                    val chosenIds = selectedUnassignedIds.filterValues { it }.keys.toList()
                    if (claims.isNotEmpty() && chosenIds.isNotEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = AppShapes.panel,
                            color = Primary50,
                            border = BorderStroke(0.8.dp, PrimaryAccent.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val targetClaim = claims.firstOrNull { it.id == targetAssignClaimId } ?: claims.first()
                                Text(
                                    text = "Assign ${chosenIds.size} item(s) to '${targetClaim.title}'",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryTextOnSoft,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        onAssignTxsToClaim(chosenIds, targetClaim.id)
                                        selectedUnassignedIds.clear()
                                        Toast.makeText(context, "Added ${chosenIds.size} outlays to claim", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = AppShapes.pill,
                                    colors = ButtonDefaults.buttonColors(containerColor = Primary600),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text("Assign", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = contrastOnColor(Primary600))
                                }
                            }
                        }
                    } else if (claims.isNotEmpty()) {
                        // Let user choose target claim chip when assigning (open claims first)
                        val orderedClaims = remember(claims) {
                            claims.sortedBy { it.status.equals("REIMBURSED", ignoreCase = true) }
                        }
                        Text("Pick destination claim & select outlays below:", fontSize = 11.sp, color = TextMuted)
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(orderedClaims, key = { it.id }) { c ->
                                val isDest = targetAssignClaimId == c.id
                                FilterChip(
                                    selected = isDest,
                                    onClick = { targetAssignClaimId = c.id },
                                    label = { Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    unassignedOutlays.forEach { tx ->
                        val isChecked = selectedUnassignedIds[tx.id] == true
                        CorporateOutlayRowCard(
                            tx = tx,
                            currencySymbol = currencySymbol,
                            isDiscreet = isDiscreet,
                            selectable = claims.isNotEmpty(),
                            checked = isChecked,
                            onCheckedChange = { selectedUnassignedIds[tx.id] = it },
                            onAttachReceipt = {
                                receiptTargetTxId = tx.id
                                receiptPickerLauncher.launch("image/*")
                            },
                            onPreviewReceipt = { path -> previewReceiptPath = path },
                            onRemoveReceipt = { onRemoveReceipt(tx.id) },
                            onUnassignFromClaim = null
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    // Inspected Claim Detail Modal
    inspectedClaim?.let { currentClaim ->
        val latestClaim = claims.firstOrNull { it.id == currentClaim.id }
        if (latestClaim == null) {
            inspectedClaim = null
        } else {
            val claimItems = outlaysByClaimId[latestClaim.id].orEmpty()
            AppModalBottomSheet(
                onDismissRequest = { inspectedClaim = null },
                cornerRadius = 26.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(latestClaim.title, fontSize = 17.sp, fontWeight = FontWeight.Black, color = TextDark)
                            Text("Status: ${latestClaim.status} • ${claimItems.size} item(s)", fontSize = 11.5.sp, color = TextMuted)
                        }
                        var pendingDeleteClaim by remember(latestClaim.id) { mutableStateOf(false) }
                        IconButton(
                            onClick = { pendingDeleteClaim = true }
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Claim", tint = Error500)
                        }
                        if (pendingDeleteClaim) {
                            AlertDialog(
                                onDismissRequest = { pendingDeleteClaim = false },
                                containerColor = PopupSurface,
                                title = { Text("Delete Claim Folder?", fontWeight = FontWeight.Bold, color = TextDark) },
                                text = {
                                    Text(
                                        "Delete \"${latestClaim.title}\"? Linked work expenses remain in Ledger as unassigned.",
                                        color = TextMuted,
                                        fontSize = 13.sp
                                    )
                                },
                                confirmButton = {
                                    TextButton(
                                        onClick = {
                                            pendingDeleteClaim = false
                                            onDeleteClaim(latestClaim)
                                            inspectedClaim = null
                                        }
                                    ) {
                                        Text("Delete", color = Error700, fontWeight = FontWeight.Bold)
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { pendingDeleteClaim = false }) {
                                        Text("Cancel", color = TextMuted)
                                    }
                                }
                            )
                        }
                    }

                    if (claimItems.isEmpty()) {
                        Text(
                            text = "No outlays assigned yet. Switch to 'Unassigned' to add corporate expenses here.",
                            fontSize = 12.sp,
                            color = TextMuted,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        claimItems.forEach { tx ->
                            CorporateOutlayRowCard(
                                tx = tx,
                                currencySymbol = currencySymbol,
                                isDiscreet = isDiscreet,
                                selectable = false,
                                checked = false,
                                onCheckedChange = {},
                                onAttachReceipt = {
                                    receiptTargetTxId = tx.id
                                    receiptPickerLauncher.launch("image/*")
                                },
                                onPreviewReceipt = { path -> previewReceiptPath = path },
                                onRemoveReceipt = { onRemoveReceipt(tx.id) },
                                onUnassignFromClaim = { onAssignTxsToClaim(listOf(tx.id), null) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }

    // Create Claim Folder Dialog
    if (showCreateClaimDialog) {
        var title by remember { mutableStateOf("") }
        var tripCode by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        AppModalBottomSheet(onDismissRequest = { showCreateClaimDialog = false }, cornerRadius = 24.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("New Corporate Claim Folder", fontSize = 17.sp, fontWeight = FontWeight.Black, color = TextDark)
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Trip / Claim Title") },
                    placeholder = { Text("e.g. Mumbai Client Visit - Dec") },
                    singleLine = true,
                    shape = AppShapes.inputField,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tripCode,
                    onValueChange = { tripCode = it },
                    label = { Text("Reference / Trip Code (Optional)") },
                    singleLine = true,
                    shape = AppShapes.inputField,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("HR / Manager Notes (Optional)") },
                    shape = AppShapes.inputField,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val clean = title.trim()
                        if (clean.isBlank()) {
                            Toast.makeText(context, "Enter a claim title", Toast.LENGTH_SHORT).show()
                        } else {
                            onCreateClaim(
                                CorporateClaimEntity(
                                    title = clean,
                                    tripCode = tripCode.trim(),
                                    notes = notes.trim()
                                )
                            ) { newId ->
                                targetAssignClaimId = newId
                            }
                            showCreateClaimDialog = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = AppShapes.pill,
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600)
                ) {
                    Text("Create Claim Folder", fontWeight = FontWeight.Bold, color = contrastOnColor(Primary600))
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }

    // Reimbursed Confirmation + Auto-Credit Account Selector
    reimburseConfirmClaim?.let { claim ->
        val claimItems = outlaysByClaimId[claim.id].orEmpty()
        val claimTotal = claimItems.sumOf { it.amount }
        var depositAccount by remember(activeAccounts) { mutableStateOf(activeAccounts.firstOrNull().orEmpty()) }
        var alsoCreditLedger by remember { mutableStateOf(claimTotal > 0.0 && activeAccounts.isNotEmpty()) }
        AppModalBottomSheet(onDismissRequest = { reimburseConfirmClaim = null }, cornerRadius = 24.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Mark Claim Reimbursed", fontSize = 17.sp, fontWeight = FontWeight.Black, color = TextDark)
                Text(
                    text = "Settles '${claim.title}' (${CurrencyFormatter.formatWhole(claimTotal, currencySymbol, isDiscreet = isDiscreet)}).",
                    fontSize = 12.sp,
                    color = TextMuted
                )
                if (claimTotal > 0.0 && activeAccounts.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Log Reimbursement Inflow in Ledger", fontSize = 12.5.sp, color = TextDark, fontWeight = FontWeight.Medium)
                        Switch(
                            checked = alsoCreditLedger,
                            onCheckedChange = { alsoCreditLedger = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = contrastOnColor(Primary600),
                                checkedTrackColor = Primary600,
                                uncheckedThumbColor = TextMuted,
                                uncheckedTrackColor = BorderLight
                            )
                        )
                    }
                    if (alsoCreditLedger) {
                        VaultAccountDropdownSelector(
                            label = "Credit Into Vault Account",
                            selectedAccount = depositAccount,
                            accounts = activeAccounts,
                            onSelect = { depositAccount = it }
                        )
                    }
                }
                Button(
                    onClick = {
                        onUpdateStatus(
                            claim,
                            "REIMBURSED",
                            if (alsoCreditLedger) depositAccount else null,
                            claimTotal
                        )
                        reimburseConfirmClaim = null
                        Toast.makeText(context, "Claim marked Reimbursed", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = AppShapes.pill,
                    colors = ButtonDefaults.buttonColors(containerColor = Success500)
                ) {
                    Text("Confirm Reimbursement", fontWeight = FontWeight.Bold, color = contrastOnColor(Success500))
                }
            }
        }
    }

    // Full-Screen App-Private Receipt Image Preview Dialog
    previewReceiptPath?.let { path ->
        val bitmapState by produceState<ImageBitmap?>(initialValue = null, path) {
            value = withContext(Dispatchers.IO) {
                try {
                    val f = File(path)
                    if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
                } catch (_: Exception) {
                    null
                }
            }
        }
        Dialog(onDismissRequest = { previewReceiptPath = null }) {
            Surface(
                shape = AppShapes.card,
                color = PopupSurface,
                border = BorderStroke(1.dp, BorderLight)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Private Vault Receipt", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextDark)
                    if (bitmapState != null) {
                        Image(
                            bitmap = bitmapState!!,
                            contentDescription = "Receipt",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp)
                                .clip(AppShapes.panel)
                        )
                    } else {
                        Text("Receipt image unavailable on device.", fontSize = 12.sp, color = TextMuted)
                    }
                    TextButton(onClick = { previewReceiptPath = null }) {
                        Text("Close", fontWeight = FontWeight.Bold, color = PrimaryAccent)
                    }
                }
            }
        }
    }
}

@Composable
private fun CorporateOutlayRowCard(
    tx: TransactionEntity,
    currencySymbol: String,
    isDiscreet: Boolean,
    selectable: Boolean,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onAttachReceipt: () -> Unit,
    onPreviewReceipt: (String) -> Unit,
    onRemoveReceipt: () -> Unit,
    onUnassignFromClaim: (() -> Unit)?
) {
    val context = LocalContext.current
    val dateStr = remember(tx.date) { SimpleDateFormat("dd MMM", Locale.US).format(Date(tx.date)) }
    val hasReceipt by produceState(initialValue = false, tx.receiptUri, context) {
        value = withContext(Dispatchers.IO) {
            val uriStr = tx.receiptUri?.trim().orEmpty()
            when {
                uriStr.isBlank() -> false
                uriStr.startsWith("content://", ignoreCase = true) -> runCatching {
                    context.contentResolver.openAssetFileDescriptor(android.net.Uri.parse(uriStr), "r")?.use { true } ?: false
                }.getOrDefault(false)
                else -> runCatching { File(uriStr).exists() }.getOrDefault(false)
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = AppShapes.panel,
        color = CanvasLight,
        border = BorderStroke(0.7.dp, BorderLight)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (selectable) {
                Checkbox(checked = checked, onCheckedChange = onCheckedChange)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tx.title.ifBlank { tx.subcategory },
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$dateStr • ${tx.subcategory} • ${tx.accountName}",
                    fontSize = 10.5.sp,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = if (isDiscreet) "$currencySymbol•••" else CurrencyFormatter.formatWhole(tx.amount, currencySymbol),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Black,
                color = TextDark,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            if (hasReceipt) {
                IconButton(onClick = { onPreviewReceipt(tx.receiptUri!!) }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Receipt, contentDescription = "View Receipt", tint = Success500, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onRemoveReceipt, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.LinkOff, contentDescription = "Remove Receipt", tint = TextMuted, modifier = Modifier.size(18.dp))
                }
            } else {
                IconButton(onClick = onAttachReceipt, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.AttachFile, contentDescription = "Attach Receipt", tint = PrimaryAccent, modifier = Modifier.size(18.dp))
                }
            }
            if (onUnassignFromClaim != null) {
                IconButton(onClick = onUnassignFromClaim, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Remove from Claim", tint = Error500, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
