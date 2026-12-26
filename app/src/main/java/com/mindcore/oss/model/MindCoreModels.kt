package com.mindcore.oss.model

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import org.json.JSONArray
import org.json.JSONObject

enum class MemoryCardType {
    TEXT_ONLY,
    SINGLE_IMAGE,
    MULTI_IMAGE
}

data class ScheduleItem(
    val id: String,
    val title: String,
    val timeLabel: String,
    val location: String,
    var isAdded: Boolean = false
)

data class TodoItem(
    val id: String,
    val text: String,
    var isDone: Boolean = false
)

object TodoJsonHelper {
    fun parse(rawJson: String?): List<TodoItem> {
        val text = rawJson?.trim().orEmpty()
        if (text.isEmpty() || text == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(text)
            val parsed = buildList {
                for (i in 0 until arr.length()) {
                    val elem = arr.opt(i)
                    when (elem) {
                        is JSONObject -> {
                            val itemText = elem.optString("text", "").trim()
                            if (itemText.isNotEmpty()) {
                                add(
                                    TodoItem(
                                        id = elem.optString("id", "todo_$i").ifBlank { "todo_$i" },
                                        text = itemText,
                                        isDone = elem.optBoolean("isDone", false)
                                    )
                                )
                            }
                        }
                        is String -> {
                            val itemText = elem.trim()
                            if (itemText.isNotEmpty()) {
                                add(TodoItem(id = "todo_$i", text = itemText, isDone = false))
                            }
                        }
                    }
                }
            }
            sortUncheckedFirst(parsed)
        }.getOrDefault(emptyList())
    }

    fun fromStrings(screenshotId: Long, texts: List<String>): String {
        val clean = texts.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (clean.isEmpty()) return ""
        val items = clean.mapIndexed { idx, s ->
            TodoItem(id = "todo_${screenshotId}_$idx", text = s, isDone = false)
        }
        return toJson(items)
    }

    fun sortUncheckedFirst(items: List<TodoItem>): List<TodoItem> {
        return items.filter { !it.isDone } + items.filter { it.isDone }
    }

    fun toJson(items: List<TodoItem>): String {
        if (items.isEmpty()) return ""
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("text", item.text)
                put("isDone", item.isDone)
            })
        }
        return arr.toString()
    }
}

data class MemoryItem(
    val id: String,
    val title: String,
    val summary: String,
    val originalContent: String,
    val sourceApp: String,
    val timestamp: String,
    val categoryTag: String,
    val tags: List<String>,
    @DrawableRes val images: List<Int> = emptyList(),
    val imagePaths: List<String> = emptyList(),
    val schedules: List<ScheduleItem> = emptyList(),
    val relatedIds: List<String> = emptyList(),
    val todos: List<TodoItem> = emptyList(),
    val audioPath: String? = null
) {
    val cardType: MemoryCardType
        get() {
            val totalImages = images.size + imagePaths.size
            return when {
                totalImages == 0 -> MemoryCardType.TEXT_ONLY
                totalImages == 1 -> MemoryCardType.SINGLE_IMAGE
                else -> MemoryCardType.MULTI_IMAGE
            }
        }
}

data class CollectionItem(
    val id: String,
    val title: String,
    val description: String,
    val memoryCount: Int,
    val label: String,
    @DrawableRes val coverDrawables: List<Int>,
    @ColorRes val emptyPastelColor: Int
)

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val citedMemoriesCount: Int = 0,
    val isDeepThink: Boolean = false
)
