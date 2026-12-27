package com.mindcore.oss.ai.local

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.core.content.ContextCompat
import java.io.File
import java.util.Locale

enum class RamCompatibility(val label: String) {
    SMOOTH("Smooth"),
    TIGHT_RAM("Tight RAM"),
    HIGH_RAM("High RAM")
}

enum class TierCompatibility(val label: String) {
    SUPPORTED("Supported"),
    WARNING("Caution (< 8 GB)"),
    LOCKED("Locked")
}

object LocalModelSupport {
    private const val MODELS_FOLDER = "models"
    const val PUBLIC_APP_FOLDER = "MindCore"
    private const val BYTES_PER_MIB = 1024.0 * 1024.0
    private const val BYTES_PER_GIB = 1024.0 * 1024.0 * 1024.0
    private const val GIB_LONG = 1024L * 1024L * 1024L

    const val STANDARD_MIN_RAM_GB = 6.0
    const val STANDARD_RECOMMENDED_RAM_GB = 8.0
    const val ADVANCED_MIN_RAM_GB = 11.0

    @Volatile
    private var cachedIsAdrenoGpu: Boolean? = null

    private val legacyArtifactFilenames = listOf(
        "LFM2.5-350M_int4_v0200.litertlm",
        "gemma3-270m-it-q8.litertlm",
        "gemma3-1b-it-int4.litertlm",
        "Qwen3.5-0.8B_int8_gpu_composite_v0200.litertlm",
        "Qwen3.5-0.8B_dynamic_wi8_afp32.litertlm",
        "Qwen3.5-2B_int8.litertlm",
        "Qwen3.5-2B_int8_fp16_gpu_composite_v0200.litertlm",
        "Qwen3.5-2B-VL_int8.litertlm",
        "Qwen3.5-4B_mixed_int4.litertlm",
        "Qwen3.5-4B_mixed_int4_gpu_composite_v0200.litertlm"
    )

    /** Default persistent directory in public internal storage: `/storage/emulated/0/MindCore/models`. */
    fun defaultPublicModelsDir(): File {
        @Suppress("DEPRECATION")
        return File(Environment.getExternalStorageDirectory(), "$PUBLIC_APP_FOLDER/$MODELS_FOLDER")
    }

    /** Internal app-private fallback directory (wiped on uninstall). */
    fun internalFallbackModelsDir(context: Context): File {
        return File(context.applicationContext.filesDir, MODELS_FOLDER).apply {
            if (!exists()) mkdirs()
        }
    }

    fun hasPublicStoragePermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Resolves a SAF document tree URI (from OpenDocumentTree) into a real POSIX path
     * for primary/external storage so LiteRT-LM's C++ engine can open files directly.
     */
    fun resolveTreeUriToPath(treeUri: Uri): String? {
        val docId = runCatching {
            android.provider.DocumentsContract.getTreeDocumentId(treeUri)
        }.getOrNull() ?: return null
        val parts = docId.split(":")
        val volume = parts.firstOrNull().orEmpty()
        val relative = parts.getOrNull(1).orEmpty().trim('/')
        @Suppress("DEPRECATION")
        val root = when {
            volume.equals("primary", ignoreCase = true) -> Environment.getExternalStorageDirectory().absolutePath
            volume.isNotBlank() -> "/storage/$volume"
            else -> return null
        }
        return if (relative.isEmpty()) root else "$root/$relative"
    }

    /**
     * Active storage directory for downloading & loading local AI models.
     * Prefers the user-chosen persistent folder, then `/storage/emulated/0/MindCore/models`
     * (survives uninstall!), and only falls back to app-private storage if storage permission
     * is not yet granted.
     */
    fun modelsDir(context: Context): File {
        val customPath = LocalModelPrefs.getInstance(context).getCustomModelsDirPath()
        val preferred = if (!customPath.isNullOrBlank()) {
            File(customPath)
        } else {
            defaultPublicModelsDir()
        }
        if (hasPublicStoragePermission(context)) {
            val ready = runCatching {
                if (!preferred.exists()) preferred.mkdirs()
                preferred.exists() && preferred.isDirectory && preferred.canWrite()
            }.getOrDefault(false)
            if (ready) return preferred
        }
        return internalFallbackModelsDir(context)
    }

