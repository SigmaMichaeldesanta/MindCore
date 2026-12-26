package com.mindcore.oss.ui.compose.navigation

import com.mindcore.oss.settings.ThemeMode

enum class MindCoreDestination(val label: String) {
    Memories("Memories"),
    Reminders("Reminders"),
    Collections("Collections"),
    Settings("Settings")
}

enum class UiThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark");

    fun toThemeMode(): ThemeMode = when (this) {
        SYSTEM -> ThemeMode.SYSTEM
        LIGHT -> ThemeMode.LIGHT
        DARK -> ThemeMode.DARK
    }

    companion object {
        fun fromThemeMode(mode: ThemeMode): UiThemeMode = when (mode) {
            ThemeMode.SYSTEM -> SYSTEM
            ThemeMode.LIGHT -> LIGHT
            ThemeMode.DARK -> DARK
        }
    }
}

data class ModelOption(
    val id: String,
    val displayName: String,
    val subtitle: String = "",
    val sizeLabel: String? = null,
    val isDownloaded: Boolean = false
)

object SharedTransitionKeys {
    fun memoryCardKey(memoryId: String): String = "memory_card_$memoryId"
    fun memoryCardKey(memoryId: Long): String = memoryCardKey(memoryId.toString())

    fun memoryImageKey(memoryId: String): String = "memory_image_$memoryId"
    fun memoryImageKey(memoryId: Long): String = memoryImageKey(memoryId.toString())

    fun heroImageKey(memoryId: String): String = "hero_image_$memoryId"
    fun heroImageKey(memoryId: Long): String = heroImageKey(memoryId.toString())
}
