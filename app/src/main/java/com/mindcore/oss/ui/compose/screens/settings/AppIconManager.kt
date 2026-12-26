package com.mindcore.oss.ui.compose.screens.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import com.mindcore.oss.R

/**
 * Available MindCore launcher icon variants mapped to `<activity-alias>` entries in
 * `AndroidManifest.xml`. Declaration order matches the in-app picker order.
 */
enum class AppIconVariant(
    val title: String,
    val alias: String,
    @DrawableRes val previewRes: Int
) {
    OLIVE(
        title = "Muted Olive Green",
        alias = "com.mindcore.oss.ui.main.MainActivityOlive",
        previewRes = R.drawable.ic_app_icon_olive
    ),
    BLUE(
        title = "Blue",
        alias = "com.mindcore.oss.ui.main.MainActivityBlue",
        previewRes = R.drawable.ic_app_icon_blue
    ),
    RGBY(
        title = "RGBY",
        alias = "com.mindcore.oss.ui.main.MainActivityRgby",
        previewRes = R.drawable.ic_app_icon_rgby
    );

    companion object {
        fun fromName(name: String?): AppIconVariant? =
            entries.firstOrNull { it.name == name }
    }
}

/**
 * Persists and applies the active MindCore launcher icon via `<activity-alias>` switching.
 */
object AppIconManager {

    private const val PREFS_NAME = "mindcore_app_icon_prefs"
    private const val KEY_SELECTED_ICON = "selected_app_icon"

    /**
     * Returns the currently active [AppIconVariant] by checking actual enabled component states
     * via [PackageManager.getComponentEnabledSetting], falling back to SharedPreferences, and
     * defaulting to [AppIconVariant.OLIVE].
     */
    fun getSelectedIcon(context: Context): AppIconVariant {
        val appContext = context.applicationContext
        val pm = appContext.packageManager

        val enabledVariant = AppIconVariant.entries.firstOrNull { variant ->
            pm.getComponentEnabledSetting(ComponentName(appContext, variant.alias)) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
        if (enabledVariant != null) {
            return enabledVariant
        }

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedName = prefs.getString(KEY_SELECTED_ICON, null)
        return AppIconVariant.fromName(savedName) ?: AppIconVariant.OLIVE
    }

    /**
     * Persists [variant] and switches the active launcher `<activity-alias>`.
     * Always enables the target alias FIRST before disabling the other aliases so zero aliases
     * are never left enabled.
     */
    fun applyIcon(context: Context, variant: AppIconVariant) {
        val appContext = context.applicationContext
        val pm = appContext.packageManager

        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SELECTED_ICON, variant.name)
            .apply()

        val targetComponent = ComponentName(appContext, variant.alias)
        if (pm.getComponentEnabledSetting(targetComponent) !=
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        ) {
            pm.setComponentEnabledSetting(
                targetComponent,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
        }

        for (other in AppIconVariant.entries) {
            if (other == variant) continue
            val otherComponent = ComponentName(appContext, other.alias)
            if (pm.getComponentEnabledSetting(otherComponent) !=
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            ) {
                pm.setComponentEnabledSetting(
                    otherComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }
}
