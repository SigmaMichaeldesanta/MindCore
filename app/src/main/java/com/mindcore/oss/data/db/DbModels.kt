package com.mindcore.oss.data.db

import com.mindcore.oss.alarm.ReminderAlarmScheduler
import com.mindcore.oss.model.MemoryItem
import com.mindcore.oss.model.ScheduleItem
import com.mindcore.oss.model.TodoJsonHelper
import com.mindcore.oss.settings.ThemePreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ScreenshotEntity(
    val id: Long,
    val filePath: String,
    val capturedAt: Long,
    val sourcePackage: String?,
    val processingTier: Int,
    val processingStatus: String,
    val errorMessage: String?,
    val ocrText: String,
    val title: String,
    val summary: String,
    val category: String,
    val tags: String,
    val detectedDatetime: String?,
    val reminderSnippet: String = "",
    val todoItemsJson: String = "",
    val isAlarmMuted: Boolean = false,
    val isReminderDismissed: Boolean = false
) {
    fun isAudioMemo(): Boolean = isAudioPath(filePath)

    fun tagList(): List<String> =
        tags.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    fun formattedTimestamp(): String =
        SimpleDateFormat("MMM d · ${ThemePreferences.timePattern()}", Locale.getDefault()).format(Date(capturedAt))

    fun toMemoryItem(): MemoryItem {
        val isAudio = isAudioMemo()
        val displayTitle = title.ifBlank {
            if (isAudio) "Voice Memo (${formattedTimestamp()})"
            else "Screen Capture (${formattedTimestamp()})"
        }
        val displaySummary = when {
            summary.isNotBlank() -> summary
            processingTier == MindCoreRepository.TIER_HELD_SENSITIVE ->
                "Held locally (sensitive content detected). Tap to review or analyze anyway."
            processingStatus == MindCoreRepository.STATUS_FAILED ->
                errorMessage ?: if (isAudio) "AI transcription failed. Tap to retry" else "Cloud AI analysis failed. Tap to retry"
            processingStatus == MindCoreRepository.STATUS_PROCESSING ->
                if (isAudio) "Transcribing voice memo with AI..." else "Analyzing screenshot with AI..."
            ocrText.isNotBlank() ->
                ocrText.lineSequence().take(3).joinToString(" ").take(140)
            else -> if (isAudio) "Recorded locally — queued for transcription" else "Captured locally"
        }
        val parsedTodos = TodoJsonHelper.parse(todoItemsJson)
        val parsedTags = tagList().ifEmpty {
            listOf(if (isAudio) "Voice Memo" else "Screenshot", category)
        }
        val hasReminder = !isReminderDismissed && (
            !detectedDatetime.isNullOrBlank() ||
                reminderSnippet.isNotBlank() ||
                category.equals("event_ticket", ignoreCase = true)
            )
        val parsedSchedules = if (hasReminder) {
            val formattedTime = ReminderAlarmScheduler.formatDisplayDatetime(detectedDatetime)
                ?: formattedTimestamp()
            val snippetLocation = ThemePreferences.formatInlineTimes(
                reminderSnippet.ifBlank { displaySummary.take(80) }
            )
            listOf(
                ScheduleItem(
                    id = "rem_$id",
                    title = displayTitle,
                    timeLabel = formattedTime,
                    location = snippetLocation
                )
            )
        } else {
            emptyList()
        }
        val defaultSource = if (isAudio) "Voice Memo" else "Tap to MindCore"
        return MemoryItem(
            id = id.toString(),
            title = displayTitle,
            summary = displaySummary,
            originalContent = ocrText.ifBlank { if (isAudio) "Audio recorded locally" else "Captured locally" },
            sourceApp = sourcePackage?.substringAfterLast('.') ?: defaultSource,
            timestamp = formattedTimestamp(),
            categoryTag = category,
            tags = parsedTags,
            imagePaths = if (isAudio) emptyList() else listOf(filePath),
            schedules = parsedSchedules,
            todos = parsedTodos,
            audioPath = if (isAudio) filePath else null
        )
    }

    companion object {
        fun isAudioPath(path: String?): Boolean {
            val lower = path?.lowercase().orEmpty()
            return lower.endsWith(".wav") || lower.endsWith(".m4a") ||
                lower.endsWith(".mp3") || lower.endsWith(".aac") || lower.endsWith(".ogg")
        }
    }
}

data class CollectionEntity(
    val id: Long,
    val name: String,
    val description: String,
    val createdAt: Long,
    val itemCount: Int = 0,
    val coverPaths: List<String> = emptyList()
)

data class ScreenshotCollectionMembership(
    val collectionId: Long,
    val collectionName: String,
    val assignedBy: String,
    val addedAt: Long
)

data class ScreenshotMetadataSummary(
    val id: Long,
    val title: String,
    val summary: String,
    val category: String,
    val tags: String
)
