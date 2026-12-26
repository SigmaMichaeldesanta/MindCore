package com.mindcore.oss.ui.compose.screens.detail

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mindcore.oss.ui.compose.components.MemoryImageOrPlaceholder
import com.mindcore.oss.ui.compose.components.MindCoreIcon
import com.mindcore.oss.ui.compose.components.MindCoreIcons
import com.mindcore.oss.ui.compose.navigation.SharedTransitionKeys
import com.mindcore.oss.ui.compose.theme.rememberReducedMotionEnabled

/**
 * Full-screen image viewer supporting pinch-to-zoom, pan when zoomed, double-tap zoom,
 * and shared-element transition from [MemoryDetailScreen]'s hero image.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun FullscreenImageViewer(
    imagePath: String,
    memoryId: String = "",
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null
) {
    val reducedMotion = rememberReducedMotionEnabled()

    var targetScale by remember { mutableFloatStateOf(1f) }
    var targetOffset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.85f, stiffness = 400f),
        label = "viewer_scale"
    )
    val offsetX by animateFloatAsState(
        targetValue = targetOffset.x,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.85f, stiffness = 400f),
        label = "viewer_offset_x"
    )
    val offsetY by animateFloatAsState(
        targetValue = targetOffset.y,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.85f, stiffness = 400f),
        label = "viewer_offset_y"
    )

    fun clampOffset(raw: Offset, currentScale: Float): Offset {
        if (currentScale <= 1f || containerSize == IntSize.Zero) return Offset.Zero
        val maxX = (containerSize.width * (currentScale - 1f)) / 2f
        val maxY = (containerSize.height * (currentScale - 1f)) / 2f
        return Offset(
            x = raw.x.coerceIn(-maxX, maxX),
            y = raw.y.coerceIn(-maxY, maxY)
        )
    }

    val sharedModifier = if (
        sharedTransitionScope != null &&
        animatedVisibilityScope != null &&
        memoryId.isNotBlank()
    ) {
        with(sharedTransitionScope) {
            Modifier.sharedElement(
                sharedContentState = rememberSharedContentState(
                    key = SharedTransitionKeys.heroImageKey(memoryId)
                ),
                animatedVisibilityScope = animatedVisibilityScope
            )
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim)
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        if (targetScale > 1.1f) {
                            targetScale = 1f
                            targetOffset = Offset.Zero
                        } else {
                            targetScale = 2.5f
                            targetOffset = Offset.Zero
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (targetScale * zoom).coerceIn(1f, 4f)
                    val newOffset = if (newScale > 1f) {
                        clampOffset(targetOffset + pan, newScale)
                    } else {
                        Offset.Zero
                    }
                    targetScale = newScale
                    targetOffset = newOffset
                }
            }
    ) {
        MemoryImageOrPlaceholder(
            imagePath = imagePath,
            contentDescription = "Full-screen memory preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .then(sharedModifier)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offsetX
                    translationY = offsetY
                }
        )

        FilledTonalIconButton(
            onClick = onDismiss,
            shape = CircleShape,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(16.dp)
        ) {
            MindCoreIcon(
                imageVector = MindCoreIcons.ArrowBack,
                contentDescription = "Close full-screen image"
            )
        }
    }
}
