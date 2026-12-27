package com.mindcore.oss.audio

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.mindcore.oss.R
import com.mindcore.oss.ai.AudioTranscriptionWorker
import com.mindcore.oss.capture.CaptureHaptics
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.settings.ThemePreferences
import com.mindcore.oss.ui.compose.components.MindCoreIcon
import com.mindcore.oss.ui.compose.components.MindCoreIcons
import com.mindcore.oss.ui.compose.components.MindCoreInfoBanner
import com.mindcore.oss.ui.compose.components.MindCorePillActionButton
import com.mindcore.oss.ui.compose.components.MindCoreSnackbarHost
import com.mindcore.oss.ui.compose.components.MindCoreTopAppBar
import com.mindcore.oss.ui.compose.components.expressivePressScale
import com.mindcore.oss.ui.compose.navigation.UiThemeMode
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import com.mindcore.oss.ui.compose.theme.MindCoreTheme
import com.mindcore.oss.ui.compose.theme.rememberReducedMotionEnabled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Pure Jetpack Compose Material 3 Expressive Voice Memo recorder launched from the
 * "Record Audio" Quick Settings tile or the '+' action sheet. Records 16kHz mono WAV audio
 * (supporting pause/resume across temp segments), merges and saves it locally, and enqueues
 * [AudioTranscriptionWorker] for AI transcription and MindCore memory extraction.
 */
