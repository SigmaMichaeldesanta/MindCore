package com.mindcore.oss.ui.compose.components

import android.icu.text.BreakIterator
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Fastfood
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalGroceryStore
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mindcore.oss.settings.CustomCategoryItem
import com.mindcore.oss.settings.CustomCategoryPrefs
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import java.util.Locale

/**
 * Shared Material 3 confirmation dialog for deleting one or more memories.
 * Reused by both HomeScreen multi-select and MemoryDetailScreen.
 */
@Composable
fun DeleteMemoryConfirmDialog(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val noun = if (count == 1) "memory" else "memories"
    ConfirmDeleteDialog(
        title = "Delete $count $noun?",
        message = "This permanently removes the selected $noun and any local captures associated with them.",
        onDismiss = onDismiss,
        onConfirm = onConfirm
    )
}

/**
 * Shared Material 3 confirmation dialog for deleting only a reminder/alarm while keeping
 * the underlying memory card intact. Reused by RemindersScreen and MemoryDetailScreen.
 */
@Composable
fun DeleteReminderConfirmDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    ConfirmDeleteDialog(
        title = "Delete reminder?",
        message = "This removes the reminder and cancels the alarm for \"$title\". Your memory card will stay.",
        onDismiss = onDismiss,
        onConfirm = onConfirm
    )
}

/**
 * Shared Material 3 confirmation dialog for deleting all tasks attached to a memory card
 * while keeping the memory itself intact. Reused by MemoryDetailScreen and TasksScreen.
 */
@Composable
fun DeleteTasksConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    ConfirmDeleteDialog(
        title = "Do you really want to delete all these tasks?",
        message = "This removes all tasks from this memory while keeping the memory itself.",
        onDismiss = onDismiss,
        onConfirm = onConfirm
    )
}

@Composable
private fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MindCoreShapeTokens.Dialog,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            MindCoreIcon(
                imageVector = MindCoreIcons.Delete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("Delete")
            }
        }
    )
}

/**
 * Maps a persisted `CustomCategoryPrefs.AVAILABLE_ICON_KEYS` entry to a crisp Material vector icon.
 */
fun categoryIconForKey(iconKey: String?): ImageVector {
    return when (iconKey?.lowercase()) {
        // General
        "label" -> MindCoreIcons.Label
        "star" -> Icons.Rounded.Star
        "bookmark" -> Icons.Rounded.Bookmark
        "home" -> MindCoreIcons.Home
        "alarm" -> MindCoreIcons.Alarm
        "check" -> MindCoreIcons.TaskAlt
        "folder" -> Icons.Rounded.Folder

        // Health & Fitness
        "health" -> Icons.Rounded.HealthAndSafety
        "heart" -> Icons.Rounded.Favorite
        "fitness" -> Icons.Rounded.FitnessCenter
        "medication" -> Icons.Rounded.Medication
        "spa" -> Icons.Rounded.Spa
        "sleep" -> Icons.Rounded.Bedtime

        // Food & Drink
        "food" -> Icons.Rounded.Fastfood
        "coffee" -> Icons.Rounded.LocalCafe
        "grocery" -> Icons.Rounded.LocalGroceryStore
        "dining" -> Icons.Rounded.Restaurant
        "cooking" -> Icons.Rounded.Kitchen

        // Shopping & Money
        "shopping" -> Icons.Rounded.ShoppingBag
        "cart" -> Icons.Rounded.ShoppingCart
        "shopping_list" -> Icons.Rounded.Checklist
        "finance" -> Icons.Rounded.AccountBalanceWallet
        "receipt" -> Icons.Rounded.ReceiptLong
        "card" -> Icons.Rounded.CreditCard
        "savings" -> Icons.Rounded.Savings

        // Work & Study
        "work" -> Icons.Rounded.Work
        "school" -> Icons.Rounded.School
        "book" -> Icons.Rounded.AutoStories
        "science" -> Icons.Rounded.Science
        "notes" -> Icons.Rounded.Description
        "document" -> Icons.Rounded.Description
        "tech" -> MindCoreIcons.Memory

        // Travel & Places
        "flight" -> MindCoreIcons.Flight
        "train" -> MindCoreIcons.Train
        "car" -> Icons.Rounded.DirectionsCar
        "hotel" -> Icons.Rounded.Hotel
        "place" -> Icons.Rounded.LocationOn
        "travel" -> Icons.Rounded.Luggage

        // Media & Life
        "event" -> MindCoreIcons.CalendarToday
        "concert" -> MindCoreIcons.ConfirmationNumber
        "music" -> Icons.Rounded.MusicNote
        "movie" -> Icons.Rounded.Movie
        "camera" -> Icons.Rounded.CameraAlt
        "game" -> Icons.Rounded.SportsEsports
        "pets" -> Icons.Rounded.Pets
        "chat" -> MindCoreIcons.ChatBubble
        "mic" -> MindCoreIcons.Mic

        else -> MindCoreIcons.Label
    }
}

