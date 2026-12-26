package com.mindcore.oss.ui.settings

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mindcore.oss.settings.ThemePreferences
import com.mindcore.oss.ui.compose.components.rememberHideOnScrollState
import com.mindcore.oss.ui.compose.navigation.UiThemeMode
import com.mindcore.oss.ui.compose.screens.settings.SettingsScreen
import com.mindcore.oss.ui.compose.theme.MindCoreTheme

class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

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
                        themeMode = UiThemeMode.fromThemeMode(ThemePreferences.getThemeMode(this@SettingsActivity))
                        dynamicThemeEnabled = ThemePreferences.isMaterialYouEnabled(this@SettingsActivity)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            MindCoreTheme(
                themeMode = themeMode,
                dynamicThemeEnabled = dynamicThemeEnabled
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    val hideOnScrollState = rememberHideOnScrollState()
                    SettingsScreen(
                        onThemeModeChanged = { newMode -> themeMode = newMode },
                        onDynamicThemeChanged = { enabled -> dynamicThemeEnabled = enabled },
                        hideOnScrollState = hideOnScrollState,
                        bottomBarInsetPadding = 0.dp
                    )
                }
            }
        }
    }
}
