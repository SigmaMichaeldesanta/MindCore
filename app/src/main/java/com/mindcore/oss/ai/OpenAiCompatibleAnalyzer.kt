package com.mindcore.oss.ai

import com.mindcore.oss.data.db.ScreenshotMetadataSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * OpenAI-compatible `/v1/chat/completions` implementation of [ScreenshotAiAnalyzer].
 * Never logs API keys or authorization headers.
 */
class OpenAiCompatibleAnalyzer(
    private val chatCompletionsUrl: String,
    private val apiKey: String,
    private val modelId: String,
    private val client: OkHttpClient = defaultClient(),
    private val customCategories: List<String> = emptyList()
) : ScreenshotAiAnalyzer {

    override suspend fun analyzeScreenshot(
        compressedImageBase64: String,
        mimeType: String,
        ocrText: String,
        existingCollections: List<String>,
        sourcePackage: String?
    ): Result<ScreenshotAnalysisResult> = withContext(Dispatchers.IO) {
        runCatching {
            val currentDate = SimpleDateFormat("yyyy-MM-dd (EEEE)", Locale.US).format(Date())
            val currentYear = Calendar.getInstance().get(Calendar.YEAR)
            val userText = buildString {
                appendLine("current_date: $currentDate")
                appendLine("current_year: $currentYear")
                appendLine("existing_collections: ${JSONArray(existingCollections)}")
                if (!sourcePackage.isNullOrBlank()) {
                    appendLine("source_package: $sourcePackage")
                }
                appendLine("ocr_text:")
                append(ocrText.ifBlank { "(none)" })
            }

            val contentParts = JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "text")
                    put("text", userText)
                })
                put(JSONObject().apply {
                    put("type", "image_url")
                    put("image_url", JSONObject().apply {
                        put("url", "data:$mimeType;base64,$compressedImageBase64")
                    })
                })
            }

            val messages = JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", SharedSummaryPrompt.cloudAnalyzeSystemPrompt(customCategories))
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", contentParts)
                })
            }

            val payload = JSONObject().apply {
                put("model", modelId)
                put("messages", messages)
                put("response_format", JSONObject().put("type", "json_object"))
            }

            val rawContent = executeChatCompletion(payload)
            parseAnalysisResult(rawContent, existingCollections)
        }
    }

    override suspend fun classifyForNewCollection(
        collectionName: String,
        collectionDescription: String,
        candidates: List<ScreenshotMetadataSummary>
    ): Result<List<Long>> = withContext(Dispatchers.IO) {
        runCatching {
            if (candidates.isEmpty()) return@runCatching emptyList()

            val candidateJson = JSONArray().apply {
                candidates.forEach { item ->
                    put(JSONObject().apply {
                        put("id", item.id)
                        put("title", item.title)
                        put("summary", item.summary)
                        put("category", item.category)
                        put("tags", item.tags)
                    })
                }
            }

            val userPrompt = JSONObject().apply {
                put("collection_name", collectionName)
                put("collection_description", collectionDescription)
                put("screenshots", candidateJson)
            }.toString()

            val messages = JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", COLLECTION_SYSTEM_PROMPT)
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", userPrompt)
                })
            }

            val payload = JSONObject().apply {
                put("model", modelId)
                put("messages", messages)
                put("response_format", JSONObject().put("type", "json_object"))
            }

            val rawContent = executeChatCompletion(payload)
            parseMatchedIds(rawContent, candidates.map { it.id }.toSet())
        }
    }

    data class ChatCompletionOutput(
        val content: String,
        val reasoning: String?
    )

    data class ChatAiReply(
        val answerText: String,
        val reasoningText: String?,
        val thinkingApplied: Boolean
    )

    suspend fun analyzeTranscript(
        transcript: String,
        existingCollections: List<String>
    ): Result<ScreenshotAnalysisResult> = withContext(Dispatchers.IO) {
        runCatching {
            val rawJson = summarizeTranscriptWithChat(transcript, existingCollections)
            val parsed = parseAnalysisResult(rawJson, existingCollections, fallbackTitle = "Voice Memo")
            if (parsed.transcript.isNullOrBlank()) {
                parsed.copy(transcript = transcript)
            } else {
                parsed
            }
        }
    }

    suspend fun analyzeAudio(
        audioFile: File,
        audioBase64Wav: String,
        baseUrl: String,
        existingCollections: List<String>
    ): Result<ScreenshotAnalysisResult> = withContext(Dispatchers.IO) {
        runCatching {
            val currentDate = SimpleDateFormat("yyyy-MM-dd (EEEE)", Locale.US).format(Date())
            val currentYear = Calendar.getInstance().get(Calendar.YEAR)
            val promptText = buildString {
                appendLine("current_date: $currentDate")
                appendLine("current_year: $currentYear")
                appendLine("existing_collections: ${JSONArray(existingCollections)}")
                append("Transcribe this audio voice memo accurately word-for-word, summarize it, and extract any category, tags, scheduled date/time, reminder snippet, to-do/shopping list items, and matching collections.")
            }

            // Attempt 1: OpenAI-compatible input_audio in /v1/chat/completions (Gemini OpenAI & GPT-4o audio)
            val contentParts = JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "text")
                    put("text", promptText)
                })
                put(JSONObject().apply {
                    put("type", "input_audio")
                    put("input_audio", JSONObject().apply {
                        put("data", audioBase64Wav)
                        put("format", "wav")
                    })
                })
            }

            val messages = JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", AUDIO_ANALYZE_SYSTEM_PROMPT)
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", contentParts)
                })
            }

            val payload = JSONObject().apply {
                put("model", modelId)
                put("messages", messages)
                put("response_format", JSONObject().put("type", "json_object"))
            }

            var fallbackTranscript: String? = null
            val rawJson = try {
                executeChatCompletion(payload)
            } catch (primaryError: Throwable) {
                if (primaryError is AiHttpException && primaryError.statusCode == 401) {
                    throw primaryError
                }
                if (chatCompletionsUrl.contains("generativelanguage.googleapis.com", ignoreCase = true)) {
                    executeGeminiNativeAudioAnalysis(audioBase64Wav, promptText)
                } else {
                    val transcriptText = executeWhisperTranscription(audioFile, baseUrl)
                    fallbackTranscript = transcriptText
                    summarizeTranscriptWithChat(transcriptText, existingCollections)
                }
            }

            val parsed = parseAnalysisResult(rawJson, existingCollections, fallbackTitle = "Voice Memo")
            if (parsed.transcript.isNullOrBlank() && !fallbackTranscript.isNullOrBlank()) {
                parsed.copy(transcript = fallbackTranscript)
            } else {
                parsed
            }
        }
    }

    suspend fun chatAboutMemories(
        conversationHistory: List<Pair<Boolean, String>>,
        userQuery: String,
        memoriesContext: String,
        thinkingEnabled: Boolean
    ): Result<ChatAiReply> = withContext(Dispatchers.IO) {
        runCatching {
            val currentDate = SimpleDateFormat("yyyy-MM-dd (EEEE)", Locale.US).format(Date())
            val messages = JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", buildString {
                        appendLine("You are MindCore AI, a private personal memory assistant.")
                        appendLine("Today's date is $currentDate.")
                        appendLine("Answer the user's question accurately using the saved memories, screenshots, reminders, to-do lists, and voice memo transcripts provided below.")
                        appendLine("Reference relevant memory titles inline when answering. If the memories do not contain the answer, clearly say so instead of guessing.")
                        appendLine()
                        appendLine("=== SAVED MEMORIES CONTEXT ===")
                        append(memoriesContext.ifBlank { "(The user currently has no saved memories.)" })
                    })
                })
                conversationHistory.takeLast(8).forEach { (isUser, text) ->
                    if (text.isNotBlank()) {
                        put(JSONObject().apply {
                            put("role", if (isUser) "user" else "assistant")
                            put("content", text)
                        })
                    }
                }
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", userQuery)
                })
            }

            if (thinkingEnabled) {
                val thinkingPayload = JSONObject().apply {
                    put("model", modelId)
                    put("messages", messages)
                    put("reasoning_effort", "medium")
                }
                try {
                    val out = executeChatCompletionDetailed(thinkingPayload)
                    return@runCatching ChatAiReply(
                        answerText = out.content,
                        reasoningText = out.reasoning,
                        thinkingApplied = true
                    )
                } catch (e: AiHttpException) {
                    if (e.statusCode != 400 && e.statusCode != 422) throw e
                }
            }

            val standardPayload = JSONObject().apply {
                put("model", modelId)
                put("messages", messages)
            }
            val out = executeChatCompletionDetailed(standardPayload)
            ChatAiReply(
                answerText = out.content,
                reasoningText = out.reasoning,
                thinkingApplied = false
            )
        }
    }

    private fun executeGeminiNativeAudioAnalysis(audioBase64Wav: String, promptText: String): String {
        val cleanModel = modelId.substringAfterLast('/').ifBlank { "gemini-2.0-flash" }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent?key=$apiKey"
        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", AUDIO_ANALYZE_SYSTEM_PROMPT)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().apply {
                    put(JSONObject().put("text", promptText))
                    put(JSONObject().put("inlineData", JSONObject().apply {
                        put("mimeType", "audio/wav")
                        put("data", audioBase64Wav)
                    }))
                })
            }))
            put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
        }
        val request = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(request).execute().use { response ->
            val bodyString = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = extractApiError(bodyString) ?: response.message.ifBlank { "Audio analysis failed" }
                throw AiHttpException(response.code, "HTTP ${response.code}: $detail")
            }
            val root = JSONObject(bodyString)
            val candidates = root.optJSONArray("candidates")
                ?: throw IllegalStateException("Missing candidates in Gemini audio response")
            val text = candidates.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                .orEmpty()
            if (text.isBlank()) throw IllegalStateException("Empty Gemini audio response")
            return stripMarkdownFences(text)
        }
    }

    private fun executeWhisperTranscription(audioFile: File, baseUrl: String): String {
        val cleanBase = baseUrl.trim().trimEnd('/').ifBlank {
            chatCompletionsUrl.substringBeforeLast("/chat/completions", "")
        }
        require(cleanBase.isNotBlank()) { "Audio transcription endpoint could not be derived from Base URL." }
        val url = "$cleanBase/audio/transcriptions"
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("model", "whisper-1")
            .addFormDataPart(
                "file",
                audioFile.name,
                audioFile.asRequestBody("audio/wav".toMediaType())
            )
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .post(multipart)
            .build()
        client.newCall(request).execute().use { response ->
            val bodyString = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = extractApiError(bodyString) ?: response.message.ifBlank { "Transcription failed" }
                throw AiHttpException(response.code, "HTTP ${response.code}: $detail")
            }
            return JSONObject(bodyString).optString("text", "").trim()
        }
    }

    private fun summarizeTranscriptWithChat(transcript: String, existingCollections: List<String>): String {
        val currentDate = SimpleDateFormat("yyyy-MM-dd (EEEE)", Locale.US).format(Date())
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val userText = buildString {
            appendLine("current_date: $currentDate")
            appendLine("current_year: $currentYear")
            appendLine("existing_collections: ${JSONArray(existingCollections)}")
            appendLine("transcript:")
            append(transcript.ifBlank { "(No clear speech detected)" })
        }
        val messages = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", AUDIO_ANALYZE_SYSTEM_PROMPT)
            })
            put(JSONObject().apply {
                put("role", "user")
                put("content", userText)
            })
        }
        val payload = JSONObject().apply {
            put("model", modelId)
            put("messages", messages)
            put("response_format", JSONObject().put("type", "json_object"))
        }
        return executeChatCompletion(payload)
    }

    private fun executeChatCompletion(payload: JSONObject): String {
        return stripMarkdownFences(executeChatCompletionDetailed(payload).content)
    }

    private fun executeChatCompletionDetailed(payload: JSONObject): ChatCompletionOutput {
        val requestBody = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url(chatCompletionsUrl)
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .post(requestBody)
            .build()

        client.newCall(request).execute().use { response ->
            val bodyString = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val errorDetail = extractApiError(bodyString) ?: response.message.ifBlank { "Request failed" }
                throw AiHttpException(response.code, "HTTP ${response.code}: $errorDetail")
            }

            val root = JSONObject(bodyString)
            val choices = root.optJSONArray("choices")
                ?: throw IllegalStateException("Missing choices in AI response")
            if (choices.length() == 0) {
                throw IllegalStateException("Empty choices in AI response")
            }

            val message = choices.getJSONObject(0).getJSONObject("message")
            val contentValue = message.opt("content")
            val text = when (contentValue) {
                is String -> contentValue
                is JSONArray -> buildString {
                    for (i in 0 until contentValue.length()) {
                        val part = contentValue.optJSONObject(i)
                        if (part != null && part.optString("type") == "text") {
                            append(part.optString("text"))
                        }
                    }
                }
                else -> ""
            }
            if (text.isBlank()) {
                throw IllegalStateException("Empty message content in AI response")
            }
            val reasoning = message.optString("reasoning_content", "")
                .ifBlank { message.optString("reasoning", "") }
                .trim()
                .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            return ChatCompletionOutput(
                content = normalizeChatNewlines(text),
                reasoning = reasoning?.let(::normalizeChatNewlines)
            )
        }
    }

    private fun parseAnalysisResult(
        jsonText: String,
        existingCollections: List<String>,
        fallbackTitle: String = "Screenshot"
    ): ScreenshotAnalysisResult {
        val obj = JSONObject(jsonText)
        val title = normalizeSingleLine(obj.optString("title", "")).take(60).ifBlank { fallbackTitle }
        val summary = normalizeSummaryText(obj.optString("summary", ""))
        val rawCatWire = obj.optString("category", "other").trim().lowercase(Locale.US)
        val category = ScreenshotCategory.fromWire(rawCatWire)
        val allowedCustomSlugs = customCategories
            .map { it.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_') }
            .filter { it.isNotEmpty() }
            .toSet()
        val effectiveRawCategory = when {
            category != ScreenshotCategory.OTHER -> category.wireValue
            rawCatWire in allowedCustomSlugs -> rawCatWire
            else -> category.wireValue
        }
        val transcript = if (obj.isNull("transcript")) {
            null
        } else {
            obj.optString("transcript", "").trim().takeIf {
                it.isNotEmpty() && !it.equals("null", ignoreCase = true)
            }
        }

        val rawTags = obj.optJSONArray("tags")
        val tags = buildList {
            if (rawTags != null) {
                for (i in 0 until rawTags.length()) {
                    val tag = rawTags.optString(i).trim().lowercase()
                    if (tag.isNotEmpty() && !contains(tag)) {
                        add(tag)
                    }
                    if (size >= 5) break
                }
            }
        }

        val rawDatetime = if (obj.isNull("detected_datetime")) {
            null
        } else {
            obj.optString("detected_datetime", "").trim().takeIf {
                it.isNotEmpty() && !it.equals("null", ignoreCase = true)
            }
        }

        val rawSnippet = if (obj.isNull("reminder_snippet")) {
            null
        } else {
            obj.optString("reminder_snippet", "").trim().takeIf {
                it.isNotEmpty() && !it.equals("null", ignoreCase = true)
            }
        }
        val effectiveSnippet = rawSnippet ?: if (rawDatetime != null || category == ScreenshotCategory.EVENT_TICKET) {
            summary.take(90).ifBlank { title }
        } else {
            null
        }

        val allowedByLower = existingCollections.associateBy { it.trim().lowercase() }
        val rawMatched = obj.optJSONArray("matched_collections")
        val matchedCollections = buildList {
            if (rawMatched != null) {
                for (i in 0 until rawMatched.length()) {
                    val candidate = rawMatched.optString(i).trim()
                    val canonical = allowedByLower[candidate.lowercase()]
                    if (canonical != null && !contains(canonical)) {
                        add(canonical)
                    }
                }
            }
        }

        val rawTodos = obj.optJSONArray("todo_items")
        val todoItems = buildList {
            if (rawTodos != null) {
                for (i in 0 until rawTodos.length()) {
                    val elem = rawTodos.opt(i)
                    val itemText = when (elem) {
                        is JSONObject -> elem.optString("text", "").trim()
                        else -> rawTodos.optString(i).trim()
                    }
                    if (itemText.isNotEmpty() && !itemText.equals("null", ignoreCase = true) && !contains(itemText)) {
                        add(itemText)
                    }
                }
            }
        }

        return ScreenshotAnalysisResult(
            title = title,
            summary = summary,
            category = category,
            tags = tags,
            detectedDatetime = rawDatetime,
            reminderSnippet = effectiveSnippet,
            matchedCollections = matchedCollections,
            todoItems = todoItems,
            transcript = transcript,
            rawCategory = effectiveRawCategory
        )
    }

    private fun parseMatchedIds(jsonText: String, allowedIds: Set<Long>): List<Long> {
        val obj = JSONObject(jsonText)
        val arr = obj.optJSONArray("matched_ids") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val id = arr.optLong(i, -1L)
                if (id > 0L && id in allowedIds && !contains(id)) {
                    add(id)
                }
            }
        }
    }

    private fun extractApiError(body: String): String? {
        if (body.isBlank()) return null
        return runCatching {
            val obj = JSONObject(body)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private val ANALYZE_SYSTEM_PROMPT: String
            get() = SharedSummaryPrompt.cloudAnalyzeSystemPrompt()

        private val AUDIO_ANALYZE_SYSTEM_PROMPT = """
            You are a personal voice-memo transcription and memory extraction engine.
            Transcribe the spoken audio faithfully word-for-word, summarize it, and extract structured metadata:
            - If the user mentions an upcoming event, appointment, flight, meeting, or deadline (resolve relative dates like "today", "tomorrow", or weekdays using current_date, and infer missing year from current_year), populate "detected_datetime" (ISO-8601 YYYY-MM-DDTHH:MM:SS or YYYY-MM-DD) and a concise single-line "reminder_snippet".
            - If the user dictates tasks, reminders to do, or a shopping list, extract each task into "todo_items".
            Return ONLY a valid JSON object matching this exact schema:
            {
              "transcript": "string (accurate verbatim transcript of the speech)",
              "title": "string (short, descriptive, <= 60 chars)",
              "summary": "string (1-2 clear sentences summarizing key points)",
              "category": "one of: shopping | receipt_finance | event_ticket | article_note | social_media | chat_message | code_tech | document_id | other",
              "tags": ["3 to 5 lowercase tags"],
              "detected_datetime": "ISO-8601 date/time string if mentioned, or null",
              "reminder_snippet": "concise 1-line reminder snippet if a meeting/event/time/task deadline is mentioned, else null",
              "todo_items": ["individual tasks or shopping items if dictated, else empty array []"],
              "matched_collections": ["zero or more exact names from the provided existing_collections list"]
            }
            Do not include markdown formatting or extra commentary outside the JSON object.
        """.trimIndent()

        private val COLLECTION_SYSTEM_PROMPT = """
            You are a screenshot collection classifier.
            Given a collection name, description, and a list of screenshot metadata objects (id, title, summary, category, tags),
            return ONLY a valid JSON object matching this exact schema:
            {
              "matched_ids": [12, 19]
            }
            Include only the IDs of screenshots that genuinely belong in the collection. Return an empty array if none match.
            Do not include markdown formatting or extra commentary outside the JSON object.
        """.trimIndent()

        internal fun normalizeSingleLine(raw: String): String {
            return raw
                .replace("\\r\\n", " ")
                .replace("\\n", " ")
                .replace("\\r", " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        internal fun normalizeSummaryText(raw: String): String {
            return raw
                .replace("\\r\\n", "\n")
                .replace("\\n", "\n")
                .replace("\\r", "\n")
                .replace(Regex("\\n{2,}"), "\n")
                .replace(Regex("[ \\t]{2,}"), " ")
                .lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
                .trim()
        }

        internal fun normalizeChatNewlines(raw: String): String {
            return raw
                .replace("\r\n", "\n")
                .replace(Regex("\\n{3,}"), "\n\n")
                .trim()
        }

        internal fun stripMarkdownFences(raw: String): String {
            var cleaned = raw.trim()
            if (cleaned.startsWith("```")) {
                cleaned = cleaned.removePrefix("```json")
                    .removePrefix("```JSON")
                    .removePrefix("```")
                    .trimStart()
                if (cleaned.endsWith("```")) {
                    cleaned = cleaned.removeSuffix("```").trimEnd()
                }
            }
            return cleaned
        }

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
