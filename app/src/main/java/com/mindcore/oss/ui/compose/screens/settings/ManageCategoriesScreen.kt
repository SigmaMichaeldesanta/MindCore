package com.mindcore.oss.ui.compose.screens.settings

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mindcore.oss.settings.CustomCategoryItem
import com.mindcore.oss.settings.CustomCategoryPrefs
import com.mindcore.oss.ui.compose.components.EmptyStateCard
import com.mindcore.oss.ui.compose.components.MindCoreIcon
import com.mindcore.oss.ui.compose.components.MindCoreIcons
import com.mindcore.oss.ui.compose.components.MindCoreMultiSelectDock
import com.mindcore.oss.ui.compose.components.MindCorePillActionButton
import com.mindcore.oss.ui.compose.components.MindCoreSearchBar
import com.mindcore.oss.ui.compose.components.MindCoreStatusBanner
import com.mindcore.oss.ui.compose.components.MindCoreTopAppBar
import com.mindcore.oss.ui.compose.components.expressivePressScale
import com.mindcore.oss.ui.compose.theme.MindCoreMotionTokens
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val CATEGORY_MULTI_SELECT_HOLD_MS = 400L
private const val CATEGORY_MULTI_SELECT_HOLD_GUARD_MS = CATEGORY_MULTI_SELECT_HOLD_MS - 40L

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

private fun builtInIconKeyForSlug(slug: String): String {
    return when (slug.lowercase()) {
        "event_ticket", "ticket" -> "flight"
        "reminder" -> "alarm"
        "event" -> "event"
        "concert" -> "concert"
        "shopping" -> "shopping"
        "shopping_list" -> "shopping_list"
        "receipt_finance", "finance" -> "finance"
        "bills" -> "receipt"
        "health" -> "health"
        "fitness" -> "fitness"
        "food" -> "food"
        "work" -> "work"
        "study" -> "school"
        "travel" -> "travel"
        "article_note", "notes" -> "notes"
        "chat_message", "chats" -> "chat"
        "code_tech", "tech" -> "tech"
        "document_id", "documents" -> "document"
        else -> "label"
    }
}

