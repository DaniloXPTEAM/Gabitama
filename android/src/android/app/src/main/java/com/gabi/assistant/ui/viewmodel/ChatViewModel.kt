package com.gabi.assistant.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gabi.assistant.ai.CommandType
import com.gabi.assistant.ai.ParsedCommand
import com.gabi.assistant.data.model.Message
import com.gabi.assistant.data.model.VoiceState
import com.gabi.assistant.domain.JavisRepository
import com.gabi.assistant.voice.ContinuousMicMonitor
import com.gabi.assistant.voice.GeminiLiveClient
import com.gabi.assistant.voice.JavisSpeechRecognizer
import com.gabi.assistant.voice.JavisVoiceService
import com.gabi.assistant.voice.SpeechEvent
import com.gabi.assistant.voice.SpeechMatching
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.*
import javax.inject.Inject

/** Quanto tempo depois da última interação real ela continua respondendo sem
 *  precisar ouvir o nome de novo — igual o modo "follow-up" da Alexa/Google. */
// 20s (valor original) fechava a janela no meio de uma conversa real, com o usuário
// parando um instante pra pensar/ler a tela — ele esperava continuar sem repetir
// "Gabi" e ela "simplesmente parava de responder", sem aviso nenhum do porquê.
// Reportado e confirmado ao vivo em 13/10/2026.
private const val CONVERSATION_WINDOW_MS = 60_000L

// Fase 0 do plano de latência (alexa-referencia/PLANO_DE_ALTERACOES.md) — só
// medição, filtrar no logcat com `adb logcat -s GabiLatency`.
private const val LATENCY_TAG = "GabiLatency"

