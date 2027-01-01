package com.mindcore.oss.data.db

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln

/**
 * Pure, zero-model hybrid ranker for "Related Memories" similarity scoring.
 *
 * Combines:
 * - Normalized FTS5 BM25 (or Kotlin weighted field score for FTS4 / LIKE fallback)
 *   scoped strictly to (title, tags, summary) — never ocr_text.
 * - IDF-weighted overlap of normalized non-fallback tags.
 * - Small boosts for matching non-"other" category, shared collection membership,
 *   and same-session capture proximity (within 2 hours).
 */
internal object RelatedMemoriesRanker {

    const val MAX_QUERY_TERMS = 20
    const val MAX_FTS5_CANDIDATES_MIN = 60
    const val SESSION_WINDOW_MS = 2L * 60L * 60L * 1000L // 2 hours

    // Field weights mirroring searchScreenshots(), with ocr_text explicitly zeroed.
    const val WEIGHT_FIELD_TITLE = 10.0
    const val WEIGHT_FIELD_TAGS = 8.0
    const val WEIGHT_FIELD_SUMMARY = 4.0
    const val WEIGHT_FIELD_OCR = 0.0

    // Normalized hybrid score weights (sum = 1.00).
    const val W_FTS = 0.45
    const val W_TAG_IDF = 0.35
    const val W_CATEGORY = 0.08
    const val W_COLLECTION = 0.07
    const val W_SESSION = 0.05

    const val MIN_HYBRID_SCORE = 0.30
    private const val IDF_SMOOTHING = 0.25

    val FALLBACK_TAGS: Set<String> = setOf(
        "local-ai",
        "summary",
        "screenshot",
        "voice memo"
    )

