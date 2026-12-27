package com.mindcore.oss.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper

class MindCoreDbHelper(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {
    private val appContext: Context = context.applicationContext
    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_SCREENSHOTS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                file_path TEXT NOT NULL UNIQUE,
                captured_at INTEGER NOT NULL,
                source_package TEXT,
                processing_tier INTEGER NOT NULL DEFAULT 0,
                processing_status TEXT NOT NULL DEFAULT 'PENDING',
                error_message TEXT,
                ocr_text TEXT NOT NULL DEFAULT '',
                title TEXT NOT NULL DEFAULT '',
                summary TEXT NOT NULL DEFAULT '',
                category TEXT NOT NULL DEFAULT 'other',
                tags TEXT NOT NULL DEFAULT '',
                detected_datetime TEXT,
                reminder_snippet TEXT NOT NULL DEFAULT '',
                todo_items_json TEXT NOT NULL DEFAULT '',
                is_alarm_muted INTEGER NOT NULL DEFAULT 0,
                is_reminder_dismissed INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        setupFtsSchema(db)

        db.execSQL(
            """
            CREATE TABLE $TABLE_COLLECTIONS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL UNIQUE COLLATE NOCASE,
                description TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_COLLECTION_ITEMS (
                collection_id INTEGER NOT NULL,
                screenshot_id INTEGER NOT NULL,
                assigned_by TEXT NOT NULL DEFAULT 'AI',
                added_at INTEGER NOT NULL,
                PRIMARY KEY (collection_id, screenshot_id),
                FOREIGN KEY (collection_id) REFERENCES $TABLE_COLLECTIONS(id) ON DELETE CASCADE,
                FOREIGN KEY (screenshot_id) REFERENCES $TABLE_SCREENSHOTS(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL("CREATE INDEX idx_screenshots_captured_at ON $TABLE_SCREENSHOTS(captured_at DESC)")
        db.execSQL("CREATE INDEX idx_collection_items_screenshot ON $TABLE_COLLECTION_ITEMS(screenshot_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching {
                db.execSQL(
                    "ALTER TABLE $TABLE_SCREENSHOTS ADD COLUMN reminder_snippet TEXT NOT NULL DEFAULT ''"
                )
            }
        }
        if (oldVersion < 3) {
            runCatching {
                db.execSQL(
                    "ALTER TABLE $TABLE_SCREENSHOTS ADD COLUMN todo_items_json TEXT NOT NULL DEFAULT ''"
                )
            }
        }
        if (oldVersion < 4) {
            runCatching {
                db.execSQL(
                    "ALTER TABLE $TABLE_SCREENSHOTS ADD COLUMN is_alarm_muted INTEGER NOT NULL DEFAULT 0"
                )
            }
            migrateLegacyAlarmMutePrefs(db)
        }
        if (oldVersion < 5) {
            runCatching {
                db.execSQL(
                    "ALTER TABLE $TABLE_SCREENSHOTS ADD COLUMN is_reminder_dismissed INTEGER NOT NULL DEFAULT 0"
                )
            }
        }
    }

    private fun migrateLegacyAlarmMutePrefs(db: SQLiteDatabase) {
        runCatching {
            val prefs = appContext.getSharedPreferences(LEGACY_PREFS_ALARMS, Context.MODE_PRIVATE)
            val allEntries = prefs.all
            if (allEntries.isNotEmpty()) {
                for ((key, value) in allEntries) {
                    if (!key.startsWith("muted_") || value != true) continue
                    val id = key.removePrefix("muted_").toLongOrNull() ?: continue
                    db.execSQL(
                        "UPDATE $TABLE_SCREENSHOTS SET is_alarm_muted = 1 WHERE id = ?",
                        arrayOf(id)
                    )
                }
                prefs.edit().clear().apply()
            }
            appContext.deleteSharedPreferences(LEGACY_PREFS_ALARMS)
        }
    }

    private fun setupFtsSchema(db: SQLiteDatabase) {
        if (hasCompileOption(db, "ENABLE_FTS5")) {
            if (tryCreateSchemaWithSavepoint(db, "fts5_setup") { createFts5Schema(it) }) {
                return
            }
            dropFtsArtifacts(db)
        }

        if (hasCompileOption(db, "ENABLE_FTS4") || hasCompileOption(db, "ENABLE_FTS3")) {
            if (tryCreateSchemaWithSavepoint(db, "fts4_setup") { createFts4Schema(it) }) {
                return
            }
            dropFtsArtifacts(db)
        }
    }

    private fun tryCreateSchemaWithSavepoint(
        db: SQLiteDatabase,
        savepointName: String,
        block: (SQLiteDatabase) -> Unit
    ): Boolean {
        db.execSQL("SAVEPOINT $savepointName")
        return try {
            block(db)
            db.execSQL("RELEASE SAVEPOINT $savepointName")
            true
        } catch (_: SQLiteException) {
            runCatching { db.execSQL("ROLLBACK TO SAVEPOINT $savepointName") }
            runCatching { db.execSQL("RELEASE SAVEPOINT $savepointName") }
            false
        }
    }

    private fun hasCompileOption(db: SQLiteDatabase, optionName: String): Boolean {
        return try {
            db.rawQuery("PRAGMA compile_options", null).use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.getString(0).orEmpty().equals(optionName, ignoreCase = true)) {
                        return true
                    }
                }
            }
            false
        } catch (_: SQLiteException) {
            false
        }
    }

    private fun createFts5Schema(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE VIRTUAL TABLE $TABLE_SCREENSHOTS_FTS USING fts5(
                title,
                tags,
                summary,
                ocr_text,
                content='$TABLE_SCREENSHOTS',
                content_rowid='id',
                tokenize='porter unicode61'
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TRIGGER screenshots_ai AFTER INSERT ON $TABLE_SCREENSHOTS BEGIN
                INSERT INTO $TABLE_SCREENSHOTS_FTS(rowid, title, tags, summary, ocr_text)
                VALUES (new.id, new.title, new.tags, new.summary, new.ocr_text);
            END
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TRIGGER screenshots_ad AFTER DELETE ON $TABLE_SCREENSHOTS BEGIN
                INSERT INTO $TABLE_SCREENSHOTS_FTS($TABLE_SCREENSHOTS_FTS, rowid, title, tags, summary, ocr_text)
                VALUES ('delete', old.id, old.title, old.tags, old.summary, old.ocr_text);
            END
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TRIGGER screenshots_au AFTER UPDATE ON $TABLE_SCREENSHOTS BEGIN
                INSERT INTO $TABLE_SCREENSHOTS_FTS($TABLE_SCREENSHOTS_FTS, rowid, title, tags, summary, ocr_text)
                VALUES ('delete', old.id, old.title, old.tags, old.summary, old.ocr_text);
                INSERT INTO $TABLE_SCREENSHOTS_FTS(rowid, title, tags, summary, ocr_text)
                VALUES (new.id, new.title, new.tags, new.summary, new.ocr_text);
            END
            """.trimIndent()
        )
    }

    private fun createFts4Schema(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE VIRTUAL TABLE $TABLE_SCREENSHOTS_FTS USING fts4(
                title,
                tags,
                summary,
                ocr_text,
                content='$TABLE_SCREENSHOTS',
                tokenize=porter
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TRIGGER screenshots_ai AFTER INSERT ON $TABLE_SCREENSHOTS BEGIN
                INSERT INTO $TABLE_SCREENSHOTS_FTS(docid, title, tags, summary, ocr_text)
                VALUES (new.id, new.title, new.tags, new.summary, new.ocr_text);
            END
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TRIGGER screenshots_ad AFTER DELETE ON $TABLE_SCREENSHOTS BEGIN
                DELETE FROM $TABLE_SCREENSHOTS_FTS WHERE docid = old.id;
            END
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TRIGGER screenshots_au AFTER UPDATE ON $TABLE_SCREENSHOTS BEGIN
                DELETE FROM $TABLE_SCREENSHOTS_FTS WHERE docid = old.id;
                INSERT INTO $TABLE_SCREENSHOTS_FTS(docid, title, tags, summary, ocr_text)
                VALUES (new.id, new.title, new.tags, new.summary, new.ocr_text);
            END
            """.trimIndent()
        )
    }

    private fun dropFtsArtifacts(db: SQLiteDatabase) {
        runCatching { db.execSQL("DROP TRIGGER IF EXISTS screenshots_ai") }
        runCatching { db.execSQL("DROP TRIGGER IF EXISTS screenshots_ad") }
        runCatching { db.execSQL("DROP TRIGGER IF EXISTS screenshots_au") }
        runCatching { db.execSQL("DROP TABLE IF EXISTS $TABLE_SCREENSHOTS_FTS") }
    }

    fun getFtsMode(db: SQLiteDatabase): FtsMode {
        db.rawQuery(
            "SELECT sql FROM sqlite_master WHERE type = 'table' AND name = ?",
            arrayOf(TABLE_SCREENSHOTS_FTS)
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                val sql = cursor.getString(0).orEmpty()
                return when {
                    sql.contains("fts5", ignoreCase = true) -> FtsMode.FTS5
                    sql.contains("fts4", ignoreCase = true) || sql.contains("fts3", ignoreCase = true) -> FtsMode.FTS4
                    else -> FtsMode.NONE
                }
            }
        }
        return FtsMode.NONE
    }

    fun isFts5Table(db: SQLiteDatabase): Boolean = getFtsMode(db) == FtsMode.FTS5

    enum class FtsMode {
        FTS5,
        FTS4,
        NONE
    }

    companion object {
        const val DATABASE_NAME = "mindcore_iteration1.db"
        const val DATABASE_VERSION = 5
        private const val LEGACY_PREFS_ALARMS = "mindcore_alarm_prefs"

        const val TABLE_SCREENSHOTS = "screenshots"
        const val TABLE_SCREENSHOTS_FTS = "screenshots_fts"
        const val TABLE_COLLECTIONS = "collections"
        const val TABLE_COLLECTION_ITEMS = "collection_items"
    }
}
