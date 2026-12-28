package com.mindcore.oss.export

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext

/**
 * Pure-Kotlin selective ZIP exporter. Uses only java.util.zip and streams files
 * through an 8 KiB buffer; no third-party archiving dependencies.
 */
class MindCoreExporter(context: Context) {

    private val appContext: Context = context.applicationContext

    private data class PlannedMedia(
        val entryName: String,
        val file: File
    )

    private data class PlannedNote(
        val note: ExportableNote,
        val imageMedia: List<PlannedMedia>,
        val audioMedia: List<PlannedMedia>
    )

    suspend fun exportToZip(
        targetUri: Uri,
        notes: List<ExportableNote>,
        options: ExportOptions,
        appVersion: String,
        onProgress: (Float, String) -> Unit
    ): Result<Int> = withContext(Dispatchers.IO) {
        if (!options.isValid) {
            return@withContext Result.failure(
                IllegalArgumentException("Select at least one export category.")
            )
        }

        try {
            val exportedAt = System.currentTimeMillis()
            val exportedAtIso = formatUtcIso(exportedAt)
            val usedNames = mutableSetOf(
                MANIFEST_ENTRY,
                "text/",
                "text/notes.json",
                "text/notes.md",
                "images/",
                "audio/"
            )

            val plannedNotes = planNotes(notes, options, usedNames)
            val manifestBytes = buildManifestJson(options, appVersion, exportedAtIso)
                .toByteArray(Charsets.UTF_8)
            val notesJsonBytes = if (options.includeText) {
                buildNotesJson(plannedNotes, exportedAtIso).toByteArray(Charsets.UTF_8)
            } else {
                null
            }
            val notesMarkdownBytes = if (options.includeText) {
                buildNotesMarkdown(notes, exportedAtIso).toByteArray(Charsets.UTF_8)
            } else {
                null
            }

            val allMedia = plannedNotes.flatMap { it.imageMedia + it.audioMedia }
            val mediaBytes = allMedia.sumOf { it.file.length().coerceAtLeast(0L) }
            val totalBytes = (
                manifestBytes.size.toLong() +
                    (notesJsonBytes?.size?.toLong() ?: 0L) +
                    (notesMarkdownBytes?.size?.toLong() ?: 0L) +
                    mediaBytes
                ).coerceAtLeast(1L)

            var completedBytes = 0L
            var lastReportedProgress = -1f
            var exportedFiles = 0
            var stageStatus = "Building archive..."

            fun reportProgress(force: Boolean = false) {
                val fraction = (completedBytes.toFloat() / totalBytes.toFloat())
                    .coerceIn(0f, 1f)
                if (force || fraction - lastReportedProgress >= 0.005f) {
                    lastReportedProgress = fraction
                    onProgress(fraction, stageStatus)
                }
            }

            val outputStream = appContext.contentResolver.openOutputStream(targetUri)
                ?: throw IOException("Unable to open the selected destination file.")

            ZipOutputStream(BufferedOutputStream(outputStream)).use { zip ->
                coroutineContext.ensureActive()
                stageStatus = "Writing manifest..."
                onProgress(0f, stageStatus)
                writeBytesEntry(zip, MANIFEST_ENTRY, manifestBytes)
                completedBytes += manifestBytes.size
                exportedFiles++
                reportProgress(force = true)

                if (options.includeText) {
                    writeDirectoryEntry(zip, "text/")
                    coroutineContext.ensureActive()
                    stageStatus = "Writing notes..."
                    onProgress((completedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f), stageStatus)
                    writeBytesEntry(zip, "text/notes.json", notesJsonBytes ?: ByteArray(0))
                    completedBytes += notesJsonBytes?.size ?: 0
                    exportedFiles++
                    reportProgress(force = true)

                    coroutineContext.ensureActive()
                    writeBytesEntry(zip, "text/notes.md", notesMarkdownBytes ?: ByteArray(0))
                    completedBytes += notesMarkdownBytes?.size ?: 0
                    exportedFiles++
                    reportProgress(force = true)
                }

                if (options.includeImages) {
                    stageStatus = "Exporting images..."
                    writeDirectoryEntry(zip, "images/")
                    onProgress((completedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f), stageStatus)
                    plannedNotes.forEach { planned ->
                        planned.imageMedia.forEach { media ->
                            coroutineContext.ensureActive()
                            val written = writeMediaEntry(zip, media) { copied ->
                                completedBytes += copied
                                reportProgress(force = false)
                            }
                            if (written) {
                                exportedFiles++
                                reportProgress(force = true)
                            }
                        }
                    }
                }

                if (options.includeAudio) {
                    stageStatus = "Exporting audio..."
                    writeDirectoryEntry(zip, "audio/")
                    onProgress((completedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f), stageStatus)
                    plannedNotes.forEach { planned ->
                        planned.audioMedia.forEach { media ->
                            coroutineContext.ensureActive()
                            val written = writeMediaEntry(zip, media) { copied ->
                                completedBytes += copied
                                reportProgress(force = false)
                            }
                            if (written) {
                                exportedFiles++
                                reportProgress(force = true)
                            }
                        }
                    }
                }

                coroutineContext.ensureActive()
                onProgress(1f, "Finalizing archive...")
            }

            onProgress(1f, "Export complete")
            Result.success(exportedFiles)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            Result.failure(error)
        }
    }

