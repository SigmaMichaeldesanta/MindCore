package com.mindcore.oss.ai.local

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import org.json.JSONObject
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
    private const val RULES_ASSET_PATH = "config/foreground_rules.json"
    private const val POST_GAME_COOLDOWN_MS = 10_000L

    private data class ForegroundRules(
        val transientSystemPackages: Set<String> = emptySet(),
        val transientPrefixes: List<String> = emptyList(),
        val knownGamePackagePrefixes: List<String> = emptyList(),
        val heavyAppPackagePrefixes: List<String> = emptyList()
    )

    @Volatile
    private var cachedRules: ForegroundRules? = null

    private fun getRules(context: Context): ForegroundRules {
        cachedRules?.let { return it }
        return synchronized(this) {
            cachedRules ?: loadRules(context.applicationContext).also { cachedRules = it }
        }
    }

    private fun loadRules(context: Context): ForegroundRules {
        return runCatching {
            val raw = context.assets.open(RULES_ASSET_PATH).bufferedReader().use { it.readText() }
            val json = JSONObject(raw)

            fun readStrings(key: String): List<String> {
                val arr = json.optJSONArray(key) ?: return emptyList()
                return buildList {
                    for (i in 0 until arr.length()) {
                        arr.optString(i).trim().takeIf { it.isNotEmpty() }?.let(::add)
                    }
                }
            }

            ForegroundRules(
                transientSystemPackages = readStrings("transientSystemPackages").toSet(),
                transientPrefixes = readStrings("transientPrefixes").map { it.lowercase(Locale.US) },
                knownGamePackagePrefixes = readStrings("knownGamePackagePrefixes").map { it.lowercase(Locale.US) },
                heavyAppPackagePrefixes = readStrings("heavyAppPackagePrefixes").map { it.lowercase(Locale.US) }
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to load $RULES_ASSET_PATH", err)
        }.getOrDefault(ForegroundRules())
    }

    private val gameClassificationCache = ConcurrentHashMap<String, Boolean>()
    private val appLabelCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var currentForegroundPackage: String? = null

    @Volatile
    private var currentGamePackage: String? = null

    @Volatile
    private var lastGameExitElapsedMs: Long = 0L

    fun onWindowStateChanged(context: Context, packageName: String?) {
        val pkg = packageName?.trim()?.takeIf { it.isNotEmpty() } ?: return
        val appContext = context.applicationContext
        val rules = getRules(appContext)
        if (isTransientOverlayPackage(pkg, rules)) return
        if (pkg == currentForegroundPackage) return

        val previousGame = currentGamePackage
        currentForegroundPackage = pkg

        val isGame = isGamePackage(appContext, pkg, rules)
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

    private fun isTransientOverlayPackage(pkg: String, rules: ForegroundRules): Boolean {
        if (pkg in rules.transientSystemPackages) return true
        val lower = pkg.lowercase(Locale.US)
        return rules.transientPrefixes.any { lower.startsWith(it) }
    }

    @Suppress("DEPRECATION")
    private fun isGamePackage(context: Context, pkg: String, rules: ForegroundRules): Boolean {
        if (pkg == context.packageName) return false
        gameClassificationCache[pkg]?.let { return it }

        val lower = pkg.lowercase(Locale.US)
        if (rules.heavyAppPackagePrefixes.any { lower.startsWith(it) }) {
            gameClassificationCache[pkg] = true
            return true
        }
        if (rules.knownGamePackagePrefixes.any { lower.startsWith(it) }) {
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
