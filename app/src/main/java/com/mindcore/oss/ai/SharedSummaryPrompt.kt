package com.mindcore.oss.ai

import java.util.Locale

/**
 * Single predetermined JSON summarization prompt shared by both Cloud AI
 * ([OpenAiCompatibleAnalyzer]) and Local LiteRT-LM ([com.mindcore.oss.ai.local.MapReduceSummarizer]).
 *
 * Workflow:
 * 1. OCR extracts text first (ML Kit / RapidOCR or selected local vision OCR model).
 * 2. Large OCR text is split into sequential chunks (~550 tokens / ~1,900 chars).
 * 3. Cloud AI is prioritized when configured; otherwise the downloaded local model runs automatically.
 * 4. Both tiers follow this predetermined JSON schema: concise summary under [MAX_SUMMARY_CHARS]
 *    characters plus key bullet points, a short title, and 3-5 lowercase tags.
 */
object SharedSummaryPrompt {
    const val MAX_SUMMARY_CHARS = 320
    const val MAX_TITLE_CHARS = 60
    const val MIN_BULLETS = 2
    const val MAX_BULLETS = 5
    const val MAX_TAGS = 5
    private const val MAX_CLOUD_EXISTING_TAGS = 25
    private const val MAX_LOCAL_EXISTING_TAGS = 15
    private val NOISE_TAGS = setOf("summary", "screenshot", "local-ai", "voice memo")

    private fun allowedCategories(customCategories: List<String>): String {
        val customSlugs = customCategories
            .map { it.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_') }
            .filter { it.isNotEmpty() }
            .distinct()
        return buildString {
            append("shopping | receipt_finance | event_ticket | article_note | social_media | chat_message | code_tech | document_id | other")
            if (customSlugs.isNotEmpty()) {
                append(" | ")
                append(customSlugs.joinToString(" | "))
            }
        }
    }

    private fun customCategoryHint(customCategories: List<String>): String =
        if (customCategories.isNotEmpty()) {
            "\n        - Prefer matching one of the user's custom categories when clearly relevant: ${customCategories.joinToString(", ")}."
        } else {
            ""
        }

    private fun sanitizeExistingTags(existingTags: List<String>, limit: Int): List<String> =
        existingTags
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() && it !in NOISE_TAGS }
            .distinct()
            .take(limit)

    private fun cloudTagReuseHint(existingTags: List<String>): String {
        val cleanTags = sanitizeExistingTags(existingTags, MAX_CLOUD_EXISTING_TAGS)
        return if (cleanTags.isNotEmpty()) {
            "\n        - For \"tags\", reuse matching canonical lowercase tags from this existing list when clearly relevant: ${cleanTags.joinToString(", ")}. Return 3 to $MAX_TAGS lowercase tags total and never invent generic noise tags like \"summary\", \"screenshot\", or \"local-ai\"."
        } else {
            "\n        - Return 3 to $MAX_TAGS specific lowercase tags and never invent generic noise tags like \"summary\", \"screenshot\", or \"local-ai\"."
        }
    }

    fun cloudAnalyzeSystemPrompt(
        customCategories: List<String> = emptyList(),
        existingTags: List<String> = emptyList()
    ): String {
        val allowedCategories = allowedCategories(customCategories)
        val customHint = customCategoryHint(customCategories)
        val tagHint = cloudTagReuseHint(existingTags)
        return """
        You are a screenshot analysis engine. Analyze the provided screenshot image and its OCR text.
        Ignore Android system UI clutter (status bar clock, battery, carrier, navigation buttons, and web header noise like "Article Talk").
        Pay special attention to tickets, flight/train/hotel bookings, bill due dates, appointments, meetings, AND checklists/to-do/shopping lists:
        - Classify tickets, travel bookings, concerts, or scheduled events as "event_ticket".$customHint$tagHint
        - Whenever a screenshot contains a travel/booking date & time, event timing, meeting time, or bill/deadline date (even if the year is omitted, infer using current_year), populate "detected_datetime" as ISO-8601 (YYYY-MM-DDTHH:MM:SS or YYYY-MM-DD) and write a concise single-line "reminder_snippet" (including key route/venue/time/amount such as "DEL -> YVR · Wed 10 Dec · 23:40 · ₹45,714").
        - Whenever the image or text contains a shopping list, grocery list, packing list, checklist, or to-do tasks, extract each individual item cleanly into "todo_items" (empty array [] if none exist).
        Return ONLY a valid JSON object matching this exact schema:
        {
          "title": "short descriptive title (max $MAX_TITLE_CHARS chars)",
          "summary": "concise 1-2 sentence summary under $MAX_SUMMARY_CHARS characters on a single line (no bullet symbols, no newline characters)",
          "category": "one of: $allowedCategories",
          "tags": ["3 to $MAX_TAGS lowercase tags"],
          "detected_datetime": "ISO-8601 date/time string found in the screenshot, or null",
          "reminder_snippet": "concise 1-line reminder snippet if a ticket, booking, meeting, due date/amount, or time is present, else null",
          "todo_items": ["individual to-do or shopping list items if present, else empty array []"],
          "matched_collections": ["zero or more exact names from the provided existing_collections list"]
        }
        Do not copy the input OCR verbatim. Do not include markdown formatting or extra commentary outside the JSON object.
        """.trimIndent()
    }

