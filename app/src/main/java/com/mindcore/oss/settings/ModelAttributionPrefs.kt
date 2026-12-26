package com.mindcore.oss.settings

import android.content.Context
import com.mindcore.oss.ai.local.LocalModelPrefs
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.data.db.ScreenshotEntity

/**
 * Lightweight SharedPreferences store recording which AI model (or local rule extractor)
 * analyzed each memory ID, keeping SQLite's `processing_tier: Int` column 100% unchanged.
 */
object ModelAttributionPrefs {
    private const val PREFS_NAME = "mindcore_model_attribution"
    private const val KEY_PREFIX = "model_"
    private const val CLOUD_SUFFIX = " (Cloud)"
    private const val LOCAL_SUFFIX = " (Local)"

    data class ModelAttribution(
        val label: String,
        val isCloud: Boolean
    )

    fun saveModelName(context: Context, memoryId: Long, modelName: String) {
        val clean = modelName.trim()
        if (memoryId <= 0L || clean.isEmpty()) return
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("$KEY_PREFIX$memoryId", clean)
            .apply()
    }

    fun getModelName(context: Context, memoryId: Long): String? {
        if (memoryId <= 0L) return null
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("$KEY_PREFIX$memoryId", null)
            ?.takeIf { it.isNotBlank() }
    }

    /**
     * Returns the exact recorded model label with ` (Cloud)` or ` (Local)` suffix plus
     * `isCloud` flag so the UI can show a matching cloud/device icon.
     */
    fun getModelAttribution(context: Context, entity: ScreenshotEntity?): ModelAttribution {
        if (entity == null) return ModelAttribution(label = "Local Model$LOCAL_SUFFIX", isCloud = false)
        val saved = getModelName(context, entity.id)?.trim()
        val isCloudTier = entity.processingTier == MindCoreRepository.TIER_CLOUD_VERIFIED
        val isLocalTier = entity.processingTier == 1

        if (isCloudTier) {
            val baseName = saved
                ?.takeIf { !it.equals("Cloud AI", ignoreCase = true) }
                ?: runCatching {
                    AiSettingsStore(context.applicationContext)
                        .getConfig()
                        .selectedModelId
                        .substringAfterLast('/')
                        .trim()
                }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: "Cloud Model"
            return ModelAttribution(
                label = withSuffix(baseName, CLOUD_SUFFIX),
                isCloud = true
            )
        }

        if (isLocalTier) {
            val baseName = saved
                ?.takeIf { !it.equals("Local AI", ignoreCase = true) }
                ?: runCatching {
                    LocalModelPrefs.getInstance(context.applicationContext)
                        .getSelectedLlmModel()
                        .displayName
                        .trim()
                }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: "Local Model"
            return ModelAttribution(
                label = withSuffix(baseName, LOCAL_SUFFIX),
                isCloud = false
            )
        }

        if (entity.processingTier == MindCoreRepository.TIER_HELD_SENSITIVE) {
            return ModelAttribution(label = "Held (Sensitive)", isCloud = false)
        }

        if (!saved.isNullOrBlank()) {
            val lower = saved.lowercase()
            val inferredCloud = lower.endsWith("(cloud)") || lower.contains("cloud")
            return ModelAttribution(
                label = if (inferredCloud) withSuffix(saved, CLOUD_SUFFIX) else saved,
                isCloud = inferredCloud
            )
        }

        val fallback = if (entity.category.equals("event_ticket", ignoreCase = true)) {
            "Rule Extractor$LOCAL_SUFFIX"
        } else {
            "OCR$LOCAL_SUFFIX"
        }
        return ModelAttribution(label = fallback, isCloud = false)
    }

    /**
     * Backward-compatible convenience wrapper returning `getModelAttribution(context, entity).label`.
     */
    fun getModelLabel(context: Context, entity: ScreenshotEntity?): String =
        getModelAttribution(context, entity).label

    private fun withSuffix(name: String, suffix: String): String {
        val trimmed = name.trim()
        return if (
            trimmed.endsWith(CLOUD_SUFFIX, ignoreCase = true) ||
            trimmed.endsWith(LOCAL_SUFFIX, ignoreCase = true)
        ) {
            trimmed
        } else {
            "$trimmed$suffix"
        }
    }
}
