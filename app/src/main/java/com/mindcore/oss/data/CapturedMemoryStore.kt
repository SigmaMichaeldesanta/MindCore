package com.mindcore.oss.data

import android.content.Context
import com.mindcore.oss.model.MemoryItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Persists metadata for quick-tile screenshots stored privately in filesDir/captures/.
 */
object CapturedMemoryStore {

    private const val STORE_FILE = "captured_memories.json"

    @Synchronized
    fun loadCaptures(context: Context): List<MemoryItem> {
        val file = File(context.filesDir, STORE_FILE)
        if (!file.exists()) return emptyList()
        val array = JSONArray(file.readText())
        val items = mutableListOf<MemoryItem>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val path = obj.optString("imagePath")
            if (path.isNotEmpty() && File(path).exists()) {
                items.add(
                    MemoryItem(
                        id = obj.getString("id"),
                        title = obj.getString("title"),
                        summary = obj.getString("summary"),
                        originalContent = obj.getString("originalContent"),
                        sourceApp = obj.getString("sourceApp"),
                        timestamp = obj.getString("timestamp"),
                        categoryTag = obj.getString("categoryTag"),
                        tags = listOf("Screenshot", "Private"),
                        imagePaths = listOf(path)
                    )
                )
            }
        }
        return items
    }

    @Synchronized
    fun addCapture(context: Context, imagePath: String): MemoryItem {
        val now = System.currentTimeMillis()
        val timeFmt = SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()).format(Date(now))
        val item = MemoryItem(
            id = "cap_$now",
            title = "Screen Capture ($timeFmt)",
            summary = "Captured locally in private storage",
            originalContent = "Captured locally",
            sourceApp = "Tap to MindCore",
            timestamp = timeFmt,
            categoryTag = "Screenshot",
            tags = listOf("Screenshot", "Private"),
            imagePaths = listOf(imagePath)
        )

        val file = File(context.filesDir, STORE_FILE)
        val existing = if (file.exists()) JSONArray(file.readText()) else JSONArray()
        val updated = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("summary", item.summary)
                    put("originalContent", item.originalContent)
                    put("sourceApp", item.sourceApp)
                    put("timestamp", item.timestamp)
                    put("categoryTag", item.categoryTag)
                    put("imagePath", imagePath)
                }
            )
            for (i in 0 until existing.length()) {
                put(existing.getJSONObject(i))
            }
        }
        file.writeText(updated.toString())
        return item
    }

    @Synchronized
    fun deleteCaptures(context: Context, ids: Set<String>, paths: Set<String>) {
        val file = File(context.filesDir, STORE_FILE)
        if (file.exists()) {
            val existing = JSONArray(file.readText())
            val remaining = JSONArray()
            for (i in 0 until existing.length()) {
                val obj = existing.getJSONObject(i)
                val objId = obj.optString("id")
                val objPath = obj.optString("imagePath")
                if (objId !in ids && objPath !in paths) {
                    remaining.put(obj)
                }
            }
            file.writeText(remaining.toString())
        }

        val capturesRoot = File(context.filesDir, "captures").canonicalFile
        for (path in paths) {
            if (path.isBlank()) continue
            val target = File(path)
            val canonical = runCatching { target.canonicalFile }.getOrNull() ?: continue
            if (canonical.path.startsWith(capturesRoot.path) && canonical.exists()) {
                canonical.delete()
            }
        }
    }
}
