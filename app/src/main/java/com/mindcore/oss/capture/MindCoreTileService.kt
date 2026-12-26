package com.mindcore.oss.capture

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.mindcore.oss.R

/**
 * Quick Settings tile ("Tap to MindCore") in the notification shade.
 * Once Accessibility is enabled once, tapping collapses the panel and captures directly
 * with zero confirmation dialogs and zero Gallery clutter.
 */
class MindCoreTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                subtitle = if (MindCoreAccessibilityService.instance != null) {
                    null
                } else {
                    getString(R.string.tile_setup_subtitle)
                }
            }
            updateTile()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Toast.makeText(this, R.string.capture_requires_android_11, Toast.LENGTH_SHORT).show()
            return
        }

        val service = MindCoreAccessibilityService.instance
        if (service != null) {
            service.captureScreenAfterShadeCollapse()
            return
        }

        Toast.makeText(this, R.string.enable_accessibility_toast, Toast.LENGTH_LONG).show()
        val settingsIntent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                REQUEST_ACCESSIBILITY_PI,
                settingsIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(settingsIntent)
        }
    }

    companion object {
        private const val REQUEST_ACCESSIBILITY_PI = 2002
    }
}
