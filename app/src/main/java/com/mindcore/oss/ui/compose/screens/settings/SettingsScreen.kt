package com.mindcore.oss.ui.compose.screens.settings

import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material3.TextButton
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mindcore.oss.R
import com.mindcore.oss.alarm.AlarmPreferences
import com.mindcore.oss.ai.local.LocalBackendPreference
import com.mindcore.oss.ai.local.LocalModelSpec
import com.mindcore.oss.ai.local.LocalModelSupport
import com.mindcore.oss.ui.compose.components.HideOnScrollState
import com.mindcore.oss.ui.compose.components.MindCoreFilterChip
import com.mindcore.oss.ui.compose.components.MindCoreIcon
import com.mindcore.oss.ui.compose.components.MindCoreIcons
import com.mindcore.oss.ui.compose.components.MindCoreSnackbarHost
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
import com.mindcore.oss.ui.compose.theme.MindCoreMotionTokens
import com.mindcore.oss.ui.compose.theme.mindCoreBouncySlideTransition
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import com.mindcore.oss.ui.compose.theme.rememberReducedMotionEnabled
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextDecoration
import com.mindcore.oss.ai.local.LocalModelCatalog
import com.mindcore.oss.ai.local.LocalModelDownloadState
import com.mindcore.oss.ai.local.LocalModelTier
import com.mindcore.oss.ai.local.TierCompatibility
import com.mindcore.oss.ui.compose.components.EmptyStateCard
import com.mindcore.oss.ui.compose.components.ExportDialog
import java.util.Locale
import kotlin.math.abs

/**
 * MindCore Settings screen built with Material 3 Expressive components.
 *
 * Performance architecture:
 * - Granular `LazyColumn` items with stable `key` and semantic `contentType`.
 * - Isolated `downloadState` stream collected only by [LocalDownloadActionAndProgressBlock],
 *   preventing download progress ticks from recomposing unrelated sections.
 * - Zero disk/Keystore I/O on the main thread (all handled asynchronously in [SettingsViewModel]).
 * - Memoized field colors, stable callbacks, and skippable section composables.
 */
private enum class AiProcessingMode(val label: String, val caption: String) {
    OFF("Off", "AI processing is turned off"),
    CLOUD("Cloud", "Uses your configured Cloud AI endpoint only"),
    HYBRID("Hybrid", "Prioritizes Cloud when online, falls back to Local AI offline"),
    LOCAL("Local", "Runs fully on-device using LiteRT-LM and TinyASR")
}

private enum class CloudProviderPreset(
    val label: String,
    val defaultEndpointName: String,
    val defaultBaseUrl: String
) {
    GEMINI(
        label = "Gemini",
        defaultEndpointName = "Gemini",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta/openai"
    ),
    OPENROUTER(
        label = "OpenRouter",
        defaultEndpointName = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1"
    ),
    CUSTOM(
        label = "Custom",
        defaultEndpointName = "Custom",
        defaultBaseUrl = ""
    )
}

private enum class OcrAsrTab(val label: String) {
    OCR("OCR"),
    VOICE_ASR("Voice ASR")
}

private enum class SettingsSubPage(val title: String) {
    Root("Settings"),
    Appearance("Appearance & Themes"),
    AiModels("AI Models"),
    CloudProvider("Endpoint & API Key"),
    SummarizerLlm("Summarizer LLM"),
    OcrAndAsr("OCR & Voice ASR"),
    EngineStorage("Engine & Storage"),
    Security("Security"),
    Alarms("Alarms & Reminders"),
    Categories("Manage Categories")
}

/** Hierarchy depth used to derive slide direction: deeper = forward (left), shallower = back (right). */
private val SettingsSubPage.depth: Int
    get() = when (this) {
        SettingsSubPage.Root -> 0
        SettingsSubPage.Appearance,
        SettingsSubPage.AiModels,
        SettingsSubPage.Security,
        SettingsSubPage.Alarms -> 1
        SettingsSubPage.Categories,
        SettingsSubPage.CloudProvider,
        SettingsSubPage.SummarizerLlm,
        SettingsSubPage.OcrAndAsr,
        SettingsSubPage.EngineStorage -> 2
    }

private val SettingsSubPage.usesPageHeader: Boolean
    get() = this == SettingsSubPage.Appearance ||
        this == SettingsSubPage.AiModels ||
        this == SettingsSubPage.OcrAndAsr ||
        this == SettingsSubPage.EngineStorage ||
        this == SettingsSubPage.Security

private fun AnimatedContentTransitionScope<SettingsSubPage>.settingsPageTransition(
    reducedMotion: Boolean
): ContentTransform = mindCoreBouncySlideTransition(
    reducedMotion = reducedMotion,
    direction = if (targetState.depth >= initialState.depth) 1 else -1
)

