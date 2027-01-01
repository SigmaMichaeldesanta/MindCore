package com.mindcore.oss.ui.compose.screens.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mindcore.oss.ai.local.SummarizationState
import com.mindcore.oss.alarm.ReminderAlarmScheduler
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.model.MemoryItem
import com.mindcore.oss.ocr.TicketReminderExtractor
import com.mindcore.oss.settings.CustomCategoryPrefs
import com.mindcore.oss.settings.ThemePreferences
import com.mindcore.oss.ui.compose.components.ClearFocusOnImeHidden
import com.mindcore.oss.ui.compose.components.DeleteMemoryConfirmDialog
import com.mindcore.oss.ui.compose.components.DeleteReminderConfirmDialog
import com.mindcore.oss.ui.compose.components.DeleteTasksConfirmDialog
import com.mindcore.oss.ui.compose.components.EmptyStateCard
import com.mindcore.oss.ui.compose.components.HideOnScrollState
import com.mindcore.oss.ui.compose.components.MemoryImageOrPlaceholder
import com.mindcore.oss.ui.compose.components.MindCoreChip
import com.mindcore.oss.ui.compose.components.MindCoreDetailSectionCard
import com.mindcore.oss.ui.compose.components.MindCoreIcon
import com.mindcore.oss.ui.compose.components.MindCoreIcons
import com.mindcore.oss.ui.compose.components.MindCoreSearchBar
import com.mindcore.oss.ui.compose.components.MindCoreSnackbarHost
import com.mindcore.oss.ui.compose.components.MindCoreTopAppBar
import com.mindcore.oss.ui.compose.components.RotatingGradientBorder
import com.mindcore.oss.ui.compose.components.VoiceMemoPlayerChip
import com.mindcore.oss.ui.compose.components.categoryIconForKey
import com.mindcore.oss.ui.compose.components.expressivePressScale
import com.mindcore.oss.ui.compose.components.formatVoiceMemoDuration
import com.mindcore.oss.ui.compose.components.rememberHideOnScrollState
import com.mindcore.oss.ui.compose.components.rememberVoiceMemoPlayer
import com.mindcore.oss.ui.compose.navigation.SharedTransitionKeys
import com.mindcore.oss.ui.compose.theme.MindCoreMotionTokens
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Memory Card detail screen built with Material 3 Expressive components.
 *
 * Displays the hero screenshot (or audio playback controls for voice memos),
 * metadata chip, summary card with animated rotating RGBY gradient border for
 * 2 seconds on open/re-analysis, collections assignment box, and extracted OCR
 * text with natural-size copy button, share snackbar, and read-only tag chips.
 */
