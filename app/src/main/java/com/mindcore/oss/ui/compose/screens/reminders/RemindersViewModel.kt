package com.mindcore.oss.ui.compose.screens.reminders

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mindcore.oss.alarm.ReminderAlarmScheduler
import com.mindcore.oss.data.CapturedMemoryStore
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.settings.CustomCategoryPrefs
import com.mindcore.oss.ui.compose.screens.home.HomeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar

enum class ReminderTab(val label: String) {
    UPCOMING("Upcoming"),
    PAST("Past"),
    ALL("All")
}

enum class ReminderPriority(val label: String) {
    HIGH("High Priority"),
    MEDIUM("Medium"),
    LOW("Low Priority"),
    PAST("Past")
}

@Immutable
data class ReminderUiItem(
    val memoryId: String,
    val title: String,
    val body: String,
    val dateTimeChipLabel: String,
    val imagePath: String?,
    val isPast: Boolean,
    val sortMillis: Long,
    val rawIsoDatetime: String?,
    val alarmEnabled: Boolean,
    val sectionKey: String,
    val sectionTitle: String,
    val priority: ReminderPriority,
    val categoryWire: String = "other",
    val categoryLabel: String = "Other"
)

@Immutable
data class ReminderSection(
    val key: String,
    val title: String,
    val items: List<ReminderUiItem>
)

@Immutable
data class RemindersUiState(
    val isLoading: Boolean = true,
    val selectedTab: ReminderTab = ReminderTab.UPCOMING,
    val reminders: List<ReminderUiItem> = emptyList(),
    val selectableCategories: List<Pair<String, String>> = emptyList()
) {
    val visibleReminders: List<ReminderUiItem>
        get() = when (selectedTab) {
            ReminderTab.UPCOMING -> reminders.filter { !it.isPast }
            ReminderTab.PAST -> reminders.filter { it.isPast }
            ReminderTab.ALL -> reminders
        }
}

class RemindersViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = MindCoreRepository.getInstance(application)
    private val _uiState = MutableStateFlow(RemindersUiState())
    val uiState: StateFlow<RemindersUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun selectTab(tab: ReminderTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun toggleAlarm(item: ReminderUiItem, enabled: Boolean) {
        val idLong = item.memoryId.toLongOrNull() ?: return
        val appContext = getApplication<Application>()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                setAlarmDisabledPref(appContext, idLong, !enabled)
                if (enabled) {
                    ReminderAlarmScheduler.scheduleIfUpcoming(
                        context = appContext,
                        screenshotId = idLong,
                        title = item.title,
                        snippet = item.body,
                        isoDatetime = item.rawIsoDatetime
                    )
                } else {
                    ReminderAlarmScheduler.cancelAlarm(appContext, idLong)
                }
            }
            _uiState.update { state ->
                state.copy(
                    reminders = state.reminders.map { existing ->
                        if (existing.memoryId == item.memoryId) {
                            existing.copy(alarmEnabled = enabled)
                        } else {
                            existing
                        }
                    }
                )
            }
        }
    }

    fun addCustomCategory(rawName: String): Pair<Boolean, String?> {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) return false to "Please enter a category name"
        val appContext = getApplication<Application>()
        val added = CustomCategoryPrefs.addCustomCategory(appContext, trimmed)
        if (!added) return false to "Category already exists"
        val refreshed = CustomCategoryPrefs.allSelectableCategories(appContext)
        _uiState.update { it.copy(selectableCategories = refreshed) }
        return true to null
    }

    fun addCustomCategoryAndAssign(item: ReminderUiItem, rawName: String): Pair<Boolean, String?> {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) return false to "Please enter a category name"
        val appContext = getApplication<Application>()
        val added = CustomCategoryPrefs.addCustomCategory(appContext, trimmed)
        if (!added) return false to "Category already exists"
        val slug = CustomCategoryPrefs.toSlug(trimmed)
        val refreshed = CustomCategoryPrefs.allSelectableCategories(appContext)
        _uiState.update { it.copy(selectableCategories = refreshed) }
        updateReminderCategory(item, slug)
        return true to null
    }

    fun updateReminderCategory(item: ReminderUiItem, newCategoryWire: String) {
        val idLong = item.memoryId.toLongOrNull() ?: return
        val normalized = newCategoryWire.trim().ifBlank { "other" }
        val display = CustomCategoryPrefs.displayLabel(normalized)
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val entity = repo.getScreenshotById(idLong) ?: return@withContext
                repo.updateAiEnrichment(
                    id = entity.id,
                    title = entity.title,
                    summary = entity.summary,
                    category = normalized,
                    tags = entity.tags,
                    detectedDatetime = entity.detectedDatetime,
                    reminderSnippet = entity.reminderSnippet,
                    todoItemsJson = entity.todoItemsJson,
                    processingTier = entity.processingTier,
                    processingStatus = entity.processingStatus,
                    errorMessage = entity.errorMessage
                )
            }
            _uiState.update { state ->
                state.copy(
                    reminders = state.reminders.map { existing ->
                        if (existing.memoryId == item.memoryId) {
                            existing.copy(
                                categoryWire = normalized,
                                categoryLabel = display
                            )
                        } else {
                            existing
                        }
                    }
                )
            }
        }
    }

    fun refresh() {
        val appContext = getApplication<Application>()
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                val todayEndMs = endOfDayMillis(now, addDays = 0)
                val weekEndMs = endOfDayMillis(now, addDays = 7)

                val dbEntities = repo.getAllScreenshots().filter { File(it.filePath).exists() }
                val dbPaths = dbEntities.map { it.filePath }.toSet()

                val dbReminders = dbEntities.mapNotNull { entity ->
                    val mem = entity.toMemoryItem()
                    if (mem.schedules.isEmpty()) return@mapNotNull null
                    val rawIso = entity.detectedDatetime
                    val millis = ReminderAlarmScheduler.parseDatetimeMillis(rawIso)
                    val isPast = millis != null && millis < now
                    val schedule = mem.schedules.firstOrNull()
                    val chipLabel = HomeViewModel.formatReminderLabel(
                        rawIso = rawIso,
                        fallback = schedule?.timeLabel ?: mem.timestamp
                    )
                    val body = schedule?.location?.takeIf { it.isNotBlank() } ?: mem.summary
                    val alarmEnabled = !isAlarmDisabledPref(appContext, entity.id)
                    val (sectionKey, sectionTitle, priority) = classifyReminder(
                        millis = millis,
                        isPast = isPast,
                        todayEndMs = todayEndMs,
                        weekEndMs = weekEndMs
                    )
                    val catWire = entity.category.ifBlank { "other" }
                    ReminderUiItem(
                        memoryId = mem.id,
                        title = mem.title,
                        body = body,
                        dateTimeChipLabel = chipLabel,
                        imagePath = mem.imagePaths.firstOrNull(),
                        isPast = isPast,
                        sortMillis = millis ?: Long.MAX_VALUE,
                        rawIsoDatetime = rawIso,
                        alarmEnabled = alarmEnabled,
                        sectionKey = sectionKey,
                        sectionTitle = sectionTitle,
                        priority = priority,
                        categoryWire = catWire,
                        categoryLabel = CustomCategoryPrefs.displayLabel(catWire)
                    )
                }

                val legacyReminders = CapturedMemoryStore.loadCaptures(appContext)
                    .filter { it.imagePaths.firstOrNull() !in dbPaths && it.schedules.isNotEmpty() }
                    .map { mem ->
                        val schedule = mem.schedules.firstOrNull()
                        val catWire = mem.categoryTag.ifBlank { "other" }
                        ReminderUiItem(
                            memoryId = mem.id,
                            title = mem.title,
                            body = schedule?.location?.takeIf { it.isNotBlank() } ?: mem.summary,
                            dateTimeChipLabel = schedule?.timeLabel ?: mem.timestamp,
                            imagePath = mem.imagePaths.firstOrNull(),
                            isPast = false,
                            sortMillis = Long.MAX_VALUE,
                            rawIsoDatetime = null,
                            alarmEnabled = false,
                            sectionKey = "later",
                            sectionTitle = "Upcoming",
                            priority = ReminderPriority.LOW,
                            categoryWire = catWire,
                            categoryLabel = CustomCategoryPrefs.displayLabel(catWire)
                        )
                    }

                (dbReminders + legacyReminders).sortedWith(
                    compareBy<ReminderUiItem> { it.isPast }
                        .thenBy { if (it.isPast) -it.sortMillis else it.sortMillis }
                )
            }

            val selectable = withContext(Dispatchers.IO) {
                CustomCategoryPrefs.allSelectableCategories(appContext)
            }
            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    reminders = loaded,
                    selectableCategories = selectable
                )
            }
        }
    }

    private fun classifyReminder(
        millis: Long?,
        isPast: Boolean,
        todayEndMs: Long,
        weekEndMs: Long
    ): Triple<String, String, ReminderPriority> {
        return when {
            isPast -> Triple("past", "Earlier", ReminderPriority.PAST)
            millis == null -> Triple("later", "Later", ReminderPriority.LOW)
            millis <= todayEndMs -> Triple("today", "Today", ReminderPriority.HIGH)
            millis <= weekEndMs -> Triple("week", "This Week", ReminderPriority.MEDIUM)
            else -> Triple("later", "Later", ReminderPriority.LOW)
        }
    }

    private fun endOfDayMillis(now: Long, addDays: Int): Long {
        return Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, addDays)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    private fun isAlarmDisabledPref(context: Context, id: Long): Boolean {
        val prefs = context.getSharedPreferences(PREFS_ALARMS, Context.MODE_PRIVATE)
        return prefs.getBoolean("muted_$id", false)
    }

    private fun setAlarmDisabledPref(context: Context, id: Long, disabled: Boolean) {
        context.getSharedPreferences(PREFS_ALARMS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("muted_$id", disabled)
            .apply()
    }

    companion object {
        private const val PREFS_ALARMS = "mindcore_alarm_prefs"
    }
}
