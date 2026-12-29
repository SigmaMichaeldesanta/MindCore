package com.mindcore.oss.ui.compose.screens.tasks

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.model.TodoItem
import com.mindcore.oss.model.TodoJsonHelper
import com.mindcore.oss.settings.CustomCategoryPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Immutable
data class TaskNoteItem(
    val memoryId: String,
    val title: String,
    val summary: String,
    val categoryLabel: String,
    val timestampLabel: String,
    val capturedAt: Long,
    val imagePath: String?,
    val isAudioMemo: Boolean,
    val todos: List<TodoItem>
) {
    val pendingCount: Int get() = todos.count { !it.isDone }
    val doneCount: Int get() = todos.count { it.isDone }
}

@Immutable
data class TasksUiState(
    val isLoading: Boolean = true,
    val notes: List<TaskNoteItem> = emptyList()
) {
    val pendingCount: Int get() = notes.sumOf { it.pendingCount }
    val doneCount: Int get() = notes.sumOf { it.doneCount }
}

class TasksViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = MindCoreRepository.getInstance(application)
    private val _uiState = MutableStateFlow(TasksUiState())
    val uiState: StateFlow<TasksUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        val appContext = getApplication<Application>()
        viewModelScope.launch {
            val notes = withContext(Dispatchers.IO) {
                repo.getAllScreenshots()
                    .filter { File(it.filePath).exists() }
                    .mapNotNull { entity ->
                        val memory = entity.toMemoryItem()
                        if (memory.todos.isEmpty()) return@mapNotNull null
                        val categoryWire = entity.category.ifBlank { "other" }
                        TaskNoteItem(
                            memoryId = memory.id,
                            title = memory.title,
                            summary = memory.summary,
                            categoryLabel = CustomCategoryPrefs.displayLabel(categoryWire),
                            timestampLabel = memory.timestamp,
                            capturedAt = entity.capturedAt,
                            imagePath = if (entity.isAudioMemo()) null else memory.imagePaths.firstOrNull(),
                            isAudioMemo = entity.isAudioMemo(),
                            todos = memory.todos
                        )
                    }
                    .sortedByDescending { it.capturedAt }
            }
            _uiState.update { state ->
                state.copy(isLoading = false, notes = notes)
            }
        }
    }

    fun toggleTodo(note: TaskNoteItem, todo: TodoItem) {
        val numericId = note.memoryId.toLongOrNull() ?: return
        val updatedTodos = TodoJsonHelper.sortUncheckedFirst(
            note.todos.map { item ->
                if (item.id == todo.id) item.copy(isDone = !item.isDone) else item
            }
        )
        _uiState.update { state ->
            state.copy(
                notes = state.notes.map { existing ->
                    if (existing.memoryId == note.memoryId) {
                        existing.copy(todos = updatedTodos)
                    } else {
                        existing
                    }
                }
            )
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repo.updateTodoItems(numericId, TodoJsonHelper.toJson(updatedTodos))
            }
        }
    }

    fun deleteAllTodos(note: TaskNoteItem) {
        val numericId = note.memoryId.toLongOrNull() ?: return
        _uiState.update { state ->
            state.copy(
                notes = state.notes.filterNot { it.memoryId == note.memoryId }
            )
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repo.updateTodoItems(numericId, "")
            }
        }
    }
}
