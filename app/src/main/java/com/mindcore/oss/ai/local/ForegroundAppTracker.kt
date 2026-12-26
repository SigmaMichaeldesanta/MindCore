package com.mindcore.oss.ai.local

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight, zero-extra-permission tracker for foreground games across all RAM tiers
 * (4 GB, 8 GB, 12 GB+).
 *
 * Driven by `TYPE_WINDOW_STATE_CHANGED` events from [com.mindcore.oss.capture.MindCoreAccessibilityService].
 * Detects games using:
 * 1. Android API 26+ `ApplicationInfo.CATEGORY_GAME`
 * 2. Legacy `ApplicationInfo.FLAG_IS_GAME`
 * 3. Known major mobile game package prefixes (safety net for sideloaded APKs missing category tags)
 *
 * Transient system overlays (SystemUI, IME keyboards, volume/assistant popups) are ignored so
 * adjusting volume or pulling down the notification shade inside a game never clears game mode.
 */
object ForegroundAppTracker {
    private const val TAG = "ForegroundAppTracker"
    private const val POST_GAME_COOLDOWN_MS = 10_000L

    private val gameClassificationCache = ConcurrentHashMap<String, Boolean>()
    private val appLabelCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var currentForegroundPackage: String? = null

    @Volatile
    private var currentGamePackage: String? = null

    @Volatile
    private var lastGameExitElapsedMs: Long = 0L

    private val TRANSIENT_SYSTEM_PACKAGES = setOf(
        "com.android.systemui",
        "android",
        "com.google.android.gms",
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller",
        "com.miui.securitycenter",
        "com.samsung.android.game.gametools"
    )

    private val TRANSIENT_PREFIXES = listOf(
        "com.google.android.inputmethod",
        "com.touchtype.swiftkey",
        "com.samsung.android.honeyboard",
        "com.gboard",
        "com.sohu.inputmethod",
        "com.baidu.input"
    )

    private val KNOWN_GAME_PACKAGE_PREFIXES = listOf(
        "com.tencent.ig",                 // PUBG Mobile Global
        "com.pubg.",                      // BGMI / PUBG KR / PUBG Lite / New State
        "com.rekoo.pubgm",                // PUBG Mobile TW
        "com.vng.pubgmobile",             // PUBG Mobile VN
        "com.krafton.",                   // Krafton / BGMI / PUBG
        "com.activision.callofduty",      // Call of Duty Mobile / Warzone
        "com.garena.game.",               // Garena CODM / Delta Force / Free Fire
        "com.proxima.dfm",                // Delta Force Mobile
        "com.deltaforce.",                // Delta Force variants
        "com.dts.freefire",               // Free Fire / Free Fire Max
        "com.mihoyo.",                    // Genshin / Honkai
        "com.hoyoverse.",                 // HoYoverse games
        "com.cognosphere.",               // Genshin / HSR global
        "com.supercell.",                 // Clash / Brawl Stars
        "com.riotgames.",                 // Wild Rift / TFT / Valorant Mobile
        "com.ea.game.",                   // EA Sports / Apex / FC Mobile
        "com.ea.gp.",                     // EA Mobile
        "com.epicgames.",                 // Fortnite / Epic
        "com.roblox.",                    // Roblox
        "com.mojang.",                    // Minecraft
        "com.mobile.legends",             // MLBB
        "com.netease.",                   // NetEase games
        "com.gameloft.",                  // Asphalt / Gameloft
        "com.rockstargames.",             // GTA
        "com.kurogame.",                  // Wuthering Waves
        "com.levelinfinite."              // Level Infinite titles
    )

    /**
     * Optional list of heavy non-game app package prefixes (e.g., video editors, benchmarks,
     * local AI apps) that should immediately preempt/unload background AI just like games.
     * Example: "com.example.heavyapp"
     */
    private val HEAVY_APP_PACKAGE_PREFIXES: List<String> = listOf(
        // Add heavy non-game package prefixes here
    )

