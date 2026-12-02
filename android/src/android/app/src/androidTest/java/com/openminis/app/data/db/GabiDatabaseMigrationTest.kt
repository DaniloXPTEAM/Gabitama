package com.openminis.app.data.db

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.novoagentehb.app.data.local.ChatMessageEntity
import com.novoagentehb.app.data.local.MemoryItemEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class GabiDatabaseMigrationTest {

    @get:Rule
    val migrationHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun upgrade12To13_preservesTamaDataCreatesGabiTablesAndSupportsDaoWrites() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "gabi-migration-test.db"
        context.deleteDatabase(databaseName)

        migrationHelper.createDatabase(databaseName, 12).apply {
            execSQL(
                """
                INSERT INTO sessions (id, model_id, created_at, updated_at, memory_enabled, edit_count)
                VALUES ('existing-session', 'test-model', 100, 200, 1, 0)
                """.trimIndent(),
            )
            close()
        }

        val migrated = migrationHelper.runMigrationsAndValidate(
            databaseName,
            13,
            false, // gabi_import_log é intencional e não é entidade do Room; as tabelas são conferidas abaixo
            AppDatabase.MIGRATION_12_13,
        )
        migrated.use { db ->
            db.query("SELECT model_id FROM sessions WHERE id = 'existing-session'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("test-model", cursor.getString(0))
            }

            listOf(
                "chat_messages",
                "memory_items",
                "goals",
                "reminders",
                "feed_events",
                "task_receipts",
                "skill_records",
                "browser_history",
                GabiLegacyDb.LOG_TABLE,
            ).forEach { table ->
                db.query(
                    "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?",
                    arrayOf(table),
                ).use { cursor ->
                    assertTrue("missing table $table after migration", cursor.moveToFirst())
                }
            }
        }

        val database = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .addMigrations(AppDatabase.MIGRATION_12_13)
            .build()
        try {
            runBlocking {
                database.memoryDao().upsert(
                    MemoryItemEntity(
                        category = "FACT",
                        memoryKey = "migration-test",
                        value = "Room DAO is usable after migration",
                    ),
                )
                assertNotNull(database.memoryDao().findByKey("migration-test"))
            }
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun legacyImport_copiesRowsOnceAndExposesThemThroughDao() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val legacyFile = File(context.cacheDir, "gabi-legacy-import-test.db")
        legacyFile.delete()

        SQLiteDatabase.openOrCreateDatabase(legacyFile, null).use { legacy ->
            GabiLegacyDb.CREATE_SQL.take(GabiLegacyDb.COLUMNS.size).forEach { legacy.execSQL(it) }
            legacy.execSQL(
                """
                INSERT INTO chat_messages (sessionId, role, content, createdAt)
                VALUES ('legacy-session', 'USER', 'legacy message', 123)
                """.trimIndent(),
            )
        }

        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val supportDb = database.openHelper.writableDatabase
            assertEquals(1, GabiLegacyDb.importFrom(supportDb, legacyFile))
            assertEquals(0, GabiLegacyDb.importFrom(supportDb, legacyFile))

            runBlocking {
                val messages = database.chatMessageDao().getRecentDesc()
                assertEquals(1, messages.size)
                assertEquals(ChatMessageEntity(
                    id = messages.single().id,
                    sessionId = "legacy-session",
                    role = "USER",
                    content = "legacy message",
                    createdAt = 123,
                ), messages.single())
            }
        } finally {
            database.close()
            legacyFile.delete()
        }
    }

    @Test
    fun stagedRealLegacyDatabase_importsAvailableTablesWithoutChangingRowCounts() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val legacyFile = context.getDatabasePath("novo_agente_hb.db")
        assumeTrue("stage the real legacy database in the target app's databases directory", legacyFile.isFile)

        val sourceCounts = SQLiteDatabase.openDatabase(
            legacyFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY,
        ).use { source ->
            GabiLegacyDb.COLUMNS.keys.associateWith { table ->
                val exists = source.rawQuery(
                    "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?",
                    arrayOf(table),
                ).use { cursor -> cursor.moveToFirst() }
                if (exists) {
                    source.rawQuery("SELECT COUNT(*) FROM `$table`", null).use { cursor ->
                        check(cursor.moveToFirst())
                        cursor.getInt(0)
                    }
                } else {
                    0
                }
            }
        }

        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val target = database.openHelper.writableDatabase
            GabiLegacyDb.importFrom(target, legacyFile)
            sourceCounts.forEach { (table, expectedCount) ->
                target.query("SELECT COUNT(*) FROM `$table`").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("row count for $table", expectedCount, cursor.getInt(0))
                }
            }
            target.query("SELECT COUNT(*) FROM `${GabiLegacyDb.LOG_TABLE}`").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(GabiLegacyDb.COLUMNS.size, cursor.getInt(0))
            }
        } finally {
            database.close()
        }
    }
}
