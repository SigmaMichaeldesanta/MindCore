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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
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
import com.mindcore.oss.ui.compose.components.AddEditCategoryDialog
import com.mindcore.oss.ui.compose.components.CategoryBadge
import com.mindcore.oss.ui.compose.components.EmptyStateCard
import com.mindcore.oss.ui.compose.components.MindCoreIcon
import com.mindcore.oss.ui.compose.components.MindCoreIcons
import com.mindcore.oss.ui.compose.components.MindCoreMultiSelectDock
import com.mindcore.oss.ui.compose.components.MindCorePillActionButton
import com.mindcore.oss.ui.compose.components.MindCoreSearchBar
import com.mindcore.oss.ui.compose.components.MindCoreSnackbarHost
import com.mindcore.oss.ui.compose.components.MindCoreTopAppBar
import com.mindcore.oss.ui.compose.components.categoryIconForKey
import com.mindcore.oss.ui.compose.components.expressivePressScale
import com.mindcore.oss.ui.compose.theme.MindCoreMotionTokens
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import com.mindcore.oss.ui.compose.theme.rememberReducedMotionEnabled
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
@Composable
fun ManageCategoriesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectionModeChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var customItems by remember { mutableStateOf<List<CustomCategoryItem>>(emptyList()) }
    var builtInItems by remember { mutableStateOf<List<CustomCategoryItem>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedSlugs by remember { mutableStateOf<Set<String>>(emptySet()) }

    var showAddDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<CustomCategoryItem?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showEditFilterBar by remember { mutableStateOf(false) }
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

    if (showEditFilterBar) {
        EditFilterBarScreen(
            onClose = {
                showEditFilterBar = false
                scope.launch { reloadCategories() }
            },
            modifier = modifier
        )
        return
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
                    CategoryActionBar(
                        label = "Add New Category",
                        icon = MindCoreIcons.Add,
                        onClick = {
                            editingItem = null
                            showAddDialog = true
                        }
                    )
                }

                item(
                    key = "categories_edit_filter_bar",
                    contentType = "edit_filter_bar"
                ) {
                    CategoryActionBar(
                        label = "Edit Filter Bar",
                        icon = MindCoreIcons.Tune,
                        onClick = {
                            exitSelectionMode()
                            showEditFilterBar = true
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
private fun CategoryActionBar(
    label: String,
    icon: ImageVector,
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
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Text(
                text = label,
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
    val reducedMotion = rememberReducedMotionEnabled()
    val scale by animateFloatAsState(
        targetValue = if (isHolding && !reducedMotion) 0.965f else 1f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 120),
        label = "cat_hold_scale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = tween(
            durationMillis = if (reducedMotion) 0 else MindCoreMotionTokens.FadeDurationMs
        ),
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
            MaterialTheme.colorScheme.surfaceContainer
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