private fun AnimatedContentTransitionScope<OcrAsrTab>.ocrAsrTabTransition(
    reducedMotion: Boolean
): ContentTransform = mindCoreBouncySlideTransition(
    reducedMotion = reducedMotion,
    direction = if (targetState.ordinal > initialState.ordinal) 1 else -1,
    exitDivisor = 3,
    animationSpec = MindCoreMotionTokens.BouncyTabSlide,
    fadeInMs = 140,
    fadeOutMs = 120,
    snapSize = true
)

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun SettingsScreen(
    onThemeModeChanged: (UiThemeMode) -> Unit = {},
    onDynamicThemeChanged: (Boolean) -> Unit = {},
    onOledBlackChanged: (Boolean) -> Unit = {},
    onOverlayVisibilityChanged: (Boolean) -> Unit = {},
    hideOnScrollState: HideOnScrollState = rememberHideOnScrollState(),
    bottomBarInsetPadding: Dp = 80.dp,
    viewModel: SettingsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val reducedMotion = rememberReducedMotionEnabled()
    val pageListStates = remember {
        SettingsSubPage.entries.associateWith { LazyListState() }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var statusMessage by remember { mutableStateOf<String?>(null) }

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

    var currentPage by rememberSaveable { mutableStateOf(SettingsSubPage.Root) }
    var showCloudModelPicker by remember { mutableStateOf(false) }
    var showAppIconPicker by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var apiKeyVisible by remember { mutableStateOf(false) }
    var hfTokenVisible by remember { mutableStateOf(false) }
    var summarizerQuery by remember { mutableStateOf("") }
    var ocrAsrTab by rememberSaveable { mutableStateOf(OcrAsrTab.OCR) }
    var asrQuery by remember { mutableStateOf("") }
    var animateGreetingToggle by remember { mutableStateOf(false) }
    var focusedFields by remember { mutableStateOf(emptySet<String>()) }

    val navigateBack: () -> Unit = {
        currentPage = when (currentPage) {
            SettingsSubPage.Categories -> {
                viewModel.refreshCustomCategoryCount()
                SettingsSubPage.Appearance
            }
            SettingsSubPage.CloudProvider,
            SettingsSubPage.SummarizerLlm,
            SettingsSubPage.OcrAndAsr,
            SettingsSubPage.EngineStorage -> SettingsSubPage.AiModels
            SettingsSubPage.Appearance,
            SettingsSubPage.AiModels,
            SettingsSubPage.Security,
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
            val state = pageListStates.getValue(currentPage)
            state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset <= 0
        }
    }

    val isAnyFieldFocused by remember {
        derivedStateOf { focusedFields.isNotEmpty() }
    }

    LaunchedEffect(
        isTopOfList,
        isAnyFieldFocused,
        showCloudModelPicker,
        showAppIconPicker,
        showExportDialog,
        currentPage
    ) {
        hideOnScrollState.setPinnedVisible(
            isTopOfList ||
                isAnyFieldFocused ||
                showCloudModelPicker ||
                showAppIconPicker ||
                showExportDialog ||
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

    val onOledBlackToggle = remember(viewModel, onOledBlackChanged) {
        { enabled: Boolean ->
            viewModel.setOledBlackEnabled(enabled)
            onOledBlackChanged(enabled)
        }
    }

    val onOpenCloudPicker = remember { { showCloudModelPicker = true } }
    val onToggleApiKeyVisibility = remember { { apiKeyVisible = !apiKeyVisible } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.surface)
            .nestedScroll(hideOnScrollState.nestedScrollConnection)
    ) {
        AnimatedContent(
            targetState = currentPage,
            transitionSpec = { settingsPageTransition(reducedMotion) },
            label = "settings_sub_page",
            modifier = Modifier.fillMaxSize()
        ) { page ->
            if (page == SettingsSubPage.Categories) {
                ManageCategoriesScreen(
                    onBack = navigateBack,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colorScheme.surface)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colorScheme.surface)
                ) {
                    val pageListState = pageListStates.getValue(page)
                    LazyColumn(
                        state = pageListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = if (page.usesPageHeader) {
                                topBarTotalHeight
                            } else {
                                topBarTotalHeight + 8.dp
                            },
                            bottom = bottomBarInsetPadding + navBarBottom + 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (page) {
                    SettingsSubPage.Root -> {
                        // 1. Appearance & Themes
                        item(key = "root_appearance", contentType = "root_nav_card") {
                            SettingsSectionContainer(
                                containerColor = colorScheme.surfaceContainer,
                                contentColor = colorScheme.onSurface
                            ) {
                                SettingsActionRow(
                                    title = "Appearance & Themes",
                                    subtitle = "Theme, colors, greeting & categories",
                                    leadingIcon = MindCoreIcons.Palette,
                                    trailingValue = uiState.themeMode.label,
                                    contentColor = colorScheme.onSurface,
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
                                containerColor = colorScheme.surfaceContainer,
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

                        // 3. Security
                        item(key = "root_security", contentType = "root_nav_card") {
                            SettingsSectionContainer(
                                containerColor = colorScheme.surfaceContainer,
                                contentColor = colorScheme.onSurface
                            ) {
                                SettingsActionRow(
                                    title = "Security",
                                    subtitle = "Sensitive screenshot protection & privacy",
                                    leadingIcon = MindCoreIcons.Shield,
                                    trailingValue = if (uiState.holdSensitiveScreenshots) "On" else "Off",
                                    contentColor = colorScheme.onSurface,
                                    onClick = { currentPage = SettingsSubPage.Security }
                                )
                            }
                        }

                        // 4. Alarms & Reminders
                        item(key = "root_alarms", contentType = "root_nav_card") {
                            SettingsSectionContainer(
                                containerColor = colorScheme.surfaceContainer,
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

                        // 5. Export Data
                        item(key = "root_export_data", contentType = "root_nav_card") {
                            SettingsSectionContainer(
                                containerColor = colorScheme.surfaceContainer,
                                contentColor = colorScheme.onSurface
                            ) {
                                SettingsActionRow(
                                    title = "Export Data",
                                    subtitle = "Save notes, images & audio as a ZIP archive",
                                    leadingIcon = MindCoreIcons.Download,
                                    contentColor = colorScheme.onSurface,
                                    onClick = { showExportDialog = true }
                                )
                            }
                        }
                    }

                    SettingsSubPage.Appearance -> {
                        item(key = "appearance_header", contentType = "page_header") {
                            SettingsPageHeader(
                                title = "Appearance",
                                subtitle = "Choose how MindCore looks on this device."
                            )
                        }

                        item(key = "appearance_theme", contentType = "appearance_theme") {
                            AppearanceThemeSection(
                                themeMode = uiState.themeMode,
                                onThemeModeSelected = onThemeModeSelected
                            )
                        }

                        item(key = "appearance_colors", contentType = "appearance_colors") {
                            AppearanceColorsSection(
                                oledBlackEnabled = uiState.oledBlackEnabled,
                                onOledBlackChanged = onOledBlackToggle,
                                dynamicThemeEnabled = uiState.dynamicThemeEnabled,
                                dynamicThemeAvailable = uiState.dynamicThemeAvailable,
                                onDynamicThemeChanged = onDynamicThemeToggle
                            )
                        }

                        item(key = "appearance_collections", contentType = "appearance_collections") {
                            AppearanceCollectionsSection(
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
                                containerColor = colorScheme.surfaceContainer,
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

                        item(key = "heading_motion", contentType = "heading") {
                            SectionHeading(
                                text = "Motion",
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }

                        item(key = "card_reduce_motion", contentType = "motion_card") {
                            SettingsSectionContainer(
                                containerColor = colorScheme.surfaceContainer,
                                contentColor = colorScheme.onSurface
                            ) {
                                SettingsSwitchRow(
                                    label = "Reduce Motion",
                                    subtitle = "Turn off page transitions and bouncy animations",
                                    checked = uiState.reduceMotionEnabled,
                                    leadingIcon = MindCoreIcons.Speed,
                                    contentColor = colorScheme.onSurface,
                                    onCheckedChange = viewModel::setReduceMotionEnabled
                                )
                            }
                        }

                        item(key = "heading_time_format", contentType = "heading") {
                            SectionHeading(
                                text = "Time format",
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }

                        item(key = "card_time_format", contentType = "time_format_card") {
                            SettingsSectionContainer(
                                containerColor = colorScheme.surfaceContainer,
                                contentColor = colorScheme.onSurface
                            ) {
                                SettingsSwitchRow(
                                    label = "Use 24-hour format",
                                    subtitle = "Show times as 18:00 instead of 6:00 PM across the app",
                                    checked = uiState.use24HourFormat,
                                    leadingIcon = MindCoreIcons.Timer,
                                    contentColor = colorScheme.onSurface,
                                    onCheckedChange = viewModel::setUse24HourFormat
                                )
                            }
                        }
                    }

                    SettingsSubPage.AiModels -> {
                        val activeMode = when {
                            uiState.cloudAiEnabled && uiState.localAiEnabled -> AiProcessingMode.HYBRID
                            uiState.cloudAiEnabled -> AiProcessingMode.CLOUD
                            uiState.localAiEnabled -> AiProcessingMode.LOCAL
                            else -> AiProcessingMode.OFF
                        }

                        item(key = "ai_models_header", contentType = "page_header") {
                            SettingsPageHeader(
                                title = "AI Models",
                                subtitle = "Select and download models (Cloud or Local)"
                            )
                        }

                        item(key = "ai_processing_mode", contentType = "processing_mode") {
                            AiProcessingModeSection(
                                mode = activeMode,
                                onModeSelected = { next ->
                                    when (next) {
                                        AiProcessingMode.OFF -> {
                                            viewModel.setCloudAiEnabled(false)
                                            viewModel.setLocalAiEnabled(false)
                                        }
                                        AiProcessingMode.CLOUD -> {
                                            viewModel.setCloudAiEnabled(true)
                                            viewModel.setLocalAiEnabled(false)
                                        }
                                        AiProcessingMode.HYBRID -> {
                                            viewModel.setCloudAiEnabled(true)
                                            viewModel.setLocalAiEnabled(true)
                                        }
                                        AiProcessingMode.LOCAL -> {
                                            viewModel.setCloudAiEnabled(false)
                                            viewModel.setLocalAiEnabled(true)
                                        }
                                    }
                                }
                            )
                        }

                        item(key = "heading_cloud_provider", contentType = "heading") {
                            SectionHeading(
                                text = "Cloud Provider",
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }

                        item(key = "card_cloud_provider", contentType = "cloud_provider_card") {
                            CloudProviderOverviewCard(
                                endpointName = uiState.endpointName,
                                hasApiKey = uiState.apiKey.isNotBlank(),
                                selectedCloudModelLabel = uiState.selectedCloudModelLabel,
                                cloudModelsCount = uiState.cloudModels.size,
                                cloudFetchStatus = uiState.cloudFetchStatus,
                                onEndpointClick = {
                                    currentPage = SettingsSubPage.CloudProvider
                                },
                                onCloudModelClick = onOpenCloudPicker,
                                onRefreshClick = viewModel::refreshCloudModels
                            )
                        }

                        item(key = "heading_on_device_stack", contentType = "heading") {
                            val ramLabel = if (uiState.deviceRamGb > 0.0) {
                                String.format(Locale.US, "%.1f GB RAM", uiState.deviceRamGb)
                            } else {
                                "RAM"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, start = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "On-Device Stack (LiteRT-LM)",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = MindCoreShapeTokens.Pill,
                                    color = colorScheme.secondaryContainer,
                                    contentColor = colorScheme.onSecondaryContainer
                                ) {
                                    Text(
                                        text = ramLabel,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        item(key = "card_on_device_stack", contentType = "on_device_stack_card") {
                            OnDeviceStackOverviewCard(
                                selectedLlm = uiState.selectedLlmModel,
                                isSelectedLlmDownloaded = uiState.isSelectedLlmDownloaded,
                                selectedOcr = uiState.selectedOcrModel,
                                selectedAsrLanguageLabel = uiState.selectedAsrLanguageLabel,
                                backendPreference = uiState.backendPreference,
                                modelsStoragePath = uiState.modelsStoragePath,
                                loadedModelIdFlow = viewModel.loadedModelId,
                                isModelLoadingFlow = viewModel.isModelLoading,
                                onSummarizerClick = { currentPage = SettingsSubPage.SummarizerLlm },
                                onLoadModel = viewModel::loadLocalModel,
                                onUnloadModel = viewModel::unloadLocalModel,
                                onOcrAsrClick = {
                                    currentPage = SettingsSubPage.OcrAndAsr
                                },
                                onEngineStorageClick = {
                                    currentPage = SettingsSubPage.EngineStorage
                                }
                            )
                        }
                    }

                    SettingsSubPage.CloudProvider -> {
                        item(key = "cloud_provider_preset_heading", contentType = "heading") {
                            SectionHeading(text = "Provider Preset")
                        }

                        item(key = "cloud_provider_form", contentType = "cloud_provider_form") {
                            CloudProviderConfigSection(
                                endpointName = uiState.endpointName,
                                baseUrl = uiState.baseUrl,
                                apiKey = uiState.apiKey,
                                apiKeyVisible = apiKeyVisible,
                                onToggleApiKeyVisibility = onToggleApiKeyVisibility,
                                onEndpointNameChange = viewModel::updateEndpointName,
                                onBaseUrlChange = viewModel::updateBaseUrl,
                                onApiKeyChange = viewModel::updateApiKey,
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
                    }

                    SettingsSubPage.SummarizerLlm -> {
                        item(key = "summarizer_search", contentType = "search_bar") {
                            SummarizerSearchField(
                                query = summarizerQuery,
                                onQueryChange = { summarizerQuery = it }
                            )
                        }

                        item(key = "summarizer_tier_filters", contentType = "tier_filters") {
                            SummarizerTierFilterRow(
                                activeTier = uiState.localTierFilter,
                                onTierSelected = viewModel::setLocalTierFilter
                            )
                        }

                        item(key = "summarizer_hf_token", contentType = "hf_token_card") {
                            HuggingFaceTokenCard(
                                hfToken = uiState.hfToken,
                                hfTokenVisible = hfTokenVisible,
                                onHfTokenChange = viewModel::updateHfToken,
                                onToggleVisibility = { hfTokenVisible = !hfTokenVisible },
                                onOpenGuide = {
                                    val intent = Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://github.com/SigmaMichaeldesanta/MindCore")
                                    )
                                    runCatching { context.startActivity(intent) }
                                },
                                onFieldFocusChanged = onFieldFocusChanged,
                                fieldColors = surfaceFieldColors,
                                fieldShape = fieldShape
                            )
                        }

                        item(key = "summarizer_models_list", contentType = "summarizer_tiers") {
                            SummarizerModelsListSection(
                                models = uiState.llmModels,
                                query = summarizerQuery,
                                activeTier = uiState.localTierFilter,
                                selectedModelId = uiState.selectedLlmModelId,
                                downloadedModelIds = uiState.downloadedModelIds,
                                tierCompatibility = uiState.tierCompatibility,
                                deviceRamGb = uiState.deviceRamGb,
                                downloadStateFlow = viewModel.downloadState,
                                onSelectModel = { spec ->
                                    viewModel.selectLlmModel(spec)
                                },
                                onDownloadModel = { spec ->
                                    viewModel.downloadLlmModel(spec)
                                },
                                onCancelDownload = viewModel::cancelDownload,
                                onDeleteModel = viewModel::deleteLocalModel
                            )
                        }
                    }

                    SettingsSubPage.OcrAndAsr -> {
                        item(key = "ocr_asr_header", contentType = "page_header") {
                            Text(
                                text = "OCR & Voice ASR",
                                style = MaterialTheme.typography.headlineLargeEmphasized,
                                color = colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp)
                            )
                        }

                        item(key = "ocr_asr_tabs", contentType = "segmented_tabs") {
                            OcrAsrSegmentedTabs(
                                activeTab = ocrAsrTab,
                                onTabSelected = { ocrAsrTab = it }
                            )
                        }

                        item(key = "ocr_asr_tab_content", contentType = "ocr_asr_page") {
                            AnimatedContent(
                                targetState = ocrAsrTab,
                                transitionSpec = { ocrAsrTabTransition(reducedMotion) },
                                label = "ocr_asr_tab_page",
                                modifier = Modifier.fillMaxWidth()
                            ) { tab ->
                                when (tab) {
                                    OcrAsrTab.OCR -> {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            SectionHeading(
                                                text = "OCR Engine",
                                                modifier = Modifier.padding(top = 4.dp)
                                            )
                                            OcrEngineTabSection(
                                                models = uiState.ocrModels,
                                                selectedModelId = uiState.selectedOcrModelId,
                                                downloadedModelIds = uiState.downloadedModelIds,
                                                deviceRamGb = uiState.deviceRamGb,
                                                downloadStateFlow = viewModel.downloadState,
                                                onSelectModel = viewModel::selectOcrModel,
                                                onDownloadModel = viewModel::downloadOcrModel,
                                                onCancelDownload = viewModel::cancelDownload,
                                                onDeleteModel = viewModel::deleteLocalModel
                                            )
                                        }
                                    }

                                    OcrAsrTab.VOICE_ASR -> {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                MindCoreIcon(
                                                    imageVector = MindCoreIcons.Info,
                                                    contentDescription = null,
                                                    tint = colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "TinyASR by Telegram · 75 local language variants",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colorScheme.onSurfaceVariant
                                                )
                                            }

                                            SummarizerSearchField(
                                                query = asrQuery,
                                                onQueryChange = { asrQuery = it },
                                                placeholder = "Search 75+ languages or packs…"
                                            )

                                            VoiceAsrTabSection(
                                                models = uiState.asrModels,
                                                query = asrQuery,
                                                selectedModelId = uiState.selectedAsrModelId,
                                                selectedLanguageCode = uiState.selectedAsrLanguageCode,
                                                selectedLanguageLabel = uiState.selectedAsrLanguageLabel,
                                                downloadedModelIds = uiState.downloadedModelIds,
                                                downloadStateFlow = viewModel.downloadState,
                                                onSelectModelAndLanguage = viewModel::selectAsrModelAndLanguage,
                                                onDownloadModel = viewModel::downloadAsrModel,
                                                onCancelDownload = viewModel::cancelDownload,
                                                onDeleteModel = viewModel::deleteLocalModel
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SettingsSubPage.EngineStorage -> {
                        item(key = "engine_storage_header", contentType = "page_header") {
                            Text(
                                text = "Engine & Storage",
                                style = MaterialTheme.typography.headlineLargeEmphasized,
                                color = colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp)
                            )
                        }

                        item(key = "compute_engine_card", contentType = "compute_engine") {
                            ComputeEngineCard(
                                backendPreference = uiState.backendPreference,
                                onBackendSelected = viewModel::setBackendPreference
                            )
                        }

                        item(key = "models_storage_card", contentType = "models_storage") {
                            ModelsStorageCard(
                                usedModelsBytes = uiState.usedModelsBytes,
                                availableStorageBytes = uiState.availableStorageBytes,
                                modelsStoragePath = uiState.modelsStoragePath,
                                hasStoragePermission = uiState.hasStoragePermission,
                                onRequestStoragePermission = onRequestStoragePermission,
                                onChangeFolder = { folderPickerLauncher.launch(null) },
                                onResetFolder = viewModel::resetModelsFolderToDefault
                            )
                        }
                    }

                    SettingsSubPage.Security -> {
                        item(key = "security_header", contentType = "page_header") {
                            SettingsPageHeader(
                                title = "Security",
                                subtitle = "Manage privacy and screenshot protection."
                            )
                        }

                        item(key = "security_privacy_heading", contentType = "heading") {
                            SectionHeading(
                                text = "Privacy & Screenshots",
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }

                        item(key = "security_card", contentType = "security_card") {
                            SecuritySectionCard(
                                holdSensitiveScreenshots = uiState.holdSensitiveScreenshots,
                                onHoldSensitiveScreenshotsChanged = viewModel::setHoldSensitiveScreenshots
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
                        title = if (page.usesPageHeader) "" else page.title,
                        visible = hideOnScrollState.visible,
                        navigationIcon = {
                            if (page == SettingsSubPage.Root) {
                                Box(
                                    modifier = Modifier.size(48.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = colorScheme.surfaceContainerHigh,
                                        contentColor = colorScheme.onSurfaceVariant,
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
                        actions = {
                            if (page == SettingsSubPage.SummarizerLlm) {
                                val ramLabel = if (uiState.deviceRamGb > 0.0) {
                                    String.format(Locale.US, "%.1f GB RAM", uiState.deviceRamGb)
                                } else {
                                    "RAM"
                                }
                                Surface(
                                    shape = MindCoreShapeTokens.Pill,
                                    color = colorScheme.secondaryContainer,
                                    contentColor = colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(end = 8.dp)
                                ) {
                                    Text(
                                        text = ramLabel,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        },
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            }
        }

        LaunchedEffect(statusMessage) {
            val msg = statusMessage ?: return@LaunchedEffect
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short
            )
            statusMessage = null
        }
        MindCoreSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    horizontal = 16.dp,
                    vertical = bottomBarInsetPadding + navBarBottom + 16.dp
                )
        )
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

    if (showAppIconPicker) {
        AppIconPickerSheet(
            selectedIcon = uiState.selectedAppIcon,
            onIconSelected = { variant ->
                viewModel.selectAppIcon(variant)
                showAppIconPicker = false
                statusMessage = context.getString(R.string.app_icon_updated_toast, variant.title)
            },
            onDismissRequest = { showAppIconPicker = false }
        )
    }

    if (showExportDialog) {
        ExportDialog(
            onDismiss = { showExportDialog = false },
            onResultMessage = { message -> statusMessage = message }
        )
    }

    // Manage Categories is rendered inline as SettingsSubPage.Categories
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SettingsPageHeader(
    title: String,
    subtitle: String
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLargeEmphasized,
            color = colorScheme.onSurface
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AppearanceThemeSection(
    themeMode: UiThemeMode,
    onThemeModeSelected: (UiThemeMode) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeading(text = "Theme")
        ThemeModeSegmentedPill(
            themeMode = themeMode,
            onThemeModeSelected = onThemeModeSelected
        )
        val caption = when (themeMode) {
            UiThemeMode.LIGHT -> "Always use light theme"
            UiThemeMode.DARK -> "Always use dark theme"
            UiThemeMode.SYSTEM -> "Follow system dark mode"
        }
        Text(
            text = caption,
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp)
        )
    }
}

@Composable
private fun ThemeModeSegmentedPill(
    themeMode: UiThemeMode,
    onThemeModeSelected: (UiThemeMode) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val reducedMotion = rememberReducedMotionEnabled()
    val options = listOf(
        UiThemeMode.LIGHT to "Light",
        UiThemeMode.DARK to "Dark",
        UiThemeMode.SYSTEM to "Auto"
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = MindCoreShapeTokens.Pill,
        color = colorScheme.surfaceContainer,
        contentColor = colorScheme.onSurface,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEach { (mode, label) ->
                val selected = themeMode == mode
                val segmentInteraction = remember(mode) { MutableInteractionSource() }
                val segmentColor by animateColorAsState(
                    targetValue = if (selected) colorScheme.surfaceContainerHighest else Color.Transparent,
                    animationSpec = tween(durationMillis = MindCoreMotionTokens.motionMs(reducedMotion, 180)),
                    label = "theme_segment_color"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) colorScheme.onSurface else colorScheme.onSurfaceVariant,
                    animationSpec = tween(durationMillis = MindCoreMotionTokens.motionMs(reducedMotion, 180)),
                    label = "theme_segment_content"
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(MindCoreShapeTokens.Pill)
                        .background(segmentColor)
                        .selectable(
                            selected = selected,
                            interactionSource = segmentInteraction,
                            indication = ripple(bounded = true),
                            role = Role.RadioButton,
                            onClick = { onThemeModeSelected(mode) }
                        ),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selected) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Check,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        color = contentColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppearanceColorsSection(
    oledBlackEnabled: Boolean,
    onOledBlackChanged: (Boolean) -> Unit,
    dynamicThemeEnabled: Boolean,
    dynamicThemeAvailable: Boolean,
    onDynamicThemeChanged: (Boolean) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeading(text = "Colors")
        SettingsSectionContainer(
            containerColor = colorScheme.surfaceContainer,
            contentColor = colorScheme.onSurface
        ) {
            SettingsSwitchRow(
                label = "OLED black",
                subtitle = "Pure black background in dark mode",
                checked = oledBlackEnabled,
                leadingIcon = MindCoreIcons.DarkMode,
                contentColor = colorScheme.onSurface,
                onCheckedChange = onOledBlackChanged
            )
            SettingsCardDivider(color = colorScheme.outlineVariant.copy(alpha = 0.45f))
            SettingsSwitchRow(
                label = "Material You",
                subtitle = if (dynamicThemeAvailable) {
                    "Use wallpaper-based dynamic colors"
                } else {
                    "Requires Android 12 or newer"
                },
                checked = dynamicThemeEnabled,
                enabled = dynamicThemeAvailable,
                leadingIcon = MindCoreIcons.Palette,
                contentColor = colorScheme.onSurface,
                onCheckedChange = onDynamicThemeChanged
            )
        }
    }
}

@Composable
private fun AppearanceCollectionsSection(
    autoGroupCollections: Boolean,
    onAutoGroupCollectionsChanged: (Boolean) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeading(text = "Collections")
        SettingsSectionContainer(
            containerColor = colorScheme.surfaceContainer,
            contentColor = colorScheme.onSurface
        ) {
            SettingsSwitchRow(
                label = "Auto-group Collections",
                subtitle = "Organize related memories automatically",
                checked = autoGroupCollections,
                leadingIcon = MindCoreIcons.Workspaces,
                contentColor = colorScheme.onSurface,
                onCheckedChange = onAutoGroupCollectionsChanged
            )
        }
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
        containerColor = colorScheme.surfaceContainer,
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
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    ),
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
        containerColor = colorScheme.surfaceContainer,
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
    val reducedMotion = rememberReducedMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val cardShape = RoundedCornerShape(22.dp)
    val iconShape = RoundedCornerShape(20.dp)

    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            colorScheme.surfaceContainer
        },
        animationSpec = tween(durationMillis = MindCoreMotionTokens.motionMs(reducedMotion, 180)),
        label = "app_icon_tile_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            colorScheme.primary
        } else {
            colorScheme.outlineVariant.copy(alpha = 0.55f)
        },
        animationSpec = tween(durationMillis = MindCoreMotionTokens.motionMs(reducedMotion, 180)),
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
private fun AiProcessingModeSection(
    mode: AiProcessingMode,
    onModeSelected: (AiProcessingMode) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionHeading(text = "Processing Mode")
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            AiProcessingMode.entries.forEachIndexed { index, option ->
                val selected = mode == option
                SegmentedButton(
                    selected = selected,
                    onClick = { onModeSelected(option) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = AiProcessingMode.entries.size
                    ),
                    icon = {
                        if (selected) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    },
                    label = {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MindCoreIcon(
                imageVector = MindCoreIcons.Info,
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = mode.caption,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AiOverviewCard(
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MindCoreShapeTokens.SectionContainer,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content
        )
    }
}

@Composable
private fun CloudProviderOverviewCard(
    endpointName: String,
    hasApiKey: Boolean,
    selectedCloudModelLabel: String,
    cloudModelsCount: Int,
    cloudFetchStatus: CloudModelFetchStatus,
    onEndpointClick: () -> Unit,
    onCloudModelClick: () -> Unit,
    onRefreshClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val endpointSubtitle = buildString {
        append(endpointName.trim().ifBlank { "Not configured" })
        if (hasApiKey) append(" · Keystore encrypted")
    }
    val modelSubtitle = when (cloudFetchStatus) {
        is CloudModelFetchStatus.Loading -> "Fetching available models…"
        is CloudModelFetchStatus.Error -> cloudFetchStatus.message
        is CloudModelFetchStatus.Success -> selectedCloudModelLabel.ifBlank {
            "${cloudFetchStatus.count} models loaded"
        }
        is CloudModelFetchStatus.Idle -> selectedCloudModelLabel.ifBlank {
            if (cloudModelsCount > 0) "$cloudModelsCount models loaded"
            else "No models loaded · Tap refresh"
        }
    }

    AiOverviewCard {
        AiOverviewNavRow(
            title = "Endpoint & API Key",
            subtitle = endpointSubtitle,
            leadingIcon = MindCoreIcons.AutoAwesome,
            onClick = onEndpointClick
        )

        SettingsCardDivider()

        val isLoading = cloudFetchStatus is CloudModelFetchStatus.Loading
        AiOverviewNavRow(
            title = "Cloud Model",
            subtitle = modelSubtitle,
            subtitleColor = if (cloudFetchStatus is CloudModelFetchStatus.Error) {
                colorScheme.error
            } else {
                colorScheme.onSurfaceVariant
            },
            leadingIcon = MindCoreIcons.Cloud,
            onClick = onCloudModelClick,
            trailingContent = {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.secondaryContainer,
                    contentColor = colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !isLoading, onClick = onRefreshClick)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colorScheme.onSecondaryContainer
                            )
                        } else {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.Refresh,
                                contentDescription = "Refresh cloud models",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun OnDeviceStackOverviewCard(
    selectedLlm: LocalModelSpec,
    isSelectedLlmDownloaded: Boolean,
    selectedOcr: LocalModelSpec,
    selectedAsrLanguageLabel: String,
    backendPreference: LocalBackendPreference,
    modelsStoragePath: String,
    loadedModelIdFlow: StateFlow<String?>,
    isModelLoadingFlow: StateFlow<Boolean>,
    onSummarizerClick: () -> Unit,
    onLoadModel: () -> Unit,
    onUnloadModel: () -> Unit,
    onOcrAsrClick: () -> Unit,
    onEngineStorageClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val reducedMotion = rememberReducedMotionEnabled()
    val loadedModelId by loadedModelIdFlow.collectAsState()
    val isModelLoading by isModelLoadingFlow.collectAsState()
    val isLoaded = !loadedModelId.isNullOrBlank() && loadedModelId == selectedLlm.id

    val llmSize = LocalModelSupport.formatBytes(selectedLlm.totalDownloadBytes)
        .replace(" MiB", " MB")
        .replace(" GiB", " GB")
    val llmStatus = when {
        isModelLoading -> "Loading…"
        isLoaded -> "Loaded"
        isSelectedLlmDownloaded -> "Ready"
        else -> "Not downloaded"
    }
    val ocrShort = selectedOcr.displayName
        .replace(" (Built-In)", "")
        .trim()
    val asrShort = when {
        selectedAsrLanguageLabel.equals("Auto-LID", ignoreCase = true) -> "TinyASR Auto"
        else -> "TinyASR $selectedAsrLanguageLabel"
    }
    val shortPath = modelsStoragePath
        .replace("/storage/emulated/0", "")
        .ifBlank { "/MindCore/models" }

    AiOverviewCard {
        AiOverviewNavRow(
            title = "Summarizer LLM",
            subtitle = "${selectedLlm.displayName} · $llmSize · $llmStatus",
            leadingIcon = MindCoreIcons.Memory,
            onClick = onSummarizerClick,
            trailingContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val toggleBg by animateColorAsState(
                        targetValue = if (isLoaded) colorScheme.tertiaryContainer else colorScheme.primary,
                        animationSpec = tween(durationMillis = MindCoreMotionTokens.motionMs(reducedMotion, 180)),
                        label = "llm_quick_load_bg"
                    )
                    val toggleFg = if (isLoaded) {
                        colorScheme.onTertiaryContainer
                    } else {
                        colorScheme.onPrimary
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (isSelectedLlmDownloaded || isLoaded) toggleBg else colorScheme.surfaceContainerHighest,
                        contentColor = if (isSelectedLlmDownloaded || isLoaded) toggleFg else colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .height(34.dp)
                            .clip(CircleShape)
                            .clickable(
                                enabled = !isModelLoading && (isSelectedLlmDownloaded || isLoaded),
                                onClick = {
                                    if (isLoaded) onUnloadModel() else onLoadModel()
                                }
                            )
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isModelLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = toggleFg
                                )
                            } else {
                                Text(
                                    text = if (isLoaded) "Unload" else "Load",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    MindCoreIcon(
                        imageVector = MindCoreIcons.ChevronRight,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        )

        SettingsCardDivider()

        AiOverviewNavRow(
            title = "OCR & Voice ASR",
            subtitle = "$ocrShort · $asrShort",
            leadingIcon = MindCoreIcons.GraphicEq,
            onClick = onOcrAsrClick
        )

        SettingsCardDivider()

        AiOverviewNavRow(
            title = "Engine & Storage",
            subtitle = "Backend: ${backendPreference.label} · $shortPath",
            leadingIcon = MindCoreIcons.Tune,
            onClick = onEngineStorageClick
        )
    }
}

@Composable
private fun AiOverviewNavRow(
    title: String,
    subtitle: String,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MindCoreShapeTokens.Box)
            .expressivePressScale(interactionSource, pressedScale = 0.99f)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = colorScheme.secondaryContainer.copy(alpha = 0.72f),
            contentColor = colorScheme.primary,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                MindCoreIcon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                ),
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (trailingContent != null) {
            trailingContent()
        } else {
            MindCoreIcon(
                imageVector = MindCoreIcons.ChevronRight,
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun CloudProviderConfigSection(
    endpointName: String,
    baseUrl: String,
    apiKey: String,
    apiKeyVisible: Boolean,
    onToggleApiKeyVisibility: () -> Unit,
    onEndpointNameChange: (String) -> Unit,
    onBaseUrlChange: (String) -> Unit,
    onApiKeyChange: (String) -> Unit,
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
    val reducedMotion = rememberReducedMotionEnabled()
    var customSelected by remember { mutableStateOf(false) }

    val activePreset = remember(endpointName, baseUrl, customSelected) {
        when {
            customSelected -> CloudProviderPreset.CUSTOM
            baseUrl.contains("generativelanguage.googleapis.com", ignoreCase = true) ||
                endpointName.equals("gemini", ignoreCase = true) -> CloudProviderPreset.GEMINI
            baseUrl.contains("openrouter.ai", ignoreCase = true) ||
                endpointName.equals("openrouter", ignoreCase = true) -> CloudProviderPreset.OPENROUTER
            else -> CloudProviderPreset.CUSTOM
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CloudProviderPreset.entries.forEach { preset ->
                val selected = activePreset == preset
                Surface(
                    shape = MindCoreShapeTokens.Pill,
                    color = if (selected) colorScheme.primary else colorScheme.surfaceContainerLowest,
                    contentColor = if (selected) colorScheme.onPrimary else colorScheme.onSurface,
                    border = if (selected) null else BorderStroke(1.dp, colorScheme.outlineVariant),
                    modifier = Modifier
                        .height(40.dp)
                        .clip(MindCoreShapeTokens.Pill)
                        .clickable {
                            if (preset == CloudProviderPreset.CUSTOM) {
                                customSelected = true
                            } else {
                                customSelected = false
                                onEndpointNameChange(preset.defaultEndpointName)
                                onBaseUrlChange(preset.defaultBaseUrl)
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (selected) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = colorScheme.onPrimary
                            )
                        }
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MindCoreShapeTokens.SectionContainer,
            color = colorScheme.surfaceContainer,
            contentColor = colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AnimatedVisibility(
                    visible = activePreset == CloudProviderPreset.CUSTOM,
                    enter = if (reducedMotion) {
                        EnterTransition.None
                    } else {
                        fadeIn() + expandVertically()
                    },
                    exit = if (reducedMotion) {
                        ExitTransition.None
                    } else {
                        fadeOut() + shrinkVertically()
                    }
                ) {
                    OutlinedTextField(
                        value = endpointName,
                        onValueChange = onEndpointNameChange,
                        label = { Text("Endpoint name") },
                        placeholder = { Text("Custom Proxy") },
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
                }

                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = {
                        customSelected = false
                        onBaseUrlChange(it)
                    },
                    label = { Text("Base URL") },
                    placeholder = { Text(CloudProviderPreset.GEMINI.defaultBaseUrl) },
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

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = onApiKeyChange,
                        label = { Text("API Key") },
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
                                    contentDescription = if (apiKeyVisible) "Hide API key" else "Show API key"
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

                    Row(
                        modifier = Modifier.padding(start = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Lock,
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Encrypted with Android Keystore",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }

                PickerOutlinedField(
                    label = "Model",
                    value = selectedCloudModelLabel.ifBlank {
                        if (!hasCloudModels) "No models loaded" else "Choose a model"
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
                        .height(52.dp)
                        .expressivePressScale(refreshInteraction, enabled = !isFetching)
                ) {
                    if (isFetching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colorScheme.onPrimary
                        )
                    } else {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Refresh Model",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }

                when (cloudFetchStatus) {
                    is CloudModelFetchStatus.Loading -> {
                        Text(
                            text = "Fetching available models…",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                    is CloudModelFetchStatus.Success -> {
                        Text(
                            text = "${cloudFetchStatus.count} models loaded from endpoint.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.primary,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                    is CloudModelFetchStatus.Error -> {
                        Text(
                            text = cloudFetchStatus.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.error,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                    is CloudModelFetchStatus.Idle -> Unit
                }
            }
        }
    }
}

@Composable
private fun SummarizerSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String = "Search models…"
) {
    val colorScheme = MaterialTheme.colorScheme
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder) },
        leadingIcon = {
            MindCoreIcon(
                imageVector = MindCoreIcons.Search,
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant
            )
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    MindCoreIcon(
                        imageVector = MindCoreIcons.Close,
                        contentDescription = "Clear search"
                    )
                }
            }
        } else null,
        singleLine = true,
        shape = MindCoreShapeTokens.Pill,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colorScheme.surfaceContainerLowest,
            unfocusedContainerColor = colorScheme.surfaceContainerLowest,
            focusedBorderColor = colorScheme.primary,
            unfocusedBorderColor = colorScheme.outlineVariant.copy(alpha = 0.7f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
    )
}

@Composable
private fun SummarizerTierFilterRow(
    activeTier: LocalModelTier?,
    onTierSelected: (LocalModelTier?) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val items = listOf(
        null to "All",
        LocalModelTier.LITE to "Lite 4 GB",
        LocalModelTier.STANDARD to "Standard 8 GB",
        LocalModelTier.ADVANCED to "12 GB+"
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { (tier, label) ->
            val selected = activeTier == tier
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selected) colorScheme.primary else colorScheme.surfaceContainerLowest,
                contentColor = if (selected) colorScheme.onPrimary else colorScheme.onSurface,
                border = if (selected) null else BorderStroke(1.dp, colorScheme.outlineVariant),
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onTierSelected(tier) }
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun HuggingFaceTokenCard(
    hfToken: String,
    hfTokenVisible: Boolean,
    onHfTokenChange: (String) -> Unit,
    onToggleVisibility: () -> Unit,
    onOpenGuide: () -> Unit,
    onFieldFocusChanged: (String, Boolean) -> Unit,
    fieldColors: TextFieldColors,
    fieldShape: Shape
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MindCoreShapeTokens.Card,
        color = colorScheme.surfaceContainer,
        contentColor = colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = hfToken,
                onValueChange = onHfTokenChange,
                label = {
                    Text(
                        text = "HF Token (optional)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                placeholder = { Text("Paste token for gated models…") },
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
                    IconButton(onClick = onToggleVisibility) {
                        MindCoreIcon(
                            imageVector = if (hfTokenVisible) {
                                MindCoreIcons.VisibilityOff
                            } else {
                                MindCoreIcons.Visibility
                            },
                            contentDescription = if (hfTokenVisible) "Hide token" else "Show token"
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

            Column(
                modifier = Modifier.padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Needed for gated models like Gemma 3 1B IT (Keystore encrypted).",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
                Text(
                    text = "How to get a token on GitHub ↗",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline
                    ),
                    color = colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onOpenGuide)
                        .padding(vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun SummarizerModelsListSection(
    models: List<LocalModelSpec>,
    query: String,
    activeTier: LocalModelTier?,
    selectedModelId: String,
    downloadedModelIds: Set<String>,
    tierCompatibility: Map<LocalModelTier, TierCompatibility>,
    deviceRamGb: Double,
    downloadStateFlow: StateFlow<LocalModelDownloadState>,
    onSelectModel: (LocalModelSpec) -> Unit,
    onDownloadModel: (LocalModelSpec) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDeleteModel: (LocalModelSpec) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val dlState by downloadStateFlow.collectAsState()
    val needle = remember(query) { query.trim().lowercase() }
    val recTier = remember(deviceRamGb) { LocalModelSupport.recommendedTier(deviceRamGb) }

    val tierOrder = listOf(
        LocalModelTier.LITE to "Lite · 4 GB RAM",
        LocalModelTier.STANDARD to "Standard · 8 GB RAM",
        LocalModelTier.ADVANCED to "Advanced · 12 GB+ RAM"
    )

    val visibleGroups = remember(models, needle, activeTier) {
        tierOrder.mapNotNull { (tier, title) ->
            if (activeTier != null && activeTier != tier) return@mapNotNull null
            val matching = models.filter { spec ->
                spec.tier == tier && (
                    needle.isEmpty() ||
                        spec.displayName.lowercase().contains(needle) ||
                        spec.description.lowercase().contains(needle) ||
                        spec.filename.lowercase().contains(needle) ||
                        spec.chips.any { it.lowercase().contains(needle) }
                    )
            }
            if (matching.isEmpty()) null else Triple(tier, title, matching)
        }
    }

    if (visibleGroups.isEmpty()) {
        EmptyStateCard(
            icon = MindCoreIcons.Search,
            title = "No matching models",
            subtitle = "Try clearing the search query or tier filter."
        )
        return
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        visibleGroups.forEach { (tier, title, specs) ->
            val compatibility = tierCompatibility[tier]
                ?: LocalModelSupport.tierCompatibility(tier, deviceRamGb)
            val isTierLocked = compatibility == TierCompatibility.LOCKED
            val badgeLabel = when {
                tier == recTier -> "Recommended"
                tier == LocalModelTier.LITE -> "4 GB RAM"
                tier == LocalModelTier.STANDARD -> "8 GB+ RAM"
                else -> "12 GB+ RAM"
            }
            val badgeBg = if (tier == recTier) {
                colorScheme.secondaryContainer
            } else {
                colorScheme.surfaceContainerHigh
            }
            val badgeFg = if (tier == recTier) {
                colorScheme.onSecondaryContainer
            } else {
                colorScheme.onSurfaceVariant
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (isTierLocked) colorScheme.onSurfaceVariant else colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = MindCoreShapeTokens.Pill,
                        color = badgeBg,
                        contentColor = badgeFg
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            maxLines = 1
                        )
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MindCoreShapeTokens.Card,
                    color = colorScheme.surfaceContainer,
                    contentColor = colorScheme.onSurface
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        specs.forEachIndexed { index, spec ->
                            val isSelected = spec.id == selectedModelId
                            val isDownloaded = spec.id in downloadedModelIds
                            val isLocked = isTierLocked && !isDownloaded
                            val activeDl = when (val s = dlState) {
                                is LocalModelDownloadState.Connecting -> if (s.modelId == spec.id) s else null
                                is LocalModelDownloadState.Downloading -> if (s.modelId == spec.id) s else null
                                else -> null
                            }
                            val dlError = (dlState as? LocalModelDownloadState.Error)?.takeIf { it.modelId == spec.id }
                            val anyBusy = dlState is LocalModelDownloadState.Connecting ||
                                dlState is LocalModelDownloadState.Downloading

                            if (index > 0) {
                                HorizontalDivider(
                                    color = colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    thickness = 1.dp
                                )
                            }

                            SummarizerModelRow(
                                spec = spec,
                                isSelected = isSelected,
                                isDownloaded = isDownloaded,
                                isLocked = isLocked,
                                activeDownload = activeDl,
                                downloadError = dlError?.message,
                                otherDownloadBusy = anyBusy && activeDl == null,
                                onSelect = { onSelectModel(spec) },
                                onDownload = { onDownloadModel(spec) },
                                onCancel = { onCancelDownload(spec.id) },
                                onDelete = { onDeleteModel(spec) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummarizerModelRow(
    spec: LocalModelSpec,
    isSelected: Boolean,
    isDownloaded: Boolean,
    isLocked: Boolean,
    activeDownload: LocalModelDownloadState?,
    downloadError: String?,
    otherDownloadBusy: Boolean,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val rowBg = if (isSelected) colorScheme.primaryContainer.copy(alpha = 0.55f) else Color.Transparent

    val capabilityLabel = remember(spec) {
        when {
            spec.isGemma4 -> "Omnimodal"
            spec.isMultimodal -> "Vision + Text"
            spec.isThinkingModel -> "Text-only · Reasoning"
            else -> "Text-only"
        }
    }
    val sizeLabel = remember(spec) {
        LocalModelSupport.formatBytes(spec.totalDownloadBytes)
            .replace(" MiB", " MB")
            .replace(" GiB", " GB")
    }
    val subtitle = remember(capabilityLabel, sizeLabel, spec.requiresHfToken, isDownloaded, isSelected) {
        buildString {
            append(capabilityLabel)
            append(" · ")
            append(sizeLabel)
            if (spec.requiresHfToken) append(" · HF Token")
            if (isDownloaded && !isSelected) append(" · Downloaded")
        }
    }

    val rowModifier = Modifier
        .fillMaxWidth()
        .alpha(if (isLocked) 0.65f else 1f)
        .background(rowBg)
        .clickable(enabled = !isLocked, onClick = onSelect)
        .padding(horizontal = 16.dp, vertical = 14.dp)

    Column(
        modifier = rowModifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = spec.displayName,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        ),
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isSelected) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Check,
                            contentDescription = "Selected",
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    } else if (spec.isDefault) {
                        Surface(
                            shape = MindCoreShapeTokens.Pill,
                            color = colorScheme.secondaryContainer,
                            contentColor = colorScheme.onSecondaryContainer
                        ) {
                            Text(
                                text = "Default",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                maxLines = 1
                            )
                        }
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Trailing controls
            when {
                activeDownload != null -> {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHighest,
                        contentColor = colorScheme.onSurface,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onCancel)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.Close,
                                contentDescription = "Cancel download",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                isDownloaded -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isSelected) {
                            Surface(
                                shape = MindCoreShapeTokens.Pill,
                                color = colorScheme.surfaceContainerLowest,
                                contentColor = colorScheme.primary
                            ) {
                                Text(
                                    text = "Ready",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    maxLines = 1
                                )
                            }
                        }
                        IconButton(onClick = onDelete) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.Delete,
                                contentDescription = "Delete ${spec.displayName}",
                                tint = colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                isLocked -> {
                    MindCoreIcon(
                        imageVector = MindCoreIcons.Lock,
                        contentDescription = "Locked",
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                else -> {
                    Surface(
                        shape = CircleShape,
                        color = Color.Transparent,
                        contentColor = if (otherDownloadBusy) colorScheme.onSurfaceVariant.copy(alpha = 0.4f) else colorScheme.primary,
                        border = BorderStroke(
                            1.dp,
                            if (otherDownloadBusy) colorScheme.outlineVariant.copy(alpha = 0.4f) else colorScheme.primary.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !otherDownloadBusy, onClick = onDownload)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.Download,
                                contentDescription = "Download ${spec.displayName}",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        if (activeDownload is LocalModelDownloadState.Connecting) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = "Connecting to Hugging Face…",
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.primary
            )
        } else if (activeDownload is LocalModelDownloadState.Downloading) {
            val ratio = if (activeDownload.totalBytes > 0L) {
                (activeDownload.downloadedBytes.toFloat() / activeDownload.totalBytes.toFloat()).coerceIn(0f, 1f)
            } else 0f
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "${LocalModelSupport.formatBytes(activeDownload.downloadedBytes)} / ${LocalModelSupport.formatBytes(activeDownload.totalBytes)} (${(ratio * 100).toInt()}%)",
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.primary
            )
        } else if (!downloadError.isNullOrBlank()) {
            Text(
                text = downloadError,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.error
            )
        }
    }
}

@Composable
private fun OcrAsrSegmentedTabs(
    activeTab: OcrAsrTab,
    onTabSelected: (OcrAsrTab) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val tabs = remember { OcrAsrTab.entries }
    val selectedIndex = tabs.indexOf(activeTab).coerceAtLeast(0)
    val reducedMotion = rememberReducedMotionEnabled()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = MindCoreShapeTokens.Pill,
        color = colorScheme.secondaryContainer.copy(alpha = 0.6f),
        contentColor = colorScheme.onSecondaryContainer
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        ) {
            val segmentWidth = maxWidth / tabs.size
            val targetOffsetX = segmentWidth * selectedIndex
            val indicatorOffsetX by animateDpAsState(
                targetValue = targetOffsetX,
                animationSpec = if (reducedMotion) {
                    tween(durationMillis = 0)
                } else {
                    MindCoreMotionTokens.BouncyPill
                },
                label = "ocr_asr_tab_indicator_offset"
            )
            val isSliding = abs((indicatorOffsetX - targetOffsetX).value) > 1.5f
            val indicatorScaleX by animateFloatAsState(
                targetValue = if (isSliding && !reducedMotion) 1.12f else 1f,
                animationSpec = if (reducedMotion) {
                    tween(durationMillis = 0)
                } else {
                    MindCoreMotionTokens.expressiveBounceFloat()
                },
                label = "ocr_asr_tab_indicator_stretch"
            )

            // Single continuous sliding pill indicator with M3 Expressive spring physics.
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffsetX)
                    .size(width = segmentWidth, height = maxHeight)
                    .graphicsLayer { scaleX = indicatorScaleX }
                    .clip(MindCoreShapeTokens.Pill)
                    .background(colorScheme.primary)
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val selected = activeTab == tab
                    val interactionSource = remember(tab) { MutableInteractionSource() }
                    val fg by animateColorAsState(
                        targetValue = if (selected) colorScheme.onPrimary else colorScheme.onSurface,
                        animationSpec = tween(
                            durationMillis = MindCoreMotionTokens.motionMs(
                                reducedMotion,
                                MindCoreMotionTokens.FadeDurationMs
                            )
                        ),
                        label = "ocr_asr_tab_fg_${tab.name}"
                    )
                    val contentScale by animateFloatAsState(
                        targetValue = if (selected && !reducedMotion) 1.06f else 1f,
                        animationSpec = if (reducedMotion) {
                            tween(durationMillis = 0)
                        } else {
                            MindCoreMotionTokens.expressiveBounceFloat()
                        },
                        label = "ocr_asr_tab_scale_${tab.name}"
                    )
                    val checkDuration = MindCoreMotionTokens.motionMs(reducedMotion, 160)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(MindCoreShapeTokens.Pill)
                            .expressivePressScale(interactionSource, pressedScale = 0.94f)
                            .selectable(
                                selected = selected,
                                interactionSource = interactionSource,
                                indication = ripple(bounded = true),
                                role = Role.Tab,
                                onClick = { onTabSelected(tab) }
                            ),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.graphicsLayer {
                                scaleX = contentScale
                                scaleY = contentScale
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AnimatedVisibility(
                                visible = selected,
                                enter = fadeIn(tween(checkDuration)) +
                                    expandHorizontally(tween(checkDuration)),
                                exit = fadeOut(tween(checkDuration)) +
                                    shrinkHorizontally(tween(checkDuration))
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    MindCoreIcon(
                                        imageVector = MindCoreIcons.Check,
                                        contentDescription = null,
                                        tint = fg,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                            }
                            MindCoreIcon(
                                imageVector = if (tab == OcrAsrTab.OCR) MindCoreIcons.Image else MindCoreIcons.Mic,
                                contentDescription = null,
                                tint = fg,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = fg,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OcrEngineTabSection(
    models: List<LocalModelSpec>,
    selectedModelId: String,
    downloadedModelIds: Set<String>,
    deviceRamGb: Double,
    downloadStateFlow: StateFlow<LocalModelDownloadState>,
    onSelectModel: (LocalModelSpec) -> Unit,
    onDownloadModel: (LocalModelSpec) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDeleteModel: (LocalModelSpec) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val dlState by downloadStateFlow.collectAsState()
    val anyBusy = dlState is LocalModelDownloadState.Connecting ||
        dlState is LocalModelDownloadState.Downloading

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MindCoreShapeTokens.Card,
            color = colorScheme.surfaceContainer,
            contentColor = colorScheme.onSurface
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                models.forEachIndexed { index, spec ->
                    val isSelected = spec.id == selectedModelId
                    val isDownloaded = spec.isBuiltIn || spec.id in downloadedModelIds
                    val isLocked = !spec.isBuiltIn &&
                        spec.isMultimodal &&
                        deviceRamGb > 0.0 &&
                        deviceRamGb < spec.recommendedMinRamGb - 0.5
                    val activeDl = when (val s = dlState) {
                        is LocalModelDownloadState.Connecting -> if (s.modelId == spec.id) s else null
                        is LocalModelDownloadState.Downloading -> if (s.modelId == spec.id) s else null
                        else -> null
                    }
                    val dlError = (dlState as? LocalModelDownloadState.Error)?.takeIf { it.modelId == spec.id }

                    if (index > 0) {
                        HorizontalDivider(
                            color = colorScheme.outlineVariant.copy(alpha = 0.45f),
                            thickness = 1.dp
                        )
                    }

                    val rowBg = if (isSelected) {
                        colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        Color.Transparent
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (isLocked && !isDownloaded) 0.65f else 1f)
                            .background(rowBg)
                            .clickable(enabled = !isLocked || isDownloaded) { onSelectModel(spec) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MindCoreIcon(
                                imageVector = if (isSelected) {
                                    MindCoreIcons.CheckCircle
                                } else {
                                    MindCoreIcons.RadioButtonUnchecked
                                },
                                contentDescription = if (isSelected) "Selected" else null,
                                tint = if (isSelected) colorScheme.primary else colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = spec.displayName,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp
                                        ),
                                        color = colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (spec.isDefault) {
                                        Surface(
                                            shape = MindCoreShapeTokens.Pill,
                                            color = colorScheme.secondaryContainer,
                                            contentColor = colorScheme.onSecondaryContainer
                                        ) {
                                            Text(
                                                text = "Default",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = buildString {
                                        append(spec.description.ifBlank { "On-device OCR engine" })
                                        if (!spec.isBuiltIn) {
                                            append(" · ")
                                            append(
                                                LocalModelSupport.formatBytes(spec.totalDownloadBytes)
                                                    .replace(" MiB", " MB")
                                            )
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            when {
                                activeDl != null -> {
                                    CircularActionIconButton(
                                        icon = MindCoreIcons.Close,
                                        contentDescription = "Cancel download",
                                        containerColor = colorScheme.surfaceContainerHighest,
                                        contentColor = colorScheme.onSurface,
                                        onClick = { onCancelDownload(spec.id) }
                                    )
                                }
                                isDownloaded -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Surface(
                                            shape = MindCoreShapeTokens.Pill,
                                            color = if (isSelected) {
                                                colorScheme.surfaceContainerLowest
                                            } else {
                                                colorScheme.secondaryContainer
                                            },
                                            contentColor = if (isSelected) {
                                                colorScheme.primary
                                            } else {
                                                colorScheme.onSecondaryContainer
                                            }
                                        ) {
                                            Text(
                                                text = "Ready",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                maxLines = 1
                                            )
                                        }
                                        if (!spec.isBuiltIn) {
                                            IconButton(onClick = { onDeleteModel(spec) }) {
                                                MindCoreIcon(
                                                    imageVector = MindCoreIcons.Delete,
                                                    contentDescription = "Delete ${spec.displayName}",
                                                    tint = colorScheme.error,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                isLocked -> {
                                    MindCoreIcon(
                                        imageVector = MindCoreIcons.Lock,
                                        contentDescription = "Requires more RAM",
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                else -> {
                                    CircularActionIconButton(
                                        icon = MindCoreIcons.Download,
                                        contentDescription = "Download ${spec.displayName}",
                                        containerColor = colorScheme.secondaryContainer.copy(alpha = 0.75f),
                                        contentColor = if (anyBusy) {
                                            colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                        } else {
                                            colorScheme.primary
                                        },
                                        enabled = !anyBusy,
                                        onClick = { onDownloadModel(spec) }
                                    )
                                }
                            }
                        }

                        InlineDownloadStatus(activeDl = activeDl, errorMessage = dlError?.message)
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MindCoreIcon(
                imageVector = MindCoreIcons.Info,
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Extracts text from screenshots before local or cloud summarization.",
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceAsrTabSection(
    models: List<LocalModelSpec>,
    query: String,
    selectedModelId: String,
    selectedLanguageCode: String,
    selectedLanguageLabel: String,
    downloadedModelIds: Set<String>,
    downloadStateFlow: StateFlow<LocalModelDownloadState>,
    onSelectModelAndLanguage: (LocalModelSpec, String) -> Unit,
    onDownloadModel: (LocalModelSpec) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDeleteModel: (LocalModelSpec) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val dlState by downloadStateFlow.collectAsState()
    val anyBusy = dlState is LocalModelDownloadState.Connecting ||
        dlState is LocalModelDownloadState.Downloading
    val needle = remember(query) { query.trim().lowercase() }

    val activeSpec = remember(models, selectedModelId) {
        models.firstOrNull { it.id == selectedModelId } ?: models.first()
    }
    val activeDownloaded = activeSpec.id in downloadedModelIds

    val availablePacks = remember(models, selectedModelId, needle) {
        models.filter { spec ->
            if (needle.isEmpty() && spec.id == selectedModelId) return@filter false
            if (needle.isEmpty()) return@filter true
            spec.displayName.lowercase().contains(needle) ||
                spec.id.lowercase().contains(needle) ||
                spec.supportedLanguages.any { it.lowercase().contains(needle) } ||
                spec.supportedLanguageCodes.any { it.lowercase().contains(needle) }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (needle.isEmpty()) {
            SectionHeading(text = "Active on Device")

            val activeDl = when (val s = dlState) {
                is LocalModelDownloadState.Connecting -> if (s.modelId == activeSpec.id) s else null
                is LocalModelDownloadState.Downloading -> if (s.modelId == activeSpec.id) s else null
                else -> null
            }
            val activeErr = (dlState as? LocalModelDownloadState.Error)?.takeIf { it.modelId == activeSpec.id }
            val packSlug = activeSpec.id.removePrefix("tinyasr-")

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MindCoreShapeTokens.Card,
                color = colorScheme.primaryContainer.copy(alpha = 0.5f),
                contentColor = colorScheme.onSurface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.CheckCircle,
                            contentDescription = "Active",
                            tint = colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "$selectedLanguageLabel · $packSlug",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp
                                ),
                                color = colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "TinyASR by Telegram, fully local.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        when {
                            activeDl != null -> {
                                CircularActionIconButton(
                                    icon = MindCoreIcons.Close,
                                    contentDescription = "Cancel download",
                                    containerColor = colorScheme.surfaceContainerHighest,
                                    contentColor = colorScheme.onSurface,
                                    onClick = { onCancelDownload(activeSpec.id) }
                                )
                            }
                            activeDownloaded -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Surface(
                                        shape = MindCoreShapeTokens.Pill,
                                        color = colorScheme.surfaceContainerLowest,
                                        contentColor = colorScheme.primary
                                    ) {
                                        Text(
                                            text = "Ready",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            maxLines = 1
                                        )
                                    }
                                    IconButton(onClick = { onDeleteModel(activeSpec) }) {
                                        MindCoreIcon(
                                            imageVector = MindCoreIcons.Delete,
                                            contentDescription = "Delete ${activeSpec.displayName}",
                                            tint = colorScheme.error,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                            else -> {
                                CircularActionIconButton(
                                    icon = MindCoreIcons.Download,
                                    contentDescription = "Download ${activeSpec.displayName}",
                                    containerColor = colorScheme.surfaceContainerLowest,
                                    contentColor = if (anyBusy) {
                                        colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                    } else {
                                        colorScheme.primary
                                    },
                                    enabled = !anyBusy,
                                    onClick = { onDownloadModel(activeSpec) }
                                )
                            }
                        }
                    }

                    if (activeSpec.supportedLanguageCodes.size > 1) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val isAuto = selectedLanguageCode.equals(
                                LocalModelCatalog.ASR_LANGUAGE_AUTO,
                                ignoreCase = true
                            )
                            AsrInlineLangChip(
                                label = "Auto-LID",
                                selected = isAuto,
                                onClick = {
                                    onSelectModelAndLanguage(activeSpec, LocalModelCatalog.ASR_LANGUAGE_AUTO)
                                }
                            )
                            activeSpec.supportedLanguageCodes.forEachIndexed { idx, code ->
                                val langName = activeSpec.supportedLanguages.getOrElse(idx) { code }
                                AsrInlineLangChip(
                                    label = langName,
                                    selected = selectedLanguageCode.equals(code, ignoreCase = true),
                                    onClick = { onSelectModelAndLanguage(activeSpec, code) }
                                )
                            }
                        }
                    }

                    InlineDownloadStatus(activeDl = activeDl, errorMessage = activeErr?.message)
                }
            }
        }

        SectionHeading(
            text = if (needle.isEmpty()) "Available Language Packs" else "Matching Language Packs"
        )

        if (availablePacks.isEmpty()) {
            EmptyStateCard(
                icon = MindCoreIcons.Search,
                title = "No matching languages or packs",
                subtitle = "Try searching another language name or code."
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MindCoreShapeTokens.Card,
                color = colorScheme.surfaceContainer,
                contentColor = colorScheme.onSurface
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    availablePacks.forEachIndexed { index, spec ->
                        val isSelected = spec.id == selectedModelId
                        val isDownloaded = spec.id in downloadedModelIds
                        val packSlug = spec.id.removePrefix("tinyasr-")
                        val packTitle = remember(spec.displayName, packSlug) {
                            val clean = spec.displayName.removePrefix("TinyASR · ")
                            if (clean.length <= 22) "$clean · $packSlug" else clean
                        }
                        val sizeLabel = LocalModelSupport.formatBytes(spec.sizeBytes)
                            .replace(" MiB", " MB")
                        val activeDl = when (val s = dlState) {
                            is LocalModelDownloadState.Connecting -> if (s.modelId == spec.id) s else null
                            is LocalModelDownloadState.Downloading -> if (s.modelId == spec.id) s else null
                            else -> null
                        }
                        val dlError = (dlState as? LocalModelDownloadState.Error)?.takeIf { it.modelId == spec.id }

                        if (index > 0) {
                            HorizontalDivider(
                                color = colorScheme.outlineVariant.copy(alpha = 0.45f),
                                thickness = 1.dp
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isSelected) colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    val defaultCode = if (spec.supportedLanguageCodes.size == 1) {
                                        spec.supportedLanguageCodes.first()
                                    } else {
                                        LocalModelCatalog.ASR_LANGUAGE_AUTO
                                    }
                                    onSelectModelAndLanguage(spec, defaultCode)
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = packTitle,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp
                                        ),
                                        color = colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${spec.supportedLanguages.joinToString(", ")} · $sizeLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                when {
                                    activeDl != null -> {
                                        CircularActionIconButton(
                                            icon = MindCoreIcons.Close,
                                            contentDescription = "Cancel download",
                                            containerColor = colorScheme.surfaceContainerHighest,
                                            contentColor = colorScheme.onSurface,
                                            onClick = { onCancelDownload(spec.id) }
                                        )
                                    }
                                    isDownloaded -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Surface(
                                                shape = MindCoreShapeTokens.Pill,
                                                color = colorScheme.secondaryContainer,
                                                contentColor = colorScheme.onSecondaryContainer
                                            ) {
                                                Text(
                                                    text = "Ready",
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontWeight = FontWeight.SemiBold
                                                    ),
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                    maxLines = 1
                                                )
                                            }
                                            IconButton(onClick = { onDeleteModel(spec) }) {
                                                MindCoreIcon(
                                                    imageVector = MindCoreIcons.Delete,
                                                    contentDescription = "Delete ${spec.displayName}",
                                                    tint = colorScheme.error,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                    else -> {
                                        CircularActionIconButton(
                                            icon = MindCoreIcons.Download,
                                            contentDescription = "Download ${spec.displayName}",
                                            containerColor = Color.Transparent,
                                            contentColor = if (anyBusy) {
                                                colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                            } else {
                                                colorScheme.primary
                                            },
                                            border = BorderStroke(
                                                1.dp,
                                                if (anyBusy) {
                                                    colorScheme.outlineVariant.copy(alpha = 0.4f)
                                                } else {
                                                    colorScheme.primary.copy(alpha = 0.45f)
                                                }
                                            ),
                                            enabled = !anyBusy,
                                            onClick = { onDownloadModel(spec) }
                                        )
                                    }
                                }
                            }

                            if (needle.isNotEmpty() && spec.supportedLanguageCodes.size > 1) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    spec.supportedLanguageCodes.forEachIndexed { idx, code ->
                                        val langName = spec.supportedLanguages.getOrElse(idx) { code }
                                        val hit = langName.lowercase().contains(needle) ||
                                            code.lowercase().contains(needle)
                                        AsrInlineLangChip(
                                            label = langName,
                                            selected = (isSelected && selectedLanguageCode.equals(code, ignoreCase = true)) || hit,
                                            onClick = { onSelectModelAndLanguage(spec, code) }
                                        )
                                    }
                                }
                            }

                            InlineDownloadStatus(activeDl = activeDl, errorMessage = dlError?.message)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AsrInlineLangChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = MindCoreShapeTokens.Pill,
        color = if (selected) colorScheme.primary else colorScheme.surfaceContainerLowest,
        contentColor = if (selected) colorScheme.onPrimary else colorScheme.onSurface,
        modifier = Modifier
            .clip(MindCoreShapeTokens.Pill)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun CircularActionIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
    border: BorderStroke? = null
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        border = border,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            MindCoreIcon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun InlineDownloadStatus(
    activeDl: LocalModelDownloadState?,
    errorMessage: String?
) {
    val colorScheme = MaterialTheme.colorScheme
    when (activeDl) {
        is LocalModelDownloadState.Connecting -> {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = "Connecting to Hugging Face…",
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.primary
            )
        }
        is LocalModelDownloadState.Downloading -> {
            val ratio = if (activeDl.totalBytes > 0L) {
                (activeDl.downloadedBytes.toFloat() / activeDl.totalBytes.toFloat()).coerceIn(0f, 1f)
            } else 0f
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "${LocalModelSupport.formatBytes(activeDl.downloadedBytes)} / ${LocalModelSupport.formatBytes(activeDl.totalBytes)} (${(ratio * 100).toInt()}%)",
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.primary
            )
        }
        else -> {
            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun ComputeEngineCard(
    backendPreference: LocalBackendPreference,
    onBackendSelected: (LocalBackendPreference) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MindCoreShapeTokens.SectionContainer,
        color = colorScheme.surfaceContainer,
        contentColor = colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Compute Engine",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = colorScheme.primary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LocalBackendPreference.entries.forEach { pref ->
                    val selected = backendPreference == pref
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) colorScheme.primary else colorScheme.surfaceContainerLowest,
                        contentColor = if (selected) colorScheme.onPrimary else colorScheme.onSurface,
                        border = if (selected) null else BorderStroke(1.dp, colorScheme.outlineVariant),
                        modifier = Modifier
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onBackendSelected(pref) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (selected) {
                                MindCoreIcon(
                                    imageVector = MindCoreIcons.Check,
                                    contentDescription = null,
                                    tint = colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = pref.label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MindCoreIcon(
                    imageVector = MindCoreIcons.Info,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(16.dp)
                )
                Text(
                    text = "Auto is recommended for best stability. Some models do not support GPU rendering, and GPU mode is not recommended on low-end devices.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ModelsStorageCard(
    usedModelsBytes: Long,
    availableStorageBytes: Long,
    modelsStoragePath: String,
    hasStoragePermission: Boolean,
    onRequestStoragePermission: () -> Unit,
    onChangeFolder: () -> Unit,
    onResetFolder: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val usedLabel = remember(usedModelsBytes) {
        LocalModelSupport.formatBytes(usedModelsBytes)
            .replace(" MiB", " MB")
            .replace(" GiB", " GB")
    }
    val freeLabel = remember(availableStorageBytes) {
        LocalModelSupport.formatBytes(availableStorageBytes)
    }
    val totalPool = (usedModelsBytes + availableStorageBytes).coerceAtLeast(1L)
    val usageRatio = remember(usedModelsBytes, totalPool) {
        if (usedModelsBytes <= 0L) 0f
        else (usedModelsBytes.toFloat() / totalPool.toFloat()).coerceIn(0.03f, 1f)
    }
    val displayPath = modelsStoragePath.ifBlank { "/storage/emulated/0/MindCore/models" }
    val isDefaultPath = displayPath.endsWith("MindCore/models")

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MindCoreShapeTokens.SectionContainer,
        color = colorScheme.surfaceContainer,
        contentColor = colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Models Storage",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = colorScheme.primary
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$usedLabel models",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colorScheme.onSurface
                    )
                    Text(
                        text = "$freeLabel free",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant
                    )
                }

                LinearProgressIndicator(
                    progress = { usageRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(MindCoreShapeTokens.Pill),
                    color = colorScheme.primary,
                    trackColor = colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.secondaryContainer.copy(alpha = 0.72f),
                    contentColor = colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Text(
                    text = displayPath,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace
                    ),
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "Without folder access, uninstalling the app deletes all downloaded models. With folder access, models stay safely saved on your phone even if you delete the app.",
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant
            )

            if (!hasStoragePermission) {
                Button(
                    onClick = onRequestStoragePermission,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    MindCoreIcon(
                        imageVector = MindCoreIcons.CreateNewFolder,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Grant Folder Access",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            } else {
                Surface(
                    shape = MindCoreShapeTokens.Pill,
                    color = colorScheme.secondaryContainer,
                    contentColor = colorScheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.CheckCircle,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Persistent Folder Access Granted",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onChangeFolder,
                    enabled = hasStoragePermission
                ) {
                    Text(
                        text = "Change Folder",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
                TextButton(
                    onClick = onResetFolder,
                    enabled = hasStoragePermission && !isDefaultPath
                ) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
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
    val reducedMotion = rememberReducedMotionEnabled()
    SettingsSectionContainer(
        containerColor = colorScheme.surfaceContainer,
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
            enter = if (animateToggle && !reducedMotion) fadeIn() + expandVertically() else EnterTransition.None,
            exit = if (animateToggle && !reducedMotion) fadeOut() + shrinkVertically() else ExitTransition.None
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
        containerColor = colorScheme.surfaceContainer,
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
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                ),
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
        containerColor = colorScheme.surfaceContainer,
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