    fun effectiveModelsDisplayPath(context: Context): String {
        val customPath = LocalModelPrefs.getInstance(context).getCustomModelsDirPath()
        return if (!customPath.isNullOrBlank()) {
            customPath
        } else {
            defaultPublicModelsDir().absolutePath
        }
    }

    private fun searchCandidateDirs(context: Context): List<File> {
        val list = mutableListOf<File>()
        val customPath = LocalModelPrefs.getInstance(context).getCustomModelsDirPath()
        if (!customPath.isNullOrBlank()) list.add(File(customPath))
        list.add(defaultPublicModelsDir())
        list.add(internalFallbackModelsDir(context))
        return list.distinctBy { it.absolutePath }
    }

    private fun findExistingArtifactFile(context: Context, filename: String, expectedBytes: Long): File? {
        for (dir in searchCandidateDirs(context)) {
            val candidate = File(dir, filename)
            if (isValidFile(candidate, expectedBytes)) return candidate
        }
        return null
    }

    /**
     * Moves any models currently in app-private `filesDir/models/` into the persistent
     * public folder (`MindCore/models/` or custom path) once storage permission is granted.
     */
    fun migrateInternalModelsToPublic(context: Context): Int {
        if (!hasPublicStoragePermission(context)) return 0
        val targetDir = modelsDir(context)
        val internalDir = internalFallbackModelsDir(context)
        if (targetDir.absolutePath == internalDir.absolutePath) return 0
        var moved = 0
        internalDir.listFiles()?.forEach { file ->
            if (!file.isFile || file.name.endsWith(".part")) return@forEach
            val dest = File(targetDir, file.name)
            runCatching {
                if (!dest.exists()) {
                    if (!file.renameTo(dest)) {
                        file.copyTo(dest, overwrite = false)
                        file.delete()
                    }
                    moved++
                }
            }
        }
        return moved
    }

    fun modelFile(
        context: Context,
        spec: LocalModelSpec,
        useAdrenoGpu: Boolean = false
    ): File {
        val targetName = if (useAdrenoGpu && !spec.adrenoGpuFilename.isNullOrBlank()) {
            spec.adrenoGpuFilename
        } else {
            spec.localFilename
        }
        return File(modelsDir(context), targetName)
    }

    fun partialFile(
        context: Context,
        spec: LocalModelSpec,
        useAdrenoGpu: Boolean = false
    ): File {
        return File(modelsDir(context), "${modelFile(context, spec, useAdrenoGpu).name}.part")
    }

    fun artifactFile(context: Context, file: ModelArtifactFile): File {
        return File(modelsDir(context), file.localFilename)
    }

    fun artifactPartialFile(context: Context, file: ModelArtifactFile): File {
        return File(modelsDir(context), "${file.localFilename}.part")
    }

    fun adrenoGpuFile(context: Context, spec: LocalModelSpec): File? {
        val adrenoName = spec.adrenoGpuFilename ?: return null
        return File(modelsDir(context), adrenoName)
    }

    fun adrenoGpuPartialFile(context: Context, spec: LocalModelSpec): File? {
        val adrenoName = spec.adrenoGpuFilename ?: return null
        return File(modelsDir(context), "$adrenoName.part")
    }

    fun isModelDownloaded(context: Context, spec: LocalModelSpec): Boolean {
        if (spec.isBuiltIn) return true
        if (spec.additionalFiles.isNotEmpty()) {
            return spec.allArtifactFiles.all { artifact ->
                findExistingArtifactFile(context, artifact.localFilename, artifact.sizeBytes) != null
            }
        }
        if (findExistingArtifactFile(context, spec.localFilename, spec.sizeBytes) != null) return true
        val adrenoName = spec.adrenoGpuFilename
        val adrenoSize = spec.adrenoGpuSizeBytes ?: 0L
        return !adrenoName.isNullOrBlank() && findExistingArtifactFile(context, adrenoName, adrenoSize) != null
    }

