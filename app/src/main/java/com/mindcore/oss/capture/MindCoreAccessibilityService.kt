package com.mindcore.oss.capture

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.mindcore.oss.R
import com.mindcore.oss.ai.local.ForegroundAppTracker
import com.mindcore.oss.ocr.ScreenshotOcrProcessor
import com.mindcore.oss.settings.ThemePreferences
import com.mindcore.oss.ui.compose.components.MindCoreIcon
import com.mindcore.oss.ui.compose.components.MindCoreIcons
import com.mindcore.oss.ui.compose.navigation.UiThemeMode
import com.mindcore.oss.ui.compose.theme.rememberReducedMotionEnabled
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import com.mindcore.oss.ui.compose.theme.MindCoreTheme
import com.mindcore.oss.ui.main.MainActivity
import kotlinx.coroutines.delay
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

/**
 * One-tap private screenshot service using Android 11+ AccessibilityService.takeScreenshot().
 * Once enabled in Accessibility Settings, captures directly from the Quick Settings tile with
 * no "Cast your screen?" confirmation prompt and without saving anything to the Gallery.
 */
class MindCoreAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private var activeOverlayView: View? = null
    private var activeOverlayLifecycleOwner: OverlayLifecycleOwner? = null
    private var dismissOverlayRunnable: Runnable? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            ForegroundAppTracker.onWindowStateChanged(
                context = this,
                packageName = event.packageName?.toString()
            )
        }
    }

    override fun onInterrupt() {
        // No continuous feedback active.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) {
            instance = null
        }
        removeOverlayImmediate()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        removeOverlayImmediate()
        ioExecutor.shutdown()
        super.onDestroy()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    fun captureScreenAfterShadeCollapse() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        } else {
            @Suppress("DEPRECATION")
            sendBroadcast(Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS))
        }

        // Wait for the Quick Settings shade animation to finish before grabbing the screen frame.
        mainHandler.postDelayed({ performTakeScreenshot() }, SHADE_COLLAPSE_DELAY_MS)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun performTakeScreenshot() {
        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            mainExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val hardwareBuffer = screenshot.hardwareBuffer
                    val colorSpace = screenshot.colorSpace
                    val softwareBitmap = try {
                        val wrapped = Bitmap.wrapHardwareBuffer(hardwareBuffer, colorSpace)
                        val copy = wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                        wrapped?.recycle()
                        copy
                    } finally {
                        hardwareBuffer.close()
                    }

                    if (softwareBitmap == null) {
                        Toast.makeText(
                            applicationContext,
                            R.string.capture_failed_toast,
                            Toast.LENGTH_SHORT
                        ).show()
                        return
                    }

                    ioExecutor.execute {
                        savePrivateBitmap(softwareBitmap)
                    }
                }

                override fun onFailure(errorCode: Int) {
                    mainHandler.post {
                        Toast.makeText(
                            applicationContext,
                            R.string.capture_failed_toast,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        )
    }

    private fun savePrivateBitmap(bitmap: Bitmap) {
        try {
            val capturesDir = File(filesDir, "captures").apply { mkdirs() }
            val outFile = File(capturesDir, "mindcore_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            ScreenshotOcrProcessor.processCapturedFile(applicationContext, outFile.absolutePath)
            mainHandler.post {
                triggerCaptureHaptic()
                showCaptureOverlay()
            }
        } catch (_: Throwable) {
            mainHandler.post {
                Toast.makeText(
                    applicationContext,
                    R.string.capture_failed_toast,
                    Toast.LENGTH_SHORT
                ).show()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun triggerCaptureHaptic() {
        CaptureHaptics.triggerHeavyClick(this)
    }

    fun showCaptureOverlayForPreview() {
        mainHandler.post { showCaptureOverlay() }
    }

    private fun showCaptureOverlay() {
        removeOverlayImmediate()
        val wm = getSystemService(WindowManager::class.java)
            ?: (getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
        if (wm == null) {
            Toast.makeText(applicationContext, R.string.capture_saved_toast, Toast.LENGTH_SHORT)
                .show()
            return
        }

        val density = resources.displayMetrics.density
        val overlayHeightPx = (108f * density).toInt()
        val overlayWidthPx = resources.displayMetrics.widthPixels

        val themeMode = UiThemeMode.fromThemeMode(ThemePreferences.getThemeMode(this))
        val dynamicThemeEnabled = ThemePreferences.isMaterialYouEnabled(this)

        var overlayVisible by mutableStateOf(false)
        val lifecycleOwner = OverlayLifecycleOwner().apply { onCreate() }

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
        }

        composeView.setContent {
            MindCoreTheme(
                themeMode = themeMode,
                dynamicThemeEnabled = dynamicThemeEnabled
            ) {
                LaunchedEffect(Unit) {
                    overlayVisible = true
                    delay(OVERLAY_DISPLAY_DURATION_MS)
                    overlayVisible = false
                    delay(OVERLAY_EXIT_DURATION_MS + 40L)
                    removeOverlayImmediate(composeView)
                }

                CaptureSavedOverlayContent(
                    visible = overlayVisible,
                    onViewClick = {
                        removeOverlayImmediate(composeView)
                        try {
                            val launchIntent = Intent(this, MainActivity::class.java).apply {
                                addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                                )
                            }
                            startActivity(launchIntent)
                        } catch (_: Throwable) {
                            // Ignore if activity launch fails from background.
                        }
                    }
                )
            }
        }

        // Fixed full-width overlay window positioned at bottom-center with OS windowAnimations = 0
        // so Compose's slideInVertically animates strictly straight up from the bottom edge
        // without WindowManager resizing from 0x0 or sliding from a corner.
        val params = WindowManager.LayoutParams(
            overlayWidthPx,
            overlayHeightPx,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            x = 0
            y = (28 * density).toInt()
            windowAnimations = 0
        }

        try {
            wm.addView(composeView, params)
            activeOverlayView = composeView
            activeOverlayLifecycleOwner = lifecycleOwner
            lifecycleOwner.onStart()
            lifecycleOwner.onResume()
        } catch (_: Throwable) {
            lifecycleOwner.onDestroy()
            Toast.makeText(applicationContext, R.string.capture_saved_toast, Toast.LENGTH_SHORT)
                .show()
            return
        }

        // Fallback safety cleanup in case composition is interrupted
        val fallbackDismiss = Runnable { removeOverlayImmediate(composeView) }
        dismissOverlayRunnable = fallbackDismiss
        mainHandler.postDelayed(
            fallbackDismiss,
            OVERLAY_DISPLAY_DURATION_MS + OVERLAY_EXIT_DURATION_MS + 500L
        )
    }

    private fun removeOverlayImmediate(target: View? = activeOverlayView) {
        if (target == null) return
        if (target === activeOverlayView) {
            dismissOverlayRunnable?.let { mainHandler.removeCallbacks(it) }
            dismissOverlayRunnable = null
        }
        try {
            val wm = getSystemService(WindowManager::class.java)
                ?: (getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
            wm?.removeViewImmediate(target)
        } catch (_: Throwable) {
            // View may already be detached.
        }
        if (target === activeOverlayView) {
            activeOverlayLifecycleOwner?.onDestroy()
            activeOverlayLifecycleOwner = null
            activeOverlayView = null
        }
    }

    private class OverlayLifecycleOwner :
        LifecycleOwner,
        SavedStateRegistryOwner,
        ViewModelStoreOwner {

        private val lifecycleRegistry = LifecycleRegistry(this)
        private val savedStateRegistryController = SavedStateRegistryController.create(this)
        private val store = ViewModelStore()

        override val lifecycle: Lifecycle
            get() = lifecycleRegistry

        override val savedStateRegistry: SavedStateRegistry
            get() = savedStateRegistryController.savedStateRegistry

        override val viewModelStore: ViewModelStore
            get() = store

        fun onCreate() {
            savedStateRegistryController.performAttach()
            savedStateRegistryController.performRestore(null)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        }

        fun onStart() {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        }

        fun onResume() {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        fun onDestroy() {
            if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            }
            store.clear()
        }
    }

    companion object {
        @Volatile
        var instance: MindCoreAccessibilityService? = null
            private set

        private const val SHADE_COLLAPSE_DELAY_MS = 550L
        private const val OVERLAY_ENTER_DURATION_MS = 220
        private const val OVERLAY_EXIT_DURATION_MS = 180L
        private const val OVERLAY_DISPLAY_DURATION_MS = 2500L
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CaptureSavedOverlayContent(
    visible: Boolean,
    onViewClick: () -> Unit
) {
    val reducedMotion = rememberReducedMotionEnabled()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = if (reducedMotion) {
                EnterTransition.None
            } else {
                slideInVertically(
                    animationSpec = tween(durationMillis = 220),
                    initialOffsetY = { it }
                ) + fadeIn(animationSpec = tween(durationMillis = 200))
            },
            exit = if (reducedMotion) {
                ExitTransition.None
            } else {
                slideOutVertically(
                    animationSpec = tween(durationMillis = 180),
                    targetOffsetY = { it }
                ) + fadeOut(animationSpec = tween(durationMillis = 160))
            }
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onViewClick),
                shape = MindCoreShapeTokens.Card,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                ),
                shadowElevation = 8.dp,
                tonalElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Saved to MindCore",
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        onClick = onViewClick,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Text(
                            text = "View",
                            style = MaterialTheme.typography.labelLargeEmphasized,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }
    }
}
