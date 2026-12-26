package com.mindcore.oss.ui.compose.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mindcore.oss.ui.compose.navigation.MindCoreDestination
import com.mindcore.oss.ui.compose.theme.MindCoreMotionTokens
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import com.mindcore.oss.ui.compose.theme.rememberReducedMotionEnabled
import kotlin.math.abs

/**
 * Scroll-linked visibility state for Settings and Memory Card top/bottom bars.
 * - Always visible when at the top of the list or when a control is focused.
 * - Slides off-screen on downward scroll and returns on any upward scroll.
 */
@Stable
class HideOnScrollState(
    initialVisible: Boolean = true
) {
    private var _visible by mutableStateOf(initialVisible)
    private var _pinnedVisible by mutableStateOf(true)

    val visible: Boolean
        get() = _pinnedVisible || _visible

    fun show() {
        _visible = true
    }

    fun setPinnedVisible(pinned: Boolean) {
        _pinnedVisible = pinned
        if (pinned) {
            _visible = true
        }
    }

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            val deltaY = available.y
            when {
                _pinnedVisible -> _visible = true
                deltaY < -6f -> _visible = false
                deltaY > 2f -> _visible = true
            }
            return Offset.Zero
        }
    }
}

@Composable
fun rememberHideOnScrollState(
    isTopOfList: Boolean = true,
    isFocused: Boolean = false
): HideOnScrollState {
    val state = remember { HideOnScrollState(initialVisible = true) }
    state.setPinnedVisible(isTopOfList || isFocused)
    return state
}

/**
 * MindCore top app bar: 64.dp tall on surface, edge-to-edge with top status bar inset padding,
 * titleLarge title, 48.dp icon buttons, optional 200ms hide-on-scroll (instant when reduced motion).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MindCoreTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    visible: Boolean = true
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val duration = if (reducedMotion) 0 else MindCoreMotionTokens.BarHideDurationMs

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            animationSpec = tween(durationMillis = duration),
            initialOffsetY = { -it }
        ),
        exit = slideOutVertically(
            animationSpec = tween(durationMillis = duration),
            targetOffsetY = { -it }
        ),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .height(64.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (navigationIcon != null) {
                    Box(contentAlignment = Alignment.Center) {
                        navigationIcon()
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                } else {
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    content = actions
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
        }
    }
}

/**
 * MindCore bottom navigation bar: 80.dp tall on surfaceContainer, edge-to-edge with bottom
 * system inset padding, 64x32.dp secondaryContainer active pill indicator, 4 destinations.
 * Supports 200ms hide-on-scroll (instant when reduced motion enabled).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MindCoreNavigationBar(
    currentDestination: MindCoreDestination,
    onDestinationSelected: (MindCoreDestination) -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = true
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val duration = if (reducedMotion) 0 else MindCoreMotionTokens.BarHideDurationMs
    val destinations = remember { MindCoreDestination.entries }
    val selectedIndex = destinations.indexOf(currentDestination).coerceAtLeast(0)

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            animationSpec = tween(durationMillis = duration),
            initialOffsetY = { it }
        ),
        exit = slideOutVertically(
            animationSpec = tween(durationMillis = duration),
            targetOffsetY = { it }
        ),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 3.dp
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(80.dp)
            ) {
                val tabWidth = maxWidth / destinations.size
                val indicatorWidth = 64.dp
                val indicatorHeight = 32.dp
                val targetOffsetX = tabWidth * selectedIndex + (tabWidth - indicatorWidth) / 2f

                val indicatorOffsetX by animateDpAsState(
                    targetValue = targetOffsetX,
                    animationSpec = if (reducedMotion) {
                        tween(durationMillis = 0)
                    } else {
                        MindCoreMotionTokens.expressiveSlideDp()
                    },
                    label = "nav_pill_offset"
                )
                val isSliding = abs((indicatorOffsetX - targetOffsetX).value) > 1.5f
                val indicatorStretchX by animateFloatAsState(
                    targetValue = if (isSliding && !reducedMotion) 1.18f else 1f,
                    animationSpec = if (reducedMotion) {
                        tween(durationMillis = 0)
                    } else {
                        MindCoreMotionTokens.expressiveBounceFloat()
                    },
                    label = "nav_pill_stretch"
                )

                // Single continuous sliding pill indicator — zero double-pill glitch or overlap
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffsetX, y = 12.dp)
                        .size(width = indicatorWidth, height = indicatorHeight)
                        .graphicsLayer {
                            scaleX = indicatorStretchX
                        }
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                )

                Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                    destinations.forEach { destination ->
                        val isSelected = destination == currentDestination
                        val icon = when (destination) {
                            MindCoreDestination.Memories -> MindCoreIcons.Home
                            MindCoreDestination.Reminders -> MindCoreIcons.Reminder
                            MindCoreDestination.Collections -> MindCoreIcons.CollectionsBookmark
                            MindCoreDestination.Settings -> MindCoreIcons.Settings
                        }
                        val interactionSource = remember { MutableInteractionSource() }
                        val iconColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180),
                            label = "nav_icon_color_${destination.name}"
                        )
                        val textColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180),
                            label = "nav_text_color_${destination.name}"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (isSelected && !reducedMotion) 1.08f else 1f,
                            animationSpec = if (reducedMotion) {
                                tween(durationMillis = 0)
                            } else {
                                MindCoreMotionTokens.expressiveBounceFloat()
                            },
                            label = "nav_icon_scale_${destination.name}"
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .semantics { selected = isSelected }
                                .expressivePressScale(interactionSource, pressedScale = 0.92f)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.Tab,
                                    onClick = { onDestinationSelected(destination) }
                                )
                                .padding(top = 12.dp, bottom = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(width = indicatorWidth, height = indicatorHeight),
                                contentAlignment = Alignment.Center
                            ) {
                                MindCoreIcon(
                                    imageVector = icon,
                                    contentDescription = destination.label,
                                    tint = iconColor,
                                    modifier = Modifier
                                        .size(24.dp)
                                        .graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        }
                                )
                            }
                            Text(
                                text = destination.label,
                                style = if (isSelected) {
                                    MaterialTheme.typography.labelMediumEmphasized
                                } else {
                                    MaterialTheme.typography.labelMedium
                                },
                                color = textColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact pill action button used in top bars ("Let's Chat", "New") and section headers ("See All").
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MindCorePillActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .height(40.dp)
            .clip(MindCoreShapeTokens.Pill)
            .expressivePressScale(interactionSource, pressedScale = 0.96f)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            ),
        shape = MindCoreShapeTokens.Pill,
        color = containerColor,
        contentColor = contentColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIcon != null) {
                MindCoreIcon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = contentColor
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Stitch pill search bar: 56.dp tall on surfaceContainerHigh with leading search icon,
 * optional clear button, and optional trailing icon slot (e.g., mic).
 */
