package com.mindcore.oss.ui.compose.screens.settings

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mindcore.oss.alarm.AlarmPreferences
import com.mindcore.oss.ai.local.LocalBackendPreference
import com.mindcore.oss.ai.local.LocalModelCatalog
import com.mindcore.oss.ai.local.LocalModelDownloadState
import com.mindcore.oss.ai.local.LocalModelDownloader
import com.mindcore.oss.ai.local.LocalModelPrefs
import com.mindcore.oss.ai.local.LocalModelSpec
import com.mindcore.oss.ai.local.LocalModelSupport
import com.mindcore.oss.ai.local.LocalModelTier
import com.mindcore.oss.ai.local.OptimizedLiteRtEngine
import com.mindcore.oss.ai.local.RamCompatibility
import com.mindcore.oss.ai.local.TierCompatibility
import com.mindcore.oss.ai.local.TinyAsrEngine
import com.mindcore.oss.settings.AiSettingsStore
import com.mindcore.oss.settings.AiSettingsStore.BillingTier
import com.mindcore.oss.settings.CustomCategoryPrefs
import com.mindcore.oss.settings.GreetingPreferences
import com.mindcore.oss.settings.ModelDiscoveryClient
import com.mindcore.oss.settings.ModelFetchResult
import com.mindcore.oss.settings.ThemePreferences
import com.mindcore.oss.ui.compose.navigation.ModelOption
import com.mindcore.oss.ui.compose.navigation.UiThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Represents the status of discovering cloud models from the configured endpoint.
 */
@Immutable
sealed class CloudModelFetchStatus {
    data object Idle : CloudModelFetchStatus()
    data object Loading : CloudModelFetchStatus()
    data class Success(val count: Int) : CloudModelFetchStatus()
    data class Error(val message: String) : CloudModelFetchStatus()
}

