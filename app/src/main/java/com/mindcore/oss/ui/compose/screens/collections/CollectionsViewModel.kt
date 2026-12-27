package com.mindcore.oss.ui.compose.screens.collections

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mindcore.oss.ai.RetroactiveCollectionWorker
import com.mindcore.oss.data.db.CollectionEntity
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.ui.compose.screens.home.HomeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Immutable
data class CollectionUiItem(
    val id: Long,
    val name: String,
    val description: String,
    val memoryCount: Int,
    val coverImagePath: String?,
    val isAutoGrouped: Boolean = true
)

@Immutable
data class CollectionMemoryUiItem(
    val memoryId: String,
    val title: String,
    val summary: String,
    val imagePath: String?,
    val isAudioMemo: Boolean = false,
    val audioPath: String? = null
)

@Immutable
data class CollectionsUiState(
    val isLoading: Boolean = true,
    val collections: List<CollectionUiItem> = emptyList(),
    val selectedCollection: CollectionUiItem? = null,
    val selectedCollectionMemories: List<CollectionMemoryUiItem> = emptyList(),
    val isLoadingCollectionMemories: Boolean = false,
    val statusMessage: String? = null
)

class CollectionsViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = MindCoreRepository.getInstance(application)
    private val _uiState = MutableStateFlow(CollectionsUiState())
    val uiState: StateFlow<CollectionsUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun consumeStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun refresh() {
        val autoGroup = HomeViewModel.isAutoGroupCollectionsEnabled(getApplication())
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                repo.getAllCollections().map { it.toUiItem(autoGroup) }
            }
            _uiState.update { state ->
                val currentSelected = state.selectedCollection?.let { sel ->
                    loaded.firstOrNull { it.id == sel.id }
                }
                state.copy(
                    isLoading = false,
                    collections = loaded,
                    selectedCollection = currentSelected
                )
            }
            _uiState.value.selectedCollection?.let { openCollection(it) }
        }
    }

    fun openCollection(collection: CollectionUiItem) {
        _uiState.update {
            it.copy(
                selectedCollection = collection,
                isLoadingCollectionMemories = true
            )
        }
        viewModelScope.launch {
            val memories = withContext(Dispatchers.IO) {
                repo.getScreenshotsInCollection(collection.id)
                    .filter { File(it.filePath).exists() }
                    .map { entity ->
                        val mem = entity.toMemoryItem()
                        CollectionMemoryUiItem(
                            memoryId = mem.id,
                            title = mem.title,
                            summary = mem.summary,
                            imagePath = mem.imagePaths.firstOrNull(),
                            isAudioMemo = entity.isAudioMemo(),
                            audioPath = mem.audioPath
                        )
                    }
            }
            _uiState.update { state ->
                if (state.selectedCollection?.id != collection.id) {
                    state
                } else {
                    state.copy(
                        selectedCollectionMemories = memories,
                        isLoadingCollectionMemories = false
                    )
                }
            }
        }
    }

    fun dismissSelectedCollection() {
        _uiState.update {
            it.copy(
                selectedCollection = null,
                selectedCollectionMemories = emptyList(),
                isLoadingCollectionMemories = false
            )
        }
    }

    fun createCollection(name: String, description: String, onComplete: (Boolean, String?) -> Unit) {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            onComplete(false, "Please enter a collection name")
            return
        }
        val appContext = getApplication<Application>()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                if (repo.getCollectionByName(trimmedName) != null) {
                    return@withContext Result.failure<Long>(
                        IllegalStateException("A collection with this name already exists")
                    )
                }
                runCatching {
                    val colId = repo.createCollection(trimmedName, description.trim())
                    if (colId > 0L && HomeViewModel.isAutoGroupCollectionsEnabled(appContext)) {
                        RetroactiveCollectionWorker.enqueue(appContext, colId)
                    }
                    colId
                }
            }
            result.fold(
                onSuccess = {
                    val autoGroup = HomeViewModel.isAutoGroupCollectionsEnabled(appContext)
                    val msg = if (autoGroup) {
                        "Created \"$trimmedName\" — scanning past memories"
                    } else {
                        "Created \"$trimmedName\""
                    }
                    _uiState.update { it.copy(statusMessage = msg) }
                    refresh()
                    onComplete(true, null)
                },
                onFailure = { err ->
                    onComplete(false, err.message ?: "Could not create collection")
                }
            )
        }
    }

    private fun CollectionEntity.toUiItem(autoGroupEnabled: Boolean): CollectionUiItem {
        val firstValidCover = coverPaths.firstOrNull { path ->
            path.isNotBlank() && File(path).exists() && !isAudioFile(path)
        }
        return CollectionUiItem(
            id = id,
            name = name,
            description = description.ifBlank {
                "Past screenshots are matched automatically using AI"
            },
            memoryCount = itemCount,
            coverImagePath = firstValidCover,
            isAutoGrouped = autoGroupEnabled
        )
    }

    private fun isAudioFile(path: String): Boolean {
        val lower = path.lowercase()
        return lower.endsWith(".wav") || lower.endsWith(".m4a") ||
            lower.endsWith(".mp3") || lower.endsWith(".aac") || lower.endsWith(".ogg")
    }
}