    fun resolveLocalModelFile(
        context: Context,
        spec: LocalModelSpec,
        preferAdrenoGpu: Boolean = false
    ): File? {
        if (spec.isBuiltIn) return null
        if (spec.additionalFiles.isNotEmpty()) {
            val allPresent = spec.allArtifactFiles.all { artifact ->
                findExistingArtifactFile(context, artifact.localFilename, artifact.sizeBytes) != null
            }
            return if (allPresent) findExistingArtifactFile(context, spec.localFilename, spec.sizeBytes) else null
        }
        if (preferAdrenoGpu) {
            val adrenoName = spec.adrenoGpuFilename
            val adrenoSize = spec.adrenoGpuSizeBytes ?: 0L
            if (!adrenoName.isNullOrBlank()) {
                findExistingArtifactFile(context, adrenoName, adrenoSize)?.let { return it }
            }
        }
        return findExistingArtifactFile(context, spec.localFilename, spec.sizeBytes)
    }

    fun resolveAdditionalModelFiles(context: Context, spec: LocalModelSpec): List<File>? {
        if (spec.additionalFiles.isEmpty()) return emptyList()
        val files = spec.additionalFiles.map { artifact ->
            findExistingArtifactFile(context, artifact.localFilename, artifact.sizeBytes) ?: return null
        }
        return files
    }

    fun resolveNamedArtifactFile(context: Context, localFilename: String): File? {
        for (dir in searchCandidateDirs(context)) {
            val candidate = File(dir, localFilename)
            if (candidate.exists() && candidate.isFile && candidate.length() > 0L) {
                return candidate
            }
        }
        return null
    }

    fun isValidFile(file: File, expectedBytes: Long): Boolean {
        if (!file.exists() || !file.isFile) return false
        val len = file.length()
        if (len <= 0L) return false
        if (expectedBytes <= 0L) return true
        return len >= (expectedBytes * 0.98).toLong()
    }

    /**
     * Deletes all downloaded artifact files, any `.part` files, optional Adreno GPU variant files,
     * and matching cache entries in `context.cacheDir`.
     */
    fun clearModelAndCache(context: Context, spec: LocalModelSpec): Boolean {
        if (spec.isBuiltIn) return false
        var deletedAny = false
        val keepShared = LocalModelCatalog.allModels.any { other ->
            other.id != spec.id &&
                other.role == spec.role &&
                other.additionalFiles.any { it.isShared } &&
                isModelDownloaded(context, other)
        }
        val targets = buildList {
            for (dir in searchCandidateDirs(context)) {
                for (artifact in spec.allArtifactFiles) {
                    if (artifact.isShared && keepShared) continue
                    add(File(dir, artifact.localFilename))
                    add(File(dir, "${artifact.localFilename}.part"))
                    add(File(dir, "${artifact.localFilename}.gz.part"))
                }
                spec.adrenoGpuFilename?.let { adrenoName ->
                    add(File(dir, adrenoName))
                    add(File(dir, "$adrenoName.part"))
                }
            }
        }
        for (file in targets) {
            if (file.exists() && file.delete()) {
                deletedAny = true
            }
        }

        val stems = buildList {
            for (artifact in spec.allArtifactFiles) {
                if (artifact.localFilename.isNotBlank()) {
                    add(artifact.localFilename)
                    add(artifact.localFilename.substringBeforeLast('.'))
                }
            }
            spec.adrenoGpuFilename?.let {
                add(it)
                add(it.substringBeforeLast('.'))
            }
        }.filter { it.isNotBlank() }.distinct()

        val cacheDir = context.applicationContext.cacheDir
        if (cacheDir.exists() && stems.isNotEmpty()) {
            cacheDir.listFiles()?.forEach { child ->
                if (stems.any { stem -> child.name.contains(stem, ignoreCase = true) }) {
                    if (child.deleteRecursively()) {
                        deletedAny = true
                    }
                }
            }
        }
        return deletedAny
    }

