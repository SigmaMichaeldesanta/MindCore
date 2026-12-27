package com.mindcore.oss.ai.local

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.GZIPInputStream

sealed class LocalModelDownloadState {
    data object Idle : LocalModelDownloadState()
    data class Connecting(val modelId: String) : LocalModelDownloadState()
    data class Downloading(
        val modelId: String,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : LocalModelDownloadState()
    data class Completed(val modelId: String, val filePath: String) : LocalModelDownloadState()
    data class Cancelled(val modelId: String) : LocalModelDownloadState()
    data class Error(val modelId: String, val message: String) : LocalModelDownloadState()
}

/**
 * Streaming OkHttp downloader for `.litertlm` and multi-file LiteRT artifacts into
 * `context.filesDir/models/`. Enforces free-space pre-checks (including cache headroom),
 * writes to `.part`, atomically renames on completion, and deletes partial artifacts
 * on cancel/error.
 */
class LocalModelDownloader private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = LocalModelPrefs.getInstance(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _state = MutableStateFlow<LocalModelDownloadState>(LocalModelDownloadState.Idle)
    val state: StateFlow<LocalModelDownloadState> = _state.asStateFlow()

    private val activeJob = AtomicReference<Job?>(null)
    private val activeCall = AtomicReference<Call?>(null)
    private val activeModelId = AtomicReference<String?>(null)
    private val activePartFile = AtomicReference<File?>(null)

    fun download(spec: LocalModelSpec, useAdrenoGpu: Boolean = false) {
        if (spec.isBuiltIn) {
            _state.value = LocalModelDownloadState.Completed(spec.id, "")
            return
        }

        val artifactsToDownload: List<Pair<String, ModelArtifactFile>> =
            if (useAdrenoGpu && !spec.adrenoGpuFilename.isNullOrBlank() && spec.adrenoGpuSizeBytes != null) {
                val url = spec.adrenoGpuUrl.orEmpty()
                listOf(
                    url to ModelArtifactFile(
                        filename = spec.adrenoGpuFilename,
                        sizeBytes = spec.adrenoGpuSizeBytes
                    )
                )
            } else {
                spec.allArtifactFiles.map { file ->
                    spec.artifactDownloadUrl(file) to file
                }
            }

        if (artifactsToDownload.isEmpty() || artifactsToDownload.any { it.first.isBlank() }) {
            _state.value = LocalModelDownloadState.Error(
                spec.id,
                "No download URL configured for ${spec.displayName}."
            )
            return
        }

        val expectedTotalBytes = artifactsToDownload.sumOf { it.second.sizeBytes }
        val requiredBytes = LocalModelSupport.requiredStorageBytes(spec, useAdrenoGpu)
        val availableBytes = LocalModelSupport.availableStorageBytes(appContext)
        if (availableBytes < requiredBytes) {
            val headroom = spec.extraCacheHeadroomBytes
            _state.value = LocalModelDownloadState.Error(
                spec.id,
                "Not enough storage. Need ${LocalModelSupport.formatBytes(requiredBytes)} " +
                    "(model ${LocalModelSupport.formatBytes(expectedTotalBytes)} + " +
                    "${LocalModelSupport.formatBytes(headroom)} cache headroom), " +
                    "only ${LocalModelSupport.formatBytes(availableBytes)} free."
            )
            return
        }

        val hfToken = prefs.getHfToken()
        if (spec.requiresHfToken && hfToken.isBlank()) {
            _state.value = LocalModelDownloadState.Error(
                spec.id,
                "${spec.displayName} requires a Hugging Face token. Add it in settings first."
            )
            return
        }

        // Cancel any previous download before launching a new one.
        cancelActive()

        activeModelId.set(spec.id)
        _state.value = LocalModelDownloadState.Connecting(spec.id)

        val job = scope.launch {
            var currentPartFile: File? = null
            try {
                var completedBytes = 0L
                var lastEmitTime = 0L
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 8)
                val primaryTargetFile = LocalModelSupport.artifactFile(appContext, artifactsToDownload.first().second)

                for ((url, artifact) in artifactsToDownload) {
                    if (!isActive) {
                        _state.value = LocalModelDownloadState.Cancelled(spec.id)
                        return@launch
                    }

                    val targetFile = LocalModelSupport.artifactFile(appContext, artifact)
                    val partFile = LocalModelSupport.artifactPartialFile(appContext, artifact)
                    val gzPartFile = File(targetFile.parentFile, "${artifact.localFilename}.gz.part")

                    // Skip already-valid files when resuming/retrying a multi-file model.
                    if (
                        artifactsToDownload.size > 1 &&
                        LocalModelSupport.isValidFile(targetFile, artifact.sizeBytes)
                    ) {
                        completedBytes += if (artifact.decompressGzip) artifact.sizeBytes else targetFile.length()
                        _state.value = LocalModelDownloadState.Downloading(
                            modelId = spec.id,
                            downloadedBytes = completedBytes,
                            totalBytes = maxOf(expectedTotalBytes, completedBytes)
                        )
                        continue
                    }

                    val downloadTargetFile = if (artifact.decompressGzip) gzPartFile else partFile
                    currentPartFile = downloadTargetFile
                    activePartFile.set(downloadTargetFile)
                    if (partFile.exists()) partFile.delete()
                    if (gzPartFile.exists()) gzPartFile.delete()

                    val reqBuilder = Request.Builder()
                        .url(url)
                        .header("User-Agent", "MindCore-Android/1.5")
                        .get()
                    if (hfToken.isNotBlank()) {
                        reqBuilder.header("Authorization", "Bearer $hfToken")
                    }
                    val call = client.newCall(reqBuilder.build())
                    activeCall.set(call)

                    call.execute().use { response ->
                        if (!response.isSuccessful) {
                            val code = response.code
                            val hfErrorMsg = response.header("X-Error-Message")?.trim().orEmpty()
                            val hfErrorCode = response.header("X-Error-Code")?.trim().orEmpty()
                            val host = response.request.url.host
                            android.util.Log.e(
                                "LocalModelDownloader",
                                "Download failed HTTP $code host=$host file=${artifact.filename} code=$hfErrorCode msg=$hfErrorMsg"
                            )
                            val detail = listOfNotNull(
                                hfErrorCode.takeIf { it.isNotBlank() },
                                hfErrorMsg.takeIf { it.isNotBlank() }
                            ).joinToString(": ")
                            val hint = when (code) {
                                401, 403 -> buildString {
                                    append("Authentication failed (HTTP $code).")
                                    if (detail.isNotBlank()) {
                                        append(" ")
                                        append(detail)
                                    } else {
                                        append(" Check your Hugging Face token and model access approval.")
                                    }
                                }
                                404 -> "Model file not found on Hugging Face (HTTP 404): ${artifact.filename}."
                                else -> "Download failed with HTTP $code${if (detail.isNotBlank()) ": $detail" else "."}"
                            }
                            partFile.delete()
                            _state.value = LocalModelDownloadState.Error(spec.id, hint)
                            return@launch
                        }

                        val body = response.body ?: throw IOException("Empty response body for ${artifact.filename}")
                        val contentLen = body.contentLength().takeIf { it > 0L } ?: artifact.sizeBytes
                        val totalBytes = if (artifactsToDownload.size == 1) {
                            contentLen
                        } else {
                            maxOf(expectedTotalBytes, completedBytes + contentLen)
                        }
                        var fileDownloaded = 0L

                        body.byteStream().use { input ->
                            FileOutputStream(downloadTargetFile).use { output ->
                                while (isActive) {
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                    fileDownloaded += read
                                    val aggregate = completedBytes + fileDownloaded

                                    val now = System.currentTimeMillis()
                                    if (now - lastEmitTime >= PROGRESS_THROTTLE_MS || aggregate >= totalBytes) {
                                        lastEmitTime = now
                                        _state.value = LocalModelDownloadState.Downloading(
                                            modelId = spec.id,
                                            downloadedBytes = aggregate,
                                            totalBytes = totalBytes
                                        )
                                    }
                                }
                                output.fd.sync()
                            }
                        }

                        if (!isActive) {
                            downloadTargetFile.delete()
                            partFile.delete()
                            _state.value = LocalModelDownloadState.Cancelled(spec.id)
                            return@launch
                        }

                        if (artifact.decompressGzip) {
                            currentPartFile = partFile
                            activePartFile.set(partFile)
                            try {
                                GZIPInputStream(FileInputStream(gzPartFile)).use { gzipIn ->
                                    FileOutputStream(partFile).use { out ->
                                        while (isActive) {
                                            val read = gzipIn.read(buffer)
                                            if (read == -1) break
                                            out.write(buffer, 0, read)
                                        }
                                        out.fd.sync()
                                    }
                                }
                            } finally {
                                gzPartFile.delete()
                            }
                            if (!isActive) {
                                partFile.delete()
                                _state.value = LocalModelDownloadState.Cancelled(spec.id)
                                return@launch
                            }
                        }

                        if (targetFile.exists()) targetFile.delete()
                        val renamed = partFile.renameTo(targetFile)
                        if (!renamed) {
                            partFile.copyTo(targetFile, overwrite = true)
                            partFile.delete()
                        }
                        completedBytes += fileDownloaded
                        currentPartFile = null
                        activePartFile.set(null)
                    }
                }

                _state.value = LocalModelDownloadState.Completed(
                    modelId = spec.id,
                    filePath = primaryTargetFile.absolutePath
                )
            } catch (_: CancellationException) {
                currentPartFile?.delete()
                _state.value = LocalModelDownloadState.Cancelled(spec.id)
            } catch (e: IOException) {
                currentPartFile?.delete()
                if (activeModelId.get() == null) {
                    _state.value = LocalModelDownloadState.Cancelled(spec.id)
                } else {
                    _state.value = LocalModelDownloadState.Error(
                        spec.id,
                        e.message ?: "Network error while downloading ${spec.displayName}."
                    )
                }
            } catch (t: Throwable) {
                currentPartFile?.delete()
                _state.value = LocalModelDownloadState.Error(
                    spec.id,
                    t.message ?: "Unexpected error downloading ${spec.displayName}."
                )
            } finally {
                if (activeModelId.get() == spec.id) {
                    activeCall.set(null)
                    activePartFile.set(null)
                    activeModelId.set(null)
                    activeJob.set(null)
                }
            }
        }
        activeJob.set(job)
    }

    fun cancel(modelId: String) {
        if (activeModelId.get() == modelId) {
            cancelActive()
        }
    }

    fun cancelActive() {
        val modelId = activeModelId.getAndSet(null)
        activeCall.getAndSet(null)?.cancel()
        activeJob.getAndSet(null)?.cancel()
        activePartFile.getAndSet(null)?.delete()
        if (modelId != null) {
            _state.value = LocalModelDownloadState.Cancelled(modelId)
        }
    }

    fun resetIdle() {
        if (activeJob.get() == null) {
            _state.value = LocalModelDownloadState.Idle
        }
    }

    companion object {
        private const val PROGRESS_THROTTLE_MS = 100L

        @Volatile
        private var instance: LocalModelDownloader? = null

        fun getInstance(context: Context): LocalModelDownloader {
            return instance ?: synchronized(this) {
                instance ?: LocalModelDownloader(context).also { instance = it }
            }
        }
    }
}
