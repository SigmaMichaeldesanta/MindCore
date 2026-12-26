package com.mindcore.oss.settings

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Persists AI provider configuration.
 *
 * The API key is stored exclusively in [EncryptedSharedPreferences] backed by Android Keystore.
 * Non-secret configuration fields are stored in a separate plain preferences file so they load
 * instantly on frame 1 without blocking on Keystore initialization.
 */
class AiSettingsStore(context: Context) {

    enum class BillingTier(val storageValue: String) {
        FREE_TIER_KEY("free_tier_key"),
        PAID_BILLING_KEY("paid_billing_key");

        companion object {
            fun fromStorage(value: String?): BillingTier {
                return entries.firstOrNull { it.storageValue == value } ?: FREE_TIER_KEY
            }
        }
    }

    data class AiConfig(
        val endpointName: String,
        val apiKey: String,
        val baseUrl: String,
        val chatCompletionsUrl: String,
        val selectedModelId: String,
        val billingTier: BillingTier,
        val holdSensitiveScreenshots: Boolean
    ) {
        val isConfigured: Boolean
            get() = apiKey.isNotBlank() &&
                chatCompletionsUrl.isNotBlank() &&
                selectedModelId.isNotBlank()
    }

    private val appContext = context.applicationContext

    private val configPrefs: SharedPreferences by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        appContext.getSharedPreferences(PREFS_CONFIG_NAME, Context.MODE_PRIVATE)
    }

    @Volatile
    private var cachedEncryptedPrefs: SharedPreferences? = null

    private fun getEncryptedPrefsOrNull(): SharedPreferences? {
        cachedEncryptedPrefs?.let { return it }
        return synchronized(this) {
            cachedEncryptedPrefs?.let { return it }
            try {
                val masterKey = MasterKey.Builder(appContext)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    appContext,
                    PREFS_SECRET_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                ).also { cachedEncryptedPrefs = it }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to initialize EncryptedSharedPreferences", t)
                null
            }
        }
    }

    fun getApiKey(): String {
        val prefs = getEncryptedPrefsOrNull() ?: return ""
        return try {
            prefs.getString(KEY_API_KEY, "").orEmpty()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to read API key from EncryptedSharedPreferences", t)
            ""
        }
    }

    /**
     * Persists the API key into Keystore-backed [EncryptedSharedPreferences].
     * Use [commit] = true when calling from a background thread to guarantee durability
     * before process exit.
     */
    fun setApiKey(apiKey: String, commit: Boolean = false): Boolean {
        val prefs = getEncryptedPrefsOrNull() ?: return false
        return try {
            val editor = prefs.edit().putString(KEY_API_KEY, apiKey.trim())
            if (commit) editor.commit() else {
                editor.apply()
                true
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to persist API key to EncryptedSharedPreferences", t)
            false
        }
    }

    fun clearApiKey(commit: Boolean = false): Boolean {
        val prefs = getEncryptedPrefsOrNull() ?: return false
        return try {
            val editor = prefs.edit().remove(KEY_API_KEY)
            if (commit) editor.commit() else {
                editor.apply()
                true
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to clear API key from EncryptedSharedPreferences", t)
            false
        }
    }

    fun getEndpointName(): String {
        return configPrefs.getString(KEY_ENDPOINT_NAME, "").orEmpty()
    }

    fun setEndpointName(name: String, commit: Boolean = false) {
        val editor = configPrefs.edit().putString(KEY_ENDPOINT_NAME, name.trim())
        if (commit) editor.commit() else editor.apply()
    }

    fun getBaseUrl(): String {
        return configPrefs.getString(KEY_BASE_URL, "").orEmpty()
    }

    fun setBaseUrl(url: String, commit: Boolean = false) {
        val editor = configPrefs.edit().putString(KEY_BASE_URL, url.trim())
        if (commit) editor.commit() else editor.apply()
    }

    fun getChatCompletionsUrl(): String {
        return configPrefs.getString(KEY_CHAT_COMPLETIONS_URL, "").orEmpty()
    }

    fun setChatCompletionsUrl(url: String, commit: Boolean = false) {
        val editor = configPrefs.edit().putString(KEY_CHAT_COMPLETIONS_URL, url.trim())
        if (commit) editor.commit() else editor.apply()
    }

    fun getSelectedModelId(): String {
        return configPrefs.getString(KEY_SELECTED_MODEL_ID, "").orEmpty()
    }

    fun setSelectedModelId(modelId: String, commit: Boolean = false) {
        val editor = configPrefs.edit().putString(KEY_SELECTED_MODEL_ID, modelId.trim())
        if (commit) editor.commit() else editor.apply()
    }

    fun getBillingTier(): BillingTier {
        return BillingTier.fromStorage(configPrefs.getString(KEY_BILLING_TIER, null))
    }

    fun setBillingTier(tier: BillingTier, commit: Boolean = false) {
        val editor = configPrefs.edit().putString(KEY_BILLING_TIER, tier.storageValue)
        if (commit) editor.commit() else editor.apply()
    }

    fun isHoldSensitiveScreenshots(): Boolean {
        return configPrefs.getBoolean(KEY_HOLD_SENSITIVE, true)
    }

    fun setHoldSensitiveScreenshots(hold: Boolean, commit: Boolean = false) {
        val editor = configPrefs.edit().putBoolean(KEY_HOLD_SENSITIVE, hold)
        if (commit) editor.commit() else editor.apply()
    }

    fun getConfig(): AiConfig {
        return AiConfig(
            endpointName = getEndpointName(),
            apiKey = getApiKey(),
            baseUrl = getBaseUrl(),
            chatCompletionsUrl = getChatCompletionsUrl(),
            selectedModelId = getSelectedModelId(),
            billingTier = getBillingTier(),
            holdSensitiveScreenshots = isHoldSensitiveScreenshots()
        )
    }

    fun isConfigured(): Boolean = getConfig().isConfigured

    companion object {
        private const val TAG = "AiSettingsStore"
        private const val PREFS_CONFIG_NAME = "mindcore_ai_settings"
        private const val PREFS_SECRET_NAME = "mindcore_ai_secrets"

        private const val KEY_API_KEY = "api_key"
        private const val KEY_ENDPOINT_NAME = "endpoint_name"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_CHAT_COMPLETIONS_URL = "chat_completions_url"
        private const val KEY_SELECTED_MODEL_ID = "selected_model_id"
        private const val KEY_BILLING_TIER = "billing_tier"
        private const val KEY_HOLD_SENSITIVE = "hold_sensitive_screenshots"

        fun deriveChatCompletionsUrl(baseUrl: String): String {
            val clean = baseUrl.trim().trimEnd('/')
            return if (clean.isEmpty()) "" else "$clean/chat/completions"
        }
    }
}
