package com.mindcore.oss.export

import java.io.File

data class ExportOptions(
    val includeText: Boolean = true,
    val includeImages: Boolean = false,
    val includeAudio: Boolean = false
) {
    val isValid: Boolean
        get() = includeText || includeImages || includeAudio
}

data class ExportableNote(
    val id: String,
    val title: String,
    val content: String,
    val createdAt: Long,
    val tags: List<String> = emptyList(),
    val imageFiles: List<File> = emptyList(),
    val audioFiles: List<File> = emptyList()
)

sealed interface ExportState {
    data object Idle : ExportState
    data class Exporting(val progress: Float, val status: String) : ExportState
    data class Success(val exportedFiles: Int) : ExportState
    data class Error(val message: String) : ExportState
}

data class ExportMediaSizes(
    val imageSizeBytes: Long = 0L,
    val audioSizeBytes: Long = 0L
)
