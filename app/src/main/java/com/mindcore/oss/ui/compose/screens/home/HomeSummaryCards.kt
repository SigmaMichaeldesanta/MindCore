package com.mindcore.oss.ui.compose.screens.home

import android.os.Build
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mindcore.oss.ui.compose.components.MindCoreIcon
import com.mindcore.oss.ui.compose.components.MindCoreIcons
import com.mindcore.oss.ui.compose.components.expressivePressScale
import com.mindcore.oss.ui.compose.theme.MindCoreMotionTokens
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import com.mindcore.oss.ui.compose.theme.rememberReducedMotionEnabled
import kotlin.math.abs

private const val PEAK_ANGULAR_VELOCITY_DEG_PER_SEC = 1100f
private const val ENTRY_SCALE_INITIAL = 0.84f
private const val MAX_FRAME_DELTA_MS = 34L
private const val MAX_MOTION_BLUR_ALPHA_DIP = 0.14f
private const val MAX_SPEED_SCALE_STRETCH = 0.03f
private val MAX_MOTION_BLUR_RADIUS = 6.dp
private val MotionBlurTrailOffsets = floatArrayOf(6f, 12f, 19f, 27f, 36f)
private val MotionBlurTrailAlphas = floatArrayOf(0.32f, 0.23f, 0.15f, 0.09f, 0.04f)

@Immutable
private data class HomeSummaryMotionState(
    val angleDeg: Float = 0f,
    val scale: Float = 1f,
    val speedFactor: Float = 0f,
    val directionSign: Float = 1f
)

