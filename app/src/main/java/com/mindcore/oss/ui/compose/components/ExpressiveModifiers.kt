package com.mindcore.oss.ui.compose.components

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mindcore.oss.ui.compose.theme.MindCoreMotionTokens
import com.mindcore.oss.ui.compose.theme.RgbyBorderColors
import com.mindcore.oss.ui.compose.theme.rememberReducedMotionEnabled
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val GlowEaseInOut = CubicBezierEasing(0.42f, 0.0f, 0.58f, 1.0f)

private class GlowLayer(val expandDp: Float, val strokeDp: Float, val alpha: Float)

private val OuterGlowLayers = arrayOf(
    GlowLayer(expandDp = 7.0f, strokeDp = 14.0f, alpha = 0.055f),
    GlowLayer(expandDp = 4.5f, strokeDp = 9.0f, alpha = 0.10f),
    GlowLayer(expandDp = 2.5f, strokeDp = 5.0f, alpha = 0.17f),
    GlowLayer(expandDp = 1.0f, strokeDp = 2.5f, alpha = 0.28f)
)

/**
 * Shared expressive press-scale modifier for interactive controls.
 * Respects the system reduced-motion setting.
 */
fun Modifier.expressivePressScale(
    interactionSource: InteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.96f
): Modifier = composed {
    val reducedMotion = rememberReducedMotionEnabled()
    val isPressed by interactionSource.collectIsPressedAsState()
    val targetScale = if (enabled && isPressed && !reducedMotion) pressedScale else 1f
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (reducedMotion) {
            tween(durationMillis = 0)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        },
        label = "expressivePressScale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Draws a stationary, edge-hugging RGBY gradient border with a soft outer glow
 * whose light travels around the perimeter using ease-in-out motion for [durationMs].
 *
 * Unlike rotating the canvas/rectangle, this rotates only the [SweepGradient]'s local
 * matrix so the rounded-rectangle border stays locked to the box edges at all times.
 * Uses layered low-alpha outer strokes instead of BlurMaskFilter so it stays fast and
 * consistent on budget Android 10/11 GPUs.
 */
fun Modifier.rotatingGradientBorder(
    active: Boolean,
    cornerRadius: Dp = 16.dp,
    strokeWidth: Dp = 2.5.dp,
    durationMs: Int = MindCoreMotionTokens.RotatingBorderDurationMs
): Modifier = composed {
    val reducedMotion = rememberReducedMotionEnabled()
    val angle = remember { Animatable(0f) }
    val alpha = remember { Animatable(if (active) 1f else 0f) }

    val colorInts = remember {
        RgbyBorderColors.map { it.toArgb() }.toIntArray()
    }
    val glowMatrix = remember { Matrix() }
    val glowRect = remember { RectF() }
    val glowPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
    }
    // Track cached SweepGradient per box size to avoid per-frame shader allocations
    val shaderCache = remember { ShaderCache() }

    LaunchedEffect(active, reducedMotion, durationMs) {
        if (!active) {
            alpha.snapTo(0f)
            angle.snapTo(0f)
            return@LaunchedEffect
        }
        angle.snapTo(0f)
        if (reducedMotion) {
            alpha.snapTo(1f)
            delay(durationMs.toLong())
            alpha.snapTo(0f)
        } else {
            alpha.snapTo(0f)
            coroutineScope {
                launch {
                    angle.animateTo(
                        targetValue = 540f,
                        animationSpec = tween(
                            durationMillis = durationMs,
                            easing = GlowEaseInOut
                        )
                    )
                }
                launch {
                    val fadeInMs = (durationMs * 0.14f).toInt().coerceAtLeast(180)
                    val fadeOutMs = MindCoreMotionTokens.RotatingBorderFadeOutMs
                    val holdMs = (durationMs - fadeInMs - fadeOutMs).coerceAtLeast(0)
                    alpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = fadeInMs,
                            easing = GlowEaseInOut
                        )
                    )
                    delay(holdMs.toLong())
                    alpha.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(
                            durationMillis = fadeOutMs,
                            easing = GlowEaseInOut
                        )
                    )
                }
            }
        }
    }

    drawWithContent {
        val currentAlpha = alpha.value
        val w = size.width
        val h = size.height

        if (currentAlpha > 0.01f && w > 0f && h > 0f) {
            val cx = w / 2f
            val cy = h / 2f
            val baseRadiusPx = cornerRadius.toPx()
            val edgeStrokePx = strokeWidth.toPx()

            val shader = shaderCache.getOrCreate(w, h, colorInts)
            glowMatrix.reset()
            glowMatrix.setRotate(angle.value, cx, cy)
            shader.setLocalMatrix(glowMatrix)
            glowPaint.shader = shader

            // Draw soft layered OUTER glow behind the box content so it radiates outward from the edge
            drawIntoCanvas { canvas ->
                val nativeCanvas = canvas.nativeCanvas
                for (layer in OuterGlowLayers) {
                    val expandPx = layer.expandDp.dp.toPx()
                    val strokePx = layer.strokeDp.dp.toPx()
                    glowPaint.strokeWidth = strokePx
                    glowPaint.alpha = (currentAlpha * layer.alpha * 255f).toInt().coerceIn(0, 255)
                    glowRect.set(
                        -expandPx + strokePx * 0.25f,
                        -expandPx + strokePx * 0.25f,
                        w + expandPx - strokePx * 0.25f,
                        h + expandPx - strokePx * 0.25f
                    )
                    val radius = (baseRadiusPx + expandPx).coerceAtLeast(0f)
                    nativeCanvas.drawRoundRect(glowRect, radius, radius, glowPaint)
                }
            }
        }

        // Draw box surface and content on top of the outer glow
        drawContent()

        // Draw crisp glowing perimeter edge right along the box boundary
        if (currentAlpha > 0.01f && w > 0f && h > 0f) {
            val edgeStrokePx = strokeWidth.toPx()
            val halfStroke = edgeStrokePx / 2f
            val edgeRadius = (cornerRadius.toPx() - halfStroke).coerceAtLeast(0f)

            drawIntoCanvas { canvas ->
                glowPaint.strokeWidth = edgeStrokePx
                glowPaint.alpha = (currentAlpha * 255f).toInt().coerceIn(0, 255)
                glowRect.set(halfStroke, halfStroke, w - halfStroke, h - halfStroke)
                canvas.nativeCanvas.drawRoundRect(glowRect, edgeRadius, edgeRadius, glowPaint)
            }
        }
    }
}

private class ShaderCache {
    private var width: Float = -1f
    private var height: Float = -1f
    private var shader: SweepGradient? = null

    fun getOrCreate(w: Float, h: Float, colors: IntArray): SweepGradient {
        val current = shader
        if (current != null && width == w && height == h) {
            return current
        }
        val created = SweepGradient(w / 2f, h / 2f, colors, null)
        width = w
        height = h
        shader = created
        return created
    }
}

@Composable
fun RotatingGradientBorder(
    active: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    strokeWidth: Dp = 2.5.dp,
    durationMs: Int = MindCoreMotionTokens.RotatingBorderDurationMs,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.rotatingGradientBorder(
            active = active,
            cornerRadius = cornerRadius,
            strokeWidth = strokeWidth,
            durationMs = durationMs
        ),
        content = content
    )
}
