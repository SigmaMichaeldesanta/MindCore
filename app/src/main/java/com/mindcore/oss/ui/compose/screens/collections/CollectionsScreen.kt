package com.mindcore.oss.ui.compose.screens.collections

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import com.mindcore.oss.ui.compose.components.ClearFocusOnImeHidden
import com.mindcore.oss.ui.compose.components.EmptyStateCard
import com.mindcore.oss.ui.compose.components.MemoryFeedCard
import com.mindcore.oss.ui.compose.components.MemoryImageOrPlaceholder
import com.mindcore.oss.ui.compose.components.MindCoreIcon
import com.mindcore.oss.ui.compose.components.MindCoreIcons
import com.mindcore.oss.ui.compose.components.MindCorePillActionButton
import com.mindcore.oss.ui.compose.components.MindCoreSnackbarHost
import com.mindcore.oss.ui.compose.components.MindCoreTopAppBar
import com.mindcore.oss.ui.compose.components.expressivePressScale
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun CollectionsScreen(
    onOpenMemory: (memoryId: String, isNewlyAnalyzed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    refreshTrigger: Int = 0,
    viewModel: CollectionsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var createError by remember { mutableStateOf<String?>(null) }

    val openCreateDialog = remember {
        {
            createError = null
            showCreateDialog = true
        }
    }

    val featuredCollection = remember(uiState.collections) {
        uiState.collections.firstOrNull()
    }
    val gridRows = remember(uiState.collections) {
        if (uiState.collections.size > 1) {
            uiState.collections.drop(1).chunked(2)
        } else {
            emptyList()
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
                .getWorkInfosByTagFlow(RetroactiveCollectionWorker.TAG_RETROACTIVE_SYNC)
                .collectLatest { infos ->
                    if (infos.any { it.state == WorkInfo.State.SUCCEEDED || it.state == WorkInfo.State.FAILED }) {
                        viewModel.refresh()
                    }
                }
        }
    }

    LaunchedEffect(context) {
        runCatching {
            WorkManager.getInstance(context)
                .getWorkInfosByTagFlow(ScreenshotAnalysisWorker.TAG_ANALYSIS)
                .collectLatest { infos ->
                    if (infos.any { it.state == WorkInfo.State.SUCCEEDED }) {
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
                title = "Collections",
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
                                imageVector = MindCoreIcons.CollectionsBookmark,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                },
                actions = {
                    MindCorePillActionButton(
                        label = "New",
                        onClick = openCreateDialog,
                        leadingIcon = MindCoreIcons.CreateNewFolder,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(end = 4.dp)
                    )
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!uiState.isLoading && uiState.collections.isEmpty()) {
                    item(
                        key = "collections_empty",
                        contentType = "empty_state"
                    ) {
                        EmptyStateCard(
                            icon = MindCoreIcons.CollectionsBookmark,
                            title = "No collections yet",
                            subtitle = "Create a collection to group related screenshots, tickets, and notes automatically.",
                            actionLabel = "Create Collection",
                            onActionClick = openCreateDialog
                        )
                    }
                } else {
                    featuredCollection?.let { featured ->
                        item(
                            key = "featured_${featured.id}",
                            contentType = "featured_collection"
                        ) {
                            FeaturedCollectionCard(
                                collection = featured,
                                onClick = { viewModel.openCollection(featured) }
                            )
                        }
                    }

                    items(
                        items = gridRows,
                        key = { row -> "grid_row_${row.joinToString("_") { it.id.toString() }}" },
                        contentType = { "collection_grid_row" }
                    ) { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            row.forEach { collection ->
                                CollectionGridCard(
                                    collection = collection,
                                    onClick = { viewModel.openCollection(collection) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (row.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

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
                .padding(horizontal = 16.dp, vertical = 80.dp + navBarBottom + 16.dp)
        )
    }

    val selectedCollection = uiState.selectedCollection
    if (selectedCollection != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissSelectedCollection,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(
                topStart = 28.dp,
                topEnd = 28.dp
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = navBarBottom + 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedCollection.name,
                            style = MaterialTheme.typography.headlineSmallEmphasized,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = memoryCountLabel(selectedCollection.memoryCount),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    TextButton(onClick = viewModel::dismissSelectedCollection) {
                        Text("Close")
                    }
                }
                if (selectedCollection.description.isNotBlank()) {
                    Text(
                        text = selectedCollection.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                when {
                    uiState.isLoadingCollectionMemories -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    uiState.selectedCollectionMemories.isEmpty() -> {
                        EmptyStateCard(
                            icon = MindCoreIcons.Folder,
                            title = "No memories in this collection yet",
                            subtitle = "Assign memories from any Memory Card or let Auto-group match them automatically."
                        )
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(420.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                items = uiState.selectedCollectionMemories,
                                key = { "col_mem_${it.memoryId}" },
                                contentType = { "collection_memory" }
                            ) { memory ->
                                MemoryFeedCard(
                                    title = memory.title,
                                    summary = memory.summary,
                                    imagePath = if (memory.isAudioMemo) null else memory.imagePath,
                                    isAudioMemo = memory.isAudioMemo,
                                    audioPath = memory.audioPath,
                                    onClick = {
                                        viewModel.dismissSelectedCollection()
                                        onOpenMemory(memory.memoryId, false)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateCollectionDialog(
            errorMessage = createError,
            onDismiss = {
                createError = null
                showCreateDialog = false
            },
            onCreate = { name, description ->
                viewModel.createCollection(name, description) { success, err ->
                    if (success) {
                        createError = null
                        showCreateDialog = false
                    } else {
                        createError = err
                    }
                }
            }
        )
    }
}

@Composable
private fun FeaturedCollectionCard(
    collection: CollectionUiItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val countText = remember(collection.memoryCount) { memoryCountLabel(collection.memoryCount) }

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
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!collection.coverImagePath.isNullOrBlank()) {
                MemoryImageOrPlaceholder(
                    imagePath = collection.coverImagePath,
                    contentDescription = collection.name,
                    contentScale = ContentScale.Crop,
                    shape = MindCoreShapeTokens.Box,
                    modifier = Modifier.size(96.dp)
                )
            } else {
                Surface(
                    shape = MindCoreShapeTokens.Box,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(96.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        MindCoreIcon(
                            imageVector = collectionIconFor(collection.name),
                            contentDescription = null,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (collection.isAutoGrouped) "Auto-Grouped" else "Featured",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                Text(
                    text = collection.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = collection.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        Text(
                            text = countText,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionGridCard(
    collection: CollectionUiItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val countText = remember(collection.memoryCount) { memoryCountLabel(collection.memoryCount) }
    val icon = remember(collection.name) { collectionIconFor(collection.name) }
    val useTertiaryTint = remember(collection.name, collection.coverImagePath) {
        collection.coverImagePath.isNullOrBlank() && isTicketLikeCollection(collection.name)
    }

    val containerColor: Color
    val contentColor: Color
    val badgeContainer: Color
    val badgeContent: Color
    when {
        collection.isAutoGrouped -> {
            containerColor = MaterialTheme.colorScheme.surfaceContainer
            contentColor = MaterialTheme.colorScheme.onSurface
            badgeContainer = MaterialTheme.colorScheme.primaryContainer
            badgeContent = MaterialTheme.colorScheme.onPrimaryContainer
        }
        useTertiaryTint -> {
            containerColor = MaterialTheme.colorScheme.surfaceContainer
            contentColor = MaterialTheme.colorScheme.onSurface
            badgeContainer = MaterialTheme.colorScheme.tertiaryContainer
            badgeContent = MaterialTheme.colorScheme.onTertiaryContainer
        }
        else -> {
            containerColor = MaterialTheme.colorScheme.surfaceContainer
            contentColor = MaterialTheme.colorScheme.onSurface
            badgeContainer = MaterialTheme.colorScheme.secondaryContainer
            badgeContent = MaterialTheme.colorScheme.onSecondaryContainer
        }
    }

    Surface(
        modifier = modifier
            .expressivePressScale(interactionSource)
            .clip(MindCoreShapeTokens.Card)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            ),
        shape = MindCoreShapeTokens.Card,
        color = containerColor,
        contentColor = contentColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.1f)
            ) {
                if (!collection.coverImagePath.isNullOrBlank()) {
                    MemoryImageOrPlaceholder(
                        imagePath = collection.coverImagePath,
                        contentDescription = collection.name,
                        contentScale = ContentScale.Crop,
                        shape = MindCoreShapeTokens.Box,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        contentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            MindCoreIcon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = MindCoreShapeTokens.Box,
                        color = when {
                            collection.isAutoGrouped -> MaterialTheme.colorScheme.primaryContainer
                            useTertiaryTint -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentColor = when {
                            collection.isAutoGrouped -> MaterialTheme.colorScheme.onPrimaryContainer
                            useTertiaryTint -> MaterialTheme.colorScheme.onTertiaryContainer
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            MindCoreIcon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (collection.isAutoGrouped) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "Auto-Grouped",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
                Text(
                    text = collection.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = collection.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.78f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    minLines = 2
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Surface(
                    shape = CircleShape,
                    color = badgeContainer,
                    contentColor = badgeContent
                ) {
                    Text(
                        text = countText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun CreateCollectionDialog(
    errorMessage: String?,
    onDismiss: () -> Unit,
    onCreate: (name: String, description: String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MindCoreShapeTokens.Dialog,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "Create Collection",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ClearFocusOnImeHidden()
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Collection name") },
                    singleLine = true,
                    shape = MindCoreShapeTokens.Field,
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { msg -> { Text(msg) } },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Optional description") },
                    shape = MindCoreShapeTokens.Field,
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, description) },
                enabled = name.isNotBlank()
            ) {
                Text("Create")
            }
        }
    )
}

private fun memoryCountLabel(count: Int): String {
    return if (count == 1) "1 Memory" else "$count Memories"
}

private fun isTicketLikeCollection(name: String): Boolean {
    val lower = name.lowercase()
    return "ticket" in lower || "pass" in lower || "flight" in lower ||
        "booking" in lower || "travel" in lower || "trip" in lower || "qr" in lower
}

private fun collectionIconFor(name: String): ImageVector {
    val lower = name.lowercase()
    return when {
        isTicketLikeCollection(lower) -> MindCoreIcons.Ticket
        "voice" in lower || "audio" in lower || "memo" in lower || "record" in lower -> MindCoreIcons.Mic
        "event" in lower || "calendar" in lower || "schedule" in lower -> MindCoreIcons.CalendarToday
        "note" in lower || "idea" in lower || "list" in lower || "todo" in lower -> MindCoreIcons.TaskAlt
        else -> MindCoreIcons.Folder
    }
}
