package com.mindcore.oss.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.mindcore.oss.R

/**
 * Handles system-level alarm triggers, Dismiss, and Snooze actions for MindCore reminders.
 * Uses a dedicated `USAGE_ALARM` notification channel, looping alarm ringtone, repeating
 * vibration waveform, WakeLock, and a Compose full-screen intent ([ReminderAlarmActivity]).
 */
class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val appCtx = context.applicationContext
        val screenshotId = intent.getLongExtra(EXTRA_SCREENSHOT_ID, -1L)
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().trim().ifBlank { "Upcoming Reminder" }
        val rawSnippet = intent.getStringExtra(EXTRA_SNIPPET).orEmpty().trim()
        val snippet = if (rawSnippet.isBlank() || rawSnippet.equals(title, ignoreCase = true)) {
            DEFAULT_ALARM_SUBTITLE
        } else {
            rawSnippet
        }

        val snoozeMinutes = AlarmPreferences.getSnoozeMinutes(appCtx)

        when (intent.action) {
            ACTION_STOP_ALARM -> {
                stopActiveAlarm(appCtx, screenshotId)
                return
            }
            ACTION_SNOOZE_ALARM -> {
                stopActiveAlarm(appCtx, screenshotId)
                ReminderAlarmScheduler.snoozeAlarm(
                    context = appCtx,
                    screenshotId = screenshotId,
                    title = title,
                    snippet = snippet,
                    snoozeMinutes = snoozeMinutes
                )
                return
            }
        }

        // Guard against duplicate triggers for the same reminder within 2 seconds
        val nowMs = System.currentTimeMillis()
        if (screenshotId > 0L && screenshotId == lastFiredScreenshotId && (nowMs - lastFiredAtMs) < DEDUPE_WINDOW_MS) {
            return
        }
        lastFiredScreenshotId = screenshotId
        lastFiredAtMs = nowMs

        // Ensure any previous ringtone, vibration, or wakelock is cleanly stopped first
        stopActiveAlarm(appCtx, -1L)

        ensureChannel(appCtx)
        acquireWakeLock(appCtx)
        playAlarmSound(appCtx)
        if (AlarmPreferences.isVibrationEnabled(appCtx)) {
            startVibration(appCtx)
        }

        val alarmActivityIntent = Intent(appCtx, ReminderAlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_SCREENSHOT_ID, screenshotId)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_SNIPPET, snippet)
        }
        val fullScreenPi = PendingIntent.getActivity(
            appCtx,
            notificationIdFor(screenshotId),
            alarmActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(appCtx, ReminderAlarmReceiver::class.java).apply {
            action = ACTION_STOP_ALARM
            putExtra(EXTRA_SCREENSHOT_ID, screenshotId)
        }
        val stopPi = PendingIntent.getBroadcast(
            appCtx,
            notificationIdFor(screenshotId) + 10_000,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(appCtx, ReminderAlarmReceiver::class.java).apply {
            action = ACTION_SNOOZE_ALARM
            putExtra(EXTRA_SCREENSHOT_ID, screenshotId)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_SNIPPET, snippet)
        }
        val snoozePi = PendingIntent.getBroadcast(
            appCtx,
            notificationIdFor(screenshotId) + 20_000,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appCtx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sparkle_orb)
            .setContentTitle(title)
            .setContentText(snippet)
            .setStyle(NotificationCompat.BigTextStyle().bigText(snippet))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSilent(true)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPi)
            .setFullScreenIntent(fullScreenPi, true)
            .setDeleteIntent(stopPi)
            .addAction(0, "Snooze ${snoozeMinutes}m", snoozePi)
            .addAction(0, "Dismiss", stopPi)
            .build()

        val nm = appCtx.getSystemService(NotificationManager::class.java)
        nm.notify(notificationIdFor(screenshotId), notification)

        // Launch the pure-Compose Material 3 Expressive alarm screen directly as well
        // (fullScreenIntent handles locked/keyguard cases; direct start covers unlocked screens).
        runCatching { appCtx.startActivity(alarmActivityIntent) }

        // Auto-stop after max ring duration so the device doesn't ring indefinitely if unattended
        autoStopRunnable?.let { mainHandler.removeCallbacks(it) }
        autoStopRunnable = Runnable { stopActiveAlarm(appCtx, screenshotId) }.also {
            mainHandler.postDelayed(it, MAX_RING_DURATION_MS)
        }
    }

    private fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        // Clean up legacy channels that attached their own alarm sound (causing double ringing!)
        for (oldId in listOf(LEGACY_CHANNEL_ID, LEGACY_CHANNEL_ID_V2)) {
            runCatching {
                if (nm.getNotificationChannel(oldId) != null) {
                    nm.deleteNotificationChannel(oldId)
                }
            }
        }
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Reminder Alarms",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "System-level alarms for flights, tickets, bookings, and reminders"
                // Disable channel sound & vibration so ONLY ReminderAlarmReceiver's single
                // controlled looping ringtone + repeating vibration waveform plays.
                setSound(null, null)
                enableVibration(false)
                setBypassDnd(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun acquireWakeLock(context: Context) {
        runCatching {
            releaseWakeLock()
            val pm = context.getSystemService(PowerManager::class.java) ?: return
            val wl = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "mindcore:ReminderAlarmWakeLock"
            )
            wl.setReferenceCounted(false)
            wl.acquire(MAX_RING_DURATION_MS + 5_000L)
            activeWakeLock = wl
        }
    }

    private fun playAlarmSound(context: Context) {
        try {
            stopActiveRingtone()
            val alarmUri = AlarmPreferences.getAlarmToneUri(context)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ringtone = RingtoneManager.getRingtone(context.applicationContext, alarmUri)
                ?: RingtoneManager.getRingtone(
                    context.applicationContext,
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                )
                ?: return
            ringtone.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone.isLooping = true
            }
            activeRingtone = ringtone
            ringtone.play()
        } catch (_: Throwable) {
        }
    }

    private fun startVibration(context: Context) {
        try {
            val vibrator = getVibrator(context) ?: return
            vibrator.vibrate(VibrationEffect.createWaveform(VIBRATION_PATTERN, 0))
            activeVibrator = vibrator
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val ACTION_TRIGGER_ALARM = "com.mindcore.oss.ACTION_TRIGGER_REMINDER_ALARM"
        const val ACTION_STOP_ALARM = "com.mindcore.oss.ACTION_STOP_REMINDER_ALARM"
        const val ACTION_SNOOZE_ALARM = "com.mindcore.oss.ACTION_SNOOZE_REMINDER_ALARM"
        const val EXTRA_SCREENSHOT_ID = "extra_screenshot_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_SNIPPET = "extra_snippet"

        private const val LEGACY_CHANNEL_ID = "mindcore_reminder_alarms"
        private const val LEGACY_CHANNEL_ID_V2 = "mindcore_reminder_alarms_v2"
        private const val CHANNEL_ID = "mindcore_reminder_alarms_v3"
        private const val DEFAULT_ALARM_SUBTITLE = "Reminder alarm · MindCore"
        private const val DEDUPE_WINDOW_MS = 2_000L
        private const val MAX_RING_DURATION_MS = 60_000L
        private val VIBRATION_PATTERN = longArrayOf(0L, 600L, 400L, 600L)
        private val mainHandler = Handler(Looper.getMainLooper())

        @Volatile
        private var lastFiredScreenshotId: Long = -1L

        @Volatile
        private var lastFiredAtMs: Long = 0L

        @Volatile
        private var activeRingtone: Ringtone? = null

        @Volatile
        private var activeVibrator: Vibrator? = null

        @Volatile
        private var activeWakeLock: PowerManager.WakeLock? = null

        @Volatile
        private var autoStopRunnable: Runnable? = null

        fun stopActiveAlarm(context: Context, screenshotId: Long = -1L) {
            autoStopRunnable?.let {
                mainHandler.removeCallbacks(it)
                autoStopRunnable = null
            }
            stopActiveRingtone()
            stopActiveVibration()
            releaseWakeLock()
            if (screenshotId > 0L) {
                runCatching {
                    val nm = context.getSystemService(NotificationManager::class.java)
                    nm?.cancel(notificationIdFor(screenshotId))
                }
            }
        }

        fun stopActiveRingtone() {
            try {
                activeRingtone?.stop()
                activeRingtone = null
            } catch (_: Throwable) {
            }
        }

        private fun stopActiveVibration() {
            try {
                activeVibrator?.cancel()
                activeVibrator = null
            } catch (_: Throwable) {
            }
        }

        private fun releaseWakeLock() {
            try {
                activeWakeLock?.let { if (it.isHeld) it.release() }
                activeWakeLock = null
            } catch (_: Throwable) {
            }
        }

        private fun getVibrator(context: Context): Vibrator? {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }

        internal fun notificationIdFor(screenshotId: Long): Int =
            5000 + (screenshotId and 0xFFFF).toInt()
    }
}
