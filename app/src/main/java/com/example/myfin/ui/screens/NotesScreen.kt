package com.example.myfin.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myfin.data.BudgetDao
import com.example.myfin.data.NoteEntity
import com.example.myfin.ui.components.AppModalBottomSheet
import com.example.myfin.ui.components.AppMotion
import com.example.myfin.ui.theme.*
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class NoteChecklistItem(
    val text: String,
    val amount: Double = 0.0,
    val isChecked: Boolean = false
)

private val NOTE_TAGS = listOf("All", "General", "To-Buy", "IOU / Split", "Tax & SIP", "Goals")

private fun tagAccentColor(tag: String): Color = when (tag) {
    "To-Buy" -> Warning500
    "IOU / Split" -> Error500
    "Tax & SIP" -> SoftTeal
    "Goals" -> Primary700
    else -> Primary600
}

private fun tagBadgeBgColor(tag: String): Color = when (tag) {
    "To-Buy" -> Warning100
    "IOU / Split" -> Error100
    "Tax & SIP" -> SoftTealLight
    "Goals" -> Primary100
    else -> Primary50
}

private fun tagBadgeTextColor(tag: String): Color = when (tag) {
    "To-Buy" -> Warning700
    "IOU / Split" -> Error700
    "Tax & SIP" -> SoftTealTextOnSoft
    "Goals" -> PrimaryTextOnSoft
    else -> PrimaryTextOnSoft
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NotesScreen(
    budgetDao: BudgetDao,
    currencySymbol: String = "₹",
    onOpenDrawer: () -> Unit,
    onNavigateBack: () -> Unit = {},
    isDiscreetMode: Boolean = false
) {
    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val allNotes by budgetDao.getAllNotes().collectAsState(initial = emptyList())

    var selectedTag by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var editingNote by remember { mutableStateOf<NoteEntity?>(null) }
    var notePendingDelete by remember { mutableStateOf<NoteEntity?>(null) }
    var defaultNewChecklistMode by remember { mutableStateOf(false) }
    var showEditorSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val parsedChecklistById = remember(allNotes) {
        allNotes.associate { note ->
            note.id to if (note.isChecklist) parseChecklistJson(note.checklistJson) else emptyList()
        }
    }

    val filteredNotes = remember(allNotes, parsedChecklistById, selectedTag, searchQuery) {
        val cleanQuery = searchQuery.trim()
        allNotes.filter { note ->
            val matchesTag = selectedTag == "All" || note.tag.equals(selectedTag, ignoreCase = true)
            val matchesQuery = if (cleanQuery.isBlank()) {
                true
            } else {
                note.title.contains(cleanQuery, ignoreCase = true) ||
                note.content.contains(cleanQuery, ignoreCase = true) ||
                note.tag.contains(cleanQuery, ignoreCase = true) ||
                (note.isChecklist && parsedChecklistById[note.id].orEmpty().any { item ->
                    item.text.contains(cleanQuery, ignoreCase = true)
                })
            }
            matchesTag && matchesQuery
        }
    }

    val totalPendingChecklistValue = remember(allNotes, parsedChecklistById) {
        allNotes.filter { it.isChecklist }.sumOf { note ->
            parsedChecklistById[note.id].orEmpty().filter { !it.isChecked }.sumOf { it.amount }
        }
    }
    val pinnedCount = remember(allNotes) { allNotes.count { it.isPinned } }

    Scaffold(
        containerColor = CanvasLight,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmallFloatingActionButton(
                    onClick = {
                        editingNote = null
                        defaultNewChecklistMode = true
                        showEditorSheet = true
                    },
                    containerColor = Neutral800,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Checklist, contentDescription = "New Checklist", modifier = Modifier.size(20.dp))
                }

                ExtendedFloatingActionButton(
                    onClick = {
                        editingNote = null
                        defaultNewChecklistMode = false
                        showEditorSheet = true
                    },
                    containerColor = Primary600,
                    contentColor = contrastOnColor(Primary600),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Default.EditNote, contentDescription = "New Note")
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New Note", fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp)
        ) {
            // 1. COMPACT TOP BAR
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenDrawer,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = "Drawer",
                            tint = TextDark,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Financial Workspace",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = TextDark,
                            letterSpacing = (-0.3).sp
                        )
                        Text(
                            text = "Memos, Checklists & IOU Ledgers",
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                    }
                }

                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(CardWhite)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Back",
                        tint = TextDark,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            // 2. MIDNIGHT-TO-ROYAL-NAVY WORKSPACE OVERVIEW DECK
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(if (AppThemeState.isPitchBlack) 0.dp else 3.dp, RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                color = Neutral900,
                border = if (AppThemeState.isPitchBlack) BorderStroke(0.8.dp, BorderLight) else null
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Neutral900, Primary900)
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "PENDING CHECKLIST ESTIMATES",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            color = Primary300,
                            letterSpacing = 0.7.sp
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (isDiscreetMode) "••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", totalPendingChecklistValue)}",
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            letterSpacing = (-0.5).sp,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WorkspaceStatChip(label = "Notes", count = allNotes.size.toString(), tint = Primary300)
                        WorkspaceStatChip(label = "Pinned", count = pinnedCount.toString(), tint = HeroWarningText)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 3. SLEEK SEARCH BAR + TAG PILLS
            Surface(
                shape = AppShapes.pill,
                color = CardWhite,
                border = BorderStroke(0.8.dp, BorderLight),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text("Search memos, tags, or checklists...", fontSize = 12.5.sp, color = TextMuted)
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 13.sp, color = TextDark, fontWeight = FontWeight.Medium),
                            cursorBrush = SolidColor(PrimaryAccent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear",
                                tint = TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                NOTE_TAGS.forEach { tag ->
                    val isSelected = selectedTag == tag
                    val chipColor = if (tag == "All") Primary600 else tagAccentColor(tag)
                    val animTagBg by animateColorAsState(
                        targetValue = if (isSelected) chipColor else CardWhite,
                        animationSpec = tween(240, easing = AppMotion.EmphasizedDecelerate),
                        label = "noteTagBg"
                    )
                    val animTagBorder by animateColorAsState(
                        targetValue = if (isSelected) chipColor else BorderLight,
                        animationSpec = tween(240, easing = AppMotion.EmphasizedDecelerate),
                        label = "noteTagBorder"
                    )
                    val animTagText by animateColorAsState(
                        targetValue = if (isSelected) contrastOnColor(chipColor) else TextDark,
                        animationSpec = tween(240, easing = AppMotion.EmphasizedDecelerate),
                        label = "noteTagText"
                    )
                    Surface(
                        shape = AppShapes.pill,
                        color = animTagBg,
                        border = BorderStroke(0.8.dp, animTagBorder),
                        modifier = Modifier
                            .clip(AppShapes.pill)
                            .clickable { selectedTag = tag }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (tag != "All") {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) animTagText else chipColor)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                            }
                            Text(
                                text = tag,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = animTagText
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 4. NOTES LIST OR EMPTY / STARTER TEMPLATES
            if (allNotes.isEmpty()) {
                StarterTemplatesEmptyState(
                    onCreateFromTemplate = { templateTitle, templateTag, isChecklist, items ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        coroutineScope.launch {
                            try {
                                budgetDao.insertNote(
                                    NoteEntity(
                                        title = templateTitle,
                                        content = "",
                                        tag = templateTag,
                                        isPinned = false,
                                        isChecklist = isChecklist,
                                        checklistJson = encodeChecklistJson(items),
                                        updatedAt = System.currentTimeMillis()
                                    )
                                )
                            } catch (_: Exception) {
                                snackbarHostState.showSnackbar("Unable to save note")
                            }
                        }
                    }
                )
            } else if (filteredNotes.isEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    shape = AppShapes.card,
                    color = CardWhite,
                    border = BorderStroke(0.8.dp, BorderLight)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No matching notes",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Try clearing your search text or tag filter",
                            fontSize = 11.5.sp,
                            color = TextMuted
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        TextButton(
                            onClick = {
                                selectedTag = "All"
                                searchQuery = ""
                            }
                        ) {
                            Text("Clear Filters", color = PrimaryAccent, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredNotes, key = { it.id }) { note ->
                        val parsedItems = parsedChecklistById[note.id].orEmpty()
                        NoteCardItem(
                            note = note,
                            preParsedChecklist = parsedItems,
                            currencySymbol = currencySymbol,
                            isDiscreetMode = isDiscreetMode,
                            onClick = {
                                editingNote = note
                                defaultNewChecklistMode = note.isChecklist
                                showEditorSheet = true
                            },
                            onTogglePin = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                coroutineScope.launch {
                                    try {
                                        budgetDao.updateNotePin(note.id, !note.isPinned)
                                    } catch (_: Exception) {
                                        snackbarHostState.showSnackbar("Unable to update pin state")
                                    }
                                }
                            },
                            onDelete = {
                                notePendingDelete = note
                            },
                            onToggleChecklistItem = { itemIndex ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val list = parsedItems.toMutableList()
                                if (itemIndex in list.indices) {
                                    val target = list[itemIndex]
                                    list[itemIndex] = target.copy(isChecked = !target.isChecked)
                                    coroutineScope.launch {
                                        try {
                                            budgetDao.insertNote(
                                                note.copy(
                                                    checklistJson = encodeChecklistJson(list),
                                                    updatedAt = note.updatedAt
                                                )
                                            )
                                        } catch (_: Exception) {
                                            snackbarHostState.showSnackbar("Unable to update checklist item")
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    // Delete Note Confirmation Dialog
    notePendingDelete?.let { noteToDelete ->
        AlertDialog(
            onDismissRequest = { notePendingDelete = null },
            containerColor = PopupSurface,
            tonalElevation = 0.dp,
            title = { Text("Delete Note?", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextDark) },
            text = {
                Text(
                    "Are you sure you want to delete '${noteToDelete.title.ifBlank { "Untitled Note" }}'?",
                    fontSize = 13.sp,
                    color = TextMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val deletedNote = noteToDelete
                        notePendingDelete = null
                        coroutineScope.launch {
                            budgetDao.deleteNote(deletedNote)
                            snackbarHostState.currentSnackbarData?.dismiss()
                            val label = deletedNote.title.ifBlank { "Note" }
                            val result = snackbarHostState.showSnackbar(
                                message = "Deleted \"$label\"",
                                actionLabel = "Undo",
                                duration = SnackbarDuration.Short
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                budgetDao.insertNote(deletedNote)
                            }
                        }
                    },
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
                TextButton(onClick = { notePendingDelete = null }) {
                    Text("Cancel", color = TextDark)
                }
            }
        )
    }

    if (showEditorSheet) {
        NoteEditorModalSheet(
            initialNote = editingNote,
            defaultChecklistMode = defaultNewChecklistMode,
            currencySymbol = currencySymbol,
            isDiscreetMode = isDiscreetMode,
            onDismiss = {
                showEditorSheet = false
                editingNote = null
            },
            onSave = { updatedNote ->
                coroutineScope.launch {
                    budgetDao.insertNote(updatedNote)
                }
                showEditorSheet = false
                editingNote = null
            }
        )
    }
}

@Composable
private fun WorkspaceStatChip(label: String, count: String, tint: Color) {
    Surface(
        shape = AppShapes.chip,
        color = Color.White.copy(alpha = 0.08f),
        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.14f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count,
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
                color = tint,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Text(text = label, fontSize = 10.sp, color = Neutral400, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun StarterTemplatesEmptyState(
    onCreateFromTemplate: (String, String, Boolean, List<NoteChecklistItem>) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(top = 6.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = CardWhite,
            border = BorderStroke(0.8.dp, BorderLight)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(AppShapes.panel)
                        .background(Primary50),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = PrimaryAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Start with a 1-Tap Template",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    color = TextDark
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "Or tap '+ New Note' below to create a blank memo or auto-summing checklist.",
                    fontSize = 11.5.sp,
                    color = TextMuted
                )

                Spacer(modifier = Modifier.height(14.dp))

                TemplateQuickRow(
                    icon = Icons.Default.ShoppingCart,
                    title = "Planned Purchases & Upgrades",
                    subtitle = "Auto-summing shopping & wishlist tracker",
                    tint = Warning700,
                    bgTint = Warning100,
                    onClick = {
                        onCreateFromTemplate(
                            "Planned Purchases",
                            "To-Buy",
                            true,
                            listOf(
                                NoteChecklistItem("Home Router / Accessories", 2500.0, false),
                                NoteChecklistItem("Monthly Bulk Groceries", 4000.0, false)
                            )
                        )
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                TemplateQuickRow(
                    icon = Icons.Default.SwapHoriz,
                    title = "IOU & Split Settlements",
                    subtitle = "Track money lent to friends or pending splits",
                    tint = Error700,
                    bgTint = Error100,
                    onClick = {
                        onCreateFromTemplate(
                            "Pending IOUs & Splits",
                            "IOU / Split",
                            true,
                            listOf(
                                NoteChecklistItem("Dinner Split Receivable", 850.0, false),
                                NoteChecklistItem("Shared Cab / Travel", 400.0, false)
                            )
                        )
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                TemplateQuickRow(
                    icon = Icons.Default.VerifiedUser,
                    title = "Tax & Investment Checklist",
                    subtitle = "Track annual SIP step-ups, ELSS & insurance renewals",
                    tint = SoftTealTextOnSoft,
                    bgTint = SoftTealLight,
                    onClick = {
                        onCreateFromTemplate(
                            "Tax & SIP Checklist",
                            "Tax & SIP",
                            true,
                            listOf(
                                NoteChecklistItem("Index Fund SIP Step-Up", 5000.0, false),
                                NoteChecklistItem("Health Insurance Renewal", 15000.0, false)
                            )
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun TemplateQuickRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    bgTint: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = AppShapes.panel,
        color = CanvasLight,
        border = BorderStroke(0.7.dp, BorderLight),
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppShapes.panel)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(AppShapes.chip)
                    .background(bgTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = TextDark)
                Text(text = subtitle, fontSize = 10.5.sp, color = TextMuted)
            }
            Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun NoteCardItem(
    note: NoteEntity,
    preParsedChecklist: List<NoteChecklistItem>,
    currencySymbol: String,
    isDiscreetMode: Boolean = false,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    onToggleChecklistItem: (Int) -> Unit
) {
    val checklistItems = preParsedChecklist

    val totalAmount = remember(checklistItems) { checklistItems.sumOf { it.amount } }
    val pendingAmount = remember(checklistItems) { checklistItems.filter { !it.isChecked }.sumOf { it.amount } }
    val checkedCount = remember(checklistItems) { checklistItems.count { it.isChecked } }
    val accent = tagAccentColor(note.tag)
    val badgeBg = tagBadgeBgColor(note.tag)
    val badgeText = tagBadgeTextColor(note.tag)

    val dateFormatted = remember(note.updatedAt) {
        SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(Date(note.updatedAt))
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(if (AppThemeState.isPitchBlack) 0.dp else 1.5.dp, AppShapes.card)
            .clip(AppShapes.card)
            .clickable(onClick = onClick),
        shape = AppShapes.card,
        color = CardWhite,
        border = BorderStroke(
            width = if (note.isPinned) 1.2.dp else 0.8.dp,
            color = if (note.isPinned) accent.copy(alpha = 0.6f) else BorderLight
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(accent)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (note.isPinned) {
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = "Pinned",
                                tint = accent,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = note.title.ifBlank { "Untitled Note" },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = AppShapes.pill,
                            color = badgeBg
                        ) {
                            Text(
                                text = note.tag,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = badgeText,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        IconButton(
                            onClick = onTogglePin,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = if (note.isPinned) "Unpin note" else "Pin note",
                                tint = if (note.isPinned) accent else Neutral400,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete ${note.title.ifBlank { "note" }}",
                                tint = Error700.copy(alpha = 0.85f),
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }

                if (note.content.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = note.content,
                        fontSize = 12.5.sp,
                        color = TextMuted,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (note.isChecklist && checklistItems.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))

                    val progress = (checkedCount.toFloat() / checklistItems.size.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = Success500,
                        trackColor = Neutral200
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CanvasLight)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        checklistItems.take(5).forEachIndexed { idx, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 32.dp)
                                    .clickable(role = Role.Checkbox) { onToggleChecklistItem(idx) }
                                    .semantics {
                                        contentDescription = "${item.text}, ${if (item.isChecked) "completed" else "pending"}"
                                    }
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (item.isChecked) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (item.isChecked) Success500 else Neutral400,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = item.text,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (item.isChecked) TextMuted else TextDark,
                                        textDecoration = if (item.isChecked) TextDecoration.LineThrough else null,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (item.amount > 0) {
                                    Text(
                                        text = if (isDiscreetMode) "$currencySymbol••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", item.amount)}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (item.isChecked) TextMuted else TextDark,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
                        }

                        if (checklistItems.size > 5) {
                            Text(
                                text = "+${checklistItems.size - 5} more items...",
                                fontSize = 10.5.sp,
                                color = badgeText,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (note.isChecklist && checklistItems.isNotEmpty()) {
                            "$checkedCount/${checklistItems.size} done • $dateFormatted"
                        } else dateFormatted,
                        fontSize = 10.sp,
                        color = TextMuted
                    )

                    if (note.isChecklist && totalAmount > 0.0) {
                        Surface(
                            shape = AppShapes.pill,
                            color = if (pendingAmount > 0) Warning100 else Success100
                        ) {
                            Text(
                                text = when {
                                    isDiscreetMode && pendingAmount > 0 -> "$currencySymbol•••• Pending"
                                    isDiscreetMode -> "All Settled ($currencySymbol••••)"
                                    pendingAmount > 0 -> "$currencySymbol${String.format(Locale.US, "%,.0f", pendingAmount)} Pending"
                                    else -> "All Settled ($currencySymbol${String.format(Locale.US, "%,.0f", totalAmount)})"
                                },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = if (pendingAmount > 0) Warning700 else Success700,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
private fun NoteEditorModalSheet(
    initialNote: NoteEntity?,
    defaultChecklistMode: Boolean = false,
    currencySymbol: String,
    isDiscreetMode: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (NoteEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val noteKey = initialNote?.id ?: -1L
    var title by remember(noteKey, defaultChecklistMode) { mutableStateOf(initialNote?.title ?: "") }
    var content by remember(noteKey, defaultChecklistMode) { mutableStateOf(initialNote?.content ?: "") }
    var tag by remember(noteKey, defaultChecklistMode) { mutableStateOf(initialNote?.tag ?: "General") }
    var isPinned by remember(noteKey, defaultChecklistMode) { mutableStateOf(initialNote?.isPinned ?: false) }
    var isChecklist by remember(noteKey, defaultChecklistMode) { mutableStateOf(initialNote?.isChecklist ?: defaultChecklistMode) }
    var lastRemovedItem by remember(noteKey, defaultChecklistMode) { mutableStateOf<Pair<Int, NoteChecklistItem>?>(null) }

    val checklistItems = remember(noteKey, defaultChecklistMode) {
        mutableStateListOf<NoteChecklistItem>().apply {
            if (initialNote != null && initialNote.isChecklist) {
                addAll(parseChecklistJson(initialNote.checklistJson))
            }
        }
    }

    var newItemText by remember(noteKey, defaultChecklistMode) { mutableStateOf("") }
    var newItemAmount by remember(noteKey, defaultChecklistMode) { mutableStateOf("") }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        cornerRadius = 26.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialNote == null) "New Workspace Entry" else "Edit Entry",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black,
                    color = TextDark
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = isChecklist,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            isChecklist = !isChecklist
                        },
                        label = { Text("Checklist + Auto-Sum", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Primary50,
                            selectedLabelColor = PrimaryTextOnSoft
                        )
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            isPinned = !isPinned
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = "Pin",
                            tint = if (isPinned) Primary600 else TextMuted
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.inputField,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Primary600,
                    unfocusedBorderColor = BorderLight,
                    focusedLabelColor = Primary600
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                NOTE_TAGS.drop(1).forEach { t ->
                    FilterChip(
                        selected = tag == t,
                        onClick = { tag = t },
                        label = { Text(t, fontSize = 11.sp, fontWeight = if (tag == t) FontWeight.Bold else FontWeight.Medium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Primary50,
                            selectedLabelColor = PrimaryTextOnSoft
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                label = { Text("Notes / Details") },
                minLines = 3,
                maxLines = 6,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.multilineField,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Primary600,
                    unfocusedBorderColor = BorderLight,
                    focusedLabelColor = Primary600
                )
            )

            if (isChecklist) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "CHECKLIST ITEMS (OPTIONAL AMOUNT)",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    color = TextMuted
                )
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newItemText,
                        onValueChange = { newItemText = it },
                        placeholder = { Text("Item name", fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Next
                        ),
                        modifier = Modifier.weight(1.4f),
                        shape = AppShapes.inputField,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Primary600,
                            unfocusedBorderColor = BorderLight
                        )
                    )
                    OutlinedTextField(
                        value = newItemAmount,
                        onValueChange = { input ->
                            val filtered = input.filter { it.isDigit() || it == '.' }
                            val parts = filtered.split('.')
                            newItemAmount = if (parts.size > 1) "${parts[0]}.${parts.drop(1).joinToString("")}" else filtered
                        },
                        placeholder = { Text("$currencySymbol Amt", fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        modifier = Modifier.weight(0.9f),
                        shape = AppShapes.inputField,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Primary600,
                            unfocusedBorderColor = BorderLight
                        )
                    )
                    IconButton(
                        onClick = {
                            if (newItemText.isNotBlank()) {
                                checklistItems.add(
                                    NoteChecklistItem(
                                        text = newItemText.trim(),
                                        amount = newItemAmount.toDoubleOrNull() ?: 0.0,
                                        isChecked = false
                                    )
                                )
                                newItemText = ""
                                newItemAmount = ""
                                lastRemovedItem = null
                            }
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(AppShapes.inputField)
                            .background(Primary600)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add checklist item", tint = contrastOnColor(Primary600))
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                checklistItems.forEachIndexed { index, item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Checkbox(
                                checked = item.isChecked,
                                onCheckedChange = { checked ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    checklistItems[index] = item.copy(isChecked = checked)
                                },
                                colors = CheckboxDefaults.colors(checkedColor = Primary600)
                            )
                            Text(
                                text = item.text,
                                fontSize = 13.sp,
                                color = TextDark,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (item.amount > 0) {
                            Text(
                                text = if (isDiscreetMode) "$currencySymbol••••" else "$currencySymbol${String.format(Locale.US, "%,.0f", item.amount)}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryAccent,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }
                        IconButton(
                            onClick = {
                                val removed = checklistItems.removeAt(index)
                                lastRemovedItem = index to removed
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Remove ${item.text}", tint = Error700, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                lastRemovedItem?.let { (undoIdx, undoItem) ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = AppShapes.chip,
                        color = CanvasLight,
                        border = BorderStroke(0.8.dp, BorderLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Removed '${undoItem.text}'",
                                fontSize = 11.5.sp,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    val insertAt = undoIdx.coerceIn(0, checklistItems.size)
                                    checklistItems.add(insertAt, undoItem)
                                    lastRemovedItem = null
                                }
                            ) {
                                Text("Undo", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = PrimaryAccent)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (newItemText.isNotBlank() && isChecklist) {
                        checklistItems.add(
                            NoteChecklistItem(
                                text = newItemText.trim(),
                                amount = newItemAmount.toDoubleOrNull() ?: 0.0,
                                isChecked = false
                            )
                        )
                    }
                    onSave(
                        NoteEntity(
                            id = initialNote?.id ?: 0L,
                            title = title.trim().ifBlank { if (isChecklist) "Quick Checklist" else "Quick Note" },
                            content = content.trim(),
                            tag = tag,
                            isPinned = isPinned,
                            isChecklist = isChecklist,
                            checklistJson = encodeChecklistJson(checklistItems),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = AppShapes.pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Primary600,
                    contentColor = contrastOnColor(Primary600)
                )
            ) {
                Text("Save Entry", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private fun parseChecklistJson(jsonStr: String): List<NoteChecklistItem> {
    return try {
        val arr = JSONArray(jsonStr)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    NoteChecklistItem(
                        text = obj.optString("text", ""),
                        amount = obj.optDouble("amount", 0.0),
                        isChecked = obj.optBoolean("isChecked", false)
                    )
                )
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun encodeChecklistJson(items: List<NoteChecklistItem>): String {
    val arr = JSONArray()
    items.forEach { item ->
        val obj = JSONObject().apply {
            put("text", item.text)
            put("amount", item.amount)
            put("isChecked", item.isChecked)
        }
        arr.put(obj)
    }
    return arr.toString()
}