@OptIn(
    ExperimentalLayoutApi::class,
    ExperimentalSharedTransitionApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun MemoryDetailScreen(
    memoryId: String,
    onBackClick: () -> Unit,
    onOpenMemory: (String) -> Unit = {},
    onOpenFullscreenImage: (imagePath: String) -> Unit = {},
    isNewlyAnalyzed: Boolean = false,
    hideOnScrollState: HideOnScrollState = rememberHideOnScrollState(),
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    viewModel: MemoryDetailViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scrollState = rememberScrollState()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var showCollectionDialog by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var showDatePickerDialog by remember { mutableStateOf(false) }
    var showTimePickerDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showDeleteReminderConfirmDialog by remember { mutableStateOf(false) }
    var showDeleteTasksConfirmDialog by remember { mutableStateOf(false) }
    var pendingDateMillis by remember { mutableStateOf<Long?>(null) }
    var isGradientBorderActive by remember { mutableStateOf(false) }

    LaunchedEffect(memoryId) {
        scrollState.scrollTo(0)
    }

    LaunchedEffect(memoryId, isNewlyAnalyzed) {
        viewModel.bind(memoryId, isNewlyAnalyzed = isNewlyAnalyzed)
    }

    LaunchedEffect(uiState.borderAnimationTrigger) {
        if (uiState.borderAnimationTrigger > 0) {
            isGradientBorderActive = true
            delay(MindCoreMotionTokens.RotatingBorderDurationMs.toLong() + 350L)
            isGradientBorderActive = false
        }
    }

    LaunchedEffect(uiState.statusBannerMessage) {
        val message = uiState.statusBannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = message,
            duration = SnackbarDuration.Short
        )
        viewModel.clearStatusBanner()
    }

    val isTopOfList by remember {
        derivedStateOf { scrollState.value <= 0 }
    }

    LaunchedEffect(
        isTopOfList,
        showCollectionDialog,
        showCategoryDialog,
        showDatePickerDialog,
        showTimePickerDialog,
        showDeleteConfirmDialog,
        showDeleteReminderConfirmDialog,
        showDeleteTasksConfirmDialog
    ) {
        hideOnScrollState.setPinnedVisible(
            isTopOfList ||
                showCollectionDialog ||
                showCategoryDialog ||
                showDatePickerDialog ||
                showTimePickerDialog ||
                showDeleteConfirmDialog ||
                showDeleteReminderConfirmDialog ||
                showDeleteTasksConfirmDialog
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topBarTotalHeight = 64.dp + statusBarTop
    val cardShape = MindCoreShapeTokens.Box

    // The detail page itself animates in/out as a full-screen overlay route (see
    // MindCoreApp.kt). Do not share its whole root bounds with the feed card: that made
    // the entire detail page shrink/expand across the bottom navigation bar and produced
    // a translucent double-exposure during open/close. Only the hero image is shared
    // with FullscreenImageViewer.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .nestedScroll(hideOnScrollState.nestedScrollConnection)
    ) {
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            uiState.notFound || uiState.memory == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                        .padding(top = topBarTotalHeight + 24.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    EmptyStateCard(
                        icon = MindCoreIcons.Warning,
                        title = "Memory not found",
                        subtitle = "This memory may have been deleted or is no longer available.",
                        actionLabel = "Go back",
                        onActionClick = onBackClick
                    )
                }
            }

            else -> {
                val memory = uiState.memory!!
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 16.dp)
                        .padding(
                            top = topBarTotalHeight + 12.dp,
                            bottom = navBarBottom + 88.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // ── Hero Image or Audio Memo Player ───────────────────────
                    if (uiState.isAudioMemo && uiState.audioPath != null) {
                        AudioMemoPlayerCard(audioPath = uiState.audioPath!!)
                    } else if (!uiState.imagePath.isNullOrBlank()) {
                        val imagePath = uiState.imagePath!!
                        val heroInteraction = remember { MutableInteractionSource() }
                        val heroSharedModifier = if (
                            sharedTransitionScope != null && animatedVisibilityScope != null
                        ) {
                            with(sharedTransitionScope) {
                                Modifier.sharedElement(
                                    sharedContentState = rememberSharedContentState(
                                        key = SharedTransitionKeys.heroImageKey(memoryId)
                                    ),
                                    animatedVisibilityScope = animatedVisibilityScope
                                )
                            }
                        } else {
                            Modifier
                        }

                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            MemoryImageOrPlaceholder(
                                imagePath = imagePath,
                                contentDescription = memory.title,
                                contentScale = ContentScale.Crop,
                                shape = MindCoreShapeTokens.Card,
                                modifier = Modifier
                                    .fillMaxWidth(0.85f)
                                    .height(268.dp)
                                    .then(heroSharedModifier)
                                    .clip(MindCoreShapeTokens.Card)
                                    .expressivePressScale(heroInteraction, pressedScale = 0.98f)
                                    .clickable(
                                        interactionSource = heroInteraction,
                                        indication = null
                                    ) {
                                        onOpenFullscreenImage(imagePath)
                                    }
                            )
                        }
                    }

                    // ── Title & Metadata Box ──────────────────────────────────
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = cardShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = memory.title,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 28.sp,
                                    lineHeight = 34.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val categoryDisplayLabel = if (!uiState.categoryEmoji.isNullOrBlank()) {
                                    "${uiState.categoryEmoji} ${uiState.categoryLabel}"
                                } else {
                                    uiState.categoryLabel
                                }
                                val categoryIcon = if (!uiState.categoryEmoji.isNullOrBlank()) {
                                    null
                                } else {
                                    categoryIconForKey(uiState.categoryIconKey)
                                }
                                val chipBg = MaterialTheme.colorScheme.secondaryContainer
                                val chipFg = MaterialTheme.colorScheme.onSecondaryContainer

                                MindCoreChip(
                                    label = uiState.analyzedDateLabel,
                                    leadingIcon = MindCoreIcons.DateRange,
                                    onClick = null,
                                    containerColor = chipBg,
                                    contentColor = chipFg
                                )

                                if (uiState.modelLabel.isNotBlank()) {
                                    MindCoreChip(
                                        label = uiState.modelLabel,
                                        leadingIcon = if (uiState.isCloudModel) {
                                            MindCoreIcons.Cloud
                                        } else {
                                            MindCoreIcons.Smartphone
                                        },
                                        onClick = null,
                                        containerColor = chipBg,
                                        contentColor = chipFg
                                    )
                                }

                                MindCoreChip(
                                    label = categoryDisplayLabel,
                                    leadingIcon = categoryIcon,
                                    onClick = if (uiState.entity != null) {
                                        { showCategoryDialog = true }
                                    } else {
                                        null
                                    },
                                    containerColor = chipBg,
                                    contentColor = chipFg
                                )
                            }

                            if (uiState.isHeldSensitive) {
                                StatusActionBanner(
                                    message = "Held locally — sensitive content detected.",
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    actionLabel = "Analyze Anyway",
                                    onActionClick = viewModel::analyzeAnyway
                                )
                            } else if (uiState.isFailed) {
                                StatusActionBanner(
                                    message = uiState.entity?.errorMessage?.takeIf { it.isNotBlank() }
                                        ?: "Cloud AI analysis failed.",
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    actionLabel = "Retry",
                                    onActionClick = viewModel::retryAnalysis
                                )
                            } else if (uiState.isProcessing) {
                                StatusActionBanner(
                                    message = "Analyzing with AI…",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }

                            // ── Local Map-Reduce Summarization Progress Banner ────────
                            when (val sumState = uiState.summarizationState) {
                                is SummarizationState.ExtractingOcr -> {
                                    LocalSummarizationBanner(
                                        message = "Extracting OCR text…",
                                        isActive = true,
                                        onCancelClick = viewModel::cancelLocalSummarization
                                    )
                                }

                                is SummarizationState.SummarizingChunk -> {
                                    LocalSummarizationBanner(
                                        message = "Summarizing chunk ${sumState.current}/${sumState.total}…",
                                        isActive = true,
                                        onCancelClick = viewModel::cancelLocalSummarization
                                    )
                                }

                                is SummarizationState.MergingChunks -> {
                                    LocalSummarizationBanner(
                                        message = "Merging summary…",
                                        isActive = true,
                                        onCancelClick = viewModel::cancelLocalSummarization
                                    )
                                }

                                is SummarizationState.Error -> {
                                    LocalSummarizationBanner(
                                        message = sumState.message,
                                        isActive = false,
                                        isError = true,
                                        onDismissClick = viewModel::dismissSummarizationStatus
                                    )
                                }

                                else -> Unit
                            }
                        }
                    }

                    // ── Summary Box with Stationary Edge-Hugging RGBY Outer Glow ─
                    RotatingGradientBorder(
                        active = isGradientBorderActive,
                        cornerRadius = 16.dp,
                        strokeWidth = 3.dp,
                        durationMs = MindCoreMotionTokens.RotatingBorderDurationMs,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = cardShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Summary",
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = 28.sp,
                                        lineHeight = 34.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = memory.summary,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 16.sp,
                                        lineHeight = 24.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    // ── Reminders / Ticket & Timing Section ───────────────────
                    TicketAndTimingSection(
                        ticketDetails = uiState.ticketDetails,
                        categoryLabel = uiState.categoryLabel,
                        categoryIconKey = uiState.categoryIconKey,
                        categoryEmoji = uiState.categoryEmoji,
                        scheduledAlarmDisplay = uiState.scheduledAlarmDisplay,
                        hasSchedules = memory.schedules.isNotEmpty(),
                        isAlarmMuted = uiState.isAlarmMuted,
                        hasUpcomingAlarm = uiState.hasUpcomingAlarm,
                        canSetReminder = uiState.entity != null,
                        onSetReminderClick = { showDatePickerDialog = true },
                        onCategoryClick = { showCategoryDialog = true },
                        onToggleMuteClick = viewModel::toggleAlarmMute,
                        onDeleteReminderClick = { showDeleteReminderConfirmDialog = true }
                    )

                    // ── To-Do List Box (when present) ─────────────────────────
                    if (uiState.todos.isNotEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = cardShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val doneCount = uiState.todos.count { it.isDone }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "To-Do List",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "$doneCount / ${uiState.todos.size} done",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                                        )
                                        IconButton(
                                            onClick = { showDeleteTasksConfirmDialog = true },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            MindCoreIcon(
                                                imageVector = MindCoreIcons.Delete,
                                                contentDescription = "Delete all tasks",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                                uiState.todos.forEach { todo ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { viewModel.toggleTodo(todo) }
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = todo.isDone,
                                            onCheckedChange = { viewModel.toggleTodo(todo) }
                                        )
                                        Text(
                                            text = todo.text,
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                textDecoration = if (todo.isDone) {
                                                    TextDecoration.LineThrough
                                                } else {
                                                    TextDecoration.None
                                                }
                                            ),
                                            color = if (todo.isDone) {
                                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            modifier = Modifier.padding(start = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ── Collections Box ───────────────────────────────────────
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = cardShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Collections",
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = 28.sp,
                                        lineHeight = 34.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f, fill = false)
                                )

                                Spacer(modifier = Modifier.width(8.dp))

                                val addInteraction = remember { MutableInteractionSource() }
                                Button(
                                    onClick = { showCollectionDialog = true },
                                    enabled = uiState.entity != null,
                                    shape = CircleShape,
                                    interactionSource = addInteraction,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .height(32.dp)
                                        .expressivePressScale(
                                            addInteraction,
                                            enabled = uiState.entity != null
                                        )
                                ) {
                                    MindCoreIcon(
                                        imageVector = MindCoreIcons.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Add to Collection",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (uiState.memberships.isEmpty()) {
                                Text(
                                    text = "Not in any collection yet",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    uiState.memberships.forEach { membership ->
                                        val badge = if (membership.assignedBy == MindCoreRepository.ASSIGNED_BY_AI) {
                                            "AI"
                                        } else {
                                            "You"
                                        }
                                        InputChip(
                                            selected = false,
                                            onClick = {
                                                viewModel.removeFromCollection(membership.collectionId)
                                            },
                                            label = {
                                                Text(
                                                    text = "${membership.collectionName} ($badge)",
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            },
                                            trailingIcon = {
                                                MindCoreIcon(
                                                    imageVector = MindCoreIcons.Close,
                                                    contentDescription = "Remove from ${membership.collectionName}",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            shape = MindCoreShapeTokens.Chip,
                                            colors = InputChipDefaults.inputChipColors(
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                                trailingIconColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            ),
                                            border = null,
                                            modifier = Modifier.height(32.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ── Extracted OCR & Tags Box ──────────────────────────────
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = cardShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (uiState.isAudioMemo) "Transcript" else "Extracted OCR",
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = 28.sp,
                                        lineHeight = 34.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f, fill = false)
                                )

                                val copyInteraction = remember { MutableInteractionSource() }
                                val copyableText = uiState.copyableText
                                FilledIconButton(
                                    onClick = {
                                        if (copyableText.isNotBlank()) {
                                            copyToClipboard(context, copyableText)
                                            coroutineScope.launch {
                                                val result = snackbarHostState.showSnackbar(
                                                    message = "Copied",
                                                    actionLabel = "Send",
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (result == SnackbarResult.ActionPerformed) {
                                                    shareText(context, copyableText)
                                                }
                                            }
                                        }
                                    },
                                    enabled = copyableText.isNotBlank(),
                                    shape = CircleShape,
                                    interactionSource = copyInteraction,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.expressivePressScale(
                                        copyInteraction,
                                        enabled = copyableText.isNotBlank()
                                    )
                                ) {
                                    MindCoreIcon(
                                        imageVector = MindCoreIcons.ContentCopy,
                                        contentDescription = "Copy extracted text"
                                    )
                                }
                            }

                            val fullOcrText = uiState.ocrOrTranscriptText
                            val isOcrTruncatable = fullOcrText.length > 100
                            var isOcrExpanded by remember(memoryId) { mutableStateOf(false) }
                            val displayedOcrText = if (isOcrTruncatable && !isOcrExpanded) {
                                truncatePreview(fullOcrText, maxChars = 100)
                            } else {
                                fullOcrText
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = displayedOcrText,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 16.sp,
                                        lineHeight = 24.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                if (isOcrTruncatable) {
                                    val toggleInteraction = remember { MutableInteractionSource() }
                                    Text(
                                        text = if (isOcrExpanded) "View Less" else "View More",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clickable(
                                                interactionSource = toggleInteraction,
                                                indication = null
                                            ) {
                                                isOcrExpanded = !isOcrExpanded
                                            }
                                            .padding(vertical = 4.dp)
                                    )
                                }
                            }

                            if (memory.tags.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    memory.tags.forEach { tag ->
                                        // Read-only, non-clickable tag chips
                                        MindCoreChip(
                                            label = tag,
                                            onClick = null,
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ── Related Memories Box (hidden when empty) ─────────────
                    if (uiState.relatedMemories.isNotEmpty()) {
                        RelatedMemoriesSection(
                            relatedMemories = uiState.relatedMemories,
                            onOpenMemory = onOpenMemory
                        )
                    }
                }
            }
        }

        // ── Anchored Hide-on-Scroll Top App Bar ───────────────────────────────
        MindCoreTopAppBar(
            title = "",
            visible = hideOnScrollState.visible,
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    MindCoreIcon(
                        imageVector = MindCoreIcons.ArrowBack,
                        contentDescription = "Back"
                    )
                }
            },
            actions = {
                val canReanalyze = uiState.entity != null || !uiState.imagePath.isNullOrBlank()
                if (canReanalyze) {
                    IconButton(
                        onClick = viewModel::reanalyze,
                        enabled = !uiState.isProcessing && !uiState.isLocalSummarizing
                    ) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Refresh,
                            contentDescription = "Re-analyze with AI"
                        )
                    }
                }
                if (uiState.entity != null) {
                    IconButton(onClick = { showDeleteConfirmDialog = true }) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Delete,
                            contentDescription = "Delete memory",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // ── Unified Material 3 Snackbar 16.dp above bottom edge ───────────────
        MindCoreSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        )
    }

    if (showDeleteConfirmDialog) {
        DeleteMemoryConfirmDialog(
            count = 1,
            onDismiss = { showDeleteConfirmDialog = false },
            onConfirm = {
                showDeleteConfirmDialog = false
                viewModel.deleteCurrentMemory(onDeleted = onBackClick)
            }
        )
    }

    if (showDeleteReminderConfirmDialog) {
        DeleteReminderConfirmDialog(
            title = uiState.memory?.title ?: "this memory",
            onDismiss = { showDeleteReminderConfirmDialog = false },
            onConfirm = {
                showDeleteReminderConfirmDialog = false
                viewModel.deleteReminder()
            }
        )
    }

    if (showDeleteTasksConfirmDialog) {
        DeleteTasksConfirmDialog(
            onDismiss = { showDeleteTasksConfirmDialog = false },
            onConfirm = {
                showDeleteTasksConfirmDialog = false
                viewModel.clearTodos()
            }
        )
    }

    if (showDatePickerDialog) {
        val initialMillis = remember(uiState.scheduledAlarmIso) {
            ReminderAlarmScheduler.parseDatetimeMillis(uiState.scheduledAlarmIso)
                ?.takeIf { it > System.currentTimeMillis() }
                ?: (System.currentTimeMillis() + 3_600_000L)
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = localMillisToUtcDateMillis(initialMillis)
        )
        // Match the "Set Reminder Time" AlertDialog pane width (320.dp) instead of
        // expanding edge-to-edge like the default full-width Material DatePickerDialog.
        Dialog(
            onDismissRequest = { showDatePickerDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .widthIn(max = 320.dp)
                        .fillMaxWidth()
                        .heightIn(max = 568.dp),
                    shape = MindCoreShapeTokens.Dialog,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(verticalArrangement = Arrangement.SpaceBetween) {
                        Box(modifier = Modifier.weight(1f, fill = false)) {
                            // 40.dp day cells (M3 DateContainerWidth) let the 7-column
                            // calendar fit inside the 320.dp dialog pane.
                            CompositionLocalProvider(
                                LocalMinimumInteractiveComponentSize provides 40.dp
                            ) {
                                DatePicker(
                                    state = datePickerState,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .align(Alignment.End)
                                .padding(end = 12.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { showDatePickerDialog = false }) {
                                Text("Cancel")
                            }
                            Button(
                                onClick = {
                                    pendingDateMillis = datePickerState.selectedDateMillis ?: localMillisToUtcDateMillis(initialMillis)
                                    showDatePickerDialog = false
                                    showTimePickerDialog = true
                                }
                            ) {
                                Text("Next")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTimePickerDialog) {
        val initialCal = remember(uiState.scheduledAlarmIso) {
            val baseMillis = ReminderAlarmScheduler.parseDatetimeMillis(uiState.scheduledAlarmIso)
                ?.takeIf { it > System.currentTimeMillis() }
                ?: (System.currentTimeMillis() + 3_600_000L)
            Calendar.getInstance().apply { timeInMillis = baseMillis }
        }
        val timePickerState = rememberTimePickerState(
            initialHour = initialCal.get(Calendar.HOUR_OF_DAY),
            initialMinute = initialCal.get(Calendar.MINUTE),
            is24Hour = ThemePreferences.isUse24HourFormat(context)
        )
        AlertDialog(
            onDismissRequest = { showTimePickerDialog = false },
            shape = MindCoreShapeTokens.Dialog,
            title = {
                Text(
                    text = "Set Reminder Time",
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val dateUtc = pendingDateMillis ?: System.currentTimeMillis()
                        val triggerMillis = combineUtcDateAndLocalTime(
                            utcDateMillis = dateUtc,
                            hour = timePickerState.hour,
                            minute = timePickerState.minute
                        )
                        showTimePickerDialog = false
                        viewModel.setReminder(triggerMillis)
                    }
                ) {
                    Text("Set Alarm")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePickerDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showCategoryDialog) {
        CategoryPickerDialog(
            title = "Select Category",
            categories = uiState.selectableCategories,
            selectedWire = uiState.categoryWire,
            onSelect = { wire ->
                viewModel.updateCategory(wire)
                showCategoryDialog = false
            },
            onAddCategory = { rawName ->
                val result = viewModel.addCustomCategory(rawName)
                if (result.first) {
                    showCategoryDialog = false
                }
                result
            },
            onDismiss = { showCategoryDialog = false }
        )
    }

    if (showCollectionDialog) {
        AlertDialog(
            onDismissRequest = { showCollectionDialog = false },
            shape = MindCoreShapeTokens.Dialog,
            title = {
                Text(
                    text = "Add to Collection",
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                if (uiState.availableCollections.isEmpty()) {
                    Text(
                        text = "No available collections. Create one from Home or Collections first.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        uiState.availableCollections.forEachIndexed { index, collection ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        viewModel.assignToCollection(collection)
                                        showCollectionDialog = false
                                    }
                                    .padding(vertical = 12.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                MindCoreIcon(
                                    imageVector = MindCoreIcons.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = collection.name,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    if (collection.description.isNotBlank()) {
                                        Text(
                                            text = collection.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (index < uiState.availableCollections.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCollectionDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TicketAndTimingSection(
    ticketDetails: TicketReminderExtractor.TicketDetails?,
    categoryLabel: String,
    categoryIconKey: String?,
    categoryEmoji: String?,
    scheduledAlarmDisplay: String?,
    hasSchedules: Boolean,
    isAlarmMuted: Boolean,
    hasUpcomingAlarm: Boolean,
    canSetReminder: Boolean,
    onSetReminderClick: () -> Unit,
    onCategoryClick: () -> Unit,
    onToggleMuteClick: () -> Unit,
    onDeleteReminderClick: () -> Unit
) {
    val hasRichContent = ticketDetails != null || !scheduledAlarmDisplay.isNullOrBlank() || hasSchedules
    val categoryDisplayLabel = if (!categoryEmoji.isNullOrBlank()) {
        "$categoryEmoji $categoryLabel"
    } else {
        categoryLabel.ifBlank { ticketDetails?.mode ?: "Other" }
    }
    val categoryChipIcon = if (!categoryEmoji.isNullOrBlank()) {
        null
    } else {
        categoryIconForKey(categoryIconKey)
    }

    MindCoreDetailSectionCard(
        title = "Reminders",
        icon = MindCoreIcons.Reminder,
        containerColor = if (hasRichContent) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        contentColor = if (hasRichContent) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        trailingContent = if (!scheduledAlarmDisplay.isNullOrBlank() && canSetReminder) {
            {
                Box(
                    modifier = Modifier.size(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    MindCoreIcon(
                        imageVector = if (isAlarmMuted) {
                            MindCoreIcons.AlarmOff
                        } else {
                            MindCoreIcons.Alarm
                        },
                        contentDescription = if (isAlarmMuted) "Alarm muted" else "Alarm active",
                        tint = if (isAlarmMuted) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        } else {
            null
        }
    ) {
        if (!hasRichContent) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "No reminder scheduled for this memory.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onSetReminderClick,
                    enabled = canSetReminder,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    MindCoreIcon(
                        imageVector = MindCoreIcons.AlarmAdd,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Set Reminder",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            }
            return@MindCoreDetailSectionCard
        }

        // Route headline row
        val originLabel = ticketDetails?.origin?.takeIf { it.isNotBlank() }
        val destinationLabel = ticketDetails?.destination?.takeIf { it.isNotBlank() }
        val routeLabel = ticketDetails?.routeLabel?.takeIf { it.isNotBlank() }
        if (originLabel != null && destinationLabel != null) {
            Surface(
                shape = MindCoreShapeTokens.Small,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = originLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    MindCoreIcon(
                        imageVector = MindCoreIcons.ArrowForward,
                        contentDescription = "to",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = destinationLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else if (routeLabel != null) {
            Text(
                text = routeLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        // Mode / Category / Carrier / PNR metadata chips
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MindCoreChip(
                label = categoryDisplayLabel,
                leadingIcon = categoryChipIcon,
                onClick = if (canSetReminder) onCategoryClick else null,
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                contentColor = MaterialTheme.colorScheme.onSurface
            )
            ticketDetails?.carrierOrNumber?.takeIf { it.isNotBlank() }?.let { carrier ->
                MindCoreChip(
                    label = carrier,
                    onClick = null,
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            }
            ticketDetails?.pnr?.takeIf { it.isNotBlank() }?.let { pnr ->
                MindCoreChip(
                    label = "PNR: $pnr",
                    onClick = null,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }

        // Departure / Arrival timing rows
        ticketDetails?.departureTimeDisplay?.takeIf { it.isNotBlank() }?.let { dep ->
            TimingDetailRow(
                icon = MindCoreIcons.CalendarToday,
                label = "Departure",
                value = dep
            )
        }
        ticketDetails?.arrivalTimeDisplay?.takeIf { it.isNotBlank() }?.let { arr ->
            TimingDetailRow(
                icon = MindCoreIcons.Schedule,
                label = "Arrival",
                value = arr
            )
        }

        // Alarm status row
        val alarmStatusText = when {
            hasUpcomingAlarm && !scheduledAlarmDisplay.isNullOrBlank() -> "Alarm set · $scheduledAlarmDisplay"
            isAlarmMuted && !scheduledAlarmDisplay.isNullOrBlank() -> "Alarm muted · $scheduledAlarmDisplay"
            !scheduledAlarmDisplay.isNullOrBlank() -> "Scheduled · $scheduledAlarmDisplay"
            else -> "No alarm scheduled yet"
        }
        TimingDetailRow(
            icon = if (isAlarmMuted) MindCoreIcons.AlarmOff else MindCoreIcons.Alarm,
            label = "Reminder Alarm",
            value = alarmStatusText
        )

        // Action row
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val editReminderInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = onSetReminderClick,
                enabled = canSetReminder,
                shape = CircleShape,
                interactionSource = editReminderInteraction,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(36.dp)
                    .expressivePressScale(editReminderInteraction, enabled = canSetReminder, pressedScale = 0.94f)
            ) {
                MindCoreIcon(
                    imageVector = MindCoreIcons.AlarmAdd,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (scheduledAlarmDisplay.isNullOrBlank()) "Set Reminder" else "Edit Reminder",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1
                )
            }
            if (!scheduledAlarmDisplay.isNullOrBlank() && canSetReminder) {
                val muteInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onToggleMuteClick,
                    shape = CircleShape,
                    interactionSource = muteInteraction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .expressivePressScale(muteInteraction, pressedScale = 0.94f)
                ) {
                    MindCoreIcon(
                        imageVector = if (isAlarmMuted) {
                            MindCoreIcons.Alarm
                        } else {
                            MindCoreIcons.AlarmOff
                        },
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isAlarmMuted) "Unmute" else "Mute",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            }
            val deleteInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = onDeleteReminderClick,
                shape = CircleShape,
                interactionSource = deleteInteraction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(36.dp)
                    .expressivePressScale(deleteInteraction, pressedScale = 0.94f)
            ) {
                MindCoreIcon(
                    imageVector = MindCoreIcons.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Delete",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun TimingDetailRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MindCoreIcon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

private fun localMillisToUtcDateMillis(localMillis: Long): Long {
    val localCal = Calendar.getInstance().apply { timeInMillis = localMillis }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(
            localCal.get(Calendar.YEAR),
            localCal.get(Calendar.MONTH),
            localCal.get(Calendar.DAY_OF_MONTH)
        )
    }.timeInMillis
}

private fun combineUtcDateAndLocalTime(utcDateMillis: Long, hour: Int, minute: Int): Long {
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = utcDateMillis
    }
    return Calendar.getInstance().apply {
        clear()
        set(
            utcCal.get(Calendar.YEAR),
            utcCal.get(Calendar.MONTH),
            utcCal.get(Calendar.DAY_OF_MONTH),
            hour,
            minute,
            0
        )
    }.timeInMillis
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CategoryPickerDialog(
    title: String,
    categories: List<Pair<String, String>>,
    selectedWire: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    onAddCategory: ((String) -> Pair<Boolean, String?>)? = null
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var showAddInput by remember { mutableStateOf(false) }
    var newCategoryName by remember { mutableStateOf("") }
    var addError by remember { mutableStateOf<String?>(null) }

    val filteredCategories = remember(categories, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.US)
        if (q.isEmpty()) {
            categories
        } else {
            categories.filter { (wire, label) ->
                label.lowercase(Locale.US).contains(q) ||
                    wire.lowercase(Locale.US).contains(q)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MindCoreShapeTokens.Dialog,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f)
                )
                if (onAddCategory != null) {
                    FilledTonalButton(
                        onClick = {
                            showAddInput = !showAddInput
                            addError = null
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Add Category",
                            style = MaterialTheme.typography.labelLargeEmphasized,
                            maxLines = 1
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ClearFocusOnImeHidden()
                MindCoreSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Search categories..."
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onAddCategory != null && showAddInput) {
                        Surface(
                            shape = MindCoreShapeTokens.Small,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                androidx.compose.material3.OutlinedTextField(
                                    value = newCategoryName,
                                    onValueChange = {
                                        newCategoryName = it
                                        addError = null
                                    },
                                    label = { Text("New category") },
                                    placeholder = { Text("e.g. Homework") },
                                    singleLine = true,
                                    isError = addError != null,
                                    supportingText = addError?.let { msg -> { Text(msg) } },
                                    shape = MindCoreShapeTokens.Field,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = {
                                            showAddInput = false
                                            newCategoryName = ""
                                            addError = null
                                        }
                                    ) {
                                        Text("Cancel")
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Button(
                                        onClick = {
                                            val (ok, err) = onAddCategory(newCategoryName)
                                            if (ok) {
                                                newCategoryName = ""
                                                addError = null
                                                showAddInput = false
                                            } else {
                                                addError = err
                                            }
                                        },
                                        enabled = newCategoryName.isNotBlank()
                                    ) {
                                        Text("Add")
                                    }
                                }
                            }
                        }
                    }

                    if (filteredCategories.isEmpty()) {
                        Text(
                            text = "No matching categories",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp, horizontal = 4.dp)
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            filteredCategories.forEach { (wire, label) ->
                                val isSelected = wire.equals(selectedWire, ignoreCase = true) ||
                                    label.equals(selectedWire, ignoreCase = true)
                                val meta = remember(wire, label) {
                                    CustomCategoryPrefs.getCategoryMeta(context, wire)
                                }
                                Surface(
                                    shape = MindCoreShapeTokens.Small,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    contentColor = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MindCoreShapeTokens.Small)
                                        .clickable { onSelect(wire) }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (!meta?.emoji.isNullOrBlank()) {
                                            Text(
                                                text = meta!!.emoji!!,
                                                style = MaterialTheme.typography.titleMediumEmphasized
                                            )
                                        } else {
                                            MindCoreIcon(
                                                imageVector = categoryIconForKey(meta?.iconKey),
                                                contentDescription = null,
                                                tint = if (isSelected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isSelected) {
                                            MindCoreIcon(
                                                imageVector = MindCoreIcons.Check,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun LocalSummarizationBanner(
    message: String,
    isActive: Boolean,
    isError: Boolean = false,
    onCancelClick: (() -> Unit)? = null,
    onDismissClick: (() -> Unit)? = null
) {
    val containerColor = if (isError) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = if (isError) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MindCoreShapeTokens.Box,
        color = containerColor,
        contentColor = contentColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isActive) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = contentColor
                )
            } else {
                MindCoreIcon(
                    imageVector = MindCoreIcons.Warning,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
            }

            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor,
                modifier = Modifier.weight(1f)
            )

            if (isActive && onCancelClick != null) {
                FilledTonalButton(
                    onClick = onCancelClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(32.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = contentColor.copy(alpha = 0.14f),
                        contentColor = contentColor
                    )
                ) {
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            } else if (!isActive && onDismissClick != null) {
                IconButton(
                    onClick = onDismissClick,
                    modifier = Modifier.size(32.dp)
                ) {
                    MindCoreIcon(
                        imageVector = MindCoreIcons.Close,
                        contentDescription = "Dismiss",
                        tint = contentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusActionBanner(
    message: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MindCoreShapeTokens.Small,
        color = containerColor,
        contentColor = contentColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor,
                modifier = Modifier.weight(1f)
            )
            if (actionLabel != null && onActionClick != null) {
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onActionClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(32.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = contentColor.copy(alpha = 0.14f),
                        contentColor = contentColor
                    )
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioMemoPlayerCard(audioPath: String) {
    val colorScheme = MaterialTheme.colorScheme
    val playerState = rememberVoiceMemoPlayer(audioPath)
    val durationMs = playerState.durationMs
    val currentMs = playerState.currentMs

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MindCoreShapeTokens.Card,
        color = colorScheme.surfaceContainerLow,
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
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(2f)) {
                    Text(
                        text = "Voice Memo",
                        style = MaterialTheme.typography.titleMedium,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (durationMs > 0) {
                            "${formatVoiceMemoDuration(currentMs)} / ${formatVoiceMemoDuration(durationMs)}"
                        } else {
                            "Tap play to listen"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                VoiceMemoPlayerChip(
                    state = playerState,
                    modifier = Modifier.weight(1f)
                )
            }

            if (durationMs > 0) {
                Slider(
                    value = playerState.progress,
                    onValueChange = playerState::updateSeek,
                    onValueChangeFinished = { playerState.finishSeek(playerState.progress) },
                    colors = SliderDefaults.colors(
                        thumbColor = colorScheme.primary,
                        activeTrackColor = colorScheme.primary,
                        inactiveTrackColor = colorScheme.surfaceVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp)
                )
            }
        }
    }
}

@Composable
private fun RelatedMemoriesSection(
    relatedMemories: List<MemoryItem>,
    onOpenMemory: (String) -> Unit
) {
    MindCoreDetailSectionCard(
        title = "Related Memories",
        icon = MindCoreIcons.Link
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            relatedMemories.forEachIndexed { index, item ->
                val isAudio = !item.audioPath.isNullOrBlank()
                val thumbnailPath = if (isAudio) null else item.imagePaths.firstOrNull()
                val metadataLine = item.summary.takeIf { it.isNotBlank() } ?: item.timestamp

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenMemory(item.id) }
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (thumbnailPath != null) {
                        MemoryImageOrPlaceholder(
                            imagePath = thumbnailPath,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(52.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            MindCoreIcon(
                                imageVector = if (isAudio) MindCoreIcons.Mic else MindCoreIcons.Image,
                                contentDescription = if (isAudio) "Voice memo" else "Memory",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (metadataLine.isNotBlank()) {
                            Text(
                                text = metadataLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (item.summary.isNotBlank() && item.timestamp.isNotBlank()) {
                            Text(
                                text = item.timestamp,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    MindCoreIcon(
                        imageVector = MindCoreIcons.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (index < relatedMemories.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}

private fun truncatePreview(text: String, maxChars: Int = 100): String {
    if (text.length <= maxChars) return text
    val safeEnd = if (Character.isHighSurrogate(text[maxChars - 1])) {
        maxChars - 1
    } else {
        maxChars
    }
    return text.substring(0, safeEnd).trimEnd() + "…"
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("OCR Text", text))
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Send OCR text"))
}
