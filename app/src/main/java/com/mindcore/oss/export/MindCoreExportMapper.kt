package com.mindcore.oss.export

import android.content.Context
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.data.db.ScreenshotEntity
import com.mindcore.oss.settings.ThemePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Bridges MindCore's SQLite memory entities and media files to the export models.
 */
object MindCoreExportMapper {

    suspend fun loadExportableNotes(context: Context): List<ExportableNote> = withContext(Dispatchers.IO) {
        MindCoreRepository.getInstance(context.applicationContext)
            .getAllScreenshots()
            .map { it.toExportableNote() }
    }

    fun ScreenshotEntity.toExportableNote(): ExportableNote {
        val isAudio = isAudioMemo()
        val sourceFile = filePath.takeIf { it.isNotBlank() }?.let(::File)
        val displayTitle = title.ifBlank {
            val fallbackTimestamp = SimpleDateFormat("MMM d, ${ThemePreferences.timePattern()}", Locale.getDefault())
                .format(Date(capturedAt))
            if (isAudio) "Voice Memo ($fallbackTimestamp)" else "Screen Capture ($fallbackTimestamp)"
        }
        val displayContent = ocrText.ifBlank { summary }
        return ExportableNote(
            id = id.toString(),
            title = displayTitle,
            content = displayContent,
            createdAt = capturedAt,
            tags = tagList(),
            imageFiles = if (isAudio || sourceFile == null) emptyList() else listOf(sourceFile),
            audioFiles = if (isAudio && sourceFile != null) listOf(sourceFile) else emptyList()
        )
    }

    /**
     * Calculates both media totals on [Dispatchers.IO] for the export options UI.
     */
    suspend fun calculateMediaSizes(notes: List<ExportableNote>): ExportMediaSizes =
        withContext(Dispatchers.IO) {
            ExportMediaSizes(
                imageSizeBytes = sumExistingSizes(notes.flatMap { it.imageFiles }),
                audioSizeBytes = sumExistingSizes(notes.flatMap { it.audioFiles })
            )
        }

    suspend fun calculateImageSizeBytes(notes: List<ExportableNote>): Long =
        withContext(Dispatchers.IO) {
            sumExistingSizes(notes.flatMap { it.imageFiles })
        }

    suspend fun calculateAudioSizeBytes(notes: List<ExportableNote>): Long =
        withContext(Dispatchers.IO) {
            sumExistingSizes(notes.flatMap { it.audioFiles })
        }

    private fun sumExistingSizes(files: List<File>): Long = files.sumOf { file ->
        if (file.exists() && file.isFile) file.length().coerceAtLeast(0L) else 0L
    }
}
