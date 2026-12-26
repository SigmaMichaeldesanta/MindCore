package com.mindcore.oss.ai

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.settings.AiSettingsStore
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Text-only background worker triggered when a new collection is created.
 * Sends lightweight screenshot metadata in batches of up to 200 items (no images)
 * and inserts matched IDs into `collection_items` with `assigned_by = 'AI'`.
 */
class RetroactiveCollectionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val collectionId = inputData.getLong(KEY_COLLECTION_ID, -1L)
        if (collectionId <= 0L) return Result.failure()

        val repo = MindCoreRepository.getInstance(applicationContext)
        val collection = repo.getCollectionById(collectionId) ?: return Result.failure()

        val config = AiSettingsStore(applicationContext).getConfig()
        if (!config.isConfigured) return Result.failure()

        val analyzer: ScreenshotAiAnalyzer = OpenAiCompatibleAnalyzer(
            chatCompletionsUrl = config.chatCompletionsUrl,
            apiKey = config.apiKey,
            modelId = config.selectedModelId
        )

        var offset = 0
        while (true) {
            val batch = repo.getAnalyzedMetadataSummaries(limit = BATCH_SIZE, offset = offset)
            if (batch.isEmpty()) break

            val result = analyzer.classifyForNewCollection(
                collectionName = collection.name,
                collectionDescription = collection.description,
                candidates = batch
            )

            val matchedIds = result.getOrElse { error ->
                if (error is AiHttpException && error.statusCode == 401) {
                    return Result.failure()
                }
                val isTransient = error is IOException ||
                    (error is AiHttpException && (error.statusCode == 429 || error.statusCode >= 500))
                return if (isTransient && runAttemptCount < MAX_ATTEMPTS - 1) {
                    Result.retry()
                } else {
                    Result.failure()
                }
            }

            matchedIds.forEach { screenshotId ->
                repo.assignScreenshotToCollection(
                    collectionId = collectionId,
                    screenshotId = screenshotId,
                    assignedBy = MindCoreRepository.ASSIGNED_BY_AI
                )
            }

            offset += batch.size
            if (batch.size < BATCH_SIZE) break
        }

        return Result.success()
    }

    companion object {
        const val KEY_COLLECTION_ID = "collection_id"
        const val TAG_RETROACTIVE_SYNC = "mindcore_retroactive_collection_sync"
        private const val BATCH_SIZE = 200
        private const val MAX_ATTEMPTS = 3

        fun enqueue(context: Context, collectionId: Long) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<RetroactiveCollectionWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .setInputData(workDataOf(KEY_COLLECTION_ID to collectionId))
                .addTag(TAG_RETROACTIVE_SYNC)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                "retroactive_collection_$collectionId",
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
