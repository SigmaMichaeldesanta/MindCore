package com.mindcore.oss.data.db

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import org.json.JSONArray
import java.io.File

class MindCoreRepository private constructor(context: Context) {

    private val dbHelper = MindCoreDbHelper(context.applicationContext)

    private fun readableDb(): SQLiteDatabase = dbHelper.readableDatabase
    private fun writableDb(): SQLiteDatabase = dbHelper.writableDatabase

    // -------------------------------------------------------------------------
    // Screenshots CRUD & Pipeline State
    // -------------------------------------------------------------------------

    @Synchronized
    fun insertScreenshot(
        filePath: String,
        capturedAt: Long = System.currentTimeMillis(),
        sourcePackage: String? = null,
        processingTier: Int = TIER_OCR_ONLY,
        processingStatus: String = STATUS_PENDING,
        errorMessage: String? = null,
        ocrText: String = "",
        title: String = "",
        summary: String = "",
        category: String = "other",
        tags: String = "",
        detectedDatetime: String? = null,
        reminderSnippet: String = "",
        todoItemsJson: String = "",
        isAlarmMuted: Boolean = false,
        isReminderDismissed: Boolean = false
    ): Long {
        val existing = getScreenshotByFilePath(filePath)
        if (existing != null) {
            return existing.id
        }
        val values = ContentValues().apply {
            put("file_path", filePath)
            put("captured_at", capturedAt)
            put("source_package", sourcePackage)
            put("processing_tier", processingTier)
            put("processing_status", processingStatus)
            put("error_message", errorMessage)
            put("ocr_text", ocrText)
            put("title", title)
            put("summary", summary)
            put("category", category)
            put("tags", tags)
            put("detected_datetime", detectedDatetime)
            put("reminder_snippet", reminderSnippet)
            put("todo_items_json", todoItemsJson)
            put("is_alarm_muted", if (isAlarmMuted) 1 else 0)
            put("is_reminder_dismissed", if (isReminderDismissed) 1 else 0)
        }
        return writableDb().insertOrThrow(MindCoreDbHelper.TABLE_SCREENSHOTS, null, values)
    }

    fun getScreenshotById(id: Long): ScreenshotEntity? {
        readableDb().rawQuery(
            "SELECT * FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS} WHERE id = ? LIMIT 1",
            arrayOf(id.toString())
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toScreenshotEntity() else null
        }
    }

    fun getScreenshotByFilePath(filePath: String): ScreenshotEntity? {
        readableDb().rawQuery(
            "SELECT * FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS} WHERE file_path = ? LIMIT 1",
            arrayOf(filePath)
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toScreenshotEntity() else null
        }
    }

