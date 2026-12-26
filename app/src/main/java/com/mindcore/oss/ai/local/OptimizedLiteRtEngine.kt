package com.mindcore.oss.ai.local

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.RepetitionPenaltyConfig
import com.google.ai.edge.litertlm.SpeculativeDecodingConfig
import com.google.ai.edge.litertlm.SpeculativeDecodingMode
import com.google.ai.edge.litertlm.ThinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Single-threaded, memory-safe LiteRT-LM 0.21.0 inference engine wrapper.
 *
 * Guarantees & Section 4 guardrails:
 * - ALL `initialize()`, `createConversation()`, `sendMessageAsync()`, `cancelProcess()`,
 *   and `close()` calls execute on a dedicated single-thread executor.
 * - Atomic closed guards prevent double-closing or closing an uninitialized engine.
 * - Explicit GPU-to-CPU fallback around `Engine.initialize()` with failure logging and
 *   safe partial-handle cleanup.
 * - Pins `visionBackend = Backend.CPU()` for `LFM2.5-VL` models (`450M`, `3B`, `450M-Extract`).
 * - Locks `Gemma 3 1B IT` (`disableNpu = true`) strictly to `Backend.GPU()` / `Backend.CPU()`.
 * - Never runs Adreno-only `Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm` on ARM CPU; uses
 *   universal INT8 `Qwen3_1.7B.litertlm` unless Adreno GPU is explicitly detected.
 * - Enforces tier `maxNumTokens` caps (`LITE = 2048`, `STANDARD = 4096`, `ADVANCED = 4096`),
 *   defaults `Qwen3-0.6B` to `enableThinking = false`, and enforces `maxTokens >= 2048` for
 *   `Qwen3-4B-Thinking-2507`.
 * - Enables `SpeculativeDecodingConfig(mode = SpeculativeDecodingMode.ON)` on GPU for
 *   `Gemma 4 E2B IT` and `Gemma 4 E4B IT` (with safe fallback to GPU without MTP, then CPU).
 * - Registers `ComponentCallbacks2` (`onTrimMemory`) + configurable idle auto-unload timer.
 */
class OptimizedLiteRtEngine private constructor(context: Context) : ComponentCallbacks2 {
    private val appContext = context.applicationContext
    private val prefs = LocalModelPrefs.getInstance(appContext)

