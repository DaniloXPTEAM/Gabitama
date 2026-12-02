package com.openminis.app.data.db

import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File

/**
 * Gabi data inside the Tama V2 database (`minis.db`, version 13).
 *
 * Non-destructive: the eight Gabi tables are created with the same columns as the
 * Gabi Room schema v2 (`novo_agente_hb.db`). Rows are copied from a Gabi database
 * file with INSERT ... SELECT. Nothing is dropped, renamed or overwritten.
 * Each table is imported once; the import log lives in `gabi_import_log`.
 */
object GabiLegacyDb {

    const val LOG_TABLE = "gabi_import_log"

    /** Gabi table name -> column list (same order in source and target). */
    internal val COLUMNS: LinkedHashMap<String, String> = linkedMapOf(
        "chat_messages" to "id, sessionId, role, content, taskId, providerUsed, modelUsed, createdAt",
        "memory_items" to "id, category, memoryKey, value, provenance, confidence, useCount, lastUsedAt, createdAt",
        "goals" to "id, title, description, category, status, linkedTaskIds, progressPercent, createdAt, updatedAt",
        "reminders" to "id, title, triggerAtMillis, triggered, createdAt",
        "feed_events" to "id, sourcePackage, sourceLabel, title, body, kind, isRead, createdAt",
        "task_receipts" to "taskId, idempotencyKey, goalId, capabilityName, riskLevel, status, summary, verifiedOutcome, errorCode, providerUsed, durationMs, createdAt",
        "skill_records" to "skillId, name, sourceType, version, summary, scope, manifestOrigin, enabledByUser, untrustedContentFlag, updatedAt",
        "browser_history" to "id, url, title, visitedAt",
    )

    /** Same CREATE statements as Gabi schema v2 (IF NOT EXISTS). */
    internal val CREATE_SQL: List<String> = listOf(
        "CREATE TABLE IF NOT EXISTS `chat_messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` TEXT NOT NULL, `role` TEXT NOT NULL, `content` TEXT NOT NULL, `taskId` TEXT, `providerUsed` TEXT, `modelUsed` TEXT, `createdAt` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `memory_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `category` TEXT NOT NULL, `memoryKey` TEXT NOT NULL, `value` TEXT NOT NULL, `provenance` TEXT NOT NULL, `confidence` REAL NOT NULL, `useCount` INTEGER NOT NULL, `lastUsedAt` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `goals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `category` TEXT NOT NULL, `status` TEXT NOT NULL, `linkedTaskIds` TEXT NOT NULL, `progressPercent` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `reminders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `triggerAtMillis` INTEGER NOT NULL, `triggered` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `feed_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sourcePackage` TEXT NOT NULL, `sourceLabel` TEXT NOT NULL, `title` TEXT NOT NULL, `body` TEXT NOT NULL, `kind` TEXT NOT NULL, `isRead` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `task_receipts` (`taskId` TEXT NOT NULL, `idempotencyKey` TEXT NOT NULL, `goalId` INTEGER, `capabilityName` TEXT NOT NULL, `riskLevel` TEXT NOT NULL, `status` TEXT NOT NULL, `summary` TEXT NOT NULL, `verifiedOutcome` INTEGER NOT NULL, `errorCode` TEXT, `providerUsed` TEXT, `durationMs` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`taskId`))",
        "CREATE TABLE IF NOT EXISTS `skill_records` (`skillId` TEXT NOT NULL, `name` TEXT NOT NULL, `sourceType` TEXT NOT NULL, `version` TEXT NOT NULL, `summary` TEXT NOT NULL, `scope` TEXT NOT NULL, `manifestOrigin` TEXT NOT NULL, `enabledByUser` INTEGER NOT NULL, `untrustedContentFlag` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`skillId`))",
        "CREATE TABLE IF NOT EXISTS `browser_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `url` TEXT NOT NULL, `title` TEXT NOT NULL, `visitedAt` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `$LOG_TABLE` (`table_name` TEXT NOT NULL, `rows_copied` INTEGER NOT NULL, `imported_at` INTEGER NOT NULL, PRIMARY KEY(`table_name`))",
    )

    /** Migration 12 -> 13 body: creates the tables only. No data is touched. */
    fun createTables(db: SupportSQLiteDatabase) {
        CREATE_SQL.forEach { db.execSQL(it) }
        // BrowserHistoryEntity declara este índice; sem ele o Room recusa a atualização 12→13.
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_browser_history_visitedAt` ON `browser_history` (`visitedAt`)")
    }

    /**
     * Copies rows from a Gabi database file into this database. Idempotent per table.
     * Returns the number of rows copied in this call. A missing file is a no-op.
     */
    fun importFrom(db: SupportSQLiteDatabase, legacyFile: File): Int {
        if (!legacyFile.isFile) return 0
        createTables(db)
        var copied = 0
        db.execSQL("ATTACH DATABASE ? AS gabi_legacy", arrayOf(legacyFile.absolutePath))
        try {
            db.beginTransaction()
            try {
                for ((table, cols) in COLUMNS) {
                    val done = db.query("SELECT 1 FROM `$LOG_TABLE` WHERE table_name = ?", arrayOf(table))
                        .use { it.moveToFirst() }
                    if (done) continue
                    val srcExists = db.query(
                        "SELECT 1 FROM gabi_legacy.sqlite_master WHERE type = 'table' AND name = ?",
                        arrayOf(table),
                    ).use { it.moveToFirst() }
                    var rows = 0
                    if (srcExists) {
                        db.execSQL("INSERT OR IGNORE INTO `$table` ($cols) SELECT $cols FROM gabi_legacy.`$table`")
                        db.query("SELECT changes()").use { c -> if (c.moveToFirst()) rows = c.getInt(0) }
                    }
                    db.execSQL(
                        "INSERT OR REPLACE INTO `$LOG_TABLE` (table_name, rows_copied, imported_at) VALUES (?, ?, ?)",
                        arrayOf(table, rows, System.currentTimeMillis()),
                    )
                    copied += rows
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } finally {
            db.execSQL("DETACH DATABASE gabi_legacy")
        }
        return copied
    }
}
