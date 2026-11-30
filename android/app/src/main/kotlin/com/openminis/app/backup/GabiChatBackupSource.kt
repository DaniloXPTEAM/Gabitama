package com.openminis.app.backup

import com.novoagentehb.app.data.local.ChatMessageDao
import com.novoagentehb.app.data.local.ChatMessageEntity
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Fonte de leitura do chat da Gabi para o backup. Somente leitura da Room.
 * Não grava no banco e não altera o esquema.
 */
object GabiChatBackupSource {

    fun toBackupRow(entity: ChatMessageEntity): GabiChatRow = GabiChatRow(
        id = entity.id,
        sessionId = entity.sessionId,
        role = entity.role,
        content = entity.content,
        modelUsed = entity.modelUsed,
        createdAt = entity.createdAt,
    )

    suspend fun readRows(dao: ChatMessageDao): List<GabiChatRow> =
        dao.allForBackup().map(::toBackupRow)

    /** Lê o chat e escreve o pacote em [dataDir] fora da thread principal. */
    suspend fun exportTo(dao: ChatMessageDao, dataDir: File): GabiChatPackageCounts = withContext(Dispatchers.IO) {
        GabiChatBackupMapper.writePackage(dataDir, readRows(dao))
    }
}
