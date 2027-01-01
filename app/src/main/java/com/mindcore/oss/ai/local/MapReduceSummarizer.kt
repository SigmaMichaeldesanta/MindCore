package com.mindcore.oss.ai.local

import android.content.Context
import android.os.PowerManager
import android.util.Log
import com.mindcore.oss.ai.SharedSummaryPrompt
import com.mindcore.oss.alarm.ReminderAlarmScheduler
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.model.TodoJsonHelper
import com.mindcore.oss.ocr.TicketReminderExtractor
import com.mindcore.oss.settings.CustomCategoryPrefs
import com.mindcore.oss.settings.ModelAttributionPrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicReference

sealed class SummarizationState {
    data object Idle : SummarizationState()
    data object ExtractingOcr : SummarizationState()
    data class SummarizingChunk(val current: Int, val total: Int) : SummarizationState()
    data object MergingChunks : SummarizationState()
    data class Completed(
        val title: String,
        val summaryBullets: String,
        val tags: List<String>,
        val todoItems: List<String> = emptyList()
    ) : SummarizationState()
    data object Cancelled : SummarizationState()
    data class Error(val message: String) : SummarizationState()
}

/**
 * Shared 1024-token Map-Reduce summarizer for BOTH Small Boys and Big Boys tiers.
 *
 * Pipeline:
 * 1. Extract OCR text via [ocrTextProvider].
 * 2. Chunk text on sentence/paragraph boundaries (~550 tokens / 1,900 chars, ~40-token overlap).
 * 3. Map pass: summarize each chunk sequentially in a brand-new Conversation (KV cache reset),
 *    persisting intermediate chunk bullets in `cacheDir/ocr_chunks/<memoryId>.json`, yielding
 *    ~100 ms when device thermal status >= MODERATE.
 * 4. Reduce pass: recursively reduce if bullets exceed ~550 tokens, then run one final fresh
 *    Conversation to emit structured Title + bullet Summary + 3–5 Tags.
 */