@Composable
fun ManageCategoriesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectionModeChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var customItems by remember { mutableStateOf<List<CustomCategoryItem>>(emptyList()) }
    var builtInItems by remember { mutableStateOf<List<CustomCategoryItem>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedSlugs by remember { mutableStateOf<Set<String>>(emptySet()) }

    var showAddDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<CustomCategoryItem?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    suspend fun reloadCategories() {
        val (loadedCustom, loadedBuiltIn) = withContext(Dispatchers.IO) {
            CustomCategoryPrefs.getCustomCategoryItems(context) to
                CustomCategoryPrefs.getActiveBuiltInCategories(context)
        }
        customItems = loadedCustom
        builtInItems = loadedBuiltIn
        val validSlugs = (loadedCustom.map { it.slug } + loadedBuiltIn.map { it.slug }).toSet()
        selectedSlugs = selectedSlugs.intersect(validSlugs)
        if (validSlugs.isEmpty() && selectionMode) {
            selectionMode = false
        }
    }

    LaunchedEffect(Unit) {
        reloadCategories()
    }

    LaunchedEffect(selectionMode) {
        onSelectionModeChanged(selectionMode)
    }

    DisposableEffect(Unit) {
        onDispose { onSelectionModeChanged(false) }
    }

    val filteredCustom by remember(customItems, searchQuery) {
        derivedStateOf {
            val q = searchQuery.trim().lowercase()
            if (q.isEmpty()) {
                customItems
            } else {
                customItems.filter {
                    it.name.lowercase().contains(q) ||
                        it.slug.lowercase().contains(q) ||
                        (it.emoji?.contains(q) == true)
                }
            }
        }
    }

    val filteredBuiltIn by remember(builtInItems, searchQuery) {
        derivedStateOf {
            val q = searchQuery.trim().lowercase()
            if (q.isEmpty()) {
                builtInItems
            } else {
                builtInItems.filter { item ->
                    item.name.lowercase().contains(q) ||
                        item.slug.lowercase().contains(q) ||
                        (item.emoji?.contains(q) == true)
                }
            }
        }
    }

    val allFilteredSlugs by remember(filteredCustom, filteredBuiltIn) {
        derivedStateOf {
            (filteredCustom.map { it.slug } + filteredBuiltIn.map { it.slug }).toSet()
        }
    }

    val allFilteredSelected by remember(allFilteredSlugs, selectedSlugs) {
        derivedStateOf {
            allFilteredSlugs.isNotEmpty() && allFilteredSlugs.all { it in selectedSlugs }
        }
    }

    fun exitSelectionMode() {
        selectionMode = false
        selectedSlugs = emptySet()
    }

    fun toggleSelection(slug: String) {
        val next = if (slug in selectedSlugs) selectedSlugs - slug else selectedSlugs + slug
        selectedSlugs = next
        if (next.isEmpty() && selectionMode) {
            selectionMode = false
        }
    }

    fun enterSelectionWith(slug: String) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        selectionMode = true
        selectedSlugs = selectedSlugs + slug
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomPadding = if (selectionMode) 112.dp + navBarBottom else 28.dp + navBarBottom

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            MindCoreTopAppBar(
                title = "Manage Categories",
                navigationIcon = {
                    IconButton(onClick = {
                        if (selectionMode) {
                            exitSelectionMode()
                        } else {
                            onBack()
                        }
                    }) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (customItems.isNotEmpty() || builtInItems.isNotEmpty()) {
                        MindCorePillActionButton(
                            label = if (selectionMode) "Done" else "Edit",
                            onClick = {
                                if (selectionMode) {
                                    exitSelectionMode()
                                } else {
                                    selectionMode = true
                                }
                            },
                            containerColor = if (selectionMode) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            contentColor = if (selectionMode) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    }
                }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = listBottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(
                    key = "categories_search",
                    contentType = "search_bar"
                ) {
                    MindCoreSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "Search categories..."
                    )
                }

                item(
                    key = "categories_add_bar",
                    contentType = "add_bar"
                ) {
                    AddNewCategoryBar(
                        onClick = {
                            editingItem = null
                            showAddDialog = true
                        }
                    )
                }

                item(
                    key = "custom_section_header",
                    contentType = "section_header"
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, start = 4.dp, end = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Custom Categories",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (customItems.size == 1) "1 category" else "${customItems.size} categories",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (filteredCustom.isEmpty()) {
                    item(
                        key = "custom_empty",
                        contentType = "empty_state"
                    ) {
                        EmptyStateCard(
                            icon = MindCoreIcons.Label,
                            title = if (searchQuery.isBlank()) {
                                "No custom categories yet"
                            } else {
                                "No matching custom categories"
                            },
                            subtitle = if (searchQuery.isBlank()) {
                                "Tap \"Add New Category\" above to create categories with your own icon or emoji."
                            } else {
                                "Try a different search term."
                            }
                        )
                    }
                } else {
                    items(
                        items = filteredCustom,
                        key = { "custom_${it.slug}" },
                        contentType = { "custom_category_row" }
                    ) { item ->
                        val isSelected = item.slug in selectedSlugs
                        CustomCategoryRow(
                            item = item,
                            selectionMode = selectionMode,
                            isSelected = isSelected,
                            onTap = {
                                if (selectionMode) {
                                    toggleSelection(item.slug)
                                } else {
                                    editingItem = item
                                    showAddDialog = true
                                }
                            },
                            onLongHoldSelect = {
                                enterSelectionWith(item.slug)
                            },
                            onEditClick = {
                                editingItem = item
                                showAddDialog = true
                            }
                        )
                    }
                }

                if (filteredBuiltIn.isNotEmpty()) {
                    item(
                        key = "builtin_section_header",
                        contentType = "section_header"
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, start = 4.dp, end = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Built-In",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (builtInItems.size == 1) "1 category" else "${builtInItems.size} categories",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    items(
                        items = filteredBuiltIn,
                        key = { "builtin_${it.slug}" },
                        contentType = { "builtin_category_row" }
                    ) { item ->
                        val isSelected = item.slug in selectedSlugs
                        CustomCategoryRow(
                            item = item,
                            selectionMode = selectionMode,
                            isSelected = isSelected,
                            onTap = {
                                if (selectionMode) {
                                    toggleSelection(item.slug)
                                } else {
                                    editingItem = item
                                    showAddDialog = true
                                }
                            },
                            onLongHoldSelect = {
                                enterSelectionWith(item.slug)
                            },
                            onEditClick = {
                                editingItem = item
                                showAddDialog = true
                            }
                        )
                    }
                }
            }
        }

        MindCoreMultiSelectDock(
            visible = selectionMode,
            selectedCount = selectedSlugs.size,
            allSelected = allFilteredSelected,
            onSelectAllToggle = {
                selectedSlugs = if (allFilteredSelected) {
                    emptySet()
                } else {
                    allFilteredSlugs
                }
            },
            onDeleteClick = {
                if (selectedSlugs.isNotEmpty()) {
                    showDeleteConfirm = true
                }
            },
            onCancelClick = { exitSelectionMode() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 16.dp)
        )

        LaunchedEffect(statusBanner) {
            if (statusBanner != null) {
                delay(2400L)
                statusBanner = null
            }
        }
        MindCoreStatusBanner(
            message = statusBanner,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    horizontal = 16.dp,
                    vertical = (if (selectionMode) 84.dp else 16.dp) + navBarBottom
                )
        )
    }

    if (showAddDialog) {
        AddEditCategoryDialog(
            existingItem = editingItem,
            onDismiss = {
                showAddDialog = false
                editingItem = null
            },
            onSave = { name, iconKey, emoji ->
                val target = editingItem
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        if (target == null) {
                            CustomCategoryPrefs.addCustomCategoryItem(
                                context = context,
                                name = name,
                                iconKey = iconKey,
                                emoji = emoji
                            )
                        } else {
                            CustomCategoryPrefs.updateCustomCategory(
                                context = context,
                                oldSlugOrName = target.slug,
                                newName = name,
                                iconKey = iconKey,
                                emoji = emoji
                            )
                        }
                    }
                    if (ok) {
                        reloadCategories()
                        showAddDialog = false
                        editingItem = null
                        statusBanner = if (target == null) {
                            "Added \"$name\""
                        } else {
                            "Updated \"$name\""
                        }
                    } else {
                        statusBanner = "A category with this name already exists"
                    }
                }
            }
        )
    }

    if (showDeleteConfirm) {
        val count = selectedSlugs.size
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            shape = MindCoreShapeTokens.Dialog,
            title = {
                Text(
                    text = if (count == 1) "Delete 1 category?" else "Delete $count categories?",
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                Text(
                    text = "Existing memories won't be deleted. Deleted built-in categories can be re-added anytime.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val toDelete = selectedSlugs.toList()
                        showDeleteConfirm = false
                        scope.launch {
                            val removed = withContext(Dispatchers.IO) {
                                CustomCategoryPrefs.removeCustomCategories(context, toDelete)
                            }
                            exitSelectionMode()
                            reloadCategories()
                            statusBanner = if (removed == 1) {
                                "Deleted 1 category"
                            } else {
                                "Deleted $removed categories"
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AddNewCategoryBar(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .expressivePressScale(interactionSource)
            .clip(MindCoreShapeTokens.Box)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            ),
        shape = MindCoreShapeTokens.Box,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    MindCoreIcon(
                        imageVector = MindCoreIcons.Add,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Text(
                text = "Add New Category",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            MindCoreIcon(
                imageVector = MindCoreIcons.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun CustomCategoryRow(
    item: CustomCategoryItem,
    selectionMode: Boolean,
    isSelected: Boolean,
    onTap: () -> Unit,
    onLongHoldSelect: () -> Unit,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isHolding by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isHolding) 0.965f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "cat_hold_scale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = tween(durationMillis = MindCoreMotionTokens.FadeDurationMs),
        label = "cat_border_color"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(MindCoreShapeTokens.Box)
            .pointerInput(item.slug, selectionMode) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startMs = SystemClock.uptimeMillis()
                    isHolding = true
                    val upOrCancel = withTimeoutOrNull(CATEGORY_MULTI_SELECT_HOLD_MS) {
                        waitForUpOrCancellation()
                    }
                    isHolding = false
                    if (upOrCancel == null) {
                        val elapsed = SystemClock.uptimeMillis() - startMs
                        if (elapsed >= CATEGORY_MULTI_SELECT_HOLD_GUARD_MS && !selectionMode) {
                            onLongHoldSelect()
                        }
                    } else if (upOrCancel.pressed.not() && down.id == upOrCancel.id) {
                        onTap()
                    }
                }
            },
        shape = MindCoreShapeTokens.Box,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = if (isSelected) BorderStroke(2.dp, borderColor) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CategoryBadge(
                iconKey = item.iconKey,
                emoji = item.emoji,
                containerColor = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                },
                contentColor = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                }
            )

            Text(
                text = item.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (selectionMode) {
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
                    modifier = Modifier.size(24.dp)
                )
            } else {
                IconButton(
                    onClick = onEditClick,
                    modifier = Modifier.size(36.dp)
                ) {
                    MindCoreIcon(
                        imageVector = MindCoreIcons.Edit,
                        contentDescription = "Edit ${item.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BuiltInCategoryRow(
    slug: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MindCoreShapeTokens.Box,
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CategoryBadge(
                iconKey = builtInIconKeyForSlug(slug),
                emoji = null,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Built-in",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CategoryBadge(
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddEditCategoryDialog(
    existingItem: CustomCategoryItem?,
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
    var emojiText by remember(existingItem) { mutableStateOf(existingItem?.emoji.orEmpty()) }
    var nameError by remember { mutableStateOf<String?>(null) }

    val iconKeys = remember { CustomCategoryPrefs.AVAILABLE_ICON_KEYS }
    val previewEmoji = if (useEmoji) emojiText.trim().takeIf { it.isNotEmpty() } else null
    val previewIconKey = if (useEmoji && previewEmoji != null) null else selectedIconKey

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MindCoreShapeTokens.Dialog,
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
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
                            // Keep it concise so the badge holds a single emoji nicely
                            emojiText = input.take(8)
                        },
                        label = { Text("Enter or paste emoji") },
                        placeholder = { Text("e.g. \uD83D\uDCDA  \uD83D\uDED2  ✈️") },
                        singleLine = true,
                        shape = MindCoreShapeTokens.Field,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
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
                                    .size(44.dp)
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
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedName = name.trim()
                    if (trimmedName.isEmpty()) {
                        nameError = "Please enter a category name"
                    } else {
                        val finalEmoji = if (useEmoji) emojiText.trim().takeIf { it.isNotEmpty() } else null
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
