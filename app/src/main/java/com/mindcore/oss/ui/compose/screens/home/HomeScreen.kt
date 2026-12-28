package com.mindcore.oss.ui.compose.screens.home

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.mindcore.oss.ai.RetroactiveCollectionWorker
import com.mindcore.oss.ai.ScreenshotAnalysisWorker
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.settings.CustomCategoryPrefs
import com.mindcore.oss.ui.compose.components.CarouselEmptyStateCard
import com.mindcore.oss.ui.compose.components.DeleteMemoryConfirmDialog
import com.mindcore.oss.ui.compose.components.EmptyStateCard
import com.mindcore.oss.ui.compose.components.HideOnScrollState
import com.mindcore.oss.ui.compose.components.MemoryFeedCard
import com.mindcore.oss.ui.compose.components.MemoryImageOrPlaceholder
import com.mindcore.oss.ui.compose.components.MindCoreChip
import com.mindcore.oss.ui.compose.components.MindCoreFilterChip
import com.mindcore.oss.ui.compose.components.MindCoreIcon
import com.mindcore.oss.ui.compose.components.MindCoreIcons
import com.mindcore.oss.ui.compose.components.MindCoreMultiSelectDock
import com.mindcore.oss.ui.compose.components.MindCorePillActionButton
import com.mindcore.oss.ui.compose.components.MindCoreSnackbarHost
import com.mindcore.oss.ui.compose.components.MindCoreTopAppBar
import com.mindcore.oss.ui.compose.components.SectionActionHeader
import com.mindcore.oss.ui.compose.components.categoryIconForKey
import com.mindcore.oss.ui.compose.components.expressivePressScale
import com.mindcore.oss.ui.compose.components.rememberHideOnScrollState
import com.mindcore.oss.ui.compose.navigation.SharedTransitionKeys
import com.mindcore.oss.ui.compose.screens.collections.CreateCollectionDialog
import com.mindcore.oss.ui.compose.screens.detail.CategoryPickerDialog
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import com.mindcore.oss.ui.compose.theme.rememberReducedMotionEnabled
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalSharedTransitionApi::class,
    ExperimentalLayoutApi::class
)
@Composable
fun HomeScreen(
    onOpenChat: () -> Unit,
    onOpenSearch: () -> Unit,
    onRecordVoiceMemo: () -> Unit,
    onUploadImage: () -> Unit,
    onSeeAllReminders: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenMemory: (memoryId: String, isNewlyAnalyzed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summaryRotationCompleted: Boolean = false,
    onSummaryRotationCompleted: () -> Unit = {},
    refreshTrigger: Int = 0,
    externalStatusMessage: String? = null,
    onConsumeExternalStatus: () -> Unit = {},
    onSelectionModeChanged: (Boolean) -> Unit = {},
    hideOnScrollState: HideOnScrollState = rememberHideOnScrollState(),
    listState: LazyListState = rememberLazyListState(),
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    viewModel: HomeViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reducedMotion = rememberReducedMotionEnabled()
    val snackbarHostState = remember { SnackbarHostState() }

    var fabMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var showCreateCollectionDialog by rememberSaveable { mutableStateOf(false) }
    var createCollectionError by remember { mutableStateOf<String?>(null) }
    var showCategoryPickerDialog by rememberSaveable { mutableStateOf(false) }

    val isTopOfList by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= 0
        }
    }
    LaunchedEffect(isTopOfList, showCategoryPickerDialog, showCreateCollectionDialog, fabMenuExpanded) {
        hideOnScrollState.setPinnedVisible(
            isTopOfList || showCategoryPickerDialog || showCreateCollectionDialog || fabMenuExpanded
        )
    }

    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedMemoryIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    val latestOnSelectionModeChanged by rememberUpdatedState(onSelectionModeChanged)

    fun exitSelectionMode() {
        selectionMode = false
        selectedMemoryIds = emptySet()
        showDeleteConfirmDialog = false
    }

    LaunchedEffect(selectionMode) {
        if (selectionMode) {
            fabMenuExpanded = false
        }
        latestOnSelectionModeChanged(selectionMode)
    }

    DisposableEffect(Unit) {
        onDispose { latestOnSelectionModeChanged(false) }
    }

    LaunchedEffect(uiState.allMemories) {
        val validIds = uiState.allMemories.map { it.memoryId }.toSet()
        if (selectedMemoryIds.any { it !in validIds }) {
            val pruned = selectedMemoryIds.intersect(validIds)
            selectedMemoryIds = pruned
            if (selectionMode && pruned.isEmpty()) {
                selectionMode = false
            }
        }
    }

    BackHandler(enabled = selectionMode) {
        exitSelectionMode()
    }

    LaunchedEffect(externalStatusMessage) {
        val msg = externalStatusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
        onConsumeExternalStatus()
    }

    LaunchedEffect(refreshTrigger) {
        viewModel.refresh()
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

    LaunchedEffect(context) {
        delay(700L)
        runCatching {
            WorkManager.getInstance(context)
                .getWorkInfosByTagFlow(ScreenshotAnalysisWorker.TAG_ANALYSIS)
                .collectLatest { infos ->
                    if (infos.any { it.state == WorkInfo.State.SUCCEEDED || it.state == WorkInfo.State.FAILED || it.state == WorkInfo.State.RUNNING }) {
                        viewModel.refresh()
                    }
                }
        }
    }

    LaunchedEffect(context) {
        delay(900L)
        runCatching {
            WorkManager.getInstance(context)
                .getWorkInfosByTagFlow(RetroactiveCollectionWorker.TAG_RETROACTIVE_SYNC)
                .collectLatest { infos ->
                    if (infos.any { it.state == WorkInfo.State.SUCCEEDED || it.state == WorkInfo.State.FAILED }) {
                        viewModel.refresh()
                    }
                }
        }
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomPadding = 80.dp + navBarBottom + 88.dp
    val fabExpanded = !fabMenuExpanded && hideOnScrollState.visible
    val fabBottomPadding by animateDpAsState(
        targetValue = if (hideOnScrollState.visible) 80.dp + navBarBottom + 16.dp else navBarBottom + 16.dp,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 200),
        label = "fab_bottom_padding"
    )

    val filteredIds by remember(uiState.filteredMemories) {
        derivedStateOf { uiState.filteredMemories.mapTo(HashSet()) { it.memoryId } }
    }
    val allFilteredSelected by remember(filteredIds, selectedMemoryIds) {
        derivedStateOf { filteredIds.isNotEmpty() && filteredIds.all { it in selectedMemoryIds } }
    }
    val onRetryAll = remember(viewModel) { viewModel::retryAllFailed }
    val onSelectCategory = remember(viewModel) { viewModel::selectCategory }
    val onSelectCustomCategory = remember(viewModel) { viewModel::selectCustomCategory }
    val onReminderClick = remember(onOpenMemory) {
        { reminder: HomeReminderPreview -> onOpenMemory(reminder.memoryId, false) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .nestedScroll(hideOnScrollState.nestedScrollConnection)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Sticky top bar ("MindCore" + "Let's Chat") — never collapses on scroll
            MindCoreTopAppBar(
                title = "MindCore",
                visible = true,
                actions = {
                    MindCorePillActionButton(
                        label = "Let's Chat",
                        onClick = onOpenChat,
                        leadingIcon = MindCoreIcons.Chat,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
            )

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = listBottomPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Search bar sits above the greeting so the primary action is always first.
                item(key = "search_bar", contentType = "search_bar") {
                    HomeSearchBar(
                        onOpenSearch = onOpenSearch,
                        onRecordVoiceMemo = onRecordVoiceMemo,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 2.dp)
                    )
                }

                if (uiState.greetingEnabled && uiState.greetingText.isNotBlank()) {
                    item(key = "greeting_header", contentType = "greeting_header") {
                        Text(
                            text = uiState.greetingText,
                            style = MaterialTheme.typography.headlineSmallEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp)
                        )
                    }
                }

                item(key = "home_summary_header", contentType = "home_summary_header") {
                    HomeSummaryHeader(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                    )
                }

                item(key = "home_summary_cards", contentType = "home_summary_cards") {
                    HomeSummaryCards(
                        pendingTaskCount = uiState.pendingTaskCount,
                        upcomingReminderCount = uiState.upcomingReminders.size,
                        savedTodayCount = uiState.savedTodayCount,
                        onTasksClick = onOpenTasks,
                        onRemindersClick = onSeeAllReminders,
                        completed = summaryRotationCompleted,
                        onCompleted = onSummaryRotationCompleted,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                // Always-visible hero section carousel (official Material 3 carousel)
                item(key = "upcoming_reminders_header", contentType = "section_header") {
                    SectionActionHeader(
                        title = "Upcoming Reminders",
                        actionLabel = "See All",
                        onActionClick = onSeeAllReminders,
                        modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp)
                    )
                }

                item(key = "upcoming_reminders_carousel", contentType = "reminders_carousel") {
                    UpcomingRemindersCarousel(
                        reminders = uiState.upcomingReminders,
                        onReminderClick = onReminderClick
                    )
                }

                item(key = "section_divider", contentType = "divider") {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }

                if (uiState.failedCount > 0) {
                    item(key = "retry_banner", contentType = "banner") {
                        RetryFailedBanner(
                            failedCount = uiState.failedCount,
                            onRetryAll = onRetryAll,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                item(key = "category_filters", contentType = "category_filters") {
                    val surfaceColor = MaterialTheme.colorScheme.surface
                    val fadeBrush = remember(surfaceColor) {
                        Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, surfaceColor)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .height(36.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight()
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 16.dp, end = 84.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // "All" is fixed first; every other chip is configured
                            // from Manage Categories > Edit Filter Bar.
                            val allSelected = uiState.selectedCustomCategory == null &&
                                uiState.selectedCategory == HomeMemoryCategory.ALL
                            MindCoreFilterChip(
                                label = HomeMemoryCategory.ALL.label,
                                selected = allSelected,
                                onClick = { onSelectCategory(HomeMemoryCategory.ALL) },
                                leadingIcon = MindCoreIcons.Home
                            )
                            uiState.filterBarItems.forEach { filterItem ->
                                val isSpecial = filterItem.key == CustomCategoryPrefs.FILTER_KEY_TICKETS ||
                                    filterItem.key == CustomCategoryPrefs.FILTER_KEY_OTHER
                                val isSelected = if (isSpecial) {
                                    uiState.selectedCustomCategory == null && when (filterItem.key) {
                                        CustomCategoryPrefs.FILTER_KEY_TICKETS ->
                                            uiState.selectedCategory == HomeMemoryCategory.TICKETS
                                        else -> uiState.selectedCategory == HomeMemoryCategory.OTHER
                                    }
                                } else {
                                    uiState.selectedCustomCategory.equals(filterItem.name, ignoreCase = true) ||
                                        uiState.selectedCustomCategory.equals(filterItem.key, ignoreCase = true)
                                }
                                val displayChipLabel = if (!filterItem.emoji.isNullOrBlank()) {
                                    "${filterItem.emoji} ${filterItem.name}"
                                } else {
                                    filterItem.name
                                }
                                val chipIcon = when {
                                    !filterItem.emoji.isNullOrBlank() -> null
                                    filterItem.key == CustomCategoryPrefs.FILTER_KEY_TICKETS -> MindCoreIcons.Ticket
                                    filterItem.key == CustomCategoryPrefs.FILTER_KEY_OTHER -> MindCoreIcons.Label
                                    else -> homeCategoryIconForKey(filterItem.iconKey)
                                }
                                MindCoreFilterChip(
                                    label = displayChipLabel,
                                    selected = isSelected,
                                    onClick = {
                                        when (filterItem.key) {
                                            CustomCategoryPrefs.FILTER_KEY_TICKETS ->
                                                onSelectCategory(HomeMemoryCategory.TICKETS)
                                            CustomCategoryPrefs.FILTER_KEY_OTHER ->
                                                onSelectCategory(HomeMemoryCategory.OTHER)
                                            else -> onSelectCustomCategory(filterItem.name)
                                        }
                                    },
                                    leadingIcon = chipIcon
                                )
                            }
                        }

                        // Sticky right-edge overlay: fade gradient + solid surface backing + icon-only '+' pill button
                        Row(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(32.dp)
                                    .fillMaxHeight()
                                    .background(fadeBrush)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .background(surfaceColor)
                                    .padding(end = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                val addCategoryInteraction = remember { MutableInteractionSource() }
                                Surface(
                                    onClick = {
                                        showCategoryPickerDialog = true
                                    },
                                    modifier = Modifier
                                        .height(36.dp)
                                        .width(44.dp)
                                        .expressivePressScale(addCategoryInteraction, pressedScale = 0.94f),
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    interactionSource = addCategoryInteraction
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        MindCoreIcon(
                                            imageVector = MindCoreIcons.Add,
                                            contentDescription = "Select category filter",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val filtered = uiState.filteredMemories
                if (!uiState.isLoading && filtered.isEmpty()) {
                    item(key = "empty_state", contentType = "empty_state") {
                        val customSelected = uiState.selectedCustomCategory
                        val (title, subtitle) = if (!customSelected.isNullOrBlank()) {
                            "No $customSelected memories" to "Memories categorized as \"$customSelected\" will appear here automatically or when you assign them."
                        } else {
                            when (uiState.selectedCategory) {
                                HomeMemoryCategory.ALL ->
                                    "No memories yet" to "Upload an image, record a voice memo, or capture a screenshot to get started."
                                HomeMemoryCategory.TICKETS ->
                                    "No tickets yet" to "Event passes, flight bookings, and travel tickets will appear here automatically."
                                HomeMemoryCategory.OTHER ->
                                    "No other memories" to "Memories without a specific category will appear here."
                            }
                        }
                        EmptyStateCard(
                            icon = if (!customSelected.isNullOrBlank()) MindCoreIcons.Label else MindCoreIcons.Image,
                            title = title,
                            subtitle = subtitle,
                            actionLabel = if (customSelected == null && uiState.selectedCategory == HomeMemoryCategory.ALL) "Upload Image" else null,
                            onActionClick = if (customSelected == null && uiState.selectedCategory == HomeMemoryCategory.ALL) onUploadImage else null,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                } else {
                    items(
                        items = filtered,
                        key = { "memory_${it.memoryId}" },
                        contentType = { "memory_card" }
                    ) { item ->
                        val cardModifier = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
                            with(sharedTransitionScope) {
                                Modifier
                                    .padding(horizontal = 16.dp)
                                    .sharedBounds(
                                        sharedContentState = rememberSharedContentState(
                                            key = SharedTransitionKeys.memoryCardKey(item.memoryId)
                                        ),
                                        animatedVisibilityScope = animatedVisibilityScope
                                    )
                            }
                        } else {
                            Modifier.padding(horizontal = 16.dp)
                        }

                        val imageModifier = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
                            with(sharedTransitionScope) {
                                Modifier.sharedElement(
                                    sharedContentState = rememberSharedContentState(
                                        key = SharedTransitionKeys.memoryImageKey(item.memoryId)
                                    ),
                                    animatedVisibilityScope = animatedVisibilityScope
                                )
                            }
                        } else {
                            Modifier
                        }

                        val isNewlyAnalyzed = item.processingStatus == MindCoreRepository.STATUS_COMPLETED &&
                            item.processingTier == MindCoreRepository.TIER_CLOUD_VERIFIED

                        val statusChip: (@Composable () -> Unit)? = when {
                            item.processingTier == MindCoreRepository.TIER_HELD_SENSITIVE -> {
                                {
                                    MindCoreChip(
                                        label = "Held",
                                        leadingIcon = MindCoreIcons.Warning,
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                            item.processingStatus == MindCoreRepository.STATUS_FAILED -> {
                                {
                                    MindCoreChip(
                                        label = "Failed",
                                        leadingIcon = MindCoreIcons.Warning,
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                            item.processingStatus == MindCoreRepository.STATUS_PROCESSING -> {
                                {
                                    MindCoreChip(
                                        label = "Analyzing",
                                        leadingIcon = MindCoreIcons.AutoAwesome,
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                            else -> null
                        }

                        val isSelected = item.memoryId in selectedMemoryIds

                        MemoryFeedCard(
                            title = item.title,
                            summary = item.summary,
                            imagePath = if (item.isAudioMemo) null else item.imagePath,
                            isAudioMemo = item.isAudioMemo,
                            audioPath = item.audioPath,
                            categoryTag = item.categoryTag,
                            tags = item.tags,
                            selectionMode = selectionMode,
                            isSelected = isSelected,
                            onClick = {
                                if (selectionMode) {
                                    val updated = if (isSelected) {
                                        selectedMemoryIds - item.memoryId
                                    } else {
                                        selectedMemoryIds + item.memoryId
                                    }
                                    selectedMemoryIds = updated
                                    if (updated.isEmpty()) {
                                        selectionMode = false
                                    }
                                } else {
                                    onOpenMemory(item.memoryId, isNewlyAnalyzed)
                                }
                            },
                            onLongClick = {
                                selectionMode = true
                                selectedMemoryIds = selectedMemoryIds + item.memoryId
                            },
                            modifier = cardModifier,
                            imageModifier = imageModifier,
                            bottomStartContent = statusChip
                        )
                    }
                }
            }
        }

        // Scrim when FAB menu is expanded
        AnimatedVisibility(
            visible = fabMenuExpanded && !selectionMode,
            enter = if (reducedMotion) EnterTransition.None else fadeIn(),
            exit = if (reducedMotion) ExitTransition.None else fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { fabMenuExpanded = false }
                    )
            )
        }

        // Bottom-right unified Extended FAB / FloatingActionButtonMenu labeled "Add"
        AnimatedVisibility(
            visible = !selectionMode,
            enter = fadeIn(animationSpec = tween(if (reducedMotion) 0 else 180)),
            exit = fadeOut(animationSpec = tween(if (reducedMotion) 0 else 150)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = fabBottomPadding)
        ) {
            FloatingActionButtonMenu(
                expanded = fabMenuExpanded,
                button = {
                    val fabInteraction = remember { MutableInteractionSource() }
                    val containerColor by animateColorAsState(
                        targetValue = if (fabMenuExpanded) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 200),
                        label = "fab_container_color"
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (fabMenuExpanded) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 200),
                        label = "fab_content_color"
                    )
                    val cornerRadius by animateDpAsState(
                        targetValue = if (fabMenuExpanded) 28.dp else 16.dp,
                        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 200),
                        label = "fab_corner_radius"
                    )
                    val iconRotation by animateFloatAsState(
                        targetValue = if (fabMenuExpanded) 45f else 0f,
                        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 200),
                        label = "fab_icon_rotation"
                    )

                    Surface(
                        onClick = { fabMenuExpanded = !fabMenuExpanded },
                        modifier = Modifier
                            .height(56.dp)
                            .expressivePressScale(fabInteraction, pressedScale = 0.96f),
                        shape = RoundedCornerShape(cornerRadius),
                        color = containerColor,
                        contentColor = contentColor,
                        shadowElevation = 4.dp,
                        tonalElevation = 3.dp,
                        interactionSource = fabInteraction
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (fabExpanded) 20.dp else 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.Add,
                                contentDescription = if (fabMenuExpanded) "Close menu" else "Add",
                                tint = contentColor,
                                modifier = Modifier
                                    .size(24.dp)
                                    .graphicsLayer { rotationZ = iconRotation }
                            )
                            AnimatedVisibility(
                                visible = fabExpanded,
                                enter = if (reducedMotion) {
                                    EnterTransition.None
                                } else {
                                    expandHorizontally(expandFrom = Alignment.Start) + fadeIn()
                                },
                                exit = if (reducedMotion) {
                                    ExitTransition.None
                                } else {
                                    shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut()
                                }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = "Add",
                                        style = MaterialTheme.typography.titleMediumEmphasized,
                                        color = contentColor,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                },
                horizontalAlignment = Alignment.End
            ) {
                FloatingActionButtonMenuItem(
                    onClick = {
                        fabMenuExpanded = false
                        onUploadImage()
                    },
                    text = { Text("Upload Image") },
                    icon = {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.AddPhotoAlternate,
                            contentDescription = null
                        )
                    },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                FloatingActionButtonMenuItem(
                    onClick = {
                        fabMenuExpanded = false
                        onRecordVoiceMemo()
                    },
                    text = { Text("Record Voice Memo") },
                    icon = {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Mic,
                            contentDescription = null
                        )
                    },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                FloatingActionButtonMenuItem(
                    onClick = {
                        fabMenuExpanded = false
                        createCollectionError = null
                        showCreateCollectionDialog = true
                    },
                    text = { Text("Create Collection") },
                    icon = {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.CreateNewFolder,
                            contentDescription = null
                        )
                    },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }

        // Hovering Bottom Delete Dock (replaces Nav Bar & FAB during multi-select mode)
        MindCoreMultiSelectDock(
            visible = selectionMode,
            selectedCount = selectedMemoryIds.size,
            allSelected = allFilteredSelected,
            onSelectAllToggle = {
                if (allFilteredSelected) {
                    val remaining = selectedMemoryIds - filteredIds
                    selectedMemoryIds = remaining
                    if (remaining.isEmpty()) {
                        selectionMode = false
                    }
                } else {
                    selectedMemoryIds = selectedMemoryIds + filteredIds
                }
            },
            onDeleteClick = {
                if (selectedMemoryIds.isNotEmpty()) {
                    showDeleteConfirmDialog = true
                }
            },
            onCancelClick = { exitSelectionMode() },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        // Unified Material 3 Snackbar host
        LaunchedEffect(uiState.statusMessage) {
            val msg = uiState.statusMessage ?: return@LaunchedEffect
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short
            )
            viewModel.consumeStatusMessage()
        }
        MindCoreSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = fabBottomPadding + 72.dp)
        )
    }

    if (showDeleteConfirmDialog) {
        DeleteMemoryConfirmDialog(
            count = selectedMemoryIds.size,
            onDismiss = { showDeleteConfirmDialog = false },
            onConfirm = {
                val toDelete = selectedMemoryIds
                showDeleteConfirmDialog = false
                viewModel.deleteMemories(toDelete) {
                    exitSelectionMode()
                }
            }
        )
    }

    if (showCreateCollectionDialog) {
        CreateCollectionDialog(
            errorMessage = createCollectionError,
            onDismiss = {
                createCollectionError = null
                showCreateCollectionDialog = false
            },
            onCreate = { name, description ->
                viewModel.createCollection(name, description) { success, err ->
                    if (success) {
                        createCollectionError = null
                        showCreateCollectionDialog = false
                    } else {
                        createCollectionError = err
                    }
                }
            }
        )
    }

    if (showCategoryPickerDialog) {
        CategoryPickerDialog(
            title = "Select Category",
            categories = uiState.selectableCategories,
            selectedWire = uiState.selectedCustomCategory ?: "",
            onSelect = { wire ->
                viewModel.selectFilterFromPicker(wire)
                showCategoryPickerDialog = false
            },
            onAddCategory = { name ->
                val result = viewModel.addCustomCategory(name, selectAfterCreate = true)
                if (result.first) {
                    showCategoryPickerDialog = false
                }
                result
            },
            onDismiss = { showCategoryPickerDialog = false }
        )
    }
}

private fun homeCategoryIconForKey(iconKey: String?): androidx.compose.ui.graphics.vector.ImageVector {
    return categoryIconForKey(iconKey)
}

@Composable
private fun HomeSearchBar(
    onOpenSearch: () -> Unit,
    onRecordVoiceMemo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onOpenSearch,
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .expressivePressScale(interactionSource, pressedScale = 0.98f),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        interactionSource = interactionSource
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MindCoreIcon(
                imageVector = MindCoreIcons.Search,
                contentDescription = "Search",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Search text, tickets, notes",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpcomingRemindersCarousel(
    reminders: List<HomeReminderPreview>,
    onReminderClick: (HomeReminderPreview) -> Unit
) {
    if (reminders.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(180.dp)
        ) {
            CarouselEmptyStateCard(
                title = "No tickets or reminders to notify",
                subtitle = "Upcoming events, tickets, and alerts will appear here",
                icon = MindCoreIcons.Reminder,
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }
    val carouselState = rememberCarouselState { reminders.size }
    HorizontalMultiBrowseCarousel(
        state = carouselState,
        preferredItemWidth = 264.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp),
        itemSpacing = 8.dp,
        contentPadding = PaddingValues(horizontal = 16.dp)
    ) { index ->
        val item = reminders[index]
        val interactionSource = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .height(180.dp)
                .fillMaxWidth()
                .maskClip(MindCoreShapeTokens.CarouselCard)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .expressivePressScale(interactionSource, pressedScale = 0.97f)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = { onReminderClick(item) }
                )
        ) {
            MemoryImageOrPlaceholder(
                imagePath = if (item.isAudioMemo) null else item.imagePath,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                placeholderIcon = if (item.isAudioMemo) MindCoreIcons.GraphicEq else MindCoreIcons.Reminder
            )
            // Bottom scrim for readable text over images using inverseSurface role.
            // Reaches full-opacity inverseSurface before the title band so the
            // high-luminance inverseOnSurface title keeps >= 4.5:1 over any image.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.28f to MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.55f),
                                0.46f to MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.94f),
                                0.66f to MaterialTheme.colorScheme.inverseSurface,
                                1.0f to MaterialTheme.colorScheme.inverseSurface
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MindCoreChip(
                    label = item.timeLabel,
                    leadingIcon = MindCoreIcons.Timer,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun RetryFailedBanner(
    failedCount: Int,
    onRetryAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MindCoreShapeTokens.Box,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MindCoreIcon(
                    imageVector = MindCoreIcons.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "$failedCount failed analysis",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onRetryAll,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp)
            ) {
                Text(
                    text = "Retry",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