class MapReduceSummarizer private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = LocalModelPrefs.getInstance(appContext)
    private val engine = OptimizedLiteRtEngine.getInstance(appContext)
    private val repository = MindCoreRepository.getInstance(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<SummarizationState>(SummarizationState.Idle)
    val state: StateFlow<SummarizationState> = _state.asStateFlow()

    private val activeJob = AtomicReference<Job?>(null)
    private val activeMemoryId = AtomicReference<Long?>(null)
    private val summarizationMutex = Mutex()

    fun summarizeMemory(
        memoryId: Long,
        ocrTextProvider: suspend () -> String,
        modelOverride: LocalModelSpec? = null,
        persistToRepository: Boolean = true
    ): Job {
        cancel()
        activeMemoryId.set(memoryId)
        val job = scope.launch {
            summarizeMemorySuspend(
                memoryId = memoryId,
                ocrTextProvider = ocrTextProvider,
                modelOverride = modelOverride,
                persistToRepository = persistToRepository
            )
        }
        activeJob.set(job)
        return job
    }

    suspend fun summarizeMemorySuspend(
        memoryId: Long,
        ocrTextProvider: suspend () -> String,
        modelOverride: LocalModelSpec? = null,
        persistToRepository: Boolean = true,
        isBackgroundTask: Boolean = false
    ): Result<SummarizationState.Completed> = summarizationMutex.withLock {
        val model = modelOverride ?: prefs.getSelectedLlmModel()
        if (!LocalModelSupport.isModelDownloaded(appContext, model)) {
            val msg = "${model.displayName} is not downloaded. Download it in Settings → AI Models (Local)."
            _state.value = SummarizationState.Error(msg)
            return@withLock Result.failure(IllegalStateException(msg))
        }

        val cacheFile = chunkCacheFile(memoryId)
        try {
            activeMemoryId.set(memoryId)
            _state.value = SummarizationState.ExtractingOcr
            val rawText = ocrTextProvider().trim()
            currentCoroutineContext().ensureActive()

            if (rawText.isBlank()) {
                val msg = "No readable text found to summarize."
                _state.value = SummarizationState.Error(msg)
                return@withLock Result.failure(IllegalStateException(msg))
            }

            val existingTags = runCatching {
                repository.getTopCanonicalTags(limit = LOCAL_EXISTING_TAGS_LIMIT)
            }.getOrDefault(emptyList())
            val chunks = splitIntoChunks(rawText, MAX_CHUNK_CHARS, CHUNK_OVERLAP_CHARS)
            val startMs = System.currentTimeMillis()
            val completed = if (chunks.size == 1) {
                _state.value = SummarizationState.SummarizingChunk(1, 1)
                val singleOutput = engine.generateText(
                    spec = model,
                    systemPrompt = SharedSummaryPrompt.localFinalReduceSystemPrompt(existingTags),
                    userPrompt = "Summarize this captured note/screenshot text into JSON:\n\n${chunks.first()}",
                    maxOutputTokens = MAX_OUTPUT_TOKENS,
                    isBackgroundTask = isBackgroundTask
                ).getOrThrow()
                Log.d(
                    TAG,
                    "Model ${model.id} single-pass finished in ${System.currentTimeMillis() - startMs}ms, len=${singleOutput.length}, preview=${singleOutput.take(180)}"
                )
                parseFinalSummary(singleOutput, rawText)
            } else {
                val chunkSummaries = mutableListOf<String>()
                for ((index, chunk) in chunks.withIndex()) {
                    currentCoroutineContext().ensureActive()
                    _state.value = SummarizationState.SummarizingChunk(index + 1, chunks.size)

                    val bulletSummary = engine.generateText(
                        spec = model,
                        systemPrompt = SharedSummaryPrompt.localMapChunkSystemPrompt(),
                        userPrompt = "Part ${index + 1} of ${chunks.size}:\n\n$chunk",
                        maxOutputTokens = MAX_OUTPUT_TOKENS,
                        isBackgroundTask = isBackgroundTask
                    ).getOrThrow()

                    Log.d(TAG, "Model ${model.id} chunk ${index + 1}/${chunks.size} len=${bulletSummary.length}")
                    chunkSummaries.add(bulletSummary.trim())
                    persistChunkCache(cacheFile, chunkSummaries)

                    if (index < chunks.lastIndex) {
                        thermalYieldIfNeeded()
                    }
                }

                currentCoroutineContext().ensureActive()
                _state.value = SummarizationState.MergingChunks

                val mergedBullets = reduceToSingleWindow(model, chunkSummaries, isBackgroundTask)
                currentCoroutineContext().ensureActive()

                val finalOutput = engine.generateText(
                    spec = model,
                    systemPrompt = SharedSummaryPrompt.localFinalReduceSystemPrompt(existingTags),
                    userPrompt = "Merge and deduplicate these notes into final JSON:\n\n$mergedBullets",
                    maxOutputTokens = MAX_OUTPUT_TOKENS,
                    isBackgroundTask = isBackgroundTask
                ).getOrThrow()

                Log.d(
                    TAG,
                    "Model ${model.id} reduce finished in ${System.currentTimeMillis() - startMs}ms, len=${finalOutput.length}, preview=${finalOutput.take(180)}"
                )
                parseFinalSummary(finalOutput, rawText)
            }

            if (persistToRepository && memoryId > 0L) {
                val existing = repository.getScreenshotById(memoryId)
                val ticketInfo = TicketReminderExtractor.extract(rawText)
                val mergedTitle = if (
                    ticketInfo.isTicketOrEvent &&
                    !ticketInfo.suggestedTitle.isNullOrBlank() &&
                    (completed.title.isBlank() || completed.title == "Memory Summary")
                ) {
                    ticketInfo.suggestedTitle
                } else {
                    completed.title
                }
                val mergedCategory = if (
                    existing == null ||
                    existing.category.isBlank() ||
                    existing.category == "other"
                ) {
                    ticketInfo.category?.wireValue
                        ?: matchCustomCategory(
                            appContext = appContext,
                            title = mergedTitle,
                            summary = completed.summaryBullets,
                            tags = completed.tags,
                            rawText = rawText
                        )
                        ?: existing?.category?.ifBlank { "other" }
                        ?: "other"
                } else {
                    existing.category
                }
                val mergedDatetime = if (existing?.isReminderDismissed == true) {
                    null
                } else {
                    existing?.detectedDatetime?.takeIf { it.isNotBlank() }
                        ?: ticketInfo.detectedDatetime
                }
                val mergedSnippet = if (existing?.isReminderDismissed == true) {
                    ""
                } else {
                    existing?.reminderSnippet.orEmpty().ifBlank {
                        ticketInfo.reminderSnippet.orEmpty()
                    }
                }
                val mergedTags = (completed.tags + ticketInfo.tags).distinct().take(SharedSummaryPrompt.MAX_TAGS)
                val todoJson = if (completed.todoItems.isNotEmpty()) {
                    TodoJsonHelper.fromStrings(memoryId, completed.todoItems)
                } else {
                    existing?.todoItemsJson.orEmpty()
                }
                repository.updateAiEnrichment(
                    id = memoryId,
                    title = mergedTitle,
                    summary = completed.summaryBullets,
                    category = mergedCategory,
                    tags = mergedTags.joinToString(", "),
                    detectedDatetime = mergedDatetime,
                    reminderSnippet = mergedSnippet,
                    todoItemsJson = todoJson,
                    processingTier = TIER_LOCAL_AI,
                    processingStatus = MindCoreRepository.STATUS_COMPLETED,
                    errorMessage = null
                )
                ModelAttributionPrefs.saveModelName(appContext, memoryId, model.displayName)
                if (!mergedDatetime.isNullOrBlank()) {
                    ReminderAlarmScheduler.scheduleIfUpcoming(
                        context = appContext,
                        screenshotId = memoryId,
                        title = mergedTitle,
                        snippet = mergedSnippet.ifBlank { completed.summaryBullets.take(90) },
                        isoDatetime = mergedDatetime
                    )
                }
            }

            cacheFile.delete()
            _state.value = completed
            Result.success(completed)
        } catch (e: OptimizedLiteRtEngine.BackgroundPreemptedException) {
            Log.i(TAG, "Background summarization preempted for memory #$memoryId: ${e.reason}")
            _state.value = SummarizationState.Cancelled
            Result.failure(e)
        } catch (_: CancellationException) {
            cacheFile.delete()
            _state.value = SummarizationState.Cancelled
            Result.failure(CancellationException("Summarization cancelled"))
        } catch (t: Throwable) {
            Log.e(TAG, "Summarization failed for memory #$memoryId (model=${model.id})", t)
            cacheFile.delete()
            val msg = t.message ?: "Local summarization failed."
            _state.value = SummarizationState.Error(msg)
            Result.failure(t)
        } finally {
            if (activeMemoryId.get() == memoryId) {
                activeMemoryId.set(null)
                activeJob.set(null)
            }
        }
    }

    fun cancel() {
        val memoryId = activeMemoryId.getAndSet(null)
        engine.cancelActiveGeneration()
        activeJob.getAndSet(null)?.cancel()
        if (memoryId != null) {
            chunkCacheFile(memoryId).delete()
        }
        _state.value = SummarizationState.Cancelled
    }

    fun resetIdle() {
        if (activeJob.get() == null) {
            _state.value = SummarizationState.Idle
        }
    }

    private suspend fun reduceToSingleWindow(
        model: LocalModelSpec,
        initialSummaries: List<String>,
        isBackgroundTask: Boolean = false
    ): String {
        var current = initialSummaries.joinToString("\n")
        var depth = 0
        while (current.length > MAX_CHUNK_CHARS && depth < 4) {
            depth++
            val batches = splitIntoChunks(current, MAX_CHUNK_CHARS, 0)
            val reduced = mutableListOf<String>()
            for (batch in batches) {
                currentCoroutineContext().ensureActive()
                val summary = engine.generateText(
                    spec = model,
                    systemPrompt = MAP_CHUNK_SYSTEM_PROMPT,
                    userPrompt = "Condense these bullet notes further without losing key facts:\n\n$batch",
                    maxOutputTokens = MAX_OUTPUT_TOKENS,
                    isBackgroundTask = isBackgroundTask
                ).getOrThrow()
                reduced.add(summary.trim())
                thermalYieldIfNeeded()
            }
            current = reduced.joinToString("\n")
        }
        return current
    }

    private suspend fun thermalYieldIfNeeded() {
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        if (pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE) {
            delay(THERMAL_YIELD_MS)
        }
    }

    private fun chunkCacheFile(memoryId: Long): File {
        val dir = File(appContext.cacheDir, CHUNK_CACHE_DIR).apply {
            if (!exists()) mkdirs()
        }
        return File(dir, "$memoryId.json")
    }

    private fun persistChunkCache(file: File, summaries: List<String>) {
        runCatching {
            val array = JSONArray()
            summaries.forEach { array.put(it) }
            val json = JSONObject().put("chunks", array)
            file.writeText(json.toString())
        }
    }

    internal fun splitIntoChunks(
        text: String,
        maxChars: Int = MAX_CHUNK_CHARS,
        overlapChars: Int = CHUNK_OVERLAP_CHARS
    ): List<String> {
        val clean = text.trim()
        if (clean.length <= maxChars) return listOf(clean)

        val chunks = mutableListOf<String>()
        var start = 0
        while (start < clean.length) {
            val hardEnd = (start + maxChars).coerceAtMost(clean.length)
            if (hardEnd == clean.length) {
                chunks.add(clean.substring(start, hardEnd).trim())
                break
            }

            // Prefer paragraph, sentence, or whitespace boundary inside the trailing window.
            val searchStart = (hardEnd - 300).coerceAtLeast(start + 1)
            val slice = clean.substring(searchStart, hardEnd)
            val splitOffset = slice.lastIndexOf("\n\n").takeIf { it >= 0 }
                ?: slice.lastIndexOf('\n').takeIf { it >= 0 }
                ?: slice.lastIndexOf(". ").takeIf { it >= 0 }?.plus(1)
                ?: slice.lastIndexOf(' ').takeIf { it >= 0 }
                ?: slice.length
            val end = (searchStart + splitOffset).coerceIn(start + 1, hardEnd)

            chunks.add(clean.substring(start, end).trim())
            start = (end - overlapChars).coerceAtLeast(start + 1)
            if (start >= end) start = end
        }
        return chunks.filter { it.isNotBlank() }
    }

    private fun parseFinalSummary(rawOutput: String, fallbackText: String): SummarizationState.Completed {
        val trimmed = rawOutput.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val candidates = extractJsonObjectCandidates(trimmed)
        if (candidates.isNotEmpty()) {
            // Prefer the last valid non-placeholder JSON object (handles models like Qwen3-0.6B
            // that echo the schema placeholder object before outputting the real summary JSON).
            for (jsonCandidate in candidates.asReversed()) {
                val parsed = runCatching {
                    val obj = JSONObject(jsonCandidate)
                    val title = obj.optString("title").trim().take(SharedSummaryPrompt.MAX_TITLE_CHARS)
                    val summaryRaw = obj.opt("summary")
                    val bulletsArr = obj.optJSONArray("bullets")

                    val rawSummaryText = when (summaryRaw) {
                        is JSONArray -> buildBulletLines(summaryRaw)
                        else -> summaryRaw?.toString()?.trim().orEmpty().take(SharedSummaryPrompt.MAX_SUMMARY_CHARS)
                    }
                    val bulletText = if (bulletsArr != null) buildBulletLines(bulletsArr) else ""

                    if (
                        isSchemaPlaceholder(title) ||
                        isSchemaPlaceholder(rawSummaryText) ||
                        containsPlaceholderBullet(bulletsArr)
                    ) {
                        return@runCatching null
                    }

                    val combinedSummary = buildString {
                        if (rawSummaryText.isNotBlank()) append(rawSummaryText)
                        if (bulletText.isNotBlank()) {
                            if (isNotEmpty()) append("\n\n")
                            append(bulletText)
                        }
                    }.trim()

                    val tagsArray = obj.optJSONArray("tags")
                    val tags = mutableListOf<String>()
                    if (tagsArray != null) {
                        for (i in 0 until tagsArray.length()) {
                            val tag = tagsArray.optString(i).trim().lowercase()
                            if (
                                tag.isNotEmpty() &&
                                !isSchemaPlaceholder(tag) &&
                                tag !in tags &&
                                tags.size < SharedSummaryPrompt.MAX_TAGS
                            ) {
                                tags.add(tag)
                            }
                        }
                    }
                    val todoItems = mutableListOf<String>()
                    val todoArray = obj.optJSONArray("todo_items") ?: obj.optJSONArray("tasks")
                    if (todoArray != null) {
                        for (i in 0 until todoArray.length()) {
                            val item = todoArray.optString(i).trim()
                            if (
                                item.isNotEmpty() &&
                                !isSchemaPlaceholder(item) &&
                                !PURE_DATETIME_OR_FILLER_REGEX.containsMatchIn(item) &&
                                todoItems.none { it.equals(item, ignoreCase = true) }
                            ) {
                                todoItems.add(item)
                            }
                        }
                    }
                    val resolvedTodoItems = todoItems.ifEmpty {
                        inferActionableTodosFromBullets(bulletText, fallbackText)
                    }
                    arrayOf(title, combinedSummary, tags, resolvedTodoItems)
                }.getOrNull()

                if (parsed != null) {
                    val parsedTitle = parsed[0] as String
                    val parsedSummary = parsed[1] as String
                    @Suppress("UNCHECKED_CAST")
                    val parsedTags = parsed[2] as List<String>
                    @Suppress("UNCHECKED_CAST")
                    val parsedTodos = parsed[3] as List<String>
                    if (parsedTitle.isNotBlank() || parsedSummary.isNotBlank()) {
                        return SummarizationState.Completed(
                            title = parsedTitle.ifBlank { cleanFallbackTitle(fallbackText) },
                            summaryBullets = deduplicateBulletText(parsedSummary).ifBlank {
                                buildExtractiveFallback(fallbackText).summaryBullets
                            },
                            tags = parsedTags.ifEmpty { listOf("local-ai", "summary") },
                            todoItems = parsedTodos
                        )
                    }
                }
            }
            Log.w(TAG, "Skipped ${candidates.size} JSON candidate(s) containing schema placeholders")
        }

        // Regex field extractor fallback for slightly malformed JSON from small local models
        // (e.g. missing comma between "summary" and "tags", trailing comma, truncated brace).
        extractFieldsWithRegex(trimmed, fallbackText)?.let { extracted ->
            Log.d(TAG, "Recovered malformed JSON via regex fallback: title=${extracted.title}, tags=${extracted.tags}")
            return extracted
        }

        // Guardrail: if the model only echoed angle-bracket schema placeholders or verbatim OCR,
        // fall back cleanly to an extractive bullet summary.
        if (containsSchemaPlaceholder(trimmed)) {
            Log.w(TAG, "Model echoed schema placeholders only — applying extractive bullet fallback")
            return buildExtractiveFallback(fallbackText)
        }
        if (isVerbatimEcho(trimmed, fallbackText)) {
            Log.w(TAG, "Detected verbatim OCR echo from local model — applying extractive bullet fallback")
            return buildExtractiveFallback(fallbackText)
        }

        val lines = trimmed.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() && it != "{" && it != "}" && it != "[" && it != "]" }
        val title = lines.firstOrNull()
            ?.removePrefix("#")
            ?.removePrefix("Title:")
            ?.trim()
            ?.trim('"', ',')
            ?.take(SharedSummaryPrompt.MAX_TITLE_CHARS)
            ?.ifBlank { null }
            ?: cleanFallbackTitle(fallbackText)
        val summaryBody = if (lines.size > 1) lines.drop(1).joinToString("\n") else trimmed
        return SummarizationState.Completed(
            title = title,
            summaryBullets = summaryBody.take(SharedSummaryPrompt.MAX_SUMMARY_CHARS),
            tags = listOf("local-ai", "summary")
        )
    }

    private fun extractFieldsWithRegex(raw: String, fallbackText: String): SummarizationState.Completed? {
        if (!raw.contains("\"title\"") && !raw.contains("\"summary\"") && !raw.contains("\"bullets\"") && !raw.contains("\"tags\"")) {
            return null
        }

        val title = Regex("\"title\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
            .findAll(raw)
            .map { it.groupValues[1].replace("\\\"", "\"").trim() }
            .lastOrNull { it.isNotEmpty() && !isSchemaPlaceholder(it) }
            ?.take(SharedSummaryPrompt.MAX_TITLE_CHARS)
            .orEmpty()

        val summary = Regex("\"summary\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
            .findAll(raw)
            .map { it.groupValues[1].replace("\\n", "\n").replace("\\\"", "\"").trim() }
            .lastOrNull { it.isNotEmpty() && !isSchemaPlaceholder(it) }
            ?.take(SharedSummaryPrompt.MAX_SUMMARY_CHARS)
            .orEmpty()

        val bulletsRaw = Regex("\"bullets\"\\s*:\\s*\\[(.*?)]", RegexOption.DOT_MATCHES_ALL)
            .findAll(raw)
            .map { it.groupValues[1] }
            .lastOrNull { !containsSchemaPlaceholder(it) }
        val seenBullets = mutableSetOf<String>()
        val bullets = bulletsRaw?.let { section ->
            Regex("\"((?:\\\\.|[^\"\\\\])+)\"")
                .findAll(section)
                .map { it.groupValues[1].replace("\\\"", "\"").trim() }
                .filter { line ->
                    line.isNotEmpty() &&
                        !isSchemaPlaceholder(line) &&
                        seenBullets.add(normalizeBulletKey(line))
                }
                .take(SharedSummaryPrompt.MAX_BULLETS)
                .joinToString("\n") { line ->
                    if (line.startsWith("•") || line.startsWith("-")) line else "• $line"
                }
        }.orEmpty()

        val tagsRaw = Regex("\"tags\"\\s*:\\s*\\[(.*?)]", RegexOption.DOT_MATCHES_ALL)
            .findAll(raw)
            .map { it.groupValues[1] }
            .lastOrNull { !containsSchemaPlaceholder(it) }
        val tags = tagsRaw?.let { section ->
            Regex("\"((?:\\\\.|[^\"\\\\])+)\"")
                .findAll(section)
                .map { it.groupValues[1].replace("\\\"", "\"").trim().lowercase() }
                .filter { it.isNotEmpty() && !isSchemaPlaceholder(it) }
                .distinct()
                .take(SharedSummaryPrompt.MAX_TAGS)
                .toList()
        }.orEmpty()

        val todosRaw = Regex("\"(?:todo_items|tasks)\"\\s*:\\s*\\[(.*?)]", RegexOption.DOT_MATCHES_ALL)
            .findAll(raw)
            .map { it.groupValues[1] }
            .lastOrNull()
        val todos = todosRaw?.let { section ->
            Regex("\"((?:\\\\.|[^\"\\\\])+)\"")
                .findAll(section)
                .map { it.groupValues[1].replace("\\\"", "\"").trim() }
                .filter {
                    it.isNotEmpty() &&
                        !isSchemaPlaceholder(it) &&
                        !PURE_DATETIME_OR_FILLER_REGEX.containsMatchIn(it)
                }
                .distinctBy { it.lowercase() }
                .toList()
        }.orEmpty()

        val combinedSummary = buildString {
            if (summary.isNotBlank()) append(summary)
            if (bullets.isNotBlank()) {
                if (isNotEmpty()) append("\n\n")
                append(bullets)
            }
        }.trim()

        if (title.isBlank() && combinedSummary.isBlank() && tags.isEmpty()) return null

        val resolvedTitle = title.ifBlank { cleanFallbackTitle(fallbackText) }
        val resolvedSummary = combinedSummary.ifBlank {
            buildExtractiveFallback(fallbackText).summaryBullets
        }
        val resolvedTags = tags.ifEmpty { listOf("local-ai", "summary") }
        val resolvedTodos = todos.ifEmpty {
            inferActionableTodosFromBullets(bullets, fallbackText)
        }
        return SummarizationState.Completed(
            title = resolvedTitle,
            summaryBullets = resolvedSummary,
            tags = resolvedTags,
            todoItems = resolvedTodos
        )
    }

    private fun buildBulletLines(array: JSONArray): String = buildString {
        val seen = mutableSetOf<String>()
        var added = 0
        for (i in 0 until array.length()) {
            if (added >= SharedSummaryPrompt.MAX_BULLETS) break
            val line = array.optString(i).trim()
            if (line.isEmpty() || isSchemaPlaceholder(line)) continue
            if (!seen.add(normalizeBulletKey(line))) continue
            if (isNotEmpty()) append('\n')
            append(if (line.startsWith("•") || line.startsWith("-")) line else "• $line")
            added++
        }
    }

    private fun deduplicateBulletText(text: String): String {
        val seen = mutableSetOf<String>()
        return text.lines()
            .filter { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty()) {
                    true
                } else if (isSchemaPlaceholder(trimmed)) {
                    false
                } else {
                    seen.add(normalizeBulletKey(trimmed))
                }
            }
            .joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    private fun normalizeBulletKey(line: String): String = line
        .trim()
        .removePrefix("•")
        .removePrefix("-")
        .removePrefix("*")
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()

    private fun isSchemaPlaceholder(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return false
        return SCHEMA_PLACEHOLDER_REGEX.containsMatchIn(t)
    }

    private fun containsSchemaPlaceholder(text: String): Boolean =
        SCHEMA_PLACEHOLDER_REGEX.containsMatchIn(text)

    private fun containsPlaceholderBullet(array: JSONArray?): Boolean {
        if (array == null) return false
        for (i in 0 until array.length()) {
            if (isSchemaPlaceholder(array.optString(i))) return true
        }
        return false
    }

    private fun extractJsonObjectCandidates(text: String): List<String> {
        val results = mutableListOf<String>()
        var depth = 0
        var start = -1
        var inString = false
        var escaped = false
        for (i in text.indices) {
            val ch = text[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (inString) continue
            if (ch == '{') {
                if (depth == 0) start = i
                depth++
            } else if (ch == '}' && depth > 0) {
                depth--
                if (depth == 0 && start >= 0) {
                    results.add(text.substring(start, i + 1))
                    start = -1
                }
            }
        }
        return results
    }

    private fun isVerbatimEcho(output: String, source: String): Boolean {
        if (output.isBlank()) return true
        val normOut = output.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
        val normSrc = source.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
        if (normOut.length < 40 || normSrc.length < 40) return false
        val probe = normOut.take(minOf(normOut.length, 140))
        if (normSrc.contains(probe)) return true
        val outTokens = normOut.split(' ').filter { it.length > 3 }.toSet()
        val srcTokens = normSrc.split(' ').filter { it.length > 3 }.toSet()
        if (outTokens.isEmpty()) return true
        val overlapRatio = outTokens.count { it in srcTokens }.toFloat() / outTokens.size.toFloat()
        return overlapRatio > 0.88f && output.length > source.length * 0.55f
    }

    /**
     * Lightweight, zero-prompt-bloat deterministic keyword match against user-created
     * custom categories (e.g. "Homework", "Shopping List") for local models.
     */
    private fun matchCustomCategory(
        appContext: Context,
        title: String,
        summary: String,
        tags: List<String>,
        rawText: String
    ): String? {
        val customCategories = runCatching {
            CustomCategoryPrefs.getCustomCategories(appContext)
        }.getOrDefault(emptyList())
        if (customCategories.isEmpty()) return null

        val haystack = buildString {
            append(title.lowercase())
            append(' ')
            append(summary.lowercase())
            append(' ')
            append(tags.joinToString(" ").lowercase())
            append(' ')
            append(rawText.take(600).lowercase())
        }
        val genericWords = setOf("list", "note", "notes", "item", "items", "my", "the", "and", "for")
        for (catName in customCategories) {
            val cleanName = catName.trim().lowercase()
            if (cleanName.isEmpty()) continue
            val slug = CustomCategoryPrefs.toSlug(catName)
            if (haystack.contains(cleanName)) return slug
            val tokens = cleanName.split(Regex("[^a-z0-9]+"))
                .filter { it.length >= 4 && it !in genericWords }
            if (tokens.isNotEmpty() && tokens.any { token -> Regex("\\b${Regex.escape(token)}\\b").containsMatchIn(haystack) }) {
                return slug
            }
        }
        return null
    }

    private fun cleanFallbackTitle(rawText: String): String {
        val noise = setOf("article talk", "wikipedia", "menu", "search", "share", "sign in", "log in")
        val candidate = rawText.lineSequence()
            .map { it.trim().trimStart('=', '|', '#', '-', '•').trim() }
            .firstOrNull { line ->
                line.length in 3..60 &&
                    line.lowercase() !in noise &&
                    !line.lowercase().startsWith("wikipedia") &&
                    line.any { it.isLetter() }
            }
        return candidate?.take(SharedSummaryPrompt.MAX_TITLE_CHARS) ?: "Memory Summary"
    }

    private fun buildExtractiveFallback(rawText: String): SummarizationState.Completed {
        val cleanedText = rawText
            .replace(Regex("\\[\\d+]|\\(\\d+\\)|\\d+[\\]|)]"), " ")
            .replace(Regex("(?i)\\b(article talk|wikipedia\\d*|sign in|log in)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val title = cleanFallbackTitle(rawText)
        val sentences = cleanedText
            .split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.length >= 25 && it.any { ch -> ch.isLetter() } }
            .distinct()

        val bullets = if (sentences.isNotEmpty()) {
            sentences.take(3).joinToString("\n") { s ->
                val clipped = if (s.length > 110) s.take(107).trimEnd() + "…" else s
                "• $clipped"
            }
        } else {
            cleanedText.take(SharedSummaryPrompt.MAX_SUMMARY_CHARS)
        }

        val keywords = cleanedText.lowercase()
            .split(Regex("[^a-z]+"))
            .filter { it.length >= 5 && it !in STOPWORDS }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(3)
            .map { it.key }
        return SummarizationState.Completed(
            title = title,
            summaryBullets = bullets.take(SharedSummaryPrompt.MAX_SUMMARY_CHARS),
            tags = if (keywords.isNotEmpty()) keywords else listOf("note", "summary")
        )
    }

    private fun inferActionableTodosFromBullets(
        bulletText: String,
        sourceText: String
    ): List<String> {
        if (bulletText.isBlank() || !ACTION_REMINDER_INTENT_REGEX.containsMatchIn(sourceText)) {
            return emptyList()
        }
        val seen = mutableSetOf<String>()
        return bulletText.lineSequence()
            .map { line ->
                line.trim()
                    .removePrefix("•")
                    .removePrefix("-")
                    .removePrefix("*")
                    .trim()
            }
            .filter { item ->
                item.isNotEmpty() &&
                    item.length <= MAX_INFERRED_TODO_CHARS &&
                    !isSchemaPlaceholder(item) &&
                    !DESCRIPTIVE_BULLET_PREFIX_REGEX.containsMatchIn(item) &&
                    !PURE_DATETIME_OR_FILLER_REGEX.containsMatchIn(item) &&
                    seen.add(item.lowercase())
            }
            .take(SharedSummaryPrompt.MAX_BULLETS)
            .toList()
    }

    companion object {
        private const val TAG = "MapReduceSummarizer"
        const val TIER_LOCAL_AI = 1
        private const val CHUNK_CACHE_DIR = "ocr_chunks"
        private const val MAX_CHUNK_CHARS = 1900   // ~550 tokens
        private const val CHUNK_OVERLAP_CHARS = 140 // ~40 tokens
        private const val MAX_OUTPUT_TOKENS = 256
        private const val LOCAL_EXISTING_TAGS_LIMIT = 15
        private const val MAX_INFERRED_TODO_CHARS = 100
        private const val THERMAL_YIELD_MS = 100L
        private val STOPWORDS = setOf(
            "about", "which", "their", "there", "these", "those", "would", "could",
            "should", "between", "through", "where", "other", "after", "before",
            "under", "while", "being", "formed", "named", "based", "launched"
        )

        private val ACTION_REMINDER_INTENT_REGEX = Regex(
            """\b(?:remind\s+me|remember\s+to|don'?t\s+forget|do\s+not\s+forget|make\s+sure\s+to|note\s+to\s+self|set\s+(?:an?|my|the)|schedule\s+(?:an?|my|the)?|buy|purchase|order|pick\s+up|grab\s+(?:some|a|an|the|\d+)|get\s+(?:some|me|a\s+few)|(?:need|have|got|gotta|must|should)\s+to|(?:shopping|grocery|groceries|packing|to[\s-]?do|todo|task|check)\s*list|add\s+to\s+(?:my|the)\s+(?:list|tasks|cart)|tasks?\s*:|remind(?:er)?\s*:)\b""",
            RegexOption.IGNORE_CASE
        )

        private val DESCRIPTIVE_BULLET_PREFIX_REGEX = Regex(
            """^(?:the\s+)?(?:user|speaker|author|he|she|they|this\s+note|this\s+recording|summary)\b""",
            RegexOption.IGNORE_CASE
        )

        private val PURE_DATETIME_OR_FILLER_REGEX = Regex(
            """^(?:(?:or|on|by|at|before|after|until|due|from)\s+)*(?:\d{1,2}(?:st|nd|rd|th)?\s+(?:jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\.?(?:\s*,?\s*20\d{2})?|(?:jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\.?\s+\d{1,2}(?:st|nd|rd|th)?(?:\s*,?\s*20\d{2})?|\d{1,2}(?::\d{2})?\s*[ap]\.?m\.?(?:\s+(?:morning|afternoon|evening|night))?|\d{4}-\d{2}-\d{2})\.?$""",
            RegexOption.IGNORE_CASE
        )

        private val SCHEMA_PLACEHOLDER_REGEX = Regex(
            """<\s*(?:title|1-2\s*sentences|summary|fact|bullet|tag|tags|item|task|key\s*point|short\s*title|concise\s*overview)[^>]*>""",
            RegexOption.IGNORE_CASE
        )

        private val MAP_CHUNK_SYSTEM_PROMPT: String
            get() = SharedSummaryPrompt.localMapChunkSystemPrompt()

        private val FINAL_REDUCE_SYSTEM_PROMPT: String
            get() = SharedSummaryPrompt.localFinalReduceSystemPrompt()

        @Volatile
        private var instance: MapReduceSummarizer? = null

        fun getInstance(context: Context): MapReduceSummarizer {
            return instance ?: synchronized(this) {
                instance ?: MapReduceSummarizer(context).also { instance = it }
            }
        }
    }
}
