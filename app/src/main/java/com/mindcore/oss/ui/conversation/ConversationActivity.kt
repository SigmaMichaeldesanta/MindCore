package com.mindcore.oss.ui.conversation

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.mindcore.oss.R
import com.mindcore.oss.ai.OpenAiCompatibleAnalyzer
import com.mindcore.oss.data.SampleMindCoreData
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.model.MemoryItem
import com.mindcore.oss.settings.AiSettingsStore
import com.mindcore.oss.settings.ThemePreferences
import com.mindcore.oss.ui.compose.navigation.UiThemeMode
import com.mindcore.oss.ui.compose.screens.conversation.ChatItemUiModel
import com.mindcore.oss.ui.compose.screens.conversation.ChatSourceMemory
import com.mindcore.oss.ui.compose.screens.conversation.ConversationScreen
import com.mindcore.oss.ui.compose.screens.conversation.ConversationUiState
import com.mindcore.oss.ui.compose.theme.MindCoreTheme
import com.mindcore.oss.ui.detail.MemoryDetailActivity
import com.mindcore.oss.ui.settings.SettingsActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ConversationActivity : AppCompatActivity() {

    private var uiState by mutableStateOf(
        ConversationUiState(
            suggestions = DEFAULT_QUERIES.take(MAX_VISIBLE_SUGGESTIONS)
        )
    )

    private var queryOffset = 0
    private var dynamicQueries: List<String> = DEFAULT_QUERIES
    private var activeSendJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        loadDynamicSuggestions()
        refreshCloudConfigStatus()

        setContent {
            val lifecycleOwner = LocalLifecycleOwner.current
            var themeMode by androidx.compose.runtime.remember {
                mutableStateOf(UiThemeMode.fromThemeMode(ThemePreferences.getThemeMode(this)))
            }
            var dynamicThemeEnabled by androidx.compose.runtime.remember {
                mutableStateOf(ThemePreferences.isMaterialYouEnabled(this))
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        themeMode = UiThemeMode.fromThemeMode(
                            ThemePreferences.getThemeMode(this@ConversationActivity)
                        )
                        dynamicThemeEnabled = ThemePreferences.isMaterialYouEnabled(
                            this@ConversationActivity
                        )
                        refreshCloudConfigStatus()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            MindCoreTheme(
                themeMode = themeMode,
                dynamicThemeEnabled = dynamicThemeEnabled
            ) {
                ConversationScreen(
                    uiState = uiState,
                    onBackClick = { finish() },
                    onSendMessage = { query -> sendMessage(query) },
                    onRefreshSuggestions = { rotateSuggestions() },
                    onToggleThinking = {
                        uiState = uiState.copy(isThinkingEnabled = !uiState.isThinkingEnabled)
                    },
                    onClearChat = { clearChat() },
                    onOpenMemory = { memoryId -> openMemoryDetail(memoryId) },
                    onOpenSettings = { openSettings() }
                )
            }
        }
    }

    private fun refreshCloudConfigStatus() {
        val appCtx = applicationContext
        lifecycleScope.launch {
            val configured = withContext(Dispatchers.IO) {
                runCatching { AiSettingsStore(appCtx).isConfigured() }.getOrDefault(false)
            }
            if (uiState.isCloudConfigured != configured) {
                uiState = uiState.copy(isCloudConfigured = configured)
            }
        }
    }

    private fun loadDynamicSuggestions() {
        val appCtx = applicationContext
        lifecycleScope.launch {
            val suggestions = withContext(Dispatchers.IO) {
                val all = SampleMindCoreData.allMemories(appCtx)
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

    private fun rotateSuggestions() {
        if (dynamicQueries.isNotEmpty()) {
            queryOffset = (queryOffset + 1) % dynamicQueries.size
        }
        applyRotatedSuggestions()
    }

    private fun applyRotatedSuggestions() {
        val list = dynamicQueries
        val count = minOf(MAX_VISIBLE_SUGGESTIONS, list.size)
        val rotated = (0 until count).map { idx -> list[(queryOffset + idx) % list.size] }
        uiState = uiState.copy(suggestions = rotated)
    }

    private fun clearChat() {
        activeSendJob?.cancel()
        activeSendJob = null
        uiState = uiState.copy(
            messages = emptyList(),
            isSending = false
        )
    }

    private fun openMemoryDetail(memoryId: String) {
        if (memoryId.isBlank()) return
        startActivity(
            Intent(this, MemoryDetailActivity::class.java).apply {
                putExtra(MemoryDetailActivity.EXTRA_MEMORY_ID, memoryId)
            }
        )
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    private fun sendMessage(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isEmpty() || uiState.isSending) return

        val thinkingActive = uiState.isThinkingEnabled
        val currentMessages = uiState.messages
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
            text = getString(R.string.chat_searching_status),
            citedMemoriesCount = 0,
            isDeepThink = thinkingActive,
            isPending = true
        )

        uiState = uiState.copy(
            messages = currentMessages + userMsg + pendingMsg,
            isSending = true
        )

        val appCtx = applicationContext
        activeSendJob = lifecycleScope.launch {
            val answerMsg = withContext(Dispatchers.IO) {
                val repo = MindCoreRepository.getInstance(appCtx)
                val ftsHits = runCatching { repo.searchScreenshots(query).map { it.toMemoryItem() } }
                    .getOrDefault(emptyList())
                val allMemories = SampleMindCoreData.allMemories(appCtx)

                val matched = buildList<MemoryItem> {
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

                val config = AiSettingsStore(appCtx).getConfig()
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
                            "${appCtx.getString(R.string.thinking_trace_label)}:\n${reply.reasoningText}\n\n${reply.answerText}"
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

            val updatedMessages = uiState.messages.filterNot { it.id == PENDING_MSG_ID } + answerMsg
            uiState = uiState.copy(
                messages = updatedMessages,
                isSending = false
            )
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