    private val engineExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "MindCore-LiteRT-Engine").apply { isDaemon = true }
    }
    private val timerExecutor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "MindCore-LiteRT-IdleTimer").apply { isDaemon = true }
    }

    private val _loadedModelId = MutableStateFlow<String?>(null)
    val loadedModelId: StateFlow<String?> = _loadedModelId.asStateFlow()

    private val _activeBackendLabel = MutableStateFlow<String?>(null)
    val activeBackendLabel: StateFlow<String?> = _activeBackendLabel.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val activeConversation = AtomicReference<GuardedConversation?>(null)
    private val idleUnloadFuture = AtomicReference<ScheduledFuture<*>?>(null)
    private val backgroundWatchdogFuture = AtomicReference<ScheduledFuture<*>?>(null)
    private val backgroundRequestActive = AtomicBoolean(false)
    private val backgroundAbortReason = AtomicReference<String?>(null)
    private val inFlightRequests = AtomicInteger(0)

    class BackgroundPreemptedException(val reason: String) :
        CancellationException("Background AI preempted: $reason")

    @Volatile
    private var activeEngine: GuardedEngine? = null

    @Volatile
    private var loadedWithVision: Boolean = false

    @Volatile
    private var loadedFilePath: String? = null

    @Volatile
    private var loadedRequestedFilePath: String? = null

    @Volatile
    private var loadedMaxNumTokens: Int = 0

    @Volatile
    private var loadedOnGpu: Boolean = false

    init {
        appContext.registerComponentCallbacks(this)
    }

    private data class InitAttempt(
        val label: String,
        val file: File,
        val backend: Backend,
        val speculativeDecodingConfig: SpeculativeDecodingConfig? = null
    )

    private class GuardedEngine(val engine: Engine, val initialized: Boolean) {
        private val closed = AtomicBoolean(false)

        fun closeSafely() {
            if (!initialized) return
            if (closed.compareAndSet(false, true)) {
                runCatching { engine.close() }
            }
        }
    }

    private class GuardedConversation(val conversation: Conversation) {
        private val closed = AtomicBoolean(false)

        fun cancelSafely() {
            if (!closed.get()) {
                runCatching { conversation.cancelProcess() }
            }
        }

        fun closeSafely() {
            if (closed.compareAndSet(false, true)) {
                runCatching { conversation.close() }
            }
        }
    }

    suspend fun ensureLoaded(
        spec: LocalModelSpec,
        backendPreference: LocalBackendPreference = prefs.getBackendPreference(),
        enableVision: Boolean = false
    ): Result<Unit> {
        val prepared = prepareLoadRequest(spec, backendPreference)
            ?: return resolveLoadFailure(spec, backendPreference)
        return submitGuardedRequest {
            ensureLoadedLocked(
                spec = spec,
                prepared = prepared,
                backendPreference = backendPreference,
                enableVision = enableVision,
                forceCpu = false
            )
        }
    }

    suspend fun generateText(
        spec: LocalModelSpec,
        systemPrompt: String,
        userPrompt: String,
        maxOutputTokens: Int = DEFAULT_MAX_OUTPUT_TOKENS,
        enableThinking: Boolean? = null,
        isBackgroundTask: Boolean = false,
        onToken: ((String) -> Unit)? = null
    ): Result<String> {
        return runGeneration(
            spec = spec,
            enableVision = false,
            systemPrompt = systemPrompt,
            maxOutputTokens = maxOutputTokens,
            enableThinking = enableThinking,
            isBackgroundTask = isBackgroundTask,
            charLimitMultiplier = 6,
            onToken = onToken,
            repetitionPenaltyConfig = DEFAULT_REPETITION_PENALTY_CONFIG,
            sendMessage = { conv, penalty ->
                conv.sendMessageAsync(
                    userPrompt,
                    repetitionPenaltyConfig = penalty
                )
            }
        )
    }

    suspend fun generateWithImage(
        spec: LocalModelSpec,
        imageBytes: ByteArray,
        systemPrompt: String,
        userPrompt: String,
        maxOutputTokens: Int = DEFAULT_MAX_OUTPUT_TOKENS,
        enableThinking: Boolean? = null
    ): Result<String> {
        if (!spec.isMultimodal) {
            return Result.failure(IllegalArgumentException("${spec.displayName} does not support image input."))
        }
        val message = Message.user(
            Contents.of(
                Content.ImageBytes(imageBytes),
                Content.Text(userPrompt)
            )
        )
        return runGeneration(
            spec = spec,
            enableVision = true,
            systemPrompt = systemPrompt,
            maxOutputTokens = maxOutputTokens,
            enableThinking = enableThinking,
            isBackgroundTask = false,
            charLimitMultiplier = 8,
            onToken = null,
            repetitionPenaltyConfig = DEFAULT_REPETITION_PENALTY_CONFIG,
            sendMessage = { conv, penalty ->
                conv.sendMessageAsync(
                    message,
                    repetitionPenaltyConfig = penalty
                )
            }
        )
    }

    private data class PreparedLoad(
        val modelFile: File,
        val cpuFallbackFile: File?,
        val isAdrenoGpu: Boolean,
        val maxNumTokens: Int
    )

    private fun prepareLoadRequest(
        spec: LocalModelSpec,
        backendPreference: LocalBackendPreference,
        isBackgroundTask: Boolean = false
    ): PreparedLoad? {
        if (spec.isBuiltIn) return null
        val isAdrenoGpu = LocalModelSupport.detectIsAdrenoGpu()
        val preferAdrenoVariant = isAdrenoGpu && backendPreference != LocalBackendPreference.CPU
        val modelFile = LocalModelSupport.resolveLocalModelFile(
            appContext,
            spec,
            preferAdrenoGpu = preferAdrenoVariant
        ) ?: return null
        val isAdrenoInt4Artifact = isAdrenoInt4File(spec, modelFile)
        if (isAdrenoInt4Artifact && (!isAdrenoGpu || backendPreference == LocalBackendPreference.CPU)) {
            return null
        }
        val universalCpuFallbackFile = if (isAdrenoInt4Artifact) {
            LocalModelSupport.resolveLocalModelFile(appContext, spec, preferAdrenoGpu = false)
                ?.takeUnless { isAdrenoInt4File(spec, it) }
        } else {
            modelFile
        }
        return PreparedLoad(
            modelFile = modelFile,
            cpuFallbackFile = universalCpuFallbackFile,
            isAdrenoGpu = isAdrenoGpu,
            maxNumTokens = resolveMaxNumTokens(spec, isBackgroundTask)
        )
    }

    private fun resolveLoadFailure(
        spec: LocalModelSpec,
        backendPreference: LocalBackendPreference
    ): Result<Nothing> {
        if (spec.isBuiltIn) {
            return Result.failure(IllegalArgumentException("${spec.displayName} is built-in and does not use LiteRT-LM."))
        }
        val isAdrenoGpu = LocalModelSupport.detectIsAdrenoGpu()
        val preferAdrenoVariant = isAdrenoGpu && backendPreference != LocalBackendPreference.CPU
        val modelFile = LocalModelSupport.resolveLocalModelFile(
            appContext,
            spec,
            preferAdrenoGpu = preferAdrenoVariant
        )
        if (modelFile != null && isAdrenoInt4File(spec, modelFile) && (!isAdrenoGpu || backendPreference == LocalBackendPreference.CPU)) {
            return Result.failure(
                IllegalStateException(
                    "${spec.displayName} INT4 artifact (${modelFile.name}) is restricted to Adreno GPU; use universal INT8 (${spec.filename}) on CPU/non-Adreno devices."
                )
            )
        }
        val adrenoOnlyOnDisk = !spec.adrenoGpuFilename.isNullOrBlank() &&
            LocalModelSupport.adrenoGpuFile(appContext, spec)?.let {
                LocalModelSupport.isValidFile(it, spec.adrenoGpuSizeBytes ?: 0L)
            } == true
        val msg = if (adrenoOnlyOnDisk) {
            "${spec.displayName} Adreno INT4 artifact (${spec.adrenoGpuFilename}) cannot run on ARM CPU; download the universal INT8 build (${spec.filename})."
        } else {
            "${spec.displayName} is not downloaded yet."
        }
        return Result.failure(IllegalStateException(msg))
    }

    private fun ensureLoadedLocked(
        spec: LocalModelSpec,
        prepared: PreparedLoad,
        backendPreference: LocalBackendPreference,
        enableVision: Boolean,
        forceCpu: Boolean
    ): GuardedEngine {
        val existing = activeEngine
        val reuseBackendAllowed = !forceCpu || !loadedOnGpu
        if (
            existing != null &&
            reuseBackendAllowed &&
            _loadedModelId.value == spec.id &&
            (loadedFilePath == prepared.modelFile.absolutePath || loadedRequestedFilePath == prepared.modelFile.absolutePath) &&
            loadedWithVision == enableVision &&
            loadedMaxNumTokens == prepared.maxNumTokens
        ) {
            Log.d(TAG, "Reusing loaded engine for ${spec.id} on ${_activeBackendLabel.value} (vision=$enableVision)")
            return existing
        }

        closeCurrentLocked(if (forceCpu) "force_cpu_fallback" else "reload_${spec.id}")
        val effectivePreference = if (forceCpu) LocalBackendPreference.CPU else backendPreference
        val attempts = resolveInitAttempts(
            spec = spec,
            primaryFile = prepared.modelFile,
            cpuFallbackFile = prepared.cpuFallbackFile,
            preference = effectivePreference,
            isAdrenoGpu = prepared.isAdrenoGpu
        )
        if (attempts.isEmpty()) {
            throw IllegalStateException(
                "${spec.displayName} cannot initialize on CPU without universal INT8 artifact (${spec.filename})."
            )
        }

        var lastError: Throwable? = null
        for ((index, attempt) in attempts.withIndex()) {
            val safeBackend = enforceBackendGuardrails(spec, attempt.backend)
            val visionBackend = resolveVisionBackend(spec, safeBackend, enableVision)
            var candidateEngine: Engine? = null
            var initialized = false
            val startMs = System.currentTimeMillis()
            try {
                Log.i(
                    TAG,
                    "Initializing ${spec.id} (${attempt.file.name}) on ${attempt.label} " +
                        "vision=${visionBackend?.javaClass?.simpleName ?: "OFF"} " +
                        "maxNumTokens=${prepared.maxNumTokens} " +
                        "speculative=${attempt.speculativeDecodingConfig?.mode ?: "OFF"}"
                )
                val config = EngineConfig(
                    modelPath = attempt.file.absolutePath,
                    backend = safeBackend,
                    visionBackend = visionBackend,
                    audioBackend = null,
                    maxNumTokens = prepared.maxNumTokens,
                    cacheDir = appContext.cacheDir.path,
                    speculativeDecodingConfig = attempt.speculativeDecodingConfig
                )
                candidateEngine = Engine(config)
                candidateEngine.initialize()
                if (!candidateEngine.isInitialized()) {
                    throw IllegalStateException("Engine.initialize() returned without initializing ${spec.displayName}.")
                }
                initialized = true

                val guarded = GuardedEngine(candidateEngine, initialized = true)
                activeEngine = guarded
                _loadedModelId.value = spec.id
                _activeBackendLabel.value = attempt.label
                loadedWithVision = enableVision
                loadedFilePath = attempt.file.absolutePath
                loadedRequestedFilePath = prepared.modelFile.absolutePath
                loadedMaxNumTokens = prepared.maxNumTokens
                loadedOnGpu = safeBackend is Backend.GPU
                Log.i(
                    TAG,
                    "Initialized ${spec.id} on ${attempt.label} in ${System.currentTimeMillis() - startMs}ms"
                )
                return guarded
            } catch (t: Throwable) {
                lastError = t
                val partialInitialized = initialized ||
                    (candidateEngine != null && runCatching { candidateEngine.isInitialized() }.getOrDefault(false))
                if (candidateEngine != null && partialInitialized) {
                    Log.w(TAG, "Closing partially initialized engine handle for ${spec.id} (${attempt.label})")
                    GuardedEngine(candidateEngine, initialized = true).closeSafely()
                }
                val nextAttempt = attempts.getOrNull(index + 1)
                if (nextAttempt != null) {
                    Log.w(
                        TAG,
                        "Engine.initialize() failed for ${spec.id} on ${attempt.label} after ${System.currentTimeMillis() - startMs}ms: " +
                            "${t.message ?: t::class.simpleName}; falling back to ${nextAttempt.label}",
                        t
                    )
                } else {
                    Log.e(
                        TAG,
                        "Engine.initialize() failed for ${spec.id} on final attempt ${attempt.label} after ${System.currentTimeMillis() - startMs}ms: " +
                            "${t.message ?: t::class.simpleName}",
                        t
                    )
                }
            }
        }

        throw lastError ?: IllegalStateException("Failed to initialize ${spec.displayName}.")
    }

    private suspend fun runGeneration(
        spec: LocalModelSpec,
        enableVision: Boolean,
        systemPrompt: String,
        maxOutputTokens: Int,
        enableThinking: Boolean?,
        isBackgroundTask: Boolean,
        charLimitMultiplier: Int,
        onToken: ((String) -> Unit)?,
        repetitionPenaltyConfig: RepetitionPenaltyConfig,
        sendMessage: (Conversation, RepetitionPenaltyConfig) -> kotlinx.coroutines.flow.Flow<Message>
    ): Result<String> {
        val backendPreference = prefs.getBackendPreference()
        val lowRamDevice = LocalReadinessGate.isLowRamDevice(appContext)
        // On < 6 GB devices, avoid starving the GPU compositor during background AUTO summarization.
        val preferCpuForLowRamBg = isBackgroundTask &&
            lowRamDevice &&
            backendPreference == LocalBackendPreference.AUTO

        val prepared = prepareLoadRequest(spec, backendPreference, isBackgroundTask)
            ?: return resolveLoadFailure(spec, backendPreference)

        val thinkingConfig = resolveThinkingConfig(spec, enableThinking)
        val effectiveMaxOutputTokens = resolveMaxOutputTokens(spec, maxOutputTokens, thinkingConfig, isBackgroundTask)

        return submitGuardedRequest {
            val startMs = System.currentTimeMillis()
            if (isBackgroundTask) {
                backgroundAbortReason.set(null)
                backgroundRequestActive.set(true)
                startBackgroundWatchdog(spec)
            }
            var preemptedReason: String? = null
            try {
                // Fast pre-flight check before touching disk/GPU
                if (isBackgroundTask) {
                    LocalReadinessGate.emergencyAbortReason(appContext, spec)?.let { reason ->
                        preemptedReason = reason
                        throw BackgroundPreemptedException(reason)
                    }
                }

                var guardedEngine = ensureLoadedLocked(
                    spec = spec,
                    prepared = prepared,
                    backendPreference = backendPreference,
                    enableVision = enableVision,
                    forceCpu = preferCpuForLowRamBg
                )

                // Re-check immediately after load in case media/memory pressure spiked during init
                if (isBackgroundTask) {
                    val abortAfterLoad = backgroundAbortReason.get()
                        ?: LocalReadinessGate.emergencyAbortReason(appContext, spec)
                    if (abortAfterLoad != null) {
                        preemptedReason = abortAfterLoad
                        throw BackgroundPreemptedException(abortAfterLoad)
                    }
                }

                val conversationConfig = ConversationConfig(
                    systemInstruction = if (systemPrompt.isNotBlank()) Contents.of(systemPrompt) else null,
                    maxOutputToken = effectiveMaxOutputTokens,
                    thinkingConfig = thinkingConfig
                )

                val conversation = try {
                    Log.i(
                        TAG,
                        "Creating conversation for ${spec.id} on ${_activeBackendLabel.value} " +
                            "maxOutput=$effectiveMaxOutputTokens maxNumTokens=${prepared.maxNumTokens} " +
                            "thinking=${thinkingConfig.enableThinking} bg=$isBackgroundTask " +
                            "repetitionPenalty=${repetitionPenaltyConfig.repetitionPenalty} " +
                            "repWindow=${repetitionPenaltyConfig.windowSize}"
                    )
                    guardedEngine.engine.createConversation(conversationConfig)
                } catch (t: Throwable) {
                    val canFallbackToCpu = loadedOnGpu &&
                        prepared.cpuFallbackFile != null &&
                        !isAdrenoInt4File(spec, prepared.cpuFallbackFile)
                    if (!canFallbackToCpu) {
                        Log.e(
                            TAG,
                            "createConversation() failed for ${spec.id} on ${_activeBackendLabel.value}: ${t.message ?: t::class.simpleName}",
                            t
                        )
                        throw t
                    }
                    Log.w(
                        TAG,
                        "createConversation() failed for ${spec.id} on ${_activeBackendLabel.value}: ${t.message ?: t::class.simpleName}; " +
                            "retrying on CPU",
                        t
                    )
                    guardedEngine = ensureLoadedLocked(
                        spec = spec,
                        prepared = prepared,
                        backendPreference = backendPreference,
                        enableVision = enableVision,
                        forceCpu = true
                    )
                    guardedEngine.engine.createConversation(conversationConfig)
                }

                val guardedConv = GuardedConversation(conversation)
                activeConversation.set(guardedConv)
                val output = StringBuilder()

                try {
                    runBlocking {
                        sendMessage(guardedConv.conversation, repetitionPenaltyConfig)
                            .catch { err -> throw err }
                            .collect { message ->
                                if (isBackgroundTask) {
                                    backgroundAbortReason.get()?.let { reason ->
                                        preemptedReason = reason
                                        guardedConv.cancelSafely()
                                        throw BackgroundPreemptedException(reason)
                                    }
                                }
                                val chunk = message.toString()
                                if (chunk.isNotEmpty()) {
                                    output.append(chunk)
                                    onToken?.invoke(chunk)
                                    if (output.length >= effectiveMaxOutputTokens * charLimitMultiplier) {
                                        guardedConv.cancelSafely()
                                    }
                                }
                            }
                    }
                    if (isBackgroundTask) {
                        backgroundAbortReason.get()?.let { reason ->
                            preemptedReason = reason
                            throw BackgroundPreemptedException(reason)
                        }
                    }
                    val result = output.toString().trim()
                    Log.i(
                        TAG,
                        "Generation completed for ${spec.id} on ${_activeBackendLabel.value} " +
                            "in ${System.currentTimeMillis() - startMs}ms, chars=${result.length}"
                    )
                    result
                } catch (t: Throwable) {
                    val abortReason = preemptedReason ?: backgroundAbortReason.get()
                    if (isBackgroundTask && abortReason != null) {
                        preemptedReason = abortReason
                        Log.i(
                            TAG,
                            "Background generation preempted for ${spec.id} after ${System.currentTimeMillis() - startMs}ms: $abortReason"
                        )
                        throw BackgroundPreemptedException(abortReason)
                    }
                    Log.e(
                        TAG,
                        "Generation failed for ${spec.id} on ${_activeBackendLabel.value}: ${t.message ?: t::class.simpleName}",
                        t
                    )
                    throw t
                } finally {
                    activeConversation.compareAndSet(guardedConv, null)
                    guardedConv.closeSafely()
                }
            } finally {
                if (isBackgroundTask) {
                    stopBackgroundWatchdog()
                    val abortReason = preemptedReason ?: backgroundAbortReason.getAndSet(null)
                    backgroundRequestActive.set(false)
                    if (abortReason != null) {
                        closeCurrentLocked("preempted_$abortReason")
                    } else if (lowRamDevice) {
                        // Release 1+ GB model immediately after background work finishes on < 6 GB devices.
                        closeCurrentLocked("low_ram_post_background")
                    }
                }
            }
        }
    }

    private fun startBackgroundWatchdog(spec: LocalModelSpec) {
        stopBackgroundWatchdog()
        val future = timerExecutor.scheduleAtFixedRate({
            if (!backgroundRequestActive.get()) return@scheduleAtFixedRate
            val reason = LocalReadinessGate.emergencyAbortReason(appContext, spec)
            if (reason != null) {
                preemptBackgroundWork(reason)
            }
        }, WATCHDOG_INTERVAL_MS, WATCHDOG_INTERVAL_MS, TimeUnit.MILLISECONDS)
        backgroundWatchdogFuture.set(future)
    }

    private fun stopBackgroundWatchdog() {
        backgroundWatchdogFuture.getAndSet(null)?.cancel(false)
    }

    /**
     * Called immediately when a heavy foreground app (e.g. a game) opens.
     * Preempts any active background inference AND unloads an idle cached engine across
     * all RAM tiers (4 GB, 8 GB, 12 GB+) so games never share memory/GPU/CPU with LiteRT-LM.
     */
    fun notifyHeavyForegroundApp(reason: String) {
        if (backgroundRequestActive.get()) {
            preemptBackgroundWork(reason)
        } else if (inFlightRequests.get() == 0 && activeEngine != null) {
            unloadIfIdle("heavy_fg_$reason")
        }
    }

    private fun preemptBackgroundWork(reason: String) {
        if (!backgroundRequestActive.get()) return
        if (backgroundAbortReason.compareAndSet(null, reason)) {
            Log.i(TAG, "Preempting active background inference: $reason")
            activeConversation.get()?.cancelSafely()
        }
    }

    fun cancelActiveGeneration() {
        val conv = activeConversation.get() ?: return
        timerExecutor.execute {
            conv.cancelSafely()
        }
    }

    fun unload(reason: String = "manual") {
        cancelIdleTimer()
        activeConversation.get()?.cancelSafely()
        engineExecutor.execute {
            closeCurrentLocked(reason)
        }
    }

    private fun unloadIfIdle(reason: String) {
        val activeCount = inFlightRequests.get()
        if (activeCount > 0) {
            Log.i(TAG, "Skipping unload ($reason): $activeCount active request(s) in flight")
            return
        }
        cancelIdleTimer()
        engineExecutor.execute {
            val countOnThread = inFlightRequests.get()
            if (countOnThread > 0) {
                Log.i(TAG, "Skipping queued unload ($reason): $countOnThread active request(s) in flight")
                return@execute
            }
            if (activeEngine != null) {
                closeCurrentLocked(reason)
            }
        }
    }

    private fun closeCurrentLocked(reason: String) {
        val prevModel = _loadedModelId.value
        val prevBackend = _activeBackendLabel.value
        if (prevModel != null || activeEngine != null) {
            Log.i(TAG, "Closing engine (reason=$reason, model=$prevModel, backend=$prevBackend)")
        }
        activeConversation.getAndSet(null)?.let {
            it.cancelSafely()
            it.closeSafely()
        }
        activeEngine?.closeSafely()
        activeEngine = null
        loadedFilePath = null
        loadedRequestedFilePath = null
        loadedWithVision = false
        loadedMaxNumTokens = 0
        loadedOnGpu = false
        _loadedModelId.value = null
        _activeBackendLabel.value = null
    }

    private fun resolveInitAttempts(
        spec: LocalModelSpec,
        primaryFile: File,
        cpuFallbackFile: File?,
        preference: LocalBackendPreference,
        isAdrenoGpu: Boolean
    ): List<InitAttempt> {
        val isAdrenoInt4Artifact = isAdrenoInt4File(spec, primaryFile)
        val allowGpu = !(isAdrenoInt4Artifact && !isAdrenoGpu)

        return when (preference) {
            LocalBackendPreference.CPU -> {
                val targetFile = cpuFallbackFile ?: primaryFile
                listOf(InitAttempt(label = "CPU", file = targetFile, backend = Backend.CPU()))
            }
            LocalBackendPreference.AUTO,
            LocalBackendPreference.GPU -> buildList {
                if (allowGpu) {
                    if (spec.isGemma4) {
                        // Speculative decoding (MTP) is supported in litertlm-android 0.21.0
                        // via EngineConfig.speculativeDecodingConfig for Gemma 4 GPU speedup.
                        add(
                            InitAttempt(
                                label = "GPU (MTP)",
                                file = primaryFile,
                                backend = Backend.GPU(),
                                speculativeDecodingConfig = SpeculativeDecodingConfig(
                                    mode = SpeculativeDecodingMode.ON
                                )
                            )
                        )
                    }
                    add(
                        InitAttempt(
                            label = "GPU",
                            file = primaryFile,
                            backend = Backend.GPU(),
                            speculativeDecodingConfig = null
                        )
                    )
                }
                // Explicit GPU-to-CPU fallback. Never run Adreno INT4 Qwen3-1.7B on ARM CPU.
                if (cpuFallbackFile != null && !isAdrenoInt4File(spec, cpuFallbackFile)) {
                    add(
                        InitAttempt(
                            label = "CPU",
                            file = cpuFallbackFile,
                            backend = Backend.CPU(),
                            speculativeDecodingConfig = null
                        )
                    )
                } else {
                    Log.w(
                        TAG,
                        "Skipping CPU fallback for ${spec.id}: ${primaryFile.name} is an Adreno GPU-only INT4 artifact and universal INT8 (${spec.filename}) is not present."
                    )
                }
            }
        }
    }

    /**
     * Guardrail 3: Lock Gemma 3 1B IT (`disableNpu = true`) strictly to GPU/CPU to avoid
     * LiteRT-LM #3508 (128-token truncation on Qualcomm NPU).
     */
    private fun enforceBackendGuardrails(spec: LocalModelSpec, backend: Backend): Backend {
        if ((spec.disableNpu || spec.id == GEMMA_3_1B_ID) && backend is Backend.NPU) {
            Log.w(TAG, "Blocking Backend.NPU for ${spec.id} (LiteRT-LM #3508); forcing Backend.CPU().")
            return Backend.CPU()
        }
        return backend
    }

    /**
     * Guardrail 2: Pin `visionBackend = Backend.CPU()` for all `LFM2.5-VL` models
     * (`450M`, `3B`, `450M-Extract`) while keeping text decoding on GPU (with CPU fallback).
     */
    private fun resolveVisionBackend(
        spec: LocalModelSpec,
        textBackend: Backend,
        enableVision: Boolean
    ): Backend? {
        if (!enableVision || !spec.isMultimodal) return null
        return if (spec.isLfm25Vl) {
            Backend.CPU()
        } else {
            textBackend
        }
    }

    private fun isAdrenoInt4File(spec: LocalModelSpec, file: File): Boolean {
        val adrenoName = spec.adrenoGpuFilename
        return !adrenoName.isNullOrBlank() && file.name == adrenoName
    }

    /**
     * Guardrail 5: Enforce tier context caps (`LITE = 2048`, `STANDARD = 4096`, `ADVANCED = 4096`)
     * and guarantee `maxTokens >= 2048` for `Qwen3-4B-Thinking-2507`.
     */
    private fun resolveMaxNumTokens(spec: LocalModelSpec, isBackgroundTask: Boolean = false): Int {
        val tierCap = when (spec.tier) {
            LocalModelTier.LITE -> LITE_MAX_TOKENS
            LocalModelTier.STANDARD -> STANDARD_MAX_TOKENS
            LocalModelTier.ADVANCED -> ADVANCED_MAX_TOKENS
        }
        val baseCap = minOf(spec.tier.maxTokens, tierCap)
        val requiredMin = when {
            spec.id == QWEN3_4B_THINKING_ID -> maxOf(spec.minMaxTokens, MIN_THINKING_MAX_TOKENS)
            spec.isThinkingModel -> maxOf(spec.minMaxTokens, MIN_THINKING_MAX_TOKENS)
            else -> spec.minMaxTokens
        }
        val fullCap = maxOf(baseCap, requiredMin)
        // On < 6 GB devices during background non-thinking summarization, cap KV-cache at 1024 tokens
        // (chunks are ~550 tokens + 256 max output tokens = ~806 tokens total).
        return if (
            isBackgroundTask &&
            !spec.isThinkingModel &&
            spec.id != QWEN3_4B_THINKING_ID &&
            LocalReadinessGate.isLowRamDevice(appContext)
        ) {
            minOf(fullCap, LOW_RAM_BG_MAX_TOKENS)
        } else {
            fullCap
        }
    }

    /**
     * Guardrail 5: Default `Qwen3-0.6B` to `enable_thinking = false` to minimize latency.
     */
    private fun resolveThinkingConfig(
        spec: LocalModelSpec,
        enableThinkingOverride: Boolean?
    ): ThinkingConfig {
        val defaultThinking = when {
            spec.id == QWEN3_0_6B_ID -> false
            spec.isThinkingModel -> true
            else -> spec.enableThinkingDefault
        }
        val enableThinking = enableThinkingOverride ?: defaultThinking
        return if (enableThinking) {
            ThinkingConfig(enableThinking = true, thinkingTokenBudget = -1)
        } else {
            ThinkingConfig(enableThinking = false, thinkingTokenBudget = 0)
        }
    }

    private fun resolveMaxOutputTokens(
        spec: LocalModelSpec,
        requestedMaxOutputTokens: Int,
        thinkingConfig: ThinkingConfig,
        isBackgroundTask: Boolean = false
    ): Int {
        val engineCap = resolveMaxNumTokens(spec, isBackgroundTask)
        val base = if (thinkingConfig.enableThinking && (spec.isThinkingModel || spec.id == QWEN3_4B_THINKING_ID)) {
            maxOf(requestedMaxOutputTokens, maxOf(spec.minMaxTokens, MIN_THINKING_MAX_TOKENS))
        } else {
            requestedMaxOutputTokens
        }
        return base.coerceIn(1, engineCap)
    }

    private fun scheduleIdleUnload() {
        cancelIdleTimer()
        if (inFlightRequests.get() > 0) return
        val delayMinutes = prefs.getIdleUnloadMinutes().toLong()
        val future = timerExecutor.schedule({
            unloadIfIdle("idle_timer_${delayMinutes}m")
        }, delayMinutes, TimeUnit.MINUTES)
        idleUnloadFuture.set(future)
    }

    private fun cancelIdleTimer() {
        idleUnloadFuture.getAndSet(null)?.cancel(false)
    }

    private suspend fun <T> submitGuardedRequest(block: () -> T): Result<T> {
        cancelIdleTimer()
        inFlightRequests.incrementAndGet()
        _isBusy.value = true
        val deferred = CompletableDeferred<Result<T>>()
        try {
            engineExecutor.execute {
                try {
                    val result = runCatching(block)
                    deferred.complete(result)
                } finally {
                    val remaining = inFlightRequests.decrementAndGet().coerceAtLeast(0)
                    _isBusy.value = remaining > 0
                    if (remaining == 0) {
                        scheduleIdleUnload()
                    }
                }
            }
        } catch (t: Throwable) {
            val remaining = inFlightRequests.decrementAndGet().coerceAtLeast(0)
            _isBusy.value = remaining > 0
            if (remaining == 0) {
                scheduleIdleUnload()
            }
            return Result.failure(t)
        }
        return deferred.await()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        val shouldUnload = level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        if (!shouldUnload) return
        if (inFlightRequests.get() > 0) {
            val lowRamCritical = backgroundRequestActive.get() && (
                level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
                    level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
                    (LocalReadinessGate.isLowRamDevice(appContext) &&
                        level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
                )
            if (lowRamCritical) {
                preemptBackgroundWork("onTrimMemory($level)")
            } else {
                Log.i(TAG, "onTrimMemory(level=$level): deferred because foreground engine is loading/busy")
            }
            return
        }
        unloadIfIdle("onTrimMemory_$level")
    }

    override fun onConfigurationChanged(newConfig: Configuration) = Unit

    @Deprecated("Deprecated in Java")
    override fun onLowMemory() {
        if (inFlightRequests.get() > 0) {
            if (backgroundRequestActive.get()) {
                preemptBackgroundWork("onLowMemory")
            } else {
                Log.i(TAG, "onLowMemory(): deferred because foreground engine is loading/busy")
            }
            return
        }
        unloadIfIdle("onLowMemory")
    }

    companion object {
        private const val TAG = "OptimizedLiteRtEngine"

        const val LOW_RAM_BG_MAX_TOKENS = 1024
        const val LITE_MAX_TOKENS = 2048
        const val STANDARD_MAX_TOKENS = 4096
        const val ADVANCED_MAX_TOKENS = 4096
        const val MIN_THINKING_MAX_TOKENS = 2048
        const val DEFAULT_MAX_TOKENS = LITE_MAX_TOKENS
        const val DEFAULT_MAX_OUTPUT_TOKENS = 256
        const val DEFAULT_REPETITION_PENALTY = 1.12f
        const val DEFAULT_REPETITION_WINDOW_SIZE = 64
        private const val WATCHDOG_INTERVAL_MS = 250L
        private val DEFAULT_REPETITION_PENALTY_CONFIG = RepetitionPenaltyConfig(
            repetitionPenalty = DEFAULT_REPETITION_PENALTY,
            windowSize = DEFAULT_REPETITION_WINDOW_SIZE
        )

        private const val QWEN3_0_6B_ID = "qwen3-0.6b"
        private const val GEMMA_3_1B_ID = "gemma-3-1b-it"
        private const val QWEN3_4B_THINKING_ID = "qwen3-4b-thinking-2507"

        @Volatile
        private var instance: OptimizedLiteRtEngine? = null

        fun getInstance(context: Context): OptimizedLiteRtEngine {
            return instance ?: synchronized(this) {
                instance ?: OptimizedLiteRtEngine(context).also { instance = it }
            }
        }
    }
}
