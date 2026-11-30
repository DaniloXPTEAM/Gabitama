package com.novoagentehb.app.backup

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.novoagentehb.app.data.local.AppDatabase
import com.novoagentehb.app.data.local.ChatMessageEntity
import com.openminis.app.backup.GabiChatBackupSource
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Grava o chat a partir de um banco Room real (em memória) e confere o pacote.
 * Não toca o banco do aplicativo.
 */
@RunWith(AndroidJUnit4::class)
class GabiChatBackupInstrumentedTest {

    private lateinit var db: AppDatabase
    private lateinit var outDir: File

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        outDir = File(context.cacheDir, "gabi-chat-test-${System.nanoTime()}")
        outDir.mkdirs()
    }

    @After
    fun tearDown() {
        db.close()
        outDir.deleteRecursively()
    }

    @Test
    fun export_writes_sessions_and_messages_from_room() = runBlocking {
        val dao = db.chatMessageDao()
        dao.insert(ChatMessageEntity(sessionId = "sessao-a", role = "USER", content = "oi", createdAt = 1_000L))
        dao.insert(
            ChatMessageEntity(
                sessionId = "sessao-a", role = "ASSISTANT", content = "olá, tudo bem?",
                modelUsed = "modelo-x", createdAt = 2_000L,
            ),
        )
        dao.insert(ChatMessageEntity(sessionId = "sessao-a", role = "RECEIPT", content = "recibo", createdAt = 2_500L))
        dao.insert(ChatMessageEntity(sessionId = "sessao-b", role = "SYSTEM", content = "regra", createdAt = 500L))

        val counts = GabiChatBackupSource.exportTo(dao, outDir)

        assertEquals(2, counts.sessions)
        assertEquals(3, counts.messages)
        assertEquals(1, counts.skippedReceipts)

        val messageLines = outDir.listFiles()!!
            .filter { it.name.startsWith("messages") }
            .flatMap { it.readLines() }
            .filter { it.isNotBlank() }
        assertEquals(3, messageLines.size)
        assertTrue(messageLines.any { it.contains("olá, tudo bem?") })
        assertTrue(messageLines.none { it.contains("recibo") })
        assertTrue(messageLines.any { it.contains("\"role\":\"assistant\"") })

        val sessionLines = outDir.listFiles()!!
            .filter { it.name.startsWith("sessions") }
            .flatMap { it.readLines() }
            .filter { it.isNotBlank() }
        assertEquals(2, sessionLines.size)
    }
}
