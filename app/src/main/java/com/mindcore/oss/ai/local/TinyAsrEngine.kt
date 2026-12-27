package com.mindcore.oss.ai.local

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class TinyAsrResult(
    val transcript: String,
    val detectedLanguage: String,
    val modelId: String,
    val modelDisplayName: String
)

/**
 * On-device speech-to-text engine powered by Telegram's TinyASR (`libtinyasr_jni.so`).
 * All inference runs completely locally with zero network calls.
 */
class TinyAsrEngine private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val mutex = Mutex()

    private var loadedModelId: String? = null
    private var loadedHandle: Long = 0L

    suspend fun transcribeWav(
        wavFile: File,
        spec: LocalModelSpec,
        preferredLanguageCode: String = LocalModelCatalog.ASR_LANGUAGE_AUTO,
        beam: Int = DEFAULT_BEAM
    ): Result<TinyAsrResult> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                TinyAsrNative.ensureLoaded().getOrThrow()

                val asrFile = LocalModelSupport.resolveLocalModelFile(appContext, spec)
                    ?: throw IllegalStateException("${spec.displayName} is not downloaded yet.")
                val vadFile = LocalModelSupport.resolveNamedArtifactFile(
                    appContext,
                    LocalModelCatalog.TINYASR_VAD_LOCAL_FILENAME
                ) ?: throw IllegalStateException("Silero VAD file is missing. Re-download ${spec.displayName}.")
                val paraFile = LocalModelSupport.resolveNamedArtifactFile(
                    appContext,
                    LocalModelCatalog.TINYASR_PARA_LOCAL_FILENAME
                )
                val lidFile = LocalModelSupport.resolveNamedArtifactFile(
                    appContext,
                    LocalModelCatalog.TINYASR_LID_LOCAL_FILENAME
                )

                val pcm = readWavToMono16kFloat(wavFile)
                if (pcm.isEmpty()) {
                    throw IllegalStateException("Recorded WAV audio contains no PCM samples.")
                }

                val handle = ensureModelLoadedLocked(
                    specId = spec.id,
                    asrFile = asrFile,
                    vadFile = vadFile,
                    paraFile = paraFile
                )

                val availableLangs = TinyAsrNative.nativeGetLanguages(handle).toList()
                    .ifEmpty { spec.supportedLanguageCodes }
                if (availableLangs.isEmpty()) {
                    throw IllegalStateException("TinyASR model reports no supported languages.")
                }

                val targetLang = resolveLanguage(
                    availableLangs = availableLangs,
                    preferredLanguageCode = preferredLanguageCode,
                    pcm = pcm,
                    lidFile = lidFile,
                    vadFile = vadFile
                )

                val rawJson = TinyAsrNative.nativeTranscribePcm(
                    handle = handle,
                    pcm = pcm,
                    lang = targetLang,
                    beam = beam
                )
                val transcript = parseTranscriptFromPiecesJson(rawJson)
                Log.i(
                    TAG,
                    "Transcribed ${wavFile.name} locally model=${spec.id} lang=$targetLang chars=${transcript.length}"
                )
                TinyAsrResult(
                    transcript = transcript,
                    detectedLanguage = targetLang,
                    modelId = spec.id,
                    modelDisplayName = spec.displayName
                )
            }
        }
    }

    fun unload() {
        if (loadedHandle != 0L) {
            runCatching { TinyAsrNative.nativeFreeModel(loadedHandle) }
            loadedHandle = 0L
            loadedModelId = null
        }
    }

    private fun ensureModelLoadedLocked(
        specId: String,
        asrFile: File,
        vadFile: File,
        paraFile: File?
    ): Long {
        if (loadedHandle != 0L && loadedModelId == specId) {
            return loadedHandle
        }
        unload()
        val handle = TinyAsrNative.nativeLoadModel(
            asrPath = asrFile.absolutePath,
            vadPath = vadFile.absolutePath,
            paraPath = paraFile?.absolutePath,
            requestedThreads = 0
        )
        if (handle == 0L) {
            throw IllegalStateException("Failed to initialize TinyASR model.")
        }
        loadedHandle = handle
        loadedModelId = specId
        return handle
    }

    private fun resolveLanguage(
        availableLangs: List<String>,
        preferredLanguageCode: String,
        pcm: FloatArray,
        lidFile: File?,
        vadFile: File
    ): String {
        if (availableLangs.size == 1) return availableLangs.first()

        val cleanedPref = preferredLanguageCode.trim()
        if (cleanedPref.isNotEmpty() && !cleanedPref.equals(LocalModelCatalog.ASR_LANGUAGE_AUTO, ignoreCase = true)) {
            availableLangs.firstOrNull { it.equals(cleanedPref, ignoreCase = true) }?.let { return it }
            availableLangs.firstOrNull { it.startsWith("$cleanedPref-", ignoreCase = true) }?.let { return it }
        }

        if (lidFile != null && lidFile.exists()) {
            val lidHandle = TinyAsrNative.nativeLoadLid(lidFile.absolutePath, vadFile.absolutePath)
            if (lidHandle != 0L) {
                try {
                    val candidates = availableLangs.joinToString(",")
                    val detected = TinyAsrNative.nativeDetectLanguage(lidHandle, pcm, candidates)
                    if (!detected.isNullOrBlank()) {
                        availableLangs.firstOrNull { it.equals(detected, ignoreCase = true) }?.let { return it }
                        return detected
                    }
                } finally {
                    TinyAsrNative.nativeFreeLid(lidHandle)
                }
            }
        }
        return availableLangs.first()
    }

    private fun parseTranscriptFromPiecesJson(rawJson: String): String {
        if (rawJson.isBlank()) return ""
        val outer = runCatching { JSONArray(rawJson) }.getOrNull() ?: return ""
        val out = StringBuilder()
        for (i in 0 until outer.length()) {
            val words = outer.optJSONArray(i) ?: continue
            for (j in 0 until words.length()) {
                val wordObj = words.optJSONObject(j) ?: continue
                val text = wordObj.optString("text", "")
                if (text.isEmpty()) continue
                val join = wordObj.optBoolean("join", false)
                if (out.isNotEmpty() && !join && !text.startsWith("\n") && !out.endsWith("\n") && !out.endsWith(" ")) {
                    out.append(' ')
                }
                out.append(text)
            }
        }
        return out.toString()
            .replace(Regex("[ \\t]+\\n"), "\n")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private fun readWavToMono16kFloat(wavFile: File): FloatArray {
        RandomAccessFile(wavFile, "r").use { raf ->
            val fileLen = raf.length()
            if (fileLen <= 44L) return FloatArray(0)

            val header = ByteArray(12)
            raf.readFully(header)
            val riff = String(header, 0, 4, Charsets.US_ASCII)
            val wave = String(header, 8, 4, Charsets.US_ASCII)
            if (riff != "RIFF" || wave != "WAVE") {
                throw IllegalStateException("Unsupported audio format (expected RIFF/WAVE).")
            }

            var audioFormat = 1
            var numChannels = 1
            var sampleRate = TARGET_SAMPLE_RATE
            var bitsPerSample = 16
            var dataOffset = -1L
            var dataSize = 0L

            val chunkHeader = ByteArray(8)
            while (raf.filePointer + 8L <= fileLen) {
                raf.readFully(chunkHeader)
                val chunkId = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                val chunkSize = ByteBuffer.wrap(chunkHeader, 4, 4)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .int
                    .toLong() and 0xFFFFFFFFL
                val nextChunkPos = (raf.filePointer + chunkSize + (chunkSize and 1L)).coerceAtMost(fileLen)

                when (chunkId) {
                    "fmt " -> {
                        if (chunkSize >= 16L) {
                            val fmt = ByteArray(16)
                            raf.readFully(fmt)
                            val bb = ByteBuffer.wrap(fmt).order(ByteOrder.LITTLE_ENDIAN)
                            audioFormat = bb.short.toInt() and 0xFFFF
                            numChannels = (bb.short.toInt() and 0xFFFF).coerceAtLeast(1)
                            sampleRate = bb.int.coerceAtLeast(1)
                            bb.int // byteRate
                            bb.short // blockAlign
                            bitsPerSample = (bb.short.toInt() and 0xFFFF).coerceAtLeast(8)
                        }
                    }
                    "data" -> {
                        dataOffset = raf.filePointer
                        dataSize = chunkSize.coerceAtMost(fileLen - dataOffset)
                        break
                    }
                }
                raf.seek(nextChunkPos)
            }

            if (dataOffset < 0L || dataSize <= 0L) {
                throw IllegalStateException("WAV file has no audio data chunk.")
            }
            if (audioFormat != 1 || bitsPerSample != 16) {
                throw IllegalStateException("Unsupported WAV encoding (need 16-bit PCM, got format=$audioFormat bits=$bitsPerSample).")
            }

            val bytesPerFrame = numChannels * 2
            val totalFrames = (dataSize / bytesPerFrame).toInt()
            if (totalFrames <= 0) return FloatArray(0)

            val raw = ByteArray(totalFrames * bytesPerFrame)
            raf.seek(dataOffset)
            raf.readFully(raw)

            val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
            val mono = FloatArray(totalFrames)
            for (i in 0 until totalFrames) {
                var sum = 0f
                for (ch in 0 until numChannels) {
                    sum += bb.short.toFloat() / 32768f
                }
                mono[i] = (sum / numChannels).coerceIn(-1f, 1f)
            }

            return if (sampleRate == TARGET_SAMPLE_RATE) {
                mono
            } else {
                resampleLinear(mono, sampleRate, TARGET_SAMPLE_RATE)
            }
        }
    }

    private fun resampleLinear(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        if (input.isEmpty() || srcRate == dstRate) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = (input.size / ratio).toInt().coerceAtLeast(1)
        val out = FloatArray(outLen)
        for (i in 0 until outLen) {
            val pos = i * ratio
            val idx = pos.toInt()
            val frac = (pos - idx).toFloat()
            val a = input[idx.coerceIn(0, input.lastIndex)]
            val b = input[(idx + 1).coerceIn(0, input.lastIndex)]
            out[i] = a + (b - a) * frac
        }
        return out
    }

    companion object {
        private const val TAG = "TinyAsrEngine"
        private const val TARGET_SAMPLE_RATE = 16000
        private const val DEFAULT_BEAM = 4

        @Volatile
        private var instance: TinyAsrEngine? = null

        fun getInstance(context: Context): TinyAsrEngine {
            return instance ?: synchronized(this) {
                instance ?: TinyAsrEngine(context).also { instance = it }
            }
        }
    }
}
