package com.mindcore.oss.ui.compose.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mindcore.oss.settings.CustomCategoryPrefs
import com.mindcore.oss.settings.FilterBarItem
import com.mindcore.oss.ui.compose.components.CategoryBadge
import com.mindcore.oss.ui.compose.components.EmptyStateCard
import com.mindcore.oss.ui.compose.components.MindCoreIcon
import com.mindcore.oss.ui.compose.components.MindCoreIcons
import com.mindcore.oss.ui.compose.components.MindCorePillActionButton
import com.mindcore.oss.ui.compose.components.MindCoreTopAppBar
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val FilterBarRowHeight = 64.dp
private val FilterBarRowSpacing = 10.dp

@Composable
internal fun EditFilterBarScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val rowStepPx = with(density) { (FilterBarRowHeight + FilterBarRowSpacing).toPx() }

    var items by remember { mutableStateOf<List<FilterBarItem>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragOffsetPx by remember { mutableStateOf(0f) }

    LaunchedEffect(Unit) {
        items = withContext(Dispatchers.IO) {
            CustomCategoryPrefs.getFilterBarItems(context)
        }
        loaded = true
    }

    fun persistOrder(next: List<FilterBarItem>) {
        items = next
        CustomCategoryPrefs.saveFilterBarOrder(context, next.map { it.key })
    }

    fun closeAndPersist() {
        CustomCategoryPrefs.saveFilterBarOrder(context, items.map { it.key })
        onClose()
    }

    BackHandler { closeAndPersist() }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        MindCoreTopAppBar(
            title = "Edit Filter Bar",
            navigationIcon = {
                IconButton(onClick = { closeAndPersist() }) {
                    MindCoreIcon(
                        imageVector = MindCoreIcons.Close,
                        contentDescription = "Close"
                    )
                }
            },
            actions = {
                MindCorePillActionButton(
                    label = "Done",
                    onClick = { closeAndPersist() },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = 28.dp + navBarBottom
                    )
                ),
            verticalArrangement = Arrangement.spacedBy(FilterBarRowSpacing)
        ) {
            Text(
                text = "Drag to reorder categories on the Home filter bar. Tap the trash icon to remove a category from the bar without deleting it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )

            FilterBarPreviewCard(items = items)

            if (loaded && items.isEmpty()) {
                EmptyStateCard(
                    icon = MindCoreIcons.FilterList,
                    title = "Filter bar is empty",
                    subtitle = "Use the + button on Home to add categories back to the filter bar."
                )
            } else {
                items.forEach { item ->
                    key(item.key) {
                        val isDragging = draggingKey == item.key
                        FilterBarEditorRow(
                            item = item,
                            isDragging = isDragging,
                            translationY = if (isDragging) dragOffsetPx else 0f,
                            onRemove = {
                                if (draggingKey == item.key) {
                                    draggingKey = null
                                    dragOffsetPx = 0f
                                }
                                val next = items.filterNot { it.key == item.key }
                                items = next
                                CustomCategoryPrefs.removeFilterBarItem(context, item.key)
                            },
                            dragHandleModifier = Modifier.pointerInput(item.key) {
                                detectDragGestures(
                                    onDragStart = {
                                        draggingKey = item.key
                                        dragOffsetPx = 0f
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDragEnd = {
                                        draggingKey = null
                                        dragOffsetPx = 0f
                                        CustomCategoryPrefs.saveFilterBarOrder(
                                            context,
                                            items.map { it.key }
                                        )
                                    },
                                    onDragCancel = {
                                        draggingKey = null
                                        dragOffsetPx = 0f
                                        CustomCategoryPrefs.saveFilterBarOrder(
                                            context,
                                            items.map { it.key }
                                        )
                                    }
                                ) { change, dragAmount ->
                                    change.consume()
                                    dragOffsetPx += dragAmount.y
                                    val current = items
                                    val from = current.indexOfFirst { it.key == item.key }
                                    if (from < 0) return@detectDragGestures
                                    if (dragOffsetPx > rowStepPx / 2f && from < current.lastIndex) {
                                        val next = current.toMutableList().apply {
                                            add(from + 1, removeAt(from))
                                        }
                                        items = next
                                        dragOffsetPx -= rowStepPx
                                        CustomCategoryPrefs.saveFilterBarOrder(
                                            context,
                                            next.map { it.key }
                                        )
                                    } else if (dragOffsetPx < -rowStepPx / 2f && from > 0) {
                                        val next = current.toMutableList().apply {
                                            add(from - 1, removeAt(from))
                                        }
                                        items = next
                                        dragOffsetPx += rowStepPx
                                        CustomCategoryPrefs.saveFilterBarOrder(
                                            context,
                                            next.map { it.key }
                                        )
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterBarPreviewCard(
    items: List<FilterBarItem>,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MindCoreShapeTokens.Box,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Home filter bar preview",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PreviewFilterChip(label = "All", selected = true)
                items.forEach { item ->
                    val label = if (!item.emoji.isNullOrBlank()) {
                        "${item.emoji} ${item.name}"
                    } else {
                        item.name
                    }
                    PreviewFilterChip(
                        label = label,
                        selected = false
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewFilterChip(
    label: String,
    selected: Boolean
) {
    Surface(
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun FilterBarEditorRow(
    item: FilterBarItem,
    isDragging: Boolean,
    translationY: Float,
    onRemove: () -> Unit,
    dragHandleModifier: Modifier,
    modifier: Modifier = Modifier
) {
    val containerColor = if (isDragging) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(FilterBarRowHeight)
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer { this.translationY = translationY }
            .clip(MindCoreShapeTokens.Box),
        shape = MindCoreShapeTokens.Box,
        color = containerColor,
        border = if (isDragging) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
        shadowElevation = if (isDragging) 6.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CategoryBadge(
                iconKey = item.iconKey,
                emoji = item.emoji,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(40.dp)
            ) {
                MindCoreIcon(
                    imageVector = MindCoreIcons.Delete,
                    contentDescription = "Remove ${item.name} from filter bar",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            Box(
                modifier = dragHandleModifier
                    .size(44.dp)
                    .clip(CircleShape),
                contentAlignment = Alignment.Center
            ) {
                MindCoreIcon(
                    imageVector = MindCoreIcons.DragHandle,
                    contentDescription = "Reorder ${item.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