@Composable
fun CategoryBadge(
    iconKey: String?,
    emoji: String?,
    containerColor: Color,
    contentColor: Color,
    sizeDp: Int = 40
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier.size(sizeDp.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            val trimmedEmoji = emoji?.trim().orEmpty()
            if (trimmedEmoji.isNotEmpty()) {
                Text(
                    text = trimmedEmoji,
                    fontSize = (sizeDp * 0.48f).sp
                )
            } else {
                MindCoreIcon(
                    imageVector = categoryIconForKey(iconKey),
                    contentDescription = null,
                    modifier = Modifier.size((sizeDp * 0.52f).dp)
                )
            }
        }
    }
}

/**
 * Single shared Material 3 dialog for creating or editing a category with icon or emoji.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditCategoryDialog(
    existingItem: CustomCategoryItem? = null,
    onDismiss: () -> Unit,
    onSave: (name: String, iconKey: String?, emoji: String?) -> Unit
) {
    var name by remember(existingItem) { mutableStateOf(existingItem?.name.orEmpty()) }
    var useEmoji by remember(existingItem) {
        mutableStateOf(!existingItem?.emoji.isNullOrBlank())
    }
    var selectedIconKey by remember(existingItem) {
        mutableStateOf(existingItem?.iconKey ?: CustomCategoryPrefs.AVAILABLE_ICON_KEYS.first())
    }
    var emojiText by remember(existingItem) {
        mutableStateOf(singleGraphemeOrEmpty(existingItem?.emoji.orEmpty()))
    }
    var nameError by remember { mutableStateOf<String?>(null) }

    val iconKeys = remember { CustomCategoryPrefs.AVAILABLE_ICON_KEYS }
    val previewEmoji = if (useEmoji) emojiText.trim().takeIf { it.isNotEmpty() } else null
    val previewIconKey = if (useEmoji && previewEmoji != null) null else selectedIconKey

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MindCoreShapeTokens.Dialog,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CategoryBadge(
                    iconKey = previewIconKey,
                    emoji = previewEmoji,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    sizeDp = 44
                )
                Text(
                    text = if (existingItem == null) "Add New Category" else "Edit Category",
                    style = MaterialTheme.typography.headlineSmall
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ClearFocusOnImeHidden()
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = null
                    },
                    label = { Text("Category name") },
                    placeholder = { Text("e.g. Homework") },
                    singleLine = true,
                    isError = nameError != null,
                    supportingText = nameError?.let { msg -> { Text(msg) } },
                    shape = MindCoreShapeTokens.Field,
                    modifier = Modifier.fillMaxWidth()
                )

                // Segmented toggle: Icons vs Emoji
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val iconSelected = !useEmoji
                        Surface(
                            shape = CircleShape,
                            color = if (iconSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            contentColor = if (iconSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .clickable { useEmoji = false }
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Icons",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = if (useEmoji) MaterialTheme.colorScheme.primary else Color.Transparent,
                            contentColor = if (useEmoji) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .clickable { useEmoji = true }
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Emoji",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }

                if (useEmoji) {
                    OutlinedTextField(
                        value = emojiText,
                        onValueChange = { input ->
                            emojiText = singleGraphemeOrEmpty(input)
                        },
                        label = { Text("Enter or paste emoji") },
                        placeholder = { Text("e.g. \uD83D\uDCDA  \uD83D\uDED2  ✈️") },
                        singleLine = true,
                        shape = MindCoreShapeTokens.Field,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val columns = 5
                        val spacing = 8.dp
                        val cellSize = ((maxWidth - spacing * (columns - 1).toFloat()) / columns.toFloat())
                            .coerceIn(44.dp, 52.dp)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(
                                space = spacing,
                                alignment = Alignment.CenterHorizontally
                            ),
                            verticalArrangement = Arrangement.spacedBy(spacing),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            iconKeys.forEach { key ->
                                val isSelected = selectedIconKey == key
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    },
                                    contentColor = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier
                                        .size(cellSize)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { selectedIconKey = key }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        MindCoreIcon(
                                            imageVector = categoryIconForKey(key),
                                            contentDescription = key,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedName = name.trim()
                    if (trimmedName.isEmpty()) {
                        nameError = "Please enter a category name"
                    } else {
                        val finalEmoji = if (useEmoji) {
                            singleGraphemeOrEmpty(emojiText).takeIf { it.isNotEmpty() }
                        } else {
                            null
                        }
                        val finalIconKey = if (finalEmoji == null) selectedIconKey else null
                        onSave(trimmedName, finalIconKey, finalEmoji)
                    }
                },
                enabled = name.isNotBlank()
            ) {
                Text(if (existingItem == null) "Add" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Keeps only the first user-perceived character (grapheme cluster) so the field accepts
 * a single letter or one emoji, including multi-codepoint emoji such as flags or ZWJ sequences.
 */
private fun singleGraphemeOrEmpty(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
    iterator.setText(trimmed)
    val firstEnd = iterator.next()
    return if (firstEnd > 0) trimmed.substring(0, firstEnd) else ""
}
