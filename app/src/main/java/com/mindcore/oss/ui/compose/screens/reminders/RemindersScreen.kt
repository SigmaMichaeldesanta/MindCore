package com.mindcore.oss.ui.compose.screens.reminders

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.mindcore.oss.ai.ScreenshotAnalysisWorker
import com.mindcore.oss.ui.compose.components.AddEditCategoryDialog
import com.mindcore.oss.ui.compose.components.DeleteReminderConfirmDialog
import com.mindcore.oss.ui.compose.components.EmptyStateCard
import com.mindcore.oss.ui.compose.components.MemoryImageOrPlaceholder
import com.mindcore.oss.ui.compose.components.MindCoreIcon
import com.mindcore.oss.ui.compose.components.MindCoreIcons
import com.mindcore.oss.ui.compose.components.MindCorePillActionButton
import com.mindcore.oss.ui.compose.components.MindCoreSnackbarHost
import com.mindcore.oss.ui.compose.components.MindCoreTopAppBar
import com.mindcore.oss.ui.compose.components.expressivePressScale
import com.mindcore.oss.ui.compose.navigation.SharedTransitionKeys
import com.mindcore.oss.ui.compose.screens.detail.CategoryPickerDialog
import com.mindcore.oss.ui.compose.theme.MindCoreMotionTokens
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import com.mindcore.oss.ui.compose.theme.rememberReducedMotionEnabled
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalSharedTransitionApi::class
)
@Composable
fun RemindersScreen(
    onOpenMemory: (memoryId: String, isNewlyAnalyzed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    refreshTrigger: Int = 0,
    onCreateReminderClick: (() -> Unit)? = null,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    viewModel: RemindersViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val snackbarHostState = remember { SnackbarHostState() }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var editingCategoryItem by remember { mutableStateOf<ReminderUiItem?>(null) }
    var pendingDeleteItem by remember { mutableStateOf<ReminderUiItem?>(null) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }

    val groupedSections = remember(uiState.reminders, uiState.selectedTab) {
        val visible = uiState.visibleReminders
        if (visible.isEmpty()) {
            emptyList()
        } else {
            val sectionOrder = listOf("today", "week", "later", "past")
            visible
                .groupBy { it.sectionKey }
                .entries
                .sortedBy { (key, _) -> sectionOrder.indexOf(key).takeIf { it >= 0 } ?: 99 }
                .map { (key, items) ->
                    ReminderSection(
                        key = key,
                        title = items.first().sectionTitle,
                        items = items
                    )
                }
        }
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
        runCatching {
            WorkManager.getInstance(context)
                .getWorkInfosByTagFlow(ScreenshotAnalysisWorker.TAG_ANALYSIS)
                .collectLatest { infos ->
                    if (infos.any { it.state == WorkInfo.State.SUCCEEDED || it.state == WorkInfo.State.FAILED }) {
                        viewModel.refresh()
                    }
                }
        }
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomPadding = 80.dp + navBarBottom + 24.dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            MindCoreTopAppBar(
                title = "Reminders",
                navigationIcon = {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.Reminder,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                },
                actions = {
                    val onNewReminder = {
                        if (onCreateReminderClick != null) {
                            onCreateReminderClick()
                        } else {
                            statusBanner = "Capture a ticket or note with a date to create a reminder."
                        }
                    }
                    RemindersNewSplitButton(
                        onNewClick = onNewReminder,
                        onAddCategoriesClick = { showAddCategoryDialog = true },
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
            )

            // Segmented pill tab row
            ReminderSegmentedTabs(
                selectedTab = uiState.selectedTab,
                onSelectTab = viewModel::selectTab,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = listBottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!uiState.isLoading && groupedSections.isEmpty()) {
                    item(
                        key = "reminders_empty",
                        contentType = "empty_state"
                    ) {
                        val (title, subtitle) = when (uiState.selectedTab) {
                            ReminderTab.UPCOMING ->
                                "No upcoming reminders" to "Dates detected from screenshots and tickets will show up here."
                            ReminderTab.PAST ->
                                "No past reminders" to "Completed and earlier event reminders will appear here."
                            ReminderTab.ALL ->
                                "No reminders yet" to "Capture an event ticket, booking, or note with a date to create a reminder."
                        }
                        EmptyStateCard(
                            icon = MindCoreIcons.Timer,
                            title = title,
                            subtitle = subtitle
                        )
                    }
                } else {
                    groupedSections.forEach { section ->
                        item(
                            key = "section_${section.key}",
                            contentType = "section_header"
                        ) {
                            ReminderSectionHeader(
                                title = section.title,
                                count = section.items.size,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }

                        items(
                            items = section.items,
                            key = { "reminder_${it.memoryId}" },
                            contentType = { "reminder_card" }
                        ) { item ->
                            val cardModifier = if (
                                sharedTransitionScope != null && animatedVisibilityScope != null
                            ) {
                                with(sharedTransitionScope) {
                                    Modifier.sharedBounds(
                                        sharedContentState = rememberSharedContentState(
                                            key = SharedTransitionKeys.memoryCardKey(item.memoryId)
                                        ),
                                        animatedVisibilityScope = animatedVisibilityScope
                                    )
                                }
                            } else {
                                Modifier
                            }

                            val imageModifier = if (
                                sharedTransitionScope != null && animatedVisibilityScope != null
                            ) {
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

                            ReminderCard(
                                item = item,
                                onClick = { onOpenMemory(item.memoryId, false) },
                                onToggleAlarm = {
                                    val next = !item.alarmEnabled
                                    viewModel.toggleAlarm(item, next)
                                    statusBanner = if (next) {
                                        "Alert enabled for ${item.title}"
                                    } else {
                                        "Alert muted for ${item.title}"
                                    }
                                },
                                onCategoryClick = { editingCategoryItem = item },
                                onDeleteClick = { pendingDeleteItem = item },
                                modifier = cardModifier,
                                imageModifier = imageModifier
                            )
                        }
                    }
                }
            }
        }

        LaunchedEffect(statusBanner) {
            val msg = statusBanner ?: return@LaunchedEffect
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short
            )
            statusBanner = null
        }
        MindCoreSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 80.dp + navBarBottom + 16.dp)
        )

        editingCategoryItem?.let { target ->
            CategoryPickerDialog(
                title = "Edit Category",
                categories = uiState.selectableCategories,
                selectedWire = target.categoryWire,
                onSelect = { wire ->
                    viewModel.updateReminderCategory(target, wire)
                    editingCategoryItem = null
                    statusBanner = "Category updated"
                },
                onAddCategory = { rawName ->
                    val result = viewModel.addCustomCategoryAndAssign(target, rawName)
                    if (result.first) {
                        editingCategoryItem = null
                        statusBanner = "Category added"
                    }
                    result
                },
                onDismiss = { editingCategoryItem = null }
            )
        }

        if (showAddCategoryDialog) {
            AddEditCategoryDialog(
                existingItem = null,
                onDismiss = { showAddCategoryDialog = false },
                onSave = { rawName, iconKey, emoji ->
                    val result = viewModel.addCustomCategory(rawName, iconKey, emoji)
                    if (result.first) {
                        showAddCategoryDialog = false
                        statusBanner = "Added category \"${rawName.trim()}\""
                    } else {
                        statusBanner = result.second ?: "Could not add category"
                    }
                }
            )
        }

        pendingDeleteItem?.let { target ->
            DeleteReminderConfirmDialog(
                title = target.title,
                onDismiss = { pendingDeleteItem = null },
                onConfirm = {
                    pendingDeleteItem = null
                    viewModel.deleteReminder(target)
                    statusBanner = "Reminder deleted"
                }
            )
        }
    }
}

