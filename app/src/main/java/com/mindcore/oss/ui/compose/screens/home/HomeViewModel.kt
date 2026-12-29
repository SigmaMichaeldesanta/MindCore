package com.mindcore.oss.ui.compose.screens.home

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mindcore.oss.ai.RetroactiveCollectionWorker
import com.mindcore.oss.ai.ScreenshotAnalysisWorker
import com.mindcore.oss.alarm.ReminderAlarmScheduler
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.model.MemoryItem
import com.mindcore.oss.settings.CustomCategoryItem
import com.mindcore.oss.settings.CustomCategoryPrefs
import com.mindcore.oss.settings.FilterBarItem
import com.mindcore.oss.settings.GreetingPreferences
import com.mindcore.oss.settings.ThemePreferences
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
    val audioPath: String? = null,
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
    val filterBarItems: List<FilterBarItem> = emptyList(),
    val selectableCategories: List<Pair<String, String>> = emptyList(),
    val upcomingReminders: List<HomeReminderPreview> = emptyList(),
    val allMemories: List<HomeMemoryCardItem> = emptyList(),
    val filteredMemories: List<HomeMemoryCardItem> = emptyList(),
    val failedCount: Int = 0,
    val pendingTaskCount: Int = 0,
    val todayReminderCount: Int = 0,
    val savedTodayCount: Int = 0,
    val statusMessage: String? = null
)