    fun cloudAudioAnalyzeSystemPrompt(
        customCategories: List<String> = emptyList(),
        existingTags: List<String> = emptyList()
    ): String {
        val allowedCategories = allowedCategories(customCategories)
        val customHint = customCategoryHint(customCategories)
        val tagHint = cloudTagReuseHint(existingTags)
        return """
        You are a personal voice-memo transcription and memory extraction engine.
        Transcribe the spoken audio faithfully word-for-word, summarize it, and extract structured metadata:$customHint$tagHint
        - If the user mentions an upcoming event, appointment, flight, meeting, or deadline (resolve relative dates like "today", "tomorrow", or weekdays using current_date, and infer missing year from current_year), populate "detected_datetime" (ISO-8601 YYYY-MM-DDTHH:MM:SS or YYYY-MM-DD) and a concise single-line "reminder_snippet".
        - If the user dictates tasks, reminders to do, or a shopping list, extract each task into "todo_items".
        Return ONLY a valid JSON object matching this exact schema:
        {
          "transcript": "string (accurate verbatim transcript of the speech)",
          "title": "string (short, descriptive, <= $MAX_TITLE_CHARS chars)",
          "summary": "string (1-2 clear sentences summarizing key points)",
          "category": "one of: $allowedCategories",
          "tags": ["3 to $MAX_TAGS lowercase tags"],
          "detected_datetime": "ISO-8601 date/time string if mentioned, or null",
          "reminder_snippet": "concise 1-line reminder snippet if a meeting/event/time/task deadline is mentioned, else null",
          "todo_items": ["individual tasks or shopping items if dictated, else empty array []"],
          "matched_collections": ["zero or more exact names from the provided existing_collections list"]
        }
        Do not include markdown formatting or extra commentary outside the JSON object.
        """.trimIndent()
    }

    fun localMapChunkSystemPrompt(): String = """
        Summarize the key facts from this text excerpt in $MIN_BULLETS to $MAX_BULLETS short bullet points (each under 100 chars).
        Ignore UI clutter or citation numbers. Do NOT copy the input verbatim. Do not invent details.
    """.trimIndent()

    fun localFinalReduceSystemPrompt(existingTags: List<String> = emptyList()): String {
        val cleanTags = sanitizeExistingTags(existingTags, MAX_LOCAL_EXISTING_TAGS)
        val tagRule = if (cleanTags.isNotEmpty()) {
            "Use 1-4 short bullets and 3-$MAX_TAGS lowercase tags (reuse matching tags from: ${cleanTags.joinToString(", ")}; no \"summary\", \"screenshot\", \"local-ai\")."
        } else {
            "Use 1-4 short bullets and 3-$MAX_TAGS lowercase tags (no \"summary\", \"screenshot\", \"local-ai\")."
        }
        return """
            Summarize using ONLY facts in the text. Ignore UI clutter.
            Output valid JSON only:
            {"title":"<title>","summary":"<1-2 sentences>","bullets":["<fact>"],"tags":["<tag>"],"todo_items":["<item>"]}
            $tagRule Put any shopping items, reminders, or to-do tasks in todo_items (or [] if none). Never add outside facts.
        """.trimIndent()
    }
}