    private suspend fun writeDirectoryEntry(zip: ZipOutputStream, name: String) {
        coroutineContext.ensureActive()
        zip.setLevel(Deflater.DEFAULT_COMPRESSION)
        zip.putNextEntry(ZipEntry(name))
        zip.closeEntry()
    }

    private fun writeBytesEntry(zip: ZipOutputStream, name: String, bytes: ByteArray) {
        zip.setLevel(Deflater.DEFAULT_COMPRESSION)
        zip.putNextEntry(ZipEntry(name))
        zip.write(bytes)
        zip.closeEntry()
    }

    private suspend fun writeMediaEntry(
        zip: ZipOutputStream,
        media: PlannedMedia,
        onChunkCopied: (Int) -> Unit
    ): Boolean {
        if (!media.file.exists() || !media.file.isFile) return false
        val entry = ZipEntry(media.entryName).apply {
            time = media.file.lastModified()
        }
        if (media.isAlreadyCompressed()) {
            // Stored media must not be recompressed; compute CRC/size in a streaming pass.
            val crc = CRC32()
            var totalBytes = 0L
            FileInputStream(media.file).use { input ->
                val buffer = ByteArray(BUFFER_SIZE)
                while (true) {
                    coroutineContext.ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    crc.update(buffer, 0, read)
                    totalBytes += read
                }
            }
            entry.method = ZipEntry.STORED
            entry.size = totalBytes
            entry.compressedSize = totalBytes
            entry.crc = crc.value
            zip.setLevel(Deflater.NO_COMPRESSION)
        } else {
            zip.setLevel(Deflater.DEFAULT_COMPRESSION)
        }
        zip.putNextEntry(entry)
        FileInputStream(media.file).use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                coroutineContext.ensureActive()
                val read = input.read(buffer)
                if (read < 0) break
                zip.write(buffer, 0, read)
                onChunkCopied(read)
            }
        }
        zip.closeEntry()
        return true
    }

    private fun PlannedMedia.isAlreadyCompressed(): Boolean {
        val extension = file.extension.lowercase(Locale.ROOT)
        return extension in ALREADY_COMPRESSED_EXTENSIONS
    }

    private fun planNotes(
        notes: List<ExportableNote>,
        options: ExportOptions,
        usedNames: MutableSet<String>
    ): List<PlannedNote> {
        return notes.map { note ->
            val safeNoteId = sanitizeSegment(note.id, "note")
            val imageMedia = if (options.includeImages) {
                note.imageFiles.filter { it.exists() && it.isFile }.map { file ->
                    val desired = "images/${safeNoteId}_${sanitizeSegment(file.name, "image")}"
                    PlannedMedia(
                        entryName = uniqueEntryName(desired, usedNames),
                        file = file
                    )
                }
            } else {
                emptyList()
            }
            val audioMedia = if (options.includeAudio) {
                note.audioFiles.filter { it.exists() && it.isFile }.map { file ->
                    val desired = "audio/${safeNoteId}_${sanitizeSegment(file.name, "audio")}"
                    PlannedMedia(
                        entryName = uniqueEntryName(desired, usedNames),
                        file = file
                    )
                }
            } else {
                emptyList()
            }
            PlannedNote(note = note, imageMedia = imageMedia, audioMedia = audioMedia)
        }
    }

    private fun buildManifestJson(
        options: ExportOptions,
        appVersion: String,
        exportedAtIso: String
    ): String {
        return JSONObject().apply {
            put("appName", "MindCore")
            put("version", appVersion)
            put("schemaVersion", EXPORT_SCHEMA_VERSION)
            put("timestamp", exportedAtIso)
            put(
                "included",
                JSONObject().apply {
                    put("text", options.includeText)
                    put("images", options.includeImages)
                    put("audio", options.includeAudio)
                }
            )
        }.toString(2)
    }

    private fun buildNotesJson(
        plannedNotes: List<PlannedNote>,
        exportedAtIso: String
    ): String {
        val notesArray = JSONArray()
        plannedNotes.forEach { planned ->
            val note = planned.note
            notesArray.put(
                JSONObject().apply {
                    put("id", note.id)
                    put("title", note.title)
                    put("content", note.content)
                    put("createdAt", note.createdAt)
                    put("createdAtIso", formatUtcIso(note.createdAt))
                    put("tags", JSONArray(note.tags))
                    put("images", JSONArray(planned.imageMedia.map { it.entryName }))
                    put("audio", JSONArray(planned.audioMedia.map { it.entryName }))
                }
            )
        }
        return JSONObject().apply {
            put("schemaVersion", EXPORT_SCHEMA_VERSION)
            put("exportedAt", exportedAtIso)
            put("notes", notesArray)
        }.toString(2)
    }

    private fun buildNotesMarkdown(
        notes: List<ExportableNote>,
        exportedAtIso: String
    ): String {
        return buildString {
            appendLine("# MindCore Export")
            appendLine()
            appendLine("- Exported: $exportedAtIso")
            appendLine("- Notes: ${notes.size}")
            appendLine()
            notes.forEach { note ->
                appendLine("---")
                appendLine()
                appendLine("## ${note.title}")
                appendLine()
                appendLine("- **ID:** ${note.id}")
                appendLine("- **Created:** ${formatUtcReadable(note.createdAt)}")
                if (note.tags.isNotEmpty()) {
                    appendLine("- **Tags:** ${note.tags.joinToString(", ")}")
                }
                if (note.imageFiles.isNotEmpty()) {
                    appendLine("- **Images:** ${note.imageFiles.joinToString(", ") { it.name }}")
                }
                if (note.audioFiles.isNotEmpty()) {
                    appendLine("- **Audio:** ${note.audioFiles.joinToString(", ") { it.name }}")
                }
                appendLine()
                appendLine(note.content.ifBlank { "_No text content._" })
                appendLine()
            }
        }
    }

    companion object {
        const val EXPORT_SCHEMA_VERSION = 1
        const val BUFFER_SIZE = 8 * 1024
        private const val MANIFEST_ENTRY = "manifest.json"

        private val ALREADY_COMPRESSED_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "webp", "gif",
            "m4a", "mp3", "opus", "wav", "aac", "ogg"
        )
    }
}

/**
 * Returns [desiredName] or a suffixed variant when the same archive path was already planned.
 */
internal fun uniqueEntryName(desiredName: String, usedNames: MutableSet<String>): String {
    if (usedNames.add(desiredName)) return desiredName
    val slashIndex = desiredName.lastIndexOf('/')
    val dotIndex = desiredName.lastIndexOf('.')
    val hasExtension = dotIndex > slashIndex
    val base = if (hasExtension) desiredName.substring(0, dotIndex) else desiredName
    val extension = if (hasExtension) desiredName.substring(dotIndex) else ""
    var counter = 2
    while (true) {
        val candidate = "${base}_$counter$extension"
        if (usedNames.add(candidate)) return candidate
        counter++
    }
}

private fun sanitizeSegment(raw: String, fallback: String): String {
    val cleaned = raw
        .replace('/', '_')
        .replace('\\', '_')
        .replace(Regex("[\\p{Cntrl}]"), "_")
        .trim()
        .trim('.')
    return cleaned.ifBlank { fallback }
}

private fun formatUtcIso(timestamp: Long): String {
    return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(Date(timestamp))
}

private fun formatUtcReadable(timestamp: Long): String {
    return SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(Date(timestamp))
}
