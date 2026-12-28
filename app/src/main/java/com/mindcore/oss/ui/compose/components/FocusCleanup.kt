package com.mindcore.oss.ui.compose.components

import android.view.ViewTreeObserver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Clears focus from any text field whenever the software keyboard transitions from
 * visible to hidden (for example, when the system back gesture dismisses the IME).
 *
 * Must be placed at the root of each Compose window that can host text input, including
 * Activity content, dialogs, and modal bottom sheets, because each window owns its own
 * focus owner and window insets.
 *
 * Uses the platform root window insets via a layout listener instead of Compose's
 * WindowInsets.ime: AlertDialog windows keep decorFitsSystemWindows enabled by default,
 * which can consume IME insets before they reach Compose content.
 */
@Composable
fun ClearFocusOnImeHidden() {
    val focusManager = LocalFocusManager.current
    val currentFocusManager by rememberUpdatedState(focusManager)
    val view = LocalView.current

    DisposableEffect(view) {
        var wasImeVisible = false
        fun updateImeVisibility() {
            val rootInsets = ViewCompat.getRootWindowInsets(view)
            val imeVisible = rootInsets?.isVisible(WindowInsetsCompat.Type.ime()) == true
            if (imeVisible) {
                wasImeVisible = true
            } else if (wasImeVisible) {
                wasImeVisible = false
                currentFocusManager.clearFocus(force = true)
            }
        }

        val listener = ViewTreeObserver.OnGlobalLayoutListener { updateImeVisibility() }
        view.viewTreeObserver.addOnGlobalLayoutListener(listener)
        updateImeVisibility()

        onDispose {
            view.viewTreeObserver.removeOnGlobalLayoutListener(listener)
        }
    }
}
