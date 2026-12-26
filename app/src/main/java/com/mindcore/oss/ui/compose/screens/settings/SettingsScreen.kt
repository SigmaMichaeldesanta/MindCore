package com.mindcore.oss.ui.compose.screens.settings

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mindcore.oss.R
import com.mindcore.oss.alarm.AlarmPreferences
import com.mindcore.oss.ai.local.LocalBackendPreference
import com.mindcore.oss.ai.local.LocalModelDownloadState
import com.mindcore.oss.ai.local.LocalModelSpec
import com.mindcore.oss.ai.local.LocalModelSupport
import com.mindcore.oss.ai.local.LocalModelTier
import com.mindcore.oss.ai.local.RamCompatibility
import com.mindcore.oss.ui.compose.components.HideOnScrollState
import com.mindcore.oss.ui.compose.components.MindCoreChip
import com.mindcore.oss.ui.compose.components.MindCoreFilterChip
import com.mindcore.oss.ui.compose.components.MindCoreIcon
import com.mindcore.oss.ui.compose.components.MindCoreIcons
import com.mindcore.oss.ui.compose.components.MindCoreTopAppBar
import com.mindcore.oss.ui.compose.components.SearchableModelPickerSheet
import com.mindcore.oss.ui.compose.components.SectionHeading
import com.mindcore.oss.ui.compose.components.SettingsActionRow
import com.mindcore.oss.ui.compose.components.SettingsCardDivider
import com.mindcore.oss.ui.compose.components.SettingsSectionContainer
import com.mindcore.oss.ui.compose.components.SettingsSwitchRow
import com.mindcore.oss.ui.compose.components.expressivePressScale
import com.mindcore.oss.ui.compose.components.rememberHideOnScrollState
import com.mindcore.oss.ui.compose.navigation.UiThemeMode
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/**
 * MindCore Settings screen built with Material 3 Expressive components matching Stitch
 * (`mindcore_settings` & `mindcore_settings_light_mode`).
 *
 * Performance architecture:
 * - Granular `LazyColumn` items with stable `key` and semantic `contentType`.
 * - Isolated `downloadState` stream collected only by [LocalDownloadActionAndProgressBlock],
 *   preventing download progress ticks from recomposing unrelated sections.
 * - Zero disk/Keystore I/O on the main thread (all handled asynchronously in [SettingsViewModel]).
 * - Memoized field colors, stable callbacks, and skippable section composables.
 */
