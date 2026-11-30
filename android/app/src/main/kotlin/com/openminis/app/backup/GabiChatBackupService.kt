package com.openminis.app.backup

import android.content.Context
import com.novoagentehb.app.data.local.ChatMessageDao
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Grava o chat da Gabi em `filesDir/backups/gabi-chat-<data>/`, uma pasta privada do app.
 * Só lê o banco. Não apaga nem altera dados existentes.
 */
@Singleton
class GabiChatBackupService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val chatMessageDao: ChatMessageDao,
) {
    suspend fun exportNow(): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val dir = File(context.filesDir, "backups/gabi-chat-$stamp")
        check(dir.mkdirs() || dir.isDirectory) { "não foi possível criar a pasta de backup" }
        val counts = GabiChatBackupSource.exportTo(chatMessageDao, dir)
        return "Backup do chat salvo: ${counts.sessions} sessões, ${counts.messages} mensagens " +
            "(${counts.skippedReceipts} recibos ignorados). Pasta: ${dir.name}"
    }
}