    /**
     * Removes deprecated model files left over from earlier app versions.
     * Safe to invoke from a background dispatcher.
     */
    fun cleanupLegacyRemovedArtifacts(context: Context): Int {
        val dir = modelsDir(context)
        var removedCount = 0
        for (name in legacyArtifactFilenames) {
            val file = File(dir, name)
            if (file.exists() && file.delete()) removedCount++
            val part = File(dir, "$name.part")
            if (part.exists() && part.delete()) removedCount++
        }
        return removedCount
    }

    fun totalDeviceRamBytes(context: Context): Long {
        val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return 0L
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.totalMem
    }

    fun totalDeviceRamGb(context: Context): Double {
        return totalDeviceRamBytes(context) / BYTES_PER_GIB
    }

    /**
     * Exact Section 4.7 RAM gating rules:
     * - `< 6 GB`  -> `LITE` only
     * - `6 GB .. < 11 GB` -> `LITE` + `STANDARD` (warn if `< 8 GB`)
     * - `>= 11 GB` -> All tiers (`LITE`, `STANDARD`, `ADVANCED`)
     */
    fun allowedTiers(totalRamGb: Double): List<LocalModelTier> {
        return LocalModelTier.entries.filter { tier ->
            tierCompatibility(tier, totalRamGb) != TierCompatibility.LOCKED
        }
    }

    fun allowedTiers(context: Context): List<LocalModelTier> {
        return allowedTiers(totalDeviceRamGb(context))
    }

    fun tierCompatibility(tier: LocalModelTier, totalRamGb: Double): TierCompatibility {
        if (totalRamGb <= 0.0) {
            return if (tier == LocalModelTier.LITE) TierCompatibility.SUPPORTED else TierCompatibility.LOCKED
        }
        return when (tier) {
            LocalModelTier.LITE -> TierCompatibility.SUPPORTED
            LocalModelTier.STANDARD -> when {
                totalRamGb >= STANDARD_RECOMMENDED_RAM_GB -> TierCompatibility.SUPPORTED
                totalRamGb >= STANDARD_MIN_RAM_GB -> TierCompatibility.WARNING
                else -> TierCompatibility.LOCKED
            }
            LocalModelTier.ADVANCED -> when {
                totalRamGb >= ADVANCED_MIN_RAM_GB -> TierCompatibility.SUPPORTED
                else -> TierCompatibility.LOCKED
            }
        }
    }

    fun tierCompatibility(context: Context, tier: LocalModelTier): TierCompatibility {
        return tierCompatibility(tier, totalDeviceRamGb(context))
    }

    fun isTierAllowed(tier: LocalModelTier, totalRamGb: Double): Boolean {
        return tierCompatibility(tier, totalRamGb) != TierCompatibility.LOCKED
    }

    fun recommendedTier(totalRamGb: Double): LocalModelTier {
        return when {
            totalRamGb >= ADVANCED_MIN_RAM_GB -> LocalModelTier.ADVANCED
            totalRamGb >= STANDARD_RECOMMENDED_RAM_GB -> LocalModelTier.STANDARD
            else -> LocalModelTier.LITE
        }
    }

    fun ramCompatibilityFor(context: Context, spec: LocalModelSpec): RamCompatibility {
        if (spec.isBuiltIn) return RamCompatibility.SMOOTH
        val totalRamBytes = totalDeviceRamBytes(context)
        if (totalRamBytes <= 0L) return RamCompatibility.TIGHT_RAM

        val totalGb = totalRamBytes / BYTES_PER_GIB
        if (spec.role == LocalModelRole.MAIN_LLM) {
            return when (tierCompatibility(spec.tier, totalGb)) {
                TierCompatibility.SUPPORTED -> RamCompatibility.SMOOTH
                TierCompatibility.WARNING -> RamCompatibility.TIGHT_RAM
                TierCompatibility.LOCKED -> RamCompatibility.HIGH_RAM
            }
        }
        val requiredGb = spec.recommendedMinRamGb.toDouble()
        return when {
            totalGb >= requiredGb + 2.0 -> RamCompatibility.SMOOTH
            totalGb >= requiredGb - 0.5 -> RamCompatibility.TIGHT_RAM
            else -> RamCompatibility.HIGH_RAM
        }
    }