private data class HomeLoadResult(
    val memories: List<HomeMemoryCardItem>,
    val upcomingReminders: List<HomeReminderPreview>,
    val failedCount: Int,
    val customCategoryItems: List<CustomCategoryItem>,
    val selectableCategories: List<Pair<String, String>>,
    val greetingEnabled: Boolean,
    val greetingText: String,
    val filterBarItems: List<FilterBarItem>,
    val pendingTaskCount: Int,
    val todayReminderCount: Int,
    val savedTodayCount: Int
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
        val resolvedKey = CustomCategoryPrefs.filterKeyFor(appContext, trimmed)
        if (resolvedKey == CustomCategoryPrefs.FILTER_KEY_TICKETS) {
            selectCategory(HomeMemoryCategory.TICKETS)
            return
        }
        val ensured = CustomCategoryPrefs.ensureFilterBarItem(appContext, trimmed) ?: return
        if (ensured.key == CustomCategoryPrefs.FILTER_KEY_OTHER) {
            selectCategory(HomeMemoryCategory.OTHER)
            return
        }
        val filterBarItems = CustomCategoryPrefs.getFilterBarItems(appContext)
        val selectable = CustomCategoryPrefs.allSelectableCategories(appContext)
        _uiState.update { state ->
            state.copy(
                filterBarItems = filterBarItems,
                selectableCategories = selectable,
                selectedCustomCategory = ensured.name,
                filteredMemories = filterMemories(state.allMemories, state.selectedCategory, ensured.name)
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
        val filterBarItems = CustomCategoryPrefs.getFilterBarItems(appContext)
        val selectable = CustomCategoryPrefs.allSelectableCategories(appContext)
        val selectedCustom = if (selectAfterCreate) cleaned else _uiState.value.selectedCustomCategory
        _uiState.update { state ->
            state.copy(
                customCategories = updatedCustom,
                customCategoryItems = updatedItems,
                filterBarItems = filterBarItems,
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
            val appContext = getApplication<Application>()
            val targetTokens = CustomCategoryPrefs.categoryMatchTokens(appContext, customCategory)
            if (targetTokens.isEmpty()) return emptyList()
            return allMemories.filter { item ->
                val categoryTokens = CustomCategoryPrefs.categoryMatchTokens(appContext, item.categoryTag)
                categoryTokens.any { it in targetTokens } ||
                    item.tags.any { tag ->
                        CustomCategoryPrefs.categoryMatchTokens(appContext, tag).any { it in targetTokens }
                    }
            }
        }
        return when (category) {
            HomeMemoryCategory.ALL -> allMemories
            HomeMemoryCategory.TICKETS -> allMemories.filter { it.isTicket }
            HomeMemoryCategory.OTHER -> {
                val appContext = getApplication<Application>()
                val otherTokens = CustomCategoryPrefs.categoryMatchTokens(appContext, "other")
                allMemories.filter { item ->
                    val rawCategory = item.categoryTag.trim()
                    if (rawCategory.isEmpty()) {
                        !item.isTicket
                    } else {
                        !item.isTicket && CustomCategoryPrefs
                            .categoryMatchTokens(appContext, rawCategory)
                            .any { it in otherTokens }
                    }
                }
            }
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
                val pathsToRemove = mutableSetOf<String>()
                var count = 0
                for (rawId in memoryIds) {
                    val numericId = rawId.toLongOrNull() ?: continue
                    val existing = repo.getScreenshotById(numericId)
                    ReminderAlarmScheduler.cancelAlarm(appContext, numericId)
                    val removed = repo.deleteScreenshot(numericId)
                    if (existing != null) {
                        pathsToRemove.add(existing.filePath)
                        deletePrivateFileIfInsideAppDir(appContext, existing.filePath)
                    }
                    if (removed || existing != null) {
                        count++
                    }
                }

                // Also clean up any DB row referencing one of the deleted paths
                for (path in pathsToRemove) {
                    repo.getScreenshotByFilePath(path)?.let { entity ->
                        ReminderAlarmScheduler.cancelAlarm(appContext, entity.id)
                        repo.deleteScreenshot(entity.id)
                    }
                }
                count
            }

            val label = if (deletedCount == 1) "Deleted 1 memory" else "Deleted $deletedCount memories"
            _uiState.update { it.copy(statusMessage = label) }
            refresh()
            onComplete(deletedCount)
        }
    }

    private fun deletePrivateFileIfInsideAppDir(context: Context, filePath: String) {
        if (filePath.isBlank()) return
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
                        audioPath = mem.audioPath,
                        categoryTag = mem.categoryTag,
                        tags = mem.tags,
                        processingStatus = entity.processingStatus,
                        processingTier = entity.processingTier,
                        timestampLabel = mem.timestamp
                    ) to Triple(entity.detectedDatetime, entity.isReminderDismissed, mem)
                }

                val combined = dbItems
                val now = System.currentTimeMillis()
                val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val todayKey = dayFormat.format(Date(now))
                val savedTodayCount = dbEntities.count { entity ->
                    dayFormat.format(Date(entity.capturedAt)) == todayKey
                }
                val isForToday: (String?, Long) -> Boolean = { rawIso, capturedAt ->
                    val millis = ReminderAlarmScheduler.parseDatetimeMillis(rawIso)
                    if (millis != null) {
                        dayFormat.format(Date(millis)) == todayKey
                    } else {
                        dayFormat.format(Date(capturedAt)) == todayKey
                    }
                }
                val pendingTaskCount = dbEntities.zip(dbItems).sumOf { (entity, pair) ->
                    val (_, meta) = pair
                    if (isForToday(entity.detectedDatetime, entity.capturedAt)) {
                        meta.third.todos.count { !it.isDone }
                    } else {
                        0
                    }
                }
                val todayReminderCount = dbEntities.zip(dbItems).count { (entity, pair) ->
                    val (card, meta) = pair
                    val (rawIso, isDismissed, mem) = meta
                    if (isDismissed) return@count false
                    val hasSchedule = mem.schedules.isNotEmpty()
                    val hasDatetime = !rawIso.isNullOrBlank()
                    if (!hasSchedule && !card.isTicket && !hasDatetime) return@count false
                    isForToday(rawIso, entity.capturedAt)
                }
                val upcomingReminders = combined
                    .mapNotNull { (card, meta) ->
                        val (rawIso, isDismissed, mem) = meta
                        if (isDismissed) return@mapNotNull null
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
                val filterBarItems = CustomCategoryPrefs.getFilterBarItems(appContext)
                val greetingEnabled = GreetingPreferences.isGreetingEnabled(appContext)
                val greetingText = GreetingPreferences.formatGreeting(appContext)
                HomeLoadResult(
                    memories = combined.map { it.first },
                    upcomingReminders = upcomingReminders,
                    failedCount = failedCount,
                    customCategoryItems = customCategoryItems,
                    selectableCategories = selectableCategories,
                    greetingEnabled = greetingEnabled,
                    greetingText = greetingText,
                    filterBarItems = filterBarItems,
                    pendingTaskCount = pendingTaskCount,
                    todayReminderCount = todayReminderCount,
                    savedTodayCount = savedTodayCount
                )
            }

            _uiState.update { state ->
                val customCategories = loaded.customCategoryItems.map { it.name }
                val selectedCustom = state.selectedCustomCategory?.takeIf { sel ->
                    loaded.filterBarItems.any { item ->
                        item.key.equals(sel, ignoreCase = true) ||
                            item.name.equals(sel, ignoreCase = true)
                    }
                }
                val nextSelectedCategory = if (state.selectedCustomCategory != null && selectedCustom == null) {
                    HomeMemoryCategory.ALL
                } else {
                    state.selectedCategory
                }
                state.copy(
                    isLoading = false,
                    greetingEnabled = loaded.greetingEnabled,
                    greetingText = loaded.greetingText,
                    customCategories = customCategories,
                    customCategoryItems = loaded.customCategoryItems,
                    filterBarItems = loaded.filterBarItems,
                    selectableCategories = loaded.selectableCategories,
                    selectedCategory = nextSelectedCategory,
                    selectedCustomCategory = selectedCustom,
                    allMemories = loaded.memories,
                    filteredMemories = filterMemories(loaded.memories, nextSelectedCategory, selectedCustom),
                    upcomingReminders = loaded.upcomingReminders,
                    failedCount = loaded.failedCount,
                    pendingTaskCount = loaded.pendingTaskCount,
                    todayReminderCount = loaded.todayReminderCount,
                    savedTodayCount = loaded.savedTodayCount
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
                SimpleDateFormat("d MMM 'at' ${ThemePreferences.timePattern()}", Locale.getDefault()).format(Date(millis))
            } else {
                fallback
            }
        }
    }
}
