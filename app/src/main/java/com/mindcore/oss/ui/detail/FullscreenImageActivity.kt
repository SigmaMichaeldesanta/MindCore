package com.mindcore.oss.ui.detail

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mindcore.oss.settings.ThemePreferences
import com.mindcore.oss.ui.compose.navigation.UiThemeMode
import com.mindcore.oss.ui.compose.screens.detail.FullscreenImageViewer
import com.mindcore.oss.ui.compose.theme.MindCoreTheme

/**
 * Standalone full-screen pinch-to-zoom viewer backed by Compose [FullscreenImageViewer].
 */
class FullscreenImageActivity : AppCompatActivity() {

    @OptIn(ExperimentalSharedTransitionApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val imagePath = intent.getStringExtra(EXTRA_IMAGE_PATH)
        val memoryId = intent.getStringExtra(EXTRA_MEMORY_ID).orEmpty()

        if (imagePath.isNullOrBlank()) {
            finish()
            return
        }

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
                        themeMode = UiThemeMode.fromThemeMode(ThemePreferences.getThemeMode(this@FullscreenImageActivity))
                        dynamicThemeEnabled = ThemePreferences.isMaterialYouEnabled(this@FullscreenImageActivity)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            MindCoreTheme(
                themeMode = themeMode,
                dynamicThemeEnabled = dynamicThemeEnabled
            ) {
                FullscreenImageViewer(
                    imagePath = imagePath,
                    memoryId = memoryId,
                    onDismiss = { finish() }
                )
            }
        }
    }

    companion object {
        const val EXTRA_IMAGE_PATH = "extra_image_path"
        const val EXTRA_IMAGE_RES_ID = "extra_image_res_id"
        const val EXTRA_MEMORY_ID = "extra_memory_id"
    }
}
