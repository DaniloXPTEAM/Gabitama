package com.novoagentehb.app.gabi

import java.util.concurrent.atomic.AtomicLong

/**
 * Contadores sanitizados da cadeia de áudio do Gemini Live. Guardam apenas números, estados e
 * categorias de erro: nunca áudio bruto, chaves, tokens, transcrições ou conteúdo privado.
 * Ficam em memória, são zerados ao iniciar uma nova sessão e são lidos pelo `/diagnostico`.
 */
class LiveAudioDiagnostics {

    enum class MicPermission { UNKNOWN, GRANTED, DENIED }

    /** Categoria de erro, sem mensagem bruta do provedor. */
    enum class ErrorCategory { NONE, PERMISSION, CONNECTION, HANDSHAKE, CAPTURE, PLAYBACK, PROTOCOL, TIMEOUT }

    /** Motivo fixo de bloqueio da captura: texto livre nunca entra no relatório. */
    enum class CaptureBlock(val label: String) {
        NO_PERMISSION("sem permissão"),
        START_FAILED("falha ao iniciar"),
    }

    companion object {
        /** Identificador de modelo aceito no relatório; qualquer outra forma é ocultada. */
        private val MODEL_ID = Regex("^[a-z0-9][a-z0-9.\\-]{2,59}$")
    }

    data class Snapshot(
        val micPermission: MicPermission,
        val captureStarted: Boolean,
        val captureBlockedReason: CaptureBlock?,
        val bytesSent: Long,
        val bytesReceived: Long,
        val playbackStarted: Boolean,
        val bytesWritten: Long,
        val interruptions: Int,
        val resumes: Int,
        val reconnects: Int,
        val lastErrorCategory: ErrorCategory,
        val effectiveModel: String?,
    )

    private val bytesSent = AtomicLong()
    private val bytesReceived = AtomicLong()
    private val bytesWritten = AtomicLong()
    private val interruptions = AtomicLong()
    private val resumes = AtomicLong()
    private val reconnects = AtomicLong()

    @Volatile private var micPermission = MicPermission.UNKNOWN
    @Volatile private var captureStarted = false
    @Volatile private var captureBlockedReason: CaptureBlock? = null
    @Volatile private var playbackStarted = false
    @Volatile private var lastError = ErrorCategory.NONE
    @Volatile private var effectiveModel: String? = null

    fun reset() {
        bytesSent.set(0); bytesReceived.set(0); bytesWritten.set(0)
        interruptions.set(0); resumes.set(0); reconnects.set(0)
        micPermission = MicPermission.UNKNOWN
        captureStarted = false
        captureBlockedReason = null
        playbackStarted = false
        lastError = ErrorCategory.NONE
        effectiveModel = null
    }

    fun onMicPermission(permission: MicPermission) { micPermission = permission }

    fun onCaptureStarted() { captureStarted = true; captureBlockedReason = null }

    fun onCaptureBlocked(reason: CaptureBlock) { captureStarted = false; captureBlockedReason = reason; lastError = ErrorCategory.CAPTURE }

    fun onAudioSent(bytes: Int) { if (bytes > 0) bytesSent.addAndGet(bytes.toLong()) }

    fun onAudioReceived(bytes: Int) { if (bytes > 0) bytesReceived.addAndGet(bytes.toLong()) }

    /** Chamar somente com os bytes que o AudioTrack realmente aceitou. */
    fun onPlaybackWritten(acceptedBytes: Int) {
        if (acceptedBytes <= 0) return
        playbackStarted = true
        bytesWritten.addAndGet(acceptedBytes.toLong())
    }

    fun onInterrupted() { interruptions.incrementAndGet() }

    fun onResumed() { resumes.incrementAndGet() }

    fun onReconnected() { reconnects.incrementAndGet() }

    fun onError(category: ErrorCategory) { lastError = category }

    fun onModelResolved(model: String) {
        effectiveModel = if (MODEL_ID.matches(model)) model else "oculto (formato inválido)"
    }

    fun snapshot(): Snapshot = Snapshot(
        micPermission = micPermission,
        captureStarted = captureStarted,
        captureBlockedReason = captureBlockedReason,
        bytesSent = bytesSent.get(),
        bytesReceived = bytesReceived.get(),
        playbackStarted = playbackStarted,
        bytesWritten = bytesWritten.get(),
        interruptions = interruptions.get().toInt(),
        resumes = resumes.get().toInt(),
        reconnects = reconnects.get().toInt(),
        lastErrorCategory = lastError,
        effectiveModel = effectiveModel,
    )

    /** Texto curto e sanitizado para o relatório `/diagnostico`. */
    fun render(s: Snapshot = snapshot()): List<String> = listOf(
        "Permissão do microfone: ${s.micPermission.name.lowercase()}",
        "Captura PCM: " + if (s.captureStarted) "iniciada" else (s.captureBlockedReason?.let { "bloqueada (${it.label})" } ?: "não iniciada"),
        "Bytes enviados ao Live: ${s.bytesSent}",
        "Bytes recebidos do Live: ${s.bytesReceived}",
        "Reprodução PCM: " + if (s.playbackStarted) "iniciada, ${s.bytesWritten} bytes escritos" else "sem escrita no AudioTrack",
        "Interrupções: ${s.interruptions} · retomadas: ${s.resumes} · reconexões: ${s.reconnects}",
        "Última categoria de erro: ${s.lastErrorCategory.name.lowercase()}",
        "Modelo Live efetivo: ${s.effectiveModel ?: "não resolvido"}",
    )
}
