package com.mindcore.oss.ai

import com.mindcore.oss.data.db.ScreenshotMetadataSummary

/**
 * Supported screenshot categories returned by vision analysis backends.
 */
enum class ScreenshotCategory(val wireValue: String) {
    SHOPPING("shopping"),
    RECEIPT_FINANCE("receipt_finance"),
    EVENT_TICKET("event_ticket"),
    ARTICLE_NOTE("article_note"),
    SOCIAL_MEDIA("social_media"),
    CHAT_MESSAGE("chat_message"),
    CODE_TECH("code_tech"),
    DOCUMENT_ID("document_id"),
    OTHER("other");

    companion object {
        fun fromWire(value: String?): ScreenshotCategory {
            val normalized = value?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.wireValue == normalized } ?: OTHER
        }
    }
}

/**
 * Structured analysis output returned by [ScreenshotAiAnalyzer.analyzeScreenshot].
 */
data class ScreenshotAnalysisResult(
    val title: String,
    val summary: String,
    val category: ScreenshotCategory,
    val tags: List<String>,
    val detectedDatetime: String?,
    val reminderSnippet: String?,
    val matchedCollections: List<String>,
    val todoItems: List<String> = emptyList(),
    val transcript: String? = null,
    val rawCategory: String = category.wireValue
)

/**
 * HTTP failure from an AI endpoint, preserving status code for retry vs. auth failure handling.
 */
class AiHttpException(
    val statusCode: Int,
    message: String
) : Exception(message)

/**
 * Abstraction for screenshot analysis and collection matching across cloud and local backends.
 */
interface ScreenshotAiAnalyzer {
    suspend fun analyzeScreenshot(
        compressedImageBase64: String,
        mimeType: String,
        ocrText: String,
        existingCollections: List<String>,
        sourcePackage: String?
    ): Result<ScreenshotAnalysisResult>

    suspend fun classifyForNewCollection(
        collectionName: String,
        collectionDescription: String,
        candidates: List<ScreenshotMetadataSummary>
    ): Result<List<Long>>
}
