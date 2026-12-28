package com.mindcore.oss.ui.compose.theme

import android.content.Context
import android.content.SharedPreferences
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import com.mindcore.oss.settings.ThemePreferences

object MindCoreMotionTokens {
    const val BarHideDurationMs = 200
    const val DockSlideDurationMs = 220
    const val FadeDurationMs = 180
    const val RotatingBorderDurationMs = 2000
    const val RotatingBorderFadeOutMs = 350
    const val HomeSummaryRotationDurationMs = 1500

    /** Central spring specs shared by settings pages, main tabs, and segmented pills. */
    val BouncyPageSlide = spring<IntOffset>(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMediumLow,
        visibilityThreshold = IntOffset(1, 1)
    )
    val BouncyTabSlide = spring<IntOffset>(
        dampingRatio = 0.68f,
        stiffness = Spring.StiffnessMediumLow,
        visibilityThreshold = IntOffset(1, 1)
    )
    val BouncyPill = spring<Dp>(
        dampingRatio = 0.58f,
        stiffness = Spring.StiffnessMedium
    )

    /** Material 3 Expressive spatial spring with subtle tactile overshoot/jitter. */
    fun expressiveSlideDp() = spring<Dp>(
        dampingRatio = 0.68f,
        stiffness = Spring.StiffnessMediumLow
    )

    /** Material 3 Expressive spatial spring for floats (scale, rotation, stretch). */
    fun expressiveBounceFloat() = spring<Float>(
        dampingRatio = 0.62f,
        stiffness = Spring.StiffnessMedium
    )

    fun motionMs(reducedMotion: Boolean, durationMs: Int): Int =
        if (reducedMotion) 0 else durationMs
}

/**
 * Shared reduced-motion-aware horizontal slide/spring for [AnimatedContent].
 * Forward navigation enters from the right and exits left; back reverses it.
 */
fun <S> AnimatedContentTransitionScope<S>.mindCoreBouncySlideTransition(
    reducedMotion: Boolean,
    direction: Int,
    exitDivisor: Int = 4,
    animationSpec: FiniteAnimationSpec<IntOffset> = MindCoreMotionTokens.BouncyPageSlide,
    fadeInMs: Int = 0,
    fadeOutMs: Int = 0,
    snapSize: Boolean = false
): ContentTransform {
    if (reducedMotion) {
        return EnterTransition.None togetherWith ExitTransition.None
    }
    val enter = slideInHorizontally(
        animationSpec = animationSpec,
        initialOffsetX = { fullWidth -> direction * fullWidth }
    ).let { if (fadeInMs > 0) it + fadeIn(tween(fadeInMs)) else it }
    val exit = slideOutHorizontally(
        animationSpec = animationSpec,
        targetOffsetX = { fullWidth -> -direction * fullWidth / exitDivisor }
    ).let { if (fadeOutMs > 0) it + fadeOut(tween(fadeOutMs)) else it }
    val transform = enter togetherWith exit
    return (if (snapSize) {
        transform.using(SizeTransform(clip = false, sizeAnimationSpec = { _, _ -> snap() }))
    } else {
        transform
    }).apply { targetContentZIndex = 1f }
}

private fun isSystemReducedMotionEnabled(context: Context): Boolean {
    return runCatching {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        scale == 0f
    }.getOrDefault(false)
}

private fun isReducedMotionEnabled(context: Context): Boolean {
    return isSystemReducedMotionEnabled(context) ||
        ThemePreferences.isReduceMotionEnabled(context)
}

@Composable
fun rememberReducedMotionEnabled(): Boolean {
    val context = LocalContext.current
    var reducedMotion by remember(context) {
        mutableStateOf(isReducedMotionEnabled(context))
    }

    DisposableEffect(context) {
        val resolver = context.contentResolver
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)

        fun refresh() {
            reducedMotion = isReducedMotionEnabled(context)
        }

        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                refresh()
            }
        }
        val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            refresh()
        }

        runCatching {
            resolver.registerContentObserver(uri, false, observer)
        }
        ThemePreferences.registerPreferenceChangeListener(context, prefsListener)

        onDispose {
            runCatching {
                resolver.unregisterContentObserver(observer)
            }
            ThemePreferences.unregisterPreferenceChangeListener(context, prefsListener)
        }
    }

    return reducedMotion
}