class AudioCaptureActivity : ComponentActivity() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val lastSamplePostElapsedMs = AtomicLong(0L)

    private val recordedSegments = mutableListOf<File>()
    private var activeSegmentFile: File? = null
    private var recorder: WavAudioRecorder? = null
    private var accumulatedElapsedMs: Long = 0L
    private var segmentStartedAtElapsedMs: Long = 0L

    private val waveformBuffer = WaveformRingBuffer(WAVEFORM_BAR_COUNT)
    private var phase by mutableStateOf(RecorderPhase.Ready)
    private var elapsedMs by mutableLongStateOf(0L)
    private var hasRecordedAudio by mutableStateOf(false)
    private var snackbarMessage by mutableStateOf<String?>(null)

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (phase == RecorderPhase.NeedsPermission || phase == RecorderPhase.Ready) {
                startOrResumeRecording()
            }
        } else {
            phase = RecorderPhase.NeedsPermission
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val themeMode = UiThemeMode.fromThemeMode(ThemePreferences.getThemeMode(this))
        val dynamicThemeEnabled = ThemePreferences.isMaterialYouEnabled(this)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                cancelAndClose()
            }
        })

        setContent {
            MindCoreTheme(
                themeMode = themeMode,
                dynamicThemeEnabled = dynamicThemeEnabled
            ) {
                LaunchedEffect(phase) {
                    while (phase == RecorderPhase.Recording) {
                        elapsedMs = accumulatedElapsedMs +
                            (SystemClock.elapsedRealtime() - segmentStartedAtElapsedMs).coerceAtLeast(0L)
                        delay(TIMER_POLL_INTERVAL_MS)
                    }
                }

                VoiceMemoRecorderScreen(
                    phase = phase,
                    elapsedMs = elapsedMs,
                    hasRecordedAudio = hasRecordedAudio,
                    waveformBuffer = waveformBuffer,
                    snackbarMessage = snackbarMessage,
                    onConsumeSnackbar = { snackbarMessage = null },
                    onClose = ::cancelAndClose,
                    onDiscard = ::cancelAndClose,
                    onPrimaryAction = ::onPrimaryButtonClicked,
                    onSave = ::saveAndEnqueue,
                    onRequestPermission = ::requestMicPermission
                )
            }
        }

        if (hasMicPermission()) {
            phase = RecorderPhase.Ready
            startOrResumeRecording()
        } else {
            phase = RecorderPhase.NeedsPermission
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun requestMicPermission() {
        if (hasMicPermission()) {
            phase = RecorderPhase.Ready
            startOrResumeRecording()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun onPrimaryButtonClicked() {
        when (phase) {
            RecorderPhase.NeedsPermission -> requestMicPermission()
            RecorderPhase.Ready, RecorderPhase.Paused -> startOrResumeRecording()
            RecorderPhase.Recording -> pauseRecording()
            RecorderPhase.Saving -> Unit
        }
    }

    private fun startOrResumeRecording() {
        if (phase == RecorderPhase.Recording || phase == RecorderPhase.Saving) return
        if (!hasMicPermission()) {
            phase = RecorderPhase.NeedsPermission
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }

        val audioDir = File(filesDir, AUDIO_DIR_NAME).apply { mkdirs() }
        val segmentFile = File(
            audioDir,
            "memo_seg_${System.currentTimeMillis()}_${recordedSegments.size}.wav"
        )
        lastSamplePostElapsedMs.set(0L)

        val wavRecorder = WavAudioRecorder(segmentFile) { amplitude ->
            val now = SystemClock.elapsedRealtime()
            val prev = lastSamplePostElapsedMs.get()
            if (now - prev >= SAMPLE_INTERVAL_MS && lastSamplePostElapsedMs.compareAndSet(prev, now)) {
                val normalized = (amplitude / 100f).coerceIn(0f, 1f)
                mainHandler.post {
                    if (phase == RecorderPhase.Recording) {
                        waveformBuffer.push(normalized)
                    }
                }
            }
        }

        if (!wavRecorder.start()) {
            segmentFile.delete()
            if (recordedSegments.isEmpty()) {
                setResult(
                    Activity.RESULT_CANCELED,
                    Intent().putExtra(EXTRA_STATUS_MESSAGE, getString(R.string.voice_capture_failed))
                )
                finish()
            } else {
                snackbarMessage = getString(R.string.voice_capture_failed)
                phase = RecorderPhase.Paused
            }
            return
        }

        activeSegmentFile = segmentFile
        recorder = wavRecorder
        segmentStartedAtElapsedMs = SystemClock.elapsedRealtime()
        phase = RecorderPhase.Recording
        hasRecordedAudio = true
    }

    private fun pauseRecording() {
        if (phase != RecorderPhase.Recording) return
        stopActiveSegment(keepIfNonEmpty = true)
        phase = if (recordedSegments.isNotEmpty()) RecorderPhase.Paused else RecorderPhase.Ready
        hasRecordedAudio = recordedSegments.isNotEmpty()
    }

    private fun stopActiveSegment(keepIfNonEmpty: Boolean) {
        val currentRecorder = recorder
        val currentSegment = activeSegmentFile
        recorder = null
        activeSegmentFile = null

        if (currentRecorder != null) {
            accumulatedElapsedMs += (SystemClock.elapsedRealtime() - segmentStartedAtElapsedMs)
                .coerceAtLeast(0L)
            elapsedMs = accumulatedElapsedMs
            runCatching { currentRecorder.stop() }
        }

        if (currentSegment != null) {
            val hasPcmPayload = keepIfNonEmpty &&
                currentSegment.exists() &&
                currentSegment.length() > WAV_HEADER_SIZE
            if (hasPcmPayload) {
                recordedSegments.add(currentSegment)
            } else {
                currentSegment.delete()
            }
        }
    }

    private fun saveAndEnqueue() {
        if (phase == RecorderPhase.Saving) return
        if (phase == RecorderPhase.Recording) {
            stopActiveSegment(keepIfNonEmpty = true)
        }
        val segmentsToSave = recordedSegments.toList()
        if (segmentsToSave.isEmpty()) {
            snackbarMessage = getString(R.string.voice_capture_too_short)
            return
        }

        phase = RecorderPhase.Saving
        CaptureHaptics.triggerHeavyClick(this)
        val appContext = applicationContext
        val memoTitle = getString(R.string.voice_capture_title)
        val audioDir = File(filesDir, AUDIO_DIR_NAME)

        lifecycleScope.launch {
            val savedFile = withContext(Dispatchers.IO) {
                finalizeWavSegments(audioDir, segmentsToSave)
            }
            recordedSegments.clear()

            if (savedFile == null) {
                setResult(
                    Activity.RESULT_CANCELED,
                    Intent().putExtra(EXTRA_STATUS_MESSAGE, getString(R.string.voice_capture_too_short))
                )
                finish()
                return@launch
            }

            withContext(Dispatchers.IO) {
                val repo = MindCoreRepository.getInstance(appContext)
                val rowId = repo.insertScreenshot(
                    filePath = savedFile.absolutePath,
                    capturedAt = System.currentTimeMillis(),
                    sourcePackage = "Voice Memo",
                    processingTier = MindCoreRepository.TIER_OCR_ONLY,
                    processingStatus = MindCoreRepository.STATUS_PENDING,
                    ocrText = "",
                    title = memoTitle
                )
                if (rowId > 0L) {
                    AudioTranscriptionWorker.enqueue(appContext, rowId)
                }
            }

            setResult(
                Activity.RESULT_OK,
                Intent().putExtra(EXTRA_STATUS_MESSAGE, getString(R.string.voice_capture_saved_toast))
            )
            finish()
        }
    }

    private fun cancelAndClose() {
        if (phase == RecorderPhase.Saving) return
        mainHandler.removeCallbacksAndMessages(null)
        stopActiveSegment(keepIfNonEmpty = false)
        deleteAllSegments()
        waveformBuffer.clear()
        finish()
    }

    private fun deleteAllSegments() {
        for (file in recordedSegments) {
            file.delete()
        }
        recordedSegments.clear()
        activeSegmentFile?.delete()
        activeSegmentFile = null
    }

    override fun onStop() {
        if (phase == RecorderPhase.Recording) {
            // Release microphone immediately so it is never leaked while backgrounded.
            pauseRecording()
        }
        super.onStop()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        if (phase != RecorderPhase.Saving) {
            stopActiveSegment(keepIfNonEmpty = false)
            deleteAllSegments()
        }
        super.onDestroy()
    }

    private fun finalizeWavSegments(audioDir: File, segments: List<File>): File? {
        audioDir.mkdirs()
        val totalPcmBytes = segments.sumOf { (it.length() - WAV_HEADER_SIZE).coerceAtLeast(0L) }
        if (totalPcmBytes <= MIN_TOTAL_PCM_BYTES) {
            segments.forEach { it.delete() }
            return null
        }

        val finalFile = File(audioDir, "memo_${System.currentTimeMillis()}.wav")
        return try {
            if (segments.size == 1) {
                val single = segments.first()
                if (!single.renameTo(finalFile)) {
                    single.inputStream().use { input ->
                        FileOutputStream(finalFile).use { output ->
                            input.copyTo(output, bufferSize = COPY_BUFFER_SIZE)
                        }
                    }
                    single.delete()
                }
            } else {
                val buffer = ByteArray(COPY_BUFFER_SIZE)
                var writtenPcmBytes = 0L
                FileOutputStream(finalFile).use { out ->
                    out.write(ByteArray(WAV_HEADER_SIZE))
                    for (segment in segments) {
                        if (!segment.exists() || segment.length() <= WAV_HEADER_SIZE) continue
                        FileInputStream(segment).use { input ->
                            var toSkip = WAV_HEADER_SIZE.toLong()
                            while (toSkip > 0L) {
                                val skipped = input.skip(toSkip)
                                if (skipped <= 0L) break
                                toSkip -= skipped
                            }
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                out.write(buffer, 0, read)
                                writtenPcmBytes += read
                            }
                        }
                    }
                }
                patchWavHeader(finalFile, writtenPcmBytes)
                segments.forEach { it.delete() }
            }
            if (finalFile.exists() && finalFile.length() > WAV_HEADER_SIZE + MIN_TOTAL_PCM_BYTES) {
                finalFile
            } else {
                finalFile.delete()
                null
            }
        } catch (_: Throwable) {
            finalFile.delete()
            segments.forEach { it.delete() }
            null
        }
    }

    private fun patchWavHeader(file: File, pcmDataLen: Long) {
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
        const val EXTRA_STATUS_MESSAGE = "extra_status_message"
        private const val AUDIO_DIR_NAME = "audio"
        private const val WAVEFORM_BAR_COUNT = 36
        private const val SAMPLE_INTERVAL_MS = 55L
        private const val TIMER_POLL_INTERVAL_MS = 200L
        private const val SAMPLE_RATE = 16000
        private const val CHANNELS = 1
        private const val BITS_PER_SAMPLE = 16
        private const val WAV_HEADER_SIZE = 44
        private const val MIN_TOTAL_PCM_BYTES = (SAMPLE_RATE / 4).toLong()
        private const val COPY_BUFFER_SIZE = 8192
    }
}

@Immutable
private enum class RecorderPhase {
    NeedsPermission,
    Ready,
    Recording,
    Paused,
    Saving
}

/**
 * Fixed-size ring buffer holding smoothed normalized amplitudes `[0f, 1f]`.
 * Draws directly inside Compose `Canvas` draw phase with zero per-frame allocations.
 */
@Stable
private class WaveformRingBuffer(val capacity: Int) {
    val samples = FloatArray(capacity)
    var head = 0
        private set
    private var smoothed = 0f

    var version by mutableIntStateOf(0)
        private set

    fun push(normalized: Float) {
        val clamped = normalized.coerceIn(0f, 1f)
        smoothed = smoothed * 0.55f + clamped * 0.45f
        samples[head] = smoothed
        head = (head + 1) % capacity
        version++
    }

    fun clear() {
        samples.fill(0f)
        head = 0
        smoothed = 0f
        version++
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VoiceMemoRecorderScreen(
    phase: RecorderPhase,
    elapsedMs: Long,
    hasRecordedAudio: Boolean,
    waveformBuffer: WaveformRingBuffer,
    snackbarMessage: String?,
    onConsumeSnackbar: () -> Unit,
    onClose: () -> Unit,
    onDiscard: () -> Unit,
    onPrimaryAction: () -> Unit,
    onSave: () -> Unit,
    onRequestPermission: () -> Unit
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        onConsumeSnackbar()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
            MindCoreTopAppBar(
                title = stringResource(R.string.voice_capture_title),
                navigationIcon = {
                    IconButton(
                        onClick = onClose,
                        enabled = phase != RecorderPhase.Saving
                    ) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (phase == RecorderPhase.NeedsPermission) {
                    MindCoreInfoBanner(
                        title = "Microphone access needed",
                        text = stringResource(R.string.voice_capture_hint_permission),
                        icon = MindCoreIcons.MicOff,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        actionLabel = stringResource(R.string.voice_capture_grant_permission),
                        onActionClick = onRequestPermission
                    )
                    Spacer(modifier = Modifier.height(28.dp))
                }

                RecorderStatusPill(phase = phase, reducedMotion = reducedMotion)

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = formatElapsedTime(elapsedMs),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 58.sp,
                        lineHeight = 64.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                        letterSpacing = (-0.5).sp
                    ),
                    color = if (phase == RecorderPhase.NeedsPermission) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1
                )

                Spacer(modifier = Modifier.height(36.dp))

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp),
                    shape = MindCoreShapeTokens.SectionContainer,
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    LiveWaveformVisualizer(
                        waveformBuffer = waveformBuffer,
                        isActive = phase == RecorderPhase.Recording,
                        hasAudio = hasRecordedAudio,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp, vertical = 22.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                val hintText = when (phase) {
                    RecorderPhase.NeedsPermission ->
                        stringResource(R.string.voice_capture_hint_permission)
                    RecorderPhase.Ready ->
                        "Tap Record to capture a voice memo"
                    RecorderPhase.Recording ->
                        stringResource(R.string.voice_capture_hint_recording)
                    RecorderPhase.Paused ->
                        "Paused — tap Resume to continue or Save to transcribe"
                    RecorderPhase.Saving ->
                        "Saving voice memo and queuing AI transcription…"
                }
                Text(
                    text = hintText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }

            RecorderControlDock(
                phase = phase,
                hasRecordedAudio = hasRecordedAudio,
                reducedMotion = reducedMotion,
                onDiscard = onDiscard,
                onPrimaryAction = onPrimaryAction,
                onSave = onSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            )
            }

            MindCoreSnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 108.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RecorderStatusPill(
    phase: RecorderPhase,
    reducedMotion: Boolean
) {
    val (label, containerColor, contentColor, icon) = when (phase) {
        RecorderPhase.NeedsPermission -> StatusBadgeSpec(
            label = "Permission needed",
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            icon = MindCoreIcons.MicOff
        )
        RecorderPhase.Ready -> StatusBadgeSpec(
            label = "Ready",
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            icon = MindCoreIcons.Mic
        )
        RecorderPhase.Recording -> StatusBadgeSpec(
            label = "Recording",
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            icon = MindCoreIcons.GraphicEq
        )
        RecorderPhase.Paused -> StatusBadgeSpec(
            label = "Paused",
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            icon = MindCoreIcons.Pause
        )
        RecorderPhase.Saving -> StatusBadgeSpec(
            label = "Saving...",
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            icon = null
        )
    }

    val pulseAlpha = if (phase == RecorderPhase.Recording && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "recPulse")
        val anim by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700),
                repeatMode = RepeatMode.Reverse
            ),
            label = "recDotAlpha"
        )
        anim
    } else {
        1f
    }

    Surface(
        shape = MindCoreShapeTokens.Pill,
        color = containerColor,
        contentColor = contentColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when {
                phase == RecorderPhase.Saving -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = contentColor
                    )
                }
                phase == RecorderPhase.Recording -> {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .alpha(pulseAlpha)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error)
                    )
                }
                icon != null -> {
                    MindCoreIcon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = contentColor
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Immutable
private data class StatusBadgeSpec(
    val label: String,
    val containerColor: Color,
    val contentColor: Color,
    val icon: ImageVector?
)

@Composable
private fun LiveWaveformVisualizer(
    waveformBuffer: WaveformRingBuffer,
    isActive: Boolean,
    hasAudio: Boolean,
    modifier: Modifier = Modifier
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val pausedColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
    val idleColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val centerLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)

    Canvas(modifier = modifier) {
        // Read version inside the draw scope so amplitude ticks only invalidate draw, never recompose UI.
        val drawVersion = waveformBuffer.version
        if (drawVersion < 0) return@Canvas

        val count = waveformBuffer.capacity
        val w = size.width
        val h = size.height
        if (count <= 0 || w <= 0f || h <= 0f) return@Canvas

        val centerY = h * 0.5f
        val slotWidth = w / count.toFloat()
        val barWidth = (slotWidth * 0.52f).coerceIn(3f, 12f)
        val corner = CornerRadius(barWidth * 0.5f, barWidth * 0.5f)
        val minBarHeight = (barWidth * 1.15f).coerceAtMost(h * 0.2f)
        val maxBarHeight = h * 0.92f
        val barColor = when {
            isActive -> activeColor
            hasAudio -> pausedColor
            else -> idleColor
        }

        drawLine(
            color = centerLineColor,
            start = Offset(0f, centerY),
            end = Offset(w, centerY),
            strokeWidth = 1.5f
        )

        val samples = waveformBuffer.samples
        val head = waveformBuffer.head
        val startOffsetX = (slotWidth - barWidth) * 0.5f

        for (i in 0 until count) {
            val sampleIndex = (head + i) % count
            val amplitude = samples[sampleIndex]
            val barHeight = minBarHeight + (maxBarHeight - minBarHeight) * amplitude
            val left = i * slotWidth + startOffsetX
            val top = centerY - barHeight * 0.5f
            drawRoundRect(
                color = if (amplitude > 0.01f) barColor else idleColor,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = corner
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RecorderControlDock(
    phase: RecorderPhase,
    hasRecordedAudio: Boolean,
    reducedMotion: Boolean,
    onDiscard: () -> Unit,
    onPrimaryAction: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSaving = phase == RecorderPhase.Saving
    val isRecording = phase == RecorderPhase.Recording
    val canSave = hasRecordedAudio && !isSaving

    val primaryCornerRadius by animateDpAsState(
        targetValue = if (isRecording) 24.dp else 38.dp,
        animationSpec = if (reducedMotion) {
            tween(durationMillis = 0)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            )
        },
        label = "recordCornerMorph"
    )
    val primaryContainerColor by animateColorAsState(
        targetValue = when (phase) {
            RecorderPhase.Recording -> MaterialTheme.colorScheme.error
            RecorderPhase.Saving -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180),
        label = "recordContainerColor"
    )
    val primaryContentColor by animateColorAsState(
        targetValue = when (phase) {
            RecorderPhase.Recording -> MaterialTheme.colorScheme.onError
            RecorderPhase.Saving -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onPrimary
        },
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180),
        label = "recordContentColor"
    )

    val primaryIcon = when (phase) {
        RecorderPhase.Recording -> MindCoreIcons.Pause
        RecorderPhase.Paused -> MindCoreIcons.PlayArrow
        else -> MindCoreIcons.Mic
    }
    val primaryLabel = when (phase) {
        RecorderPhase.NeedsPermission -> stringResource(R.string.voice_capture_grant_permission)
        RecorderPhase.Ready -> "Start recording"
        RecorderPhase.Recording -> "Pause recording"
        RecorderPhase.Paused -> "Resume recording"
        RecorderPhase.Saving -> "Saving voice memo"
    }

    Surface(
        modifier = modifier,
        shape = MindCoreShapeTokens.Pill,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Discard / Cancel button
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                val discardInteraction = remember { MutableInteractionSource() }
                val discardDescription = if (hasRecordedAudio) {
                    "Discard recording"
                } else {
                    stringResource(R.string.cancel)
                }
                Surface(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .expressivePressScale(discardInteraction, enabled = !isSaving, pressedScale = 0.92f)
                        .clickable(
                            enabled = !isSaving,
                            interactionSource = discardInteraction,
                            indication = ripple(),
                            onClick = onDiscard
                        )
                        .semantics { contentDescription = discardDescription },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = if (isSaving) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        MindCoreIcon(
                            imageVector = if (hasRecordedAudio) {
                                MindCoreIcons.Delete
                            } else {
                                MindCoreIcons.Close
                            },
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Center: Large tactile Record / Pause-Resume button
            val primaryInteraction = remember { MutableInteractionSource() }
            val primaryShape = RoundedCornerShape(primaryCornerRadius)
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(primaryShape)
                    .background(primaryContainerColor)
                    .expressivePressScale(primaryInteraction, enabled = !isSaving, pressedScale = 0.91f)
                    .clickable(
                        enabled = !isSaving,
                        interactionSource = primaryInteraction,
                        indication = ripple(),
                        onClick = onPrimaryAction
                    )
                    .semantics { contentDescription = primaryLabel },
                contentAlignment = Alignment.Center
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        strokeWidth = 3.dp,
                        color = primaryContentColor
                    )
                } else {
                    MindCoreIcon(
                        imageVector = primaryIcon,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                        tint = primaryContentColor
                    )
                }
            }

            // Right: Save & Transcribe pill button
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterEnd
            ) {
                if (canSave) {
                    MindCorePillActionButton(
                        label = stringResource(R.string.voice_capture_save),
                        onClick = onSave,
                        leadingIcon = MindCoreIcons.Check,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .height(48.dp)
                            .semantics { contentDescription = "Save and transcribe" }
                    )
                } else {
                    Surface(
                        modifier = Modifier.height(48.dp),
                        shape = MindCoreShapeTokens.Pill,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.voice_capture_save),
                                style = MaterialTheme.typography.labelLargeEmphasized,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatElapsedTime(elapsedMs: Long): String {
    val totalSeconds = (elapsedMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
