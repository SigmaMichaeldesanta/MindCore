package com.mindcore.oss.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import kotlin.concurrent.thread
import kotlin.math.sqrt

/**
 * Lightweight 16kHz 16-bit mono PCM -> RIFF WAV recorder.
 * Produces standard .wav files accepted directly by Gemini input_audio,
 * OpenAI chat/audio models, and Whisper /audio/transcriptions.
 */
class WavAudioRecorder(
    private val outputFile: File,
    private val onAmplitude: (Int) -> Unit
) {
    @Volatile
    private var isRecording = false
    private var audioRecord: AudioRecord? = null
    private var workerThread: Thread? = null
    private var totalAudioBytes: Long = 0L

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(SAMPLE_RATE / 2)

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        } catch (_: Throwable) {
            return false
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return false
        }

        outputFile.parentFile?.mkdirs()
        totalAudioBytes = 0L
        audioRecord = recorder
        isRecording = true

        try {
            recorder.startRecording()
        } catch (_: Throwable) {
            isRecording = false
            recorder.release()
            audioRecord = null
            return false
        }

        workerThread = thread(name = "MindCoreWavRecorder") {
            val buffer = ByteArray(minBuf)
            FileOutputStream(outputFile).use { fos ->
                fos.write(ByteArray(WAV_HEADER_SIZE))
                while (isRecording) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        fos.write(buffer, 0, read)
                        totalAudioBytes += read
                        onAmplitude(computeNormalizedLevel(buffer, read))
                    }
                }
            }
            patchWavHeader(outputFile, totalAudioBytes)
        }
        return true
    }

    fun stop(): Boolean {
        isRecording = false
        try {
            audioRecord?.stop()
        } catch (_: Throwable) {
        }
        try {
            audioRecord?.release()
        } catch (_: Throwable) {
        }
        audioRecord = null
        try {
            workerThread?.join(1500L)
        } catch (_: InterruptedException) {
        }
        workerThread = null
        return outputFile.exists() && totalAudioBytes > SAMPLE_RATE / 4
    }

    private fun computeNormalizedLevel(buffer: ByteArray, length: Int): Int {
        var sumSq = 0.0
        var samples = 0
        var i = 0
        while (i + 1 < length) {
            val sample = (buffer[i].toInt() and 0xFF) or (buffer[i + 1].toInt() shl 8)
            val signed = sample.toShort().toDouble()
            sumSq += signed * signed
            samples++
            i += 2
        }
        if (samples == 0) return 0
        val rms = sqrt(sumSq / samples)
        return ((rms / 3276.0) * 100.0).toInt().coerceIn(4, 100)
    }

    private fun patchWavHeader(file: File, pcmDataLen: Long) {
        if (!file.exists() || file.length() < WAV_HEADER_SIZE) return
        val totalDataLen = pcmDataLen + 36L
        val byteRate = (SAMPLE_RATE * CHANNELS * BITS_PER_SAMPLE / 8).toLong()
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.writeBytes("RIFF")
            raf.write(intToLittleEndian(totalDataLen.toInt()))
            raf.writeBytes("WAVEfmt ")
            raf.write(intToLittleEndian(16))
            raf.write(shortToLittleEndian(1))
            raf.write(shortToLittleEndian(CHANNELS.toShort()))
            raf.write(intToLittleEndian(SAMPLE_RATE))
            raf.write(intToLittleEndian(byteRate.toInt()))
            raf.write(shortToLittleEndian((CHANNELS * BITS_PER_SAMPLE / 8).toShort()))
            raf.write(shortToLittleEndian(BITS_PER_SAMPLE.toShort()))
            raf.writeBytes("data")
            raf.write(intToLittleEndian(pcmDataLen.toInt()))
        }
    }

    private fun intToLittleEndian(value: Int): ByteArray = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value ushr 8) and 0xFF).toByte(),
        ((value ushr 16) and 0xFF).toByte(),
        ((value ushr 24) and 0xFF).toByte()
    )

    private fun shortToLittleEndian(value: Short): ByteArray = byteArrayOf(
        (value.toInt() and 0xFF).toByte(),
        ((value.toInt() ushr 8) and 0xFF).toByte()
    )

    companion object {
        private const val SAMPLE_RATE = 16000
        private const val CHANNELS = 1
        private const val BITS_PER_SAMPLE = 16
        private const val WAV_HEADER_SIZE = 44
    }
}
