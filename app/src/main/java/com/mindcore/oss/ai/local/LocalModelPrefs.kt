package com.mindcore.oss.ai.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Persists local LiteRT-LM model selection, backend preference, idle auto-unload interval,
 * and optional Hugging Face token (encrypted via Android Keystore / EncryptedSharedPreferences).
 */
class LocalModelPrefs(context: Context) {
    private val appContext = context.applicationContext

    private val prefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val encryptedPrefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            appContext,
            ENCRYPTED_PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun getSelectedOcrModelId(): String {
        val stored = prefs.getString(KEY_OCR_MODEL_ID, LocalModelCatalog.DEFAULT_OCR_ID)
            ?.trim()
            .orEmpty()
        val isValid = stored.isNotEmpty() && LocalModelCatalog.ocrModels.any { it.id == stored }
        if (!isValid) {
            if (stored.isNotEmpty()) {
                prefs.edit().putString(KEY_OCR_MODEL_ID, LocalModelCatalog.DEFAULT_OCR_ID).apply()
            }
            return LocalModelCatalog.DEFAULT_OCR_ID
        }
        return stored
    }

    fun setSelectedOcrModelId(modelId: String) {
        prefs.edit().putString(KEY_OCR_MODEL_ID, modelId.trim()).apply()
    }

    fun getSelectedOcrModel(): LocalModelSpec {
        return LocalModelCatalog.findOcrById(getSelectedOcrModelId())
    }

    fun getSelectedLlmModelId(): String {
        val stored = prefs.getString(KEY_LLM_MODEL_ID, LocalModelCatalog.DEFAULT_LLM_ID)
            ?.trim()
            .orEmpty()
        val isValid = stored.isNotEmpty() && LocalModelCatalog.llmModels.any { it.id == stored }
        if (!isValid) {
            if (stored.isNotEmpty()) {
                prefs.edit().putString(KEY_LLM_MODEL_ID, LocalModelCatalog.DEFAULT_LLM_ID).apply()
            }
            return LocalModelCatalog.DEFAULT_LLM_ID
        }
        return stored
    }

    fun setSelectedLlmModelId(modelId: String) {
        prefs.edit().putString(KEY_LLM_MODEL_ID, modelId.trim()).apply()
    }

    fun getSelectedLlmModel(): LocalModelSpec {
        return LocalModelCatalog.findLlmById(getSelectedLlmModelId())
    }

    fun getSelectedAsrModelId(): String {
        val stored = prefs.getString(KEY_ASR_MODEL_ID, LocalModelCatalog.DEFAULT_ASR_ID)
            ?.trim()
            .orEmpty()
        val isValid = stored.isNotEmpty() && LocalModelCatalog.asrModels.any { it.id == stored }
        if (!isValid) {
            if (stored.isNotEmpty()) {
                prefs.edit().putString(KEY_ASR_MODEL_ID, LocalModelCatalog.DEFAULT_ASR_ID).apply()
            }
            return LocalModelCatalog.DEFAULT_ASR_ID
        }
        return stored
    }

    fun setSelectedAsrModelId(modelId: String) {
        prefs.edit().putString(KEY_ASR_MODEL_ID, modelId.trim()).apply()
    }

    fun getSelectedAsrModel(): LocalModelSpec {
        return LocalModelCatalog.findAsrById(getSelectedAsrModelId())
    }

    fun getSelectedAsrLanguageCode(): String {
        val stored = prefs.getString(KEY_ASR_LANGUAGE_CODE, LocalModelCatalog.ASR_LANGUAGE_AUTO)
            ?.trim()
            .orEmpty()
        return stored.ifEmpty { LocalModelCatalog.ASR_LANGUAGE_AUTO }
    }

    fun setSelectedAsrLanguageCode(languageCode: String) {
        val clean = languageCode.trim().ifEmpty { LocalModelCatalog.ASR_LANGUAGE_AUTO }
        prefs.edit().putString(KEY_ASR_LANGUAGE_CODE, clean).apply()
    }

    fun getBackendPreference(): LocalBackendPreference {
        return LocalBackendPreference.fromStorage(prefs.getString(KEY_BACKEND_PREFERENCE, null))
    }

    fun setBackendPreference(preference: LocalBackendPreference) {
        prefs.edit().putString(KEY_BACKEND_PREFERENCE, preference.storageValue).apply()
    }

    fun getIdleUnloadMinutes(): Int {
        return prefs.getInt(KEY_IDLE_UNLOAD_MINUTES, DEFAULT_IDLE_UNLOAD_MINUTES)
            .coerceIn(1, 30)
    }

    fun setIdleUnloadMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_IDLE_UNLOAD_MINUTES, minutes.coerceIn(1, 30)).apply()
    }

    fun isCloudAiEnabled(): Boolean {
        return prefs.getBoolean(KEY_CLOUD_AI_ENABLED, true)
    }

    fun setCloudAiEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CLOUD_AI_ENABLED, enabled).apply()
    }

    fun isLocalAiEnabled(): Boolean {
        return prefs.getBoolean(KEY_LOCAL_AI_ENABLED, true)
    }

    fun setLocalAiEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCAL_AI_ENABLED, enabled).apply()
    }

    fun getCustomModelsDirPath(): String? {
        return prefs.getString(KEY_CUSTOM_MODELS_DIR, null)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    fun setCustomModelsDirPath(path: String?) {
        val clean = path?.trim()?.takeIf { it.isNotEmpty() }
        if (clean == null) {
            prefs.edit().remove(KEY_CUSTOM_MODELS_DIR).apply()
        } else {
            prefs.edit().putString(KEY_CUSTOM_MODELS_DIR, clean).apply()
        }
    }

    fun getHfToken(): String {
        return encryptedPrefs.getString(KEY_HF_TOKEN, "").orEmpty()
    }

    fun setHfToken(token: String) {
        val clean = token.trim()
        if (clean.isEmpty()) {
            clearHfToken()
        } else {
            encryptedPrefs.edit().putString(KEY_HF_TOKEN, clean).apply()
        }
    }

    fun clearHfToken() {
        encryptedPrefs.edit().remove(KEY_HF_TOKEN).apply()
    }

    fun hasHfToken(): Boolean = getHfToken().isNotBlank()

    companion object {
        private const val PREFS_NAME = "mindcore_local_models"
        private const val ENCRYPTED_PREFS_NAME = "mindcore_local_model_secrets"

        private const val KEY_OCR_MODEL_ID = "selected_ocr_model_id"
        private const val KEY_LLM_MODEL_ID = "selected_llm_model_id"
        private const val KEY_ASR_MODEL_ID = "selected_asr_model_id"
        private const val KEY_ASR_LANGUAGE_CODE = "selected_asr_language_code"
        private const val KEY_BACKEND_PREFERENCE = "backend_preference"
        private const val KEY_IDLE_UNLOAD_MINUTES = "idle_unload_minutes"
        private const val KEY_CLOUD_AI_ENABLED = "cloud_ai_enabled"
        private const val KEY_LOCAL_AI_ENABLED = "local_ai_enabled"
        private const val KEY_CUSTOM_MODELS_DIR = "custom_models_dir_path"
        private const val KEY_HF_TOKEN = "hf_token"

        const val DEFAULT_IDLE_UNLOAD_MINUTES = 2

        @Volatile
        private var instance: LocalModelPrefs? = null

        fun getInstance(context: Context): LocalModelPrefs {
            return instance ?: synchronized(this) {
                instance ?: LocalModelPrefs(context).also { instance = it }
            }
        }
    }
}
