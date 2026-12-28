package com.mindcore.oss.ui.compose.components

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mindcore.oss.settings.CustomCategoryPrefs
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import com.mindcore.oss.ui.compose.theme.rememberReducedMotionEnabled
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Clean, helpful empty state used across Home, Reminders, Collections, and pickers.
 */
@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MindCoreShapeTokens.Card,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                MindCoreIcon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!actionLabel.isNullOrBlank() && onActionClick != null) {
                val interactionSource = remember { MutableInteractionSource() }
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onActionClick,
                    interactionSource = interactionSource,
                    modifier = Modifier
                        .height(48.dp)
                        .expressivePressScale(interactionSource)
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

/**
 * MindCore standard chip: 32.dp tall, 8.dp corners.
 * When [onClick] is null, the chip is strictly read-only / non-clickable (no ripple).
 */
@Composable
fun MindCoreChip(
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer
) {
    val interactionSource = remember { MutableInteractionSource() }
    val clickModifier = if (onClick != null) {
        Modifier
            .expressivePressScale(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .height(32.dp)
            .clip(MindCoreShapeTokens.Chip)
            .then(clickModifier),
        shape = MindCoreShapeTokens.Chip,
        color = containerColor,
        contentColor = contentColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIcon != null) {
                MindCoreIcon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = contentColor
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Unified filled memory/reminder feed card used across Home, Search, and Collections.
 * Supports optional multi-select mode, long-press gesture, category/tag pills, and audio icon.
 */
private const val MEMORY_MULTI_SELECT_HOLD_MS = 400L
private const val MEMORY_MULTI_SELECT_HOLD_GUARD_MS = MEMORY_MULTI_SELECT_HOLD_MS - 40L

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryFeedCard(
    title: String,
    summary: String,
    imagePath: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier,
    isAudioMemo: Boolean = false,
    audioPath: String? = null,
    categoryTag: String? = null,
    tags: List<String> = emptyList(),
    isSelected: Boolean = false,
    selectionMode: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    bottomStartContent: (@Composable () -> Unit)? = null
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val haptics = LocalHapticFeedback.current
    var isHolding by remember { mutableStateOf(false) }

    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnLongClick by rememberUpdatedState(onLongClick)

    val containerColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180),
        label = "memory_card_container"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180),
        label = "memory_card_border"
    )
    val targetScale = when {
        isHolding -> 0.965f
        isSelected -> 0.988f
        else -> 1f
    }
    val scale by animateFloatAsState(
        targetValue = if (reducedMotion) 1f else targetScale,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 140),
        label = "memory_card_scale"
    )

    val gestureModifier = if (onLongClick != null || selectionMode) {
        Modifier.pointerInput(selectionMode) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                if (selectionMode || latestOnLongClick == null) {
                    isHolding = true
                    val up = waitForUpOrCancellation()
                    isHolding = false
                    if (up != null && !up.isConsumed) {
                        up.consume()
                        latestOnClick()
                    }
                } else {
                    isHolding = true
                    val startMs = SystemClock.uptimeMillis()
                    var released = false
                    var cancelled = false
                    val pointerChange = withTimeoutOrNull(MEMORY_MULTI_SELECT_HOLD_MS) {
                        val up = waitForUpOrCancellation()
                        if (up != null) {
                            released = true
                            up
                        } else {
                            cancelled = true
                            null
                        }
                    }
                    isHolding = false
                    when {
                        released && pointerChange != null && !pointerChange.isConsumed -> {
                            pointerChange.consume()
                            latestOnClick()
                        }
                        !cancelled && pointerChange == null &&
                            (SystemClock.uptimeMillis() - startMs) >= MEMORY_MULTI_SELECT_HOLD_GUARD_MS -> {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            latestOnLongClick?.invoke()
                            waitForUpOrCancellation()?.consume()
                        }
                    }
                }
            }
        }
    } else {
        val interactionSource = remember { MutableInteractionSource() }
        Modifier
            .expressivePressScale(interactionSource, pressedScale = 0.98f)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .then(if (isAudioMemo) Modifier else Modifier.heightIn(min = 188.dp))
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics(mergeDescendants = true) {
                if (selectionMode) {
                    selected = isSelected
                }
            }
            .clip(MindCoreShapeTokens.Card)
            .then(gestureModifier),
        shape = MindCoreShapeTokens.Card,
        border = if (isSelected) BorderStroke(2.5.dp, borderColor) else null,
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        if (isAudioMemo) {
            VoiceMemoCardBody(
                title = title,
                summary = summary,
                audioPath = audioPath,
                categoryTag = categoryTag,
                tags = tags,
                bottomStartContent = bottomStartContent,
                selectionMode = selectionMode,
                isSelected = isSelected
            )
        } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .heightIn(min = 188.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnimatedVisibility(
                        visible = selectionMode,
                        enter = fadeIn(animationSpec = tween(if (reducedMotion) 0 else 140)),
                        exit = fadeOut(animationSpec = tween(if (reducedMotion) 0 else 120))
                    ) {
                        MindCoreIcon(
                            imageVector = if (isSelected) {
                                MindCoreIcons.CheckCircle
                            } else {
                                MindCoreIcons.RadioButtonUnchecked
                            },
                            contentDescription = if (isSelected) "Selected" else "Not selected",
                            tint = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = remember(summary) { summary.replace(Regex("\\s+"), " ").trim() },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = if (bottomStartContent != null || selectionMode) 3 else 5,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val hasCategoryMeta = !categoryTag.isNullOrBlank()
                val visibleTags = remember(tags) { tags.take(2) }
                if (hasCategoryMeta || visibleTags.isNotEmpty() || bottomStartContent != null) {
                    val context = LocalContext.current
                    val categoryMeta = remember(categoryTag) {
                        if (categoryTag != null) {
                            CustomCategoryPrefs.getCategoryMeta(context, categoryTag.ifBlank { "other" })
                        } else {
                            null
                        }
                    }
                    val categoryDisplayLabel = remember(categoryMeta, categoryTag) {
                        if (categoryTag != null) {
                            categoryMeta?.name ?: CustomCategoryPrefs.displayLabel(categoryTag.ifBlank { "other" })
                        } else {
                            ""
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (categoryDisplayLabel.isNotBlank() || visibleTags.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (categoryDisplayLabel.isNotBlank()) {
                                    Surface(
                                        shape = MindCoreShapeTokens.Chip,
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (!categoryMeta?.emoji.isNullOrBlank()) {
                                                Text(
                                                    text = categoryMeta!!.emoji!!,
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            } else {
                                                MindCoreIcon(
                                                    imageVector = categoryIconForKey(categoryMeta?.iconKey),
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                            Text(
                                                text = categoryDisplayLabel,
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                visibleTags.forEach { tag ->
                                    Surface(
                                        shape = MindCoreShapeTokens.Chip,
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ) {
                                        Text(
                                            text = tag,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                        if (bottomStartContent != null) {
                            Box(contentAlignment = Alignment.CenterStart) {
                                bottomStartContent()
                            }
                        }
                    }
                }
            }
            MemoryImageOrPlaceholder(
                imagePath = imagePath,
                contentDescription = title,
                placeholderIcon = if (isAudioMemo) MindCoreIcons.GraphicEq else MindCoreIcons.Image,
                modifier = imageModifier
                    .width(164.dp)
                    .fillMaxHeight()
                    .heightIn(min = 188.dp)
            )
        }
        }
    }
}

/**
 * Compact voice-memo feed card body: title, two-line snippet, tag pills bottom-left and a
 * playback chip (play/pause + waveform + duration) bottom-right occupying one third of the width.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceMemoCardBody(
    title: String,
    summary: String,
    audioPath: String?,
    categoryTag: String?,
    tags: List<String>,
    bottomStartContent: (@Composable () -> Unit)?,
    selectionMode: Boolean,
    isSelected: Boolean
) {
    val colorScheme = MaterialTheme.colorScheme
    val playerState = rememberVoiceMemoPlayer(audioPath)
    val normalizedSummary = remember(summary) { summary.replace(Regex("\\s+"), " ").trim() }
    val visibleTags = remember(tags) { tags.take(2) }
    val hasChips = !categoryTag.isNullOrBlank() || visibleTags.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (selectionMode) {
            MindCoreIcon(
                imageVector = if (isSelected) MindCoreIcons.CheckCircle else MindCoreIcons.RadioButtonUnchecked,
                contentDescription = if (isSelected) "Selected" else "Not selected",
                tint = if (isSelected) colorScheme.primary else colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = if (isSelected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (normalizedSummary.isNotBlank()) {
            Text(
                text = normalizedSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isSelected) {
                    colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                } else {
                    colorScheme.onSurfaceVariant
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (hasChips) {
                FlowRow(
                    modifier = Modifier.weight(2f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VoiceMemoTagPills(
                        categoryTag = categoryTag,
                        tags = visibleTags
                    )
                }
            } else {
                Spacer(modifier = Modifier.weight(2f))
            }
            VoiceMemoPlayerChip(
                state = playerState,
                modifier = Modifier.weight(1f)
            )
        }
        // Status badge (Failed / Analyzing / Held) always gets its own line below tags and player.
        if (bottomStartContent != null) {
            Box(contentAlignment = Alignment.CenterStart) {
                bottomStartContent()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceMemoTagPills(
    categoryTag: String?,
    tags: List<String>
) {
    val context = LocalContext.current
    val categoryMeta = remember(categoryTag) {
        if (categoryTag != null) {
            CustomCategoryPrefs.getCategoryMeta(context, categoryTag.ifBlank { "other" })
        } else {
            null
        }
    }
    val categoryDisplayLabel = remember(categoryMeta, categoryTag) {
        if (categoryTag != null) {
            categoryMeta?.name ?: CustomCategoryPrefs.displayLabel(categoryTag.ifBlank { "other" })
        } else {
            ""
        }
    }
    if (categoryDisplayLabel.isNotBlank()) {
        Surface(
            shape = MindCoreShapeTokens.Chip,
            color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!categoryMeta?.emoji.isNullOrBlank()) {
                    Text(
                        text = categoryMeta!!.emoji!!,
                        style = MaterialTheme.typography.labelMedium
                    )
                } else {
                    MindCoreIcon(
                        imageVector = categoryIconForKey(categoryMeta?.iconKey),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Text(
                    text = categoryDisplayLabel,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
    tags.forEach { tag ->
        Surface(
            shape = MindCoreShapeTokens.Chip,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            Text(
                text = tag,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

/**
 * Empty-state card designed specifically to sit inside the official Material 3
 * `HorizontalMultiBrowseCarousel` on Home when there are zero upcoming reminders/tickets.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CarouselEmptyStateCard(
    modifier: Modifier = Modifier,
    title: String = "No tickets or reminders to notify",
    subtitle: String = "Upcoming events, tickets, and alerts will appear here",
    icon: ImageVector = MindCoreIcons.Reminder
) {
    Surface(
        modifier = modifier
            .fillMaxSize()
            .heightIn(min = 160.dp),
        shape = MindCoreShapeTokens.CarouselCard,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                MindCoreIcon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(26.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Reusable section header with left-aligned title and optional trailing pill/text action.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SectionActionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLargeEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!actionLabel.isNullOrBlank() && onActionClick != null) {
            TextButton(onClick = onActionClick) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/**
 * Selectable pill filter chip for category tabs (All / Tickets / Other, Upcoming / Past / All).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MindCoreFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val reducedMotion = rememberReducedMotionEnabled()
    val containerColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = androidx.compose.animation.core.tween(
            durationMillis = if (reducedMotion) 0 else 180
        ),
        label = "filter_chip_bg"
    )
    val contentColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = androidx.compose.animation.core.tween(
            durationMillis = if (reducedMotion) 0 else 180
        ),
        label = "filter_chip_fg"
    )
    Surface(
        modifier = modifier
            .height(36.dp)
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
                    modifier = Modifier.size(16.dp),
                    tint = contentColor
                )
            }
            Text(
                text = label,
                style = if (selected) {
                    MaterialTheme.typography.labelLargeEmphasized
                } else {
                    MaterialTheme.typography.labelLarge
                },
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Compact, concise M3 Expressive tonal notice banner (16.dp corners).
 * Ideal for Let's Chat's Cloud AI note below "Ask about your memories",
 * voice recorder permission hints, and inline status notices.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MindCoreInfoBanner(
    text: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    icon: ImageVector = MindCoreIcons.Info,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MindCoreShapeTokens.Box,
        color = containerColor,
        contentColor = contentColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = if (title.isNullOrBlank()) Alignment.CenterVertically else Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(contentColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                MindCoreIcon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = contentColor
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (!title.isNullOrBlank()) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = contentColor
                    )
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.9f)
                )
            }
            if (!actionLabel.isNullOrBlank() && onActionClick != null) {
                TextButton(onClick = onActionClick) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        color = contentColor
                    )
                }
            }
        }
    }
}

/**
 * Reusable M3 Expressive section card for Memory Detail (Summary, Ticket & Timing,
 * Collections, Extracted OCR, etc.) and shared screens.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MindCoreDetailSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    trailingContent: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MindCoreShapeTokens.Box,
        color = containerColor,
        contentColor = contentColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (icon != null) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(contentColor.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            MindCoreIcon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = contentColor
                            )
                        }
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (trailingContent != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    trailingContent()
                }
            }
            content()
        }
    }
}