@Composable
fun MindCoreSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Search memories...",
    onSearch: (() -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp),
        shape = MindCoreShapeTokens.Pill,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MindCoreIcon(
                imageVector = MindCoreIcons.Search,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(12.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { onSearch?.invoke() }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    MindCoreIcon(
                        imageVector = MindCoreIcons.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (trailingAction != null) {
                trailingAction()
            }
        }
    }
}

/**
 * Floating M3 Expressive multi-select dock matching Stitch `mindcore_memories_multi_select_mode`.
 * Hovering pill toolbar `16.dp` above bottom edge with `16.dp` horizontal margins,
 * `surfaceContainerHighest` container (adapts cleanly to Light, Dark, and Dynamic Material You
 * without a harsh inverted slab in dark mode), `primaryContainer` count pill, Select All,
 * destructive Delete circle (`errorContainer` / `onErrorContainer`), and Cancel buttons.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MindCoreMultiSelectDock(
    visible: Boolean,
    selectedCount: Int,
    allSelected: Boolean,
    onSelectAllToggle: () -> Unit,
    onDeleteClick: () -> Unit,
    onCancelClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val duration = if (reducedMotion) 0 else MindCoreMotionTokens.DockSlideDurationMs

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            animationSpec = tween(durationMillis = duration),
            initialOffsetY = { it + it / 2 }
        ) + fadeIn(animationSpec = tween(durationMillis = duration)),
        exit = slideOutVertically(
            animationSpec = tween(durationMillis = duration),
            targetOffsetY = { it + it / 2 }
        ) + fadeOut(animationSpec = tween(durationMillis = duration)),
        modifier = modifier
    ) {
        val deleteEnabled = selectedCount > 0
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .height(64.dp),
            shape = MindCoreShapeTokens.Pill,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            ),
            shadowElevation = 6.dp,
            tonalElevation = 6.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Count pill
                Surface(
                    shape = MindCoreShapeTokens.Pill,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Text(
                        text = "$selectedCount selected",
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        maxLines = 1
                    )
                }

                // Action buttons: Select All, Delete (destructive circle), Cancel
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = onSelectAllToggle) {
                        MindCoreIcon(
                            imageVector = if (allSelected) MindCoreIcons.CheckCircle else MindCoreIcons.SelectAll,
                            contentDescription = if (allSelected) "Deselect all" else "Select all",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    val deleteInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                MaterialTheme.colorScheme.errorContainer.copy(
                                    alpha = if (deleteEnabled) 1f else 0.45f
                                )
                            )
                            .expressivePressScale(deleteInteraction, enabled = deleteEnabled, pressedScale = 0.92f)
                            .clickable(
                                enabled = deleteEnabled,
                                interactionSource = deleteInteraction,
                                indication = ripple(),
                                onClick = onDeleteClick
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Delete,
                            contentDescription = "Delete selected",
                            modifier = Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.onErrorContainer.copy(
                                alpha = if (deleteEnabled) 1f else 0.5f
                            )
                        )
                    }
                    IconButton(onClick = onCancelClick) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.Close,
                            contentDescription = "Cancel selection",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

/**
 * Dynamically colored bottom status/notification banner matching Material You and light/dark themes.
 * Uses `primaryContainer` / `onPrimaryContainer` instead of a harsh `inverseSurface` slab.
 */
@Composable
fun MindCoreStatusBanner(
    message: String?,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val duration = if (reducedMotion) 0 else MindCoreMotionTokens.DockSlideDurationMs
    var lastMessage by remember { mutableStateOf(message.orEmpty()) }
    if (!message.isNullOrBlank()) {
        lastMessage = message
    }

    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = slideInVertically(
            animationSpec = tween(durationMillis = duration),
            initialOffsetY = { it / 2 }
        ) + fadeIn(animationSpec = tween(durationMillis = duration)),
        exit = slideOutVertically(
            animationSpec = tween(durationMillis = duration),
            targetOffsetY = { it / 2 }
        ) + fadeOut(animationSpec = tween(durationMillis = duration)),
        modifier = modifier
    ) {
        Surface(
            shape = MindCoreShapeTokens.Box,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
            ),
            shadowElevation = 6.dp,
            tonalElevation = 3.dp
        ) {
            Text(
                text = lastMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }
}
