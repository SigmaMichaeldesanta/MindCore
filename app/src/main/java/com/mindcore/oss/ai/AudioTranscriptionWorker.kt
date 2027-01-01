package com.mindcore.oss.ai

import android.content.Context
import android.util.Base64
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
import com.mindcore.oss.ai.local.MapReduceSummarizer
import com.mindcore.oss.ai.local.TinyAsrEngine
import com.mindcore.oss.alarm.ReminderAlarmScheduler
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.model.TodoJsonHelper
import com.mindcore.oss.settings.AiSettingsStore
import com.mindcore.oss.settings.CustomCategoryPrefs
import com.mindcore.oss.settings.ModelAttributionPrefs
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Background WorkManager job for recorded WAV voice memos.
 *
 * Preferred workflow (when a local TinyASR model is downloaded):
 * Speech WAV -> TinyASR converts to text fully on-device -> transcript text is sent
 * to the configured Cloud AI model or local Summarizer LLM (never uploading raw audio).
 *
 * Fallback (when no TinyASR pack is downloaded):
 * Sends the WAV recording to the configured Cloud AI endpoint if enabled.
 */
class AudioTranscriptionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val screenshotId = inputData.getLong(KEY_SCREENSHOT_ID, -1L)
        val isUserInitiated = inputData.getBoolean(KEY_USER_INITIATED, false)
        if (screenshotId <= 0L) return Result.failure()

        val repo = MindCoreRepository.getInstance(applicationContext)
        val memo = repo.getScreenshotById(screenshotId) ?: return Result.failure()

        val audioFile = File(memo.filePath)
        if (!audioFile.exists() || audioFile.length() <= 44L) {
            repo.updateStatus(
                id = screenshotId,
                processingStatus = MindCoreRepository.STATUS_FAILED,
                errorMessage = "Recorded audio file is missing or empty."
            )
            return Result.failure()
        }

        val cloudConfig = AiSettingsStore(applicationContext).getConfig()
        val localPrefs = LocalModelPrefs.getInstance(applicationContext)
        val cloudEnabled = localPrefs.isCloudAiEnabled() && cloudConfig.isConfigured
        val localEnabled = localPrefs.isLocalAiEnabled()
        val asrModel = localPrefs.getSelectedAsrModel()
        val asrLanguageCode = localPrefs.getSelectedAsrLanguageCode()
        val hasLocalAsr = localEnabled && LocalModelSupport.isModelDownloaded(applicationContext, asrModel)
        val localLlmModel = localPrefs.getSelectedLlmModel()
        val hasLocalLlm = localEnabled && LocalModelSupport.isModelDownloaded(applicationContext, localLlmModel)

        if (hasLocalAsr) {
            return runLocalAsrPipeline(
                repo = repo,
                screenshotId = screenshotId,
                memoReminderDismissed = memo.isReminderDismissed,
                memoExistingOcr = memo.ocrText,
                audioFile = audioFile,
                asrModel = asrModel,
                asrLanguageCode = asrLanguageCode,
                cloudEnabled = cloudEnabled,
                cloudConfig = cloudConfig,
                hasLocalLlm = hasLocalLlm,
                localLlmModel = localLlmModel,
                isBackgroundTask = !isUserInitiated
            )
        }

        if (!cloudEnabled) {
            repo.updateStatus(
                id = screenshotId,
                processingStatus = MindCoreRepository.STATUS_FAILED,
                errorMessage = "Download a TinyASR model or configure Cloud AI in Settings > AI Models."
            )
            return Result.failure()
        }

        repo.updateStatus(screenshotId, MindCoreRepository.STATUS_PROCESSING, null)

        val audioBase64 = Base64.encodeToString(audioFile.readBytes(), Base64.NO_WRAP)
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

        val analysisResult = analyzer.analyzeAudio(
            audioFile = audioFile,
            audioBase64Wav = audioBase64,
            baseUrl = cloudConfig.baseUrl,
            existingCollections = existingCollections,
            existingTags = existingTags
        )

        return handleCloudAnalysisResult(
            repo = repo,
            screenshotId = screenshotId,
            memoReminderDismissed = memo.isReminderDismissed,
            fallbackTranscript = memo.ocrText,
            analysisResult = analysisResult,
            modelLabel = cloudConfig.selectedModelId.substringAfterLast('/').trim().ifBlank { "Cloud Model" }
        )
    }

    private suspend fun runLocalAsrPipeline(
        repo: MindCoreRepository,
        screenshotId: Long,
        memoReminderDismissed: Boolean,
        memoExistingOcr: String,
        audioFile: File,
        asrModel: com.mindcore.oss.ai.local.LocalModelSpec,
        asrLanguageCode: String,
        cloudEnabled: Boolean,
        cloudConfig: AiSettingsStore.AiConfig,
        hasLocalLlm: Boolean,
        localLlmModel: com.mindcore.oss.ai.local.LocalModelSpec,
        isBackgroundTask: Boolean = true
    ): Result {
        repo.updateStatus(screenshotId, MindCoreRepository.STATUS_PROCESSING, null)

        val asrResult = TinyAsrEngine.getInstance(applicationContext).transcribeWav(
            wavFile = audioFile,
            spec = asrModel,
            preferredLanguageCode = asrLanguageCode
        )

        val transcription = asrResult.getOrElse { error ->
            Log.e(TAG, "Local TinyASR transcription failed for #$screenshotId", error)
            repo.updateStatus(
                id = screenshotId,
                processingStatus = MindCoreRepository.STATUS_FAILED,
                errorMessage = "Local TinyASR failed: ${error.message ?: "unknown error"}"
            )
            return Result.failure()
        }

        val transcriptText = transcription.transcript.trim()
        val attributionBase = "TinyASR (${transcription.detectedLanguage})"

        // Persist verbatim local transcript immediately before summarization.
        repo.updateOcrResult(
            id = screenshotId,
            ocrText = transcriptText,
            processingTier = MindCoreRepository.TIER_OCR_ONLY,
            processingStatus = MindCoreRepository.STATUS_PROCESSING,
            errorMessage = null
        )

        if (transcriptText.isBlank()) {
            repo.updateAiEnrichment(
                id = screenshotId,
                title = "Voice Memo",
                summary = "No clear speech detected.",
                category = ScreenshotCategory.OTHER.wireValue,
                tags = "voice, audio",
                detectedDatetime = null,
                reminderSnippet = "",
                todoItemsJson = "",
                processingTier = MindCoreRepository.TIER_OCR_ONLY,
                processingStatus = MindCoreRepository.STATUS_COMPLETED,
                errorMessage = null
            )
            ModelAttributionPrefs.saveModelName(applicationContext, screenshotId, attributionBase)
            return Result.success()
        }

        // Send only transcribed text (never raw audio) to Cloud AI or local Summarizer LLM.
        if (cloudEnabled) {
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
            val cloudSummary = analyzer.analyzeTranscript(
                transcript = transcriptText,
                existingCollections = existingCollections,
                existingTags = existingTags
            )
            if (cloudSummary.isSuccess) {
                val cloudName = cloudConfig.selectedModelId.substringAfterLast('/').trim().ifBlank { "Cloud Model" }
                return handleCloudAnalysisResult(
                    repo = repo,
                    screenshotId = screenshotId,
                    memoReminderDismissed = memoReminderDismissed,
                    fallbackTranscript = transcriptText.ifBlank { memoExistingOcr },
                    analysisResult = cloudSummary,
                    modelLabel = "$cloudName · TinyASR"
                )
            }
            Log.w(TAG, "Cloud text summarization failed after TinyASR — trying local fallback: ${cloudSummary.exceptionOrNull()?.message}")
        }

        if (hasLocalLlm) {
            val summarizer = MapReduceSummarizer.getInstance(applicationContext)
            val localSummary = summarizer.summarizeMemorySuspend(
                memoryId = screenshotId,
                ocrTextProvider = { transcriptText },
                modelOverride = localLlmModel,
                persistToRepository = true,
                isBackgroundTask = isBackgroundTask
            )
            if (localSummary.isSuccess) {
                ModelAttributionPrefs.saveModelName(
                    applicationContext,
                    screenshotId,
                    "${localLlmModel.displayName} · TinyASR"
                )
                return Result.success()
            }
            Log.w(TAG, "Local LLM summarization failed after TinyASR: ${localSummary.exceptionOrNull()?.message}")
        }

        // Keep the local transcript saved and complete cleanly.
        val snippet = transcriptText.replace(Regex("\\s+"), " ").trim()
        repo.updateAiEnrichment(
            id = screenshotId,
            title = "Voice Memo",
            summary = snippet.take(SharedSummaryPrompt.MAX_SUMMARY_CHARS),
            category = ScreenshotCategory.OTHER.wireValue,
            tags = "voice, transcript, local-asr",
            detectedDatetime = null,
            reminderSnippet = "",
            todoItemsJson = "",
            processingTier = MindCoreRepository.TIER_OCR_ONLY,
            processingStatus = MindCoreRepository.STATUS_COMPLETED,
            errorMessage = null
        )
        ModelAttributionPrefs.saveModelName(applicationContext, screenshotId, attributionBase)
        return Result.success()
    }

    private suspend fun handleCloudAnalysisResult(
        repo: MindCoreRepository,
        screenshotId: Long,
        memoReminderDismissed: Boolean,
        fallbackTranscript: String,
        analysisResult: kotlin.Result<ScreenshotAnalysisResult>,
        modelLabel: String
    ): Result {
        return analysisResult.fold(
            onSuccess = { result ->
                val transcriptText = result.transcript?.takeIf { it.isNotBlank() }
                    ?: fallbackTranscript.ifBlank { result.summary }
                val todoJson = TodoJsonHelper.fromStrings(screenshotId, result.todoItems)

                repo.updateOcrResult(
                    id = screenshotId,
                    ocrText = transcriptText,
                    processingTier = MindCoreRepository.TIER_CLOUD_VERIFIED,
                    processingStatus = MindCoreRepository.STATUS_COMPLETED,
                    errorMessage = null
                )
                val finalDatetime = if (memoReminderDismissed) null else result.detectedDatetime
                val finalSnippet = if (memoReminderDismissed) "" else result.reminderSnippet.orEmpty()
                repo.updateAiEnrichment(
                    id = screenshotId,
                    title = result.title,
                    summary = result.summary,
                    category = result.rawCategory,
                    tags = result.tags.joinToString(", "),
                    detectedDatetime = finalDatetime,
                    reminderSnippet = finalSnippet,
                    todoItemsJson = todoJson,
                    processingTier = MindCoreRepository.TIER_CLOUD_VERIFIED,
                    processingStatus = MindCoreRepository.STATUS_COMPLETED,
                    errorMessage = null
                )
                ModelAttributionPrefs.saveModelName(applicationContext, screenshotId, modelLabel)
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
                    repo.updateStatus(
                        id = screenshotId,
                        processingStatus = MindCoreRepository.STATUS_FAILED,
                        errorMessage = "401 Unauthorized: Verify your API key in Settings > AI Models."
                    )
                    return@fold Result.failure()
                }
                val isTransient = error is IOException ||
                    (error is AiHttpException && (error.statusCode == 429 || error.statusCode >= 500))
                if (isTransient && runAttemptCount < MAX_ATTEMPTS - 1) {
                    repo.updateStatus(
                        id = screenshotId,
                        processingStatus = MindCoreRepository.STATUS_PENDING,
                        errorMessage = "Transient error, retrying (${error.message ?: "network"})"
                    )
                    Result.retry()
                } else {
                    repo.updateStatus(
                        id = screenshotId,
                        processingStatus = MindCoreRepository.STATUS_FAILED,
                        errorMessage = error.message ?: "Audio transcription failed."
                    )
                    Result.failure()
                }
            }
        )
    }

    companion object {
        private const val TAG = "AudioTranscriptionWkr"
        const val KEY_SCREENSHOT_ID = "screenshot_id"
        const val KEY_USER_INITIATED = "user_initiated"
        private const val MAX_ATTEMPTS = 3

        fun enqueue(
            context: Context,
            screenshotId: Long,
            isUserInitiated: Boolean = false
        ) {
            val appContext = context.applicationContext
            val localPrefs = LocalModelPrefs.getInstance(appContext)
            val asrModel = localPrefs.getSelectedAsrModel()
            val hasLocalAsr = localPrefs.isLocalAiEnabled() &&
                LocalModelSupport.isModelDownloaded(appContext, asrModel)

            val constraintsBuilder = Constraints.Builder()
            if (!hasLocalAsr) {
                constraintsBuilder.setRequiredNetworkType(NetworkType.CONNECTED)
            }

            val request = OneTimeWorkRequestBuilder<AudioTranscriptionWorker>()
                .setConstraints(constraintsBuilder.build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .setInputData(
                    workDataOf(
                        KEY_SCREENSHOT_ID to screenshotId,
                        KEY_USER_INITIATED to isUserInitiated
                    )
                )
                .addTag(ScreenshotAnalysisWorker.TAG_ANALYSIS)
                .build()

            WorkManager.getInstance(appContext).enqueueUniqueWork(
                "transcribe_audio_$screenshotId",
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
