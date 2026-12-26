package com.mindcore.oss.ai

import android.content.Context
import android.util.Base64
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.mindcore.oss.alarm.ReminderAlarmScheduler
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.model.TodoJsonHelper
import com.mindcore.oss.settings.AiSettingsStore
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Background WorkManager job that sends a recorded WAV voice memo to the configured
 * AI endpoint for verbatim transcription and structured MindCore memory extraction.
 */
class AudioTranscriptionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val screenshotId = inputData.getLong(KEY_SCREENSHOT_ID, -1L)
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

        val config = AiSettingsStore(applicationContext).getConfig()
        if (!config.isConfigured) {
            repo.updateStatus(
                id = screenshotId,
                processingStatus = MindCoreRepository.STATUS_FAILED,
                errorMessage = "AI model not configured. Check Settings > AI Models."
            )
            return Result.failure()
        }

        repo.updateStatus(screenshotId, MindCoreRepository.STATUS_PROCESSING, null)

        val audioBase64 = Base64.encodeToString(audioFile.readBytes(), Base64.NO_WRAP)
        val existingCollections = repo.getAllCollectionNames()
        val analyzer = OpenAiCompatibleAnalyzer(
            chatCompletionsUrl = config.chatCompletionsUrl,
            apiKey = config.apiKey,
            modelId = config.selectedModelId
        )

        val analysisResult = analyzer.analyzeAudio(
            audioFile = audioFile,
            audioBase64Wav = audioBase64,
            baseUrl = config.baseUrl,
            existingCollections = existingCollections
        )

        return analysisResult.fold(
            onSuccess = { result ->
                val transcriptText = result.transcript?.takeIf { it.isNotBlank() }
                    ?: result.summary.ifBlank { memo.ocrText }
                val todoJson = TodoJsonHelper.fromStrings(screenshotId, result.todoItems)

                repo.updateOcrResult(
                    id = screenshotId,
                    ocrText = transcriptText,
                    processingTier = MindCoreRepository.TIER_CLOUD_VERIFIED,
                    processingStatus = MindCoreRepository.STATUS_COMPLETED,
                    errorMessage = null
                )
                repo.updateAiEnrichment(
                    id = screenshotId,
                    title = result.title,
                    summary = result.summary,
                    category = result.category.wireValue,
                    tags = result.tags.joinToString(", "),
                    detectedDatetime = result.detectedDatetime,
                    reminderSnippet = result.reminderSnippet.orEmpty(),
                    todoItemsJson = todoJson,
                    processingTier = MindCoreRepository.TIER_CLOUD_VERIFIED,
                    processingStatus = MindCoreRepository.STATUS_COMPLETED,
                    errorMessage = null
                )
                if (!result.detectedDatetime.isNullOrBlank()) {
                    ReminderAlarmScheduler.scheduleIfUpcoming(
                        context = applicationContext,
                        screenshotId = screenshotId,
                        title = result.title,
                        snippet = result.reminderSnippet ?: result.summary,
                        isoDatetime = result.detectedDatetime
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
        const val KEY_SCREENSHOT_ID = "screenshot_id"
        private const val MAX_ATTEMPTS = 3

        fun enqueue(context: Context, screenshotId: Long) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<AudioTranscriptionWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .setInputData(workDataOf(KEY_SCREENSHOT_ID to screenshotId))
                .addTag(ScreenshotAnalysisWorker.TAG_ANALYSIS)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                "transcribe_audio_$screenshotId",
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
