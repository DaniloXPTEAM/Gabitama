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
 * Layout do pacote (igual ao do Tama): `manifest.json` na raiz e os dados em
 * `data/`. O pacote é montado numa pasta temporária privada, copiado para uma
 * subpasta `gabi-chat-<data>` da pasta escolhida e a temporária é apagada.
 * Só lê o banco; não apaga nem altera dados.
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
            val counts = stagePackage(temp)

            val root = DocumentFile.fromTreeUri(context, treeUri)
                ?: error("pasta escolhida inacessível")
            check(root.canWrite()) { "sem permissão de escrita na pasta escolhida" }
            val target = root.createDirectory("gabi-chat-$stamp")
                ?: error("não foi possível criar a subpasta na pasta escolhida")

            var copied = 0
            val base = temp.canonicalFile
            base.walkTopDown().filter { it.isFile }.sortedBy { it.path }.forEach { source ->
                val parts = source.relativeTo(base).path.split(File.separatorChar)
                var dir: DocumentFile = target
                for (folder in parts.dropLast(1)) {
                    dir = dir.findFile(folder)?.takeIf { it.isDirectory }
                        ?: dir.createDirectory(folder)
                        ?: error("não foi possível criar a pasta $folder")
                }
                val name = parts.last()
                val doc = dir.createFile("application/octet-stream", name)
                    ?: error("não foi possível criar $name")
                val out = context.contentResolver.openOutputStream(doc.uri)
                    ?: error("não foi possível abrir $name para escrita")
                out.use { dest -> source.inputStream().use { it.copyTo(dest) } }
                copied += 1
            }
            "Backup do chat salvo em \"${target.name}\": ${counts.sessions} sessões, " +
                "${counts.messages} mensagens (${counts.skippedReceipts} recibos ignorados), $copied arquivos."
        } finally {
            temp.deleteRecursively()
        }
    }

    /**
     * Monta o pacote completo (dados em `data/` e `manifest.json`) dentro de [temp].
     * Não usa SAF; é a parte testável no emulador com Room real.
     */
    suspend fun stagePackage(temp: File): GabiChatPackageCounts = withContext(Dispatchers.IO) {
        check(temp.mkdirs() || temp.isDirectory) { "não foi possível criar a pasta do pacote" }
        val dataDir = File(temp, "data").apply { mkdirs() }
        val counts = GabiChatBackupSource.exportTo(chatMessageDao, dataDir)
        GabiChatPackageManifest.write(temp, counts.messages, appVersion())
        counts
    }

    private fun appVersion() = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    }.getOrDefault("?")
}
