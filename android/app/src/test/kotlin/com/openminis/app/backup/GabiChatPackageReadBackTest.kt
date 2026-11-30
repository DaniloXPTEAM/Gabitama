package com.openminis.app.backup

import java.io.File
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Leitura de volta do pacote da Gabi com o leitor do Tama, sem gravar no banco.
 */
class GabiChatPackageReadBackTest {
    private lateinit var root: File

    @Before
    fun setUp() {
        root = createTempDir(prefix = "gabi-readback")
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun row(id: Long, session: String, role: String, text: String, at: Long) =
        GabiChatRow(id, session, role, text, modelUsed = null, createdAt = at)

    private fun buildPackage(): Int {
        val rows = listOf(
            row(1L, "a", "USER", "oi", 1_000L),
            row(2L, "a", "ASSISTANT", "olá, tudo bem?", 2_000L),
            row(3L, "a", "RECEIPT", "recibo", 2_500L),
            row(4L, "b", "SYSTEM", "regra", 500L),
        )
        val dataDir = File(root, "data").apply { mkdirs() }
        val counts = GabiChatBackupMapper.writePackage(dataDir, rows)
        GabiChatPackageManifest.write(root, counts.messages, appVersion = "test", nowMillis = 1_700_000_000_000L)
        return counts.messages
    }

    @Test
    fun reader_accepts_manifest_and_integrity() {
        buildPackage()
        val reader = BackupPackageReader(root)
        val manifest = reader.readManifest()

        assertEquals(BackupFormat.CURRENT, manifest.format)
        assertEquals(3, manifest.categories[BackupCategory.CHATS.key]!!.messages)
        assertEquals(false, manifest.categories[BackupCategory.CHATS.key]!!.encrypted)
        reader.assertNoUndeclaredEncryption(manifest)
        assertTrue("integridade falhou: ${reader.verifyIntegrity(manifest)}", reader.verifyIntegrity(manifest).isEmpty())
        val names = reader.memberNames()
        assertTrue(names.contains("data/messages.jsonl"))
        assertTrue(names.contains("data/sessions.jsonl"))
    }

    @Test
    fun messages_read_back_in_order_with_text_parts() {
        buildPackage()
        val lines = File(root, "data/messages.jsonl").readLines().filter { it.isNotBlank() }
        val envelopes = lines.map { BackupFormat.json.parseToJsonElement(it).jsonObject }
        assertEquals(listOf("MessageV2", "MessageV2", "MessageV2"), envelopes.map { it["t"]!!.jsonPrimitive.content })
        val texts = envelopes.map { env ->
            env["d"]!!.jsonObject["parts"]!!.jsonArray.single().jsonObject["value"]!!.jsonPrimitive.content
        }
        assertEquals(listOf("oi", "olá, tudo bem?", "regra"), texts)
    }

    @Test
    fun tampered_message_file_is_detected_by_integrity() {
        buildPackage()
        File(root, "data/messages.jsonl").appendText("{\"t\":\"MessageV2\",\"v\":1,\"d\":{}}\n")
        val failures = BackupPackageReader(root).verifyIntegrity()
        assertEquals(listOf("data/messages.jsonl"), failures)
    }
}
