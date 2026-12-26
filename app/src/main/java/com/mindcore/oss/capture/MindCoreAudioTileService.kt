package com.mindcore.oss.capture

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.mindcore.oss.audio.AudioCaptureActivity

/**
 * Second Quick Settings tile ("Record Audio") in the notification shade.
 * Emits the same heavy haptic pulse as the screenshot tile and opens [AudioCaptureActivity]
 * after collapsing the shade so the user can record and save an AI-transcribed voice memo.
 */
class MindCoreAudioTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        CaptureHaptics.triggerHeavyClick(this)

        val captureIntent = Intent(this, AudioCaptureActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                REQUEST_AUDIO_CAPTURE_PI,
                captureIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(captureIntent)
        }
    }

    companion object {
        private const val REQUEST_AUDIO_CAPTURE_PI = 2003
    }
}
