package com.openminis.app.backup

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.novoagentehb.app.data.local.ChatMessageDao
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Grava o chat da Gabi na pasta escolhida pelo usuário (SAF, OpenDocumentTree).
 *
 * Fluxo: escreve o pacote numa pasta temporária privada, copia cada arquivo
 * para uma subpasta `gabi-chat-<data>` dentro da pasta escolhida e apaga a
 * temporária. Só lê o banco; não apaga nem altera dados.
 */
@Singleton
class GabiChatBackupService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val chatMessageDao: ChatMessageDao,
) {
    suspend fun exportToTree(treeUri: Uri): String = withContext(Dispatchers.IO) {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val temp = File(context.cacheDir, "gabi-chat-tmp-$stamp")
        check(temp.mkdirs() || temp.isDirectory) { "não foi possível criar a pasta temporária" }
        try {
            val counts = GabiChatBackupSource.exportTo(chatMessageDao, temp)
            val root = DocumentFile.fromTreeUri(context, treeUri)
                ?: error("pasta escolhida inacessível")
            check(root.canWrite()) { "sem permissão de escrita na pasta escolhida" }
            val target = root.createDirectory("gabi-chat-$stamp")
                ?: error("não foi possível criar a subpasta na pasta escolhida")
            var copied = 0
            temp.listFiles().orEmpty().sortedBy { it.name }.forEach { source ->
                val doc = target.createFile("application/octet-stream", source.name)
                    ?: error("não foi possível criar ${source.name}")
                val out = context.contentResolver.openOutputStream(doc.uri)
                    ?: error("não foi possível abrir ${source.name} para escrita")
                out.use { dest -> source.inputStream().use { it.copyTo(dest) } }
                copied += 1
            }
            "Backup do chat salvo em \"${target.name}\": ${counts.sessions} sessões, " +
                "${counts.messages} mensagens (${counts.skippedReceipts} recibos ignorados), $copied arquivos."
        } finally {
            temp.deleteRecursively()
        }
    }
}
