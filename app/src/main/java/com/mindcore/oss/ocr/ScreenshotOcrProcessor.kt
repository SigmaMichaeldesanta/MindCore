package com.mindcore.oss.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.mindcore.oss.ai.ScreenshotAnalysisWorker
import com.mindcore.oss.alarm.ReminderAlarmScheduler
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.model.TodoJsonHelper
import com.mindcore.oss.settings.AiSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Runs immediate on-device ML Kit Text Recognition v2 on newly captured screenshots:
 * 1. Loads an in-memory bitmap copy without altering the original file on disk.
 * 2. Crops top 5% and bottom 5% to strip status/navigation bar chrome.
 * 3. Extracts copyable OCR text and inserts into SQLite + FTS5.
 * 4. Applies optional sensitive content check (OTP / 16-digit card / CVV / PIN) and either
 *    holds the screenshot at tier -1 or enqueues [ScreenshotAnalysisWorker].
 */
object ScreenshotOcrProcessor {
    private const val CROP_FRACTION = 0.05f
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun processCapturedFile(
        context: Context,
        filePath: String,
        sourcePackage: String? = null
    ) {
        val appContext = context.applicationContext
        ioScope.launch {
            runCatching {
                processCapturedFileSuspend(appContext, filePath, sourcePackage)
            }
        }
    }

    suspend fun processCapturedFileSuspend(
        context: Context,
        filePath: String,
        sourcePackage: String? = null
    ): Long {
        val appContext = context.applicationContext
        val ocrText = extractOcrText(filePath)
        val holdSensitive = AiSettingsStore(appContext).isHoldSensitiveScreenshots()
        val isSensitive = holdSensitive && SensitiveContentDetector.containsSensitiveContent(ocrText)

        val repo = MindCoreRepository.getInstance(appContext)
        val tier = if (isSensitive) {
            MindCoreRepository.TIER_HELD_SENSITIVE
        } else {
            MindCoreRepository.TIER_OCR_ONLY
        }
        val status = if (isSensitive) {
            MindCoreRepository.STATUS_COMPLETED
        } else {
            MindCoreRepository.STATUS_PENDING
        }

        val extractedTicket = TicketReminderExtractor.extract(ocrText)
        val fallbackTitle = extractedTicket.suggestedTitle
            ?: ocrText.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotEmpty() }
                ?.take(60)
            ?: "Captured Screenshot"

        val localTodos = extractLocalChecklistIfExplicit(ocrText)
        val localTodoJson = TodoJsonHelper.fromStrings(0L, localTodos)
        val screenshotId = repo.insertScreenshot(
            filePath = filePath,
            capturedAt = System.currentTimeMillis(),
            sourcePackage = sourcePackage,
            processingTier = tier,
            processingStatus = status,
            ocrText = ocrText,
            title = fallbackTitle,
            summary = if (extractedTicket.isTicketOrEvent) extractedTicket.reminderSnippet.orEmpty() else "",
            category = extractedTicket.category?.wireValue ?: "other",
            tags = extractedTicket.tags.joinToString(", "),
            detectedDatetime = extractedTicket.detectedDatetime,
            reminderSnippet = extractedTicket.reminderSnippet.orEmpty(),
            todoItemsJson = localTodoJson
        )

