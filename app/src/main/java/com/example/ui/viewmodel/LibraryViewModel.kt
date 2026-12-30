package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.EmeApplication
import com.example.analytics.EmeAnalytics
import com.example.data.LibraryCategoryEntity
import com.example.data.LibraryCategorySummary
import com.example.data.LibraryItemEntity
import com.example.data.LibraryItemType
import com.example.library.LibraryStorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LibraryFilter {
    ALL, PHOTOS, VIDEOS, FILES
}

data class LibraryUiState(
    val selectedCategoryId: Long? = null,
    val selectedFilter: LibraryFilter = LibraryFilter.ALL,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val isCategoryDialogOpen: Boolean = false,
    val editingCategory: LibraryCategorySummary? = null,
    val isAddChooserOpen: Boolean = false,
    val isImporting: Boolean = false,
    val previewPhotoItem: LibraryItemEntity? = null,
    val feedbackMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as EmeApplication
    private val dao = app.database.libraryDao()

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    val categories: StateFlow<List<LibraryCategorySummary>> = dao.observeCategorySummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allLibraryItems: StateFlow<List<LibraryItemEntity>> = dao.observeAllItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val selectedCategoryIdFlow = MutableStateFlow<Long?>(null)

    val selectedCategoryItems: StateFlow<List<LibraryItemEntity>> = selectedCategoryIdFlow
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else dao.observeItemsByCategory(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun openCategory(categoryId: Long) {
        selectedCategoryIdFlow.value = categoryId
        _uiState.update {
            it.copy(
                selectedCategoryId = categoryId,
                selectedFilter = LibraryFilter.ALL,
                isSearchActive = false,
                searchQuery = ""
            )
        }
    }

    fun closeCategory() {
        selectedCategoryIdFlow.value = null
        _uiState.update {
            it.copy(
                selectedCategoryId = null,
                selectedFilter = LibraryFilter.ALL,
                isAddChooserOpen = false,
                previewPhotoItem = null,
                isSearchActive = false,
                searchQuery = ""
            )
        }
    }

    fun selectFilter(filter: LibraryFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun toggleSearch() {
        _uiState.update {
            if (it.isSearchActive) {
                it.copy(isSearchActive = false, searchQuery = "")
            } else {
                it.copy(isSearchActive = true)
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun openCreateCategoryDialog() {
        _uiState.update { it.copy(isCategoryDialogOpen = true, editingCategory = null) }
    }

    fun openRenameCategoryDialog(category: LibraryCategorySummary) {
        _uiState.update { it.copy(isCategoryDialogOpen = true, editingCategory = category) }
    }

    fun dismissCategoryDialog() {
        _uiState.update { it.copy(isCategoryDialogOpen = false, editingCategory = null) }
    }

    fun openAddChooser() {
        if (_uiState.value.selectedCategoryId != null) {
            _uiState.update { it.copy(isAddChooserOpen = true) }
        } else {
            openCreateCategoryDialog()
        }
    }

    fun dismissAddChooser() {
        _uiState.update { it.copy(isAddChooserOpen = false) }
    }

    fun openPhotoPreview(item: LibraryItemEntity) {
        _uiState.update { it.copy(previewPhotoItem = item) }
    }

    fun dismissPhotoPreview() {
        _uiState.update { it.copy(previewPhotoItem = null) }
    }

    fun consumeFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    fun saveCategory(name: String, accentColorIndex: Int) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val editing = _uiState.value.editingCategory

        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (editing == null) {
                    val now = System.currentTimeMillis()
                    val folderName = LibraryStorageHelper.buildSafeCategoryFolderName(trimmed, now)
                    dao.insertCategory(
                        LibraryCategoryEntity(
                            name = trimmed,
                            folderName = folderName,
                            accentColorIndex = accentColorIndex.coerceIn(0, 5),
                            createdAtMillis = now
                        )
                    )
                    EmeAnalytics.logLibraryCategoryCreated()
                } else {
                    dao.updateCategory(
                        LibraryCategoryEntity(
                            id = editing.id,
                            name = trimmed,
                            folderName = editing.folderName,
                            accentColorIndex = accentColorIndex.coerceIn(0, 5),
                            createdAtMillis = editing.createdAtMillis
                        )
                    )
                }
            }
            _uiState.update {
                it.copy(
                    isCategoryDialogOpen = false,
                    editingCategory = null,
                    feedbackMessage = if (editing == null) "Kategoriya yaratildi" else "Kategoriya yangilandi"
                )
            }
        }
    }

    fun deleteCategory(categoryId: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val items = dao.getItemsByCategorySync(categoryId)
                items.forEach { LibraryStorageHelper.deleteStoredItem(app, it) }
                dao.deleteCategoryById(categoryId)
                EmeAnalytics.logLibraryCategoryDeleted()
            }
            if (_uiState.value.selectedCategoryId == categoryId) {
                closeCategory()
            }
            _uiState.update { it.copy(feedbackMessage = "Kategoriya o'chirildi") }
        }
    }

    fun importUrisIntoSelectedCategory(uris: List<Uri>) {
        val categoryId = _uiState.value.selectedCategoryId ?: return
        if (uris.isEmpty()) return

        _uiState.update { it.copy(isImporting = true, isAddChooserOpen = false) }
        viewModelScope.launch {
            var addedCount = 0
            var photoCount = 0
            var videoCount = 0
            var fileCount = 0

            withContext(Dispatchers.IO) {
                val category = dao.getCategoryById(categoryId) ?: return@withContext
                val entities = mutableListOf<LibraryItemEntity>()
                val nowBase = System.currentTimeMillis()
                uris.forEachIndexed { idx, uri ->
                    val saved = LibraryStorageHelper.saveImportedUri(
                        context = app,
                        sourceUri = uri,
                        categoryFolderName = category.folderName
                    )
                    if (saved != null) {
                        when (saved.itemType) {
                            LibraryItemType.PHOTO -> photoCount++
                            LibraryItemType.VIDEO -> videoCount++
                            LibraryItemType.FILE -> fileCount++
                        }
                        entities.add(
                            LibraryItemEntity(
                                categoryId = category.id,
                                displayName = saved.displayName,
                                mimeType = saved.mimeType,
                                itemType = saved.itemType.name,
                                storageUriString = saved.storageUriString,
                                localFilePath = saved.localFilePath,
                                fileSizeBytes = saved.fileSizeBytes,
                                addedAtMillis = nowBase + idx
                            )
                        )
                    }
                }
                if (entities.isNotEmpty()) {
                    dao.insertItems(entities)
                    addedCount = entities.size
                    if (photoCount > 0) EmeAnalytics.logLibraryItemsAdded("photo", photoCount)
                    if (videoCount > 0) EmeAnalytics.logLibraryItemsAdded("video", videoCount)
                    if (fileCount > 0) EmeAnalytics.logLibraryItemsAdded("file", fileCount)
                }
            }

            _uiState.update {
                it.copy(
                    isImporting = false,
                    feedbackMessage = when {
                        addedCount == 0 -> "Qo'shib bo'lmadi"
                        addedCount == 1 -> "Qo'shildi"
                        else -> "$addedCount ta qo'shildi"
                    }
                )
            }
        }
    }

    fun deleteItem(item: LibraryItemEntity) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                LibraryStorageHelper.deleteStoredItem(app, item)
                dao.deleteItem(item)
                EmeAnalytics.logLibraryItemDeleted(item.itemType)
            }
            _uiState.update { state ->
                state.copy(
                    previewPhotoItem = if (state.previewPhotoItem?.id == item.id) null else state.previewPhotoItem,
                    feedbackMessage = "O'chirildi"
                )
            }
        }
    }

    fun showFeedback(message: String) {
        _uiState.update { it.copy(feedbackMessage = message) }
    }
}