@Composable
private fun RemindersNewSplitButton(
    onNewClick: () -> Unit,
    onAddCategoriesClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val reducedMotion = rememberReducedMotionEnabled()
    val leadingInteraction = remember { MutableInteractionSource() }
    val trailingInteraction = remember { MutableInteractionSource() }

    val chevronRotation by animateFloatAsState(
        targetValue = if (menuExpanded) 180f else 0f,
        animationSpec = if (reducedMotion) {
            tween(durationMillis = 0)
        } else {
            MindCoreMotionTokens.expressiveBounceFloat()
        },
        label = "split_chevron_rotation"
    )
    // Explicitly initialized corners (20.dp outer, 6.dp inner) — never starts as a flat square
    val trailingInnerCorner by animateDpAsState(
        targetValue = if (menuExpanded) 20.dp else 6.dp,
        animationSpec = if (reducedMotion) {
            tween(durationMillis = 0)
        } else {
            MindCoreMotionTokens.expressiveSlideDp()
        },
        label = "split_trailing_inner_corner"
    )
    val trailingContainerColor by animateColorAsState(
        targetValue = if (menuExpanded) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else MindCoreMotionTokens.FadeDurationMs),
        label = "split_trailing_bg"
    )
    val trailingContentColor by animateColorAsState(
        targetValue = if (menuExpanded) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSecondaryContainer
        },
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else MindCoreMotionTokens.FadeDurationMs),
        label = "split_trailing_fg"
    )

    val buttonHeight = 40.dp
    val outerRadius = 20.dp
    val innerRadius = 6.dp
    val leadingShape = RoundedCornerShape(
        topStart = outerRadius,
        bottomStart = outerRadius,
        topEnd = innerRadius,
        bottomEnd = innerRadius
    )
    val trailingShape = RoundedCornerShape(
        topStart = trailingInnerCorner,
        bottomStart = trailingInnerCorner,
        topEnd = outerRadius,
        bottomEnd = outerRadius
    )

    Box(modifier = modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onNewClick,
                shape = leadingShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                interactionSource = leadingInteraction,
                modifier = Modifier
                    .height(buttonHeight)
                    .expressivePressScale(leadingInteraction, pressedScale = 0.94f)
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MindCoreIcon(
                        imageVector = MindCoreIcons.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "New",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }

            Surface(
                onClick = { menuExpanded = !menuExpanded },
                shape = trailingShape,
                color = trailingContainerColor,
                contentColor = trailingContentColor,
                interactionSource = trailingInteraction,
                modifier = Modifier
                    .height(buttonHeight)
                    .width(40.dp)
                    .expressivePressScale(trailingInteraction, pressedScale = 0.92f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    MindCoreIcon(
                        imageVector = MindCoreIcons.ExpandMore,
                        contentDescription = "More reminder actions",
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer { rotationZ = chevronRotation }
                    )
                }
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            DropdownMenuItem(
                text = { Text("Add Categories") },
                leadingIcon = {
                    MindCoreIcon(
                        imageVector = MindCoreIcons.Label,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                onClick = {
                    menuExpanded = false
                    onAddCategoriesClick()
                }
            )
            DropdownMenuItem(
                text = { Text("New Reminder") },
                leadingIcon = {
                    MindCoreIcon(
                        imageVector = MindCoreIcons.AlarmAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                onClick = {
                    menuExpanded = false
                    onNewClick()
                }
            )
        }
    }
}

@Composable
private fun ReminderSegmentedTabs(
    selectedTab: ReminderTab,
    onSelectTab: (ReminderTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = remember { ReminderTab.entries }
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val reducedMotion = rememberReducedMotionEnabled()

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .height(40.dp)
        ) {
            val segmentWidth = maxWidth / tabs.size
            val targetOffsetX = segmentWidth * selectedIndex
            val indicatorOffsetX by animateDpAsState(
                targetValue = targetOffsetX,
                animationSpec = if (reducedMotion) {
                    tween(durationMillis = 0)
                } else {
                    MindCoreMotionTokens.expressiveSlideDp()
                },
                label = "reminder_tab_indicator_offset"
            )
            val isSliding = abs((indicatorOffsetX - targetOffsetX).value) > 1.5f
            val indicatorScaleX by animateFloatAsState(
                targetValue = if (isSliding && !reducedMotion) 1.07f else 1f,
                animationSpec = if (reducedMotion) {
                    tween(durationMillis = 0)
                } else {
                    MindCoreMotionTokens.expressiveBounceFloat()
                },
                label = "reminder_tab_indicator_stretch"
            )

            // Single continuous sliding pill indicator with M3 Expressive spring physics
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffsetX)
                    .size(width = segmentWidth, height = 40.dp)
                    .graphicsLayer {
                        scaleX = indicatorScaleX
                    }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )

            Row(modifier = Modifier.fillMaxSize()) {
                tabs.forEach { tab ->
                    val isSelected = selectedTab == tab
                    val interactionSource = remember { MutableInteractionSource() }
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = tween(durationMillis = if (reducedMotion) 0 else MindCoreMotionTokens.FadeDurationMs),
                        label = "tab_content_${tab.name}"
                    )
                    val labelScale by animateFloatAsState(
                        targetValue = if (isSelected && !reducedMotion) 1.05f else 1f,
                        animationSpec = if (reducedMotion) {
                            tween(durationMillis = 0)
                        } else {
                            MindCoreMotionTokens.expressiveBounceFloat()
                        },
                        label = "tab_scale_${tab.name}"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .expressivePressScale(interactionSource, pressedScale = 0.94f)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = { onSelectTab(tab) }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = contentColor,
                            maxLines = 1,
                            modifier = Modifier.graphicsLayer {
                                scaleX = labelScale
                                scaleY = labelScale
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderSectionHeader(
    title: String,
    count: Int,
    modifier: Modifier = Modifier
) {
    val countLabel = if (count == 1) "1 task" else "$count tasks"
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = countLabel,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderCard(
    item: ReminderUiItem,
    onClick: () -> Unit,
    onToggleAlarm: () -> Unit,
    onCategoryClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }

    val (priorityBg, priorityFg) = when (item.priority) {
        ReminderPriority.HIGH ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        ReminderPriority.MEDIUM ->
            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        ReminderPriority.LOW ->
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        ReminderPriority.PAST ->
            MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .expressivePressScale(interactionSource)
            .clip(MindCoreShapeTokens.Card)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            ),
        shape = MindCoreShapeTokens.Card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val alarmInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .expressivePressScale(alarmInteraction, enabled = !item.isPast, pressedScale = 0.85f)
                            .clip(CircleShape)
                            .background(
                                if (item.alarmEnabled && !item.isPast) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color.Transparent
                                }
                            )
                            .border(
                                width = 2.dp,
                                color = if (item.isPast) {
                                    MaterialTheme.colorScheme.outline
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                shape = CircleShape
                            )
                            .clickable(
                                enabled = !item.isPast,
                                interactionSource = alarmInteraction,
                                indication = null,
                                onClick = onToggleAlarm
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (item.alarmEnabled && !item.isPast) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.Check,
                                contentDescription = "Alert enabled",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = priorityBg,
                        contentColor = priorityFg
                    ) {
                        Text(
                            text = item.priority.label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = MindCoreShapeTokens.Chip,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.Timer,
                                contentDescription = null,
                                tint = if (item.isPast) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = item.dateTimeChipLabel,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val categoryInteraction = remember { MutableInteractionSource() }
                    Surface(
                        shape = MindCoreShapeTokens.Chip,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .expressivePressScale(categoryInteraction, pressedScale = 0.93f)
                            .clip(MindCoreShapeTokens.Chip)
                            .clickable(
                                interactionSource = categoryInteraction,
                                indication = ripple(),
                                onClick = onCategoryClick
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.Label,
                                contentDescription = "Edit category",
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = item.categoryLabel,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val deleteInteraction = remember { MutableInteractionSource() }
                    Surface(
                        shape = MindCoreShapeTokens.Chip,
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier
                            .expressivePressScale(deleteInteraction, pressedScale = 0.93f)
                            .clip(MindCoreShapeTokens.Chip)
                            .clickable(
                                interactionSource = deleteInteraction,
                                indication = ripple(),
                                onClick = onDeleteClick
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Delete",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (!item.imagePath.isNullOrBlank()) {
                MemoryImageOrPlaceholder(
                    imagePath = item.imagePath,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    shape = MindCoreShapeTokens.Box,
                    modifier = Modifier
                        .width(108.dp)
                        .height(126.dp)
                        .then(imageModifier)
                )
            }
        }
    }
}
