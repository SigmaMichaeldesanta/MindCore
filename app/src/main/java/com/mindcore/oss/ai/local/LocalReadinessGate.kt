package com.mindcore.oss.ai.local

import android.app.ActivityManager
import android.content.Context
import android.media.AudioManager
import android.os.PowerManager
import android.util.Log
import kotlinx.coroutines.delay
import java.io.File

/**
 * Checks whether an Android device currently has enough free RAM and low enough
 * CPU/thermal/media activity to safely load or continue running a local LiteRT-LM model
 * in the background.
 *
 * Designed to keep 4 GB devices (`< 6 GB`) responsive and LMKD-safe while running with
 * minimal overhead on 8 GB+ devices.
 */
object LocalReadinessGate {
    private const val TAG = "LocalReadinessGate"
    private const val CPU_BUSY_THRESHOLD = 0.70f
    private const val CPU_SAMPLE_DELAY_MS = 120L

    private const val LOW_RAM_DEVICE_THRESHOLD_GB = 6.0

    private const val MIN_RAM_LITE_MODEL_BYTES = 750L * 1024L * 1024L           // 750 MiB free (>= 6 GB)
    private const val MIN_RAM_LITE_LOW_RAM_DEVICE_BYTES = 1200L * 1024L * 1024L // 1.2 GiB free (< 6 GB)
    private const val MIN_RAM_STANDARD_MODEL_BYTES = 1400L * 1024L * 1024L      // 1.4 GiB free
    private const val MIN_RAM_ADVANCED_MODEL_BYTES = 2200L * 1024L * 1024L      // 2.2 GiB free

    private const val EMERGENCY_ABORT_RAM_LOW_DEVICE_BYTES = 450L * 1024L * 1024L  // 450 MiB
    private const val EMERGENCY_ABORT_RAM_HIGH_DEVICE_BYTES = 600L * 1024L * 1024L // 600 MiB

    data class ReadinessResult(
        val ready: Boolean,
        val reason: String? = null,
        val availRamBytes: Long = 0L,
        val requiredRamBytes: Long = 0L,
        val cpuBusyRatio: Float? = null
    )

    fun isLowRamDevice(context: Context): Boolean {
        val totalGb = LocalModelSupport.totalDeviceRamGb(context.applicationContext)
        return totalGb in 0.1..LOW_RAM_DEVICE_THRESHOLD_GB
    }

    /**
     * Fast, non-blocking watchdog check called while background inference is already in flight.
     * Returns a non-null reason string if background AI should cooperatively abort immediately.
     */
    fun emergencyAbortReason(context: Context, spec: LocalModelSpec): String? {
        val appContext = context.applicationContext

        // 0. Foreground game check (PUBG, CoD Mobile, Delta Force, etc.) — works on 4/8/12 GB+
        // even when muted or still cool in the lobby!
        ForegroundAppTracker.activeGameLabel(appContext)?.let { gameLabel ->
            return "Game active ($gameLabel)"
        }

        // 1. Active media playback (YouTube, video, music, games)
        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audio != null && audio.isMusicActive) {
            return "Active media playback detected"
        }

        // 2. Critical low-memory check before LMKD starts killing foreground/recent apps
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (am != null) {
            val memInfo = ActivityManager.MemoryInfo()
            am.getMemoryInfo(memInfo)
            val floorBytes = if (isLowRamDevice(appContext)) {
                EMERGENCY_ABORT_RAM_LOW_DEVICE_BYTES
            } else {
                EMERGENCY_ABORT_RAM_HIGH_DEVICE_BYTES
            }
            if (memInfo.lowMemory || memInfo.availMem < floorBytes) {
                return "Low memory (${LocalModelSupport.formatBytes(memInfo.availMem)} free)"
            }
        }

