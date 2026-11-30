package com.openminis.app.backup

import com.novoagentehb.app.data.local.ChatMessageEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class GabiChatBackupSourceTest {

    @Test
    fun entity_maps_every_field_the_backup_needs() {
        val entity = ChatMessageEntity(
            id = 42L,
            sessionId = "sessao-1",
            role = "ASSISTANT",
            content = "resposta",
            taskId = "t-9",
            providerUsed = "gemini",
            modelUsed = "modelo-x",
            createdAt = 1_234_567L,
        )
        val row = GabiChatBackupSource.toBackupRow(entity)
        assertEquals(GabiChatRow(42L, "sessao-1", "ASSISTANT", "resposta", "modelo-x", 1_234_567L), row)
    }

    @Test
    fun entity_without_model_keeps_null_model() {
        val row = GabiChatBackupSource.toBackupRow(
            ChatMessageEntity(id = 1L, sessionId = "s", role = "USER", content = "oi", createdAt = 1L),
        )
        assertEquals(null, row.modelUsed)
    }
}