    fun getAllScreenshots(): List<ScreenshotEntity> {
        val list = mutableListOf<ScreenshotEntity>()
        readableDb().rawQuery(
            "SELECT * FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS} ORDER BY captured_at DESC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursor.toScreenshotEntity())
            }
        }
        return list
    }

    fun getScreenshotsByStatus(status: String): List<ScreenshotEntity> {
        val list = mutableListOf<ScreenshotEntity>()
        readableDb().rawQuery(
            "SELECT * FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS} WHERE processing_status = ? ORDER BY captured_at DESC",
            arrayOf(status)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursor.toScreenshotEntity())
            }
        }
        return list
    }

    fun getScreenshotsByTier(tier: Int): List<ScreenshotEntity> {
        val list = mutableListOf<ScreenshotEntity>()
        readableDb().rawQuery(
            "SELECT * FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS} WHERE processing_tier = ? ORDER BY captured_at DESC",
            arrayOf(tier.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursor.toScreenshotEntity())
            }
        }
        return list
    }

    @Synchronized
    fun updateProcessingState(
        id: Long,
        processingTier: Int,
        processingStatus: String,
        errorMessage: String? = null
    ) {
        val values = ContentValues().apply {
            put("processing_tier", processingTier)
            put("processing_status", processingStatus)
            put("error_message", errorMessage)
        }
        writableDb().update(
            MindCoreDbHelper.TABLE_SCREENSHOTS,
            values,
            "id = ?",
            arrayOf(id.toString())
        )
    }

    @Synchronized
    fun updateStatus(
        id: Long,
        processingStatus: String,
        errorMessage: String? = null
    ) {
        val values = ContentValues().apply {
            put("processing_status", processingStatus)
            put("error_message", errorMessage)
        }
        writableDb().update(
            MindCoreDbHelper.TABLE_SCREENSHOTS,
            values,
            "id = ?",
            arrayOf(id.toString())
        )
    }

    @Synchronized
    fun updateOcrResult(
        id: Long,
        ocrText: String,
        processingTier: Int,
        processingStatus: String,
        errorMessage: String? = null
    ) {
        val values = ContentValues().apply {
            put("ocr_text", ocrText)
            put("processing_tier", processingTier)
            put("processing_status", processingStatus)
            put("error_message", errorMessage)
        }
        writableDb().update(
            MindCoreDbHelper.TABLE_SCREENSHOTS,
            values,
            "id = ?",
            arrayOf(id.toString())
        )
    }

    @Synchronized
    fun updateAiEnrichment(
        id: Long,
        title: String,
        summary: String,
        category: String,
        tags: String,
        detectedDatetime: String?,
        reminderSnippet: String = "",
        todoItemsJson: String = "",
        processingTier: Int = TIER_CLOUD_VERIFIED,
        processingStatus: String = STATUS_COMPLETED,
        errorMessage: String? = null
    ) {
        val values = ContentValues().apply {
            put("title", title)
            put("summary", summary)
            put("category", category)
            put("tags", tags)
            put("detected_datetime", detectedDatetime)
            put("reminder_snippet", reminderSnippet)
            put("todo_items_json", todoItemsJson)
            put("processing_tier", processingTier)
            put("processing_status", processingStatus)
            put("error_message", errorMessage)
        }
        writableDb().update(
            MindCoreDbHelper.TABLE_SCREENSHOTS,
            values,
            "id = ?",
            arrayOf(id.toString())
        )
    }

    @Synchronized
    fun updateTodoItems(id: Long, todoItemsJson: String) {
        val values = ContentValues().apply {
            put("todo_items_json", todoItemsJson)
        }
        writableDb().update(
            MindCoreDbHelper.TABLE_SCREENSHOTS,
            values,
            "id = ?",
            arrayOf(id.toString())
        )
    }

    fun isAlarmMuted(id: Long): Boolean {
        readableDb().rawQuery(
            "SELECT is_alarm_muted FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS} WHERE id = ? LIMIT 1",
            arrayOf(id.toString())
        ).use { cursor ->
            return cursor.moveToFirst() && cursor.getInt(0) != 0
        }
    }

    @Synchronized
    fun setAlarmMuted(id: Long, muted: Boolean) {
        val values = ContentValues().apply {
            put("is_alarm_muted", if (muted) 1 else 0)
        }
        writableDb().update(
            MindCoreDbHelper.TABLE_SCREENSHOTS,
            values,
            "id = ?",
            arrayOf(id.toString())
        )
    }

    fun isReminderDismissed(id: Long): Boolean {
        readableDb().rawQuery(
            "SELECT is_reminder_dismissed FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS} WHERE id = ? LIMIT 1",
            arrayOf(id.toString())
        ).use { cursor ->
            return cursor.moveToFirst() && cursor.getInt(0) != 0
        }
    }

    @Synchronized
    fun setReminder(id: Long, detectedDatetime: String, reminderSnippet: String): Boolean {
        val values = ContentValues().apply {
            put("detected_datetime", detectedDatetime)
            put("reminder_snippet", reminderSnippet)
            put("is_alarm_muted", 0)
            put("is_reminder_dismissed", 0)
        }
        val rows = writableDb().update(
            MindCoreDbHelper.TABLE_SCREENSHOTS,
            values,
            "id = ?",
            arrayOf(id.toString())
        )
        return rows > 0
    }

    /**
     * Clears only the reminder metadata for [id] and marks it dismissed so auto-extractors
     * and startup backfill do not re-create it, while keeping the memory card intact.
     */
    @Synchronized
    fun clearReminder(id: Long): Boolean {
        val values = ContentValues().apply {
            putNull("detected_datetime")
            put("reminder_snippet", "")
            put("is_alarm_muted", 0)
            put("is_reminder_dismissed", 1)
        }
        val rows = writableDb().update(
            MindCoreDbHelper.TABLE_SCREENSHOTS,
            values,
            "id = ?",
            arrayOf(id.toString())
        )
        return rows > 0
    }

    /**
     * One-time migration importing any remaining entries from legacy `captured_memories.json`
     * into SQLite, then removing the JSON file so SQLite is the single source of truth.
     */
    @Synchronized
    fun migrateLegacyCapturesJson(context: Context): Int {
        val file = File(context.applicationContext.filesDir, LEGACY_CAPTURES_FILE)
        if (!file.exists()) return 0
        var migrated = 0
        runCatching {
            val array = JSONArray(file.readText())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val path = obj.optString("imagePath")
                if (path.isBlank() || !File(path).exists()) continue
                if (getScreenshotByFilePath(path) != null) continue
                val idStr = obj.optString("id")
                val capturedAt = idStr.removePrefix("cap_").toLongOrNull() ?: System.currentTimeMillis()
                insertScreenshot(
                    filePath = path,
                    capturedAt = capturedAt,
                    sourcePackage = obj.optString("sourceApp").ifBlank { "Tap to MindCore" },
                    processingTier = TIER_OCR_ONLY,
                    processingStatus = STATUS_COMPLETED,
                    ocrText = obj.optString("originalContent"),
                    title = obj.optString("title"),
                    summary = obj.optString("summary"),
                    category = obj.optString("categoryTag").ifBlank { "other" },
                    tags = "Screenshot, Private"
                )
                migrated++
            }
            file.delete()
        }
        return migrated
    }

    @Synchronized
    fun deleteScreenshot(id: Long): Boolean {
        val rows = writableDb().delete(
            MindCoreDbHelper.TABLE_SCREENSHOTS,
            "id = ?",
            arrayOf(id.toString())
        )
        return rows > 0
    }

    // -------------------------------------------------------------------------
    // Weighted BM25 FTS5 Search
    // -------------------------------------------------------------------------

    @Volatile
    private var ftsMode: MindCoreDbHelper.FtsMode? = null

    private fun resolveFtsMode(db: SQLiteDatabase): MindCoreDbHelper.FtsMode {
        return ftsMode ?: dbHelper.getFtsMode(db).also { ftsMode = it }
    }

    private fun tokenizeQuery(rawQuery: String): List<String> {
        return NON_ALNUM_REGEX.replace(rawQuery, " ")
            .trim()
            .split(WHITESPACE_REGEX)
            .filter { it.isNotEmpty() }
    }

    fun sanitizeFtsQuery(rawQuery: String): String {
        val tokens = tokenizeQuery(rawQuery)
        if (tokens.isEmpty()) return ""
        return tokens.joinToString(" ") { token ->
            if (token in FTS_RESERVED_KEYWORDS) "\"$token\"*" else "$token*"
        }
    }

    fun searchScreenshots(query: String): List<ScreenshotEntity> {
        val tokens = tokenizeQuery(query)
        val sanitizedQuery = sanitizeFtsQuery(query)
        if (tokens.isEmpty() || sanitizedQuery.isEmpty()) return emptyList()

        val db = readableDb()
        val results = mutableListOf<ScreenshotEntity>()
        val lowerTokens = tokens.map { it.lowercase() }

        return when (resolveFtsMode(db)) {
            MindCoreDbHelper.FtsMode.FTS5 -> {
                val sql = """
                    SELECT s.*
                    FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS_FTS} fts
                    JOIN ${MindCoreDbHelper.TABLE_SCREENSHOTS} s ON s.id = fts.rowid
                    WHERE ${MindCoreDbHelper.TABLE_SCREENSHOTS_FTS} MATCH ?
                    ORDER BY bm25(${MindCoreDbHelper.TABLE_SCREENSHOTS_FTS}, 10.0, 8.0, 4.0, 1.0) ASC, s.captured_at DESC
                """.trimIndent()

                db.rawQuery(sql, arrayOf(sanitizedQuery)).use { cursor ->
                    while (cursor.moveToNext()) {
                        results.add(cursor.toScreenshotEntity())
                    }
                }
                results
            }

            MindCoreDbHelper.FtsMode.FTS4 -> {
                // FTS4 fallback: MATCH via docid and rank in Kotlin with identical 10.0 / 8.0 / 4.0 / 1.0 field weights
                val sql = """
                    SELECT s.*
                    FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS_FTS} fts
                    JOIN ${MindCoreDbHelper.TABLE_SCREENSHOTS} s ON s.id = fts.docid
                    WHERE ${MindCoreDbHelper.TABLE_SCREENSHOTS_FTS} MATCH ?
                """.trimIndent()

                db.rawQuery(sql, arrayOf(sanitizedQuery)).use { cursor ->
                    while (cursor.moveToNext()) {
                        results.add(cursor.toScreenshotEntity())
                    }
                }

                results.sortedWith(
                    compareByDescending<ScreenshotEntity> { scoreEntity(it, lowerTokens) }
                        .thenByDescending { it.capturedAt }
                )
            }

            MindCoreDbHelper.FtsMode.NONE -> {
                // Universal LIKE fallback when SQLite lacks FTS3/FTS4/FTS5 modules
                val clauses = tokens.joinToString(" AND ") {
                    "(title LIKE ? OR tags LIKE ? OR summary LIKE ? OR ocr_text LIKE ?)"
                }
                val args = Array(tokens.size * 4) { idx -> "%${tokens[idx / 4]}%" }
                val sql = """
                    SELECT *
                    FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS}
                    WHERE $clauses
                """.trimIndent()

                db.rawQuery(sql, args).use { cursor ->
                    while (cursor.moveToNext()) {
                        results.add(cursor.toScreenshotEntity())
                    }
                }

                results.sortedWith(
                    compareByDescending<ScreenshotEntity> { scoreEntity(it, lowerTokens) }
                        .thenByDescending { it.capturedAt }
                )
            }
        }
    }

    private fun scoreEntity(entity: ScreenshotEntity, lowerTokens: List<String>): Double {
        var score = 0.0
        val titleLower = entity.title.lowercase()
        val tagsLower = entity.tags.lowercase()
        val summaryLower = entity.summary.lowercase()
        val ocrLower = entity.ocrText.lowercase()
        for (token in lowerTokens) {
            if (titleLower.contains(token)) score += 10.0
            if (tagsLower.contains(token)) score += 8.0
            if (summaryLower.contains(token)) score += 4.0
            if (ocrLower.contains(token)) score += 1.0
        }
        return score
    }

    // -------------------------------------------------------------------------
    // Related Memories (Zero-Model Hybrid Ranking) & Canonical Tags
    // -------------------------------------------------------------------------

    fun getTopCanonicalTags(limit: Int = 25): List<String> {
        if (limit <= 0) return emptyList()
        val rawTagStrings = mutableListOf<String>()
        readableDb().rawQuery(
            "SELECT tags FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS} WHERE tags != ''",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                rawTagStrings.add(cursor.getString(0).orEmpty())
            }
        }
        return RelatedMemoriesRanker.computeTopCanonicalTags(rawTagStrings.asSequence(), limit)
    }

    fun getRelatedScreenshots(screenshotId: Long, limit: Int = 5): List<ScreenshotEntity> {
        if (limit <= 0) return emptyList()
        val target = getScreenshotById(screenshotId) ?: return emptyList()

        val targetTags = RelatedMemoriesRanker.normalizeTags(target.tags).toSet()
        val queryTerms = RelatedMemoriesRanker.extractQueryTerms(target)
        // Early exit if target can never satisfy the gate (1 shared tag OR 2 content terms).
        if (targetTags.isEmpty() && queryTerms.size < 2) return emptyList()

        val db = readableDb()

        // Lightweight corpus scan for tag IDF and exact tag-sharing candidate IDs
        // (catches short/symbol tags like "ai", "go", "c++" that FTS tokenization drops).
        val corpus = mutableListOf<RelatedMemoriesRanker.CorpusRow>()
        val tagSharingIds = LinkedHashSet<Long>()
        db.rawQuery(
            "SELECT id, tags, category, captured_at FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS}",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val normalizedTags = RelatedMemoriesRanker.normalizeTags(cursor.getString(1).orEmpty()).toSet()
                val category = cursor.getString(2).orEmpty()
                val capturedAt = cursor.getLong(3)
                corpus.add(
                    RelatedMemoriesRanker.CorpusRow(
                        id = id,
                        normalizedTags = normalizedTags,
                        category = category,
                        capturedAt = capturedAt
                    )
                )
                if (id != screenshotId && targetTags.isNotEmpty() && normalizedTags.any { it in targetTags }) {
                    tagSharingIds.add(id)
                }
            }
        }
        if (corpus.size <= 1) return emptyList()

        val tagIdf = RelatedMemoriesRanker.computeTagIdf(corpus)
        val candidatesById = LinkedHashMap<Long, RelatedMemoriesRanker.CandidateInput>()

        if (queryTerms.isNotEmpty()) {
            val ftsCandidateLimit = maxOf(RelatedMemoriesRanker.MAX_FTS5_CANDIDATES_MIN, limit * 12)
            val retrieved = queryRelatedCandidates(db, screenshotId, queryTerms, ftsCandidateLimit)
            for (item in retrieved) {
                if (item.entity.id != screenshotId && File(item.entity.filePath).exists()) {
                    candidatesById[item.entity.id] = item
                }
            }
        }

        // Union in any exact tag-sharing candidates not already fetched via FTS/LIKE.
        val missingTagIds = tagSharingIds.filter { it !in candidatesById }
        if (missingTagIds.isNotEmpty()) {
            for (entity in getScreenshotsByIds(db, missingTagIds)) {
                if (entity.id != screenshotId && File(entity.filePath).exists()) {
                    candidatesById[entity.id] = RelatedMemoriesRanker.CandidateInput(
                        entity = entity,
                        fts5PositiveBm25 = null
                    )
                }
            }
        }

        if (candidatesById.isEmpty()) return emptyList()

        val sharedCollectionIds = getSharedCollectionScreenshotIds(db, screenshotId)

        return RelatedMemoriesRanker.rankCandidates(
            target = target,
            queryTerms = queryTerms,
            candidates = candidatesById.values.toList(),
            corpusSize = corpus.size,
            tagIdf = tagIdf,
            sharedCollectionIds = sharedCollectionIds,
            limit = limit
        )
    }

    private fun queryRelatedCandidates(
        db: SQLiteDatabase,
        excludeId: Long,
        queryTerms: List<String>,
        fts5Limit: Int
    ): List<RelatedMemoriesRanker.CandidateInput> {
        if (queryTerms.isEmpty()) return emptyList()
        return when (resolveFtsMode(db)) {
            MindCoreDbHelper.FtsMode.FTS5 -> {
                val fts5Query = RelatedMemoriesRanker.buildFts5Query(queryTerms)
                if (fts5Query.isEmpty()) return emptyList()
                val sql = """
                    SELECT s.*, bm25(${MindCoreDbHelper.TABLE_SCREENSHOTS_FTS}, 10.0, 8.0, 4.0, 0.0) AS fts_bm25
                    FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS_FTS} fts
                    JOIN ${MindCoreDbHelper.TABLE_SCREENSHOTS} s ON s.id = fts.rowid
                    WHERE ${MindCoreDbHelper.TABLE_SCREENSHOTS_FTS} MATCH ?
                      AND s.id != ?
                    ORDER BY bm25(${MindCoreDbHelper.TABLE_SCREENSHOTS_FTS}, 10.0, 8.0, 4.0, 0.0) ASC, s.captured_at DESC
                    LIMIT ?
                """.trimIndent()
                try {
                    val list = mutableListOf<RelatedMemoriesRanker.CandidateInput>()
                    db.rawQuery(sql, arrayOf(fts5Query, excludeId.toString(), fts5Limit.toString())).use { cursor ->
                        val bm25Idx = cursor.getColumnIndexOrThrow("fts_bm25")
                        while (cursor.moveToNext()) {
                            val rawBm25 = cursor.getDouble(bm25Idx)
                            list.add(
                                RelatedMemoriesRanker.CandidateInput(
                                    entity = cursor.toScreenshotEntity(),
                                    fts5PositiveBm25 = maxOf(0.0, -rawBm25)
                                )
                            )
                        }
                    }
                    list
                } catch (_: SQLiteException) {
                    queryRelatedCandidatesWithLike(db, excludeId, queryTerms)
                }
            }

            MindCoreDbHelper.FtsMode.FTS4 -> {
                val fts4Query = RelatedMemoriesRanker.buildFts4Query(queryTerms)
                if (fts4Query.isEmpty()) return emptyList()
                val sql = """
                    SELECT s.*
                    FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS_FTS} fts
                    JOIN ${MindCoreDbHelper.TABLE_SCREENSHOTS} s ON s.id = fts.docid
                    WHERE ${MindCoreDbHelper.TABLE_SCREENSHOTS_FTS} MATCH ?
                      AND s.id != ?
                """.trimIndent()
                try {
                    val list = mutableListOf<RelatedMemoriesRanker.CandidateInput>()
                    db.rawQuery(sql, arrayOf(fts4Query, excludeId.toString())).use { cursor ->
                        while (cursor.moveToNext()) {
                            list.add(
                                RelatedMemoriesRanker.CandidateInput(
                                    entity = cursor.toScreenshotEntity(),
                                    fts5PositiveBm25 = null
                                )
                            )
                        }
                    }
                    list
                } catch (_: SQLiteException) {
                    queryRelatedCandidatesWithLike(db, excludeId, queryTerms)
                }
            }

            MindCoreDbHelper.FtsMode.NONE -> {
                queryRelatedCandidatesWithLike(db, excludeId, queryTerms)
            }
        }
    }

    private fun queryRelatedCandidatesWithLike(
        db: SQLiteDatabase,
        excludeId: Long,
        queryTerms: List<String>
    ): List<RelatedMemoriesRanker.CandidateInput> {
        if (queryTerms.isEmpty()) return emptyList()
        val clauses = queryTerms.joinToString(" OR ") {
            "(title LIKE ? ESCAPE '\\' OR tags LIKE ? ESCAPE '\\' OR summary LIKE ? ESCAPE '\\')"
        }
        val args = Array(1 + queryTerms.size * 3) { idx ->
            if (idx == 0) excludeId.toString()
            else RelatedMemoriesRanker.escapeLikeArg(queryTerms[(idx - 1) / 3])
        }
        val sql = """
            SELECT *
            FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS}
            WHERE id != ?
              AND ($clauses)
        """.trimIndent()
        val list = mutableListOf<RelatedMemoriesRanker.CandidateInput>()
        db.rawQuery(sql, args).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    RelatedMemoriesRanker.CandidateInput(
                        entity = cursor.toScreenshotEntity(),
                        fts5PositiveBm25 = null
                    )
                )
            }
        }
        return list
    }

    private fun getScreenshotsByIds(db: SQLiteDatabase, ids: List<Long>): List<ScreenshotEntity> {
        if (ids.isEmpty()) return emptyList()
        val list = mutableListOf<ScreenshotEntity>()
        for (chunk in ids.chunked(400)) {
            val placeholders = chunk.joinToString(",") { "?" }
            val args = chunk.map { it.toString() }.toTypedArray()
            db.rawQuery(
                "SELECT * FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS} WHERE id IN ($placeholders)",
                args
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    list.add(cursor.toScreenshotEntity())
                }
            }
        }
        return list
    }

    private fun getSharedCollectionScreenshotIds(db: SQLiteDatabase, screenshotId: Long): Set<Long> {
        val collectionIds = mutableListOf<Long>()
        db.rawQuery(
            "SELECT collection_id FROM ${MindCoreDbHelper.TABLE_COLLECTION_ITEMS} WHERE screenshot_id = ?",
            arrayOf(screenshotId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                collectionIds.add(cursor.getLong(0))
            }
        }
        if (collectionIds.isEmpty()) return emptySet()

        val sharedIds = HashSet<Long>()
        for (chunk in collectionIds.chunked(400)) {
            val placeholders = chunk.joinToString(",") { "?" }
            val args = Array(chunk.size + 1) { idx ->
                if (idx == 0) screenshotId.toString() else chunk[idx - 1].toString()
            }
            db.rawQuery(
                """
                SELECT DISTINCT screenshot_id
                FROM ${MindCoreDbHelper.TABLE_COLLECTION_ITEMS}
                WHERE screenshot_id != ?
                  AND collection_id IN ($placeholders)
                """.trimIndent(),
                args
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    sharedIds.add(cursor.getLong(0))
                }
            }
        }
        return sharedIds
    }

    // -------------------------------------------------------------------------
    // Collections & Collection Items
    // -------------------------------------------------------------------------

    @Synchronized
    fun createCollection(name: String, description: String = ""): Long {
        val trimmedName = name.trim()
        require(trimmedName.isNotEmpty()) { "Collection name must not be blank" }

        val existing = getCollectionByName(trimmedName)
        if (existing != null) {
            return existing.id
        }
        val values = ContentValues().apply {
            put("name", trimmedName)
            put("description", description.trim())
            put("created_at", System.currentTimeMillis())
        }
        return writableDb().insertOrThrow(MindCoreDbHelper.TABLE_COLLECTIONS, null, values)
    }

    fun getCollectionById(id: Long): CollectionEntity? {
        readableDb().rawQuery(
            """
            SELECT c.id, c.name, c.description, c.created_at,
                   (SELECT COUNT(*) FROM ${MindCoreDbHelper.TABLE_COLLECTION_ITEMS} ci WHERE ci.collection_id = c.id) AS item_count
            FROM ${MindCoreDbHelper.TABLE_COLLECTIONS} c
            WHERE c.id = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(id.toString())
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            val colId = cursor.getLong(cursor.getColumnIndexOrThrow("id"))
            return CollectionEntity(
                id = colId,
                name = cursor.getString(cursor.getColumnIndexOrThrow("name")),
                description = cursor.getString(cursor.getColumnIndexOrThrow("description")),
                createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at")),
                itemCount = cursor.getInt(cursor.getColumnIndexOrThrow("item_count")),
                coverPaths = getCoverPathsForCollection(colId)
            )
        }
    }

    fun getCollectionByName(name: String): CollectionEntity? {
        readableDb().rawQuery(
            """
            SELECT c.id, c.name, c.description, c.created_at,
                   (SELECT COUNT(*) FROM ${MindCoreDbHelper.TABLE_COLLECTION_ITEMS} ci WHERE ci.collection_id = c.id) AS item_count
            FROM ${MindCoreDbHelper.TABLE_COLLECTIONS} c
            WHERE c.name = ? COLLATE NOCASE
            LIMIT 1
            """.trimIndent(),
            arrayOf(name.trim())
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            val colId = cursor.getLong(cursor.getColumnIndexOrThrow("id"))
            return CollectionEntity(
                id = colId,
                name = cursor.getString(cursor.getColumnIndexOrThrow("name")),
                description = cursor.getString(cursor.getColumnIndexOrThrow("description")),
                createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at")),
                itemCount = cursor.getInt(cursor.getColumnIndexOrThrow("item_count")),
                coverPaths = getCoverPathsForCollection(colId)
            )
        }
    }

    fun getAllCollections(): List<CollectionEntity> {
        val list = mutableListOf<CollectionEntity>()
        readableDb().rawQuery(
            """
            SELECT c.id, c.name, c.description, c.created_at,
                   (SELECT COUNT(*) FROM ${MindCoreDbHelper.TABLE_COLLECTION_ITEMS} ci WHERE ci.collection_id = c.id) AS item_count
            FROM ${MindCoreDbHelper.TABLE_COLLECTIONS} c
            ORDER BY c.created_at DESC
            """.trimIndent(),
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val colId = cursor.getLong(cursor.getColumnIndexOrThrow("id"))
                list.add(
                    CollectionEntity(
                        id = colId,
                        name = cursor.getString(cursor.getColumnIndexOrThrow("name")),
                        description = cursor.getString(cursor.getColumnIndexOrThrow("description")),
                        createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at")),
                        itemCount = cursor.getInt(cursor.getColumnIndexOrThrow("item_count")),
                        coverPaths = getCoverPathsForCollection(colId)
                    )
                )
            }
        }
        return list
    }

    fun getAllCollectionNames(): List<String> {
        val names = mutableListOf<String>()
        readableDb().rawQuery(
            "SELECT name FROM ${MindCoreDbHelper.TABLE_COLLECTIONS} ORDER BY created_at DESC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                names.add(cursor.getString(0))
            }
        }
        return names
    }

    @Synchronized
    fun deleteCollection(id: Long): Boolean {
        val rows = writableDb().delete(
            MindCoreDbHelper.TABLE_COLLECTIONS,
            "id = ?",
            arrayOf(id.toString())
        )
        return rows > 0
    }

    @Synchronized
    fun assignScreenshotToCollection(
        collectionId: Long,
        screenshotId: Long,
        assignedBy: String = ASSIGNED_BY_AI
    ) {
        val values = ContentValues().apply {
            put("collection_id", collectionId)
            put("screenshot_id", screenshotId)
            put("assigned_by", assignedBy)
            put("added_at", System.currentTimeMillis())
        }
        val conflictAlgorithm = if (assignedBy == ASSIGNED_BY_USER) {
            SQLiteDatabase.CONFLICT_REPLACE
        } else {
            SQLiteDatabase.CONFLICT_IGNORE
        }
        writableDb().insertWithOnConflict(
            MindCoreDbHelper.TABLE_COLLECTION_ITEMS,
            null,
            values,
            conflictAlgorithm
        )
    }

    @Synchronized
    fun assignScreenshotToCollectionsByName(
        screenshotId: Long,
        collectionNames: List<String>,
        assignedBy: String = ASSIGNED_BY_AI
    ) {
        if (collectionNames.isEmpty()) return
        val db = writableDb()
        db.beginTransaction()
        try {
            for (name in collectionNames) {
                val col = getCollectionByName(name) ?: continue
                assignScreenshotToCollection(col.id, screenshotId, assignedBy)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun removeScreenshotFromCollection(collectionId: Long, screenshotId: Long): Boolean {
        val rows = writableDb().delete(
            MindCoreDbHelper.TABLE_COLLECTION_ITEMS,
            "collection_id = ? AND screenshot_id = ?",
            arrayOf(collectionId.toString(), screenshotId.toString())
        )
        return rows > 0
    }

    fun getCollectionsForScreenshot(screenshotId: Long): List<CollectionEntity> {
        val list = mutableListOf<CollectionEntity>()
        readableDb().rawQuery(
            """
            SELECT c.id, c.name, c.description, c.created_at,
                   (SELECT COUNT(*) FROM ${MindCoreDbHelper.TABLE_COLLECTION_ITEMS} ci2 WHERE ci2.collection_id = c.id) AS item_count
            FROM ${MindCoreDbHelper.TABLE_COLLECTIONS} c
            JOIN ${MindCoreDbHelper.TABLE_COLLECTION_ITEMS} ci ON ci.collection_id = c.id
            WHERE ci.screenshot_id = ?
            ORDER BY ci.added_at DESC
            """.trimIndent(),
            arrayOf(screenshotId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val colId = cursor.getLong(cursor.getColumnIndexOrThrow("id"))
                list.add(
                    CollectionEntity(
                        id = colId,
                        name = cursor.getString(cursor.getColumnIndexOrThrow("name")),
                        description = cursor.getString(cursor.getColumnIndexOrThrow("description")),
                        createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at")),
                        itemCount = cursor.getInt(cursor.getColumnIndexOrThrow("item_count")),
                        coverPaths = getCoverPathsForCollection(colId)
                    )
                )
            }
        }
        return list
    }

    fun getCollectionMembershipsForScreenshot(screenshotId: Long): List<ScreenshotCollectionMembership> {
        val list = mutableListOf<ScreenshotCollectionMembership>()
        readableDb().rawQuery(
            """
            SELECT c.id AS collection_id, c.name AS collection_name, ci.assigned_by, ci.added_at
            FROM ${MindCoreDbHelper.TABLE_COLLECTION_ITEMS} ci
            JOIN ${MindCoreDbHelper.TABLE_COLLECTIONS} c ON c.id = ci.collection_id
            WHERE ci.screenshot_id = ?
            ORDER BY ci.added_at DESC
            """.trimIndent(),
            arrayOf(screenshotId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    ScreenshotCollectionMembership(
                        collectionId = cursor.getLong(cursor.getColumnIndexOrThrow("collection_id")),
                        collectionName = cursor.getString(cursor.getColumnIndexOrThrow("collection_name")),
                        assignedBy = cursor.getString(cursor.getColumnIndexOrThrow("assigned_by")),
                        addedAt = cursor.getLong(cursor.getColumnIndexOrThrow("added_at"))
                    )
                )
            }
        }
        return list
    }

    fun getScreenshotsInCollection(collectionId: Long): List<ScreenshotEntity> {
        val list = mutableListOf<ScreenshotEntity>()
        readableDb().rawQuery(
            """
            SELECT s.*
            FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS} s
            JOIN ${MindCoreDbHelper.TABLE_COLLECTION_ITEMS} ci ON ci.screenshot_id = s.id
            WHERE ci.collection_id = ?
            ORDER BY s.captured_at DESC
            """.trimIndent(),
            arrayOf(collectionId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursor.toScreenshotEntity())
            }
        }
        return list
    }

    // -------------------------------------------------------------------------
    // Retroactive Categorization Metadata Query (Text-Only)
    // -------------------------------------------------------------------------

    fun getAnalyzedMetadataSummaries(
        limit: Int = 500,
        offset: Int = 0
    ): List<ScreenshotMetadataSummary> {
        val list = mutableListOf<ScreenshotMetadataSummary>()
        readableDb().rawQuery(
            """
            SELECT id, title, summary, category, tags
            FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS}
            WHERE processing_tier >= 0
              AND processing_status = ?
              AND (title != '' OR summary != '' OR tags != '')
            ORDER BY captured_at DESC
            LIMIT ? OFFSET ?
            """.trimIndent(),
            arrayOf(STATUS_COMPLETED, limit.toString(), offset.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    ScreenshotMetadataSummary(
                        id = cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                        title = cursor.getString(cursor.getColumnIndexOrThrow("title")),
                        summary = cursor.getString(cursor.getColumnIndexOrThrow("summary")),
                        category = cursor.getString(cursor.getColumnIndexOrThrow("category")),
                        tags = cursor.getString(cursor.getColumnIndexOrThrow("tags"))
                    )
                )
            }
        }
        return list
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun getCoverPathsForCollection(collectionId: Long): List<String> {
        val paths = mutableListOf<String>()
        readableDb().rawQuery(
            """
            SELECT s.file_path
            FROM ${MindCoreDbHelper.TABLE_SCREENSHOTS} s
            JOIN ${MindCoreDbHelper.TABLE_COLLECTION_ITEMS} ci ON ci.screenshot_id = s.id
            WHERE ci.collection_id = ?
            ORDER BY ci.added_at DESC
            LIMIT 3
            """.trimIndent(),
            arrayOf(collectionId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                paths.add(cursor.getString(0))
            }
        }
        return paths
    }

    private fun Cursor.toScreenshotEntity(): ScreenshotEntity {
        val sourcePkgIdx = getColumnIndexOrThrow("source_package")
        val errIdx = getColumnIndexOrThrow("error_message")
        val dtIdx = getColumnIndexOrThrow("detected_datetime")
        val snippetIdx = getColumnIndex("reminder_snippet")
        val todoIdx = getColumnIndex("todo_items_json")
        val mutedIdx = getColumnIndex("is_alarm_muted")
        val dismissedIdx = getColumnIndex("is_reminder_dismissed")
        return ScreenshotEntity(
            id = getLong(getColumnIndexOrThrow("id")),
            filePath = getString(getColumnIndexOrThrow("file_path")),
            capturedAt = getLong(getColumnIndexOrThrow("captured_at")),
            sourcePackage = if (isNull(sourcePkgIdx)) null else getString(sourcePkgIdx),
            processingTier = getInt(getColumnIndexOrThrow("processing_tier")),
            processingStatus = getString(getColumnIndexOrThrow("processing_status")),
            errorMessage = if (isNull(errIdx)) null else getString(errIdx),
            ocrText = getString(getColumnIndexOrThrow("ocr_text")),
            title = getString(getColumnIndexOrThrow("title")),
            summary = getString(getColumnIndexOrThrow("summary")),
            category = getString(getColumnIndexOrThrow("category")),
            tags = getString(getColumnIndexOrThrow("tags")),
            detectedDatetime = if (isNull(dtIdx)) null else getString(dtIdx),
            reminderSnippet = if (snippetIdx >= 0 && !isNull(snippetIdx)) getString(snippetIdx) else "",
            todoItemsJson = if (todoIdx >= 0 && !isNull(todoIdx)) getString(todoIdx) else "",
            isAlarmMuted = mutedIdx >= 0 && !isNull(mutedIdx) && getInt(mutedIdx) != 0,
            isReminderDismissed = dismissedIdx >= 0 && !isNull(dismissedIdx) && getInt(dismissedIdx) != 0
        )
    }

    companion object {
        const val TIER_HELD_SENSITIVE = -1
        const val TIER_OCR_ONLY = 0
        const val TIER_CLOUD_VERIFIED = 2

        const val STATUS_PENDING = "PENDING"
        const val STATUS_PROCESSING = "PROCESSING"
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_FAILED = "FAILED"

        const val ASSIGNED_BY_AI = "AI"
        const val ASSIGNED_BY_USER = "USER"

        private const val LEGACY_CAPTURES_FILE = "captured_memories.json"
        private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}_]+")
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val FTS_RESERVED_KEYWORDS = setOf("AND", "OR", "NOT", "NEAR")

        @Volatile
        private var instance: MindCoreRepository? = null

        fun getInstance(context: Context): MindCoreRepository {
            return instance ?: synchronized(this) {
                instance ?: MindCoreRepository(context).also { instance = it }
            }
        }
    }
}
