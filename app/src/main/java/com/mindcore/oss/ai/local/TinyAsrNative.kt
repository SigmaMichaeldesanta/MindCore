package com.mindcore.oss.ai.local

/**
 * Low-level JNI bridge to `libtinyasr_jni.so` (Telegram's TinyASR + Silero VAD + TinyLID + TinyPar).
 */
internal object TinyAsrNative {
    @Volatile
    private var loaded: Boolean = false

    @Volatile
    private var loadError: Throwable? = null

    fun ensureLoaded(): Result<Unit> {
        if (loaded) return Result.success(Unit)
        synchronized(this) {
            if (loaded) return Result.success(Unit)
            return runCatching {
                System.loadLibrary("tinyasr_jni")
                loaded = true
                loadError = null
            }.onFailure { err ->
                loadError = err
            }
        }
    }

    fun isAvailable(): Boolean = ensureLoaded().isSuccess

    fun lastLoadError(): Throwable? = loadError

    @JvmStatic
    external fun nativeVersion(): Int

    @JvmStatic
    external fun nativeLoadModel(
        asrPath: String,
        vadPath: String,
        paraPath: String?,
        requestedThreads: Int
    ): Long

    @JvmStatic
    external fun nativeFreeModel(handle: Long)

    @JvmStatic
    external fun nativeGetLanguages(handle: Long): Array<String>

    @JvmStatic
    external fun nativeTranscribePcm(
        handle: Long,
        pcm: FloatArray,
        lang: String,
        beam: Int
    ): String

    @JvmStatic
    external fun nativeLoadLid(
        lidPath: String,
        vadPath: String?
    ): Long

    @JvmStatic
    external fun nativeFreeLid(handle: Long)

    @JvmStatic
    external fun nativeDetectLanguage(
        lidHandle: Long,
        pcm: FloatArray,
        candidates: String?
    ): String?
}
