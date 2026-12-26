package com.mindcore.oss.settings

import android.content.Context
import java.util.Calendar

/**
 * Plain SharedPreferences store for the Home welcome greeting.
 * Zero Keystore / EncryptedSharedPreferences overhead.
 */
object GreetingPreferences {

    private const val PREFS_NAME = "mindcore_greeting_prefs"
    private const val KEY_ENABLED = "greeting_enabled"
    private const val KEY_USER_NAME = "greeting_user_name"

    fun isGreetingEnabled(context: Context): Boolean {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, true)
    }

    fun setGreetingEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }

    fun getUserName(context: Context): String {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_USER_NAME, "")
            ?.trim()
            .orEmpty()
    }

    fun setUserName(context: Context, name: String) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_USER_NAME, name.trim())
            .apply()
    }

    fun timeOfDayGreeting(hour: Int, minute: Int): String {
        val totalMinutes = (hour.coerceIn(0, 23) * 60) + minute.coerceIn(0, 59)
        return when {
            totalMinutes in (5 * 60)..(11 * 60 + 59) -> "Good morning"
            totalMinutes in (12 * 60)..(16 * 60 + 59) -> "Good afternoon"
            totalMinutes in (17 * 60)..(18 * 60 + 29) -> "Good evening"
            else -> "Good night"
        }
    }

    fun formatGreeting(context: Context): String {
        val cal = Calendar.getInstance()
        val timeGreeting = timeOfDayGreeting(
            hour = cal.get(Calendar.HOUR_OF_DAY),
            minute = cal.get(Calendar.MINUTE)
        )
        val name = getUserName(context)
        return if (name.isNotBlank()) "$timeGreeting, $name" else timeGreeting
    }
}