private enum class SettingsSubPage(val title: String) {
    Root("Settings"),
    Appearance("Appearance & Themes"),
    AiModels("AI Models"),
    Alarms("Alarms & Reminders"),
    Categories("Manage Categories")
}

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun SettingsScreen(
    onThemeModeChanged: (UiThemeMode) -> Unit = {},
    onDynamicThemeChanged: (Boolean) -> Unit = {},
    onOverlayVisibilityChanged: (Boolean) -> Unit = {},
    hideOnScrollState: HideOnScrollState = rememberHideOnScrollState(),
    bottomBarInsetPadding: Dp = 80.dp,
    viewModel: SettingsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.onStoragePermissionResult()
    }

    val allFilesAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onStoragePermissionResult()
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            viewModel.setCustomModelsFolderUri(uri)
        }
    }

    val onRequestStoragePermission = remember(context) {
        {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                allFilesAccessLauncher.launch(intent)
            } else {
                storagePermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                    )
                )
            }
        }
    }

    var currentPage by remember { mutableStateOf(SettingsSubPage.Root) }
    var themeMenuExpanded by remember { mutableStateOf(false) }
    var showCloudModelPicker by remember { mutableStateOf(false) }
    var showOcrModelPicker by remember { mutableStateOf(false) }
    var showLlmModelPicker by remember { mutableStateOf(false) }
    var showAppIconPicker by remember { mutableStateOf(false) }
    var apiKeyVisible by remember { mutableStateOf(false) }
    var hfTokenVisible by remember { mutableStateOf(false) }
    var animateCloudToggle by remember { mutableStateOf(false) }
    var animateLocalToggle by remember { mutableStateOf(false) }
    var animateGreetingToggle by remember { mutableStateOf(false) }
    var focusedFields by remember { mutableStateOf(emptySet<String>()) }

    val navigateBack: () -> Unit = {
        currentPage = when (currentPage) {
            SettingsSubPage.Categories -> {
                viewModel.refreshCustomCategoryCount()
                SettingsSubPage.Appearance
            }
            SettingsSubPage.Appearance,
            SettingsSubPage.AiModels,
            SettingsSubPage.Alarms -> SettingsSubPage.Root
            SettingsSubPage.Root -> SettingsSubPage.Root
        }
    }

    BackHandler(enabled = currentPage != SettingsSubPage.Root) {
        navigateBack()
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            viewModel.setAlarmToneUri(pickedUri)
        }
    }

    val onPickAlarmTone = remember(uiState.alarmToneUri, ringtonePickerLauncher) {
        {
            val existingUri = uiState.alarmToneUri?.let { Uri.parse(it) }
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select Alarm Tone")
                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
            }
            ringtonePickerLauncher.launch(intent)
        }
    }

    val onFieldFocusChanged = remember {
        { fieldKey: String, focused: Boolean ->
            focusedFields = if (focused) {
                focusedFields + fieldKey
            } else {
                focusedFields - fieldKey
            }
        }
    }

    val isTopOfList by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= 0
        }
    }

    val isAnyFieldFocused by remember {
        derivedStateOf { focusedFields.isNotEmpty() }
    }

    LaunchedEffect(
        isTopOfList,
        isAnyFieldFocused,
        themeMenuExpanded,
        showCloudModelPicker,
        showOcrModelPicker,
        showLlmModelPicker,
        showAppIconPicker,
        currentPage
    ) {
        hideOnScrollState.setPinnedVisible(
            isTopOfList ||
                isAnyFieldFocused ||
                themeMenuExpanded ||
                showCloudModelPicker ||
                showOcrModelPicker ||
                showLlmModelPicker ||
                showAppIconPicker ||
                currentPage != SettingsSubPage.Root
        )
    }

    LaunchedEffect(currentPage) {
        onOverlayVisibilityChanged(currentPage != SettingsSubPage.Root)
    }

    DisposableEffect(Unit) {
        onDispose {
            onOverlayVisibilityChanged(false)
        }
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.reloadPreferences()
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> viewModel.flushPendingSaves()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            viewModel.flushPendingSaves()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topBarTotalHeight = 64.dp + statusBarTop
    val fieldShape = MindCoreShapeTokens.Field

    val colorScheme = MaterialTheme.colorScheme
    val surfaceFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colorScheme.primary,
        unfocusedBorderColor = colorScheme.outline,
        focusedLabelColor = colorScheme.primary,
        unfocusedLabelColor = colorScheme.onSurfaceVariant,
        focusedTextColor = colorScheme.onSurface,
        unfocusedTextColor = colorScheme.onSurface,
        focusedLeadingIconColor = colorScheme.onSurfaceVariant,
        unfocusedLeadingIconColor = colorScheme.onSurfaceVariant,
        focusedTrailingIconColor = colorScheme.onSurfaceVariant,
        unfocusedTrailingIconColor = colorScheme.onSurfaceVariant,
        focusedSupportingTextColor = colorScheme.onSurfaceVariant,
        unfocusedSupportingTextColor = colorScheme.onSurfaceVariant,
        cursorColor = colorScheme.primary,
        focusedContainerColor = colorScheme.surfaceContainerLowest,
        unfocusedContainerColor = colorScheme.surfaceContainerLowest
    )

    val onThemeModeSelected = remember(viewModel, onThemeModeChanged) {
        { mode: UiThemeMode ->
            themeMenuExpanded = false
            viewModel.setThemeMode(mode)
            onThemeModeChanged(mode)
        }
    }

    val onDynamicThemeToggle = remember(viewModel, onDynamicThemeChanged) {
        { enabled: Boolean ->
            viewModel.setDynamicThemeEnabled(enabled)
            onDynamicThemeChanged(enabled)
        }
    }

    val onOpenCloudPicker = remember { { showCloudModelPicker = true } }
    val onOpenOcrPicker = remember { { showOcrModelPicker = true } }
    val onOpenLlmPicker = remember { { showLlmModelPicker = true } }
    val onToggleApiKeyVisibility = remember { { apiKeyVisible = !apiKeyVisible } }
    val onToggleHfTokenVisibility = remember { { hfTokenVisible = !hfTokenVisible } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.surface)
            .nestedScroll(hideOnScrollState.nestedScrollConnection)
    ) {
        if (currentPage == SettingsSubPage.Categories) {
            ManageCategoriesScreen(
                onBack = navigateBack,
                modifier = Modifier
                    .fillMaxSize()
                    .background(colorScheme.surface)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = topBarTotalHeight + 8.dp,
                    bottom = bottomBarInsetPadding + navBarBottom + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (currentPage) {
                    SettingsSubPage.Root -> {
                        // 1. Appearance & Themes
                        item(key = "root_appearance", contentType = "root_nav_card") {
                            SettingsSectionContainer(
                                containerColor = colorScheme.primaryContainer,
                                contentColor = colorScheme.onPrimaryContainer
                            ) {
                                SettingsActionRow(
                                    title = "Appearance & Themes",
                                    subtitle = "Theme, dynamic colors, greeting & categories",
                                    leadingIcon = MindCoreIcons.Palette,
                                    trailingValue = uiState.themeMode.label,
                                    contentColor = colorScheme.onPrimaryContainer,
                                    onClick = { currentPage = SettingsSubPage.Appearance }
                                )
                            }
                        }

                        // 2. AI Models
                        item(key = "root_ai_models", contentType = "root_nav_card") {
                            val aiSummary = when {
                                uiState.cloudAiEnabled && uiState.localAiEnabled -> "Cloud & Local"
                                uiState.cloudAiEnabled -> "Cloud AI"
                                uiState.localAiEnabled -> "Local AI"
                                else -> "Disabled"
                            }
                            SettingsSectionContainer(
                                containerColor = colorScheme.surfaceContainerLow,
                                contentColor = colorScheme.onSurface
                            ) {
                                SettingsActionRow(
                                    title = "AI Models",
                                    subtitle = "Configure Cloud API and on-device LiteRT-LM models",
                                    leadingIcon = MindCoreIcons.AutoAwesome,
                                    trailingValue = aiSummary,
                                    contentColor = colorScheme.onSurface,
                                    onClick = { currentPage = SettingsSubPage.AiModels }
                                )
                            }
                        }

                        // 3. Security (kept as-is)
                        item(key = "root_security_heading", contentType = "heading") {
                            SectionHeading(
                                text = "Security",
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        item(key = "root_security_card", contentType = "security_card") {
                            SecuritySectionCard(
                                holdSensitiveScreenshots = uiState.holdSensitiveScreenshots,
                                onHoldSensitiveScreenshotsChanged = viewModel::setHoldSensitiveScreenshots
                            )
                        }

                        // 4. Alarms & Reminders
                        item(key = "root_alarms", contentType = "root_nav_card") {
                            SettingsSectionContainer(
                                containerColor = colorScheme.surfaceContainerLow,
                                contentColor = colorScheme.onSurface
                            ) {
                                SettingsActionRow(
                                    title = "Alarms & Reminders",
                                    subtitle = "Tone, snooze duration & vibration",
                                    leadingIcon = MindCoreIcons.Alarm,
                                    trailingValue = "${uiState.snoozeMinutes}m",
                                    contentColor = colorScheme.onSurface,
                                    onClick = { currentPage = SettingsSubPage.Alarms }
                                )
                            }
                        }
                    }

                    SettingsSubPage.Appearance -> {
                        item(key = "heading_theme", contentType = "heading") {
                            SectionHeading(
                                text = "Theme",
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }

                        item(key = "card_appearance", contentType = "appearance_card") {
                            AppearanceSectionCard(
                                themeMode = uiState.themeMode,
                                themeMenuExpanded = themeMenuExpanded,
                                onThemeMenuExpandedChange = { themeMenuExpanded = it },
                                onThemeModeSelected = onThemeModeSelected,
                                dynamicThemeEnabled = uiState.dynamicThemeEnabled,
                                dynamicThemeAvailable = uiState.dynamicThemeAvailable,
                                onDynamicThemeChanged = onDynamicThemeToggle,
                                autoGroupCollections = uiState.autoGroupCollections,
                                onAutoGroupCollectionsChanged = viewModel::setAutoGroupCollections
                            )
                        }

                        item(key = "heading_greeting", contentType = "heading") {
                            SectionHeading(
                                text = "Greeting",
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }

                        item(key = "card_greeting", contentType = "greeting_card") {
                            GreetingSectionCard(
                                greetingEnabled = uiState.greetingEnabled,
                                animateToggle = animateGreetingToggle,
                                onGreetingEnabledChanged = { enabled ->
                                    animateGreetingToggle = true
                                    viewModel.setGreetingEnabled(enabled)
                                },
                                userName = uiState.greetingUserName,
                                onUserNameChange = viewModel::updateGreetingUserName,
                                onFieldFocusChanged = onFieldFocusChanged,
                                fieldColors = surfaceFieldColors,
                                fieldShape = fieldShape
                            )
                        }

                        item(key = "heading_categories", contentType = "heading") {
                            SectionHeading(
                                text = "Categories",
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }

                        item(key = "card_categories", contentType = "categories_card") {
                            val categoryCountLabel = when (val count = uiState.customCategoryCount) {
                                0 -> "Add, edit, or delete custom categories"
                                1 -> "1 custom category · Add, edit, or delete"
                                else -> "$count custom categories · Add, edit, or delete"
                            }
                            SettingsSectionContainer(
                                containerColor = colorScheme.surfaceContainerLow,
                                contentColor = colorScheme.onSurface
                            ) {
                                SettingsActionRow(
                                    title = "Manage Categories",
                                    subtitle = categoryCountLabel,
                                    leadingIcon = MindCoreIcons.Label,
                                    contentColor = colorScheme.onSurface,
                                    onClick = { currentPage = SettingsSubPage.Categories }
                                )
                            }
                        }

                        item(key = "heading_app_icon", contentType = "heading") {
                            SectionHeading(
                                text = stringResource(R.string.app_icon_section_title),
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }

                        item(key = "card_app_icon", contentType = "app_icon_card") {
                            AppIconSectionCard(
                                selectedIcon = uiState.selectedAppIcon,
                                onClick = { showAppIconPicker = true }
                            )
                        }
                    }

                    SettingsSubPage.AiModels -> {
                        item(key = "heading_cloud", contentType = "heading") {
                            SectionHeading(text = "Cloud AI")
                        }

                        item(key = "card_cloud", contentType = "cloud_card") {
                            CloudAiSectionCard(
                                cloudAiEnabled = uiState.cloudAiEnabled,
                                animateToggle = animateCloudToggle,
                                onCloudAiEnabledChanged = { enabled ->
                                    animateCloudToggle = true
                                    viewModel.setCloudAiEnabled(enabled)
                                },
                                endpointName = uiState.endpointName,
                                onEndpointNameChange = viewModel::updateEndpointName,
                                baseUrl = uiState.baseUrl,
                                onBaseUrlChange = viewModel::updateBaseUrl,
                                apiKey = uiState.apiKey,
                                onApiKeyChange = viewModel::updateApiKey,
                                apiKeyVisible = apiKeyVisible,
                                onToggleApiKeyVisibility = onToggleApiKeyVisibility,
                                selectedCloudModelLabel = uiState.selectedCloudModelLabel,
                                hasCloudModels = uiState.cloudModels.isNotEmpty(),
                                onOpenCloudModelPicker = onOpenCloudPicker,
                                cloudFetchStatus = uiState.cloudFetchStatus,
                                onRefreshCloudModels = viewModel::refreshCloudModels,
                                onFieldFocusChanged = onFieldFocusChanged,
                                fieldColors = surfaceFieldColors,
                                fieldShape = fieldShape
                            )
                        }

                        item(key = "divider_local", contentType = "divider") {
                            SettingsSectionDivider()
                        }

                        item(key = "heading_local", contentType = "heading") {
                            SectionHeading(text = "Local AI (LiteRT-LM)")
                        }

                        item(key = "card_local", contentType = "local_card") {
                            LocalAiSectionCard(
                                localAiEnabled = uiState.localAiEnabled,
                                animateToggle = animateLocalToggle,
                                onLocalAiEnabledChanged = { enabled ->
                                    animateLocalToggle = true
                                    viewModel.setLocalAiEnabled(enabled)
                                },
                                deviceRamGb = uiState.deviceRamGb,
                                availableStorageBytes = uiState.availableStorageBytes,
                                backendPreference = uiState.backendPreference,
                                onBackendPreferenceChanged = viewModel::setBackendPreference,
                                localTierFilter = uiState.localTierFilter,
                                onLocalTierFilterChanged = viewModel::setLocalTierFilter,
                                selectedOcr = uiState.selectedOcrModel,
                                isSelectedOcrDownloaded = uiState.isSelectedOcrDownloaded,
                                onOpenOcrModelPicker = onOpenOcrPicker,
                                onDownloadOcr = viewModel::downloadSelectedOcr,
                                onDeleteModel = viewModel::deleteLocalModel,
                                selectedLlm = uiState.selectedLlmModel,
                                selectedLlmRam = uiState.ramBadges[uiState.selectedLlmModel.id] ?: RamCompatibility.SMOOTH,
                                isSelectedLlmDownloaded = uiState.isSelectedLlmDownloaded,
                                onOpenLlmModelPicker = onOpenLlmPicker,
                                hfToken = uiState.hfToken,
                                onHfTokenChange = viewModel::updateHfToken,
                                hfTokenVisible = hfTokenVisible,
                                onToggleHfTokenVisibility = onToggleHfTokenVisibility,
                                onFieldFocusChanged = onFieldFocusChanged,
                                localStatusNotice = uiState.localStatusNotice,
                                downloadStateFlow = viewModel.downloadState,
                                loadedModelIdFlow = viewModel.loadedModelId,
                                activeBackendLabelFlow = viewModel.activeBackendLabel,
                                isModelLoadingFlow = viewModel.isModelLoading,
                                modelsStoragePath = uiState.modelsStoragePath,
                                hasStoragePermission = uiState.hasStoragePermission,
                                onRequestStoragePermission = onRequestStoragePermission,
                                onPickModelsFolder = { folderPickerLauncher.launch(null) },
                                onResetModelsFolder = viewModel::resetModelsFolderToDefault,
                                onDownloadLlm = viewModel::downloadSelectedLlm,
                                onCancelDownload = viewModel::cancelDownload,
                                onLoadModel = viewModel::loadLocalModel,
                                onUnloadModel = viewModel::unloadLocalModel,
                                fieldColors = surfaceFieldColors,
                                fieldShape = fieldShape
                            )
                        }
                    }

                    SettingsSubPage.Alarms -> {
                        item(key = "card_alarms", contentType = "alarms_card") {
                            AlarmsSectionCard(
                                alarmToneTitle = uiState.alarmToneTitle,
                                onPickAlarmTone = onPickAlarmTone,
                                snoozeMinutes = uiState.snoozeMinutes,
                                onSnoozeMinutesChanged = viewModel::setSnoozeMinutes,
                                vibrationEnabled = uiState.alarmVibrationEnabled,
                                onVibrationEnabledChanged = viewModel::setAlarmVibrationEnabled
                            )
                        }
                    }

                    SettingsSubPage.Categories -> Unit
                }
            }

            // Solid status-bar background strip so scrolled content never bleeds behind system icons
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(statusBarTop)
                    .background(colorScheme.surface)
                    .align(Alignment.TopCenter)
            )

            // Anchored Hide-on-Scroll Top App Bar
            MindCoreTopAppBar(
                title = currentPage.title,
                visible = hideOnScrollState.visible,
                navigationIcon = {
                    if (currentPage == SettingsSubPage.Root) {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colorScheme.primaryContainer,
                                contentColor = colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    MindCoreIcon(
                                        imageVector = MindCoreIcons.Settings,
                                        contentDescription = "Settings",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        IconButton(onClick = navigateBack) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }

    if (showCloudModelPicker) {
        SearchableModelPickerSheet(
            title = "Select Cloud Model",
            models = uiState.cloudModels,
            selectedModelId = uiState.selectedCloudModelId,
            onModelSelected = { option ->
                viewModel.selectCloudModel(option)
                showCloudModelPicker = false
            },
            onDismissRequest = { showCloudModelPicker = false },
            emptyMessage = if (uiState.cloudModels.isEmpty()) {
                "Tap \"Refresh Models List\" to load models from your endpoint."
            } else {
                "No matching models"
            }
        )
    }

    if (showOcrModelPicker) {
        OcrEnginePickerSheet(
            models = uiState.ocrModels,
            selectedModelId = uiState.selectedOcrModelId,
            downloadedModelIds = uiState.downloadedModelIds,
            ramBadges = uiState.ramBadges,
            deviceRamGb = uiState.deviceRamGb,
            onModelSelected = { spec ->
                viewModel.selectOcrModel(spec)
                showOcrModelPicker = false
            },
            onDeleteModel = viewModel::deleteLocalModel,
            onDismissRequest = { showOcrModelPicker = false }
        )
    }

    if (showLlmModelPicker) {
        CategorizedLocalModelPickerSheet(
            models = uiState.llmModels,
            initialTierFilter = uiState.localTierFilter,
            selectedModelId = uiState.selectedLlmModelId,
            downloadedModelIds = uiState.downloadedModelIds,
            ramBadges = uiState.ramBadges,
            tierCompatibility = uiState.tierCompatibility,
            deviceRamGb = uiState.deviceRamGb,
            onTierFilterChanged = viewModel::setLocalTierFilter,
            onModelSelected = { spec ->
                viewModel.selectLlmModel(spec)
                showLlmModelPicker = false
            },
            onDeleteModel = viewModel::deleteLocalModel,
            onDismissRequest = { showLlmModelPicker = false }
        )
    }

    if (showAppIconPicker) {
        AppIconPickerSheet(
            selectedIcon = uiState.selectedAppIcon,
            onIconSelected = { variant ->
                viewModel.selectAppIcon(variant)
                showAppIconPicker = false
                Toast.makeText(
                    context,
                    context.getString(R.string.app_icon_updated_toast, variant.title),
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismissRequest = { showAppIconPicker = false }
        )
    }

    // Manage Categories is rendered inline as SettingsSubPage.Categories
}

@Composable
private fun SettingsSectionDivider() {
    Column {
        Spacer(modifier = Modifier.height(4.dp))
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        )
        Spacer(modifier = Modifier.height(4.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppearanceSectionCard(
    themeMode: UiThemeMode,
    themeMenuExpanded: Boolean,
    onThemeMenuExpandedChange: (Boolean) -> Unit,
    onThemeModeSelected: (UiThemeMode) -> Unit,
    dynamicThemeEnabled: Boolean,
    dynamicThemeAvailable: Boolean,
    onDynamicThemeChanged: (Boolean) -> Unit,
    autoGroupCollections: Boolean,
    onAutoGroupCollectionsChanged: (Boolean) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val themeIcon = when (themeMode) {
        UiThemeMode.LIGHT -> MindCoreIcons.LightMode
        UiThemeMode.DARK -> MindCoreIcons.DarkMode
        UiThemeMode.SYSTEM -> MindCoreIcons.Settings
    }

    SettingsSectionContainer(
        containerColor = colorScheme.primaryContainer,
        contentColor = colorScheme.onPrimaryContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colorScheme.onPrimaryContainer.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    MindCoreIcon(
                        imageVector = themeIcon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = colorScheme.onPrimaryContainer
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Mode",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colorScheme.onPrimaryContainer
                )
            }

            ExposedDropdownMenuBox(
                expanded = themeMenuExpanded,
                onExpandedChange = onThemeMenuExpandedChange
            ) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerLowest,
                    contentColor = colorScheme.onSurface,
                    modifier = Modifier
                        .widthIn(min = 128.dp)
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MindCoreIcon(
                            imageVector = themeIcon,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = themeMode.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = colorScheme.onSurface
                        )
                        MindCoreIcon(
                            imageVector = MindCoreIcons.ArrowDropDown,
                            contentDescription = "Choose theme",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                ExposedDropdownMenu(
                    expanded = themeMenuExpanded,
                    onDismissRequest = { onThemeMenuExpandedChange(false) }
                ) {
                    UiThemeMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            },
                            onClick = { onThemeModeSelected(mode) },
                            contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                        )
                    }
                }
            }
        }

        SettingsCardDivider(color = colorScheme.onPrimaryContainer.copy(alpha = 0.14f))

        SettingsSwitchRow(
            label = "Dynamic Theme",
            checked = dynamicThemeEnabled,
            enabled = dynamicThemeAvailable,
            leadingIcon = MindCoreIcons.Palette,
            contentColor = colorScheme.onPrimaryContainer,
            subtitle = if (dynamicThemeAvailable) {
                "Wallpaper colors with Green fallback"
            } else {
                "Requires Android 12 or newer"
            },
            onCheckedChange = onDynamicThemeChanged
        )

        SettingsSwitchRow(
            label = "Auto-group Collections",
            checked = autoGroupCollections,
            leadingIcon = MindCoreIcons.Workspaces,
            contentColor = colorScheme.onPrimaryContainer,
            subtitle = "Organize related memories automatically",
            onCheckedChange = onAutoGroupCollectionsChanged
        )
    }
}

@Composable
private fun AppIconSectionCard(
    selectedIcon: AppIconVariant,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val previewShape = RoundedCornerShape(12.dp)

    SettingsSectionContainer(
        containerColor = colorScheme.surfaceContainerLow,
        contentColor = colorScheme.onSurface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MindCoreShapeTokens.Box)
                .expressivePressScale(interactionSource, pressedScale = 0.985f)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = onClick
                )
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_icon_row_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = selectedIcon.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurface.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(previewShape)
                    .background(Color.Black)
                    .border(
                        width = 1.dp,
                        color = colorScheme.outlineVariant.copy(alpha = 0.75f),
                        shape = previewShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(selectedIcon.previewRes),
                    contentDescription = selectedIcon.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            MindCoreIcon(
                imageVector = MindCoreIcons.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = colorScheme.onSurface.copy(alpha = 0.75f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppIconPickerSheet(
    selectedIcon: AppIconVariant,
    onIconSelected: (AppIconVariant) -> Unit,
    onDismissRequest: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colorScheme = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = MindCoreShapeTokens.SectionContainer,
        containerColor = colorScheme.surfaceContainerLow,
        contentColor = colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.app_icon_row_title),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.app_icon_sheet_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AppIconVariant.entries.forEach { variant ->
                    AppIconOptionTile(
                        variant = variant,
                        selected = variant == selectedIcon,
                        onClick = { onIconSelected(variant) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Text(
                text = stringResource(R.string.app_icon_sheet_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun AppIconOptionTile(
    variant: AppIconVariant,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val cardShape = RoundedCornerShape(22.dp)
    val iconShape = RoundedCornerShape(20.dp)

    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            colorScheme.surfaceContainer
        },
        animationSpec = tween(durationMillis = 180),
        label = "app_icon_tile_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            colorScheme.primary
        } else {
            colorScheme.outlineVariant.copy(alpha = 0.55f)
        },
        animationSpec = tween(durationMillis = 180),
        label = "app_icon_tile_border"
    )

    Surface(
        shape = cardShape,
        color = containerColor,
        contentColor = colorScheme.onSurface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        tonalElevation = if (selected) 3.dp else 0.dp,
        shadowElevation = if (selected) 4.dp else 0.dp,
        modifier = modifier
            .clip(cardShape)
            .expressivePressScale(interactionSource, pressedScale = 0.96f)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = iconShape,
                    color = Color.Black,
                    shadowElevation = if (selected) 6.dp else 2.dp,
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) {
                            colorScheme.primary.copy(alpha = 0.7f)
                        } else {
                            colorScheme.outlineVariant.copy(alpha = 0.45f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                ) {
                    Image(
                        painter = painterResource(variant.previewRes),
                        contentDescription = variant.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(colorScheme.primary)
                            .border(1.5.dp, Color.Black.copy(alpha = 0.55f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Check,
                            contentDescription = "Selected",
                            tint = colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            Text(
                text = variant.title,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) colorScheme.primary else colorScheme.onSurface,
                textAlign = TextAlign.Center,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CloudAiSectionCard(
    cloudAiEnabled: Boolean,
    animateToggle: Boolean,
    onCloudAiEnabledChanged: (Boolean) -> Unit,
    endpointName: String,
    onEndpointNameChange: (String) -> Unit,
    baseUrl: String,
    onBaseUrlChange: (String) -> Unit,
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    apiKeyVisible: Boolean,
    onToggleApiKeyVisibility: () -> Unit,
    selectedCloudModelLabel: String,
    hasCloudModels: Boolean,
    onOpenCloudModelPicker: () -> Unit,
    cloudFetchStatus: CloudModelFetchStatus,
    onRefreshCloudModels: () -> Unit,
    onFieldFocusChanged: (String, Boolean) -> Unit,
    fieldColors: TextFieldColors,
    fieldShape: Shape
) {
    val colorScheme = MaterialTheme.colorScheme
    SettingsSectionContainer(
        containerColor = colorScheme.surfaceContainerLow,
        contentColor = colorScheme.onSurface
    ) {
        SettingsSwitchRow(
            label = "Enable Cloud AI",
            checked = cloudAiEnabled,
            leadingIcon = MindCoreIcons.Cloud,
            contentColor = colorScheme.onSurface,
            subtitle = "Prioritized when configured and online",
            onCheckedChange = onCloudAiEnabledChanged
        )

        AnimatedVisibility(
            visible = cloudAiEnabled,
            enter = if (animateToggle) fadeIn() + expandVertically() else EnterTransition.None,
            exit = if (animateToggle) fadeOut() + shrinkVertically() else ExitTransition.None
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsCardDivider()

                OutlinedTextField(
                    value = endpointName,
                    onValueChange = onEndpointNameChange,
                    label = { Text("Endpoint name") },
                    supportingText = {
                        Text(
                            text = "OpenRouter, Gemini, or Custom Proxy",
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    leadingIcon = {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Graph3,
                            contentDescription = null
                        )
                    },
                    singleLine = true,
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onFieldFocusChanged("endpoint", it.isFocused) }
                )

                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = onBaseUrlChange,
                    label = { Text("Base URL") },
                    placeholder = { Text("https://openrouter.ai/api/v1") },
                    supportingText = {
                        Text(
                            text = "OpenAI-compatible or Gemini REST endpoint",
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    leadingIcon = {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Link,
                            contentDescription = null
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    singleLine = true,
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onFieldFocusChanged("base_url", it.isFocused) }
                )

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = onApiKeyChange,
                    label = { Text("API Key") },
                    supportingText = {
                        Text(
                            text = "Encrypted with Android Keystore",
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    leadingIcon = {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Key,
                            contentDescription = null
                        )
                    },
                    visualTransformation = if (apiKeyVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = onToggleApiKeyVisibility) {
                            MindCoreIcon(
                                imageVector = if (apiKeyVisible) {
                                    MindCoreIcons.VisibilityOff
                                } else {
                                    MindCoreIcons.Visibility
                                },
                                contentDescription = if (apiKeyVisible) {
                                    "Hide API key"
                                } else {
                                    "Show API key"
                                }
                            )
                        }
                    },
                    singleLine = true,
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onFieldFocusChanged("api_key", it.isFocused) }
                )

                PickerOutlinedField(
                    label = "Select Model",
                    value = selectedCloudModelLabel.ifBlank {
                        if (!hasCloudModels) {
                            "Refresh list to browse models"
                        } else {
                            "Tap to choose a model"
                        }
                    },
                    leadingIcon = {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Cloud,
                            contentDescription = null
                        )
                    },
                    onClick = onOpenCloudModelPicker,
                    colors = fieldColors,
                    shape = fieldShape
                )

                val refreshInteraction = remember { MutableInteractionSource() }
                val isFetching = cloudFetchStatus is CloudModelFetchStatus.Loading
                Button(
                    onClick = onRefreshCloudModels,
                    enabled = !isFetching,
                    shape = CircleShape,
                    interactionSource = refreshInteraction,
                    contentPadding = PaddingValues(horizontal = 24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .expressivePressScale(refreshInteraction, enabled = !isFetching)
                ) {
                    if (isFetching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = colorScheme.onPrimary
                        )
                    } else {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Autorenew,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Refresh Models List",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                when (cloudFetchStatus) {
                    is CloudModelFetchStatus.Idle -> {
                        Text(
                            text = "Enter API key and Base URL to discover models.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }

                    is CloudModelFetchStatus.Loading -> {
                        Text(
                            text = "Fetching available models…",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurface
                        )
                    }

                    is CloudModelFetchStatus.Success -> {
                        Text(
                            text = "${cloudFetchStatus.count} models loaded from endpoint.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.primary
                        )
                    }

                    is CloudModelFetchStatus.Error -> {
                        Text(
                            text = cloudFetchStatus.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocalAiSectionCard(
    localAiEnabled: Boolean,
    animateToggle: Boolean,
    onLocalAiEnabledChanged: (Boolean) -> Unit,
    deviceRamGb: Double,
    availableStorageBytes: Long,
    backendPreference: LocalBackendPreference,
    onBackendPreferenceChanged: (LocalBackendPreference) -> Unit,
    localTierFilter: LocalModelTier?,
    onLocalTierFilterChanged: (LocalModelTier?) -> Unit,
    selectedOcr: LocalModelSpec,
    isSelectedOcrDownloaded: Boolean,
    onOpenOcrModelPicker: () -> Unit,
    onDownloadOcr: () -> Unit,
    onDeleteModel: (LocalModelSpec) -> Unit,
    selectedLlm: LocalModelSpec,
    selectedLlmRam: RamCompatibility,
    isSelectedLlmDownloaded: Boolean,
    onOpenLlmModelPicker: () -> Unit,
    hfToken: String,
    onHfTokenChange: (String) -> Unit,
    hfTokenVisible: Boolean,
    onToggleHfTokenVisibility: () -> Unit,
    onFieldFocusChanged: (String, Boolean) -> Unit,
    localStatusNotice: String?,
    downloadStateFlow: StateFlow<LocalModelDownloadState>,
    loadedModelIdFlow: StateFlow<String?>,
    activeBackendLabelFlow: StateFlow<String?>,
    isModelLoadingFlow: StateFlow<Boolean>,
    modelsStoragePath: String,
    hasStoragePermission: Boolean,
    onRequestStoragePermission: () -> Unit,
    onPickModelsFolder: () -> Unit,
    onResetModelsFolder: () -> Unit,
    onDownloadLlm: () -> Unit,
    onCancelDownload: (String) -> Unit,
    onLoadModel: () -> Unit,
    onUnloadModel: () -> Unit,
    fieldColors: TextFieldColors,
    fieldShape: Shape
) {
    val colorScheme = MaterialTheme.colorScheme
    val deviceSummary = remember(deviceRamGb, availableStorageBytes) {
        buildString {
            if (deviceRamGb > 0.0) {
                append(String.format(Locale.US, "Device RAM: %.1f GB · ", deviceRamGb))
            }
            append("Free storage: ${LocalModelSupport.formatBytes(availableStorageBytes)}")
        }
    }

    SettingsSectionContainer(
        containerColor = colorScheme.surfaceContainerLow,
        contentColor = colorScheme.onSurface
    ) {
        SettingsSwitchRow(
            label = "Enable Local AI",
            checked = localAiEnabled,
            leadingIcon = MindCoreIcons.Smartphone,
            contentColor = colorScheme.onSurface,
            subtitle = "Used when Cloud is off; runs when RAM & device are idle",
            onCheckedChange = onLocalAiEnabledChanged
        )

        AnimatedVisibility(
            visible = localAiEnabled,
            enter = if (animateToggle) fadeIn() + expandVertically() else EnterTransition.None,
            exit = if (animateToggle) fadeOut() + shrinkVertically() else ExitTransition.None
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                SettingsCardDivider()

                Text(
                    text = deviceSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )

                // Backend Override segmented control (Auto / CPU / GPU)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Backend Override",
                        style = MaterialTheme.typography.labelLarge,
                        color = colorScheme.onSurface
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        LocalBackendPreference.entries.forEachIndexed { index, pref ->
                            SegmentedButton(
                                selected = backendPreference == pref,
                                onClick = { onBackendPreferenceChanged(pref) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = LocalBackendPreference.entries.size
                                ),
                                label = { Text(pref.label) }
                            )
                        }
                    }
                }

                // Tier filter chips: All / Lite (4 GB) / Standard (8 GB) / Advanced (12 GB+)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Model Tier Filter",
                        style = MaterialTheme.typography.labelLarge,
                        color = colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MindCoreFilterChip(
                            label = "All",
                            selected = localTierFilter == null,
                            onClick = { onLocalTierFilterChanged(null) }
                        )
                        LocalModelTier.entries.forEach { tier ->
                            MindCoreFilterChip(
                                label = tier.label,
                                selected = localTierFilter == tier,
                                onClick = { onLocalTierFilterChanged(tier) }
                            )
                        }
                    }
                }

                // Role-based Picker 1: OCR Engine
                PickerOutlinedField(
                    label = "OCR Engine",
                    value = selectedOcr.displayName,
                    supportingText = when {
                        selectedOcr.isBuiltIn -> "Built-In (Fastest) · Zero download"
                        selectedOcr.isMultimodal ->
                            "Multimodal OCR · JSON (${LocalModelSupport.formatBytes(selectedOcr.totalDownloadBytes)})"
                        else ->
                            "Native Upgrade · LiteRT (${LocalModelSupport.formatBytes(selectedOcr.totalDownloadBytes)})"
                    },
                    leadingIcon = {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Image,
                            contentDescription = null
                        )
                    },
                    onClick = onOpenOcrModelPicker,
                    colors = fieldColors,
                    shape = fieldShape
                )

                if (!selectedOcr.isBuiltIn) {
                    OcrModelActionRow(
                        selectedOcr = selectedOcr,
                        isSelectedOcrDownloaded = isSelectedOcrDownloaded,
                        downloadStateFlow = downloadStateFlow,
                        onDownloadOcr = onDownloadOcr,
                        onCancelDownload = onCancelDownload,
                        onDeleteModel = onDeleteModel
                    )
                }

                SettingsCardDivider()

                // Role-based Picker 2: Main Local LLM
                PickerOutlinedField(
                    label = "Select Model",
                    value = selectedLlm.displayName,
                    supportingText = "${selectedLlm.tier.label} · ${LocalModelSupport.formatBytes(selectedLlm.totalDownloadBytes)} · Needs ${LocalModelSupport.formatBytes(LocalModelSupport.requiredStorageBytes(selectedLlm))} free",
                    leadingIcon = {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Android,
                            contentDescription = null
                        )
                    },
                    onClick = onOpenLlmModelPicker,
                    colors = fieldColors,
                    shape = fieldShape
                )

                // Stitch-style selected model summary card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colorScheme.surfaceContainerLowest,
                    contentColor = colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = selectedLlm.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${LocalModelSupport.formatBytes(selectedLlm.totalDownloadBytes)} · ${selectedLlm.recommendedMinRamGb} GB+ RAM · ${selectedLlmRam.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        MindCoreChip(
                            label = if (isSelectedLlmDownloaded) "Ready" else "Not downloaded",
                            leadingIcon = if (isSelectedLlmDownloaded) MindCoreIcons.Check else null,
                            onClick = null,
                            containerColor = if (isSelectedLlmDownloaded) {
                                colorScheme.secondaryContainer
                            } else {
                                colorScheme.surfaceContainerHigh
                            },
                            contentColor = if (isSelectedLlmDownloaded) {
                                colorScheme.onSecondaryContainer
                            } else {
                                colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                // Compact metadata badges for currently selected LLM
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    selectedLlm.chips.forEach { chip ->
                        MindCoreChip(
                            label = chip,
                            onClick = null,
                            containerColor = colorScheme.secondaryContainer,
                            contentColor = colorScheme.onSecondaryContainer
                        )
                    }
                    if (selectedLlm.requiresHfToken) {
                        MindCoreChip(
                            label = "HF token required",
                            leadingIcon = MindCoreIcons.Warning,
                            onClick = null,
                            containerColor = colorScheme.tertiaryContainer,
                            contentColor = colorScheme.onTertiaryContainer
                        )
                    }
                    val (ramBg, ramFg) = when (selectedLlmRam) {
                        RamCompatibility.SMOOTH ->
                            colorScheme.secondaryContainer to colorScheme.onSecondaryContainer
                        RamCompatibility.TIGHT_RAM ->
                            colorScheme.tertiaryContainer to colorScheme.onTertiaryContainer
                        RamCompatibility.HIGH_RAM ->
                            colorScheme.errorContainer to colorScheme.onErrorContainer
                    }
                    MindCoreChip(
                        label = selectedLlmRam.label,
                        onClick = null,
                        containerColor = ramBg,
                        contentColor = ramFg
                    )
                }

                // Optional encrypted Hugging Face Token field
                OutlinedTextField(
                    value = hfToken,
                    onValueChange = onHfTokenChange,
                    label = { Text("HF Token (optional)") },
                    supportingText = {
                        Text(
                            text = "Encrypted with Android Keystore for gated models like Gemma 3 1B IT",
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    leadingIcon = {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Key,
                            contentDescription = null
                        )
                    },
                    visualTransformation = if (hfTokenVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = onToggleHfTokenVisibility) {
                            MindCoreIcon(
                                imageVector = if (hfTokenVisible) {
                                    MindCoreIcons.VisibilityOff
                                } else {
                                    MindCoreIcons.Visibility
                                },
                                contentDescription = if (hfTokenVisible) {
                                    "Hide Hugging Face token"
                                } else {
                                    "Show Hugging Face token"
                                }
                            )
                        }
                    },
                    singleLine = true,
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onFieldFocusChanged("hf_token", it.isFocused) }
                )

                // Persistent Models Storage Folder (survives app uninstall!)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colorScheme.surfaceContainerLowest,
                    contentColor = colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.Storage,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Models Storage Folder",
                                style = MaterialTheme.typography.titleSmall,
                                color = colorScheme.onSurface
                            )
                        }
                        Text(
                            text = if (hasStoragePermission) {
                                modelsStoragePath.ifBlank { "/storage/emulated/0/MindCore/models" }
                            } else {
                                "Permission needed to store models in MindCore/models (kept on uninstall)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!hasStoragePermission) {
                                Button(
                                    onClick = onRequestStoragePermission,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text(
                                        text = "Grant Access",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onPickModelsFolder,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text(
                                        text = "Change Folder",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                if (modelsStoragePath.isNotBlank() &&
                                    !modelsStoragePath.endsWith("MindCore/models")
                                ) {
                                    TextButton(
                                        onClick = onResetModelsFolder,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Text(
                                            text = "Reset",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Isolated leaf: high-frequency download ticks ONLY recompose this block!
                LocalDownloadActionAndProgressBlock(
                    selectedLlm = selectedLlm,
                    isSelectedLlmDownloaded = isSelectedLlmDownloaded,
                    localStatusNotice = localStatusNotice,
                    downloadStateFlow = downloadStateFlow,
                    loadedModelIdFlow = loadedModelIdFlow,
                    activeBackendLabelFlow = activeBackendLabelFlow,
                    isModelLoadingFlow = isModelLoadingFlow,
                    onDownloadLlm = onDownloadLlm,
                    onCancelDownload = onCancelDownload,
                    onDeleteModel = onDeleteModel,
                    onLoadModel = onLoadModel,
                    onUnloadModel = onUnloadModel
                )
            }
        }
    }
}

@Composable
private fun OcrModelActionRow(
    selectedOcr: LocalModelSpec,
    isSelectedOcrDownloaded: Boolean,
    downloadStateFlow: StateFlow<LocalModelDownloadState>,
    onDownloadOcr: () -> Unit,
    onCancelDownload: (String) -> Unit,
    onDeleteModel: (LocalModelSpec) -> Unit
) {
    val dlState by downloadStateFlow.collectAsState()
    val colorScheme = MaterialTheme.colorScheme
    val isDownloadingAny = dlState is LocalModelDownloadState.Connecting ||
        dlState is LocalModelDownloadState.Downloading
    val activeDownloadId = when (dlState) {
        is LocalModelDownloadState.Connecting -> (dlState as LocalModelDownloadState.Connecting).modelId
        is LocalModelDownloadState.Downloading -> (dlState as LocalModelDownloadState.Downloading).modelId
        else -> null
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelectedOcrDownloaded) {
            MindCoreChip(
                label = "OCR Ready",
                leadingIcon = MindCoreIcons.Check,
                onClick = null,
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary
            )
            OutlinedButton(
                onClick = { onDeleteModel(selectedOcr) },
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp)
            ) {
                MindCoreIcon(
                    imageVector = MindCoreIcons.Delete,
                    contentDescription = null,
                    tint = colorScheme.error,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Delete", color = colorScheme.error)
            }
        } else {
            val ocrBusy = activeDownloadId == selectedOcr.id
            OutlinedButton(
                onClick = {
                    if (ocrBusy) onCancelDownload(selectedOcr.id) else onDownloadOcr()
                },
                enabled = !isDownloadingAny || ocrBusy,
                shape = CircleShape,
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) {
                MindCoreIcon(
                    imageVector = if (ocrBusy) MindCoreIcons.Close else MindCoreIcons.Download,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (ocrBusy) "Cancel OCR Download" else "Download OCR Model")
            }
        }
    }
}

@Composable
private fun LocalDownloadActionAndProgressBlock(
    selectedLlm: LocalModelSpec,
    isSelectedLlmDownloaded: Boolean,
    localStatusNotice: String?,
    downloadStateFlow: StateFlow<LocalModelDownloadState>,
    loadedModelIdFlow: StateFlow<String?>,
    activeBackendLabelFlow: StateFlow<String?>,
    isModelLoadingFlow: StateFlow<Boolean>,
    onDownloadLlm: () -> Unit,
    onCancelDownload: (String) -> Unit,
    onDeleteModel: (LocalModelSpec) -> Unit,
    onLoadModel: () -> Unit,
    onUnloadModel: () -> Unit
) {
    val dlState by downloadStateFlow.collectAsState()
    val loadedModelId by loadedModelIdFlow.collectAsState()
    val activeBackend by activeBackendLabelFlow.collectAsState()
    val isModelLoading by isModelLoadingFlow.collectAsState()
    val colorScheme = MaterialTheme.colorScheme
    val isDownloadingAny = dlState is LocalModelDownloadState.Connecting ||
        dlState is LocalModelDownloadState.Downloading
    val activeDownloadId = when (dlState) {
        is LocalModelDownloadState.Connecting -> (dlState as LocalModelDownloadState.Connecting).modelId
        is LocalModelDownloadState.Downloading -> (dlState as LocalModelDownloadState.Downloading).modelId
        else -> null
    }
    val llmIsDownloading = activeDownloadId == selectedLlm.id
    val isAnyModelLoaded = !loadedModelId.isNullOrBlank()
    val downloadInteraction = remember { MutableInteractionSource() }
    val buttonEnabled = llmIsDownloading || (!isDownloadingAny && !isSelectedLlmDownloaded)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Show download progress bar ABOVE the action buttons only while not yet complete
        when (val state = dlState) {
            is LocalModelDownloadState.Connecting -> {
                LocalDownloadWavyIndicator(
                    progress = null,
                    color = colorScheme.primary,
                    trackColor = colorScheme.surfaceContainerHighest
                )
                Text(
                    text = "Connecting to Hugging Face…",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurface,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }

            is LocalModelDownloadState.Downloading -> {
                val ratio = if (state.totalBytes > 0L) {
                    (state.downloadedBytes.toFloat() / state.totalBytes.toFloat())
                        .coerceIn(0f, 1f)
                } else 0f
                LocalDownloadWavyIndicator(
                    progress = ratio,
                    color = colorScheme.primary,
                    trackColor = colorScheme.surfaceContainerHighest
                )
                Text(
                    text = "${LocalModelSupport.formatBytes(state.downloadedBytes)} / ${LocalModelSupport.formatBytes(state.totalBytes)} (${(ratio * 100).toInt()}%)",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurface,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }

            is LocalModelDownloadState.Cancelled -> {
                LocalDownloadWavyIndicator(
                    progress = 0f,
                    color = colorScheme.primary,
                    trackColor = colorScheme.surfaceContainerHighest
                )
            }

            is LocalModelDownloadState.Error -> {
                LocalDownloadWavyIndicator(
                    progress = 0f,
                    color = colorScheme.error,
                    trackColor = colorScheme.surfaceContainerHighest
                )
            }

            is LocalModelDownloadState.Idle -> {
                if (!isSelectedLlmDownloaded) {
                    LocalDownloadWavyIndicator(
                        progress = 0f,
                        color = colorScheme.primary,
                        trackColor = colorScheme.surfaceContainerHighest
                    )
                }
            }

            is LocalModelDownloadState.Completed -> Unit
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = {
                    if (llmIsDownloading) {
                        onCancelDownload(selectedLlm.id)
                    } else {
                        onDownloadLlm()
                    }
                },
                enabled = buttonEnabled,
                shape = CircleShape,
                interactionSource = downloadInteraction,
                contentPadding = PaddingValues(horizontal = 20.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp)
                    .expressivePressScale(downloadInteraction, enabled = buttonEnabled)
            ) {
                MindCoreIcon(
                    imageVector = when {
                        llmIsDownloading -> MindCoreIcons.Close
                        isSelectedLlmDownloaded -> MindCoreIcons.Check
                        else -> MindCoreIcons.Download
                    },
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        llmIsDownloading -> "Cancel Download"
                        isSelectedLlmDownloaded -> "Ready on Device"
                        else -> "Download Selected Model"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isSelectedLlmDownloaded && !llmIsDownloading) {
                OutlinedButton(
                    onClick = { onDeleteModel(selectedLlm) },
                    shape = CircleShape,
                    modifier = Modifier.height(56.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp)
                ) {
                    MindCoreIcon(
                        imageVector = MindCoreIcons.Delete,
                        contentDescription = "Delete selected model",
                        tint = colorScheme.error
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Delete",
                        color = colorScheme.error
                    )
                }
            }
        }

        // Material You 3 button to Load / Unload the selected model in RAM
        if (isSelectedLlmDownloaded && !llmIsDownloading) {
            ModelRamToggleButton(
                isLoaded = isAnyModelLoaded,
                isLoading = isModelLoading,
                backendLabel = activeBackend,
                onLoadClick = onLoadModel,
                onUnloadClick = onUnloadModel,
                modifier = Modifier.fillMaxWidth()
            )
        }

        when (val state = dlState) {
            is LocalModelDownloadState.Completed -> {
                Text(
                    text = localStatusNotice ?: "Download complete — ready for on-device summarization.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.primary,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }

            is LocalModelDownloadState.Cancelled -> {
                Text(
                    text = "Download cancelled and partial file removed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }

            is LocalModelDownloadState.Error -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colorScheme.errorContainer,
                    contentColor = colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            is LocalModelDownloadState.Idle -> {
                val notice = localStatusNotice ?: if (isSelectedLlmDownloaded) {
                    "${selectedLlm.displayName} is downloaded and ready."
                } else {
                    "Selected: ${selectedLlm.displayName} (${LocalModelSupport.formatBytes(selectedLlm.totalDownloadBytes)})"
                }
                Text(
                    text = notice,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }

            is LocalModelDownloadState.Connecting,
            is LocalModelDownloadState.Downloading -> Unit
        }
    }
}

@Composable
private fun GreetingSectionCard(
    greetingEnabled: Boolean,
    animateToggle: Boolean,
    onGreetingEnabledChanged: (Boolean) -> Unit,
    userName: String,
    onUserNameChange: (String) -> Unit,
    onFieldFocusChanged: (String, Boolean) -> Unit,
    fieldColors: TextFieldColors,
    fieldShape: Shape
) {
    val colorScheme = MaterialTheme.colorScheme
    SettingsSectionContainer(
        containerColor = colorScheme.surfaceContainerLow,
        contentColor = colorScheme.onSurface
    ) {
        SettingsSwitchRow(
            label = "Show Welcome Greeting",
            checked = greetingEnabled,
            leadingIcon = MindCoreIcons.AutoAwesome,
            contentColor = colorScheme.onSurface,
            subtitle = "Time-of-day greeting shown on Home",
            onCheckedChange = onGreetingEnabledChanged
        )

        AnimatedVisibility(
            visible = greetingEnabled,
            enter = if (animateToggle) fadeIn() + expandVertically() else EnterTransition.None,
            exit = if (animateToggle) fadeOut() + shrinkVertically() else ExitTransition.None
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsCardDivider()

                OutlinedTextField(
                    value = userName,
                    onValueChange = onUserNameChange,
                    label = { Text("Enter your name for greeting") },
                    placeholder = { Text("e.g. Alex") },
                    leadingIcon = {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Edit,
                            contentDescription = null
                        )
                    },
                    singleLine = true,
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onFieldFocusChanged("greeting_name", it.isFocused) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlarmsSectionCard(
    alarmToneTitle: String,
    onPickAlarmTone: () -> Unit,
    snoozeMinutes: Int,
    onSnoozeMinutesChanged: (Int) -> Unit,
    vibrationEnabled: Boolean,
    onVibrationEnabledChanged: (Boolean) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    SettingsSectionContainer(
        containerColor = colorScheme.surfaceContainerLow,
        contentColor = colorScheme.onSurface
    ) {
        SettingsActionRow(
            title = "Alarm Tone",
            subtitle = alarmToneTitle,
            leadingIcon = MindCoreIcons.Alarm,
            contentColor = colorScheme.onSurface,
            onClick = onPickAlarmTone
        )

        SettingsCardDivider()

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Snooze Timing",
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onSurface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AlarmPreferences.SNOOZE_OPTIONS.forEach { minutes ->
                    MindCoreFilterChip(
                        label = "${minutes}m",
                        selected = snoozeMinutes == minutes,
                        onClick = { onSnoozeMinutesChanged(minutes) }
                    )
                }
            }
        }

        SettingsCardDivider()

        SettingsSwitchRow(
            label = "Vibration",
            checked = vibrationEnabled,
            leadingIcon = MindCoreIcons.Smartphone,
            contentColor = colorScheme.onSurface,
            subtitle = "Vibrate device when a reminder alarm rings",
            onCheckedChange = onVibrationEnabledChanged
        )
    }
}

@Composable
private fun SecuritySectionCard(
    holdSensitiveScreenshots: Boolean,
    onHoldSensitiveScreenshotsChanged: (Boolean) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    SettingsSectionContainer(
        containerColor = colorScheme.surfaceContainerLow,
        contentColor = colorScheme.onSurface
    ) {
        SettingsSwitchRow(
            label = "Hold Sensitive Screenshots",
            checked = holdSensitiveScreenshots,
            leadingIcon = MindCoreIcons.Shield,
            contentColor = colorScheme.onSurface,
            subtitle = "Pause cloud upload when OCR detects OTPs, cards, or PINs",
            onCheckedChange = onHoldSensitiveScreenshotsChanged
        )
    }
}

@Composable
private fun PickerOutlinedField(
    label: String,
    value: String,
    leadingIcon: @Composable () -> Unit,
    onClick: () -> Unit,
    colors: TextFieldColors,
    shape: Shape,
    modifier: Modifier = Modifier,
    supportingText: String? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    LaunchedEffect(interactionSource, onClick) {
        interactionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release) {
                onClick()
            }
        }
    }

    OutlinedTextField(
        value = value,
        onValueChange = {},
        readOnly = true,
        singleLine = true,
        label = { Text(label) },
        supportingText = supportingText?.let { text ->
            {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        leadingIcon = leadingIcon,
        trailingIcon = {
            MindCoreIcon(
                imageVector = MindCoreIcons.ArrowDropDown,
                contentDescription = "Open model picker"
            )
        },
        interactionSource = interactionSource,
        shape = shape,
        colors = colors,
        modifier = modifier
            .fillMaxWidth()
            .expressivePressScale(interactionSource, pressedScale = 0.99f)
    )
}

/**
 * Clean Material 3 button that toggles the local LLM in/out of RAM:
 * - Blue when loaded ("Unload Model")
 * - Theme primary color when unloaded ("Load Model")
 */
@Composable
private fun ModelRamToggleButton(
    isLoaded: Boolean,
    isLoading: Boolean,
    backendLabel: String?,
    onLoadClick: () -> Unit,
    onUnloadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val targetColor = if (isLoaded) {
        Color(0xFF1A73E8) // Crisp Material Blue for "Unload Model"
    } else {
        MaterialTheme.colorScheme.primary // Distinct theme color for "Load Model"
    }
    val containerColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 220),
        label = "model_ram_btn_color"
    )
    val contentColor = if (isLoaded) Color.White else MaterialTheme.colorScheme.onPrimary

    val label = when {
        isLoading -> "Loading Model…"
        isLoaded -> {
            val suffix = backendLabel?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
            "Unload Model$suffix"
        }
        else -> "Load Model"
    }

    Button(
        onClick = {
            if (isLoaded) onUnloadClick() else onLoadClick()
        },
        enabled = !isLoading,
        shape = CircleShape,
        interactionSource = interactionSource,
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor.copy(alpha = 0.6f),
            disabledContentColor = contentColor.copy(alpha = 0.85f)
        ),
        contentPadding = PaddingValues(horizontal = 20.dp),
        modifier = modifier
            .height(52.dp)
            .expressivePressScale(interactionSource, enabled = !isLoading)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = contentColor
            )
        } else {
            MindCoreIcon(
                imageVector = if (isLoaded) MindCoreIcons.Stop else MindCoreIcons.Memory,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = contentColor
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Sleek Material 3 Expressive [LinearWavyProgressIndicator] with a light 4.dp stroke
 * and gentle shorter wave amplitude matching the M3 Expressive reference.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LocalDownloadWavyIndicator(
    progress: Float?,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val strokePx = with(density) { 4.dp.toPx() }
    val sleekStroke = remember(strokePx) {
        Stroke(width = strokePx, cap = StrokeCap.Round)
    }
    val containerModifier = modifier
        .fillMaxWidth()
        .height(20.dp)
        .padding(horizontal = 4.dp)

    if (progress == null) {
        LinearWavyProgressIndicator(
            modifier = containerModifier,
            color = color,
            trackColor = trackColor,
            stroke = sleekStroke,
            trackStroke = sleekStroke,
            gapSize = 4.dp,
            wavelength = 32.dp,
            amplitude = 0.55f
        )
    } else {
        LinearWavyProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = containerModifier,
            color = color,
            trackColor = trackColor,
            stroke = sleekStroke,
            trackStroke = sleekStroke,
            gapSize = 4.dp,
            stopSize = 4.dp,
            wavelength = 32.dp,
            amplitude = { p -> if (p > 0.01f && p < 0.99f) 0.55f else 0f }
        )
    }
}
