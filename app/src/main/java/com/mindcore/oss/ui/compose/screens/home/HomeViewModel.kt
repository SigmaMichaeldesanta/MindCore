package com.mindcore.oss.ui.compose.screens.home

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mindcore.oss.ai.RetroactiveCollectionWorker
import com.mindcore.oss.ai.ScreenshotAnalysisWorker
import com.mindcore.oss.alarm.ReminderAlarmScheduler
import com.mindcore.oss.data.CapturedMemoryStore
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.model.MemoryItem
import com.mindcore.oss.settings.CustomCategoryItem
import com.mindcore.oss.settings.CustomCategoryPrefs
import com.mindcore.oss.settings.GreetingPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class HomeMemoryCategory(val label: String) {
    ALL("All"),
    TICKETS("Tickets"),
    OTHER("Other")
}

@Immutable
data class HomeReminderPreview(
    val memoryId: String,
    val title: String,
    val timeLabel: String,
    val imagePath: String?,
    val isAudioMemo: Boolean
)

@Immutable
data class HomeMemoryCardItem(
    val memoryId: String,
    val title: String,
    val summary: String,
    val imagePath: String?,
    val isTicket: Boolean,
    val isAudioMemo: Boolean,
    val categoryTag: String = "other",
    val tags: List<String> = emptyList(),
    val processingStatus: String?,
    val processingTier: Int?,
    val timestampLabel: String
)

@Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val greetingEnabled: Boolean = true,
    val greetingText: String = "",
    val selectedCategory: HomeMemoryCategory = HomeMemoryCategory.ALL,
    val selectedCustomCategory: String? = null,
    val customCategories: List<String> = emptyList(),
    val customCategoryItems: List<CustomCategoryItem> = emptyList(),
    val selectableCategories: List<Pair<String, String>> = emptyList(),
    val upcomingReminders: List<HomeReminderPreview> = emptyList(),
    val allMemories: List<HomeMemoryCardItem> = emptyList(),
    val filteredMemories: List<HomeMemoryCardItem> = emptyList(),
    val failedCount: Int = 0,
    val statusMessage: String? = null
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = MindCoreRepository.getInstance(application)
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        val appContext = application.applicationContext
        _uiState.update { state ->
            state.copy(
                greetingEnabled = GreetingPreferences.isGreetingEnabled(appContext),
                greetingText = GreetingPreferences.formatGreeting(appContext)
            )
        }
        refresh()
    }

    fun selectCategory(category: HomeMemoryCategory) {
        _uiState.update { state ->
            if (state.selectedCustomCategory == null && state.selectedCategory == category) {
                state
            } else {
                state.copy(
                    selectedCategory = category,
                    selectedCustomCategory = null,
                    filteredMemories = filterMemories(state.allMemories, category, null)
                )
            }
        }
    }

    fun selectCustomCategory(name: String) {
        _uiState.update { state ->
            if (state.selectedCustomCategory.equals(name, ignoreCase = true)) {
                state
            } else {
                state.copy(
                    selectedCustomCategory = name,
                    filteredMemories = filterMemories(state.allMemories, state.selectedCategory, name)
                )
            }
        }
    }

    fun selectFilterFromPicker(wireOrName: String) {
        val trimmed = wireOrName.trim()
        if (trimmed.isEmpty()) return
        val lower = trimmed.lowercase(Locale.US)
        when {
            lower == "all" -> {
                selectCategory(HomeMemoryCategory.ALL)
                return
            }
            lower == "tickets" || lower == "ticket" -> {
                selectCategory(HomeMemoryCategory.TICKETS)
                return
            }
            lower == "other" -> {
                selectCategory(HomeMemoryCategory.OTHER)
                return
            }
        }
        val appContext = getApplication<Application>()
        val meta = CustomCategoryPrefs.getCategoryMeta(appContext, trimmed)
        val displayName = meta?.name ?: CustomCategoryPrefs.displayLabel(trimmed)
        val slug = meta?.slug ?: CustomCategoryPrefs.toSlug(trimmed)
        val newItem = meta ?: CustomCategoryItem(slug = slug, name = displayName)

        // Ensure the chosen category is present in the visible filter chips row
        val existingCustom = _uiState.value.customCategoryItems
        val alreadyVisible = existingCustom.any {
            it.slug.equals(newItem.slug, ignoreCase = true) ||
                it.name.equals(newItem.name, ignoreCase = true)
        }
        val updatedItems = if (alreadyVisible) {
            existingCustom
        } else {
            existingCustom + newItem
        }
        _uiState.update { state ->
            state.copy(
                customCategoryItems = updatedItems,
                customCategories = updatedItems.map { it.name },
                selectedCustomCategory = newItem.name,
                filteredMemories = filterMemories(state.allMemories, state.selectedCategory, newItem.name)
            )
        }
    }

    fun addCustomCategory(rawName: String, selectAfterCreate: Boolean = true): Pair<Boolean, String?> {
        val cleaned = rawName.trim().replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) {
            return false to "Please enter a category name"
        }
        val slug = CustomCategoryPrefs.toSlug(cleaned)
        if (slug.isEmpty()) {
            return false to "Use letters or numbers for the category name"
        }
        val appContext = getApplication<Application>()
        val added = CustomCategoryPrefs.addCustomCategory(appContext, cleaned)
        if (!added) {
            return false to "Category \"$cleaned\" already exists or is built-in"
        }
        val updatedItems = CustomCategoryPrefs.getCustomCategoryItems(appContext)
        val updatedCustom = updatedItems.map { it.name }
        val selectable = CustomCategoryPrefs.allSelectableCategories(appContext)
        val selectedCustom = if (selectAfterCreate) cleaned else _uiState.value.selectedCustomCategory
        _uiState.update { state ->
            state.copy(
                customCategories = updatedCustom,
                customCategoryItems = updatedItems,
                selectableCategories = selectable,
                selectedCustomCategory = selectedCustom,
                filteredMemories = filterMemories(state.allMemories, state.selectedCategory, selectedCustom),
                statusMessage = "Added category \"$cleaned\""
            )
        }
        return true to null
    }

    private fun filterMemories(
        allMemories: List<HomeMemoryCardItem>,
        category: HomeMemoryCategory,
        customCategory: String?
    ): List<HomeMemoryCardItem> {
        if (!customCategory.isNullOrBlank()) {
            val targetLabel = customCategory.trim().lowercase(Locale.US)
            val targetSlug = CustomCategoryPrefs.toSlug(customCategory)
            return allMemories.filter { item ->
                val catLower = item.categoryTag.trim().lowercase(Locale.US)
                val catSlug = CustomCategoryPrefs.toSlug(item.categoryTag)
                catLower == targetLabel ||
                    (targetSlug.isNotEmpty() && catSlug == targetSlug) ||
                    item.tags.any { tag ->
                        val tLower = tag.trim().lowercase(Locale.US)
                        tLower == targetLabel ||
                            (targetSlug.isNotEmpty() && CustomCategoryPrefs.toSlug(tag) == targetSlug)
                    }
            }
        }
        return when (category) {
            HomeMemoryCategory.ALL -> allMemories
            HomeMemoryCategory.TICKETS -> allMemories.filter { it.isTicket }
            HomeMemoryCategory.OTHER -> allMemories.filter { !it.isTicket }
        }
    }

    fun consumeStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun retryAllFailed() {
        ScreenshotAnalysisWorker.retryAllFailed(getApplication())
        _uiState.update { it.copy(statusMessage = "Re-queued failed screenshots for analysis") }
    }

    fun deleteMemories(memoryIds: Set<String>, onComplete: (Int) -> Unit = {}) {
        if (memoryIds.isEmpty()) {
            onComplete(0)
            return
        }
        val appContext = getApplication<Application>()
        viewModelScope.launch {
            val deletedCount = withContext(Dispatchers.IO) {
                val idsToRemove = mutableSetOf<String>()
                val pathsToRemove = mutableSetOf<String>()
                val legacyCaptures = CapturedMemoryStore.loadCaptures(appContext)
                    .associateBy { it.id }

                var count = 0
                for (rawId in memoryIds) {
                    idsToRemove.add(rawId)
                    val numericId = rawId.toLongOrNull()
                    if (numericId != null) {
                        val existing = repo.getScreenshotById(numericId)
                        ReminderAlarmScheduler.cancelAlarm(appContext, numericId)
                        val removed = repo.deleteScreenshot(numericId)
                        if (existing != null) {
                            pathsToRemove.add(existing.filePath)
                            deletePrivateAudioIfInsideFilesDir(appContext, existing.filePath)
                        }
                        if (removed || existing != null) {
                            count++
                        }
                    } else {
                        legacyCaptures[rawId]?.let { cap ->
                            pathsToRemove.addAll(cap.imagePaths)
                            count++
                        }
                    }
                }

                // Also clean up any DB row referencing one of the deleted paths
                for (path in pathsToRemove) {
                    repo.getScreenshotByFilePath(path)?.let { entity ->
                        ReminderAlarmScheduler.cancelAlarm(appContext, entity.id)
                        repo.deleteScreenshot(entity.id)
                    }
                }

                CapturedMemoryStore.deleteCaptures(appContext, idsToRemove, pathsToRemove)
                count
            }

            val label = if (deletedCount == 1) "Deleted 1 memory" else "Deleted $deletedCount memories"
            _uiState.update { it.copy(statusMessage = label) }
            refresh()
            onComplete(deletedCount)
        }
    }

    private fun deletePrivateAudioIfInsideFilesDir(context: Context, filePath: String) {
        if (filePath.isBlank()) return
        val lower = filePath.lowercase(Locale.US)
        val isAudio = lower.endsWith(".wav") || lower.endsWith(".m4a") ||
            lower.endsWith(".mp3") || lower.endsWith(".aac") || lower.endsWith(".ogg")
        if (!isAudio) return
        runCatching {
            val filesRoot = context.filesDir.canonicalFile
            val target = File(filePath).canonicalFile
            if (target.path.startsWith(filesRoot.path) && target.exists()) {
                target.delete()
            }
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
                val existing = repo.getCollectionByName(trimmedName)
                if (existing != null) {
                    return@withContext Result.failure<Long>(
                        IllegalStateException("A collection with this name already exists")
                    )
                }
                runCatching {
                    val colId = repo.createCollection(trimmedName, description.trim())
                    if (colId > 0L && isAutoGroupCollectionsEnabled(appContext)) {
                        RetroactiveCollectionWorker.enqueue(appContext, colId)
                    }
                    colId
                }
            }
            result.fold(
                onSuccess = {
                    val autoGroup = isAutoGroupCollectionsEnabled(appContext)
                    val msg = if (autoGroup) {
                        "Created \"$trimmedName\" — scanning past memories"
                    } else {
                        "Created \"$trimmedName\""
                    }
                    _uiState.update { it.copy(statusMessage = msg) }
                    onComplete(true, null)
                },
                onFailure = { err ->
                    onComplete(false, err.message ?: "Could not create collection")
                }
            )
        }
    }

    fun refresh() {
        val appContext = getApplication<Application>()
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val dbEntities = repo.getAllScreenshots()
                    .filter { File(it.filePath).exists() }
                val failedCount = dbEntities.count {
                    it.processingStatus == MindCoreRepository.STATUS_FAILED
                }
                val dbItems = dbEntities.map { entity ->
                    val mem = entity.toMemoryItem()
                    HomeMemoryCardItem(
                        memoryId = mem.id,
                        title = mem.title,
                        summary = mem.summary,
                        imagePath = mem.imagePaths.firstOrNull(),
                        isTicket = isTicketMemory(mem),
                        isAudioMemo = entity.isAudioMemo(),
                        categoryTag = mem.categoryTag,
                        tags = mem.tags,
                        processingStatus = entity.processingStatus,
                        processingTier = entity.processingTier,
                        timestampLabel = mem.timestamp
                    ) to Pair(entity.detectedDatetime, mem)
                }

                val dbPaths = dbEntities.map { it.filePath }.toSet()
                val legacyItems = CapturedMemoryStore.loadCaptures(appContext)
                    .filter { it.imagePaths.firstOrNull() !in dbPaths }
                    .map { mem ->
                        HomeMemoryCardItem(
                            memoryId = mem.id,
                            title = mem.title,
                            summary = mem.summary,
                            imagePath = mem.imagePaths.firstOrNull(),
                            isTicket = isTicketMemory(mem),
                            isAudioMemo = false,
                            categoryTag = mem.categoryTag,
                            tags = mem.tags,
                            processingStatus = null,
                            processingTier = null,
                            timestampLabel = mem.timestamp
                        ) to Pair<String?, MemoryItem>(null, mem)
                    }

                val combined = dbItems + legacyItems
                val now = System.currentTimeMillis()
                val upcomingReminders = combined
                    .mapNotNull { (card, meta) ->
                        val (rawIso, mem) = meta
                        val hasSchedule = mem.schedules.isNotEmpty()
                        val hasDatetime = !rawIso.isNullOrBlank()
                        if (!hasSchedule && !card.isTicket && !hasDatetime) return@mapNotNull null
                        val millis = ReminderAlarmScheduler.parseDatetimeMillis(rawIso)
                        if (millis != null && millis < now) return@mapNotNull null
                        val label = formatReminderLabel(rawIso, mem.schedules.firstOrNull()?.timeLabel ?: mem.timestamp)
                        Triple(
                            millis ?: Long.MAX_VALUE,
                            HomeReminderPreview(
                                memoryId = card.memoryId,
                                title = card.title,
                                timeLabel = label,
                                imagePath = card.imagePath,
                                isAudioMemo = card.isAudioMemo
                            ),
                            card.memoryId
                        )
                    }
                    .sortedBy { it.first }
                    .map { it.second }

                val customCategoryItems = CustomCategoryPrefs.getCustomCategoryItems(appContext)
                val selectableCategories = CustomCategoryPrefs.allSelectableCategories(appContext)
                val greetingEnabled = GreetingPreferences.isGreetingEnabled(appContext)
                val greetingText = GreetingPreferences.formatGreeting(appContext)
                Triple(
                    combined.map { it.first },
                    upcomingReminders,
                    Triple(failedCount, customCategoryItems to selectableCategories, greetingEnabled to greetingText)
                )
            }

            _uiState.update { state ->
                val customCategoryItems = loaded.third.second.first
                val selectableCategories = loaded.third.second.second
                val customCategories = customCategoryItems.map { it.name }
                val (greetingEnabled, greetingText) = loaded.third.third
                val selectedCustom = state.selectedCustomCategory?.takeIf { sel ->
                    customCategories.any { it.equals(sel, ignoreCase = true) } ||
                        selectableCategories.any { (w, l) ->
                            w.equals(sel, ignoreCase = true) || l.equals(sel, ignoreCase = true)
                        }
                }
                val mergedFilterItems = buildList {
                    addAll(customCategoryItems)
                    state.customCategoryItems.forEach { existing ->
                        if (none { it.slug.equals(existing.slug, ignoreCase = true) }) {
                            val existsInSelectable = selectableCategories.any { (w, l) ->
                                w.equals(existing.slug, ignoreCase = true) ||
                                    l.equals(existing.name, ignoreCase = true)
                            }
                            if (existsInSelectable) {
                                add(CustomCategoryPrefs.getCategoryMeta(appContext, existing.slug) ?: existing)
                            }
                        }
                    }
                }
                state.copy(
                    isLoading = false,
                    greetingEnabled = greetingEnabled,
                    greetingText = greetingText,
                    customCategories = mergedFilterItems.map { it.name },
                    customCategoryItems = mergedFilterItems,
                    selectableCategories = selectableCategories,
                    selectedCustomCategory = selectedCustom,
                    allMemories = loaded.first,
                    filteredMemories = filterMemories(loaded.first, state.selectedCategory, selectedCustom),
                    upcomingReminders = loaded.second,
                    failedCount = loaded.third.first
                )
            }
        }
    }

    companion object {
        private const val PREFS_AI_SETTINGS = "mindcore_ai_settings"
        private const val KEY_AUTO_GROUP = "auto_group_collections"

        fun isAutoGroupCollectionsEnabled(context: Context): Boolean {
            return context.applicationContext
                .getSharedPreferences(PREFS_AI_SETTINGS, Context.MODE_PRIVATE)
                .getBoolean(KEY_AUTO_GROUP, true)
        }

        private val TICKET_KEYWORDS = setOf(
            "event_ticket",
            "travel_ticket",
            "flight_ticket",
            "train_ticket",
            "bus_ticket",
            "ticket",
            "tickets",
            "flight",
            "airline",
            "boarding pass",
            "boarding_pass",
            "e-ticket"
        )

        fun isTicketMemory(memory: MemoryItem): Boolean {
            val cat = memory.categoryTag.trim().lowercase(Locale.US)
            if (cat in TICKET_KEYWORDS) {
                return true
            }
            return memory.tags.any { tag ->
                tag.trim().lowercase(Locale.US) in TICKET_KEYWORDS
            }
        }

        fun formatReminderLabel(rawIso: String?, fallback: String): String {
            val millis = ReminderAlarmScheduler.parseDatetimeMillis(rawIso)
            return if (millis != null) {
                SimpleDateFormat("d MMM 'at' h:mm a", Locale.getDefault()).format(Date(millis))
            } else {
                fallback
            }
        }
    }
}
