package com.example.myfin.ui.screens

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.myfin.data.CategoryEntity
import com.example.myfin.data.SubcategoryEntity
import com.example.myfin.data.TransactionType
import com.example.myfin.ui.BudgetViewModel
import com.example.myfin.ui.components.AnimatedSegmentedBar
import com.example.myfin.ui.components.AppBottomDock
import com.example.myfin.ui.components.AppModalBottomSheet
import com.example.myfin.ui.components.AppMotion
import com.example.myfin.ui.components.DockFabAction
import com.example.myfin.ui.components.NavigationTarget
import com.example.myfin.ui.components.rememberAutoScrollVisibilityConnection
import com.example.myfin.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MasterDataSetScreen(
    viewModel: BudgetViewModel,
    onOpenDrawer: () -> Unit,
    onNavigateToPlanner: () -> Unit = {},
    onNavigateToVaults: () -> Unit = {},
    onNavigateToMonthly: () -> Unit = {},
    onNavigateToAnalytics: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val uiState by viewModel.monthlyUiState.collectAsState()
    val searchFocusRequester = remember { FocusRequester() }

    var selectedSegment by remember { mutableStateOf(TransactionType.EXPENSE) }
    var searchQuery by remember { mutableStateOf("") }

    val (isDockVisible, scrollConnection) = rememberAutoScrollVisibilityConnection()

    // Bottom Sheets & Dialog States
    var showAddCategorySheet by remember { mutableStateOf(false) }
    var showAddSubcategorySheet by remember { mutableStateOf(false) }
    var categoryToEdit by remember { mutableStateOf<CategoryEntity?>(null) }
    var subcategoryToEdit by remember { mutableStateOf<SubcategoryEntity?>(null) }
    var categoryToDelete by remember { mutableStateOf<CategoryEntity?>(null) }
    var subcategoryToDelete by remember { mutableStateOf<SubcategoryEntity?>(null) }
    var alertNoticeMessage by remember { mutableStateOf<String?>(null) }

    val expandedCategories = remember { mutableStateMapOf<String, Boolean>() }

    val segmentCategories = remember(uiState.masterCategories, selectedSegment) {
        uiState.masterCategories.filter { it.type == selectedSegment }
    }

    val segmentSubcategories = remember(uiState.masterSubcategories, selectedSegment) {
        uiState.masterSubcategories.filter { it.type == selectedSegment }
    }

    // Taxonomy Metrics
    val totalCats = segmentCategories.size
    val totalSubs = segmentSubcategories.size
    val protectedCount = segmentCategories.count { viewModel.protectedCategories.contains(it.name) && !it.isLegacy }
    val customCount = (totalCats - protectedCount).coerceAtLeast(0)

    val segmentColor = when (selectedSegment) {
        TransactionType.EXPENSE -> Error500
        TransactionType.INCOME -> Success500
        TransactionType.ASSET -> SoftTeal
        TransactionType.CORPORATE -> Warning700
        TransactionType.TRANSFER -> PrimaryAccent
    }

    val fabActions = remember {
        listOf(
            DockFabAction(
                icon = Icons.Default.Category,
                label = "Add Category",
                onClick = { showAddCategorySheet = true }
            ),
            DockFabAction(
                icon = Icons.Default.SubdirectoryArrowRight,
                label = "Add Subcategory",
                onClick = { showAddSubcategorySheet = true }
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasLight)
            .nestedScroll(scrollConnection)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. PINNED TOP HEADER
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(2f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CanvasLight)
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp)
                        .padding(top = 6.dp, bottom = 8.dp)
                ) {
                    // Top App Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onOpenDrawer,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = "Drawer",
                                tint = TextDark,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Text(
                            text = "Master Taxonomy",
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp,
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false).padding(horizontal = 6.dp)
                        )

                        Surface(
                            shape = AppShapes.pill,
                            color = CardWhite,
                            border = BorderStroke(0.8.dp, BorderLight.copy(alpha = 0.7f)),
                            shadowElevation = if (AppThemeState.isPitchBlack) 0.dp else 2.dp
                        ) {
                            Text(
                                text = "$totalCats Groups",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryTextOnSoft,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }
                    }

                    // Informational Grace Window Banner
                    AnimatedVisibility(
                        visible = uiState.isTaxonomyBannerVisible,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            shape = AppShapes.panel,
                            color = Warning100.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, Warning500.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = null,
                                    tint = Warning700,
                                    modifier = Modifier.size(18.dp).padding(top = 1.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Corporate Float Segregation Active",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = Warning700
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Work expenses are now isolated under 'Corporate'. Legacy categories remain visible this month and can be renamed or deleted. Untouched legacy items will retire next month.",
                                        fontSize = 11.sp,
                                        color = TextDark,
                                        lineHeight = 15.sp
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.dismissTaxonomyBanner() },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Dismiss notice",
                                        tint = Warning700,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 3-Pillar Taxonomy Metric Card
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(if (AppThemeState.isPitchBlack) 0.dp else 2.dp, AppShapes.card),
                        shape = AppShapes.card,
                        color = CardWhite,
                        border = BorderStroke(1.dp, Primary200)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            CardWhite,
                                            Primary50.copy(alpha = 0.6f)
                                        )
                                    )
                                )
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "CATEGORIES",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextMuted,
                                    letterSpacing = 0.5.sp
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "$totalCats Active",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Black,
                                    color = segmentColor,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .height(24.dp)
                                    .width(1.dp)
                                    .background(BorderLight)
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "SUBCATEGORIES",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextMuted,
                                    letterSpacing = 0.5.sp
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "$totalSubs Mapped",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextDark,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .height(24.dp)
                                    .width(1.dp)
                                    .background(BorderLight)
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "CUSTOM TAGS",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    color = TextMuted,
                                    letterSpacing = 0.5.sp
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "$customCount Custom",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Black,
                                    color = PrimaryAccent,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 4-Way Segment Switcher with Sliding Pill
                    val taxonomySegments = remember {
                        listOf(
                            TransactionType.EXPENSE,
                            TransactionType.INCOME,
                            TransactionType.ASSET,
                            TransactionType.CORPORATE
                        )
                    }
                    AnimatedSegmentedBar(
                        items = taxonomySegments,
                        selectedItem = selectedSegment,
                        onSelect = { selectedSegment = it },
                        labelProvider = { type ->
                            when (type) {
                                TransactionType.EXPENSE -> "Expenses"
                                TransactionType.INCOME -> "Income"
                                TransactionType.ASSET -> "Assets / SIP"
                                TransactionType.CORPORATE -> "Corporate"
                                TransactionType.TRANSFER -> "Transfers"
                            }
                        },
                        activeColorProvider = { type ->
                            when (type) {
                                TransactionType.EXPENSE -> Error500
                                TransactionType.INCOME -> Success500
                                TransactionType.ASSET -> SoftTeal
                                TransactionType.CORPORATE -> Warning700
                                TransactionType.TRANSFER -> TransferAccent
                            }
                        },
                        containerColor = Neutral100,
                        indicatorColor = if (AppThemeState.isPitchBlack) PopupSurface else CardWhite,
                        containerShape = AppShapes.chip,
                        indicatorShape = AppShapes.pill,
                        containerPadding = 2.5.dp,
                        itemVerticalPadding = 6.dp,
                        fontSize = 10.5.sp
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Search Input
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .clip(AppShapes.pill)
                            .clickable { searchFocusRequester.requestFocus() },
                        shape = AppShapes.pill,
                        color = CardWhite,
                        border = BorderStroke(0.8.dp, BorderLight)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(8.dp))

                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text("Filter categories & subcategories...", color = TextMuted, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                val searchFocusManager = LocalFocusManager.current
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { searchFocusManager.clearFocus() }),
                                    textStyle = TextStyle(fontSize = 12.5.sp, color = TextDark, fontWeight = FontWeight.Medium),
                                    cursorBrush = SolidColor(PrimaryAccent),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(searchFocusRequester)
                                )
                            }

                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(44.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search", tint = TextMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(CanvasLight, CanvasLight.copy(alpha = 0f))
                            )
                        )
                )
            }

            // 2. CATEGORY & SUBCATEGORY TREE WITH DIRECTIONAL SEGMENT SWITCH
            AnimatedContent(
                targetState = selectedSegment,
                label = "masterDataSegmentTransition",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                transitionSpec = {
                    val segOrder = listOf(
                        TransactionType.EXPENSE,
                        TransactionType.INCOME,
                        TransactionType.ASSET,
                        TransactionType.CORPORATE
                    )
                    AppMotion.directionalSlide(
                        isForward = segOrder.indexOf(targetState) >= segOrder.indexOf(initialState),
                        slideFraction = 0.14f,
                        durationMillis = 300
                    )
                }
            ) { targetSeg ->
                val targetSegCats = remember(uiState.masterCategories, targetSeg) {
                    uiState.masterCategories.filter { it.type == targetSeg }
                }
                val targetSegSubs = remember(uiState.masterSubcategories, targetSeg) {
                    uiState.masterSubcategories.filter { it.type == targetSeg }
                }
                val subsByParentMap = remember(targetSegSubs) {
                    targetSegSubs.groupBy { it.parentCategory.trim().lowercase() }
                }
                val targetFilteredCats = remember(targetSegCats, targetSegSubs, searchQuery) {
                    if (searchQuery.isBlank()) {
                        targetSegCats
                    } else {
                        val matchingSubParents = targetSegSubs
                            .filter { it.name.contains(searchQuery, ignoreCase = true) }
                            .map { it.parentCategory.trim().lowercase() }
                            .toSet()
                        targetSegCats.filter {
                            it.name.contains(searchQuery, ignoreCase = true) ||
                                matchingSubParents.contains(it.name.trim().lowercase())
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    contentPadding = PaddingValues(
                        top = 4.dp,
                        bottom = 116.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    )
                ) {
                    if (targetFilteredCats.isEmpty()) {
                        item(key = "empty_taxonomy") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = AppShapes.card,
                                color = CardWhite
                            ) {
                                Box(modifier = Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
                                    Text("No matching taxonomy groups found", fontSize = 12.sp, color = TextMuted)
                                }
                            }
                        }
                    } else {
                        items(targetFilteredCats, key = { "${it.type.name}_${it.name}_${it.isLegacy}" }) { cat ->
                            val isProtected = viewModel.protectedCategories.contains(cat.name) && !cat.isLegacy
                            val mapKey = "${cat.type.name}_${cat.name}"
                            val isExpanded = if (searchQuery.isNotBlank()) true else (expandedCategories[mapKey] ?: false)

                            val allSubsForCat = subsByParentMap[cat.name.trim().lowercase()].orEmpty()

                            val subList = remember(allSubsForCat, cat.name, searchQuery) {
                                if (searchQuery.isBlank() || cat.name.contains(searchQuery, ignoreCase = true)) {
                                    allSubsForCat
                                } else {
                                    allSubsForCat.filter { it.name.contains(searchQuery, ignoreCase = true) }
                                }
                            }

                            IntegratedCategoryTreeCard(
                                category = cat,
                                subcategories = subList,
                                totalMappedCount = allSubsForCat.size,
                                isSearchActive = searchQuery.isNotBlank() && subList.size != allSubsForCat.size,
                                isProtected = isProtected,
                                isExpanded = isExpanded,
                                onToggleExpand = { expandedCategories[mapKey] = !isExpanded },
                                onSwipeEditCategory = {
                                    if (isProtected) {
                                        alertNoticeMessage = "'${cat.name}' is an active core system category used by automated calculation engines and cannot be renamed. You can still freely add or edit subcategories inside it."
                                    } else {
                                        categoryToEdit = cat
                                    }
                                },
                                onSwipeDeleteCategory = {
                                    if (isProtected) {
                                        alertNoticeMessage = "'${cat.name}' is an active core system category and cannot be deleted."
                                    } else {
                                        categoryToDelete = cat
                                    }
                                },
                                onSwipeEditSubcategory = { sub -> subcategoryToEdit = sub },
                                onSwipeDeleteSubcategory = { sub -> subcategoryToDelete = sub }
                            )

                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }
        }

        // 3. FLOATING BOTTOM DOCK WITH FAB
        AppBottomDock(
            currentSelection = NavigationTarget.DATA_SET,
            onSelectTarget = { target ->
                when (target) {
                    NavigationTarget.MONTHLY_VIEW -> onNavigateToMonthly()
                    NavigationTarget.BUDGET_PLANNER -> onNavigateToPlanner()
                    NavigationTarget.VAULT_ACCOUNTS -> onNavigateToVaults()
                    NavigationTarget.REPORTS_ANALYTICS -> onNavigateToAnalytics()
                    NavigationTarget.DATA_SET -> { /* Active */ }
                    else -> {}
                }
            },
            fabActions = fabActions,
            isVisible = isDockVisible.value,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(4f)
        )

        // Alert: Protected Category Notice
        alertNoticeMessage?.let { msg ->
            AlertDialog(
                onDismissRequest = { alertNoticeMessage = null },
                containerColor = PopupSurface,
                tonalElevation = 0.dp,
                title = { Text("Protected Category", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextDark) },
                text = { Text(msg, fontSize = 13.sp, color = TextMuted) },
                confirmButton = {
                    TextButton(onClick = { alertNoticeMessage = null }) {
                        Text("Understood", color = PrimaryAccent, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        // Alert: Delete Category Confirmation
        categoryToDelete?.let { cat ->
            AlertDialog(
                onDismissRequest = { categoryToDelete = null },
                containerColor = PopupSurface,
                tonalElevation = 0.dp,
                title = { Text(if (cat.isLegacy) "Retire Legacy Category '${cat.name}'?" else "Delete Category '${cat.name}'?", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextDark) },
                text = {
                    Text(
                        if (cat.isLegacy) {
                            "This legacy category will be permanently removed from active selection. All historical transaction logs will remain fully preserved in your reports."
                        } else {
                            "Deleting this category will remove its subcategories. Historical transactions will be preserved under their current names, and future unpaid AutoPay bills will be cleared."
                        },
                        fontSize = 13.sp,
                        color = TextMuted
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.deleteCategory(cat) { _, msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                            categoryToDelete = null
                        }
                    ) {
                        Text(if (cat.isLegacy) "Retire" else "Delete", color = Error700, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { categoryToDelete = null }) {
                        Text("Cancel", color = TextDark)
                    }
                }
            )
        }

        // Alert: Delete Subcategory Confirmation
        subcategoryToDelete?.let { sub ->
            AlertDialog(
                onDismissRequest = { subcategoryToDelete = null },
                containerColor = PopupSurface,
                tonalElevation = 0.dp,
                title = { Text("Delete Subcategory '${sub.name}'?", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextDark) },
                text = {
                    Text(
                        "Are you sure you want to remove '${sub.name}' from ${sub.parentCategory}? Future unpaid commitments linked to it will be cleared.",
                        fontSize = 13.sp,
                        color = TextMuted
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.deleteSubcategory(sub)
                            Toast.makeText(context, "Subcategory '${sub.name}' deleted", Toast.LENGTH_SHORT).show()
                            subcategoryToDelete = null
                        }
                    ) {
                        Text("Delete", color = Error700, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { subcategoryToDelete = null }) {
                        Text("Cancel", color = TextDark)
                    }
                }
            )
        }

        // Sheet: Add Category
        if (showAddCategorySheet) {
            var newCategoryName by remember(showAddCategorySheet) { mutableStateOf("") }
            var categoryNameError by remember(showAddCategorySheet) { mutableStateOf<String?>(null) }
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val focusManager = LocalFocusManager.current
            val haptic = LocalHapticFeedback.current

            AppModalBottomSheet(
                onDismissRequest = { showAddCategorySheet = false },
                sheetState = sheetState,
                cornerRadius = 24.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 6.dp)
                ) {
                    Text("Add Master Category", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextDark)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("Category will be created under ${selectedSegment.name}", fontSize = 11.5.sp, color = TextMuted)

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = newCategoryName,
                        onValueChange = {
                            newCategoryName = it
                            categoryNameError = null
                        },
                        label = { Text("Category Name", fontSize = 12.sp) },
                        isError = categoryNameError != null,
                        supportingText = categoryNameError?.let { err -> { Text(err, fontSize = 11.sp, color = Error700) } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppShapes.inputField,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PrimaryAccent,
                            unfocusedBorderColor = BorderLight
                        )
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = {
                            val trimmedName = newCategoryName.trim()
                            when {
                                trimmedName.isBlank() -> categoryNameError = "Enter a category name"
                                segmentCategories.any { it.name.equals(trimmedName, ignoreCase = true) } -> {
                                    categoryNameError = "Category '$trimmedName' already exists"
                                }
                                else -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.addCategory(trimmedName, selectedSegment)
                                    Toast.makeText(context, "Category '$trimmedName' added", Toast.LENGTH_SHORT).show()
                                    showAddCategorySheet = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Primary600,
                            contentColor = contrastOnColor(Primary600)
                        )
                    ) {
                        Text("Create Category", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }

        // Sheet: Add Subcategory
        if (showAddSubcategorySheet) {
            var selectedParent by remember(showAddSubcategorySheet, selectedSegment) {
                mutableStateOf(segmentCategories.firstOrNull()?.name.orEmpty())
            }
            var newSubName by remember(showAddSubcategorySheet) { mutableStateOf("") }
            var subNameError by remember(showAddSubcategorySheet) { mutableStateOf<String?>(null) }
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val focusManager = LocalFocusManager.current
            val haptic = LocalHapticFeedback.current

            AppModalBottomSheet(
                onDismissRequest = { showAddSubcategorySheet = false },
                sheetState = sheetState,
                cornerRadius = 24.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 6.dp)
                ) {
                    Text("Add Subcategory Tag", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextDark)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("Attach subcategory to parent classification", fontSize = 11.5.sp, color = TextMuted)

                    Spacer(modifier = Modifier.height(14.dp))

                    if (segmentCategories.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = AppShapes.chip,
                            color = CanvasLight,
                            border = BorderStroke(0.6.dp, BorderLight)
                        ) {
                            Text(
                                text = "No categories available under ${selectedSegment.name}. Please create a parent category first.",
                                fontSize = 11.5.sp,
                                color = TextMuted,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        Text("Select Parent Category", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                        Spacer(modifier = Modifier.height(6.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            segmentCategories.forEach { cat ->
                                val isSel = selectedParent.equals(cat.name, ignoreCase = true)
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(AppShapes.pill)
                                        .clickable {
                                            selectedParent = cat.name
                                            subNameError = null
                                        },
                                    shape = AppShapes.pill,
                                    color = if (isSel) Primary50 else CanvasLight,
                                    border = BorderStroke(0.6.dp, if (isSel) PrimaryAccent else BorderLight)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = cat.name,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSel) PrimaryTextOnSoft else TextDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = newSubName,
                        onValueChange = {
                            newSubName = it
                            subNameError = null
                        },
                        label = { Text("Subcategory Tag Name", fontSize = 12.sp) },
                        isError = subNameError != null,
                        supportingText = subNameError?.let { err -> { Text(err, fontSize = 11.sp, color = Error700) } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppShapes.inputField,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PrimaryAccent,
                            unfocusedBorderColor = BorderLight
                        )
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = {
                            val trimmedSub = newSubName.trim()
                            when {
                                selectedParent.isBlank() -> subNameError = "Create or select a parent category first"
                                trimmedSub.isBlank() -> subNameError = "Enter a subcategory name"
                                segmentSubcategories.any {
                                    it.parentCategory.equals(selectedParent, ignoreCase = true) && it.name.equals(trimmedSub, ignoreCase = true)
                                } -> {
                                    subNameError = "Subcategory '$trimmedSub' already exists under $selectedParent"
                                }
                                else -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.addSubcategory(selectedParent, trimmedSub, selectedSegment)
                                    Toast.makeText(context, "Subcategory '$trimmedSub' saved", Toast.LENGTH_SHORT).show()
                                    showAddSubcategorySheet = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Primary600,
                            contentColor = contrastOnColor(Primary600)
                        )
                    ) {
                        Text("Save Subcategory", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }

        // Sheet: Rename / Adopt Category
        categoryToEdit?.let { cat ->
            var renameText by remember(cat) { mutableStateOf(cat.name) }
            var renameError by remember(cat) { mutableStateOf<String?>(null) }
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val focusManager = LocalFocusManager.current
            val haptic = LocalHapticFeedback.current

            AppModalBottomSheet(
                onDismissRequest = { categoryToEdit = null },
                sheetState = sheetState,
                cornerRadius = 24.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 6.dp)
                ) {
                    Text(if (cat.isLegacy) "Adopt / Rename Legacy Category" else "Rename Category", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextDark)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        if (cat.isLegacy) {
                            "Saving or renaming this legacy category converts it into a permanent custom category."
                        } else {
                            "All historical transactions, plans, and bills will cascade automatically."
                        },
                        fontSize = 11.5.sp,
                        color = TextMuted
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = renameText,
                        onValueChange = {
                            renameText = it
                            renameError = null
                        },
                        label = { Text("Category Name", fontSize = 12.sp) },
                        isError = renameError != null,
                        supportingText = renameError?.let { err -> { Text(err, fontSize = 11.sp, color = Error700) } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppShapes.inputField,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PrimaryAccent,
                            unfocusedBorderColor = BorderLight
                        )
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = {
                            val trimmedNew = renameText.trim()
                            when {
                                trimmedNew.isBlank() -> renameError = "Category name cannot be empty"
                                trimmedNew.equals(cat.name, ignoreCase = false) && !cat.isLegacy -> {
                                    categoryToEdit = null
                                }
                                segmentCategories.any {
                                    it.name.equals(trimmedNew, ignoreCase = true) && !it.name.equals(cat.name, ignoreCase = true)
                                } -> {
                                    renameError = "A category named '$trimmedNew' already exists"
                                }
                                else -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val oldKey = "${cat.type.name}_${cat.name}"
                                    val newKey = "${cat.type.name}_$trimmedNew"
                                    if (expandedCategories.containsKey(oldKey)) {
                                        val wasExp = expandedCategories.remove(oldKey) ?: false
                                        expandedCategories[newKey] = wasExp
                                    }
                                    viewModel.updateCategory(cat, trimmedNew)
                                    Toast.makeText(context, "Category updated to '$trimmedNew'", Toast.LENGTH_SHORT).show()
                                    categoryToEdit = null
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Primary600,
                            contentColor = contrastOnColor(Primary600)
                        )
                    ) {
                        Text(if (cat.isLegacy) "Convert to Custom Category" else "Apply Cascade Rename", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }

        // Sheet: Rename Subcategory
        subcategoryToEdit?.let { sub ->
            var renameText by remember(sub) { mutableStateOf(sub.name) }
            var subRenameError by remember(sub) { mutableStateOf<String?>(null) }
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val focusManager = LocalFocusManager.current
            val haptic = LocalHapticFeedback.current

            AppModalBottomSheet(
                onDismissRequest = { subcategoryToEdit = null },
                sheetState = sheetState,
                cornerRadius = 24.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 6.dp)
                ) {
                    Text("Rename Subcategory", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextDark)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("Subcategory under '${sub.parentCategory}'", fontSize = 11.5.sp, color = TextMuted)

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = renameText,
                        onValueChange = {
                            renameText = it
                            subRenameError = null
                        },
                        label = { Text("Subcategory Tag Name", fontSize = 12.sp) },
                        isError = subRenameError != null,
                        supportingText = subRenameError?.let { err -> { Text(err, fontSize = 11.sp, color = Error700) } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppShapes.inputField,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PrimaryAccent,
                            unfocusedBorderColor = BorderLight
                        )
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = {
                            val trimmedNew = renameText.trim()
                            when {
                                trimmedNew.isBlank() -> subRenameError = "Subcategory name cannot be empty"
                                trimmedNew == sub.name && !sub.isLegacy -> subcategoryToEdit = null
                                segmentSubcategories.any {
                                    it.parentCategory.equals(sub.parentCategory, ignoreCase = true) &&
                                        it.name.equals(trimmedNew, ignoreCase = true) &&
                                        !it.name.equals(sub.name, ignoreCase = true)
                                } -> {
                                    subRenameError = "Subcategory '$trimmedNew' already exists under ${sub.parentCategory}"
                                }
                                else -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.updateSubcategory(sub, trimmedNew)
                                    Toast.makeText(context, "Subcategory renamed to '$trimmedNew'", Toast.LENGTH_SHORT).show()
                                    subcategoryToEdit = null
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = AppShapes.pill,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Primary600,
                            contentColor = contrastOnColor(Primary600)
                        )
                    ) {
                        Text("Save Subcategory", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IntegratedCategoryTreeCard(
    category: CategoryEntity,
    subcategories: List<SubcategoryEntity>,
    totalMappedCount: Int = subcategories.size,
    isSearchActive: Boolean = false,
    isProtected: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onSwipeEditCategory: () -> Unit,
    onSwipeDeleteCategory: () -> Unit,
    onSwipeEditSubcategory: (SubcategoryEntity) -> Unit,
    onSwipeDeleteSubcategory: (SubcategoryEntity) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val currentOnEditCat by rememberUpdatedState(onSwipeEditCategory)
    val currentOnDeleteCat by rememberUpdatedState(onSwipeDeleteCategory)

    var lastTargetValue by remember { mutableStateOf(SwipeToDismissBoxValue.Settled) }

    val dismissState = rememberSwipeToDismissBoxState(
        positionalThreshold = { totalDistance -> totalDistance * 0.35f },
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnEditCat()
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnDeleteCat()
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

    val arrowRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(200),
        label = "arrowRotation"
    )

    val (typeColor, typeBg) = when (category.type) {
        TransactionType.INCOME -> Success700 to Success100
        TransactionType.EXPENSE -> Error700 to Error100
        TransactionType.ASSET -> SoftTealTextOnSoft to SoftTealLight
        TransactionType.CORPORATE -> Warning700 to Warning100
        TransactionType.TRANSFER -> TransferTextOnSoft to TransferSoft
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(if (AppThemeState.isPitchBlack) 0.dp else 1.dp, AppShapes.card),
        shape = AppShapes.card,
        color = CardWhite,
        border = BorderStroke(0.8.dp, if (category.isLegacy) Warning500.copy(alpha = 0.7f) else BorderLight)
    ) {
        Column {
            SwipeToDismissBox(
                state = dismissState,
                enableDismissFromStartToEnd = true,
                enableDismissFromEndToStart = true,
                backgroundContent = {
                    val direction = dismissState.dismissDirection
                    val isLockedCore = isProtected && !category.isLegacy
                    val backgroundColor by animateColorAsState(
                        targetValue = when (dismissState.targetValue) {
                            SwipeToDismissBoxValue.StartToEnd -> if (isLockedCore) Neutral500 else Primary600
                            SwipeToDismissBoxValue.EndToStart -> if (isLockedCore) Neutral500 else Error500
                            SwipeToDismissBoxValue.Settled -> Color.Transparent
                        },
                        animationSpec = tween(200),
                        label = "catSwipeBgColor"
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(backgroundColor)
                            .padding(horizontal = 20.dp),
                        contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd
                    ) {
                        if (direction == SwipeToDismissBoxValue.StartToEnd) {
                            val swipeContentColor = contrastOnColor(if (isLockedCore) Neutral500 else Primary600)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (isLockedCore) Icons.Default.Lock else Icons.Default.Edit,
                                    contentDescription = "Edit",
                                    tint = swipeContentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (category.isLegacy) "Adopt" else if (isLockedCore) "Locked Core" else "Rename",
                                    color = swipeContentColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        } else if (direction == SwipeToDismissBoxValue.EndToStart) {
                            val swipeContentColor = contrastOnColor(if (isLockedCore) Neutral500 else Error500)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (category.isLegacy) "Retire" else if (isLockedCore) "Locked Core" else "Delete",
                                    color = swipeContentColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = if (isLockedCore) Icons.Default.Lock else Icons.Default.Delete,
                                    contentDescription = "Delete or Lock",
                                    tint = swipeContentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            val isLockedCore = isProtected && !category.isLegacy
                            customActions = buildList {
                                add(
                                    CustomAccessibilityAction(
                                        label = if (category.isLegacy) "Adopt category" else if (isLockedCore) "View lock status" else "Rename category"
                                    ) {
                                        currentOnEditCat()
                                        true
                                    }
                                )
                                add(
                                    CustomAccessibilityAction(
                                        label = if (category.isLegacy) "Retire category" else if (isLockedCore) "Delete locked status" else "Delete category"
                                    ) {
                                        currentOnDeleteCat()
                                        true
                                    }
                                )
                            }
                        }
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleExpand()
                        },
                    color = CardWhite
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(if (category.isLegacy) Warning100 else typeBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = category.name.take(1).uppercase(),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 14.sp,
                                    color = if (category.isLegacy) Warning700 else typeColor
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = category.name,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = TextDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )

                                    if (category.isLegacy) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = Warning100,
                                            border = BorderStroke(0.6.dp, Warning500)
                                        ) {
                                            Text(
                                                text = "Legacy",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Warning700,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    } else if (category.isNew) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(Success500)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = "NEW",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Black,
                                            color = Success700
                                        )
                                    } else if (isProtected) {
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Icon(
                                            Icons.Default.Lock,
                                            contentDescription = "System Core",
                                            tint = TextMuted.copy(alpha = 0.7f),
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(2.dp))

                                Text(
                                    text = if (isSearchActive) {
                                        "${subcategories.size} of $totalMappedCount subcategories matched"
                                    } else {
                                        "$totalMappedCount subcategories mapped"
                                    },
                                    fontSize = 11.sp,
                                    color = if (isSearchActive) PrimaryAccent else TextMuted,
                                    fontWeight = if (isSearchActive) FontWeight.SemiBold else FontWeight.Normal,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        }

                        Icon(
                            Icons.Default.ExpandMore,
                            contentDescription = if (isExpanded) "Collapse ${category.name}" else "Expand ${category.name}",
                            tint = TextMuted,
                            modifier = Modifier
                                .size(18.dp)
                                .rotate(arrowRotation)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CanvasLight.copy(alpha = 0.6f))
                ) {
                    HorizontalDivider(color = BorderLight.copy(alpha = 0.5f), thickness = 0.8.dp)

                    if (subcategories.isEmpty()) {
                        Text(
                            text = "No subcategories configured",
                            fontSize = 11.sp,
                            color = TextMuted,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                        )
                    } else {
                        subcategories.forEachIndexed { index, sub ->
                            key(sub.name, sub.isLegacy) {
                                IntegratedSubcategoryRow(
                                    subcategory = sub,
                                    onSwipeEdit = { onSwipeEditSubcategory(sub) },
                                    onSwipeDelete = { onSwipeDeleteSubcategory(sub) }
                                )
                            }

                            if (index < subcategories.lastIndex) {
                                HorizontalDivider(
                                    color = BorderLight.copy(alpha = 0.4f),
                                    thickness = 0.6.dp,
                                    modifier = Modifier.padding(start = 48.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IntegratedSubcategoryRow(
    subcategory: SubcategoryEntity,
    onSwipeEdit: () -> Unit,
    onSwipeDelete: () -> Unit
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
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnEdit()
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnDelete()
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
        enableDismissFromStartToEnd = true,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val backgroundColor by animateColorAsState(
                targetValue = when (dismissState.targetValue) {
                    SwipeToDismissBoxValue.StartToEnd -> Primary600
                    SwipeToDismissBoxValue.EndToStart -> Error500
                    SwipeToDismissBoxValue.Settled -> Color.Transparent
                },
                animationSpec = tween(200),
                label = "subSwipeBgColor"
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(backgroundColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                if (direction == SwipeToDismissBoxValue.StartToEnd) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = contrastOnColor(Primary600), modifier = Modifier.size(15.dp))
                } else if (direction == SwipeToDismissBoxValue.EndToStart) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = contrastOnColor(Error500), modifier = Modifier.size(15.dp))
                }
            }
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction("Rename ${subcategory.name}") {
                            currentOnEdit()
                            true
                        },
                        CustomAccessibilityAction("Delete ${subcategory.name}") {
                            currentOnDelete()
                            true
                        }
                    )
                }
                .background(CardWhite)
                .padding(horizontal = 20.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(if (subcategory.isNew) 6.dp else 4.dp)
                    .clip(CircleShape)
                    .background(if (subcategory.isNew) Success500 else if (subcategory.isLegacy) Warning700 else TextMuted)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = subcategory.name,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = TextDark,
                modifier = Modifier.weight(1f)
            )
            if (subcategory.isLegacy) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Warning100,
                    border = BorderStroke(0.6.dp, Warning500)
                ) {
                    Text(
                        text = "Legacy",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Warning700,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}