@Immutable
data class SettingsUiState(
    val themeMode: UiThemeMode = UiThemeMode.SYSTEM,
    val dynamicThemeAvailable: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    val dynamicThemeEnabled: Boolean = false,
    val oledBlackEnabled: Boolean = false,
    val reduceMotionEnabled: Boolean = false,
    val use24HourFormat: Boolean = false,
    val autoGroupCollections: Boolean = true,
    val cloudAiEnabled: Boolean = false,
    val endpointName: String = "",
    val apiKey: String = "",
    val baseUrl: String = "",
    val chatCompletionsUrl: String = "",
    val selectedCloudModelId: String = "",
    val cloudModels: List<ModelOption> = emptyList(),
    val cloudFetchStatus: CloudModelFetchStatus = CloudModelFetchStatus.Idle,
    val billingTier: BillingTier = BillingTier.FREE_TIER_KEY,
    // LiteRT-LM Local AI state
    val localAiEnabled: Boolean = true,
    val backendPreference: LocalBackendPreference = LocalBackendPreference.AUTO,
    val localTierFilter: LocalModelTier? = null,
    val ocrModels: List<LocalModelSpec> = LocalModelCatalog.ocrModels,
    val selectedOcrModelId: String = LocalModelCatalog.DEFAULT_OCR_ID,
    val llmModels: List<LocalModelSpec> = LocalModelCatalog.llmModels,
    val selectedLlmModelId: String = LocalModelCatalog.DEFAULT_LLM_ID,
    val asrModels: List<LocalModelSpec> = LocalModelCatalog.asrModels,
    val selectedAsrModelId: String = LocalModelCatalog.DEFAULT_ASR_ID,
    val selectedAsrLanguageCode: String = LocalModelCatalog.ASR_LANGUAGE_AUTO,
    val downloadedModelIds: Set<String> = emptySet(),
    val ramBadges: Map<String, RamCompatibility> = emptyMap(),
    val tierCompatibility: Map<LocalModelTier, TierCompatibility> = emptyMap(),
    val availableStorageBytes: Long = 0L,
    val usedModelsBytes: Long = 0L,
    val deviceRamGb: Double = 0.0,
    val hfToken: String = "",
    val modelsStoragePath: String = "",
    val hasStoragePermission: Boolean = false,
    val localStatusNotice: String? = null,
    val holdSensitiveScreenshots: Boolean = true,
    // Alarms & Reminders settings
    val alarmToneUri: String? = null,
    val alarmToneTitle: String = "System default",
    val snoozeMinutes: Int = AlarmPreferences.DEFAULT_SNOOZE_MINUTES,
    val alarmVibrationEnabled: Boolean = true,
    // Greeting settings
    val greetingEnabled: Boolean = true,
    val greetingUserName: String = "",
    // Custom categories summary
    val customCategoryCount: Int = 0,
    // Launcher app icon variant
    val selectedAppIcon: AppIconVariant = AppIconVariant.OLIVE
) {
    val selectedCloudModelLabel: String
        get() {
            val matched = cloudModels.firstOrNull { it.id == selectedCloudModelId }
            return matched?.displayName ?: selectedCloudModelId
        }

    val selectedOcrModel: LocalModelSpec
        get() = ocrModels.firstOrNull { it.id == selectedOcrModelId } ?: ocrModels.first()

    val selectedLlmModel: LocalModelSpec
        get() = llmModels.firstOrNull { it.id == selectedLlmModelId } ?: llmModels.first()

    val selectedAsrModel: LocalModelSpec
        get() = asrModels.firstOrNull { it.id == selectedAsrModelId } ?: asrModels.first()

    val isSelectedOcrDownloaded: Boolean
        get() = selectedOcrModel.isBuiltIn || selectedOcrModel.id in downloadedModelIds

    val isSelectedLlmDownloaded: Boolean
        get() = selectedLlmModel.id in downloadedModelIds

    val isSelectedAsrDownloaded: Boolean
        get() = selectedAsrModel.id in downloadedModelIds

    val selectedAsrLanguageLabel: String
        get() {
            val spec = selectedAsrModel
            if (spec.supportedLanguageCodes.size == 1) {
                return spec.supportedLanguages.firstOrNull() ?: spec.supportedLanguageCodes.first()
            }
            if (selectedAsrLanguageCode.equals(LocalModelCatalog.ASR_LANGUAGE_AUTO, ignoreCase = true)) {
                return "Auto-LID"
            }
            val idx = spec.supportedLanguageCodes.indexOfFirst {
                it.equals(selectedAsrLanguageCode, ignoreCase = true)
            }
            return if (idx >= 0) spec.supportedLanguages.getOrElse(idx) { selectedAsrLanguageCode } else "Auto-LID"
        }

    companion object {
        const val PREFS_CONFIG_NAME = "mindcore_ai_settings"
        const val KEY_AUTO_GROUP_COLLECTIONS = "auto_group_collections"
        const val KEY_HOLD_SENSITIVE_MIRROR = "hold_sensitive_screenshots_mirror"
    }
}

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val aiSettingsStore by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        AiSettingsStore(appContext)
    }
    private val modelDiscoveryClient = ModelDiscoveryClient()
    private val localPrefs by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        LocalModelPrefs.getInstance(appContext)
    }
    private val downloader by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        LocalModelDownloader.getInstance(appContext)
    }
    private val liteRtEngine by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        OptimizedLiteRtEngine.getInstance(appContext)
    }
    private val configPrefs by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        appContext.getSharedPreferences(
            SettingsUiState.PREFS_CONFIG_NAME,
            Context.MODE_PRIVATE
        )
    }

    /**
     * Dedicated scope for durable settings writes so exiting Settings / swiping the app away
     * never cancels an in-flight SharedPreferences / Keystore commit.
     */
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var isChatUrlManuallyOverridden = false
    @Volatile
    private var hasUserEditedEndpoint = false
    @Volatile
    private var hasUserEditedBaseUrl = false
    @Volatile
    private var hasUserEditedApiKey = false
    @Volatile
    private var hasUserEditedHfToken = false
    @Volatile
    private var hasUserEditedGreetingName = false

    private var fetchJob: Job? = null
    private var apiKeySaveJob: Job? = null
    private var hfTokenSaveJob: Job? = null

    /**
     * Main settings state. Initialized from memory-cached plain SharedPreferences ONLY
     * (zero Keystore/EncryptedSharedPreferences/disk-scan I/O) so toggles and non-secret
     * Cloud AI fields match persisted state on frame 1 with zero flip or collapse animation.
     */
    private val _uiState = MutableStateFlow(loadFastInitialState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    /**
     * High-frequency download progress stream observed only by the Local AI progress leaf.
     */
    private val _downloadState = MutableStateFlow<LocalModelDownloadState>(LocalModelDownloadState.Idle)
    val downloadState: StateFlow<LocalModelDownloadState> = _downloadState.asStateFlow()

    val loadedModelId: StateFlow<String?>
        get() = liteRtEngine.loadedModelId

    val activeBackendLabel: StateFlow<String?>
        get() = liteRtEngine.activeBackendLabel

    private val _isModelLoading = MutableStateFlow(false)
    val isModelLoading: StateFlow<Boolean> = _isModelLoading.asStateFlow()

    init {
        // Load Keystore-encrypted secrets & local inventory off the main thread.
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = loadSecretsAndInventory()
            if (loaded.cloudAiEnabled && loaded.apiKey.isNotBlank() && loaded.baseUrl.isNotBlank()) {
                refreshCloudModels()
            }
        }
        observeLocalDownloader()
    }

    private fun observeLocalDownloader() {
        viewModelScope.launch(Dispatchers.IO) {
            downloader.state.collect { dlState ->
                _downloadState.value = dlState
                if (dlState is LocalModelDownloadState.Completed ||
                    dlState is LocalModelDownloadState.Cancelled ||
                    dlState is LocalModelDownloadState.Error
                ) {
                    refreshLocalInventoryInternal()
                }
            }
        }
    }

    /**
     * Reads ONLY lightweight plain SharedPreferences so every switch, dropdown, and non-secret
     * Cloud AI field matches persisted state on frame 1 (no toggle-off/collapse animation when
     * opening Settings).
     */
    private fun loadFastInitialState(): SettingsUiState {
        val dynamicAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val savedTheme = UiThemeMode.fromThemeMode(ThemePreferences.getThemeMode(appContext))
        val dynamicEnabled = dynamicAvailable && ThemePreferences.isMaterialYouEnabled(appContext)
        val oledBlackEnabled = ThemePreferences.isOledBlackEnabled(appContext)
        val reduceMotionEnabled = ThemePreferences.isReduceMotionEnabled(appContext)
        val use24HourFormat = ThemePreferences.isUse24HourFormat(appContext)
        val autoGroup = configPrefs.getBoolean(SettingsUiState.KEY_AUTO_GROUP_COLLECTIONS, true)
        val holdSensitive = configPrefs.getBoolean(SettingsUiState.KEY_HOLD_SENSITIVE_MIRROR, true)
        val endpointName = aiSettingsStore.getEndpointName()
        val baseUrl = aiSettingsStore.getBaseUrl()
        val chatUrl = aiSettingsStore.getChatCompletionsUrl()
        val selectedModelId = aiSettingsStore.getSelectedModelId()
        val billingTier = aiSettingsStore.getBillingTier()

        isChatUrlManuallyOverridden = chatUrl.isNotBlank() &&
            chatUrl != AiSettingsStore.deriveChatCompletionsUrl(baseUrl)

        val alarmToneUri = AlarmPreferences.getAlarmToneUri(appContext)?.toString()
        val snoozeMinutes = AlarmPreferences.getSnoozeMinutes(appContext)
        val alarmVibration = AlarmPreferences.isVibrationEnabled(appContext)
        val greetingEnabled = GreetingPreferences.isGreetingEnabled(appContext)
        val greetingName = GreetingPreferences.getUserName(appContext)
        val customCategoryCount = CustomCategoryPrefs.getCustomCategoryItems(appContext).size
        val selectedAppIcon = AppIconManager.getSelectedIcon(appContext)

        return SettingsUiState(
            themeMode = savedTheme,
            dynamicThemeAvailable = dynamicAvailable,
            dynamicThemeEnabled = dynamicEnabled,
            oledBlackEnabled = oledBlackEnabled,
            reduceMotionEnabled = reduceMotionEnabled,
            use24HourFormat = use24HourFormat,
            autoGroupCollections = autoGroup,
            cloudAiEnabled = localPrefs.isCloudAiEnabled(),
            endpointName = endpointName,
            baseUrl = baseUrl,
            chatCompletionsUrl = chatUrl,
            selectedCloudModelId = selectedModelId,
            billingTier = billingTier,
            localAiEnabled = localPrefs.isLocalAiEnabled(),
            backendPreference = localPrefs.getBackendPreference(),
            selectedOcrModelId = localPrefs.getSelectedOcrModelId(),
            selectedLlmModelId = localPrefs.getSelectedLlmModelId(),
            selectedAsrModelId = localPrefs.getSelectedAsrModelId(),
            selectedAsrLanguageCode = localPrefs.getSelectedAsrLanguageCode(),
            holdSensitiveScreenshots = holdSensitive,
            alarmToneUri = alarmToneUri,
            alarmToneTitle = if (alarmToneUri.isNullOrBlank()) "System default" else "Custom tone",
            snoozeMinutes = snoozeMinutes,
            alarmVibrationEnabled = alarmVibration,
            greetingEnabled = greetingEnabled,
            greetingUserName = greetingName,
            customCategoryCount = customCategoryCount,
            selectedAppIcon = selectedAppIcon
        )
    }

    private fun loadSecretsAndInventory(): SettingsUiState {
        val config = aiSettingsStore.getConfig()
        val hfToken = localPrefs.getHfToken()
        configPrefs.edit()
            .putBoolean(SettingsUiState.KEY_HOLD_SENSITIVE_MIRROR, config.holdSensitiveScreenshots)
            .apply()

        val downloaded = LocalModelCatalog.allModels
            .filter { LocalModelSupport.isModelDownloaded(appContext, it) }
            .mapTo(HashSet()) { it.id }
        val ramMap = LocalModelCatalog.allModels.associate { spec ->
            spec.id to LocalModelSupport.ramCompatibilityFor(appContext, spec)
        }
        val freeBytes = LocalModelSupport.availableStorageBytes(appContext)
        val usedBytes = LocalModelSupport.usedModelsBytes(appContext)
        val ramGb = LocalModelSupport.totalDeviceRamGb(appContext)
        val storagePerm = LocalModelSupport.hasPublicStoragePermission(appContext)
        val storagePath = LocalModelSupport.effectiveModelsDisplayPath(appContext)
        val tierMap = LocalModelTier.entries.associateWith { tier ->
            LocalModelSupport.tierCompatibility(tier, ramGb)
        }
        val alarmToneTitle = AlarmPreferences.getAlarmToneTitle(appContext)

        // Never overwrite fields the user has already started typing into!
        _uiState.update { current ->
            val mergedEndpoint = if (hasUserEditedEndpoint) current.endpointName else config.endpointName
            val mergedBaseUrl = if (hasUserEditedBaseUrl) current.baseUrl else config.baseUrl
            val mergedChatUrl = if (hasUserEditedBaseUrl) current.chatCompletionsUrl else config.chatCompletionsUrl
            val mergedApiKey = if (hasUserEditedApiKey) {
                current.apiKey
            } else {
                config.apiKey.ifBlank { current.apiKey }
            }
            val mergedHfToken = if (hasUserEditedHfToken) {
                current.hfToken
            } else {
                hfToken.ifBlank { current.hfToken }
            }
            current.copy(
                endpointName = mergedEndpoint,
                apiKey = mergedApiKey,
                baseUrl = mergedBaseUrl,
                chatCompletionsUrl = mergedChatUrl,
                selectedCloudModelId = current.selectedCloudModelId.ifBlank { config.selectedModelId },
                billingTier = config.billingTier,
                downloadedModelIds = downloaded,
                ramBadges = ramMap,
                tierCompatibility = tierMap,
                availableStorageBytes = freeBytes,
                usedModelsBytes = usedBytes,
                deviceRamGb = ramGb,
                hfToken = mergedHfToken,
                modelsStoragePath = storagePath,
                hasStoragePermission = storagePerm,
                holdSensitiveScreenshots = config.holdSensitiveScreenshots,
                alarmToneTitle = alarmToneTitle
            )
        }
        return _uiState.value
    }

    fun setCloudAiEnabled(enabled: Boolean) {
        _uiState.update { it.copy(cloudAiEnabled = enabled) }
        persistScope.launch(NonCancellable) {
            localPrefs.setCloudAiEnabled(enabled)
        }
    }

    fun setLocalAiEnabled(enabled: Boolean) {
        _uiState.update { it.copy(localAiEnabled = enabled) }
        persistScope.launch(NonCancellable) {
            localPrefs.setLocalAiEnabled(enabled)
        }
    }

    fun refreshLocalInventory() {
        viewModelScope.launch(Dispatchers.IO) {
            refreshLocalInventoryInternal()
        }
    }

    private fun refreshLocalInventoryInternal() {
        val storagePerm = LocalModelSupport.hasPublicStoragePermission(appContext)
        if (storagePerm) {
            LocalModelSupport.migrateInternalModelsToPublic(appContext)
        }
        val storagePath = LocalModelSupport.effectiveModelsDisplayPath(appContext)
        val downloaded = LocalModelCatalog.allModels
            .filter { LocalModelSupport.isModelDownloaded(appContext, it) }
            .mapTo(HashSet()) { it.id }
        val ramMap = LocalModelCatalog.allModels.associate { spec ->
            spec.id to LocalModelSupport.ramCompatibilityFor(appContext, spec)
        }
        val freeBytes = LocalModelSupport.availableStorageBytes(appContext)
        val usedBytes = LocalModelSupport.usedModelsBytes(appContext)
        val ramGb = LocalModelSupport.totalDeviceRamGb(appContext)
        val tierMap = LocalModelTier.entries.associateWith { tier ->
            LocalModelSupport.tierCompatibility(tier, ramGb)
        }
        _uiState.update { current ->
            if (current.downloadedModelIds == downloaded &&
                current.ramBadges == ramMap &&
                current.tierCompatibility == tierMap &&
                current.availableStorageBytes == freeBytes &&
                current.usedModelsBytes == usedBytes &&
                current.deviceRamGb == ramGb &&
                current.modelsStoragePath == storagePath &&
                current.hasStoragePermission == storagePerm
            ) {
                current
            } else {
                current.copy(
                    downloadedModelIds = downloaded,
                    ramBadges = ramMap,
                    tierCompatibility = tierMap,
                    availableStorageBytes = freeBytes,
                    usedModelsBytes = usedBytes,
                    deviceRamGb = ramGb,
                    modelsStoragePath = storagePath,
                    hasStoragePermission = storagePerm
                )
            }
        }
    }

    fun unloadLocalModel() {
        val loadedId = liteRtEngine.loadedModelId.value
        liteRtEngine.unload("manual_user_button")
        val label = loadedId?.let { id ->
            LocalModelCatalog.allModels.firstOrNull { it.id == id }?.displayName ?: id
        }
        _uiState.update {
            it.copy(
                localStatusNotice = if (label != null) {
                    "Unloaded $label from RAM."
                } else {
                    "Model unloaded from RAM."
                }
            )
        }
    }

    fun loadLocalModel() {
        if (_isModelLoading.value) return
        val spec = _uiState.value.selectedLlmModel
        if (!LocalModelSupport.isModelDownloaded(appContext, spec)) {
            _uiState.update {
                it.copy(localStatusNotice = "Download ${spec.displayName} first.")
            }
            return
        }
        _isModelLoading.value = true
        _uiState.update {
            it.copy(localStatusNotice = "Loading ${spec.displayName} into RAM…")
        }
        viewModelScope.launch(Dispatchers.IO) {
            val result = liteRtEngine.ensureLoaded(
                spec = spec,
                backendPreference = _uiState.value.backendPreference,
                enableVision = false
            )
            _isModelLoading.value = false
            result.fold(
                onSuccess = {
                    val backend = liteRtEngine.activeBackendLabel.value
                    _uiState.update {
                        it.copy(
                            localStatusNotice = buildString {
                                append("Loaded ${spec.displayName} into RAM")
                                if (!backend.isNullOrBlank()) append(" ($backend)")
                                append(".")
                            }
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            localStatusNotice = "Failed to load ${spec.displayName}: ${err.message ?: "unknown error"}"
                        )
                    }
                }
            )
        }
    }

    fun setCustomModelsFolderUri(treeUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val resolved = LocalModelSupport.resolveTreeUriToPath(treeUri)
            if (resolved.isNullOrBlank()) {
                _uiState.update {
                    it.copy(localStatusNotice = "Could not resolve folder path on internal storage.")
                }
                return@launch
            }
            localPrefs.setCustomModelsDirPath(resolved)
            val moved = if (LocalModelSupport.hasPublicStoragePermission(appContext)) {
                LocalModelSupport.migrateInternalModelsToPublic(appContext)
            } else {
                0
            }
            refreshLocalInventoryInternal()
            _uiState.update {
                it.copy(
                    localStatusNotice = buildString {
                        append("Models folder set to $resolved")
                        if (moved > 0) append(" (moved $moved file(s))")
                    }
                )
            }
        }
    }

    fun resetModelsFolderToDefault() {
        viewModelScope.launch(Dispatchers.IO) {
            localPrefs.setCustomModelsDirPath(null)
            if (LocalModelSupport.hasPublicStoragePermission(appContext)) {
                LocalModelSupport.migrateInternalModelsToPublic(appContext)
            }
            refreshLocalInventoryInternal()
            _uiState.update {
                it.copy(localStatusNotice = "Models folder reset to MindCore/models")
            }
        }
    }

    fun onStoragePermissionResult() {
        viewModelScope.launch(Dispatchers.IO) {
            val moved = LocalModelSupport.migrateInternalModelsToPublic(appContext)
            refreshLocalInventoryInternal()
            if (moved > 0) {
                _uiState.update {
                    it.copy(localStatusNotice = "Moved $moved model file(s) to MindCore/models")
                }
            }
        }
    }

    fun setThemeMode(mode: UiThemeMode) {
        // Must run on Main thread: ThemePreferences.setThemeMode calls
        // AppCompatDelegate.setDefaultNightMode -> Activity.recreate().
        ThemePreferences.setThemeMode(appContext, mode.toThemeMode())
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setDynamicThemeEnabled(enabled: Boolean) {
        if (!_uiState.value.dynamicThemeAvailable) return
        ThemePreferences.setMaterialYouEnabled(appContext, enabled)
        _uiState.update { it.copy(dynamicThemeEnabled = enabled) }
    }

    fun setOledBlackEnabled(enabled: Boolean) {
        ThemePreferences.setOledBlackEnabled(appContext, enabled)
        _uiState.update { it.copy(oledBlackEnabled = enabled) }
    }

    fun setReduceMotionEnabled(enabled: Boolean) {
        ThemePreferences.setReduceMotionEnabled(appContext, enabled)
        _uiState.update { it.copy(reduceMotionEnabled = enabled) }
    }

    fun setUse24HourFormat(enabled: Boolean) {
        ThemePreferences.setUse24HourFormat(appContext, enabled)
        _uiState.update { it.copy(use24HourFormat = enabled) }
    }

    fun setAutoGroupCollections(enabled: Boolean) {
        _uiState.update { it.copy(autoGroupCollections = enabled) }
        persistScope.launch(NonCancellable) {
            configPrefs.edit()
                .putBoolean(SettingsUiState.KEY_AUTO_GROUP_COLLECTIONS, enabled)
                .apply()
        }
    }

    fun updateEndpointName(name: String) {
        hasUserEditedEndpoint = true
        _uiState.update { it.copy(endpointName = name) }
        // Non-secret plain SharedPreferences: commit immediately off Main thread so exit never drops it.
        persistScope.launch(NonCancellable) {
            aiSettingsStore.setEndpointName(name, commit = true)
        }
    }

    fun updateApiKey(apiKey: String) {
        hasUserEditedApiKey = true
        val changed = apiKey != _uiState.value.apiKey
        _uiState.update {
            if (changed) {
                it.copy(
                    apiKey = apiKey,
                    cloudModels = emptyList(),
                    cloudFetchStatus = CloudModelFetchStatus.Idle
                )
            } else {
                it.copy(apiKey = apiKey)
            }
        }
        apiKeySaveJob?.cancel()
        apiKeySaveJob = persistScope.launch(NonCancellable) {
            delay(SECRET_SAVE_DEBOUNCE_MS)
            aiSettingsStore.setApiKey(apiKey, commit = true)
        }
    }

    fun updateBaseUrl(baseUrl: String) {
        hasUserEditedBaseUrl = true
        val current = _uiState.value
        val changed = baseUrl != current.baseUrl
        val derivedChatUrl = if (!isChatUrlManuallyOverridden) {
            AiSettingsStore.deriveChatCompletionsUrl(baseUrl)
        } else {
            current.chatCompletionsUrl
        }

        _uiState.update {
            it.copy(
                baseUrl = baseUrl,
                chatCompletionsUrl = derivedChatUrl,
                cloudModels = if (changed) emptyList() else it.cloudModels,
                cloudFetchStatus = if (changed) CloudModelFetchStatus.Idle else it.cloudFetchStatus
            )
        }
        // Non-secret plain SharedPreferences: commit immediately off Main thread so exit never drops it.
        persistScope.launch(NonCancellable) {
            aiSettingsStore.setBaseUrl(baseUrl, commit = true)
            if (!isChatUrlManuallyOverridden) {
                aiSettingsStore.setChatCompletionsUrl(derivedChatUrl, commit = true)
            }
        }
    }

    fun selectCloudModel(option: ModelOption) {
        _uiState.update { it.copy(selectedCloudModelId = option.id) }
        persistScope.launch(NonCancellable) {
            aiSettingsStore.setSelectedModelId(option.id, commit = true)
        }
    }

    fun refreshCloudModels() {
        val state = _uiState.value
        val baseUrl = state.baseUrl
        val apiKey = state.apiKey
        val billingTier = state.billingTier

        fetchJob?.cancel()
        _uiState.update { it.copy(cloudFetchStatus = CloudModelFetchStatus.Loading) }

        fetchJob = viewModelScope.launch(Dispatchers.IO) {
            val result = modelDiscoveryClient.fetchModels(baseUrl, apiKey, billingTier)
            when (result) {
                is ModelFetchResult.Success -> {
                    val mapped = withContext(Dispatchers.Default) {
                        result.models.map { option ->
                            val visionTag = if (option.supportsVision) "Vision · " else ""
                            val subtitle = buildString {
                                append(visionTag)
                                append(option.pricingLabel)
                                if (option.displayName != option.id) {
                                    append(" · ")
                                    append(option.id)
                                }
                            }
                            ModelOption(
                                id = option.id,
                                displayName = option.displayName,
                                subtitle = subtitle,
                                sizeLabel = option.pricingLabel
                            )
                        }
                    }
                    _uiState.update { current ->
                        current.copy(
                            cloudModels = mapped,
                            cloudFetchStatus = CloudModelFetchStatus.Success(mapped.size)
                        )
                    }
                }

                is ModelFetchResult.Error -> {
                    _uiState.update {
                        it.copy(
                            cloudModels = emptyList(),
                            cloudFetchStatus = CloudModelFetchStatus.Error(result.message)
                        )
                    }
                }
            }
        }
    }

    // ── Local LiteRT-LM Actions ──────────────────────────────────────────────

    fun setBackendPreference(preference: LocalBackendPreference) {
        _uiState.update { it.copy(backendPreference = preference) }
        persistScope.launch(NonCancellable) {
            localPrefs.setBackendPreference(preference)
        }
    }

    fun setLocalTierFilter(tier: LocalModelTier?) {
        _uiState.update { it.copy(localTierFilter = tier) }
    }

    fun selectOcrModel(spec: LocalModelSpec) {
        _uiState.update { it.copy(selectedOcrModelId = spec.id, localStatusNotice = null) }
        persistScope.launch(NonCancellable) {
            localPrefs.setSelectedOcrModelId(spec.id)
        }
    }

    fun selectLlmModel(spec: LocalModelSpec) {
        _uiState.update { it.copy(selectedLlmModelId = spec.id, localStatusNotice = null) }
        persistScope.launch(NonCancellable) {
            localPrefs.setSelectedLlmModelId(spec.id)
        }
    }

    fun selectAsrModelAndLanguage(spec: LocalModelSpec, languageCode: String) {
        val cleanLang = languageCode.trim().ifEmpty {
            if (spec.supportedLanguageCodes.size == 1) spec.supportedLanguageCodes.first()
            else LocalModelCatalog.ASR_LANGUAGE_AUTO
        }
        _uiState.update {
            it.copy(
                selectedAsrModelId = spec.id,
                selectedAsrLanguageCode = cleanLang,
                localStatusNotice = null
            )
        }
        persistScope.launch(NonCancellable) {
            localPrefs.setSelectedAsrModelId(spec.id)
            localPrefs.setSelectedAsrLanguageCode(cleanLang)
        }
    }

    fun updateHfToken(token: String) {
        hasUserEditedHfToken = true
        _uiState.update { it.copy(hfToken = token) }
        hfTokenSaveJob?.cancel()
        hfTokenSaveJob = persistScope.launch(NonCancellable) {
            delay(SECRET_SAVE_DEBOUNCE_MS)
            localPrefs.setHfToken(token)
        }
    }

    /**
     * Immediately flushes any pending debounced secret/config writes synchronously on a
     * non-cancellable IO scope. Called on ON_PAUSE, ON_STOP, and onCleared() so exiting the
     * app right after typing never loses Cloud AI credentials or HF token.
     */
    fun flushPendingSaves() {
        apiKeySaveJob?.cancel()
        hfTokenSaveJob?.cancel()
        val snapshot = _uiState.value
        val flushEndpoint = hasUserEditedEndpoint
        val flushBaseUrl = hasUserEditedBaseUrl
        val flushApiKey = hasUserEditedApiKey
        val flushHfToken = hasUserEditedHfToken
        val flushGreeting = hasUserEditedGreetingName
        val overrideChatUrl = isChatUrlManuallyOverridden
        if (!flushEndpoint && !flushBaseUrl && !flushApiKey && !flushHfToken && !flushGreeting) return

        persistScope.launch(NonCancellable) {
            if (flushEndpoint) {
                aiSettingsStore.setEndpointName(snapshot.endpointName, commit = true)
            }
            if (flushBaseUrl) {
                aiSettingsStore.setBaseUrl(snapshot.baseUrl, commit = true)
                if (!overrideChatUrl) {
                    aiSettingsStore.setChatCompletionsUrl(snapshot.chatCompletionsUrl, commit = true)
                }
            }
            if (flushApiKey) {
                aiSettingsStore.setApiKey(snapshot.apiKey, commit = true)
            }
            if (flushHfToken) {
                localPrefs.setHfToken(snapshot.hfToken)
            }
            if (flushGreeting) {
                GreetingPreferences.setUserName(appContext, snapshot.greetingUserName)
            }
        }
    }

    // ── Alarms & Reminders Actions ───────────────────────────────────────────

    fun setAlarmToneUri(uri: Uri?) {
        val uriString = uri?.toString()
        _uiState.update { it.copy(alarmToneUri = uriString) }
        persistScope.launch(NonCancellable) {
            AlarmPreferences.setAlarmToneUri(appContext, uri)
            val resolvedTitle = AlarmPreferences.resolveRingtoneTitle(appContext, uri)
            _uiState.update { it.copy(alarmToneTitle = resolvedTitle) }
        }
    }

    fun setSnoozeMinutes(minutes: Int) {
        _uiState.update { it.copy(snoozeMinutes = minutes) }
        persistScope.launch(NonCancellable) {
            AlarmPreferences.setSnoozeMinutes(appContext, minutes)
        }
    }

    fun setAlarmVibrationEnabled(enabled: Boolean) {
        _uiState.update { it.copy(alarmVibrationEnabled = enabled) }
        persistScope.launch(NonCancellable) {
            AlarmPreferences.setVibrationEnabled(appContext, enabled)
        }
    }

    // ── Greeting Actions ─────────────────────────────────────────────────────

    fun setGreetingEnabled(enabled: Boolean) {
        _uiState.update { it.copy(greetingEnabled = enabled) }
        persistScope.launch(NonCancellable) {
            GreetingPreferences.setGreetingEnabled(appContext, enabled)
        }
    }

    fun updateGreetingUserName(name: String) {
        hasUserEditedGreetingName = true
        _uiState.update { it.copy(greetingUserName = name) }
        persistScope.launch(NonCancellable) {
            GreetingPreferences.setUserName(appContext, name)
        }
    }

    fun refreshCustomCategoryCount() {
        viewModelScope.launch(Dispatchers.IO) {
            val count = CustomCategoryPrefs.getCustomCategoryItems(appContext).size
            _uiState.update { current ->
                if (current.customCategoryCount == count) current else current.copy(customCategoryCount = count)
            }
        }
    }

    fun selectAppIcon(variant: AppIconVariant) {
        _uiState.update { it.copy(selectedAppIcon = variant) }
        AppIconManager.applyIcon(appContext, variant)
    }

    fun downloadLlmModel(spec: LocalModelSpec) {
        downloader.download(spec)
    }

    fun downloadOcrModel(spec: LocalModelSpec) {
        if (!spec.isBuiltIn) {
            downloader.download(spec)
        }
    }

    fun downloadAsrModel(spec: LocalModelSpec) {
        downloader.download(spec)
    }

    fun cancelDownload(modelId: String) {
        downloader.cancel(modelId)
    }

    fun deleteLocalModel(spec: LocalModelSpec) {
        if (spec.isBuiltIn) return
        viewModelScope.launch(Dispatchers.IO) {
            if (spec.role == com.mindcore.oss.ai.local.LocalModelRole.ASR_ENGINE) {
                TinyAsrEngine.getInstance(appContext).unload()
            }
            val deleted = LocalModelSupport.clearModelAndCache(appContext, spec)
            downloader.resetIdle()
            refreshLocalInventoryInternal()
            _uiState.update {
                it.copy(
                    localStatusNotice = if (deleted) {
                        "Deleted ${spec.displayName} and cleared cache."
                    } else {
                        "No cached files found for ${spec.displayName}."
                    }
                )
            }
        }
    }

    fun setHoldSensitiveScreenshots(hold: Boolean) {
        _uiState.update { it.copy(holdSensitiveScreenshots = hold) }
        persistScope.launch(NonCancellable) {
            configPrefs.edit()
                .putBoolean(SettingsUiState.KEY_HOLD_SENSITIVE_MIRROR, hold)
                .apply()
            aiSettingsStore.setHoldSensitiveScreenshots(hold, commit = true)
        }
    }

    fun reloadPreferences() {
        // Offload all SharedPreferences / Keystore / disk reads to IO so ON_RESUME never janks.
        viewModelScope.launch(Dispatchers.IO) {
            val savedTheme = UiThemeMode.fromThemeMode(ThemePreferences.getThemeMode(appContext))
            val dynamicAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            val dynamicEnabled = dynamicAvailable && ThemePreferences.isMaterialYouEnabled(appContext)
            val oledBlackEnabled = ThemePreferences.isOledBlackEnabled(appContext)
            val reduceMotionEnabled = ThemePreferences.isReduceMotionEnabled(appContext)
            val use24HourFormat = ThemePreferences.isUse24HourFormat(appContext)
            val autoGroup = configPrefs.getBoolean(SettingsUiState.KEY_AUTO_GROUP_COLLECTIONS, true)
            val holdSensitive = aiSettingsStore.isHoldSensitiveScreenshots()
            configPrefs.edit()
                .putBoolean(SettingsUiState.KEY_HOLD_SENSITIVE_MIRROR, holdSensitive)
                .apply()
            val backend = localPrefs.getBackendPreference()
            val ocrId = localPrefs.getSelectedOcrModelId()
            val llmId = localPrefs.getSelectedLlmModelId()
            val asrId = localPrefs.getSelectedAsrModelId()
            val asrLang = localPrefs.getSelectedAsrLanguageCode()
            val cloudEnabled = localPrefs.isCloudAiEnabled()
            val localEnabled = localPrefs.isLocalAiEnabled()
            val persistedEndpoint = aiSettingsStore.getEndpointName()
            val persistedBaseUrl = aiSettingsStore.getBaseUrl()
            val persistedChatUrl = aiSettingsStore.getChatCompletionsUrl()
            val persistedModelId = aiSettingsStore.getSelectedModelId()
            val persistedApiKey = aiSettingsStore.getApiKey()
            val alarmToneUri = AlarmPreferences.getAlarmToneUri(appContext)?.toString()
            val alarmToneTitle = AlarmPreferences.getAlarmToneTitle(appContext)
            val snoozeMinutes = AlarmPreferences.getSnoozeMinutes(appContext)
            val alarmVibration = AlarmPreferences.isVibrationEnabled(appContext)
            val greetingEnabled = GreetingPreferences.isGreetingEnabled(appContext)
            val greetingName = GreetingPreferences.getUserName(appContext)
            val customCategoryCount = CustomCategoryPrefs.getCustomCategoryItems(appContext).size
            val selectedAppIcon = AppIconManager.getSelectedIcon(appContext)

            _uiState.update { current ->
                val nextEndpoint = if (hasUserEditedEndpoint) current.endpointName else persistedEndpoint.ifBlank { current.endpointName }
                val nextBaseUrl = if (hasUserEditedBaseUrl) current.baseUrl else persistedBaseUrl.ifBlank { current.baseUrl }
                val nextChatUrl = if (hasUserEditedBaseUrl) current.chatCompletionsUrl else persistedChatUrl.ifBlank { current.chatCompletionsUrl }
                val nextApiKey = if (hasUserEditedApiKey) current.apiKey else persistedApiKey.ifBlank { current.apiKey }
                val nextModelId = current.selectedCloudModelId.ifBlank { persistedModelId }
                val nextGreetingName = if (hasUserEditedGreetingName) current.greetingUserName else greetingName

                if (current.themeMode == savedTheme &&
                    current.dynamicThemeAvailable == dynamicAvailable &&
                    current.dynamicThemeEnabled == dynamicEnabled &&
                    current.oledBlackEnabled == oledBlackEnabled &&
                    current.reduceMotionEnabled == reduceMotionEnabled &&
                    current.use24HourFormat == use24HourFormat &&
                    current.autoGroupCollections == autoGroup &&
                    current.cloudAiEnabled == cloudEnabled &&
                    current.localAiEnabled == localEnabled &&
                    current.backendPreference == backend &&
                    current.selectedOcrModelId == ocrId &&
                    current.selectedLlmModelId == llmId &&
                    current.selectedAsrModelId == asrId &&
                    current.selectedAsrLanguageCode == asrLang &&
                    current.holdSensitiveScreenshots == holdSensitive &&
                    current.endpointName == nextEndpoint &&
                    current.baseUrl == nextBaseUrl &&
                    current.chatCompletionsUrl == nextChatUrl &&
                    current.apiKey == nextApiKey &&
                    current.selectedCloudModelId == nextModelId &&
                    current.alarmToneUri == alarmToneUri &&
                    current.alarmToneTitle == alarmToneTitle &&
                    current.snoozeMinutes == snoozeMinutes &&
                    current.alarmVibrationEnabled == alarmVibration &&
                    current.greetingEnabled == greetingEnabled &&
                    current.greetingUserName == nextGreetingName &&
                    current.customCategoryCount == customCategoryCount &&
                    current.selectedAppIcon == selectedAppIcon
                ) {
                    current
                } else {
                    current.copy(
                        themeMode = savedTheme,
                        dynamicThemeAvailable = dynamicAvailable,
                        dynamicThemeEnabled = dynamicEnabled,
                        oledBlackEnabled = oledBlackEnabled,
                        reduceMotionEnabled = reduceMotionEnabled,
                        use24HourFormat = use24HourFormat,
                        autoGroupCollections = autoGroup,
                        cloudAiEnabled = cloudEnabled,
                        localAiEnabled = localEnabled,
                        backendPreference = backend,
                        selectedOcrModelId = ocrId,
                        selectedLlmModelId = llmId,
                        selectedAsrModelId = asrId,
                        selectedAsrLanguageCode = asrLang,
                        holdSensitiveScreenshots = holdSensitive,
                        endpointName = nextEndpoint,
                        baseUrl = nextBaseUrl,
                        chatCompletionsUrl = nextChatUrl,
                        apiKey = nextApiKey,
                        selectedCloudModelId = nextModelId,
                        alarmToneUri = alarmToneUri,
                        alarmToneTitle = alarmToneTitle,
                        snoozeMinutes = snoozeMinutes,
                        alarmVibrationEnabled = alarmVibration,
                        greetingEnabled = greetingEnabled,
                        greetingUserName = nextGreetingName,
                        customCategoryCount = customCategoryCount,
                        selectedAppIcon = selectedAppIcon
                    )
                }
            }
            refreshLocalInventoryInternal()
        }
    }

    override fun onCleared() {
        flushPendingSaves()
        super.onCleared()
    }

    private companion object {
        const val SECRET_SAVE_DEBOUNCE_MS = 150L
    }
}
