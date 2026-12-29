package com.mindcore.oss.ui.compose.screens.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mindcore.oss.model.TodoItem
import com.mindcore.oss.ui.compose.components.DeleteTasksConfirmDialog
import com.mindcore.oss.ui.compose.components.EmptyStateCard
import com.mindcore.oss.ui.compose.components.MindCoreIcon
import com.mindcore.oss.ui.compose.components.MindCoreIcons
import com.mindcore.oss.ui.compose.components.MindCoreTopAppBar
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun TasksScreen(
    onBackClick: () -> Unit,
    onOpenMemory: (memoryId: String, isNewlyAnalyzed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TasksViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var notePendingTaskDelete by remember { mutableStateOf<TaskNoteItem?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            MindCoreTopAppBar(
                title = "Tasks",
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (!uiState.isLoading && uiState.notes.isNotEmpty()) {
                        Surface(
                            shape = MindCoreShapeTokens.Pill,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ) {
                            Text(
                                text = if (uiState.pendingCount == 1) {
                                    "1 pending"
                                } else {
                                    "${uiState.pendingCount} pending"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = navBarBottom + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!uiState.isLoading && uiState.notes.isEmpty()) {
                    item(key = "tasks_empty", contentType = "empty_state") {
                        EmptyStateCard(
                            icon = MindCoreIcons.TaskAlt,
                            title = "No tasks yet",
                            subtitle = "To-do items from your notes will appear here."
                        )
                    }
                } else {
                    items(
                        items = uiState.notes,
                        key = { it.memoryId },
                        contentType = { "task_note" }
                    ) { note ->
                        TaskNoteCard(
                            note = note,
                            onOpenNote = { onOpenMemory(note.memoryId, false) },
                            onToggleTodo = { todo -> viewModel.toggleTodo(note, todo) },
                            onDeleteAllClick = { notePendingTaskDelete = note }
                        )
                    }
                }
            }
        }
    }

    if (notePendingTaskDelete != null) {
        val target = notePendingTaskDelete!!
        DeleteTasksConfirmDialog(
            onDismiss = { notePendingTaskDelete = null },
            onConfirm = {
                notePendingTaskDelete = null
                viewModel.deleteAllTodos(target)
            }
        )
    }
}

@Composable
private fun TaskNoteCard(
    note: TaskNoteItem,
    onOpenNote: () -> Unit,
    onToggleTodo: (TodoItem) -> Unit,
    onDeleteAllClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MindCoreShapeTokens.Card,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MindCoreShapeTokens.Small)
                    .clickable(onClick = onOpenNote)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = note.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${note.categoryLabel} · ${note.timestampLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDeleteAllClick,
                    modifier = Modifier.size(36.dp)
                ) {
                    MindCoreIcon(
                        imageVector = MindCoreIcons.Delete,
                        contentDescription = "Delete all tasks",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
                MindCoreIcon(
                    imageVector = MindCoreIcons.ChevronRight,
                    contentDescription = "Open note",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            note.todos.forEach { todo ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MindCoreShapeTokens.Small)
                        .clickable { onToggleTodo(todo) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = todo.isDone,
                        onCheckedChange = { onToggleTodo(todo) }
                    )
                    Text(
                        text = todo.text,
                        style = MaterialTheme.typography.bodyLarge,
                        textDecoration = if (todo.isDone) {
                            TextDecoration.LineThrough
                        } else {
                            TextDecoration.None
                        },
                        color = if (todo.isDone) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp)
                    )
                }
            }
        }
    }
}
