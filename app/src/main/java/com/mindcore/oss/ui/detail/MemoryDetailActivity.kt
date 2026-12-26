package com.mindcore.oss.ui.detail

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mindcore.oss.alarm.ReminderAlarmReceiver
import com.mindcore.oss.settings.ThemePreferences
import com.mindcore.oss.ui.compose.components.rememberHideOnScrollState
import com.mindcore.oss.ui.compose.navigation.UiThemeMode
import com.mindcore.oss.ui.compose.screens.detail.FullscreenImageViewer
import com.mindcore.oss.ui.compose.screens.detail.MemoryDetailScreen
import com.mindcore.oss.ui.compose.theme.MindCoreTheme
import com.mindcore.oss.ui.compose.theme.rememberReducedMotionEnabled

class MemoryDetailActivity : AppCompatActivity() {

    @OptIn(ExperimentalSharedTransitionApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val resolvedMemoryId = intent.getStringExtra(EXTRA_MEMORY_ID)
            ?.takeIf { it.isNotBlank() }
            ?: intent.getLongExtra(ReminderAlarmReceiver.EXTRA_SCREENSHOT_ID, -1L)
                .takeIf { it > 0L }
                ?.toString()

        if (resolvedMemoryId.isNullOrBlank()) {
            finish()
            return
        }

        val isNewlyAnalyzed = intent.getBooleanExtra(EXTRA_NEWLY_ANALYZED, false)

        setContent {
            val lifecycleOwner = LocalLifecycleOwner.current
            var themeMode by remember {
                mutableStateOf(UiThemeMode.fromThemeMode(ThemePreferences.getThemeMode(this)))
            }
            var dynamicThemeEnabled by remember {
                mutableStateOf(ThemePreferences.isMaterialYouEnabled(this))
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        themeMode = UiThemeMode.fromThemeMode(ThemePreferences.getThemeMode(this@MemoryDetailActivity))
                        dynamicThemeEnabled = ThemePreferences.isMaterialYouEnabled(this@MemoryDetailActivity)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            MindCoreTheme(
                themeMode = themeMode,
                dynamicThemeEnabled = dynamicThemeEnabled
            ) {
                val reducedMotion = rememberReducedMotionEnabled()
                var fullscreenImagePath by remember { mutableStateOf<String?>(null) }
                val hideOnScrollState = rememberHideOnScrollState()

                BackHandler(enabled = fullscreenImagePath != null) {
                    fullscreenImagePath = null
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    SharedTransitionLayout {
                        AnimatedContent(
                            targetState = fullscreenImagePath,
                            transitionSpec = {
                                val duration = if (reducedMotion) 0 else 220
                                fadeIn(animationSpec = tween(duration)) togetherWith
                                    fadeOut(animationSpec = tween(duration))
                            },
                            label = "memory_detail_activity_viewer"
                        ) { imagePath ->
                            if (imagePath == null) {
                                MemoryDetailScreen(
                                    memoryId = resolvedMemoryId,
                                    isNewlyAnalyzed = isNewlyAnalyzed,
                                    onBackClick = { finish() },
                                    onOpenFullscreenImage = { path -> fullscreenImagePath = path },
                                    hideOnScrollState = hideOnScrollState,
                                    sharedTransitionScope = this@SharedTransitionLayout,
                                    animatedVisibilityScope = this@AnimatedContent
                                )
                            } else {
                                FullscreenImageViewer(
                                    imagePath = imagePath,
                                    memoryId = resolvedMemoryId,
                                    onDismiss = { fullscreenImagePath = null },
                                    sharedTransitionScope = this@SharedTransitionLayout,
                                    animatedVisibilityScope = this@AnimatedContent
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_MEMORY_ID = "extra_memory_id"
        const val EXTRA_NEWLY_ANALYZED = "extra_newly_analyzed"
    }
}