    private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}_]+")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val FTS_RESERVED_KEYWORDS: Set<String> = setOf("and", "or", "not", "near")

    private val STOPWORDS: Set<String> = setOf(
        // English stopwords
        "a", "an", "and", "are", "as", "at", "be", "been", "being", "but", "by",
        "can", "could", "did", "do", "does", "doing", "done", "each", "for", "from",
        "get", "got", "had", "has", "have", "having", "he", "her", "here", "hers",
        "him", "his", "how", "i", "if", "in", "into", "is", "it", "its", "just",
        "like", "may", "me", "might", "more", "most", "must", "my", "near", "need",
        "no", "nor", "not", "now", "of", "off", "on", "once", "only", "or", "other",
        "our", "out", "over", "own", "same", "shall", "she", "should", "so", "some",
        "such", "than", "that", "the", "their", "them", "then", "there", "these",
        "they", "this", "those", "through", "to", "too", "under", "until", "up",
        "us", "very", "was", "we", "were", "what", "when", "where", "which", "while",
        "who", "whom", "why", "will", "with", "would", "you", "your",
        // MindCore boilerplate / fallback metadata words
        "screenshot", "screenshots", "summary", "summarizes", "summarized",
        "transcript", "voice", "memo", "memos", "audio", "captured", "recorded",
        "local", "locally", "screen", "shows", "showing", "contains", "appears"
    )

    data class CorpusRow(
        val id: Long,
        val normalizedTags: Set<String>,
        val category: String,
        val capturedAt: Long
    )

    data class CandidateInput(
        val entity: ScreenshotEntity,
        /** Positive BM25 magnitude from FTS5 (already negated), or null for FTS4/LIKE mode. */
        val fts5PositiveBm25: Double?
    )

    data class ScoredCandidate(
        val entity: ScreenshotEntity,
        val score: Double
    )

    /**
     * Parses raw comma-separated `screenshots.tags`, lowercases and trims entries,
     * drops empty strings and fallback/noise tags, and deduplicates.
     */
    fun normalizeTags(rawTags: String): List<String> {
        if (rawTags.isBlank()) return emptyList()
        return rawTags.split(",")
            .asSequence()
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() && it !in FALLBACK_TAGS }
            .distinct()
            .toList()
    }

    fun normalizeCategory(rawCategory: String): String =
        rawCategory.trim().lowercase(Locale.ROOT)

    /**
     * Computes top [limit] canonical non-fallback tags ordered by document frequency
     * descending, with alphabetical tie-breaking.
     */
    fun computeTopCanonicalTags(rawTagStrings: Sequence<String>, limit: Int): List<String> {
        if (limit <= 0) return emptyList()
        val counts = HashMap<String, Int>()
        for (raw in rawTagStrings) {
            for (tag in normalizeTags(raw)) {
                counts[tag] = (counts[tag] ?: 0) + 1
            }
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(limit)
            .map { it.key }
    }

    /**
     * Computes smoothed document-level IDF for all non-fallback tags across [corpus].
     * Uses `ln((N + 1) / (df + 1)) + 0.25`.
     */
    fun computeTagIdf(corpus: List<CorpusRow>): Map<String, Double> {
        if (corpus.isEmpty()) return emptyMap()
        val docFreq = HashMap<String, Int>()
        for (row in corpus) {
            for (tag in row.normalizedTags) {
                docFreq[tag] = (docFreq[tag] ?: 0) + 1
            }
        }
        val n = corpus.size.toDouble()
        return docFreq.mapValues { (_, df) ->
            ln((n + 1.0) / (df + 1.0)) + IDF_SMOOTHING
        }
    }

    /**
     * Extracts prioritized, deduplicated, non-stopword content terms from a memory's
     * normalized tags, title, and summary (NEVER `ocr_text`).
     * Tag tokens allow length >= 2 (e.g. "ai", "go", "ui"); title/summary require length >= 3.
     */
    fun extractQueryTerms(entity: ScreenshotEntity): List<String> {
        val result = LinkedHashSet<String>()
        val cleanTags = normalizeTags(entity.tags)
        for (tag in cleanTags) {
            for (token in tokenize(tag, minLength = 2)) {
                result.add(token)
                if (result.size >= MAX_QUERY_TERMS) return result.toList()
            }
        }
        for (token in tokenize(entity.title, minLength = 3)) {
            result.add(token)
            if (result.size >= MAX_QUERY_TERMS) return result.toList()
        }
        for (token in tokenize(entity.summary, minLength = 3)) {
            result.add(token)
            if (result.size >= MAX_QUERY_TERMS) return result.toList()
        }
        return result.toList()
    }

    fun buildFts5Query(terms: List<String>): String {
        if (terms.isEmpty()) return ""
        val orClause = terms.joinToString(" OR ") { escapeFtsPhraseToken(it) }
        return "{title tags summary} : ($orClause)"
    }

    fun buildFts4Query(terms: List<String>): String {
        if (terms.isEmpty()) return ""
        return terms.flatMap { term ->
            val escaped = escapeFtsPhraseToken(term)
            listOf("title:$escaped", "tags:$escaped", "summary:$escaped")
        }.joinToString(" OR ")
    }

    fun escapeLikeArg(term: String): String {
        val escaped = term
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        return "%$escaped%"
    }

    /**
     * Scores, gates, thresholds, sorts, and caps already-existing-file candidates.
     *
     * Gate requires:
     * - at least 1 non-fallback shared tag OR at least 2 meaningful matched content terms
     *   (from title/tags/summary only), AND
     * - normalized hybrid score >= [MIN_HYBRID_SCORE].
     */
    fun rankCandidates(
        target: ScreenshotEntity,
        queryTerms: List<String>,
        candidates: List<CandidateInput>,
        corpusSize: Int,
        tagIdf: Map<String, Double>,
        sharedCollectionIds: Set<Long>,
        limit: Int
    ): List<ScreenshotEntity> {
        if (limit <= 0 || candidates.isEmpty()) return emptyList()

        val targetTags = normalizeTags(target.tags).toSet()
        val targetCategory = normalizeCategory(target.category)
        val targetIdfSum = targetTags.sumOf { tagIdf[it] ?: defaultIdf(corpusSize) }
        val maxPossibleIdf = maxPossibleIdf(corpusSize)

        val targetTermSet = buildMatchTermSet(target, queryTerms)

        data class Prepared(
            val entity: ScreenshotEntity,
            val sharedTags: Set<String>,
            val matchedTermCount: Int,
            val rawFts: Double,
            val hasFts5Bm25: Boolean
        )

        val prepared = ArrayList<Prepared>(candidates.size)
        for (candidate in candidates) {
            val entity = candidate.entity
            if (entity.id == target.id) continue

            val candidateTags = normalizeTags(entity.tags).toSet()
            val sharedTags = if (targetTags.isEmpty() || candidateTags.isEmpty()) {
                emptySet()
            } else {
                targetTags.intersect(candidateTags)
            }

            val titleTerms = tokenize(entity.title, minLength = 3).toSet()
            val tagTokens = candidateTags.flatMapTo(HashSet()) { tokenize(it, minLength = 2) }
            val summaryTerms = tokenize(entity.summary, minLength = 3).toSet()

            val titleStems = titleTerms.mapTo(HashSet()) { lightStem(it) }
            val tagStems = tagTokens.mapTo(HashSet()) { lightStem(it) }
            val summaryStems = summaryTerms.mapTo(HashSet()) { lightStem(it) }

            val matchedStems = HashSet<String>()
            var kotlinFieldScore = 0.0
            for (term in targetTermSet) {
                val stem = lightStem(term)
                val inTitle = term in titleTerms || stem in titleStems
                val inTags = term in tagTokens || stem in tagStems
                val inSummary = term in summaryTerms || stem in summaryStems
                if (inTitle) kotlinFieldScore += WEIGHT_FIELD_TITLE
                if (inTags) kotlinFieldScore += WEIGHT_FIELD_TAGS
                if (inSummary) kotlinFieldScore += WEIGHT_FIELD_SUMMARY
                if (inTitle || inTags || inSummary) {
                    matchedStems.add(stem)
                }
            }
            val matchedTermCount = matchedStems.size

            // Early gate before computing maxRawFts so disqualified noise cannot distort scaling.
            if (sharedTags.isEmpty() && matchedTermCount < 2) continue

            val hasBm25 = candidate.fts5PositiveBm25 != null
            val rawFts = if (hasBm25) {
                maxOf(0.0, candidate.fts5PositiveBm25 ?: 0.0)
            } else {
                kotlinFieldScore
            }

            prepared.add(
                Prepared(
                    entity = entity,
                    sharedTags = sharedTags,
                    matchedTermCount = matchedTermCount,
                    rawFts = rawFts,
                    hasFts5Bm25 = hasBm25
                )
            )
        }

        if (prepared.isEmpty()) return emptyList()

        // Normalize FTS signal per query across surviving candidates.
        // If any candidate came from FTS5 BM25, do not independently max-scale
        // non-FTS5 tag-only extras against themselves (let tagIdfScore handle them).
        val hasAnyFts5 = prepared.any { it.hasFts5Bm25 }
        val maxBm25 = if (hasAnyFts5) prepared.filter { it.hasFts5Bm25 }.maxOfOrNull { it.rawFts } ?: 0.0 else 0.0
        val maxKotlin = if (!hasAnyFts5) prepared.maxOfOrNull { it.rawFts } ?: 0.0 else 0.0

        val scored = ArrayList<ScoredCandidate>(prepared.size)
        for (item in prepared) {
            val candidateTags = normalizeTags(item.entity.tags).toSet()
            val candidateIdfSum = candidateTags.sumOf { tagIdf[it] ?: defaultIdf(corpusSize) }
            val sharedIdfSum = item.sharedTags.sumOf { tagIdf[it] ?: defaultIdf(corpusSize) }

            val tagIdfScore = if (item.sharedTags.isNotEmpty() && targetIdfSum > 0.0) {
                val recall = sharedIdfSum / targetIdfSum
                val unionIdf = targetIdfSum + candidateIdfSum - sharedIdfSum
                val jaccard = if (unionIdf > 0.0) sharedIdfSum / unionIdf else 0.0
                (0.6 * recall + 0.4 * jaccard).coerceIn(0.0, 1.0)
            } else {
                0.0
            }

            val baseFts = when {
                hasAnyFts5 && item.hasFts5Bm25 && maxBm25 > 0.0 -> (item.rawFts / maxBm25).coerceIn(0.0, 1.0)
                !hasAnyFts5 && maxKotlin > 0.0 -> (item.rawFts / maxKotlin).coerceIn(0.0, 1.0)
                else -> 0.0
            }

            // Attenuate ubiquitous-tag-only matches in non-trivial corpora so a single
            // tag shared by most memories cannot inflate max-normalized BM25 to 1.0.
            val specificity = if (corpusSize >= 5 && item.matchedTermCount < 2 && item.sharedTags.isNotEmpty()) {
                val maxSharedIdf = item.sharedTags.maxOf { tagIdf[it] ?: defaultIdf(corpusSize) }
                if (maxPossibleIdf > 0.0) (maxSharedIdf / maxPossibleIdf).coerceIn(0.15, 1.0) else 1.0
            } else {
                1.0
            }

            val ftsSignal = when {
                baseFts > 0.0 -> baseFts * specificity
                // Handles rare non-FTS-tokenizable tags (e.g. "c++", "c#") that matched exactly.
                item.sharedTags.isNotEmpty() -> (0.5 * tagIdfScore * specificity).coerceIn(0.0, 1.0)
                else -> 0.0
            }

            val candidateCategory = normalizeCategory(item.entity.category)
            val categoryBoost = if (
                targetCategory.isNotEmpty() &&
                targetCategory != "other" &&
                targetCategory == candidateCategory
            ) {
                W_CATEGORY
            } else {
                0.0
            }

            val collectionBoost = if (item.entity.id in sharedCollectionIds) W_COLLECTION else 0.0

            val timeDiffMs = abs(item.entity.capturedAt - target.capturedAt)
            val sessionBoost = if (timeDiffMs <= SESSION_WINDOW_MS) {
                W_SESSION * (1.0 - timeDiffMs.toDouble() / SESSION_WINDOW_MS.toDouble())
            } else {
                0.0
            }

            val totalScore = (W_FTS * ftsSignal) +
                (W_TAG_IDF * tagIdfScore) +
                categoryBoost +
                collectionBoost +
                sessionBoost

            if (totalScore >= MIN_HYBRID_SCORE) {
                scored.add(ScoredCandidate(entity = item.entity, score = totalScore))
            }
        }

        return scored
            .sortedWith(compareByDescending<ScoredCandidate> { it.score }.thenByDescending { it.entity.capturedAt })
            .take(limit)
            .map { it.entity }
    }

    private fun buildMatchTermSet(target: ScreenshotEntity, queryTerms: List<String>): Set<String> {
        val terms = LinkedHashSet<String>(queryTerms)
        // Ensure full normalized tag tokens / title / summary terms participate in overlap counting.
        for (tag in normalizeTags(target.tags)) {
            terms.addAll(tokenize(tag, minLength = 2))
        }
        terms.addAll(tokenize(target.title, minLength = 3))
        terms.addAll(tokenize(target.summary, minLength = 3))
        return terms
    }

    private fun tokenize(raw: String, minLength: Int): List<String> {
        if (raw.isBlank()) return emptyList()
        return NON_ALNUM_REGEX.replace(raw, " ")
            .trim()
            .split(WHITESPACE_REGEX)
            .asSequence()
            .map { it.lowercase(Locale.ROOT) }
            .filter { token ->
                token.length >= minLength &&
                    token !in STOPWORDS &&
                    token !in FTS_RESERVED_KEYWORDS
            }
            .toList()
    }

    private fun escapeFtsPhraseToken(token: String): String {
        val cleaned = token.replace("\"", "")
        return "\"$cleaned\""
    }

    private fun defaultIdf(corpusSize: Int): Double {
        val n = corpusSize.coerceAtLeast(1).toDouble()
        return ln((n + 1.0) / 2.0) + IDF_SMOOTHING
    }

    private fun maxPossibleIdf(corpusSize: Int): Double {
        val n = corpusSize.coerceAtLeast(1).toDouble()
        return ln((n + 1.0) / 2.0) + IDF_SMOOTHING
    }

    /**
     * Lightweight English suffix normalizer to align Kotlin term overlap counting
     * with SQLite FTS4/FTS5 Porter stemming (e.g. "meetings" <-> "meeting").
     */
    internal fun lightStem(token: String): String {
        if (token.length < 4) return token
        var s = when {
            token.endsWith("ies") && token.length > 4 -> return token.dropLast(3) + "y"
            (token.endsWith("ches") || token.endsWith("shes") ||
                token.endsWith("xes") || token.endsWith("zes") ||
                token.endsWith("ses")) && token.length > 4 -> token.dropLast(2)
            token.endsWith("s") &&
                !token.endsWith("ss") &&
                !token.endsWith("us") &&
                !token.endsWith("is") -> token.dropLast(1)
            else -> token
        }
        if (s.length > 5 && s.endsWith("ing")) {
            val base = s.dropLast(3)
            s = if (base.length >= 2 && base[base.length - 1] == base[base.length - 2]) {
                base.dropLast(1)
            } else {
                base
            }
        } else if (s.length > 4 && s.endsWith("ed")) {
            val base = s.dropLast(2)
            s = if (base.length >= 2 && base[base.length - 1] == base[base.length - 2]) {
                base.dropLast(1)
            } else {
                base
            }
        }
        return s
    }
}
