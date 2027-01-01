package com.mindcore.oss.ai

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.mindcore.oss.ai.local.LocalModelPrefs
import com.mindcore.oss.ai.local.LocalModelSupport
import com.mindcore.oss.ai.local.LocalReadinessGate
import com.mindcore.oss.ai.local.MapReduceSummarizer
import com.mindcore.oss.ai.local.OptimizedLiteRtEngine
import com.mindcore.oss.alarm.ReminderAlarmScheduler
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.data.db.ScreenshotEntity
import com.mindcore.oss.model.TodoJsonHelper
import com.mindcore.oss.ocr.TicketReminderExtractor
import com.mindcore.oss.settings.AiSettingsStore
import com.mindcore.oss.settings.CustomCategoryPrefs
import com.mindcore.oss.settings.ModelAttributionPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Background WorkManager job for captured screenshots.
 *
 * Priority workflow:
 * 1. Cloud AI first (when configured in Settings -> AI Models Cloud).
 * 2. Automatic Local LiteRT-LM fallback (when Cloud is unconfigured or unavailable and a local
 *    model is downloaded). Never throws a "Cloud not configured" error when a local model exists.
 * 3. Both Cloud and Local use the shared predetermined JSON prompt ([SharedSummaryPrompt]).
 */
class ScreenshotAnalysisWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val screenshotId = inputData.getLong(KEY_SCREENSHOT_ID, -1L)
        if (screenshotId <= 0L) return Result.failure()

        val repo = MindCoreRepository.getInstance(applicationContext)
        val screenshot = repo.getScreenshotById(screenshotId) ?: return Result.failure()

        val cloudConfig = AiSettingsStore(applicationContext).getConfig()
        val localPrefs = LocalModelPrefs.getInstance(applicationContext)
        val cloudEnabled = localPrefs.isCloudAiEnabled()
        val localEnabled = localPrefs.isLocalAiEnabled()
        val localModel = localPrefs.getSelectedLlmModel()
        val hasLocalModel = localEnabled && LocalModelSupport.isModelDownloaded(applicationContext, localModel)

        if (!cloudEnabled || !cloudConfig.isConfigured) {
            if (hasLocalModel) {
                Log.d(TAG, "Cloud AI unavailable/disabled — evaluating local readiness for screenshot #$screenshotId (${localModel.displayName})")
                return runLocalFallback(repo, screenshotId, screenshot, localModel)
            }
            val savedTicket = persistRuleBasedTicketFallback(repo, screenshotId, screenshot)
            val msg = if (!cloudEnabled && !localEnabled) {
                "Both Cloud and Local AI are turned off in Settings."
            } else {
                "No AI model available. Enable Cloud AI or download a Local model in Settings."
            }
            repo.updateStatus(
                id = screenshotId,
                processingStatus = if (savedTicket) MindCoreRepository.STATUS_COMPLETED else MindCoreRepository.STATUS_FAILED,
                errorMessage = if (savedTicket) null else msg
            )
            return if (savedTicket) Result.success() else Result.failure()
        }

        repo.updateStatus(screenshotId, MindCoreRepository.STATUS_PROCESSING, null)

        val compressed = ImageCompressor.compressForUpload(screenshot.filePath)
        if (compressed == null) {
            if (hasLocalModel && screenshot.ocrText.isNotBlank()) {
                return runLocalFallback(repo, screenshotId, screenshot, localModel)
            }
            repo.updateStatus(
                id = screenshotId,
                processingStatus = MindCoreRepository.STATUS_FAILED,
                errorMessage = "Could not load screenshot image from storage."
            )
            return Result.failure()
        }

        val existingCollections = repo.getAllCollectionNames()
        val existingTags = runCatching {
            repo.getTopCanonicalTags(limit = 25)
        }.getOrDefault(emptyList())
        val customCategories = runCatching {
            CustomCategoryPrefs.getCustomCategories(applicationContext)
        }.getOrDefault(emptyList())
        val analyzer = OpenAiCompatibleAnalyzer(
            chatCompletionsUrl = cloudConfig.chatCompletionsUrl,
            apiKey = cloudConfig.apiKey,
            modelId = cloudConfig.selectedModelId,
            customCategories = customCategories
        )

        val analysisResult = analyzer.analyzeScreenshot(
            compressedImageBase64 = compressed.base64,
            mimeType = compressed.mimeType,
            ocrText = screenshot.ocrText,
            existingCollections = existingCollections,
            sourcePackage = screenshot.sourcePackage,
            existingTags = existingTags
        )

        return analysisResult.fold(
            onSuccess = { result ->
                val localTicket = TicketReminderExtractor.extract(screenshot.ocrText)
                val finalCategory = if (
                    result.rawCategory == ScreenshotCategory.OTHER.wireValue &&
                    localTicket.category != null
                ) {
                    localTicket.category.wireValue
                } else {
                    result.rawCategory
                }
                val finalDatetime = if (screenshot.isReminderDismissed) {
                    null
                } else {
                    result.detectedDatetime?.takeIf { it.isNotBlank() }
                        ?: localTicket.detectedDatetime
                }
                val finalSnippet = if (screenshot.isReminderDismissed) {
                    ""
                } else {
                    result.reminderSnippet.orEmpty().ifBlank {
                        localTicket.reminderSnippet.orEmpty()
                    }
                }
                val finalTags = (result.tags + localTicket.tags).distinct().take(5)
                val todoJson = TodoJsonHelper.fromStrings(screenshotId, result.todoItems)
                    .ifBlank { screenshot.todoItemsJson }
                repo.updateAiEnrichment(
                    id = screenshotId,
                    title = result.title,
                    summary = result.summary,
                    category = finalCategory,
                    tags = finalTags.joinToString(", "),
                    detectedDatetime = finalDatetime,
                    reminderSnippet = finalSnippet,
                    todoItemsJson = todoJson,
                    processingTier = MindCoreRepository.TIER_CLOUD_VERIFIED,
                    processingStatus = MindCoreRepository.STATUS_COMPLETED,
                    errorMessage = null
                )
                ModelAttributionPrefs.saveModelName(
                    applicationContext,
                    screenshotId,
                    cloudConfig.selectedModelId.substringAfterLast('/').trim().ifBlank { "Cloud Model" }
                )
                if (!finalDatetime.isNullOrBlank()) {
                    ReminderAlarmScheduler.scheduleIfUpcoming(
                        context = applicationContext,
                        screenshotId = screenshotId,
                        title = result.title,
                        snippet = finalSnippet.ifBlank { result.summary },
                        isoDatetime = finalDatetime
                    )
                }
                if (result.matchedCollections.isNotEmpty()) {
                    repo.assignScreenshotToCollectionsByName(
                        screenshotId = screenshotId,
                        collectionNames = result.matchedCollections,
                        assignedBy = MindCoreRepository.ASSIGNED_BY_AI
                    )
                }
                Result.success()
            },
            onFailure = { error ->
                if (error is AiHttpException && error.statusCode == 401) {
                    if (hasLocalModel && screenshot.ocrText.isNotBlank()) {
                        Log.w(TAG, "Cloud returned 401 — falling back to local ${localModel.displayName}")
                        return@fold runLocalFallback(repo, screenshotId, screenshot, localModel)
                    }
                    repo.updateStatus(
                        id = screenshotId,
                        processingStatus = MindCoreRepository.STATUS_FAILED,
                        errorMessage = "401 Unauthorized: Verify your API key in Settings > AI Models."
                    )
                    return@fold Result.failure()
                }

                val isTransient = error is IOException ||
                    (error is AiHttpException && (error.statusCode == 429 || error.statusCode >= 500))

                if (isTransient && runAttemptCount < MAX_ATTEMPTS - 1 && !hasLocalModel) {
                    repo.updateStatus(
                        id = screenshotId,
                        processingStatus = MindCoreRepository.STATUS_PENDING,
                        errorMessage = "Transient error, retrying (${error.message ?: "network"})"
                    )
                    Result.retry()
                } else if (hasLocalModel && screenshot.ocrText.isNotBlank()) {
                    Log.w(TAG, "Cloud analysis failed (${error.message}) — falling back to local ${localModel.displayName}")
                    runLocalFallback(repo, screenshotId, screenshot, localModel)
                } else {
                    repo.updateStatus(
                        id = screenshotId,
                        processingStatus = MindCoreRepository.STATUS_FAILED,
                        errorMessage = error.message ?: "Cloud AI analysis failed."
                    )
                    Result.failure()
                }
            }
        )
    }

    private suspend fun runLocalFallback(
        repo: MindCoreRepository,
        screenshotId: Long,
        screenshot: ScreenshotEntity,
        localModel: com.mindcore.oss.ai.local.LocalModelSpec
    ): Result {
        if (screenshot.ocrText.isBlank()) {
            repo.updateStatus(
                id = screenshotId,
                processingStatus = MindCoreRepository.STATUS_FAILED,
                errorMessage = "No readable OCR text found for local summarization."
            )
            return Result.failure()
        }

        val deferralCount = inputData.getInt(KEY_DEFERRAL_COUNT, 0)

        // Smart RAM + CPU/thermal/media gate: defer background summarization when the phone is busy
        val readiness = LocalReadinessGate.check(applicationContext, localModel)
        if (!readiness.ready) {
            val waitMsg = "Queued for idle time (${readiness.reason ?: "busy"})"
            repo.updateStatus(
                id = screenshotId,
                processingStatus = MindCoreRepository.STATUS_PENDING,
                errorMessage = waitMsg
            )
            if (deferralCount < MAX_IDLE_DEFERRALS) {
                val delaySec = deferredDelaySeconds(deferralCount)
                Log.d(TAG, "Deferring screenshot #$screenshotId (#${deferralCount + 1}) for ${delaySec}s: $waitMsg")
                enqueueDeferred(applicationContext, screenshotId, deferralCount + 1, delaySec)
                return Result.success()
            }
            Log.w(TAG, "Max idle deferrals ($MAX_IDLE_DEFERRALS) reached for #$screenshotId — keeping PENDING until manual retry")
            return Result.success()
        }

        repo.updateStatus(screenshotId, MindCoreRepository.STATUS_PROCESSING, null)
        val summarizer = MapReduceSummarizer.getInstance(applicationContext)
        val result = summarizer.summarizeMemorySuspend(
            memoryId = screenshotId,
            ocrTextProvider = { screenshot.ocrText },
            modelOverride = localModel,
            persistToRepository = true,
            isBackgroundTask = true
        )

        return result.fold(
            onSuccess = {
                Log.d(TAG, "Local fallback completed for screenshot #$screenshotId")
                Result.success()
            },
            onFailure = { err ->
                if (err is OptimizedLiteRtEngine.BackgroundPreemptedException) {
                    val waitMsg = "Paused for foreground activity (${err.reason})"
                    repo.updateStatus(
                        id = screenshotId,
                        processingStatus = MindCoreRepository.STATUS_PENDING,
                        errorMessage = waitMsg
                    )
                    if (deferralCount < MAX_IDLE_DEFERRALS) {
                        val delaySec = deferredDelaySeconds(deferralCount)
                        Log.i(TAG, "Preempted screenshot #$screenshotId (#${deferralCount + 1}) — retrying in ${delaySec}s: $waitMsg")
                        enqueueDeferred(applicationContext, screenshotId, deferralCount + 1, delaySec)
                    } else {
                        Log.w(TAG, "Max idle deferrals reached after preemption for #$screenshotId — keeping PENDING")
                    }
                    return@fold Result.success()
                }
                Log.e(TAG, "Local fallback failed for screenshot #$screenshotId", err)
                val savedTicket = persistRuleBasedTicketFallback(repo, screenshotId, screenshot)
                if (savedTicket) {
                    Log.i(TAG, "Recovered ticket/reminder via local rule-based extractor for screenshot #$screenshotId")
                    Result.success()
                } else {
                    repo.updateStatus(
                        id = screenshotId,
                        processingStatus = MindCoreRepository.STATUS_FAILED,
                        errorMessage = err.message ?: "Local AI summarization failed."
                    )
                    Result.failure()
                }
            }
        )
    }

    private fun persistRuleBasedTicketFallback(
        repo: MindCoreRepository,
        screenshotId: Long,
        screenshot: ScreenshotEntity
    ): Boolean {
        val extracted = TicketReminderExtractor.extract(screenshot.ocrText)
        if (!extracted.hasUsefulMetadata) return false

        val mergedTitle = extracted.suggestedTitle
            ?: screenshot.title.ifBlank { "Upcoming Reminder" }
        val mergedCategory = extracted.category?.wireValue
            ?: screenshot.category.ifBlank { "other" }
        val mergedDatetime = if (screenshot.isReminderDismissed) {
            null
        } else {
            screenshot.detectedDatetime?.takeIf { it.isNotBlank() }
                ?: extracted.detectedDatetime
        }
        val mergedSnippet = if (screenshot.isReminderDismissed) {
            ""
        } else {
            extracted.reminderSnippet.orEmpty().ifBlank {
                screenshot.reminderSnippet
            }
        }
        val mergedSummary = screenshot.summary.ifBlank {
            mergedSnippet.ifBlank { screenshot.ocrText.lineSequence().take(3).joinToString(" ").take(140) }
        }
        val mergedTags = (screenshot.tagList() + extracted.tags).distinct().take(5).joinToString(", ")

        repo.updateAiEnrichment(
            id = screenshotId,
            title = mergedTitle,
            summary = mergedSummary,
            category = mergedCategory,
            tags = mergedTags,
            detectedDatetime = mergedDatetime,
            reminderSnippet = mergedSnippet,
            todoItemsJson = screenshot.todoItemsJson,
            processingTier = MindCoreRepository.TIER_OCR_ONLY,
            processingStatus = MindCoreRepository.STATUS_COMPLETED,
            errorMessage = null
        )
        ModelAttributionPrefs.saveModelName(applicationContext, screenshotId, "Rule Extractor")
        if (!mergedDatetime.isNullOrBlank()) {
            ReminderAlarmScheduler.scheduleIfUpcoming(
                context = applicationContext,
                screenshotId = screenshotId,
                title = mergedTitle,
                snippet = mergedSnippet.ifBlank { mergedSummary },
                isoDatetime = mergedDatetime
            )
        }
        return true
    }

    companion object {
        private const val TAG = "ScreenshotAnalysisWkr"
        const val KEY_SCREENSHOT_ID = "screenshot_id"
        const val KEY_DEFERRAL_COUNT = "deferral_count"
        const val TAG_ANALYSIS = "mindcore_screenshot_analysis"
        private const val MAX_ATTEMPTS = 3
        private const val MAX_IDLE_DEFERRALS = 12
        private const val LOW_RAM_CAPTURE_GRACE_SECONDS = 15L
        private const val STANDARD_RAM_CAPTURE_GRACE_SECONDS = 10L
        private val triggerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private fun deferredDelaySeconds(deferralCount: Int): Long = when {
            deferralCount <= 0 -> 30L
            deferralCount == 1 -> 60L
            else -> 120L
        }

        fun enqueue(context: Context, screenshotId: Long) {
            val appContext = context.applicationContext
            val localPrefs = LocalModelPrefs.getInstance(appContext)
            val cloudConfigured = localPrefs.isCloudAiEnabled() &&
                AiSettingsStore(appContext).getConfig().isConfigured
            val localModel = localPrefs.getSelectedLlmModel()
            val hasLocalModel = localPrefs.isLocalAiEnabled() &&
                LocalModelSupport.isModelDownloaded(appContext, localModel)
            val localOnly = !cloudConfigured && hasLocalModel
            val graceSeconds = when {
                !localOnly -> 0L
                LocalReadinessGate.isLowRamDevice(appContext) -> LOW_RAM_CAPTURE_GRACE_SECONDS
                else -> STANDARD_RAM_CAPTURE_GRACE_SECONDS
            }

            // Only require network when Cloud is configured and no local fallback is available.
            val constraintsBuilder = Constraints.Builder()
            if (cloudConfigured && !hasLocalModel) {
                constraintsBuilder.setRequiredNetworkType(NetworkType.CONNECTED)
            }

            val builder = OneTimeWorkRequestBuilder<ScreenshotAnalysisWorker>()
                .setConstraints(constraintsBuilder.build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .setInputData(
                    workDataOf(
                        KEY_SCREENSHOT_ID to screenshotId,
                        KEY_DEFERRAL_COUNT to 0
                    )
                )
                .addTag(TAG_ANALYSIS)

            if (graceSeconds > 0L) {
                // Grace period lets rapid app-switching (e.g., screenshot -> YouTube / game)
                // settle before loading 1+ GB of local model weights on any RAM tier.
                builder.setInitialDelay(graceSeconds, TimeUnit.SECONDS)
                Log.d(TAG, "Scheduled local analysis for #$screenshotId with ${graceSeconds}s grace delay")
            }

            WorkManager.getInstance(appContext).enqueueUniqueWork(
                "analyze_screenshot_$screenshotId",
                ExistingWorkPolicy.REPLACE,
                builder.build()
            )
        }

        private fun enqueueDeferred(
            context: Context,
            screenshotId: Long,
            nextDeferralCount: Int,
            delaySeconds: Long
        ) {
            val request = OneTimeWorkRequestBuilder<ScreenshotAnalysisWorker>()
                .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiresBatteryNotLow(true)
                        .build()
                )
                .setInputData(
                    workDataOf(
                        KEY_SCREENSHOT_ID to screenshotId,
                        KEY_DEFERRAL_COUNT to nextDeferralCount
                    )
                )
                .addTag(TAG_ANALYSIS)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                "analyze_screenshot_$screenshotId",
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun retryScreenshot(context: Context, screenshotId: Long) {
            val appContext = context.applicationContext
            triggerScope.launch {
                val repo = MindCoreRepository.getInstance(appContext)
                repo.updateStatus(screenshotId, MindCoreRepository.STATUS_PENDING, null)
                enqueue(appContext, screenshotId)
            }
        }

        fun retryAllFailed(context: Context) {
            val appContext = context.applicationContext
            triggerScope.launch {
                val repo = MindCoreRepository.getInstance(appContext)
                val failed = repo.getScreenshotsByStatus(MindCoreRepository.STATUS_FAILED)
                failed.forEach { item ->
                    repo.updateStatus(item.id, MindCoreRepository.STATUS_PENDING, null)
                    enqueue(appContext, item.id)
                }
            }
        }

        fun analyzeAnyway(context: Context, screenshotId: Long) {
            val appContext = context.applicationContext
            triggerScope.launch {
                val repo = MindCoreRepository.getInstance(appContext)
                repo.updateProcessingState(
                    id = screenshotId,
                    processingTier = MindCoreRepository.TIER_OCR_ONLY,
                    processingStatus = MindCoreRepository.STATUS_PENDING,
                    errorMessage = null
                )
                enqueue(appContext, screenshotId)
            }
        }
    }
}
