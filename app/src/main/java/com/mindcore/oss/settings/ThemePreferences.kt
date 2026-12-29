package com.mindcore.oss.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import com.mindcore.oss.R

enum class ThemeMode(
    val wireValue: String,
    val nightMode: Int,
    val labelRes: Int
) {
    SYSTEM("system", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, R.string.settings_theme_system),
    DARK("dark", AppCompatDelegate.MODE_NIGHT_YES, R.string.settings_theme_dark),
    LIGHT("light", AppCompatDelegate.MODE_NIGHT_NO, R.string.settings_theme_light);

    companion object {
        fun fromWire(value: String?): ThemeMode {
            return entries.firstOrNull { it.wireValue == value } ?: SYSTEM
        }
    }
}

object ThemePreferences {
    private const val PREFS_NAME = "mindcore_theme_prefs"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_MATERIAL_YOU = "material_you_enabled"
    private const val KEY_OLED_BLACK = "oled_black_enabled"
    private const val KEY_REDUCE_MOTION = "reduce_motion_enabled"
    private const val KEY_USE_24_HOUR_FORMAT = "use_24_hour_format"

    @Volatile
    private var cachedUse24HourFormat: Boolean = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getThemeMode(context: Context): ThemeMode {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ThemeMode.fromWire(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.wireValue))
    }

    fun setThemeMode(context: Context, mode: ThemeMode) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, mode.wireValue)
            .apply()
        AppCompatDelegate.setDefaultNightMode(mode.nightMode)
    }

    fun isMaterialYouEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_MATERIAL_YOU, false)
    }

    fun setMaterialYouEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_MATERIAL_YOU, enabled)
            .apply()
    }

    fun isOledBlackEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_OLED_BLACK, false)
    }

    fun setOledBlackEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_OLED_BLACK, enabled)
            .apply()
    }

    fun isReduceMotionEnabled(context: Context): Boolean {
        return prefs(context).getBoolean(KEY_REDUCE_MOTION, false)
    }

    fun setReduceMotionEnabled(context: Context, enabled: Boolean) {
        prefs(context)
            .edit()
            .putBoolean(KEY_REDUCE_MOTION, enabled)
            .apply()
    }

    fun isUse24HourFormat(context: Context): Boolean {
        return prefs(context).getBoolean(KEY_USE_24_HOUR_FORMAT, false).also {
            cachedUse24HourFormat = it
        }
    }

    fun setUse24HourFormat(context: Context, enabled: Boolean) {
        cachedUse24HourFormat = enabled
        prefs(context)
            .edit()
            .putBoolean(KEY_USE_24_HOUR_FORMAT, enabled)
            .apply()
    }

    fun isUse24HourFormatCached(): Boolean = cachedUse24HourFormat

    fun timePattern(use24Hour: Boolean = cachedUse24HourFormat): String =
        if (use24Hour) "HH:mm" else "h:mm a"

    private val INLINE_24H_TIME_REGEX = Regex("""(?<!\d)([01]?\d|2[0-3]):([0-5]\d)(?!\d|\s*[AaPp]\.?[Mm]\.?)""")
    private val INLINE_12H_TIME_REGEX = Regex("""(?<!\d)(1[0-2]|0?[1-9]):([0-5]\d)\s*([AaPp])\.?[Mm]\.?""")

    /**
     * Converts inline clock times in stored snippets (e.g. `Mon, 4 Jan · 21:00` or `9:00 PM`)
     * to match the user's active 12-hour / 24-hour preference dynamically.
     */
    fun formatInlineTimes(text: String, use24Hour: Boolean = cachedUse24HourFormat): String {
        if (text.isBlank()) return text
        return if (use24Hour) {
            INLINE_12H_TIME_REGEX.replace(text) { m ->
                var hour = m.groupValues[1].toInt()
                val minute = m.groupValues[2]
                val isPm = m.groupValues[3].equals("p", ignoreCase = true)
                if (isPm && hour in 1..11) hour += 12
                if (!isPm && hour == 12) hour = 0
                String.format(java.util.Locale.US, "%02d:%s", hour, minute)
            }
        } else {
            INLINE_24H_TIME_REGEX.replace(text) { m ->
                val rawHour = m.groupValues[1].toInt()
                val minute = m.groupValues[2]
                val period = if (rawHour >= 12) "pm" else "am"
                val displayHour = when {
                    rawHour == 0 -> 12
                    rawHour > 12 -> rawHour - 12
                    else -> rawHour
                }
                "$displayHour:$minute $period"
            }
        }
    }

    fun registerPreferenceChangeListener(
        context: Context,
        listener: SharedPreferences.OnSharedPreferenceChangeListener
    ) {
        prefs(context).registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterPreferenceChangeListener(
        context: Context,
        listener: SharedPreferences.OnSharedPreferenceChangeListener
    ) {
        prefs(context).unregisterOnSharedPreferenceChangeListener(listener)
    }

    fun applySavedTheme(context: Context) {
        AppCompatDelegate.setDefaultNightMode(getThemeMode(context).nightMode)
        isUse24HourFormat(context)
    }
}