@Composable
fun HomeSummaryHeader(
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "You have",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            shape = MindCoreShapeTokens.Pill,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ) {
            Text(
                text = "Today",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
}

/**
 * Two-tile home summary (open tasks + upcoming reminders).
 *
 * Driven by Material theme roles and live database counts. Both tiles perform a fast
 * 360-degree Material 3 Expressive spring spin (with overshoot/settle bounce, pop scale,
 * and velocity-scaled motion blur) during the first 1.5 seconds of active frames.
 * Completion is owned by [com.mindcore.oss.ui.compose.MindCoreApp], so tab switching
 * never replays the motion, and per-frame delta clamping prevents cold-start CPU stalls
 * from skipping the spin.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeSummaryCards(
    pendingTaskCount: Int,
    upcomingReminderCount: Int,
    savedTodayCount: Int,
    onTasksClick: () -> Unit,
    onRemindersClick: () -> Unit,
    completed: Boolean = false,
    onCompleted: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val taskShape = MaterialShapes.SoftBurst.toShape()
    val reminderShape = MaterialShapes.Clover4Leaf.toShape()
    val motionState = rememberHomeSummaryMotion(
        completed = completed,
        onCompleted = onCompleted
    )
    val taskTitle = if (pendingTaskCount == 1) "1 Task" else "$pendingTaskCount Tasks"
    val reminderTitle = if (upcomingReminderCount == 1) {
        "1 Reminder"
    } else {
        "$upcomingReminderCount Reminders"
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HomeSummaryButton(
            title = taskTitle,
            subtitle = "Due today",
            icon = MindCoreIcons.Assignment,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = taskShape,
            motionState = motionState,
            onClick = onTasksClick,
            modifier = Modifier
                .weight(1f)
                .height(156.dp)
        )
        HomeSummaryButton(
            title = reminderTitle,
            subtitle = "$savedTodayCount saved today",
            icon = MindCoreIcons.Notifications,
            containerColor = MaterialTheme.colorScheme.tertiary,
            contentColor = MaterialTheme.colorScheme.onTertiary,
            shape = reminderShape,
            motionState = motionState,
            onClick = onRemindersClick,
            badgeIcon = MindCoreIcons.AutoAwesome,
            modifier = Modifier
                .weight(1f)
                .height(156.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HomeSummaryButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    shape: Shape,
    motionState: HomeSummaryMotionState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeIcon: ImageVector? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val maxBlurRadiusPx = with(LocalDensity.current) { MAX_MOTION_BLUR_RADIUS.toPx() }
    val effectiveScale = motionState.scale * (1f + motionState.speedFactor * MAX_SPEED_SCALE_STRETCH)

    Box(
        modifier = modifier.drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            onDrawBehind {
                val speed = motionState.speedFactor
                if (speed > 0.02f) {
                    val baseAngle = motionState.angleDeg
                    val dir = motionState.directionSign
                    for (i in MotionBlurTrailOffsets.indices) {
                        val trailAngle = baseAngle - dir * MotionBlurTrailOffsets[i] * speed
                        val trailAlpha = MotionBlurTrailAlphas[i] * speed
                        withTransform({
                            scale(scaleX = effectiveScale, scaleY = effectiveScale)
                            rotate(degrees = trailAngle)
                        }) {
                            drawOutline(
                                outline = outline,
                                color = containerColor.copy(alpha = trailAlpha)
                            )
                        }
                    }
                }
            }
        }
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationZ = motionState.angleDeg
                    scaleX = effectiveScale
                    scaleY = effectiveScale
                    alpha = 1f - motionState.speedFactor * MAX_MOTION_BLUR_ALPHA_DIP
                    clip = false
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val blurPx = motionState.speedFactor * maxBlurRadiusPx
                        renderEffect = if (blurPx > 0.5f) {
                            BlurEffect(
                                radiusX = blurPx,
                                radiusY = blurPx,
                                edgeTreatment = TileMode.Decal
                            )
                        } else {
                            null
                        }
                    }
                }
                .expressivePressScale(interactionSource, pressedScale = 0.94f)
                .clip(shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    role = Role.Button,
                    onClick = onClick
                ),
            shape = shape,
            color = containerColor,
            contentColor = contentColor
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier.size(46.dp),
                    contentAlignment = Alignment.Center
                ) {
                    MindCoreIcon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(42.dp)
                    )
                    if (badgeIcon != null) {
                        MindCoreIcon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(18.dp)
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun rememberHomeSummaryMotion(
    completed: Boolean,
    onCompleted: () -> Unit
): HomeSummaryMotionState {
    val reducedMotion = rememberReducedMotionEnabled()
    val latestOnCompleted by rememberUpdatedState(onCompleted)
    val scaleSpringSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    if (reducedMotion || completed) return HomeSummaryMotionState()

    val maxDurationMs = MindCoreMotionTokens.HomeSummaryRotationDurationMs.toLong()
    val rotationAnim = remember {
        TargetBasedAnimation(
            animationSpec = spring(
                dampingRatio = 0.56f,
                stiffness = 85f,
                visibilityThreshold = 0.05f
            ),
            typeConverter = Float.VectorConverter,
            initialValue = 0f,
            targetValue = 360f
        )
    }
    val scaleAnim = remember(scaleSpringSpec) {
        TargetBasedAnimation(
            animationSpec = scaleSpringSpec,
            typeConverter = Float.VectorConverter,
            initialValue = ENTRY_SCALE_INITIAL,
            targetValue = 1f
        )
    }

    fun stateAt(elapsedMs: Long): HomeSummaryMotionState {
        if (elapsedMs <= 0L) {
            return HomeSummaryMotionState(angleDeg = 0f, scale = ENTRY_SCALE_INITIAL)
        }
        val elapsedNanos = elapsedMs * 1_000_000L
        if (elapsedMs >= maxDurationMs) {
            return HomeSummaryMotionState()
        }
        val angleDeg = rotationAnim.getValueFromNanos(elapsedNanos)
        val velocityDegPerSec = rotationAnim.getVelocityVectorFromNanos(elapsedNanos).value
        val scaleValue = if (elapsedNanos >= scaleAnim.durationNanos) {
            1f
        } else {
            scaleAnim.getValueFromNanos(elapsedNanos)
        }
        val speedFactor = (abs(velocityDegPerSec) / PEAK_ANGULAR_VELOCITY_DEG_PER_SEC)
            .coerceIn(0f, 1f)
        val directionSign = if (velocityDegPerSec < 0f) -1f else 1f
        return HomeSummaryMotionState(
            angleDeg = angleDeg,
            scale = scaleValue,
            speedFactor = speedFactor,
            directionSign = directionSign
        )
    }

    var state by remember(completed, scaleAnim) {
        mutableStateOf(stateAt(0L))
    }

    LaunchedEffect(completed, reducedMotion, scaleAnim) {
        if (reducedMotion || completed) {
            state = HomeSummaryMotionState()
            return@LaunchedEffect
        }
        var lastFrameNanos = withFrameNanos { it }
        var elapsedMs = 0L
        while (elapsedMs < maxDurationMs) {
            val frameNanos = withFrameNanos { it }
            val rawDeltaMs = ((frameNanos - lastFrameNanos) / 1_000_000L).coerceAtLeast(0L)
            lastFrameNanos = frameNanos
            val clampedDeltaMs = rawDeltaMs.coerceAtMost(MAX_FRAME_DELTA_MS)
            elapsedMs = (elapsedMs + clampedDeltaMs).coerceAtMost(maxDurationMs)
            if (elapsedMs >= maxDurationMs) {
                state = HomeSummaryMotionState()
                latestOnCompleted()
                break
            }
            state = stateAt(elapsedMs)
        }
    }
    return state
}
