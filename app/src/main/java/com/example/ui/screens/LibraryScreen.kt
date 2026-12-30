package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LibraryCategorySummary
import com.example.data.LibraryItemEntity
import com.example.data.LibraryItemType
import com.example.ui.components.EmeAnimatedIcon
import com.example.ui.components.EmeAnimatedIconBadge
import com.example.ui.components.EmeCard
import com.example.ui.components.EmeIconKind
import com.example.ui.components.EmeSegmentedControl
import com.example.ui.components.GlassCircleButton
import com.example.ui.theme.EmeThemeTokens
import com.example.ui.viewmodel.LibraryFilter
import com.example.ui.viewmodel.LibraryUiState

@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    categories: List<LibraryCategorySummary>,
    categoryItems: List<LibraryItemEntity>,
    onOpenCategory: (Long) -> Unit,
    onCloseCategory: () -> Unit,
    onSelectFilter: (LibraryFilter) -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenCreateCategory: () -> Unit,
    onOpenRenameCategory: (LibraryCategorySummary) -> Unit,
    onDismissCategoryDialog: () -> Unit,
    onSaveCategory: (String, Int) -> Unit,
    onDeleteCategory: (Long) -> Unit,
    onOpenAddChooser: () -> Unit,
    onDismissAddChooser: () -> Unit,
    onPickMedia: () -> Unit,
    onPickFiles: () -> Unit,
    onOpenItem: (LibraryItemEntity) -> Unit,
    onShareItem: (LibraryItemEntity) -> Unit,
    onDeleteItem: (LibraryItemEntity) -> Unit,
    onDismissPhotoPreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeCategory = remember(categories, uiState.selectedCategoryId) {
        categories.firstOrNull { it.id == uiState.selectedCategoryId }
    }
    var categoryPendingDelete by remember { mutableStateOf<LibraryCategorySummary?>(null) }
    var itemPendingDelete by remember { mutableStateOf<LibraryItemEntity?>(null) }

    BackHandler(enabled = activeCategory != null) {
        onCloseCategory()
    }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = activeCategory,
            transitionSpec = {
                if (targetState != null) {
                    (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 4 } + fadeOut())
                } else {
                    (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { it / 4 } + fadeOut())
                }
            },
            label = "library_navigation"
        ) { currentCategory ->
            if (currentCategory == null) {
                LibraryCategoriesView(
                    categories = categories,
                    isSearchActive = uiState.isSearchActive,
                    searchQuery = uiState.searchQuery,
                    onToggleSearch = onToggleSearch,
                    onSearchQueryChange = onSearchQueryChange,
                    onOpenCategory = onOpenCategory,
                    onCreateCategory = onOpenCreateCategory,
                    onRenameCategory = onOpenRenameCategory,
                    onDeleteCategoryRequest = { categoryPendingDelete = it }
                )
            } else {
                LibraryCategoryDetailView(
                    category = currentCategory,
                    items = categoryItems,
                    selectedFilter = uiState.selectedFilter,
                    isImporting = uiState.isImporting,
                    isSearchActive = uiState.isSearchActive,
                    searchQuery = uiState.searchQuery,
                    onBack = onCloseCategory,
                    onSelectFilter = onSelectFilter,
                    onToggleSearch = onToggleSearch,
                    onSearchQueryChange = onSearchQueryChange,
                    onAddClick = onOpenAddChooser,
                    onRenameCategory = { onOpenRenameCategory(currentCategory) },
                    onDeleteCategoryRequest = { categoryPendingDelete = currentCategory },
                    onOpenItem = onOpenItem,
                    onShareItem = onShareItem,
                    onDeleteItemRequest = { itemPendingDelete = it }
                )
            }
        }

        if (uiState.isCategoryDialogOpen) {
            CategoryEditorDialog(
                editingCategory = uiState.editingCategory,
                onDismiss = onDismissCategoryDialog,
                onSave = onSaveCategory
            )
        }

        if (uiState.isAddChooserOpen && activeCategory != null) {
            LibraryAddChooserDialog(
                onPickMedia = onPickMedia,
                onPickFiles = onPickFiles,
                onDismiss = onDismissAddChooser
            )
        }

        val previewPhoto = uiState.previewPhotoItem
        if (previewPhoto != null) {
            LibraryPhotoPreviewDialog(
                item = previewPhoto,
                onDismiss = onDismissPhotoPreview,
                onShare = { onShareItem(previewPhoto) },
                onDelete = { itemPendingDelete = previewPhoto }
            )
        }

        categoryPendingDelete?.let { cat ->
            val c = EmeThemeTokens.colors
            AlertDialog(
                onDismissRequest = { categoryPendingDelete = null },
                containerColor = c.dialogContainer,
                title = {
                    Text(
                        text = stringResource(R.string.library_delete_category),
                        color = c.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.library_delete_category_msg),
                        color = c.textSecondary
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            categoryPendingDelete = null
                            onDeleteCategory(cat.id)
                        },
                        modifier = Modifier.testTag("library_confirm_delete_category")
                    ) {
                        Text(
                            text = stringResource(R.string.action_delete),
                            color = c.danger,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { categoryPendingDelete = null }) {
                        Text(stringResource(R.string.action_cancel), color = c.textSecondary)
                    }
                }
            )
        }

        itemPendingDelete?.let { item ->
            val c = EmeThemeTokens.colors
            AlertDialog(
                onDismissRequest = { itemPendingDelete = null },
                containerColor = c.dialogContainer,
                title = {
                    Text(
                        text = stringResource(R.string.library_delete_item_title),
                        color = c.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.library_delete_item_msg),
                        color = c.textSecondary
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            itemPendingDelete = null
                            onDeleteItem(item)
                        },
                        modifier = Modifier.testTag("library_confirm_delete_item")
                    ) {
                        Text(
                            text = stringResource(R.string.action_delete),
                            color = c.danger,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { itemPendingDelete = null }) {
                        Text(stringResource(R.string.action_cancel), color = c.textSecondary)
                    }
                }
            )
        }
    }
}