    fun onWindowStateChanged(context: Context, packageName: String?) {
        val pkg = packageName?.trim()?.takeIf { it.isNotEmpty() } ?: return
        if (isTransientOverlayPackage(pkg)) return
        if (pkg == currentForegroundPackage) return

        val appContext = context.applicationContext
        val previousGame = currentGamePackage
        currentForegroundPackage = pkg

        val isGame = isGamePackage(appContext, pkg)
        if (isGame) {
            currentGamePackage = pkg
            val label = resolveAppLabel(appContext, pkg)
            if (previousGame != pkg) {
                Log.i(TAG, "Game entered foreground: $label ($pkg) — yielding background AI")
                OptimizedLiteRtEngine.getInstance(appContext)
                    .notifyHeavyForegroundApp("Game active ($label)")
            }
        } else {
            if (previousGame != null) {
                currentGamePackage = null
                lastGameExitElapsedMs = SystemClock.elapsedRealtime()
                Log.d(TAG, "Exited game ($previousGame) -> $pkg; starting ${POST_GAME_COOLDOWN_MS / 1000}s cooldown")
            }
        }
    }

    /**
     * Returns the display label of the active foreground game, or `null` when no game is active
     * (or the screen is currently off / non-interactive so background work can proceed safely).
     */
    fun activeGameLabel(context: Context): String? {
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isInteractive) {
            // Screen is off — safe to let idle background summarization proceed (unless audio is active).
            return null
        }
        val pkg = currentGamePackage ?: return null
        return resolveAppLabel(context.applicationContext, pkg)
    }

    fun isGameInForeground(context: Context): Boolean = activeGameLabel(context) != null

    /**
     * Brief cooldown after exiting a game so quick notification checks or app switches back
     * into the match don't immediately trigger model loading.
     */
    fun isInPostGameCooldown(context: Context): Boolean {
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isInteractive) return false
        val exitMs = lastGameExitElapsedMs
        if (exitMs <= 0L) return false
        val elapsed = SystemClock.elapsedRealtime() - exitMs
        return elapsed in 0L until POST_GAME_COOLDOWN_MS
    }

    private fun isTransientOverlayPackage(pkg: String): Boolean {
        if (pkg in TRANSIENT_SYSTEM_PACKAGES) return true
        val lower = pkg.lowercase(Locale.US)
        return TRANSIENT_PREFIXES.any { lower.startsWith(it) }
    }

    @Suppress("DEPRECATION")
    private fun isGamePackage(context: Context, pkg: String): Boolean {
        if (pkg == context.packageName) return false
        gameClassificationCache[pkg]?.let { return it }

        val lower = pkg.lowercase(Locale.US)
        if (HEAVY_APP_PACKAGE_PREFIXES.any { lower.startsWith(it.lowercase(Locale.US)) }) {
            gameClassificationCache[pkg] = true
            return true
        }
        if (KNOWN_GAME_PACKAGE_PREFIXES.any { lower.startsWith(it) }) {
            gameClassificationCache[pkg] = true
            return true
        }

        val detected = runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getApplicationInfo(
                    pkg,
                    PackageManager.ApplicationInfoFlags.of(0)
                )
            } else {
                context.packageManager.getApplicationInfo(pkg, 0)
            }
            val categoryMatch = info.category == ApplicationInfo.CATEGORY_GAME
            val legacyFlagMatch = (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
            categoryMatch || legacyFlagMatch
        }.getOrDefault(false)

        gameClassificationCache[pkg] = detected
        return detected
    }

    @Suppress("DEPRECATION")
    private fun resolveAppLabel(context: Context, pkg: String): String {
        appLabelCache[pkg]?.let { return it }
        val label = runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getApplicationInfo(
                    pkg,
                    PackageManager.ApplicationInfoFlags.of(0)
                )
            } else {
                context.packageManager.getApplicationInfo(pkg, 0)
            }
            context.packageManager.getApplicationLabel(info).toString().trim()
        }.getOrNull()?.takeIf { it.isNotEmpty() } ?: pkg.substringAfterLast('.')
        appLabelCache[pkg] = label
        return label
    }
}
