package com.mindcore.oss.alarm

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri

/**
 * Plain SharedPreferences store for reminder alarm customization:
 * ringtone URI, snooze duration, and vibration toggle.
 */
object AlarmPreferences {
    private const val PREFS_NAME = "mindcore_alarm_settings"
    private const val KEY_TONE_URI = "alarm_tone_uri"
    private const val KEY_SNOOZE_MINUTES = "alarm_snooze_minutes"
    private const val KEY_VIBRATION_ENABLED = "alarm_vibration_enabled"

    const val DEFAULT_SNOOZE_MINUTES = 10
    val SNOOZE_OPTIONS: List<Int> = listOf(5, 10, 15, 30)

    fun getAlarmToneUri(context: Context): Uri? {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_TONE_URI, null)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        return runCatching { Uri.parse(raw) }.getOrNull()
    }

    fun setAlarmToneUri(context: Context, uri: Uri?) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TONE_URI, uri?.toString())
            .apply()
    }

    fun getAlarmToneTitle(context: Context): String {
        val uri = getAlarmToneUri(context) ?: return "System default"
        return resolveRingtoneTitle(context, uri)
    }

    fun resolveRingtoneTitle(context: Context, uri: Uri?): String {
        if (uri == null) return "System default"
        return runCatching {
            RingtoneManager.getRingtone(context.applicationContext, uri)
                ?.getTitle(context.applicationContext)
                ?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: "System default"
    }

    fun getSnoozeMinutes(context: Context): Int {
        val saved = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_SNOOZE_MINUTES, DEFAULT_SNOOZE_MINUTES)
        return if (saved in SNOOZE_OPTIONS) saved else DEFAULT_SNOOZE_MINUTES
    }

    fun setSnoozeMinutes(context: Context, minutes: Int) {
        val coerced = if (minutes in SNOOZE_OPTIONS) minutes else DEFAULT_SNOOZE_MINUTES
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_SNOOZE_MINUTES, coerced)
            .apply()
    }

    fun isVibrationEnabled(context: Context): Boolean {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_VIBRATION_ENABLED, true)
    }

    fun setVibrationEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_VIBRATION_ENABLED, enabled)
            .apply()
    }
}
