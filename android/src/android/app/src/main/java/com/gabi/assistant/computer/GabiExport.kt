package com.gabi.assistant.computer

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File

/**
 * Cópia no celular do que a Gabi cria, tudo numa pasta só: imagens em Imagens/Gabi e arquivos em
 * Download/Gabi. Os originais continuam dentro do aplicativo.
 */
internal object GabiExport {
    private val IMAGES = setOf("png", "jpg", "jpeg", "webp", "gif")
    private val TYPES = mapOf(
        "png" to "image/png", "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "webp" to "image/webp", "gif" to "image/gif",
        "html" to "text/html", "css" to "text/css", "js" to "text/javascript", "txt" to "text/plain",
        "md" to "text/markdown", "pdf" to "application/pdf", "csv" to "text/csv", "json" to "application/json",
    )

    fun save(context: Context, file: File) {
        // Antes do Android 10 gravar aqui pediria permissão de armazenamento.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !file.isFile || file.length() == 0L) return
        runCatching {
            val extension = file.extension.lowercase()
            val image = extension in IMAGES
            val folder = (if (image) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOWNLOADS) + "/Gabi/"
            val collection = if (image) MediaStore.Images.Media.EXTERNAL_CONTENT_URI else MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val resolver = context.contentResolver
            // Uma nova versão do mesmo arquivo substitui a anterior.
            resolver.delete(
                collection,
                "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?",
                arrayOf(file.name, folder),
            )
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, TYPES[extension] ?: "application/octet-stream")
                put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            }
            val uri = resolver.insert(collection, values) ?: return
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        }.onFailure { Log.w("GabiExport", "não copiei um arquivo para a pasta Gabi") }
    }

    /** Os arquivos que o computador criou ou mudou nesta tarefa. */
    fun saveWork(context: Context, session: String, since: Long) {
        val workspace = File(context.filesDir, "minis-sessions/$session/workspace")
        workspace.walkTopDown().maxDepth(3)
            .filter { it.isFile && !it.name.startsWith(".") && it.lastModified() >= since && it.extension.lowercase() in TYPES }
            .take(30)
            .forEach { save(context, it) }
    }
}
