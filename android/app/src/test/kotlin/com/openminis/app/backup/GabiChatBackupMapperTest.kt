package com.openminis.app.backup

import java.io.File
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GabiChatBackupMapperTest {
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = createTempDir(prefix = "gabi-chat-backup")
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun row(id: Long, session: String, role: String, text: String, at: Long, model: String? = null) =
        GabiChatRow(id = id, sessionId = session, role = role, content = text, modelUsed = model, createdAt = at)

    @Test
    fun roles_map_to_portable_names_and_receipts_are_dropped() {
        assertEquals("user", GabiChatBackupMapper.portableRole("USER"))
        assertEquals("assistant", GabiChatBackupMapper.portableRole("ASSISTANT"))
        assertEquals("system", GabiChatBackupMapper.portableRole("SYSTEM"))
        assertNull(GabiChatBackupMapper.portableRole("RECEIPT"))
    }

    @Test
    fun iso8601_is_utc_with_seconds() {
        assertEquals("1970-01-01T00:00:00Z", GabiChatBackupMapper.iso8601(0L))
        assertEquals("2026-11-30T12:00:00Z", GabiChatBackupMapper.iso8601(1_796_040_000_000L))
    }

    @Test
    fun message_record_uses_contentpart_text_shape() {
        val rec = GabiChatBackupMapper.messageRecord(
            row(7L, "s1", "USER", "olá", 0L),
            role = "user",
            sortOrder = 3,
        )
        assertEquals("gabi-7", rec["id"]!!.jsonPrimitive.content)
        assertEquals("s1", rec["sessionId"]!!.jsonPrimitive.content)
        assertEquals("user", rec["role"]!!.jsonPrimitive.content)
        assertEquals(3, rec["sortOrder"]!!.jsonPrimitive.content.toInt())
        val part = rec["parts"]!!.jsonArray.single().jsonObject
        assertEquals("text", part["type"]!!.jsonPrimitive.content)
        assertEquals("olá", part["value"]!!.jsonPrimitive.content)
    }

    @Test
    fun session_record_takes_bounds_and_last_model() {
        val rows = listOf(
            row(1L, "s1", "USER", "primeiro", 1_000L),
            row(2L, "s1", "ASSISTANT", "segundo", 5_000L, model = "modelo-a"),
            row(3L, "s1", "USER", "terceiro", 9_000L),
        )
        val s = GabiChatBackupMapper.sessionRecord("s1", rows)
        assertEquals("s1", s["id"]!!.jsonPrimitive.content)
        assertEquals("Gabi", s["title"]!!.jsonPrimitive.content)
        assertEquals("modelo-a", s["modelId"]!!.jsonPrimitive.content)
        assertEquals("terceiro", s["lastMessage"]!!.jsonPrimitive.content)
        assertEquals("gabitama", s["source"]!!.jsonPrimitive.content)
        assertEquals(GabiChatBackupMapper.iso8601(1_000L), s["createdAt"]!!.jsonPrimitive.content)
        assertEquals(GabiChatBackupMapper.iso8601(9_000L), s["updatedAt"]!!.jsonPrimitive.content)
    }

    @Test
    fun write_package_counts_sessions_messages_and_skipped_receipts() {
        val rows = listOf(
            row(1L, "a", "USER", "oi", 1_000L),
            row(2L, "a", "ASSISTANT", "oi, tudo bem?", 2_000L, model = "m"),
            row(3L, "a", "RECEIPT", "recibo de tarefa", 2_500L),
            row(4L, "b", "SYSTEM", "regra", 500L),
        )
        val counts = GabiChatBackupMapper.writePackage(dir, rows)
        assertEquals(GabiChatPackageCounts(sessions = 2, messages = 3, skippedReceipts = 1), counts)
        val sessionsFile = dir.listFiles()!!.filter { it.name.startsWith("sessions") }
        val messagesFile = dir.listFiles()!!.filter { it.name.startsWith("messages") }
        assertTrue(sessionsFile.isNotEmpty())
        assertTrue(messagesFile.isNotEmpty())
        assertTrue(messagesFile.sumOf { it.readText().lines().count { l -> l.isNotBlank() } } == 3)
    }
}
