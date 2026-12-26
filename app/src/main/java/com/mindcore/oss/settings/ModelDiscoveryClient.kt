package com.mindcore.oss.settings

import com.mindcore.oss.settings.AiSettingsStore.BillingTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

data class ModelOption(
    val id: String,
    val displayName: String,
    val pricingLabel: String,
    val isFree: Boolean,
    val supportsVision: Boolean
)

sealed class ModelFetchResult {
    data class Success(val models: List<ModelOption>) : ModelFetchResult()
    data class Error(val message: String, val httpCode: Int? = null) : ModelFetchResult()
}

/**
 * Dynamically discovers available models from an OpenAI-compatible `/models` endpoint
 * or a native Google Gemini `/v1beta/models?key=` endpoint.
 *
 * Contains zero hardcoded/static model lists.
 */
class ModelDiscoveryClient(
    private val httpClient: OkHttpClient = defaultClient()
) {

    suspend fun fetchModels(
        baseUrl: String,
        apiKey: String,
        billingTier: BillingTier
    ): ModelFetchResult = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val cleanKey = apiKey.trim()

        if (cleanBase.isEmpty()) {
            return@withContext ModelFetchResult.Error("Base URL is required.")
        }
        if (!cleanBase.startsWith("http://") && !cleanBase.startsWith("https://")) {
            return@withContext ModelFetchResult.Error("Base URL must start with http:// or https://.")
        }
        if (cleanKey.isEmpty()) {
            return@withContext ModelFetchResult.Error("API key is required to fetch models.")
        }

        val isNativeGemini = isNativeGeminiEndpoint(cleanBase)
        val request = if (isNativeGemini) {
            val encodedKey = URLEncoder.encode(cleanKey, StandardCharsets.UTF_8.name())
            Request.Builder()
                .url("$cleanBase/models?key=$encodedKey")
                .get()
                .build()
        } else {
            Request.Builder()
                .url("$cleanBase/models")
                .header("Authorization", "Bearer $cleanKey")
                .header("Accept", "application/json")
                .get()
                .build()
        }

        try {
            httpClient.newCall(request).execute().use { response ->
                val code = response.code
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext ModelFetchResult.Error(
                        message = formatHttpError(code, response.message, body),
                        httpCode = code
                    )
                }

                val parsed = parseModelsPayload(body, isNativeGemini, billingTier)
                if (parsed.isEmpty()) {
                    return@withContext ModelFetchResult.Error("Endpoint returned 0 models.")
                }

                // Prioritize vision-capable models while preserving relative order
                val sorted = parsed.sortedByDescending { it.supportsVision }
                ModelFetchResult.Success(sorted)
            }
        } catch (e: IOException) {
            ModelFetchResult.Error("Network error: ${e.message ?: "Unable to reach endpoint"}")
        } catch (e: Exception) {
            ModelFetchResult.Error("Failed to parse models response: ${e.message ?: "Invalid JSON"}")
        }
    }

    internal fun parseModelsPayload(
        jsonBody: String,
        isNativeGemini: Boolean,
        billingTier: BillingTier
    ): List<ModelOption> {
        val root = JSONObject(jsonBody)
        val array = when {
            isNativeGemini -> root.optJSONArray("models")
            root.has("data") -> root.optJSONArray("data")
            root.has("models") -> root.optJSONArray("models")
            else -> null
        } ?: return emptyList()

        val result = mutableListOf<ModelOption>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val option = if (isNativeGemini) {
                parseGeminiModel(obj, billingTier)
            } else {
                parseOpenAiModel(obj, billingTier)
            }
            if (option != null) {
                result.add(option)
            }
        }
        return result
    }

    private fun parseOpenAiModel(obj: JSONObject, billingTier: BillingTier): ModelOption? {
        val id = obj.optString("id").trim()
        if (id.isEmpty()) return null
        val name = obj.optString("name").trim().ifEmpty { id }
        val (pricingLabel, isFree) = resolvePricingLabel(id, obj, billingTier)
        val supportsVision = detectVisionSupport(obj)
        return ModelOption(
            id = id,
            displayName = name,
            pricingLabel = pricingLabel,
            isFree = isFree,
            supportsVision = supportsVision
        )
    }

    private fun parseGeminiModel(obj: JSONObject, billingTier: BillingTier): ModelOption? {
        val rawName = obj.optString("name").trim()
        if (rawName.isEmpty()) return null

        val methods = obj.optJSONArray("supportedGenerationMethods")
        if (methods != null && !jsonArrayContainsIgnoreCase(methods, "generateContent")) {
            return null
        }

        val id = rawName.removePrefix("models/")
        val displayName = obj.optString("displayName").trim().ifEmpty { id }
        val (pricingLabel, isFree) = resolvePricingLabel(id, obj, billingTier)
        val supportsVision = detectVisionSupport(obj)
        return ModelOption(
            id = id,
            displayName = displayName,
            pricingLabel = pricingLabel,
            isFree = isFree,
            supportsVision = supportsVision
        )
    }

    /**
     * Deterministic Free vs. Paid resolution in priority order:
     * Rule A: Explicit pricing.prompt & pricing.completion fields.
     * Rule B: Explicit `:free` ID suffix or free metadata flags.
     * Rule C: Fallback to user's Account Billing Tier toggle.
     */
    internal fun resolvePricingLabel(
        id: String,
        obj: JSONObject,
        billingTier: BillingTier
    ): Pair<String, Boolean> {
        // Rule A: Explicit pricing object
        val pricing = obj.optJSONObject("pricing")
        if (pricing != null) {
            val promptPrice = parsePrice(pricing, "prompt")
            val completionPrice = parsePrice(pricing, "completion")
            if (promptPrice != null && completionPrice != null) {
                return if (promptPrice == 0.0 && completionPrice == 0.0) {
                    "Free" to true
                } else {
                    "Paid" to false
                }
            }
        }

        // Rule B: Explicit ID or metadata free markers
        val tierMeta = obj.optString("tier").trim()
        if (id.endsWith(":free", ignoreCase = true) ||
            obj.optBoolean("is_free", false) ||
            obj.optBoolean("free", false) ||
            tierMeta.equals("free", ignoreCase = true)
        ) {
            return "Free" to true
        }
        if (tierMeta.equals("paid", ignoreCase = true)) {
            return "Paid" to false
        }

        // Rule C: Endpoint without pricing metadata -> inspect Account Billing Tier toggle
        return when (billingTier) {
            BillingTier.FREE_TIER_KEY -> "Free (Tier)" to true
            BillingTier.PAID_BILLING_KEY -> "Paid" to false
        }
    }

    private fun parsePrice(pricing: JSONObject, key: String): Double? {
        if (!pricing.has(key) || pricing.isNull(key)) return null
        val raw = pricing.opt(key) ?: return null
        return when (raw) {
            is Number -> raw.toDouble()
            is String -> raw.trim().toDoubleOrNull()
            else -> null
        }
    }

    private fun detectVisionSupport(obj: JSONObject): Boolean {
        val arch = obj.optJSONObject("architecture")
        if (arch != null) {
            val archModalities = arch.optJSONArray("input_modalities")
            if (archModalities != null && jsonArrayContainsIgnoreCase(archModalities, "image")) {
                return true
            }
            val modality = arch.optString("modality")
            if (modality.contains("image", ignoreCase = true)) {
                return true
            }
        }
        val topModalities = obj.optJSONArray("input_modalities")
        if (topModalities != null && jsonArrayContainsIgnoreCase(topModalities, "image")) {
            return true
        }
        val capabilities = obj.optJSONObject("capabilities")
        if (capabilities != null && capabilities.optBoolean("vision", false)) {
            return true
        }
        return false
    }

    private fun jsonArrayContainsIgnoreCase(array: JSONArray, target: String): Boolean {
        for (i in 0 until array.length()) {
            if (array.optString(i).equals(target, ignoreCase = true)) {
                return true
            }
        }
        return false
    }

    private fun isNativeGeminiEndpoint(cleanBase: String): Boolean {
        return cleanBase.contains("generativelanguage.googleapis.com", ignoreCase = true) &&
            !cleanBase.contains("/openai", ignoreCase = true)
    }

    private fun formatHttpError(code: Int, statusMessage: String, body: String): String {
        val apiError = try {
            JSONObject(body).optJSONObject("error")?.optString("message")?.trim().orEmpty()
        } catch (_: Exception) {
            ""
        }
        val detail = apiError.ifEmpty { statusMessage }
        return when (code) {
            401 -> "401 Unauthorized: Check your API key."
            403 -> "403 Forbidden: Access denied for this API key."
            404 -> "404 Not Found: Verify the Base URL."
            429 -> "429 Rate Limited: Too many requests, try again."
            else -> if (detail.isNotEmpty()) "HTTP $code: $detail" else "HTTP $code Error"
        }
    }

    companion object {
        private fun defaultClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .build()
        }
    }
}
