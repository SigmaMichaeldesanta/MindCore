package com.mindcore.oss.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.settings.ThemePreferences
import com.mindcore.oss.ui.main.MainActivity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Schedules system-level reminder alarms behaving like the Android Clock app:
 * - Uses [AlarmManager.setAlarmClock] when exact alarms are allowed so the OS displays the
 *   system alarm indicator, wakes the device reliably from Doze, and fires precisely on time.
 * - Gracefully falls back to [AlarmManager.setExactAndAllowWhileIdle] /
 *   [AlarmManager.setAndAllowWhileIdle] if exact-alarm permission is denied.
 * - Respects per-reminder mute state stored in SQLite (`screenshots.is_alarm_muted`).
 */
object ReminderAlarmScheduler {

    private const val TAG = "ReminderAlarmScheduler"
    const val DEFAULT_SNOOZE_MINUTES = 10

    fun canScheduleExactAlarms(context: Context): Boolean {
        val am = context.applicationContext.getSystemService(AlarmManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun isAlarmMuted(context: Context, screenshotId: Long): Boolean {
        return MindCoreRepository.getInstance(context).isAlarmMuted(screenshotId)
    }

    fun isReminderDismissed(context: Context, screenshotId: Long): Boolean {
        return MindCoreRepository.getInstance(context).isReminderDismissed(screenshotId)
    }

    fun scheduleIfUpcoming(
        context: Context,
        screenshotId: Long,
        title: String,
        snippet: String,
        isoDatetime: String?
    ) {
        if (isReminderDismissed(context, screenshotId) || isAlarmMuted(context, screenshotId)) return
        val triggerAtMillis = parseDatetimeMillis(isoDatetime) ?: return
        if (triggerAtMillis <= System.currentTimeMillis()) return
        scheduleAtMillis(context, screenshotId, title, snippet, triggerAtMillis)
    }

    fun snoozeAlarm(
        context: Context,
        screenshotId: Long,
        title: String,
        snippet: String,
        snoozeMinutes: Int = AlarmPreferences.getSnoozeMinutes(context)
    ) {
        val triggerAtMillis = System.currentTimeMillis() + (snoozeMinutes * 60_000L)
        scheduleAtMillis(context, screenshotId, title, snippet, triggerAtMillis)
        Log.d(TAG, "Snoozed alarm #$screenshotId for ${snoozeMinutes}m")
    }

    fun scheduleAtMillis(
        context: Context,
        screenshotId: Long,
        title: String,
        snippet: String,
        triggerAtMillis: Long
    ) {
        if (triggerAtMillis <= System.currentTimeMillis()) return
        val appCtx = context.applicationContext
        val alarmManager = appCtx.getSystemService(AlarmManager::class.java) ?: return
        val triggerPi = buildTriggerPendingIntent(appCtx, screenshotId, title, snippet)
        val showPi = buildShowPendingIntent(appCtx, screenshotId)

        val exactAllowed = canScheduleExactAlarms(appCtx)
        if (exactAllowed) {
            try {
                val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showPi)
                alarmManager.setAlarmClock(info, triggerPi)
                Log.d(TAG, "Scheduled system AlarmClock #$screenshotId at $triggerAtMillis ($title)")
                return
            } catch (se: SecurityException) {
                Log.w(TAG, "setAlarmClock denied for #$screenshotId, trying fallback", se)
            }
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, triggerPi)
                Log.d(TAG, "Scheduled exact fallback alarm #$screenshotId at $triggerAtMillis")
                return
            } catch (se: SecurityException) {
                Log.w(TAG, "setExactAndAllowWhileIdle denied for #$screenshotId, using inexact", se)
            }
        }

        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, triggerPi)
        Log.d(TAG, "Scheduled inexact fallback alarm #$screenshotId at $triggerAtMillis")
    }

    fun cancelAlarm(context: Context, screenshotId: Long) {
        val appCtx = context.applicationContext
        val alarmManager = appCtx.getSystemService(AlarmManager::class.java) ?: return
        val pi = buildTriggerPendingIntent(appCtx, screenshotId, "", "")
        alarmManager.cancel(pi)
        pi.cancel()
    }

    /**
     * Deletes only the reminder attached to [screenshotId] (cancelling its alarm and any posted
     * notification, clearing reminder metadata, and preventing automatic re-detection) while
     * keeping the underlying memory card, capture file, and collections intact.
     */
    fun deleteReminderOnly(context: Context, screenshotId: Long): Boolean {
        val appCtx = context.applicationContext
        cancelAlarm(appCtx, screenshotId)
        runCatching {
            appCtx.getSystemService(NotificationManager::class.java)
                ?.cancel(ReminderAlarmReceiver.notificationIdFor(screenshotId))
        }
        return MindCoreRepository.getInstance(appCtx).clearReminder(screenshotId)
    }

    /**
     * Reschedules all future unmuted alarms from SQLite (called on boot, time/timezone change,
     * exact alarm permission granted, or app upgrade backfill).
     */
    fun rescheduleAllUpcoming(context: Context): Int {
        val appCtx = context.applicationContext
        val repo = MindCoreRepository.getInstance(appCtx)
        val all = runCatching { repo.getAllScreenshots() }.getOrDefault(emptyList())
        val now = System.currentTimeMillis()
        var count = 0
        for (entity in all) {
            if (entity.isReminderDismissed) continue
            val rawIso = entity.detectedDatetime
            if (rawIso.isNullOrBlank()) continue
            val millis = parseDatetimeMillis(rawIso) ?: continue
            if (millis <= now) continue
            if (entity.isAlarmMuted) continue
            val title = entity.title.ifBlank { "Upcoming Reminder" }
            val snippet = entity.reminderSnippet.ifBlank { entity.summary.take(90) }
                .ifBlank { "Scheduled memory reminder" }
            scheduleAtMillis(appCtx, entity.id, title, snippet, millis)
            count++
        }
        Log.d(TAG, "Rescheduled $count upcoming alarm(s)")
        return count
    }

    fun formatDisplayDatetime(isoDatetime: String?): String? {
        val millis = parseDatetimeMillis(isoDatetime) ?: return isoDatetime?.trim()?.takeIf { it.isNotEmpty() }
        return SimpleDateFormat("EEE, MMM d · ${ThemePreferences.timePattern()}", Locale.getDefault()).format(millis)
    }

    internal fun parseDatetimeMillis(raw: String?): Long? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty() || text.equals("null", ignoreCase = true)) return null

        val dateTimePatterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm"
        )
        for (pattern in dateTimePatterns) {
            runCatching {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                fmt.parse(text)?.let { return it.time }
            }
        }

        runCatching {
            val dateOnly = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            dateOnly.parse(text)?.let { parsed ->
                val cal = Calendar.getInstance().apply {
                    time = parsed
                    set(Calendar.HOUR_OF_DAY, 9)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                return cal.timeInMillis
            }
        }
        return null
    }

    private fun buildTriggerPendingIntent(
        context: Context,
        screenshotId: Long,
        title: String,
        snippet: String
    ): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_TRIGGER_ALARM
            putExtra(ReminderAlarmReceiver.EXTRA_SCREENSHOT_ID, screenshotId)
            putExtra(ReminderAlarmReceiver.EXTRA_TITLE, title)
            putExtra(ReminderAlarmReceiver.EXTRA_SNIPPET, snippet)
        }
        return PendingIntent.getBroadcast(
            context,
            3000 + (screenshotId and 0xFFFF).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildShowPendingIntent(
        context: Context,
        screenshotId: Long
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (screenshotId > 0L) {
                putExtra(MainActivity.EXTRA_INITIAL_MEMORY_ID, screenshotId.toString())
            }
        }
        return PendingIntent.getActivity(
            context,
            4000 + (screenshotId and 0xFFFF).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
