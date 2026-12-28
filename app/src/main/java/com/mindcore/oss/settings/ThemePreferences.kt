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
    }
}
