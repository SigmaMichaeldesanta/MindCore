package com.mindcore.oss.ui.compose.screens.conversation

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mindcore.oss.R
import com.mindcore.oss.ai.OpenAiCompatibleAnalyzer
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.model.MemoryItem
import com.mindcore.oss.settings.AiSettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * ViewModel backing [ConversationScreen] inside Compose navigation.
 * Queries [MindCoreRepository] directly.
 */
class ConversationViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repo = MindCoreRepository.getInstance(appContext)

    private val _uiState = MutableStateFlow(
        ConversationUiState(
            suggestions = DEFAULT_QUERIES.take(MAX_VISIBLE_SUGGESTIONS)
        )
    )
    val uiState: StateFlow<ConversationUiState> = _uiState.asStateFlow()

    private var queryOffset = 0
    private var dynamicQueries: List<String> = DEFAULT_QUERIES
    private var activeSendJob: Job? = null

    init {
        loadDynamicSuggestions()
        refreshCloudConfigStatus()
    }

    fun refreshCloudConfigStatus() {
        viewModelScope.launch {
            val configured = withContext(Dispatchers.IO) {
                runCatching { AiSettingsStore(appContext).isConfigured() }.getOrDefault(false)
            }
            _uiState.update { current ->
                if (current.isCloudConfigured == configured) current
                else current.copy(isCloudConfigured = configured)
            }
        }
    }

    private fun loadAllMemories(): List<MemoryItem> {
        return repo.getAllScreenshots()
            .filter { File(it.filePath).exists() }
            .map { it.toMemoryItem() }
    }

    private fun loadDynamicSuggestions() {
        viewModelScope.launch {
            val suggestions = withContext(Dispatchers.IO) {
                val all = loadAllMemories()
                if (all.isEmpty()) {
                    DEFAULT_QUERIES
                } else {
                    buildList {
                        if (all.any { it.schedules.isNotEmpty() }) {
                            add("What upcoming bookings, flights, or reminders do I have?")
                        }
                        if (all.any { it.todos.isNotEmpty() }) {
                            add("What tasks or items are still unchecked on my to-do lists?")
                        }
                        if (all.any { it.audioPath != null }) {
                            add("Summarize what I recorded in my latest voice memo")
                        }
                        val firstTitle = all.firstOrNull()?.title?.takeIf { it.isNotBlank() }
                        if (firstTitle != null) {
                            add("Tell me the key details from \"$firstTitle\"")
                        }
                        add("Summarize my recent saved memories by topic")
                        add("Which memories mention prices, dates, or action items?")
                    }.distinct()
                }
            }
            dynamicQueries = suggestions.ifEmpty { DEFAULT_QUERIES }
            queryOffset = 0
            applyRotatedSuggestions()
        }
    }

    fun rotateSuggestions() {
        if (dynamicQueries.isNotEmpty()) {
            queryOffset = (queryOffset + 1) % dynamicQueries.size
        }
        applyRotatedSuggestions()
    }

    private fun applyRotatedSuggestions() {
        val list = dynamicQueries
        val count = minOf(MAX_VISIBLE_SUGGESTIONS, list.size)
        val rotated = (0 until count).map { idx -> list[(queryOffset + idx) % list.size] }
        _uiState.update { it.copy(suggestions = rotated) }
    }

    fun toggleThinking() {
        _uiState.update { it.copy(isThinkingEnabled = !it.isThinkingEnabled) }
    }

    fun clearChat() {
        activeSendJob?.cancel()
        activeSendJob = null
        _uiState.update {
            it.copy(
                messages = emptyList(),
                isSending = false
            )
        }
    }

    fun sendMessage(rawQuery: String) {
        val query = rawQuery.trim()
        val snapshot = _uiState.value
        if (query.isEmpty() || snapshot.isSending) return

        val thinkingActive = snapshot.isThinkingEnabled
        val currentMessages = snapshot.messages
        val historySnapshot = currentMessages
            .filter { !it.isPending }
            .map { it.isUser to it.text }

        val userMsg = ChatItemUiModel(
            id = "u_${System.currentTimeMillis()}",
            isUser = true,
            text = query
        )
        val pendingMsg = ChatItemUiModel(
            id = PENDING_MSG_ID,
            isUser = false,
            text = appContext.getString(R.string.chat_searching_status),
            citedMemoriesCount = 0,
            isDeepThink = thinkingActive,
            isPending = true
        )

        _uiState.update {
            it.copy(
                messages = currentMessages + userMsg + pendingMsg,
                isSending = true
            )
        }

        activeSendJob = viewModelScope.launch {
            val answerMsg = withContext(Dispatchers.IO) {
                val ftsHits = runCatching {
                    repo.searchScreenshots(query)
                        .filter { File(it.filePath).exists() }
                        .map { it.toMemoryItem() }
                }.getOrDefault(emptyList())
                val allMemories = loadAllMemories()

                val matched = buildList {
                    val seen = hashSetOf<String>()
                    for (m in ftsHits) {
                        if (seen.add(m.id)) add(m)
                    }
                    val tokens = query.lowercase()
                        .split(TOKEN_SPLIT_REGEX)
                        .map { it.trim(',', '.', '?', '!', '"') }
                        .filter { it.length >= 2 }
                    for (m in allMemories) {
                        if (seen.contains(m.id)) continue
                        val haystack = buildString {
                            append(m.title).append(' ')
                            append(m.summary).append(' ')
                            append(m.originalContent).append(' ')
                            append(m.tags.joinToString(" ")).append(' ')
                            append(m.schedules.joinToString(" ") { "${it.timeLabel} ${it.location}" }).append(' ')
                            append(m.todos.joinToString(" ") { it.text })
                        }.lowercase()
                        if (tokens.any { haystack.contains(it) }) {
                            seen.add(m.id)
                            add(m)
                        }
                    }
                    for (m in allMemories) {
                        if (size >= 15) break
                        if (seen.add(m.id)) add(m)
                    }
                }.take(18)

                val citedCount = if (ftsHits.isNotEmpty()) ftsHits.size else matched.size
                val sourceChips = (if (ftsHits.isNotEmpty()) ftsHits else matched)
                    .distinctBy { it.id }
                    .take(MAX_SOURCE_CHIPS)
                    .map { m ->
                        ChatSourceMemory(
                            id = m.id,
                            title = m.title.ifBlank { "Untitled memory" },
                            sourceApp = m.sourceApp,
                            timestamp = m.timestamp
                        )
                    }

                if (matched.isEmpty()) {
                    return@withContext ChatItemUiModel(
                        id = "a_${System.currentTimeMillis()}",
                        isUser = false,
                        text = "You don't have any saved memories yet. Capture a screenshot, upload a photo with '+', or record a voice memo first.",
                        citedMemoriesCount = 0,
                        isDeepThink = thinkingActive,
                        sources = emptyList()
                    )
                }

                val config = AiSettingsStore(appContext).getConfig()
                if (!config.isConfigured) {
                    val localSummary = buildString {
                        appendLine("AI model is not configured yet (Settings > AI Models), so here are the matching memories found locally:")
                        appendLine()
                        matched.take(5).forEach { m ->
                            appendLine("• ${m.title} (${m.timestamp})")
                            appendLine("  ${m.summary}")
                            if (m.todos.isNotEmpty()) {
                                val todoStr = m.todos.joinToString(", ") {
                                    if (it.isDone) "[x] ${it.text}" else "[ ] ${it.text}"
                                }
                                appendLine("  Todos: $todoStr")
                            }
                        }
                    }.trim()
                    return@withContext ChatItemUiModel(
                        id = "a_${System.currentTimeMillis()}",
                        isUser = false,
                        text = localSummary,
                        citedMemoriesCount = citedCount,
                        isDeepThink = thinkingActive,
                        sources = sourceChips
                    )
                }

                val contextBlock = buildString {
                    matched.forEachIndexed { idx, m ->
                        appendLine("--- Memory ${idx + 1} ---")
                        appendLine("Title: ${m.title}")
                        appendLine("Source: ${m.sourceApp} | Captured: ${m.timestamp} | Category: ${m.categoryTag}")
                        if (m.tags.isNotEmpty()) appendLine("Tags: ${m.tags.joinToString(", ")}")
                        if (m.schedules.isNotEmpty()) {
                            m.schedules.forEach { s ->
                                appendLine("Reminder/Schedule: ${s.timeLabel} — ${s.location}")
                            }
                        }
                        if (m.todos.isNotEmpty()) {
                            appendLine("To-Do Checklist:")
                            m.todos.forEach { t ->
                                appendLine("  - [${if (t.isDone) "done" else "pending"}] ${t.text}")
                            }
                        }
                        appendLine("Summary: ${m.summary}")
                        val contentSnippet = m.originalContent.take(650)
                        if (contentSnippet.isNotBlank()) {
                            appendLine("Extracted Content/Transcript: $contentSnippet")
                        }
                        appendLine()
                    }
                }

                val analyzer = OpenAiCompatibleAnalyzer(
                    chatCompletionsUrl = config.chatCompletionsUrl,
                    apiKey = config.apiKey,
                    modelId = config.selectedModelId
                )
                val result = analyzer.chatAboutMemories(
                    conversationHistory = historySnapshot,
                    userQuery = query,
                    memoriesContext = contextBlock,
                    thinkingEnabled = thinkingActive
                )

                result.fold(
                    onSuccess = { reply ->
                        val formatted = if (!reply.reasoningText.isNullOrBlank()) {
                            "${appContext.getString(R.string.thinking_trace_label)}:\n${reply.reasoningText}\n\n${reply.answerText}"
                        } else {
                            reply.answerText
                        }
                        ChatItemUiModel(
                            id = "a_${System.currentTimeMillis()}",
                            isUser = false,
                            text = formatted.trim(),
                            citedMemoriesCount = citedCount,
                            isDeepThink = reply.thinkingApplied,
                            sources = sourceChips
                        )
                    },
                    onFailure = { error ->
                        val fallback = buildString {
                            appendLine("Could not reach AI (${error.message ?: "network error"}). Matching saved memories:")
                            appendLine()
                            matched.take(4).forEach { m ->
                                appendLine("• ${m.title}: ${m.summary}")
                            }
                        }.trim()
                        ChatItemUiModel(
                            id = "a_${System.currentTimeMillis()}",
                            isUser = false,
                            text = fallback,
                            citedMemoriesCount = citedCount,
                            isDeepThink = false,
                            isError = true,
                            sources = sourceChips
                        )
                    }
                )
            }

            _uiState.update { state ->
                state.copy(
                    messages = state.messages.filterNot { it.id == PENDING_MSG_ID } + answerMsg,
                    isSending = false
                )
            }
            activeSendJob = null
        }
    }

    companion object {
        private const val PENDING_MSG_ID = "__pending_answer__"
        private const val MAX_VISIBLE_SUGGESTIONS = 3
        private const val MAX_SOURCE_CHIPS = 4
        private val TOKEN_SPLIT_REGEX = Regex("\\s+")
        private val DEFAULT_QUERIES = listOf(
            "What upcoming bookings, events, or reminders do I have?",
            "What items are on my shopping or to-do lists?",
            "Summarize my recent saved memories and voice notes"
        )
    }
}