@Composable
private fun LibraryCategoriesView(
    categories: List<LibraryCategorySummary>,
    isSearchActive: Boolean,
    searchQuery: String,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenCategory: (Long) -> Unit,
    onCreateCategory: () -> Unit,
    onRenameCategory: (LibraryCategorySummary) -> Unit,
    onDeleteCategoryRequest: (LibraryCategorySummary) -> Unit
) {
    val c = EmeThemeTokens.colors
    val filtered = remember(categories, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) categories else categories.filter { it.name.contains(q, ignoreCase = true) }
    }
    val totalItems = remember(categories) { categories.sumOf { it.itemCount } }
    val rows = remember(filtered) { filtered.chunked(2) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 124.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "library_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.library_title),
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.8).sp
                            ),
                            color = c.textPrimary
                        )
                        if (categories.isNotEmpty()) {
                            Text(
                                text = "${categories.size} kategoriya · $totalItems ta",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.textSecondary
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (categories.isNotEmpty()) {
                            GlassCircleButton(
                                iconKind = if (isSearchActive) EmeIconKind.CLOSE else EmeIconKind.SEARCH,
                                contentDescription = stringResource(R.string.library_search_hint),
                                onClick = onToggleSearch,
                                testTag = "library_search_toggle"
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = c.primary,
                            border = BorderStroke(0.9.dp, Color.White.copy(alpha = 0.28f)),
                            onClick = onCreateCategory,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("library_add_category_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                EmeAnimatedIcon(
                                    kind = EmeIconKind.ADD,
                                    size = 17.dp,
                                    tint = Color.White,
                                    active = true
                                )
                                Text(
                                    text = stringResource(R.string.library_add),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                        }
                    }
                }
            }

            item(key = "library_search_bar") {
                AnimatedVisibility(visible = isSearchActive) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = {
                            Text(stringResource(R.string.library_search_hint), color = c.textTertiary)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = c.textPrimary,
                            unfocusedTextColor = c.textPrimary,
                            focusedBorderColor = c.primaryBright,
                            unfocusedBorderColor = c.hairline,
                            focusedContainerColor = c.glassSurface,
                            unfocusedContainerColor = c.glassSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_search_input")
                    )
                }
            }

            if (filtered.isEmpty()) {
                item(key = "library_empty_categories") {
                    EmeCard(cornerRadius = 26.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 38.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            EmeAnimatedIconBadge(
                                kind = EmeIconKind.LIBRARY,
                                backgroundColor = c.primary,
                                badgeSize = 62.dp,
                                iconSize = 30.dp
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = if (searchQuery.isNotBlank()) {
                                    stringResource(R.string.search_empty)
                                } else {
                                    stringResource(R.string.library_empty_categories_title)
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = c.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            if (searchQuery.isBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.library_empty_categories_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            } else {
                items(rows, key = { row -> row.joinToString("_") { it.id.toString() } }) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        row.forEach { category ->
                            LibraryCategoryCard(
                                category = category,
                                onClick = { onOpenCategory(category.id) },
                                onRename = { onRenameCategory(category) },
                                onDeleteRequest = { onDeleteCategoryRequest(category) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (row.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryCategoryCard(
    category: LibraryCategorySummary,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDeleteRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = EmeThemeTokens.colors
    val accent = libraryAccentColor(category.accentColorIndex)
    var menuExpanded by remember { mutableStateOf(false) }

    EmeCard(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("library_category_card_${category.id}"),
        cornerRadius = 22.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                EmeAnimatedIconBadge(
                    kind = EmeIconKind.FOLDER,
                    backgroundColor = accent,
                    badgeSize = 44.dp,
                    iconSize = 22.dp
                )
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("library_category_menu_${category.id}")
                    ) {
                        Text(
                            text = "⋮",
                            color = c.textSecondary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = c.dialogContainer
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.library_rename_category), color = c.textPrimary) },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete), color = c.danger) },
                            onClick = {
                                menuExpanded = false
                                onDeleteRequest()
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = category.name,
                color = c.textPrimary,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 10.dp)
            )
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accent.copy(alpha = if (c.isDark) 0.22f else 0.14f)
            ) {
                Text(
                    text = "${category.itemCount} ta",
                    color = if (c.isDark) Color.White.copy(alpha = 0.90f) else accent,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun LibraryCategoryDetailView(
    category: LibraryCategorySummary,
    items: List<LibraryItemEntity>,
    selectedFilter: LibraryFilter,
    isImporting: Boolean,
    isSearchActive: Boolean,
    searchQuery: String,
    onBack: () -> Unit,
    onSelectFilter: (LibraryFilter) -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onAddClick: () -> Unit,
    onRenameCategory: () -> Unit,
    onDeleteCategoryRequest: () -> Unit,
    onOpenItem: (LibraryItemEntity) -> Unit,
    onShareItem: (LibraryItemEntity) -> Unit,
    onDeleteItemRequest: (LibraryItemEntity) -> Unit
) {
    val c = EmeThemeTokens.colors
    val accent = libraryAccentColor(category.accentColorIndex)
    var categoryMenuExpanded by remember { mutableStateOf(false) }

    val filtered = remember(items, selectedFilter, searchQuery) {
        val byType = when (selectedFilter) {
            LibraryFilter.ALL -> items
            LibraryFilter.PHOTOS -> items.filter { it.type == LibraryItemType.PHOTO }
            LibraryFilter.VIDEOS -> items.filter { it.type == LibraryItemType.VIDEO }
            LibraryFilter.FILES -> items.filter { it.type == LibraryItemType.FILE }
        }
        val q = searchQuery.trim()
        if (q.isEmpty()) byType else byType.filter { it.displayName.contains(q, ignoreCase = true) }
    }

    val mediaItems = remember(filtered) {
        filtered.filter { it.type == LibraryItemType.PHOTO || it.type == LibraryItemType.VIDEO }
    }
    val fileItems = remember(filtered) {
        filtered.filter { it.type == LibraryItemType.FILE }
    }
    val mediaRows = remember(mediaItems) { mediaItems.chunked(2) }

    val filterOptions = listOf(
        stringResource(R.string.library_filter_all),
        stringResource(R.string.library_filter_photos),
        stringResource(R.string.library_filter_videos),
        stringResource(R.string.library_filter_files)
    )

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 124.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar
            item(key = "detail_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassCircleButton(
                        iconKind = EmeIconKind.CHEVRON_LEFT,
                        contentDescription = stringResource(R.string.action_cancel),
                        onClick = onBack,
                        testTag = "library_detail_back"
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp
                            ),
                            color = c.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${items.size} ta",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.textSecondary
                        )
                    }
                    if (items.isNotEmpty()) {
                        GlassCircleButton(
                            iconKind = if (isSearchActive) EmeIconKind.CLOSE else EmeIconKind.SEARCH,
                            contentDescription = stringResource(R.string.library_search_hint),
                            onClick = onToggleSearch,
                            testTag = "library_detail_search_toggle"
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { categoryMenuExpanded = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("library_detail_menu")
                        ) {
                            Text(
                                text = "⋮",
                                color = c.textPrimary,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        DropdownMenu(
                            expanded = categoryMenuExpanded,
                            onDismissRequest = { categoryMenuExpanded = false },
                            containerColor = c.dialogContainer
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.library_rename_category), color = c.textPrimary) },
                                onClick = {
                                    categoryMenuExpanded = false
                                    onRenameCategory()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_delete), color = c.danger) },
                                onClick = {
                                    categoryMenuExpanded = false
                                    onDeleteCategoryRequest()
                                }
                            )
                        }
                    }
                }
            }

            // Primary simple "Qo'shish" button
            item(key = "detail_add_action") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = accent,
                    border = BorderStroke(0.9.dp, Color.White.copy(alpha = 0.30f)),
                    onClick = onAddClick,
                    enabled = !isImporting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("library_detail_add_button")
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isImporting) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                        } else {
                            EmeAnimatedIcon(
                                kind = EmeIconKind.ADD,
                                size = 20.dp,
                                tint = Color.White,
                                active = true
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = stringResource(R.string.library_add),
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            item(key = "detail_search_bar") {
                AnimatedVisibility(visible = isSearchActive) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = {
                            Text(stringResource(R.string.library_search_hint), color = c.textTertiary)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = c.textPrimary,
                            unfocusedTextColor = c.textPrimary,
                            focusedBorderColor = c.primaryBright,
                            unfocusedBorderColor = c.hairline,
                            focusedContainerColor = c.glassSurface,
                            unfocusedContainerColor = c.glassSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_detail_search_input")
                    )
                }
            }

            // Filter control
            if (items.isNotEmpty()) {
                item(key = "detail_filter") {
                    EmeSegmentedControl(
                        options = filterOptions,
                        selectedIndex = LibraryFilter.entries.indexOf(selectedFilter),
                        onSelect = { idx ->
                            onSelectFilter(LibraryFilter.entries[idx])
                        },
                        testTagPrefix = "library_filter"
                    )
                }
            }

            if (filtered.isEmpty()) {
                item(key = "detail_empty") {
                    EmeCard(cornerRadius = 24.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 34.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            EmeAnimatedIconBadge(
                                kind = when (selectedFilter) {
                                    LibraryFilter.PHOTOS -> EmeIconKind.PHOTO
                                    LibraryFilter.VIDEOS -> EmeIconKind.VIDEO
                                    LibraryFilter.FILES -> EmeIconKind.DOCUMENT
                                    LibraryFilter.ALL -> EmeIconKind.FOLDER
                                },
                                backgroundColor = accent,
                                badgeSize = 56.dp,
                                iconSize = 26.dp
                            )
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = if (searchQuery.isNotBlank() || selectedFilter != LibraryFilter.ALL) {
                                    stringResource(R.string.search_empty)
                                } else {
                                    stringResource(R.string.library_empty_items_title)
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = c.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            if (searchQuery.isBlank() && selectedFilter == LibraryFilter.ALL) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.library_empty_items_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            } else {
                // Media grid (photos & videos)
                if (mediaRows.isNotEmpty()) {
                    items(mediaRows, key = { row -> "m_" + row.joinToString("_") { it.id.toString() } }) { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            row.forEach { item ->
                                LibraryMediaGridCard(
                                    item = item,
                                    accent = accent,
                                    onOpen = { onOpenItem(item) },
                                    onShare = { onShareItem(item) },
                                    onDeleteRequest = { onDeleteItemRequest(item) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (row.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                // File rows
                if (fileItems.isNotEmpty()) {
                    items(fileItems, key = { "f_${it.id}" }) { item ->
                        LibraryFileRow(
                            item = item,
                            accent = accent,
                            onOpen = { onOpenItem(item) },
                            onShare = { onShareItem(item) },
                            onDeleteRequest = { onDeleteItemRequest(item) }
                        )
                    }
                }
            }
        }
    }
}
