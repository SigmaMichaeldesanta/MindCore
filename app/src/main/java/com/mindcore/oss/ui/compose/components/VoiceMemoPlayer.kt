package com.mindcore.oss.ui.compose.components

import android.media.MediaPlayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Small state holder around [MediaPlayer] shared by the feed voice-memo chip and the
 * detail-page audio player card. Prepared lazily when the composable enters composition
 * and released when it leaves.
 */
@Stable
class VoiceMemoPlayerState internal constructor(
    val audioPath: String?,
    internal val playerHolder: Array<MediaPlayer?>,
    internal val playingState: MutableState<Boolean>,
    internal val currentMsState: MutableIntState,
    internal val durationMsState: MutableIntState,
    internal val seekingState: MutableState<Boolean>,
    internal val seekFractionState: MutableState<Float>
) {
    val isPlaying: Boolean get() = playingState.value
    val durationMs: Int get() = durationMsState.intValue
    val currentMs: Int
        get() = if (seekingState.value) {
            (seekFractionState.value * durationMsState.intValue).toInt()
        } else {
            currentMsState.intValue
        }
    val progress: Float
        get() = when {
            seekingState.value -> seekFractionState.value.coerceIn(0f, 1f)
            durationMsState.intValue > 0 ->
                (currentMsState.intValue.toFloat() / durationMsState.intValue.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    fun toggle() {
        val mp = playerHolder[0] ?: return
        if (playingState.value) {
            runCatching { mp.pause() }
            playingState.value = false
        } else {
            runCatching {
                val duration = durationMsState.intValue
                if (duration > 0 && mp.currentPosition >= (duration - 60).coerceAtLeast(0)) {
                    mp.seekTo(0)
                    currentMsState.intValue = 0
                }
                mp.start()
                playingState.value = true
            }
        }
    }

    fun updateSeek(fraction: Float) {
        if (durationMsState.intValue <= 0) return
        seekingState.value = true
        seekFractionState.value = fraction.coerceIn(0f, 1f)
    }

    fun finishSeek(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val dur = durationMsState.intValue
        if (dur > 0) {
            val targetMs = (clamped * dur).toInt().coerceIn(0, dur)
            runCatching { playerHolder[0]?.seekTo(targetMs) }
            currentMsState.intValue = targetMs
        }
        seekFractionState.value = clamped
        seekingState.value = false
    }
}

@Composable
fun rememberVoiceMemoPlayer(audioPath: String?): VoiceMemoPlayerState {
    val normalizedPath = audioPath?.takeIf { it.isNotBlank() }
    val holder = remember(normalizedPath) { arrayOfNulls<MediaPlayer>(1) }
    val playing = remember(normalizedPath) { mutableStateOf(false) }
    val currentMs = remember(normalizedPath) { mutableIntStateOf(0) }
    val durationMs = remember(normalizedPath) { mutableIntStateOf(0) }
    val seeking = remember(normalizedPath) { mutableStateOf(false) }
    val seekFraction = remember(normalizedPath) { mutableStateOf(0f) }

    val state = remember(normalizedPath, holder) {
        VoiceMemoPlayerState(
            audioPath = normalizedPath,
            playerHolder = holder,
            playingState = playing,
            currentMsState = currentMs,
            durationMsState = durationMs,
            seekingState = seeking,
            seekFractionState = seekFraction
        )
    }

    DisposableEffect(normalizedPath) {
        if (normalizedPath != null) {
            runCatching {
                val mp = MediaPlayer().apply {
                    setDataSource(normalizedPath)
                    prepare()
                    durationMs.intValue = duration.coerceAtLeast(0)
                    setOnCompletionListener { player ->
                        playing.value = false
                        currentMs.intValue = 0
                        seeking.value = false
                        seekFraction.value = 0f
                        runCatching { player.seekTo(0) }
                    }
                    setOnErrorListener { _, _, _ ->
                        playing.value = false
                        true
                    }
                }
                holder[0] = mp
            }
        }
        onDispose {
            runCatching {
                holder[0]?.stop()
                holder[0]?.release()
            }
            holder[0] = null
            playing.value = false
        }
    }

    LaunchedEffect(state, playing.value, seeking.value) {
        while (playing.value && !seeking.value) {
            holder[0]?.let { mp ->
                currentMs.intValue = runCatching { mp.currentPosition }.getOrDefault(0)
            }
            delay(120L)
        }
    }

    return state
}

/**
 * Compact playback chip: play/pause button + live waveform + duration.
 * Designed to occupy one third of the card width.
 */
@Composable
fun VoiceMemoPlayerChip(
    state: VoiceMemoPlayerState,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer
) {
    val isPlaying = state.isPlaying
    val progress = state.progress
    val durationMs = state.durationMs
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        modifier = modifier
            .height(36.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                role = Role.Button,
                onClick = state::toggle
            ),
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            MindCoreIcon(
                imageVector = if (isPlaying) MindCoreIcons.Pause else MindCoreIcons.PlayArrow,
                contentDescription = if (isPlaying) "Pause voice memo" else "Play voice memo",
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            VoiceMemoWaveform(
                progress = progress,
                color = contentColor,
                modifier = Modifier
                    .weight(1f)
                    .height(14.dp)
            )
            Text(
                text = formatVoiceMemoDuration(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

private val WaveformPattern = floatArrayOf(0.42f, 0.78f, 0.58f, 1f, 0.72f, 0.9f, 0.5f)

@Composable
fun VoiceMemoWaveform(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val pattern = WaveformPattern
        val count = pattern.size
        val stroke = 2.dp.toPx()
        val totalGap = (size.width - count * stroke).coerceAtLeast(0f)
        val gap = if (count > 1) totalGap / (count - 1) else 0f
        val centerY = size.height / 2f
        val clampedProgress = progress.coerceIn(0f, 1f)
        for (index in 0 until count) {
            val x = stroke / 2f + index * (stroke + gap)
            val halfHeight = (size.height * pattern[index]) / 2f
            val played = (index + 0.5f) / count <= clampedProgress
            drawLine(
                color = color.copy(alpha = if (played) 1f else 0.42f),
                start = Offset(x, centerY - halfHeight),
                end = Offset(x, centerY + halfHeight),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}

fun formatVoiceMemoDuration(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    return String.format(Locale.US, "%d:%02d", totalSec / 60, totalSec % 60)
}