        if (!isSensitive && screenshotId > 0L) {
            if (!extractedTicket.detectedDatetime.isNullOrBlank()) {
                ReminderAlarmScheduler.scheduleIfUpcoming(
                    context = appContext,
                    screenshotId = screenshotId,
                    title = fallbackTitle,
                    snippet = extractedTicket.reminderSnippet ?: fallbackTitle,
                    isoDatetime = extractedTicket.detectedDatetime
                )
            }
            ScreenshotAnalysisWorker.enqueue(appContext, screenshotId)
        }
        return screenshotId
    }

    internal fun extractLocalChecklistIfExplicit(ocrText: String): List<String> {
        val rawLines = ocrText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (rawLines.isEmpty()) return emptyList()

        val firstFew = rawLines.take(3).joinToString(" ").lowercase()
        val hasListHeading = firstFew.contains("shopping list") ||
            firstFew.contains("grocery") ||
            firstFew.contains("groceries") ||
            firstFew.contains("to-do") ||
            firstFew.contains("to do") ||
            firstFew.contains("todo") ||
            firstFew.contains("checklist") ||
            firstFew.contains("tasks")

        val checkboxPrefixRegex = Regex("^(\\[\\s*[xX]?\\s*]|☐|☑|✅|-\\s+|\\*\\s+|•\\s+|\\d+[.)]\\s+)(.+)$")
        val parsed = buildList {
            for ((index, line) in rawLines.withIndex()) {
                val m = checkboxPrefixRegex.matchEntire(line)
                if (m != null) {
                    val item = m.groupValues[2].trim()
                    if (item.length in 2..80 && !contains(item)) add(item)
                } else if (hasListHeading && index > 0 && line.length in 2..60 && !line.endsWith(":")) {
                    val clean = line.trim()
                    if (!contains(clean)) add(clean)
                }
            }
        }
        return if (hasListHeading || parsed.size >= 2) parsed else emptyList()
    }

    /**
     * Re-runs 5%-cropped ML Kit v2 OCR for an existing or legacy/unprocessed screenshot,
     * ensures a SQLite row exists with `TIER_OCR_ONLY` + `STATUS_PENDING`, enqueues
     * [ScreenshotAnalysisWorker], and invokes [onEnqueued] on the main thread.
     */
    fun reprocessForCloud(
        context: Context,
        screenshotId: Long?,
        filePath: String,
        onEnqueued: ((Long) -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        ioScope.launch {
            val repo = MindCoreRepository.getInstance(appContext)
            val existing = when {
                screenshotId != null && screenshotId > 0L -> repo.getScreenshotById(screenshotId)
                filePath.isNotBlank() -> repo.getScreenshotByFilePath(filePath)
                else -> null
            }

            val resolvedPath = existing?.filePath?.takeIf { it.isNotBlank() } ?: filePath
            val extractedOcr = if (resolvedPath.isNotBlank()) extractOcrText(resolvedPath) else ""
            val finalOcr = extractedOcr.ifBlank { existing?.ocrText.orEmpty() }

            val extractedTicket = TicketReminderExtractor.extract(finalOcr)
            val targetId = if (existing != null) {
                repo.updateOcrResult(
                    id = existing.id,
                    ocrText = finalOcr,
                    processingTier = MindCoreRepository.TIER_OCR_ONLY,
                    processingStatus = MindCoreRepository.STATUS_PENDING,
                    errorMessage = null
                )
                if (extractedTicket.hasUsefulMetadata) {
                    val mergedTitle = if (existing.title.isBlank() || existing.title == "Captured Screenshot") {
                        extractedTicket.suggestedTitle ?: existing.title
                    } else {
                        existing.title
                    }
                    val mergedCategory = if (existing.category.isBlank() || existing.category == "other") {
                        extractedTicket.category?.wireValue ?: existing.category
                    } else {
                        existing.category
                    }
                    val mergedDatetime = if (existing.isReminderDismissed) {
                        null
                    } else {
                        existing.detectedDatetime?.takeIf { it.isNotBlank() }
                            ?: extractedTicket.detectedDatetime
                    }
                    val mergedSnippet = if (existing.isReminderDismissed) {
                        ""
                    } else {
                        existing.reminderSnippet.ifBlank {
                            extractedTicket.reminderSnippet.orEmpty()
                        }
                    }
                    val mergedTags = existing.tags.ifBlank {
                        extractedTicket.tags.joinToString(", ")
                    }
                    repo.updateAiEnrichment(
                        id = existing.id,
                        title = mergedTitle,
                        summary = existing.summary.ifBlank { mergedSnippet },
                        category = mergedCategory,
                        tags = mergedTags,
                        detectedDatetime = mergedDatetime,
                        reminderSnippet = mergedSnippet,
                        todoItemsJson = existing.todoItemsJson,
                        processingTier = MindCoreRepository.TIER_OCR_ONLY,
                        processingStatus = MindCoreRepository.STATUS_PENDING,
                        errorMessage = null
                    )
                    if (!mergedDatetime.isNullOrBlank()) {
                        ReminderAlarmScheduler.scheduleIfUpcoming(
                            context = appContext,
                            screenshotId = existing.id,
                            title = mergedTitle,
                            snippet = mergedSnippet.ifBlank { mergedTitle },
                            isoDatetime = mergedDatetime
                        )
                    }
                }
                existing.id
            } else {
                if (resolvedPath.isBlank()) return@launch
                val fallbackTitle = extractedTicket.suggestedTitle
                    ?: finalOcr.lineSequence()
                        .map { it.trim() }
                        .firstOrNull { it.isNotEmpty() }
                        ?.take(60)
                    ?: "Captured Screenshot"

                val newId = repo.insertScreenshot(
                    filePath = resolvedPath,
                    capturedAt = System.currentTimeMillis(),
                    sourcePackage = null,
                    processingTier = MindCoreRepository.TIER_OCR_ONLY,
                    processingStatus = MindCoreRepository.STATUS_PENDING,
                    ocrText = finalOcr,
                    title = fallbackTitle,
                    summary = if (extractedTicket.isTicketOrEvent) extractedTicket.reminderSnippet.orEmpty() else "",
                    category = extractedTicket.category?.wireValue ?: "other",
                    tags = extractedTicket.tags.joinToString(", "),
                    detectedDatetime = extractedTicket.detectedDatetime,
                    reminderSnippet = extractedTicket.reminderSnippet.orEmpty()
                )
                if (newId > 0L && !extractedTicket.detectedDatetime.isNullOrBlank()) {
                    ReminderAlarmScheduler.scheduleIfUpcoming(
                        context = appContext,
                        screenshotId = newId,
                        title = fallbackTitle,
                        snippet = extractedTicket.reminderSnippet ?: fallbackTitle,
                        isoDatetime = extractedTicket.detectedDatetime
                    )
                }
                newId
            }

            if (targetId > 0L) {
                ScreenshotAnalysisWorker.enqueue(appContext, targetId)
                if (onEnqueued != null) {
                    mainHandler.post { onEnqueued(targetId) }
                }
            }
        }
    }

    private suspend fun extractOcrText(filePath: String): String {
        val original = BitmapFactory.decodeFile(filePath) ?: return ""
        var cropped: Bitmap? = null
        return try {
            val cropTop = (original.height * CROP_FRACTION).toInt()
            val cropBottom = (original.height * CROP_FRACTION).toInt()
            val croppedHeight = original.height - cropTop - cropBottom
            val targetBitmap = if (croppedHeight > 0 && original.width > 0) {
                Bitmap.createBitmap(original, 0, cropTop, original.width, croppedHeight)
                    .also { cropped = it }
            } else {
                original
            }

            recognizeText(targetBitmap).trim()
        } catch (_: Throwable) {
            ""
        } finally {
            if (cropped != null && cropped !== original) {
                cropped?.recycle()
            }
            original.recycle()
        }
    }

    private suspend fun recognizeText(bitmap: Bitmap): String {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val image = InputImage.fromBitmap(bitmap, 0)
        return try {
            suspendCancellableCoroutine { cont ->
                recognizer.process(image)
                    .addOnSuccessListener { visionText ->
                        if (cont.isActive) cont.resume(visionText.text)
                    }
                    .addOnFailureListener { error ->
                        if (cont.isActive) cont.resumeWithException(error)
                    }
            }
        } finally {
            recognizer.close()
        }
    }
}
