package com.novoagentehb.app.backup

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.novoagentehb.app.data.local.AppDatabase
import com.novoagentehb.app.data.local.ChatMessageEntity
import com.openminis.app.backup.BackupCategory
import com.openminis.app.backup.BackupFormat
import com.openminis.app.backup.BackupPackageReader
import com.openminis.app.backup.GabiChatBackupService
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Monta o pacote com o serviço real, Room real e sistema de arquivos do emulador,
 * e confere a leitura com o leitor do Tama. Não grava no banco do app.
 */
@RunWith(AndroidJUnit4::class)
class GabiChatPackageDeviceTest {

    private lateinit var db: AppDatabase
    private lateinit var temp: File

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        temp = File(context.cacheDir, "gabi-device-pkg-${System.nanoTime()}")
    }

    @After
    fun tearDown() {
        db.close()
        temp.deleteRecursively()
    }

    @Test
    fun staged_package_is_readable_by_tama_reader() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dao = db.chatMessageDao()
        dao.insert(ChatMessageEntity(sessionId = "dev-a", role = "USER", content = "oi", createdAt = 1_000L))
        dao.insert(ChatMessageEntity(sessionId = "dev-a", role = "ASSISTANT", content = "olá", modelUsed = "m", createdAt = 2_000L))
        dao.insert(ChatMessageEntity(sessionId = "dev-a", role = "RECEIPT", content = "recibo", createdAt = 2_500L))

        val service = GabiChatBackupService(context, dao)
        val counts = service.stagePackage(temp)
        assertEquals(2, counts.messages)
        assertEquals(1, counts.skippedReceipts)

        val reader = BackupPackageReader(temp)
        val manifest = reader.readManifest()
        assertEquals(BackupFormat.CURRENT, manifest.format)
        assertEquals(2, manifest.categories[BackupCategory.CHATS.key]!!.messages)
        reader.assertNoUndeclaredEncryption(manifest)
        assertTrue("integridade: ${reader.verifyIntegrity(manifest)}", reader.verifyIntegrity(manifest).isEmpty())
        assertTrue(reader.memberNames().contains("data/messages.jsonl"))
        // O banco não é alterado: as 3 linhas continuam lá, inclusive o recibo.
        assertEquals(3, dao.allForBackup().size)
    }
}
