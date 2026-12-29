package com.mindcore.oss.ui.compose.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.mindcore.oss.settings.ThemePreferences
import com.mindcore.oss.ui.compose.navigation.UiThemeMode

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MindCoreTheme(
    themeMode: UiThemeMode = UiThemeMode.SYSTEM,
    dynamicThemeEnabled: Boolean = true,
    oledBlackEnabled: Boolean? = null,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        UiThemeMode.SYSTEM -> isSystemInDarkTheme()
        UiThemeMode.DARK -> true
        UiThemeMode.LIGHT -> false
    }

    val context = LocalContext.current
    // Callers that do not pass an explicit flag (standalone recorder / alarm activities)
    // pick up the persisted preference directly.
    val useOledBlack = oledBlackEnabled ?: ThemePreferences.isOledBlackEnabled(context)
    val useDynamic = dynamicThemeEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val baseColorScheme = when {
        useDynamic && darkTheme -> dynamicDarkColorScheme(context)
        useDynamic -> dynamicLightColorScheme(context)
        darkTheme -> DarkBlueColorScheme
        else -> LightBlueColorScheme
    }
    val colorScheme = if (darkTheme && useOledBlack) {
        baseColorScheme.toOledBlack()
    } else {
        baseColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = context.findActivity() ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(activity.window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        shapes = MindCoreShapes,
        typography = MindCoreTypography,
        content = content
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
