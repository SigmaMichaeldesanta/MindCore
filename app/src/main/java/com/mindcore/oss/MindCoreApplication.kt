package com.mindcore.oss

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Bundle
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import com.google.android.material.color.DynamicColors
import com.mindcore.oss.alarm.ReminderAlarmScheduler
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.ocr.TicketReminderExtractor
import com.mindcore.oss.settings.ThemePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.WeakHashMap

class MindCoreApplication : Application(), ImageLoaderFactory {

    private val activityMaterialYouState = WeakHashMap<Activity, Boolean>()
    private val startupIoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        ThemePreferences.applySavedTheme(this)
        runTicketBackfillAndRescheduleAlarms()

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
                val useDynamic = ThemePreferences.isMaterialYouEnabled(activity) &&
                    DynamicColors.isDynamicColorAvailable()
                activityMaterialYouState[activity] = useDynamic
                if (useDynamic) {
                    DynamicColors.applyToActivityIfAvailable(activity)
                    activity.theme.applyStyle(R.style.ThemeOverlay_MindCore_MaterialYou, true)
                }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit

            override fun onActivityResumed(activity: Activity) {
                val expected = ThemePreferences.isMaterialYouEnabled(activity) &&
                    DynamicColors.isDynamicColorAvailable()
                val applied = activityMaterialYouState[activity]
                if (applied != null && applied != expected) {
                    activityMaterialYouState[activity] = expected
                    activity.recreate()
                }
            }

            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) {
                activityMaterialYouState.remove(activity)
            }
        })
    }

    private fun runTicketBackfillAndRescheduleAlarms() {
        val appCtx = applicationContext
        startupIoScope.launch {
            // Defer heavy DB backfill & alarm rescheduling until after initial frame renders
            delay(2500L)
            runCatching {
                val repo = MindCoreRepository.getInstance(appCtx)
                val all = repo.getAllScreenshots()
                for (entity in all) {
                    val needsTicketCheck = entity.ocrText.isNotBlank() &&
                        (entity.detectedDatetime.isNullOrBlank() ||
                            entity.category.isBlank() ||
                            entity.category == "other" ||
                            entity.reminderSnippet.isBlank())
                    if (!needsTicketCheck) continue

                    val extracted = TicketReminderExtractor.extract(entity.ocrText)
                    if (!extracted.hasUsefulMetadata) continue

                    val mergedTitle = if (
                        extracted.isTicketOrEvent &&
                        !extracted.suggestedTitle.isNullOrBlank() &&
                        (entity.title.isBlank() ||
                            entity.title == "Captured Screenshot" ||
                            entity.processingStatus == MindCoreRepository.STATUS_FAILED)
                    ) {
                        extracted.suggestedTitle
                    } else {
                        entity.title
                    }
                    val mergedCategory = if (entity.category.isBlank() || entity.category == "other") {
                        extracted.category?.wireValue ?: entity.category
                    } else {
                        entity.category
                    }
                    val mergedDatetime = entity.detectedDatetime?.takeIf { it.isNotBlank() }
                        ?: extracted.detectedDatetime
                    val mergedSnippet = entity.reminderSnippet.ifBlank {
                        extracted.reminderSnippet.orEmpty()
                    }
                    val mergedSummary = entity.summary.ifBlank { mergedSnippet }
                    val mergedTags = (entity.tagList() + extracted.tags)
                        .distinct()
                        .take(5)
                        .joinToString(", ")

                    repo.updateAiEnrichment(
                        id = entity.id,
                        title = mergedTitle,
                        summary = mergedSummary,
                        category = mergedCategory,
                        tags = mergedTags,
                        detectedDatetime = mergedDatetime,
                        reminderSnippet = mergedSnippet,
                        todoItemsJson = entity.todoItemsJson,
                        processingTier = entity.processingTier,
                        processingStatus = if (entity.processingStatus == MindCoreRepository.STATUS_FAILED) {
                            MindCoreRepository.STATUS_COMPLETED
                        } else {
                            entity.processingStatus
                        },
                        errorMessage = if (entity.processingStatus == MindCoreRepository.STATUS_FAILED) {
                            null
                        } else {
                            entity.errorMessage
                        }
                    )
                }
                ReminderAlarmScheduler.rescheduleAllUpcoming(appCtx)
            }
        }
    }

    /**
     * Memory-conscious Coil configuration for budget/entry-level Android 10/11 devices.
     * Uses RGB_565 bitmaps (50% less RAM than ARGB_8888), conservative cache sizing,
     * and disables redundant disk caching for already-local screenshot files.
     */
    override fun newImageLoader(): ImageLoader {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isBudgetDevice = am == null || am.isLowRamDevice || am.memoryClass <= 256
        val memoryPercent = if (isBudgetDevice) 0.12 else 0.18

        return ImageLoader.Builder(this)
            .allowRgb565(true)
            .crossfade(!isBudgetDevice)
            .respectCacheHeaders(false)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(memoryPercent)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_cache"))
                    .maxSizeBytes(16L * 1024L * 1024L)
                    .build()
            }
            .diskCachePolicy(CachePolicy.DISABLED)
            .build()
    }
}