data class ChatUiState(
    val messages: List<Message> = emptyList(),
    val voiceState: VoiceState = VoiceState(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val pendingCommand: ParsedCommand? = null,
    val inputText: String = "",
    // Toque-pra-ativar (em vez de segurar): enquanto true, a Gabi volta a ouvir sozinha
    // depois de cada resposta dela, sem precisar tocar de novo — igual modo de voz do
    // ChatGPT. Só desliga quando o usuário toca de novo ou um erro real acontece.
    val continuousMode: Boolean = false,
    // Gemini Live com sessão pronta de verdade (false enquanto conecta/reconecta).
    val liveConnected: Boolean = false
)

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val repository: JavisRepository,
    private val speechRecognizer: JavisSpeechRecognizer,
    private val micMonitor: ContinuousMicMonitor,
    private val geminiLiveClient: GeminiLiveClient,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    // Controla a "janela de conversa ativa" do filtro de palavra de ativação — ver
    // uso em sendMessage(). 0 = nunca conversou ainda nesta sessão, sempre exige o nome.
    private var lastActiveConversationAt = 0L
    private var turnJob: Job? = null
    private var turnSerial = 0L
    private var listenJob: Job? = null

    val sessionId: String = repository.currentSessionId

    init {
        observeMessages()
        observeSpeech()
        observeProactiveNotifications()
        observeSpeakingForBargeIn()
        observeGeminiLive()
        sendGreeting()
    }

    private fun observeGeminiLive() {
        viewModelScope.launch {
            geminiLiveClient.isConnected.collect { connected ->
                _uiState.update { it.copy(liveConnected = connected) }
                if (connected) greetByLiveOnce()
            }
        }
        // Motivo de não conseguir conversar (chave recusada, sem conexão…) aparece na tela
        // em vez de ficar em "Conectando…" sem explicação.
        viewModelScope.launch {
            geminiLiveClient.lastError.collect { msg ->
                if (msg != null) _uiState.update { it.copy(error = msg) }
            }
        }
        // Desligado por fora (botão "Parar" da notificação): a tela volta a refletir isso.
        viewModelScope.launch {
            geminiLiveClient.isActive.collect { active ->
                if (!active && _uiState.value.continuousMode) {
                    _uiState.update { it.copy(continuousMode = false) }
                    stopVoiceService()
                }
            }
        }
    }

    /**
     * Fase 4 (barge-in): assim que ela COMEÇA a falar, se o modo contínuo estiver
     * ligado, liga o monitor leve de microfone — sem isso, interromper ela no meio da
     * fala não tinha como funcionar (o reconhecedor pesado só reabria depois dela
     * terminar, `speak()` é suspend até o fim). Quando ela termina de falar (sozinha
     * ou interrompida), o caminho de sempre em `sendMessage()`/`confirmPendingCommand()`
     * já volta a chamar `continueListeningIfContinuous()`.
     */
    private fun observeSpeakingForBargeIn() {
        viewModelScope.launch {
            repository.isSpeaking.collect { speaking ->
                // Modo contínuo agora é o Gemini Live, que já trata interrupção sozinho.
                if (speaking && _uiState.value.continuousMode && !geminiLiveClient.isActive.value) {
                    startMicMonitor()
                }
            }
        }
    }

    /** Liga o monitor leve (sem foco de áudio) — quando ele detectar voz, para o
     *  monitor, interrompe a fala dela se estiver falando (barge-in), e abre o
     *  reconhecedor de verdade pra capturar o que o usuário disse. */
    private fun startMicMonitor() {
        if (micMonitor.isRunning) return
        micMonitor.start {
            micMonitor.stop()
            if (!_uiState.value.continuousMode) return@start
            cancelActiveTurn()
            startVoiceService()
        }
    }

    /** Enquanto esta tela (o app) estiver aberta, deixa a Gabi avisar sozinha sobre WhatsApp/Gmail novos. */
    private fun observeProactiveNotifications() {
        viewModelScope.launch {
            repository.watchProactiveNotifications(sessionId)
        }
    }

    private fun observeMessages() {
        viewModelScope.launch {
            repository.getMessages(sessionId).collect { msgs ->
                _uiState.update { it.copy(messages = msgs) }
            }
        }
    }

    private fun observeSpeech() {
        viewModelScope.launch {
            speechRecognizer.events.collect { event ->
                when (event) {
                    is SpeechEvent.Started -> {
                        _uiState.update { it.copy(voiceState = it.voiceState.copy(isListening = true)) }
                    }
                    is SpeechEvent.Partial -> {
                        _uiState.update { it.copy(voiceState = it.voiceState.copy(partialText = event.text)) }
                    }
                    is SpeechEvent.Result -> {
                        _uiState.update {
                            it.copy(
                                voiceState = it.voiceState.copy(isListening = false, partialText = ""),
                                inputText = event.text
                            )
                        }
                        sendMessage(event.text, fromVoice = true)
                    }
                    is SpeechEvent.Error -> {
                        // Códigos 6/7 (timeout/sem fala reconhecida) são o normal do modo
                        // contínuo — a maior parte do tempo ouvindo é silêncio ou ruído
                        // ambiente. Sem tratar isso como "erro real", cada silêncio derrubava
                        // o modo contínuo de vez, obrigando a tocar de novo toda hora.
                        // -1 (NO_SPEECH_DETECTED) adicionado em 13/10/2026: confirmado ao
                        // vivo em log que o serviço de voz do aparelho (Xiaomi/AGSA) devolve
                        // esse código o tempo todo, mesmo com o usuário falando normalmente —
                        // tratar como erro grave desligava o modo contínuo sem motivo real.
                        val expected = event.code == 7 || event.code == 6 || event.code == -1 || event.code == JavisSpeechRecognizer.WATCHDOG_TIMEOUT
                        _uiState.update {
                            it.copy(
                                voiceState = it.voiceState.copy(isListening = false, partialText = ""),
                                error = if (expected) null else event.message,
                                continuousMode = if (expected) it.continuousMode else false
                            )
                        }
                        if (expected && _uiState.value.continuousMode) {
                            continueListeningIfContinuous(500L)
                        } else if (!expected) {
                            micMonitor.stop()
                            listenJob?.cancel()
                            stopVoiceService()
                        }
                    }
                    is SpeechEvent.Ended -> {
                        _uiState.update { it.copy(voiceState = it.voiceState.copy(isListening = false)) }
                    }
                    is SpeechEvent.Stopped -> {
                        // A stop requested by this UI already cleared continuousMode.
                        // Do not cancel a later farewell or typed turn because of it.
                        if (!_uiState.value.continuousMode) return@collect
                        _uiState.update { it.copy(continuousMode = false, voiceState = it.voiceState.copy(isListening = false, partialText = "")) }
                        micMonitor.stop()
                        cancelActiveTurn()
                    }
                }
            }
        }
    }

    // Só texto: a voz robótica do Android falava a saudação ao abrir o app. Quem
    // cumprimenta em voz é o Gemini Live, na primeira vez que a conversa conecta.
    private fun sendGreeting() {
        viewModelScope.launch { repository.recordGreeting(sessionId) }
    }

    private var liveGreeted = false

    private fun greetByLiveOnce() {
        if (liveGreeted) return
        liveGreeted = true
        viewModelScope.launch {
            delay(600)
            geminiLiveClient.sendText(repository.liveGreetingInstruction())
        }
    }

    /**
     * Manda a fala/texto pro repositório, que roteia via IA (ou regex offline se não
     * houver IA disponível) e decide sozinho se alguma ação precisa de confirmação —
     * a tela só reage ao resultado, não faz sua própria classificação por regex antes
     * (isso já causou um bug: uma ação identificada só pela IA nunca pedia confirmação
     * nem executava, porque essa checagem local não sabia dela).
     */
    /**
     * [fromVoice] distingue fala captada pelo microfone (onde o filtro de palavra de
     * ativação abaixo se aplica) de texto DIGITADO na tela de Chat (onde não faz
     * sentido nenhum exigir "Gabi" — quem está digitando pra ela já está,
     * obviamente, falando com ela).
     */
    fun sendMessage(text: String, fromVoice: Boolean = false) {
        if (text.isBlank()) return

        // Botões Sim/Não só existem na tela de Chat — quem fala com a Gabi pela tela
        // inicial (o uso normal, ela é assistente de VOZ) nunca via essa UI, então toda
        // ação que pedia confirmação (mandar WhatsApp, alarme…) ficava pendurada pra
        // sempre: a Gabi perguntava em voz alta, o usuário respondia "sim" falando, e
        // essa resposta ia pro Groq como mensagem nova, ignorando o comando pendente
        // por completo. Intercepta a resposta aqui antes de rotear pra IA.
        _uiState.value.pendingCommand?.let { _ ->
            when (matchesConfirmation(text)) {
                true -> { confirmPendingCommand(true); return }
                false -> { confirmPendingCommand(false); return }
                null -> _uiState.update { it.copy(pendingCommand = null) } // resposta ambígua: não trava a conversa, segue como mensagem nova
            }
        }

        // "Gabi, vai dormir"/"se desliga": pedido explícito (24/08/2026) de desligar o
        // modo de escuta contínua por voz, sem precisar tocar na tela nem fechar o app
        // de verdade — checado localmente (sem chamar a IA) pra ser instantâneo e
        // confiável, em vez de depender do modelo interpretar certo.
        if (_uiState.value.continuousMode && matchesSleepCommand(text)) {
            toggleContinuousMode()
            launchTurn {
                repository.sayAsAssistant("Tá bom, parei de ouvir. Toca em mim de novo quando precisar.", sessionId)
            }
            return
        }

        // Pedido explícito (26/08/2026): no modo contínuo, ela só deve reagir quando
        // chamada pelo nome (ou variação tipo "Gabi, vamos conversar") — senão qualquer
        // papo dela perto de outras pessoas vira comando sem querer. Fica ativa por
        // uma JANELA depois de cada interação real (segue o padrão da Alexa/Google:
        // não precisa repetir o nome toda vez numa conversa contínua, só depois de um
        // silêncio). Só vale pra fala captada pelo microfone — texto digitado no chat
        // é sempre intencional, não precisa "chamar" ela por escrito. Também não se
        // aplica às respostas de confirmação/sono acima, que já retornaram antes daqui.
        val now = System.currentTimeMillis()
        val inActiveWindow = now - lastActiveConversationAt < CONVERSATION_WINDOW_MS
        if (fromVoice && !inActiveWindow && !containsWakeWord(text)) {
            // O handler de SpeechEvent.Result (acima) já escreveu este texto em
            // inputText antes de chamar sendMessage() — sem limpar aqui, ele ficava
            // visível na caixa pra sempre (texto "escrito mas nunca enviado"),
            // parecendo que o app travou. Reportado e confirmado ao vivo em 13/10/2026.
            _uiState.update { it.copy(inputText = "") }
            continueListeningIfContinuous()
            return
        }
        lastActiveConversationAt = now
        val cleanedText = if (fromVoice) stripWakeWord(text) else text

        launchTurn {
            _uiState.update { it.copy(isLoading = true, inputText = "", error = null) }
            repository.sendMessage(cleanedText, sessionId)
                .onSuccess { outcome -> _uiState.update { it.copy(pendingCommand = outcome.pendingCommand) } }
                .onFailure { e -> _uiState.update { it.copy(error = "A Gabi não conseguiu responder: ${e.message ?: "erro desconhecido"}") } }
        }
    }

    private fun cancelActiveTurn() {
        turnSerial++
        listenJob?.cancel()
        listenJob = null
        turnJob?.cancel()
        turnJob = null
        repository.stopSpeaking()
        _uiState.update { it.copy(isLoading = false, voiceState = it.voiceState.copy(isListening = false, partialText = "")) }
    }

    /** Only the current turn can update UI and reopen the microphone. */
    private fun launchTurn(block: suspend () -> Unit) {
        cancelActiveTurn()
        micMonitor.stop()
        speechRecognizer.stopListening()
        val serial = turnSerial
        turnJob = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (serial == turnSerial) _uiState.update { it.copy(error = "Não consegui concluir: ${e.message ?: e::class.simpleName}") }
            } finally {
                if (serial == turnSerial) {
                    _uiState.update { it.copy(isLoading = false) }
                    Log.d(LATENCY_TAG, "T7 fim do turno, religando escuta t=${SystemClock.elapsedRealtime()}")
                    continueListeningIfContinuous()
                }
            }
        }.also { it.start() }
    }

    /** During a conversation, listen directly; RMS monitoring is only for barge-in. */
    private fun continueListeningIfContinuous(delayMs: Long = 200L) {
        listenJob?.cancel()
        micMonitor.stop()
        if (!_uiState.value.continuousMode) return
        // O microfone é do Gemini Live enquanto ele estiver ligado — religar o
        // reconhecedor antigo aqui faria os dois disputarem o microfone.
        if (geminiLiveClient.isActive.value) return
        listenJob = viewModelScope.launch {
            delay(delayMs)
            if (_uiState.value.continuousMode) startVoiceService()
        }
    }

    /**
     * Toque único na Gabi/botão de mic: liga ou desliga o modo de escuta contínua.
     *
     * Antes chamava `speechRecognizer.startListening()` direto — isso só funciona com
     * a Gabi em primeiro plano; assim que outro app assume a tela (ex.: pedir pra abrir
     * o YouTube e depois pedir outro trailer), o Android para de entregar áudio pro
     * reconhecedor de um app em segundo plano sem justificativa. Já existia um serviço
     * em primeiro plano pronto pra isso (`JavisVoiceService`, tipo "microphone", com
     * notificação própria) mas nunca tinha sido ligado a este fluxo — reportado em
     * 24/08/2026 ("uma vez que o app [YouTube] estivesse aberto, ela não conseguia
     * atender a novos pedidos").
     */
    /**
     * "Gabi Live" (17/11/2026): nesta versão experimental, o modo contínuo liga o
     * Gemini Live (voz/IA primária) em vez do reconhecedor antigo — ele já cuida de
     * ouvir, decidir, falar e aceitar interrupção numa conexão só. O pipeline antigo
     * (JavisSpeechRecognizer/ContinuousMicMonitor/sendMessage por texto) continua no
     * arquivo, mas fica sem uso enquanto essa troca não for revertida nem limpa de
     * vez — primeira prioridade é confirmar o Gemini Live funcionando no aparelho.
     */
    fun toggleContinuousMode() {
        val turningOn = !_uiState.value.continuousMode
        _uiState.update { it.copy(continuousMode = turningOn) }
        cancelActiveTurn()
        micMonitor.stop()
        if (turningOn) {
            connectGeminiLive()
        } else {
            geminiLiveClient.disconnect()
            stopVoiceService()
        }
    }

    private fun connectGeminiLive() {
        geminiLiveClient.apiKey = com.gabi.assistant.GabiKeys.GEMINI_API_KEY
        if (geminiLiveClient.apiKey.isBlank()) {
            _uiState.update { it.copy(continuousMode = false, error = "Falta a chave do Gemini (local.properties).") }
            return
        }
        repository.stopSpeaking()
        try {
            context.startForegroundService(
                Intent(context, JavisVoiceService::class.java).apply {
                    action = JavisVoiceService.ACTION_START_GEMINI_LIVE
                }
            )
        } catch (e: Exception) {
            Log.w("ChatViewModel", "Serviço em primeiro plano não subiu: ${e.message}")
        }
        geminiLiveClient.connect(
            promptProvider = { repository.buildGeminiLiveSystemPrompt() },
            onToolCall = { name, args -> repository.executeToolCallForGeminiLive(name, args) },
            onUserSpeech = { repository.noteLiveUserSpeech(it) },
            onTurnFinished = { user, assistant -> onLiveTurnFinished(user, assistant) },
        )
    }

    /** Fim de uma troca por voz: grava no histórico e trata "Gabi, vai dormir". */
    private fun onLiveTurnFinished(user: String, assistant: String) {
        viewModelScope.launch {
            repository.recordLiveTurn(user, assistant)
            // Frase curta de despedida — "desliga a luz" numa frase longa não desliga a Gabi.
            val short = SpeechMatching.normalize(user).split(" ").size <= 6
            if (_uiState.value.continuousMode && short && SpeechMatching.matchesSleepCommand(user)) {
                delay(1500) // deixa ela terminar de se despedir
                if (_uiState.value.continuousMode) toggleContinuousMode()
            }
        }
    }

    private fun startVoiceService() {
        val intent = Intent(context, JavisVoiceService::class.java).apply {
            action = JavisVoiceService.ACTION_START_LISTENING
        }
        micMonitor.stop()
        try {
            context.startForegroundService(intent)
        } catch (e: Exception) {
            _uiState.update { it.copy(continuousMode = false, error = "Não consegui iniciar o microfone: ${e.message}") }
        }
    }

    private fun stopVoiceService() {
        speechRecognizer.stopListening()
        context.stopService(Intent(context, JavisVoiceService::class.java))
    }

    fun confirmPendingCommand(confirmed: Boolean) {
        val cmd = _uiState.value.pendingCommand ?: return
        _uiState.update { it.copy(pendingCommand = null) }

        launchTurn {
            if (!confirmed) {
                repository.sayAsAssistant("Beleza, não vou fazer isso.", sessionId)
            } else {
                _uiState.update { it.copy(isLoading = true) }
                val override = repository.executeConfirmedCommand(cmd)
                currentCoroutineContext().ensureActive()
                val reply = override ?: when (cmd.type) {
                    CommandType.CALL_CONTACT, CommandType.CALL_NUMBER -> "Ligando para ${cmd.target}…"
                    CommandType.SET_ALARM -> "Configurando alarme…"
                    else -> "Pronto."
                }
                repository.sayAsAssistant(reply, sessionId)
            }
        }
    }

    /**
     * Minúsculo, sem acento, sem pontuação — o reconhecedor de voz às vezes devolve
     * "Sim." ou "Sim!" com pontuação, o que quebrava o match antigo (só tirava acento,
     * não pontuação) e fazia respostas curtas caírem como "ambíguas" à toa.
     */
    private fun matchesConfirmation(text: String): Boolean? = SpeechMatching.matchesConfirmation(text)

    private fun matchesSleepCommand(text: String): Boolean = SpeechMatching.matchesSleepCommand(text)

    /** Detecta o nome dela na fala — "gabi" como palavra inteira, não substring de outra coisa. */
    private fun containsWakeWord(text: String): Boolean {
        val norm = SpeechMatching.normalize(text)
        return norm.split(" ").any { it == "gabi" }
    }

    /** Tira o "Gabi" do início da frase antes de mandar pra IA, pra não confundir o pedido de verdade. */
    private fun stripWakeWord(text: String): String =
        text.replace(Regex("(?i)\\bgabi\\b[,]?\\s*"), " ").trim().ifBlank { text }

    fun updateInput(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    fun dismissError() {
        _uiState.update { it.copy(error = null) }
    }

    override fun onCleared() {
        cancelActiveTurn()
        micMonitor.stop()
        stopVoiceService()
        speechRecognizer.destroy()
        geminiLiveClient.disconnect()
        super.onCleared()
    }
}
