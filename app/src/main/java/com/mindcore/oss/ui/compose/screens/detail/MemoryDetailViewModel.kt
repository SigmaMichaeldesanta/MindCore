package com.mindcore.oss.ui.compose.screens.detail

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Observer
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkQuery
import com.mindcore.oss.ai.AudioTranscriptionWorker
import com.mindcore.oss.ai.ScreenshotAnalysisWorker
import com.mindcore.oss.ai.local.LocalModelPrefs
import com.mindcore.oss.ai.local.LocalModelSupport
import com.mindcore.oss.ai.local.MapReduceSummarizer
import com.mindcore.oss.ai.local.SummarizationState
import com.mindcore.oss.alarm.ReminderAlarmScheduler
import com.mindcore.oss.data.db.CollectionEntity
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.data.db.ScreenshotCollectionMembership
import com.mindcore.oss.data.db.ScreenshotEntity
import com.mindcore.oss.model.MemoryItem
import com.mindcore.oss.model.TodoItem
import com.mindcore.oss.model.TodoJsonHelper
import com.mindcore.oss.ocr.ScreenshotOcrProcessor
import com.mindcore.oss.ocr.TicketReminderExtractor
import com.mindcore.oss.settings.AiSettingsStore
import com.mindcore.oss.settings.CustomCategoryPrefs
import com.mindcore.oss.settings.ModelAttributionPrefs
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

data class MemoryDetailUiState(
    val isLoading: Boolean = true,
    val notFound: Boolean = false,
    val memoryId: String = "",
    val entity: ScreenshotEntity? = null,
    val memory: MemoryItem? = null,
    val analyzedDateLabel: String = "",
    val modelLabel: String = "",
    val isCloudModel: Boolean = false,
    val categoryWire: String = "other",
    val categoryLabel: String = "Other",
    val categoryIconKey: String? = null,
    val categoryEmoji: String? = null,
    val selectableCategories: List<Pair<String, String>> = emptyList(),
    val isAudioMemo: Boolean = false,
    val imagePath: String? = null,
    val audioPath: String? = null,
    val memberships: List<ScreenshotCollectionMembership> = emptyList(),
    val availableCollections: List<CollectionEntity> = emptyList(),
    val todos: List<TodoItem> = emptyList(),
    val ticketDetails: TicketReminderExtractor.TicketDetails? = null,
    val scheduledAlarmIso: String? = null,
    val scheduledAlarmDisplay: String? = null,
    val isAlarmMuted: Boolean = false,
    val hasUpcomingAlarm: Boolean = false,
    val borderAnimationTrigger: Int = 0,
    val statusBannerMessage: String? = null,
    val summarizationState: SummarizationState = SummarizationState.Idle,
    val isLocalModelReady: Boolean = false,
    val relatedMemories: List<MemoryItem> = emptyList()
) {
    val ocrOrTranscriptText: String
        get() {
            val e = entity
            return if (e != null) {
                e.ocrText.ifBlank {
                    if (e.isAudioMemo()) "Transcribing audio memo…" else "No text detected in this screenshot."
                }
            } else {
                memory?.originalContent.orEmpty()
            }
        }

    val copyableText: String
        get() = entity?.ocrText?.ifBlank { "" } ?: memory?.originalContent.orEmpty()

    val isProcessing: Boolean
        get() = entity?.processingStatus == MindCoreRepository.STATUS_PROCESSING

    val isHeldSensitive: Boolean
        get() = entity?.processingTier == MindCoreRepository.TIER_HELD_SENSITIVE

    val isFailed: Boolean
        get() = entity?.processingStatus == MindCoreRepository.STATUS_FAILED

    val isLocalSummarizing: Boolean
        get() = summarizationState is SummarizationState.ExtractingOcr ||
            summarizationState is SummarizationState.SummarizingChunk ||
            summarizationState is SummarizationState.MergingChunks
}

class MemoryDetailViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repo = MindCoreRepository.getInstance(appContext)
    private val workManager = WorkManager.getInstance(appContext)
    private val summarizer = MapReduceSummarizer.getInstance(appContext)
    private val localPrefs = LocalModelPrefs.getInstance(appContext)
    private val aiSettingsStore = AiSettingsStore(appContext)

    private var activeMemoryId: String? = null
    private var lastObservedStatus: String? = null

    private val _uiState = MutableStateFlow(MemoryDetailUiState())
    val uiState: StateFlow<MemoryDetailUiState> = _uiState.asStateFlow()

    private val workLiveData = workManager.getWorkInfosLiveData(
        WorkQuery.Builder
            .fromStates(listOf(WorkInfo.State.RUNNING, WorkInfo.State.SUCCEEDED, WorkInfo.State.FAILED))
            .build()
    )

    private val workObserver = Observer<List<WorkInfo>> {
        val currentId = activeMemoryId ?: return@Observer
        loadMemory(currentId, isInitialOpen = false)
    }

    init {
        workLiveData.observeForever(workObserver)
        observeLocalSummarizer()
    }

    private fun observeLocalSummarizer() {
        viewModelScope.launch {
            summarizer.state.collect { sumState ->
                _uiState.update { it.copy(summarizationState = sumState) }
                if (sumState is SummarizationState.Completed) {
                    val currentId = activeMemoryId
                    if (currentId != null) {
                        loadMemory(currentId, isInitialOpen = false, forceBorderAnim = true)
                    }
                }
            }
        }
    }

    override fun onCleared() {
        workLiveData.removeObserver(workObserver)
        super.onCleared()
    }

    fun bind(memoryId: String, isNewlyAnalyzed: Boolean) {
        val isNewTarget = activeMemoryId != memoryId
        activeMemoryId = memoryId
        if (isNewTarget) {
            lastObservedStatus = null
            _uiState.update { it.copy(relatedMemories = emptyList()) }
            loadMemory(memoryId, isInitialOpen = true, forceBorderAnim = isNewlyAnalyzed)
        } else {
            loadMemory(memoryId, isInitialOpen = false, forceBorderAnim = isNewlyAnalyzed)
        }
    }

    fun refresh() {
        val id = activeMemoryId ?: return
        loadMemory(id, isInitialOpen = false)
    }

    private fun loadMemory(
        memoryId: String,
        isInitialOpen: Boolean,
        forceBorderAnim: Boolean = false
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val numericId = memoryId.toLongOrNull()
            val entity = if (numericId != null) repo.getScreenshotById(numericId) else null
            val localModelReady = LocalModelSupport.isModelDownloaded(
                appContext,
                localPrefs.getSelectedLlmModel()
            )

            if (entity != null) {
                val memory = entity.toMemoryItem()
                val dateLabel = formatAnalyzedDate(entity.capturedAt)
                val attribution = ModelAttributionPrefs.getModelAttribution(appContext, entity)
                val modelLabel = attribution.label
                val isCloudModel = attribution.isCloud
                val categoryWire = entity.category.ifBlank { "other" }
                val categoryMeta = CustomCategoryPrefs.getCategoryMeta(appContext, categoryWire)
                val categoryLabel = categoryMeta?.name ?: CustomCategoryPrefs.displayLabel(categoryWire)
                val selectableCategories = CustomCategoryPrefs.allSelectableCategories(appContext)
                val memberships = repo.getCollectionMembershipsForScreenshot(entity.id)
                val assignedIds = memberships.map { it.collectionId }.toSet()
                val available = repo.getAllCollections().filter { it.id !in assignedIds }
                val relatedMemories = repo.getRelatedScreenshots(entity.id, limit = 5)
                    .map { it.toMemoryItem() }
                val isAudio = entity.isAudioMemo()
                val resolvedImage = if (!isAudio) {
                    entity.filePath.takeIf { it.isNotBlank() && File(it).exists() }
                } else {
                    null
                }
                val resolvedAudio = if (isAudio) {
                    entity.filePath.takeIf { it.isNotBlank() && File(it).exists() }
                } else {
                    null
                }

                val extractionSource = buildString {
                    if (entity.ocrText.isNotBlank()) append(entity.ocrText)
                    if (entity.summary.isNotBlank()) {
                        if (isNotEmpty()) append('\n')
                        append(entity.summary)
                    }
                }
                val ticketDetails = if (entity.isReminderDismissed) {
                    null
                } else {
                    withContext(Dispatchers.Default) {
                        TicketReminderExtractor.extractTicketDetails(
                            rawText = extractionSource,
                            title = entity.title.ifBlank { memory.title }
                        )
                    }
                }

                val effectiveAlarmIso = if (entity.isReminderDismissed) {
                    null
                } else {
                    entity.detectedDatetime?.takeIf { it.isNotBlank() }
                        ?: ticketDetails?.isoDateTime?.takeIf { it.isNotBlank() }
                }
                val alarmMillis = effectiveAlarmIso?.let {
                    ReminderAlarmScheduler.parseDatetimeMillis(it)
                }
                val alarmDisplay = effectiveAlarmIso?.let {
                    ReminderAlarmScheduler.formatDisplayDatetime(it)
                }
                val isMuted = !entity.isReminderDismissed && entity.isAlarmMuted
                val hasUpcoming = !entity.isReminderDismissed &&
                    alarmMillis != null &&
                    alarmMillis > System.currentTimeMillis() &&
                    !isMuted

                val justCompleted = lastObservedStatus == MindCoreRepository.STATUS_PROCESSING &&
                    entity.processingStatus == MindCoreRepository.STATUS_COMPLETED
                lastObservedStatus = entity.processingStatus

                _uiState.update { prev ->
                    val nextTrigger = if (isInitialOpen || forceBorderAnim || justCompleted) {
                        prev.borderAnimationTrigger + 1
                    } else {
                        prev.borderAnimationTrigger
                    }
                    MemoryDetailUiState(
                        isLoading = false,
                        notFound = false,
                        memoryId = entity.id.toString(),
                        entity = entity,
                        memory = memory,
                        analyzedDateLabel = dateLabel,
                        modelLabel = modelLabel,
                        isCloudModel = isCloudModel,
                        categoryWire = categoryWire,
                        categoryLabel = categoryLabel,
                        categoryIconKey = categoryMeta?.iconKey,
                        categoryEmoji = categoryMeta?.emoji,
                        selectableCategories = selectableCategories,
                        isAudioMemo = isAudio,
                        imagePath = resolvedImage,
                        audioPath = resolvedAudio,
                        memberships = memberships,
                        availableCollections = available,
                        todos = TodoJsonHelper.sortUncheckedFirst(memory.todos),
                        ticketDetails = ticketDetails,
                        scheduledAlarmIso = effectiveAlarmIso,
                        scheduledAlarmDisplay = alarmDisplay,
                        isAlarmMuted = isMuted,
                        hasUpcomingAlarm = hasUpcoming,
                        borderAnimationTrigger = nextTrigger,
                        statusBannerMessage = prev.statusBannerMessage,
                        summarizationState = prev.summarizationState,
                        isLocalModelReady = localModelReady,
                        relatedMemories = relatedMemories
                    )
                }
            } else {
                _uiState.update {
                    MemoryDetailUiState(
                        isLoading = false,
                        notFound = true,
                        memoryId = memoryId,
                        summarizationState = it.summarizationState,
                        isLocalModelReady = localModelReady
                    )
                }
            }
        }
    }

    fun setReminder(triggerAtMillis: Long, snippet: String? = null) {
        val state = _uiState.value
        val entity = state.entity
        if (entity == null) {
            _uiState.update {
                it.copy(statusBannerMessage = "Save this memory before setting a reminder")
            }
            return
        }
        val now = System.currentTimeMillis()
        if (triggerAtMillis <= now) {
            _uiState.update {
                it.copy(statusBannerMessage = "Please choose a future date and time")
            }
            return
        }

        val isoDatetime = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
            .format(Date(triggerAtMillis))
        val resolvedSnippet = snippet?.takeIf { it.isNotBlank() }
            ?: state.ticketDetails?.reminderSnippet?.takeIf { it.isNotBlank() }
            ?: entity.reminderSnippet.takeIf { it.isNotBlank() }
            ?: entity.title.ifBlank { "Upcoming reminder" }
        val displayLabel = ReminderAlarmScheduler.formatDisplayDatetime(isoDatetime)
            ?: isoDatetime

        viewModelScope.launch(Dispatchers.IO) {
            repo.setReminder(
                id = entity.id,
                detectedDatetime = isoDatetime,
                reminderSnippet = resolvedSnippet
            )
            ReminderAlarmScheduler.scheduleAtMillis(
                context = appContext,
                screenshotId = entity.id,
                title = entity.title.ifBlank { "Upcoming Reminder" },
                snippet = resolvedSnippet,
                triggerAtMillis = triggerAtMillis
            )
            _uiState.update {
                it.copy(
                    scheduledAlarmIso = isoDatetime,
                    scheduledAlarmDisplay = displayLabel,
                    isAlarmMuted = false,
                    hasUpcomingAlarm = true,
                    statusBannerMessage = "Alarm set for $displayLabel"
                )
            }
            loadMemory(entity.id.toString(), isInitialOpen = false)
        }
    }

    /**
     * Deletes only the reminder attached to this memory while keeping the memory card
     * and its saved capture file intact.
     */
    fun deleteReminder() {
        val state = _uiState.value
        val entity = state.entity ?: return
        viewModelScope.launch(Dispatchers.IO) {
            ReminderAlarmScheduler.deleteReminderOnly(appContext, entity.id)
            _uiState.update {
                it.copy(
                    entity = it.entity?.copy(
                        detectedDatetime = null,
                        reminderSnippet = "",
                        isAlarmMuted = false,
                        isReminderDismissed = true
                    ),
                    ticketDetails = null,
                    scheduledAlarmIso = null,
                    scheduledAlarmDisplay = null,
                    isAlarmMuted = false,
                    hasUpcomingAlarm = false,
                    statusBannerMessage = "Reminder deleted"
                )
            }
            loadMemory(entity.id.toString(), isInitialOpen = false)
        }
    }

    fun toggleAlarmMute() {
        val state = _uiState.value
        val entity = state.entity ?: return
        val nextMuted = !state.isAlarmMuted
        val iso = state.scheduledAlarmIso
        val snippet = state.ticketDetails?.reminderSnippet?.takeIf { it.isNotBlank() }
            ?: entity.reminderSnippet.ifBlank { entity.title.ifBlank { "Upcoming reminder" } }

        viewModelScope.launch(Dispatchers.IO) {
            repo.setAlarmMuted(entity.id, nextMuted)
            val upcoming = if (nextMuted) {
                ReminderAlarmScheduler.cancelAlarm(appContext, entity.id)
                false
            } else {
                ReminderAlarmScheduler.scheduleIfUpcoming(
                    context = appContext,
                    screenshotId = entity.id,
                    title = entity.title.ifBlank { "Upcoming Reminder" },
                    snippet = snippet,
                    isoDatetime = iso
                )
                val millis = ReminderAlarmScheduler.parseDatetimeMillis(iso)
                millis != null && millis > System.currentTimeMillis()
            }
            _uiState.update {
                it.copy(
                    isAlarmMuted = nextMuted,
                    hasUpcomingAlarm = upcoming,
                    statusBannerMessage = if (nextMuted) {
                        "Reminder alarm muted"
                    } else if (upcoming) {
                        "Reminder alarm enabled"
                    } else {
                        "Pick a future time to enable this alarm"
                    }
                )
            }
        }
    }

    fun reanalyze() {
        val state = _uiState.value
        val entity = state.entity
        val imagePath = state.imagePath
        if (state.isProcessing || state.isLocalSummarizing) return

        val cloudEnabled = localPrefs.isCloudAiEnabled() && aiSettingsStore.isConfigured()
        val hasLocalAsr = localPrefs.isLocalAiEnabled() &&
            LocalModelSupport.isModelDownloaded(appContext, localPrefs.getSelectedAsrModel())

        // Always route audio memos through AudioTranscriptionWorker so local TinyASR transcribes
        // the WAV first before either Cloud AI or the local LLM summarizes the transcript.
        if (entity?.isAudioMemo() == true) {
            _uiState.update {
                it.copy(
                    borderAnimationTrigger = it.borderAnimationTrigger + 1,
                    statusBannerMessage = if (hasLocalAsr) {
                        "Transcribing audio with TinyASR…"
                    } else {
                        "Resending to AI…"
                    }
                )
            }
            AudioTranscriptionWorker.enqueue(appContext, entity.id, isUserInitiated = true)
            refresh()
            return
        }

        // Prefer local LiteRT-LM summarization when no cloud endpoint is enabled and a local LLM is ready.
        if (!cloudEnabled && state.isLocalModelReady && entity != null) {
            summarizeLocally()
            return
        }

        _uiState.update {
            it.copy(
                borderAnimationTrigger = it.borderAnimationTrigger + 1,
                statusBannerMessage = "Resending to AI…"
            )
        }

        if (!imagePath.isNullOrBlank()) {
            ScreenshotOcrProcessor.reprocessForCloud(appContext, entity?.id, imagePath) { newId ->
                activeMemoryId = newId.toString()
                refresh()
            }
        } else if (entity != null) {
            ScreenshotAnalysisWorker.analyzeAnyway(appContext, entity.id)
            refresh()
        }
    }

    fun summarizeLocally() {
        val state = _uiState.value
        val entity = state.entity ?: return
        if (state.isLocalSummarizing) return

        // Never feed the placeholder "Audio recorded locally" string into the local LLM.
        // Transcribe untranscribed voice memos via TinyASR / Cloud AI first.
        if (entity.isAudioMemo() && entity.ocrText.isBlank()) {
            val cloudEnabled = localPrefs.isCloudAiEnabled() && aiSettingsStore.isConfigured()
            val hasLocalAsr = localPrefs.isLocalAiEnabled() &&
                LocalModelSupport.isModelDownloaded(appContext, localPrefs.getSelectedAsrModel())
            if (hasLocalAsr || cloudEnabled) {
                _uiState.update {
                    it.copy(
                        borderAnimationTrigger = it.borderAnimationTrigger + 1,
                        statusBannerMessage = if (hasLocalAsr) {
                            "Transcribing audio with TinyASR…"
                        } else {
                            "Transcribing audio with AI…"
                        }
                    )
                }
                AudioTranscriptionWorker.enqueue(appContext, entity.id, isUserInitiated = true)
                refresh()
            } else {
                _uiState.update {
                    it.copy(statusBannerMessage = "Download TinyASR in Settings > AI Models to transcribe audio.")
                }
            }
            return
        }

        val ocrFallback = entity.ocrText
        summarizer.summarizeMemory(
            memoryId = entity.id,
            ocrTextProvider = {
                ocrFallback.ifBlank {
                    state.memory?.originalContent.orEmpty()
                }
            },
            persistToRepository = true
        )
    }

    fun cancelLocalSummarization() {
        summarizer.cancel()
    }

    fun dismissSummarizationStatus() {
        summarizer.resetIdle()
    }

    fun analyzeAnyway() {
        val entity = _uiState.value.entity ?: return
        ScreenshotAnalysisWorker.analyzeAnyway(appContext, entity.id)
        _uiState.update { it.copy(statusBannerMessage = "Released sensitive hold and queued for analysis") }
        refresh()
    }

    fun retryAnalysis() {
        val entity = _uiState.value.entity ?: return
        if (entity.isAudioMemo()) {
            AudioTranscriptionWorker.enqueue(appContext, entity.id)
        } else {
            ScreenshotAnalysisWorker.retryScreenshot(appContext, entity.id)
        }
        _uiState.update { it.copy(statusBannerMessage = "Re-queued for cloud analysis") }
        refresh()
    }

    fun assignToCollection(collection: CollectionEntity) {
        val entity = _uiState.value.entity ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.assignScreenshotToCollection(
                collectionId = collection.id,
                screenshotId = entity.id,
                assignedBy = MindCoreRepository.ASSIGNED_BY_USER
            )
            loadMemory(entity.id.toString(), isInitialOpen = false)
        }
    }

    fun removeFromCollection(collectionId: Long) {
        val entity = _uiState.value.entity ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.removeScreenshotFromCollection(collectionId, entity.id)
            loadMemory(entity.id.toString(), isInitialOpen = false)
        }
    }

    fun toggleTodo(todo: TodoItem) {
        val entity = _uiState.value.entity
        val updated = TodoJsonHelper.sortUncheckedFirst(
            _uiState.value.todos.map { item ->
                if (item.id == todo.id) item.copy(isDone = !item.isDone) else item
            }
        )
        _uiState.update { it.copy(todos = updated) }
        if (entity != null) {
            viewModelScope.launch(Dispatchers.IO) {
                repo.updateTodoItems(entity.id, TodoJsonHelper.toJson(updated))
            }
        }
    }

    fun clearTodos() {
        val entity = _uiState.value.entity ?: return
        _uiState.update {
            it.copy(
                todos = emptyList(),
                entity = entity.copy(todoItemsJson = ""),
                statusBannerMessage = "Tasks deleted"
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            repo.updateTodoItems(entity.id, "")
        }
    }

    fun addCustomCategory(rawName: String): Pair<Boolean, String?> {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) return false to "Please enter a category name"
        val added = CustomCategoryPrefs.addCustomCategory(appContext, trimmed)
        if (!added) return false to "Category already exists"
        val slug = CustomCategoryPrefs.toSlug(trimmed)
        val refreshed = CustomCategoryPrefs.allSelectableCategories(appContext)
        _uiState.update { it.copy(selectableCategories = refreshed) }
        updateCategory(slug)
        return true to null
    }

    fun updateCategory(newCategoryWire: String) {
        val entity = _uiState.value.entity ?: return
        val normalized = newCategoryWire.trim().ifBlank { "other" }
        val meta = CustomCategoryPrefs.getCategoryMeta(appContext, normalized)
        val display = meta?.name ?: CustomCategoryPrefs.displayLabel(normalized)
        viewModelScope.launch(Dispatchers.IO) {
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
            _uiState.update {
                it.copy(
                    categoryWire = normalized,
                    categoryLabel = display,
                    categoryIconKey = meta?.iconKey,
                    categoryEmoji = meta?.emoji,
                    entity = entity.copy(category = normalized),
                    statusBannerMessage = "Category set to $display"
                )
            }
            loadMemory(entity.id.toString(), isInitialOpen = false)
        }
    }

    fun deleteCurrentMemory(onDeleted: () -> Unit) {
        val entity = _uiState.value.entity ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                ReminderAlarmScheduler.cancelAlarm(appContext, entity.id)
                repo.deleteScreenshot(entity.id)
                runCatching {
                    val filesRoot = appContext.filesDir.canonicalFile
                    val target = File(entity.filePath).canonicalFile
                    if (target.path.startsWith(filesRoot.path) && target.exists()) {
                        target.delete()
                    }
                }
            }
            onDeleted()
        }
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBannerMessage = null) }
    }

    private fun formatAnalyzedDate(timestampMs: Long): String {
        val formatter = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        return "Analyzed: ${formatter.format(Date(timestampMs))}"
    }
}