    /**
     * Conservative, crash-safe Adreno GPU detector. Avoids raw `glGetString` calls because
     * invoking GLES without an active EGL context triggers a native SIGSEGV in `libGLESv1_CM.so`
     * on Android 11 devices. Returns true only when an Adreno GPU / Qualcomm SoC is positively
     * identified, so universal INT8 artifacts remain the safe default elsewhere.
     */
    fun detectIsAdrenoGpu(): Boolean {
        cachedIsAdrenoGpu?.let { return it }
        val detected = runCatching {
            val eglProp = readSystemProperty("ro.hardware.egl")
            val vulkanProp = readSystemProperty("ro.hardware.vulkan")
            if (
                eglProp.contains("adreno", ignoreCase = true) ||
                vulkanProp.contains("adreno", ignoreCase = true)
            ) {
                return@runCatching true
            }
            if (
                Build.HARDWARE.contains("qcom", ignoreCase = true) ||
                Build.HARDWARE.contains("adreno", ignoreCase = true) ||
                Build.BOARD.contains("adreno", ignoreCase = true)
            ) {
                return@runCatching true
            }
            val adrenoPaths = listOf(
                "/dev/kgsl-3d0",
                "/vendor/lib64/egl/libEGL_adreno.so",
                "/vendor/lib64/egl/libGLESv2_adreno.so",
                "/system/vendor/lib64/egl/libEGL_adreno.so"
            )
            if (adrenoPaths.any { runCatching { File(it).exists() }.getOrDefault(false) }) {
                return@runCatching true
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val socManufacturer = Build.SOC_MANUFACTURER
                if (
                    socManufacturer.equals("QTI", ignoreCase = true) ||
                    socManufacturer.equals("Qualcomm", ignoreCase = true)
                ) {
                    return@runCatching true
                }
            }
            false
        }.getOrDefault(false)
        cachedIsAdrenoGpu = detected
        return detected
    }

    private fun readSystemProperty(key: String): String {
        return runCatching {
            val cls = Class.forName("android.os.SystemProperties")
            val get = cls.getMethod("get", String::class.java, String::class.java)
            (get.invoke(null, key, "") as? String).orEmpty()
        }.getOrDefault("")
    }

    fun availableStorageBytes(context: Context): Long {
        return runCatching {
            val dir = modelsDir(context)
            StatFs(dir.absolutePath).availableBytes
        }.getOrDefault(0L)
    }

    fun usedModelsBytes(context: Context): Long {
        return runCatching {
            searchCandidateDirs(context)
                .flatMap { dir -> dir.listFiles()?.toList().orEmpty() }
                .filter { it.isFile && !it.name.endsWith(".part") }
                .distinctBy { it.name }
                .sumOf { it.length() }
        }.getOrDefault(0L)
    }

    fun requiredStorageBytes(spec: LocalModelSpec, useAdrenoGpu: Boolean = false): Long {
        if (spec.isBuiltIn) return 0L
        val modelBytes = if (useAdrenoGpu && spec.adrenoGpuSizeBytes != null) {
            spec.adrenoGpuSizeBytes
        } else {
            spec.totalDownloadBytes
        }
        return modelBytes + spec.extraCacheHeadroomBytes
    }

    fun hasEnoughStorage(
        context: Context,
        spec: LocalModelSpec,
        useAdrenoGpu: Boolean = false
    ): Boolean {
        if (spec.isBuiltIn) return true
        return availableStorageBytes(context) >= requiredStorageBytes(spec, useAdrenoGpu)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MiB"
        return when {
            bytes >= GIB_LONG -> String.format(Locale.US, "%.2f GiB", bytes / BYTES_PER_GIB)
            bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MiB", bytes / BYTES_PER_MIB)
            bytes >= 1024L -> String.format(Locale.US, "%.0f KiB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}
