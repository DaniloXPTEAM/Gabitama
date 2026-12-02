package com.gabi.assistant.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.util.Base64
import android.util.Log
import androidx.core.content.ContextCompat
import com.gabi.assistant.ai.GabiTools
import com.gabi.assistant.ai.GeminiToolFormat
import com.google.gson.JsonObject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cliente Android do Gemini Live — grava o microfone de verdade, manda pro
 * modelo via WebSocket, toca a voz que volta, e trata interrupção (barge-in)
 * e chamada de ferramenta. Usa [GeminiLiveProtocol] (testável sem Android) pra
 * montar/interpretar as mensagens; aqui só tem a parte que PRECISA de
 * dispositivo real (AudioRecord/AudioTrack/WebSocket).
 *
 * Primeira versão testável (17/11/2026) — nunca rodou no aparelho ainda.
 */
@Singleton
class GeminiLiveClient @Inject constructor(
    @ApplicationContext private val context: Context
) {
    var apiKey: String = ""

    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS) // WebSocket de longa duração, sem timeout de leitura
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    @Volatile private var webSocket: WebSocket? = null
    @Volatile private var opening = false
    @Volatile private var generation = 0
    private var captureJob: Job? = null
    private var onToolCall: (suspend (String, JsonObject) -> String)? = null
    private var onUserSpeech: ((String) -> Unit)? = null
    private var onTurnFinished: ((String, String) -> Unit)? = null
    private var promptProvider: (suspend () -> String)? = null

    // Texto da troca atual, montado a partir dos pedaços de transcrição que chegam.
    private val userTurn = StringBuilder()
    private val assistantTurn = StringBuilder()
    private var userTurnClosed = true
    private var failuresWithoutSetup = 0

    /** Motivo de não estar conseguindo conversar (chave recusada, sem conexão…), pra tela mostrar. */
    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()
    private var reconnectJob: Job? = null
    private var reconnectAttempt = 0
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** O usuário quer a sessão ligada (mesmo que a conexão tenha caído e esteja reconectando). */
    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    /** Sessão pronta de verdade (setupComplete recebido, microfone mandando áudio). */
    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    // --- Reprodução: buffer contíguo, NUNCA reordenado. Um pedaço consumido só
    // parcialmente continua na FRENTE pro próximo write() — um bug real (fila
    // comum devolvendo o resto pro FIM) virou ruído puro num teste anterior
    // desta mesma integração (17/11/2026, script isolado em Python).
    private val playbackBuffer = java.util.ArrayDeque<Byte>()
    private val playbackLock = Any()
    private var audioTrack: AudioTrack? = null
    private var playbackJob: Job? = null

    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null

    /** Liga a sessão e mantém ligada: se a conexão cair (troca de rede, limite de
     *  duração da sessão do Google, etc.), reconecta sozinha até [disconnect].
     *  O prompt é pedido de novo a cada conexão, pra memória e data/hora estarem
     *  sempre atuais. */
    fun connect(
        promptProvider: suspend () -> String,
        onToolCall: suspend (name: String, args: JsonObject) -> String,
        onUserSpeech: (turnTextSoFar: String) -> Unit = {},
        onTurnFinished: (userText: String, assistantText: String) -> Unit = { _, _ -> },
    ) {
        this.promptProvider = promptProvider
        this.onToolCall = onToolCall
        this.onUserSpeech = onUserSpeech
        this.onTurnFinished = onTurnFinished
        _lastError.value = null
        failuresWithoutSetup = 0
        _isActive.value = true
        reconnectAttempt = 0
        open()
    }

    /** Manda um texto como entrada da conversa (instrução do próprio app: saudação,
     *  aviso de notificação). Só funciona com a sessão pronta. */
    fun sendText(text: String): Boolean {
        if (!_isConnected.value) return false
        return webSocket?.send(GeminiLiveProtocol.buildTextInputMessage(text)) ?: false
    }

    private fun open() {
        if (webSocket != null || opening || !_isActive.value) return
        val provider = promptProvider ?: return
        opening = true
        scope.launch {
            val systemPrompt = try {
                provider()
            } catch (e: Exception) {
                Log.e(TAG, "open: falha montando o prompt: ${e.message}")
                opening = false
                scheduleReconnect()
                return@launch
            }
            if (!_isActive.value) {
                opening = false
                return@launch
            }
            val request = Request.Builder()
                .url("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent")
                .addHeader("x-goog-api-key", apiKey)
                .build()
            val gen = ++generation
            webSocket = client.newWebSocket(request, listenerFor(systemPrompt, gen))
            opening = false
        }
    }

    private fun listenerFor(systemPrompt: String, gen: Int) = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: okhttp3.Response) {
                Log.d(TAG, "onOpen: handshake WebSocket ok, montando setup")
                try {
                    val tools = GeminiToolFormat.toFunctionDeclarations(GabiTools.definitions)
                    val setupMsg = GeminiLiveProtocol.buildSetupMessage(systemPrompt, tools)
                    Log.d(TAG, "onOpen: setup montado (${setupMsg.toByteArray(Charsets.UTF_8).size} bytes), mandando")
                    val sent = webSocket.send(setupMsg)
                    Log.d(TAG, "onOpen: webSocket.send retornou $sent")
                } catch (e: Throwable) {
                    Log.e(TAG, "onOpen: EXCECAO montando/mandando setup: ${e::class.simpleName}: ${e.message}", e)
                }
            }

            // O servidor do Gemini Live manda o JSON em frames BINARIOS (confirmado
            // 17/11/2026); sem este override o OkHttp descarta tudo em silencio.
            override fun onMessage(webSocket: WebSocket, bytes: okio.ByteString) {
                onMessage(webSocket, bytes.utf8())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val event = GeminiLiveProtocol.parseServerMessage(text)
                if (event is GeminiLiveEvent.AudioChunk) {
                    GeminiLiveProtocol.outputTranscriptIn(text)?.let {
                        Log.d(TAG, "[ela disse] $it")
                        assistantTurn.append(it)
                    }
                }
                if (event is GeminiLiveEvent.Unknown && isWorthLogging(text)) {
                    Log.d(TAG, "onMessage: evento nao reconhecido, raw=${text.take(300)}")
                }
                handleServerMessage(webSocket, event)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: okhttp3.Response?) {
                Log.e(TAG, "WebSocket falhou: ${t.message}, httpCode=${response?.code}")
                if (gen != generation) return
                if (response?.code == 401 || response?.code == 403) {
                    // Chave recusada não se resolve tentando de novo — para e avisa.
                    _lastError.value = "A chave do Gemini foi recusada (erro ${response.code})."
                    disconnect()
                    return
                }
                noteFailure(null)
                onDropped(gen)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "onClosed: code=$code reason=$reason")
                if (gen == generation && code != 1000) noteFailure(reason)
                onDropped(gen)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "onClosing: code=$code reason=$reason")
            }
    }

    /** Callbacks de uma conexão antiga (já trocada por outra, ou fechada pelo app) são
     *  ignorados, senão derrubariam a conexão nova que veio da reconexão. */
    @Synchronized
    private fun onDropped(gen: Int) {
        if (gen != generation) return
        generation++
        webSocket = null
        teardown()
        scheduleReconnect()
    }

    /** Depois de algumas falhas seguidas sem nunca ficar pronta, a tela passa a mostrar
     *  o motivo em vez de ficar em "Conectando…" sem explicação. */
    private fun noteFailure(serverReason: String?) {
        failuresWithoutSetup++
        val quota = serverReason?.contains("quota", ignoreCase = true) == true ||
            serverReason?.contains("exceeded", ignoreCase = true) == true
        when {
            quota -> _lastError.value = "Limite de uso do Gemini atingido. Tentando de novo…"
            failuresWithoutSetup >= 3 -> _lastError.value = "Sem conexão com a Gabi. Tentando de novo…"
        }
    }

    private fun scheduleReconnect() {
        if (!_isActive.value) return
        val delayMs = minOf(1_000L shl minOf(reconnectAttempt, 4), 15_000L)
        reconnectAttempt++
        Log.d(TAG, "reconectando em ${delayMs}ms (tentativa $reconnectAttempt)")
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            open()
        }
    }

    @Synchronized
    fun disconnect() {
        _isActive.value = false
        generation++
        reconnectJob?.cancel()
        reconnectJob = null
        val ws = webSocket
        webSocket = null
        ws?.close(1000, "fechado pelo app")
        teardown()
    }

    private fun teardown() {
        _isConnected.value = false
        _isSpeaking.value = false
        stopCapture()
        stopPlayback()
    }

    private fun isWorthLogging(raw: String): Boolean {
        val compact = raw.filterNot { it.isWhitespace() }
        if (compact == "{}" || compact == "{\"serverContent\":{}}") return false
        return listOf("voiceActivity", "sessionResumptionUpdate", "usageMetadata").none { compact.contains(it) }
    }

    private fun handleServerMessage(webSocket: WebSocket, event: GeminiLiveEvent) {
        when (event) {
            GeminiLiveEvent.SetupComplete -> {
                Log.d(TAG, "SetupComplete: ligando captura de microfone + playback")
                reconnectAttempt = 0
                failuresWithoutSetup = 0
                _lastError.value = null
                _isConnected.value = true
                startCapture(webSocket)
                startPlayback()
            }
            is GeminiLiveEvent.AudioChunk -> {
                _isSpeaking.value = true
                val pcm = Base64.decode(event.base64Pcm, Base64.NO_WRAP)
                synchronized(playbackLock) { pcm.forEach { playbackBuffer.addLast(it) } }
            }
            GeminiLiveEvent.Interrupted -> {
                // Interrupção de verdade descarta o que ainda não tocou — senão ela
                // "continua falando" o resto antigo por cima de quem a interrompeu
                // (mesmo bug achado e corrigido no script de teste isolado).
                synchronized(playbackLock) { playbackBuffer.clear() }
                _isSpeaking.value = false
                finishTurn()
            }
            GeminiLiveEvent.TurnComplete -> {
                _isSpeaking.value = false
                finishTurn()
            }
            is GeminiLiveEvent.ToolCall -> {
                val callback = onToolCall ?: return
                scope.launch {
                    val results = event.calls.map { call ->
                        Log.d(TAG, "[ferramenta] ${call.name} ${call.args}")
                        val output = try {
                            callback(call.name, call.args)
                        } catch (e: Exception) {
                            "Não consegui fazer isso: ${e.message}"
                        }
                        Log.d(TAG, "[ferramenta] ${call.name} -> $output")
                        ToolCallResult(call.id, call.name, output)
                    }
                    webSocket.send(GeminiLiveProtocol.buildToolResponseMessage(results))
                }
            }
            is GeminiLiveEvent.InputTranscript -> {
                Log.d(TAG, "[você disse] ${event.text}")
                if (userTurnClosed) {
                    userTurn.clear()
                    userTurnClosed = false
                }
                userTurn.append(event.text)
                onUserSpeech?.invoke(userTurn.toString())
            }
            is GeminiLiveEvent.OutputTranscript -> {
                Log.d(TAG, "[ela disse] ${event.text}")
                assistantTurn.append(event.text)
            }
            is GeminiLiveEvent.Unknown -> {}
        }
    }

    private fun finishTurn() {
        val user = userTurn.toString().trim()
        val assistant = assistantTurn.toString().trim()
        userTurn.clear()
        assistantTurn.clear()
        userTurnClosed = true
        if (user.isNotEmpty() || assistant.isNotEmpty()) onTurnFinished?.invoke(user, assistant)
    }

    private fun startCapture(webSocket: WebSocket) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.e(TAG, "startCapture: sem permissao RECORD_AUDIO, abortando")
            return
        }

        val minBuffer = AudioRecord.getMinBufferSize(
            GeminiLiveProtocol.INPUT_SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) {
            Log.e(TAG, "startCapture: minBuffer invalido ($minBuffer), abortando")
            return
        }

        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                GeminiLiveProtocol.INPUT_SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                minBuffer * 2
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "startCapture: SecurityException criando AudioRecord: ${e.message}")
            return
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "startCapture: AudioRecord nao inicializou (state=${record.state})")
            record.release()
            return
        }
        audioRecord = record

        if (AcousticEchoCanceler.isAvailable()) {
            echoCanceler = try {
                AcousticEchoCanceler.create(record.audioSessionId)?.apply { enabled = true }
            } catch (e: Exception) {
                null
            }
        }

        try {
            record.startRecording()
        } catch (e: Exception) {
            Log.e(TAG, "startCapture: falha ao startRecording: ${e.message}")
            stopCapture()
            return
        }

        Log.d(TAG, "startCapture: microfone ligado de verdade, mandando audio")
        captureJob = scope.launch {
            val buffer = ByteArray(minBuffer)
            while (isActive) {
                val read = record.read(buffer, 0, buffer.size)
                if (read <= 0) continue
                val chunk = if (read == buffer.size) buffer else buffer.copyOf(read)
                val base64 = Base64.encodeToString(chunk, Base64.NO_WRAP)
                webSocket.send(GeminiLiveProtocol.buildAudioChunkMessage(base64))
            }
        }
    }

    private fun stopCapture() {
        captureJob?.cancel()
        captureJob = null
        try {
            if (audioRecord?.recordingState == AudioRecord.RECORDSTATE_RECORDING) audioRecord?.stop()
        } catch (_: Exception) {}
        audioRecord?.release()
        audioRecord = null
        echoCanceler?.release()
        echoCanceler = null
    }

    private var mediaVolumeBefore: Int? = null

    private fun raiseMediaVolume() {
        runCatching {
            val am = context.getSystemService(android.media.AudioManager::class.java) ?: return
            val stream = android.media.AudioManager.STREAM_MUSIC
            if (mediaVolumeBefore == null) mediaVolumeBefore = am.getStreamVolume(stream)
            am.setStreamVolume(stream, am.getStreamMaxVolume(stream), 0)
        }
    }

    private fun restoreMediaVolume() {
        val previous = mediaVolumeBefore ?: return
        mediaVolumeBefore = null
        runCatching {
            context.getSystemService(android.media.AudioManager::class.java)
                ?.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, previous, 0)
        }
    }

    private fun startPlayback() {
        raiseMediaVolume()
        val minBuffer = AudioTrack.getMinBufferSize(
            GeminiLiveProtocol.OUTPUT_SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val track = AudioTrack.Builder()
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(GeminiLiveProtocol.OUTPUT_SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build()
            )
            .setBufferSizeInBytes(minBuffer * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        audioTrack = track
        track.play()

        playbackJob = scope.launch {
            val chunk = ByteArray(1024)
            while (isActive) {
                val n: Int
                synchronized(playbackLock) {
                    n = minOf(chunk.size, playbackBuffer.size)
                    for (i in 0 until n) chunk[i] = playbackBuffer.removeFirst()
                }
                if (n > 0) {
                    track.write(chunk, 0, n)
                } else {
                    delay(20)
                }
            }
        }
    }

    private fun stopPlayback() {
        restoreMediaVolume()
        playbackJob?.cancel()
        playbackJob = null
        synchronized(playbackLock) { playbackBuffer.clear() }
        try {
            audioTrack?.stop()
        } catch (_: Exception) {}
        audioTrack?.release()
        audioTrack = null
    }

    companion object {
        private const val TAG = "GeminiLiveClient"
    }
}
