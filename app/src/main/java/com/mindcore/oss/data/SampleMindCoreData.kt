package com.mindcore.oss.data

import android.content.Context
import com.mindcore.oss.R
import com.mindcore.oss.alarm.ReminderAlarmScheduler
import com.mindcore.oss.data.db.MindCoreRepository
import com.mindcore.oss.model.CollectionItem
import com.mindcore.oss.model.MemoryItem
import com.mindcore.oss.model.ScheduleItem
import java.io.File

object SampleMindCoreData {

    val filterTags = listOf(
        "All" to 6,
        "Screenshot" to 0,
        "Tech" to 2,
        "Travel" to 2,
        "Schedule" to 2,
        "Design" to 1,
        "Finance" to 1
    )

    fun allMemories(context: Context): List<MemoryItem> {
        val dbItems = MindCoreRepository.getInstance(context)
            .getAllScreenshots()
            .filter { File(it.filePath).exists() }
            .map { it.toMemoryItem() }
        val dbPaths = dbItems.mapNotNull { it.imagePaths.firstOrNull() }.toSet()
        val legacyCaptures = CapturedMemoryStore.loadCaptures(context)
            .filter { it.imagePaths.firstOrNull() !in dbPaths }
        return dbItems + legacyCaptures + memories
    }

    fun reminderMemories(context: Context): List<MemoryItem> {
        return allMemories(context).filter { it.schedules.isNotEmpty() }
    }

    fun findMemoryById(context: Context, id: String?): MemoryItem? {
        val numericId = id?.toLongOrNull()
        if (numericId != null) {
            MindCoreRepository.getInstance(context).getScreenshotById(numericId)?.let {
                return it.toMemoryItem()
            }
        }
        return allMemories(context).find { it.id == id }
    }

    fun filterTagsFor(context: Context): List<Pair<String, Int>> {
        val all = allMemories(context)
        if (all.isEmpty()) return listOf("All" to 0)

        val counts = linkedMapOf<String, Int>()
        counts["All"] = all.size
        for (item in all) {
            val cat = item.categoryTag.trim()
            if (cat.isNotEmpty()) {
                counts[cat] = (counts[cat] ?: 0) + 1
            }
        }
        return counts.entries.map { it.key to it.value }
    }

    fun deleteMemories(context: Context, items: List<MemoryItem>) {
        if (items.isEmpty()) return
        val repo = MindCoreRepository.getInstance(context)
        val ids = mutableSetOf<String>()
        val paths = mutableSetOf<String>()
        for (item in items) {
            ids.add(item.id)
            item.id.toLongOrNull()?.let { idLong ->
                ReminderAlarmScheduler.cancelAlarm(context, idLong)
                repo.deleteScreenshot(idLong)
            }
            for (path in item.imagePaths) {
                paths.add(path)
                repo.getScreenshotByFilePath(path)?.let {
                    ReminderAlarmScheduler.cancelAlarm(context, it.id)
                    repo.deleteScreenshot(it.id)
                }
            }
        }
        memories.removeAll { it.id in ids }
        CapturedMemoryStore.deleteCaptures(context, ids, paths)
    }

    val memories = mutableListOf<MemoryItem>()

    val collections = mutableListOf(
        CollectionItem(
            id = "c1",
            title = "Japan Autumn 2026",
            description = "Train tickets, guesthouses, packing lists, and neighborhood food spots.",
            memoryCount = 2,
            label = "Travel",
            coverDrawables = listOf(R.drawable.sample_cover_travel, R.drawable.sample_cover_receipt, R.drawable.sample_cover_design),
            emptyPastelColor = R.color.ms_collection_empty_blue
        ),
        CollectionItem(
            id = "c2",
            title = "MindCore Build",
            description = "Material 3 design tokens, sweep gradient borders, local FTS5 + vector search notes.",
            memoryCount = 3,
            label = "Tech & Design",
            coverDrawables = listOf(R.drawable.sample_cover_design, R.drawable.sample_cover_code, R.drawable.sample_cover_travel),
            emptyPastelColor = R.color.ms_collection_empty_green
        ),
        CollectionItem(
            id = "c3",
            title = "Receipts & Bills",
            description = "Saved invoices, renewals, and warranty confirmations.",
            memoryCount = 1,
            label = "Finance",
            coverDrawables = emptyList(),
            emptyPastelColor = R.color.ms_collection_empty_yellow
        )
    )

    val suggestedQueries = listOf(
        "What time is my Shinkansen to Kyoto?",
        "Summarize the MindCore design tokens",
        "Show my upcoming meetings and todos",
        "Which packing items did I save for the trip?"
    )

    val headerMoodPrompts = listOf(
        "2 memories mention your upcoming Kyoto trip — tap to chat across them.",
        "Turn memories into treasures."
    )
}