        // 3. Severe thermal load mid-run
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) {
            return "High thermal load (${pm.currentThermalStatus})"
        }

        return null
    }

    suspend fun check(context: Context, spec: LocalModelSpec): ReadinessResult {
        val appContext = context.applicationContext
        val lowRamDevice = isLowRamDevice(appContext)
        val requiredRamBytes = requiredFreeRamBytes(spec, lowRamDevice)

        // 0. Foreground game & brief post-game cooldown — applies to ALL RAM tiers (4/8/12 GB+)
        ForegroundAppTracker.activeGameLabel(appContext)?.let { gameLabel ->
            val reason = "Game active ($gameLabel)"
            Log.d(TAG, "Deferred ${spec.id}: $reason")
            return ReadinessResult(
                ready = false,
                reason = reason,
                requiredRamBytes = requiredRamBytes
            )
        }
        if (ForegroundAppTracker.isInPostGameCooldown(appContext)) {
            val reason = "Post-game cooldown"
            Log.d(TAG, "Deferred ${spec.id}: $reason")
            return ReadinessResult(
                ready = false,
                reason = reason,
                requiredRamBytes = requiredRamBytes
            )
        }

        // 1. Available RAM check via ActivityManager.MemoryInfo
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val availRamBytes = memInfo.availMem

        if (memInfo.lowMemory || availRamBytes < requiredRamBytes) {
            val reason = "Low free RAM (${LocalModelSupport.formatBytes(availRamBytes)} free, need ${LocalModelSupport.formatBytes(requiredRamBytes)})"
            Log.d(TAG, "Deferred ${spec.id}: $reason")
            return ReadinessResult(
                ready = false,
                reason = reason,
                availRamBytes = availRamBytes,
                requiredRamBytes = requiredRamBytes
            )
        }

        // 2. Thermal status check (API 29+ safe)
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE) {
            val reason = "Device thermal load elevated (${pm.currentThermalStatus})"
            Log.d(TAG, "Deferred ${spec.id}: $reason")
            return ReadinessResult(
                ready = false,
                reason = reason,
                availRamBytes = availRamBytes,
                requiredRamBytes = requiredRamBytes
            )
        }

        // 3. Active media playback check (YouTube / video / games / music)
        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audio != null && audio.isMusicActive) {
            val reason = "Active media playback detected"
            Log.d(TAG, "Deferred ${spec.id}: $reason")
            return ReadinessResult(
                ready = false,
                reason = reason,
                availRamBytes = availRamBytes,
                requiredRamBytes = requiredRamBytes
            )
        }

        // 4. Optional CPU busy ratio check via /proc/stat (fails open cleanly if SELinux denies access)
        val cpuBusy = sampleCpuBusyRatio()
        if (cpuBusy != null && cpuBusy > CPU_BUSY_THRESHOLD) {
            val reason = "High CPU usage (${(cpuBusy * 100).toInt()}%)"
            Log.d(TAG, "Deferred ${spec.id}: $reason")
            return ReadinessResult(
                ready = false,
                reason = reason,
                availRamBytes = availRamBytes,
                requiredRamBytes = requiredRamBytes,
                cpuBusyRatio = cpuBusy
            )
        }

        Log.d(
            TAG,
            "Ready for ${spec.id}: ${LocalModelSupport.formatBytes(availRamBytes)} free RAM" +
                (if (lowRamDevice) " (low-RAM mode)" else "") +
                (cpuBusy?.let { ", cpu=${(it * 100).toInt()}%" } ?: "")
        )
        return ReadinessResult(
            ready = true,
            availRamBytes = availRamBytes,
            requiredRamBytes = requiredRamBytes,
            cpuBusyRatio = cpuBusy
        )
    }

    fun requiredFreeRamBytes(spec: LocalModelSpec, lowRamDevice: Boolean = false): Long {
        return when (spec.tier) {
            LocalModelTier.LITE -> if (lowRamDevice) {
                MIN_RAM_LITE_LOW_RAM_DEVICE_BYTES
            } else {
                MIN_RAM_LITE_MODEL_BYTES
            }
            LocalModelTier.STANDARD -> maxOf(MIN_RAM_STANDARD_MODEL_BYTES, (spec.sizeBytes * 0.70).toLong())
            LocalModelTier.ADVANCED -> maxOf(MIN_RAM_ADVANCED_MODEL_BYTES, (spec.sizeBytes * 0.75).toLong())
        }
    }

    private suspend fun sampleCpuBusyRatio(): Float? {
        return runCatching {
            val first = readProcStat() ?: return null
            delay(CPU_SAMPLE_DELAY_MS)
            val second = readProcStat() ?: return null
            val totalDelta = second.total - first.total
            val idleDelta = second.idle - first.idle
            if (totalDelta <= 0L) return null
            ((totalDelta - idleDelta).toFloat() / totalDelta.toFloat()).coerceIn(0f, 1f)
        }.getOrNull()
    }

    private data class CpuSample(val total: Long, val idle: Long)

    private fun readProcStat(): CpuSample? {
        val line = File("/proc/stat").bufferedReader().use { it.readLine() } ?: return null
        if (!line.startsWith("cpu ")) return null
        val parts = line.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
        if (parts.size < 4) return null
        val idle = parts[3] + (parts.getOrNull(4) ?: 0L)
        val total = parts.sum()
        return CpuSample(total = total, idle = idle)
    }
}
