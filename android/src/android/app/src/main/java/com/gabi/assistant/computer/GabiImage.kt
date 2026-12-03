package com.gabi.assistant.computer

import ai.tama.media.AndroidMediaImageServices
import ai.tama.media.MediaImageGate
import ai.tama.media.MediaPermissionObservation
import ai.tama.tools.ImageGenerationTool
import android.content.Context
import io.github.nanomuse.avatar.ImageGen
import io.github.nanomuse.media.MediaOffloadHandler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

/**
 * Imagem pedida na conversa com a Gabi: usa o mesmo gerador do computador (Agnes primeiro, depois
 * os outros cadastrados) e a imagem aparece na própria conversa.
 */
object GabiImage {
    /** Começo de uma mensagem que mostra uma imagem: "[[imagem]]/caminho\nlegenda". */
    const val MARK = "[[imagem]]"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _since = MutableStateFlow<List<Long>>(emptyList())
    /** Quando começou cada desenho em andamento, para a tela mostrar o tempo. */
    val since = _since.asStateFlow()

    /** Pedir a imagem falando já é a autorização; não há segunda pergunta. */
    private val gate = object : MediaImageGate {
        override suspend fun allow(endpoint: ImageGen.Endpoint, prompt: String, size: String, sessionId: String?, freshApproval: Boolean) = true
        override fun observe(endpoint: ImageGen.Endpoint, sessionId: String?): MediaPermissionObservation =
            object : MediaPermissionObservation {
                override fun isCurrent() = true
                override fun close() = Unit
            }
    }

    /** [post] grava na conversa uma mensagem com imagem; [say] fala um aviso de erro. */
    fun start(context: Context, prompt: String, post: suspend (String) -> Unit, say: suspend (String) -> Unit): String {
        val app = context.applicationContext
        val started = System.currentTimeMillis()
        _since.update { it + started }
        scope.launch {
            try {
                val path = create(app, prompt)
                if (path != null) post("$MARK$path\nPronto, olha só.")
                else say("Não consegui criar a imagem agora. Confira se há um provedor de imagem em Ajustes.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                say("Não consegui criar a imagem agora.")
            } finally {
                _since.update { it - started }
            }
        }
        return "Estou desenhando. Já mostro aqui."
    }

    private suspend fun create(context: Context, prompt: String): String? {
        val session = GabiComputer.sessionId(context)
        val handler = MediaOffloadHandler(context, AndroidMediaImageServices(context), gate)
        val result = ImageGenerationTool.execute(
            JSONObject().put("prompt", prompt).toString(), "Imagem",
            File(context.filesDir, "minis-sessions/$session/attachments"),
        ) { text, size -> handler.generateImage(text, size, session, personShortcut = true) }
        val path = result.imageFilePath.takeIf { result.success }
        if (path != null) GabiExport.save(context, File(path))
        return path
    }
}
