package com.gabi.assistant.domain

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import com.gabi.assistant.accessibility.JavisAccessibilityService
import com.gabi.assistant.ai.AiToolRouter
import com.gabi.assistant.ai.ClaudeProvider
import com.gabi.assistant.ai.CommandParser
import com.gabi.assistant.ai.CommandType
import com.gabi.assistant.ai.JavisPersonality
import com.gabi.assistant.ai.OpenRouterProvider
import com.gabi.assistant.ai.ParsedCommand
import com.gabi.assistant.ai.RouteResult
import com.gabi.assistant.ai.ToolCall
import com.gabi.assistant.ai.ToolCallFunction
import com.gabi.assistant.ai.ToolMessage
import com.gabi.assistant.data.db.MessageDao
import com.gabi.assistant.data.model.AiMessage
import com.gabi.assistant.data.model.Message
import com.gabi.assistant.data.model.MemoryType
import com.gabi.assistant.data.model.MessageRole
import com.gabi.assistant.memory.MemoryManager
import com.gabi.assistant.notifications.JavisNotificationListenerService
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import com.gabi.assistant.bluetooth.BluetoothController
import com.gabi.assistant.reminder.ReminderScheduler
import com.gabi.assistant.skills.SpotifyClient
import com.gabi.assistant.skills.WeatherAgent
import com.gabi.assistant.storage.JavisPreferences
import com.gabi.assistant.util.ShareHelper
import com.gabi.assistant.voice.AndroidTtsFallback
import com.gabi.assistant.voice.ElevenLabsTts
import com.gabi.assistant.voice.GeminiLiveClient
import com.gabi.assistant.voice.SpeechMatching
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Resultado de [JavisRepository.sendMessage]: a resposta em si, e opcionalmente um
 * comando pendente de confirmação (ligar/mandar WhatsApp/alarme) — nesse caso [reply]
 * já É a pergunta de confirmação, não uma resposta de conversa normal.
 */
data class SendMessageOutcome(
    val reply: String,
    val pendingCommand: ParsedCommand? = null
)

enum class WhatsAppSendResult { Success, AccessibilityDisabled, ContactNotFound, SendFailed }

@Singleton
class JavisRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val openRouterProvider: OpenRouterProvider,
    private val messageDao: MessageDao,
    private val memoryManager: MemoryManager,
    private val prefs: JavisPreferences,
    private val elevenLabsTts: ElevenLabsTts,
    private val androidTts: AndroidTtsFallback,
    private val commandParser: CommandParser,
    private val weatherAgent: WeatherAgent,
    private val claudeProvider: ClaudeProvider,
    private val reminderScheduler: ReminderScheduler,
    private val shareHelper: ShareHelper,
    private val bluetoothController: BluetoothController,
    private val spotifyClient: SpotifyClient,
    private val geminiLiveClient: GeminiLiveClient
) {
    val currentSessionId: String = UUID.randomUUID().toString()

    // Confirmação por voz no Gemini Live: a ação sensível fica guardada aqui até o
    // usuário dizer "sim" (lido da transcrição da fala dele, não da palavra do modelo).
    private var livePending: ParsedCommand? = null
    private var livePendingAt = 0L
    @Volatile private var lastLiveUserTurn = ""
    @Volatile private var lastLiveUserTurnAt = 0L
    private val speechMutex = Mutex()
    private var speechJob: Job? = null

    // Estado do aviso proativo pendente ("Quer que eu leia ou é segredo?") — enquanto o
    // app está aberto, guarda a última pergunta feita sozinha pra interpretar a próxima
    // fala do usuário como resposta a ela, antes de cair no roteamento normal.
    private var pendingProactivePackage: String? = null
    private var pendingProactiveText: String = ""
    private var pendingProactiveAt: Long = 0L

    companion object {
        private const val GMAIL_PACKAGE = "com.google.android.gm"
        private const val WHATSAPP_PACKAGE = "com.whatsapp"
        private const val PENDING_PROMPT_TIMEOUT_MS = 90_000L
        private const val LIVE_CONFIRM_TIMEOUT_MS = 60_000L
        // Fase 0 do plano de latência (alexa-referencia/PLANO_DE_ALTERACOES.md) — só
        // medição, filtrar no logcat com `adb logcat -s GabiLatency`.
        private const val LATENCY_TAG = "GabiLatency"
    }

    fun getMessages(sessionId: String): Flow<List<Message>> =
        messageDao.getMessagesBySession(sessionId)

    /**
     * Fica ouvindo notificação nova de WhatsApp/Gmail enquanto o app está aberto (chamado
     * do ChatViewModel) e avisa a Gabi sozinha, se `proactiveNotifications` estiver ligado
     * em Ajustes. Não funciona com o app em segundo plano — é o escopo escolhido pra
     * primeira versão, evita precisar de um foreground service dedicado.
     */
    suspend fun watchProactiveNotifications(sessionId: String) {
        JavisNotificationListenerService.newNotification.collect { item ->
            if (!prefs.proactiveNotifications.first()) return@collect
            val label = when (item.packageName) {
                WHATSAPP_PACKAGE -> "zap"
                GMAIL_PACKAGE -> "email"
                else -> return@collect
            }
            // Com o Gemini Live ligado, quem avisa é ela mesma, na voz dela — senão a voz
            // nativa falava por cima, e o "lê"/"é segredo" do usuário ia pro Gemini sem
            // ele saber de que aviso se tratava. O conteúdo só vai pro Gemini se o
            // usuário pedir pra ler (pela ferramenta de ler notificações/Gmail).
            if (geminiLiveClient.isConnected.value) {
                val readTool = if (label == "email") "ler o Gmail" else "ler notificações"
                val sent = geminiLiveClient.sendText(
                    "[Instrução do app] Chegou um $label de ${item.title}. Avise o usuário em voz, " +
                        "numa frase curta, e pergunte se ele quer que você leia ou se é segredo. " +
                        "Se ele pedir pra ler, use a ferramenta de $readTool."
                )
                if (sent) {
                    messageDao.insert(
                        Message(sessionId = sessionId, role = MessageRole.ASSISTANT, content = "Você recebeu um $label de ${item.title}.")
                    )
                    return@collect
                }
            }
            pendingProactivePackage = item.packageName
            pendingProactiveText = item.text
            pendingProactiveAt = System.currentTimeMillis()
            val announcement = "Você recebeu um $label de ${item.title}. Quer que eu leia ou é segredo?"
            messageDao.insert(Message(sessionId = sessionId, role = MessageRole.ASSISTANT, content = announcement))
            try {
                speak(announcement)
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
            }
        }
    }

    /** Se houver um aviso proativo pendente, interpreta a fala atual como resposta a ele. */
    private suspend fun resolvePendingProactivePrompt(userText: String, sessionId: String): Result<SendMessageOutcome>? {
        if (pendingProactivePackage == null) return null
        val expired = System.currentTimeMillis() - pendingProactiveAt > PENDING_PROMPT_TIMEOUT_MS
        pendingProactivePackage = null
        if (expired) return null

        val norm = java.text.Normalizer.normalize(userText.lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        val wantsRead = listOf("le", "leia", "ler", "sim", "quero", "pode", "manda", "claro").any { norm.contains(it) }
        val wantsSecret = listOf("segredo", "nao", "depois", "deixa", "guarda").any { norm.contains(it) }
        if (!wantsRead && !wantsSecret) return null

        val reply = if (wantsRead) {
            pendingProactiveText.ifBlank { "Só veio o aviso mesmo, sem prévia de texto." }
        } else {
            "Combinado, fica em segredo."
        }
        messageDao.insert(Message(sessionId = sessionId, role = MessageRole.ASSISTANT, content = reply))
        speak(reply)
        return Result.success(SendMessageOutcome(reply))
    }

    /**
     * Insere e fala uma mensagem DA GABI diretamente (status de ação, confirmação
     * recusada, etc.) — ao contrário de [sendMessage], não trata o texto como fala do
     * usuário nem passa pelo roteamento de novo.
     */
    suspend fun sayAsAssistant(text: String, sessionId: String) {
        messageDao.insert(Message(sessionId = sessionId, role = MessageRole.ASSISTANT, content = text))
        speak(text)
    }

    /** Aviso de algo que terminou em segundo plano: grava tudo na conversa e fala só a primeira frase. */
    private suspend fun announce(text: String, sessionId: String) {
        messageDao.insert(Message(sessionId = sessionId, role = MessageRole.ASSISTANT, content = text))
        val short = text.substringBefore('\n').take(200)
        // Na conversa ao vivo ela mesma avisa, com a voz dela.
        if (geminiLiveClient.isConnected.value &&
            geminiLiveClient.sendText("[Instrução do app] Avise o usuário em voz, numa frase curta: $short")
        ) return
        speak(short)
    }

    /** Prompt da sessão do Gemini Live: o mesmo que o caminho por texto usa
     *  (personalidade + o que ela sabe do usuário na Memória) + data/hora atual,
     *  que ela precisa pra calcular lembretes/compromissos relativos. */
    suspend fun buildGeminiLiveSystemPrompt(): String {
        val contextSummary = memoryManager.buildContextSummary()
        // Últimas falas desta sessão do app — sem isso, cada reconexão (troca de rede,
        // limite de duração da sessão do Google) começava sem lembrar do assunto.
        val recent = messageDao.getRecentMessages(currentSessionId, 12)
            .filter { it.role != MessageRole.SYSTEM }
            .reversed()
            .joinToString("\n") { m ->
                val who = if (m.role == MessageRole.USER) "Usuário" else "Gabi"
                "$who: ${m.content}"
            }
        return buildString {
            append(JavisPersonality.SYSTEM_PROMPT)
            if (contextSummary.isNotBlank()) {
                append("\n\nO que você sabe sobre este usuário: $contextSummary")
            }
            append("\n\n")
            append(com.gabi.assistant.ai.GabiMind.skills(context, null))
            append(AiToolRouter.currentDateTimeContext())
            append(com.gabi.assistant.ui.theme.GabiStyle.speechStyle)
            append(
                "\n\nVocê está numa conversa por voz em tempo real, com o microfone aberto o tempo " +
                    "todo. Só responda quando a fala for com você: quando te chamarem de Gabi ou " +
                    "quando for continuação da conversa com você. Se forem outras pessoas conversando " +
                    "entre si, ou o usuário falando com outra pessoa, fique em silêncio. Mensagens que " +
                    "começam com [Instrução do app] vêm do aplicativo, não do usuário."
            )
            if (recent.isNotBlank()) {
                append("\n\nConversa recente (continue a partir daqui):\n$recent")
            }
        }
    }

    /** Fala do usuário no Gemini Live até agora (troca atual), pra confirmação por voz. */
    fun noteLiveUserSpeech(turnText: String) {
        lastLiveUserTurn = turnText
        lastLiveUserTurnAt = System.currentTimeMillis()
    }

    /** Uma troca do Gemini Live vai pro histórico do Chat, igual às conversas por texto. */
    suspend fun recordLiveTurn(userText: String, assistantText: String) {
        if (userText.isNotBlank()) {
            messageDao.insert(Message(sessionId = currentSessionId, role = MessageRole.USER, content = userText))
        }
        if (assistantText.isNotBlank()) {
            messageDao.insert(Message(sessionId = currentSessionId, role = MessageRole.ASSISTANT, content = assistantText))
        }
    }

    /** Saudação ao abrir o app: só aparece no Chat, SEM voz — a voz robótica do Android
     *  falava aqui antes. Quem fala é o Gemini Live, quando a conversa conecta. */
    suspend fun recordGreeting(sessionId: String) {
        messageDao.insert(Message(sessionId = sessionId, role = MessageRole.ASSISTANT, content = getGreeting()))
    }

    /** Pedido pro Gemini Live cumprimentar o usuário na voz dela (a saudação de abrir o app). */
    suspend fun liveGreetingInstruction(): String =
        "[Instrução do app] Cumprimente o usuário agora, em voz, com uma frase curta parecida com: \"${getGreeting()}\""

    suspend fun sendMessage(userText: String, sessionId: String): Result<SendMessageOutcome> {
        Log.d(LATENCY_TAG, "T2 sendMessage start t=${SystemClock.elapsedRealtime()}")
        messageDao.insert(Message(sessionId = sessionId, role = MessageRole.USER, content = userText))
        resolvePendingProactivePrompt(userText, sessionId)?.let { return it }

        val recentMessages = messageDao.getRecentMessages(sessionId, 20)
        val contextSummary = memoryManager.buildContextSummary()
        // O que ele contar sobre si fica guardado já. Depois do resumo, para ela não responder que já sabia.
        com.gabi.assistant.ai.GabiMind.facts(userText).forEach { memoryManager.remember(it.type, it.key, it.value) }
        val systemPrompt = buildString {
            append(JavisPersonality.SYSTEM_PROMPT)
            if (contextSummary.isNotBlank()) {
                append("\n\nO que você sabe sobre este usuário: $contextSummary")
            }
            append(com.gabi.assistant.ai.GabiMind.skills(context, userText))
            append(com.gabi.assistant.ui.theme.GabiStyle.speechStyle)
        }
        // getRecentMessages vem em ORDER BY timestamp DESC (mais nova primeiro, de
        // propósito — outros usos, tipo achar a última resposta pra compartilhar,
        // dependem disso). Pra API de chat, que espera ordem cronológica com a
        // mensagem mais recente por ÚLTIMO, precisa pegar as 16 mais novas (.take,
        // não .takeLast, já que a lista é DESC) e inverter. Sem isso, a IA recebia a
        // conversa de trás pra frente conforme crescia — respondendo a perguntas
        // antigas em vez da mensagem atual (bug real, reproduzido em 21/08/2026).
        val aiMessages = recentMessages
            .filter { it.role != MessageRole.SYSTEM }
            .take(16)
            .reversed()
            .map { AiMessage(it.role.name.lowercase(), it.content) }

        // Chave própria do usuário (Ajustes) tem prioridade; senão usa a nativa do app.
        openRouterProvider.apiKey = prefs.openRouterApiKey.first().ifBlank { com.gabi.assistant.GabiKeys.OPENROUTER_API_KEY }

        // Roteamento: deixa a própria IA escolher a ferramenta certa (function calling),
        // em vez do CommandParser por regex. Se não houver IA disponível (sem chave/sem
        // internet), cai pro parser offline — mesma robustez de antes.
        // Pedido claro de computador ou imagem: o mini cérebro aciona na hora, sem esperar modelo.
        val route = com.gabi.assistant.ai.GabiMind.shortcut(userText)?.let { RouteResult.Command(it) }
            ?: routeWithAi(aiMessages, systemPrompt)
        Log.d(LATENCY_TAG, "T3 routeWithAi end t=${SystemClock.elapsedRealtime()} route=${route?.javaClass?.simpleName}")

        currentCoroutineContext().ensureActive()
        val result: Result<SendMessageOutcome> = if (route is RouteResult.DirectReply) {
            Result.success(SendMessageOutcome(route.text))
        } else {
            val parsed: ParsedCommand = (route as? RouteResult.Command)?.parsed
                ?: commandParser.parse(userText)

            if (parsed.requiresConfirmation) {
                // Não executa nem chama a IA de novo — a resposta JÁ é a pergunta de
                // confirmação, e quem chamou (a UI) recebe o comando pendente pra
                // mostrar os botões Sim/Não e decidir depois via executeConfirmedCommand.
                val question = parsed.confirmationMessage.ifBlank { "Quer que eu faça isso?" }
                Result.success(SendMessageOutcome(question, pendingCommand = parsed))
            } else {
                if (parsed.type != CommandType.UNKNOWN) executeCommand(parsed)

                // Skills que produzem a própria resposta (clima, Claude, lembrete) — pulam a IA
                val skillReply: String? = resolveSkillReply(parsed, sessionId)

                if (skillReply != null) {
                    Result.success(SendMessageOutcome(skillReply))
                } else {
                    val r = com.gabi.assistant.ai.GabiBrain.chat(context, aiMessages, systemPrompt, tools = false)
                        .mapCatching { it.content?.trim().orEmpty().ifBlank { error("resposta vazia") } }
                    Log.d(LATENCY_TAG, "T4 chat chain end t=${SystemClock.elapsedRealtime()}")
                    r.map { SendMessageOutcome(it) }
                }
            }
        }

        currentCoroutineContext().ensureActive()
        result.onSuccess { outcome ->
            messageDao.insert(
                Message(sessionId = sessionId, role = MessageRole.ASSISTANT, content = outcome.reply)
            )
            speak(outcome.reply)
        }

        return result
    }

    /** A IA escolhe a ferramenta; quem responde é o primeiro da ordem do dono (GabiBrain). */
    private suspend fun routeWithAi(aiMessages: List<AiMessage>, systemPrompt: String): RouteResult? {
        val routingPrompt = "$systemPrompt\n\n${AiToolRouter.currentDateTimeContext()}"
        currentCoroutineContext().ensureActive()
        val toolResult = com.gabi.assistant.ai.GabiBrain.chat(context, aiMessages, routingPrompt, tools = true)
        currentCoroutineContext().ensureActive()
        val route = AiToolRouter.route(toolResult)
        if (route == RouteResult.Failed) {
            Log.d(
                LATENCY_TAG,
                "routeWithAi: nenhum provedor respondeu (${toolResult.exceptionOrNull()?.javaClass?.simpleName}: ${toolResult.exceptionOrNull()?.message})" +
                    " t=${SystemClock.elapsedRealtime()}"
            )
            return null
        }
        return route
    }

    /**
     * Ponte entre uma chamada de ferramenta do Gemini Live (nome + argumentos em JSON,
     * formato do `functionCalls` do protocolo BidiGenerateContent) e o pipeline de
     * execução que já existia (`ParsedCommand`/`executeCommand`/`resolveSkillReply`).
     *
     * Simplificação consciente (17/11/2026, primeira versão testável): ações sensíveis
     * (`requiresConfirmation`, ex.: mandar WhatsApp) executam DIRETO aqui, sem o
     * round-trip de confirmação que o fluxo por texto tinha — o próprio Gemini Live,
     * numa conversa de verdade, já pode confirmar em voz com o usuário ANTES de decidir
     * chamar a ferramenta (isso fica a cargo do prompt de sistema, não deste código).
     * Reavaliar se isso bastar na prática.
     */
    suspend fun executeToolCallForGeminiLive(name: String, argsJson: com.google.gson.JsonObject): String {
        val toolCall = ToolCall(
            id = "gemini-live",
            function = ToolCallFunction(name = name, arguments = argsJson.toString())
        )
        val route = AiToolRouter.route(
            Result.success(ToolMessage(role = "model", toolCalls = listOf(toolCall)))
        )
        val parsed = (route as? RouteResult.Command)?.parsed
            ?: return "Não consegui entender essa ação."
        if (parsed.requiresConfirmation) return confirmLiveAction(parsed)
        currentCoroutineContext().ensureActive()
        // executeConfirmedCommand cobre também ligação/alarme/WhatsApp (executeCommand
        // sozinho ignorava esses tipos sem avisar) e cai em executeCommand pro resto.
        val override = if (parsed.type != CommandType.UNKNOWN) executeConfirmedCommand(parsed) else null
        currentCoroutineContext().ensureActive()
        return override ?: resolveSkillReply(parsed, currentSessionId) ?: "Pronto."
    }

    /**
     * Mesma regra da Gabi antiga (botões/voz Sim-Não): ação sensível só executa depois
     * do usuário confirmar. Na 1ª chamada guarda a ação e pede pro modelo perguntar; na
     * 2ª chamada (mesma ação), só executa se a TRANSCRIÇÃO da fala do usuário depois da
     * pergunta for um "sim" — não basta o modelo decidir chamar de novo.
     */
    private suspend fun confirmLiveAction(parsed: ParsedCommand): String {
        val now = System.currentTimeMillis()
        val pending = livePending
        val samePending = pending != null &&
            pending.type == parsed.type &&
            pending.target.equals(parsed.target, ignoreCase = true) &&
            now - livePendingAt < LIVE_CONFIRM_TIMEOUT_MS
        if (!samePending) {
            livePending = parsed
            livePendingAt = now
            val question = parsed.confirmationMessage.ifBlank { "Posso fazer isso?" }
            return "AÇÃO AINDA NÃO EXECUTADA. Pergunte ao usuário, em voz: \"$question\" e espere a " +
                "resposta. Se ele disser que sim, chame esta mesma ferramenta de novo com os mesmos " +
                "argumentos. Se disser que não, não chame."
        }
        // Só vale resposta curta, dada depois da pergunta: a transcrição do próprio pedido ("manda
        // um zap...") pode chegar atrasada e passaria por "sim".
        val spoken = lastLiveUserTurn.replace(Regex("(?i)\\bgabi\\b[,]?\\s*"), " ").trim()
        val answer = if (lastLiveUserTurnAt - livePendingAt > 2_000L && spoken.split(Regex("\\s+")).size <= 5) {
            SpeechMatching.matchesConfirmation(spoken)
        } else null
        return when (answer) {
            true -> {
                livePending = null
                currentCoroutineContext().ensureActive()
                executeConfirmedCommand(parsed) ?: when (parsed.type) {
                    CommandType.CALL_CONTACT, CommandType.CALL_NUMBER -> "Ligando para ${parsed.target}."
                    CommandType.SET_ALARM -> "Alarme configurado."
                    else -> "Pronto."
                }
            }
            false -> {
                livePending = null
                "O usuário recusou. Não faça a ação e diga que cancelou."
            }
            null -> "AÇÃO AINDA NÃO EXECUTADA: o usuário ainda não confirmou. Pergunte de novo e só " +
                "chame a ferramenta depois que ele disser sim."
        }
    }

    /** Skills que devolvem uma resposta direta (pulam o Groq). null = deixa pro Groq. */
    private suspend fun resolveSkillReply(parsed: ParsedCommand, sessionId: String): String? = when (parsed.type) {
        // Delegado ao computador dela: responde na hora e avisa nesta conversa quando terminar.
        CommandType.USE_COMPUTER -> com.gabi.assistant.computer.GabiComputer.start(context, parsed.target) { done ->
            announce(done, sessionId)
        }

        CommandType.COMPUTER_STATUS -> com.gabi.assistant.computer.GabiComputer.status(context)

        CommandType.CREATE_IMAGE -> com.gabi.assistant.computer.GabiImage.start(
            context, parsed.target,
            post = { message -> messageDao.insert(Message(sessionId = sessionId, role = MessageRole.ASSISTANT, content = message)) },
            say = { message -> announce(message, sessionId) },
        )

        CommandType.WEATHER -> weatherAgent.getWeatherResponse(parsed.target)

        CommandType.SET_REMINDER -> {
            val triggerAt = parsed.extra.toLongOrNull() ?: return null
            reminderScheduler.schedule(parsed.target, triggerAt)
            "Pronto! Vou te lembrar de ${parsed.target} às ${formatReminderTime(triggerAt)}."
        }

        CommandType.ASK_CLAUDE -> {
            val key = prefs.anthropicApiKey.first()
            if (key.isBlank()) {
                "Para falar com o Claude, adiciona a Chave da API Anthropic lá em Ajustes."
            } else {
                try {
                    claudeProvider.apiKey = key
                    "O Claude respondeu: ${claudeProvider.ask(parsed.target)}"
                } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                    "Não consegui falar com o Claude agora. Tenta de novo."
                }
            }
        }

        CommandType.SHARE -> {
            val toShare = parsed.target.ifBlank {
                messageDao.getRecentMessages(sessionId, 8).firstOrNull { it.role == MessageRole.ASSISTANT }?.content ?: ""
            }
            if (toShare.isNotBlank()) {
                shareHelper.shareText(toShare)
                "Abrindo pra compartilhar."
            } else {
                "Ainda não tenho nada pra compartilhar."
            }
        }

        CommandType.BLUETOOTH_CONNECT -> {
            bluetoothController.requestEnable()
            val am = context.getSystemService(AudioManager::class.java)
            when {
                !bluetoothController.isEnabled() ->
                    "Não consegui ligar o Bluetooth. Abri as configurações pra você ativar."
                // Já tem algo pareado — caminho rápido de sempre, sem gastar ~15s
                // escaneando à toa.
                bluetoothController.bondedDeviceNames().isNotEmpty() -> {
                    if (am != null && bluetoothController.routeAudioToBluetooth(am)) {
                        "Solicitei a saída de áudio pelo Bluetooth. Confira se o som chegou ao seu fone."
                    } else {
                        bluetoothController.openBluetoothSettings()
                        "Há aparelhos pareados, mas não consegui ativar a saída de áudio Bluetooth. Abri as configurações para você conferir a conexão."
                    }
                }
                // Nada pareado ainda — antes disso a Gabi só sabia rotear pro que já
                // estava pareado, nunca procurava aparelho novo de verdade (limitação
                // conhecida, reportada pelo usuário). Agora busca de verdade
                // (`startDiscovery`) e abre a tela nativa de parear — parear
                // programaticamente pede confirmação de PIN/tela do sistema de
                // qualquer jeito, então é mais confiável deixar o usuário tocar.
                else -> {
                    val found = bluetoothController.discoverDevices()
                    bluetoothController.openBluetoothSettings()
                    if (found.isEmpty()) {
                        "Não achei nenhum aparelho Bluetooth novo por perto. Abri as configurações pra você tentar de novo."
                    } else {
                        "Achei ${found.joinToString(", ")} por perto. Abri as configurações de Bluetooth pra você parear."
                    }
                }
            }
        }

        CommandType.READ_CALENDAR -> readUpcomingEvents()

        CommandType.CREATE_CALENDAR_EVENT -> {
            val startAt = parsed.extra.toLongOrNull() ?: return null
            createCalendarEvent(parsed.target, startAt)
        }

        CommandType.READ_GMAIL -> readGmailPreview()

        CommandType.PAUSE_MEDIA -> pauseMedia()

        CommandType.READ_NOTIFICATIONS -> readNotifications()

        CommandType.SAVE_MEMORY -> {
            val parts = parsed.extra.split("|", limit = 2)
            val type = parts.getOrNull(0)?.let {
                try { MemoryType.valueOf(it) } catch (e: IllegalArgumentException) { MemoryType.PREFERENCE }
            } ?: MemoryType.PREFERENCE
            val value = parts.getOrNull(1) ?: ""
            if (value.isBlank()) {
                null
            } else {
                memoryManager.remember(type, parsed.target, value)
                "Beleza, vou lembrar disso."
            }
        }

        // Fase 3 do plano de latência (alexa-referencia/PLANO_DE_ALTERACOES.md): estes
        // comandos são "fire-and-forget" (já executados em executeCommand, logo acima
        // no fluxo de sendMessage) e não têm resultado nenhum que varie — antes disso
        // caíam no `else -> null`, o que forçava uma SEGUNDA chamada de IA só pra gerar
        // uma frase de confirmação óbvia ("Abrindo o YouTube"). Frase fixa aqui elimina
        // esse round-trip extra por completo pra esses casos, sem mudar o que a Gabi
        // realmente diz (mesma frase que a IA já gerava na prática).
        CommandType.OPEN_APP -> "Abrindo ${parsed.target}."
        CommandType.SEARCH_WEB -> "Buscando \"${parsed.target}\"."
        CommandType.SEARCH_YOUTUBE -> "Buscando \"${parsed.target}\" no YouTube."
        CommandType.SEARCH_SPOTIFY -> "Buscando \"${parsed.target}\" no Spotify."
        CommandType.OPEN_SETTINGS -> "Abrindo as configurações."
        CommandType.TAKE_PHOTO -> "Abrindo a câmera."
        CommandType.OPEN_WHATSAPP_CHAT -> "Abrindo a conversa com ${parsed.target} no WhatsApp."

        else -> null
    }

    private val _isSpeaking = MutableStateFlow(false)
    /** Se a Gabi está falando agora (qualquer motor, ElevenLabs ou nativo) — usado pra
     *  animar o Orb/personagem em tempo real, não é só um getter que precisa ser sondado. */
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    // Fase 4 do plano de latência (alexa-referencia/PLANO_DE_ALTERACOES.md) — antes a
    // Gabi nunca pedia nem soltava foco de áudio. Pedir foco TRANSIENT enquanto fala é
    // o motivo normal (e esperado, é o que qualquer assistente de voz faz) de música
    // pausar DURANTE a resposta dela — soltar o foco logo depois permite o app de
    // música retomar sozinho. O problema real que isso não resolve sozinho (ela pausar
    // música mesmo só ESPERANDO, sem estar falando) é do `ContinuousMicMonitor`, que
    // não pede foco nenhum pra ficar ouvindo em segundo plano.
    private var audioFocusRequest: AudioFocusRequest? = null

    private fun requestSpeakingAudioFocus() {
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs)
            .build()
        audioFocusRequest = request
        try {
            audioManager.requestAudioFocus(request)
        } catch (e: Exception) {
            Log.w("JavisRepository", "Falha ao pedir foco de áudio: ${e.message}")
        }
    }

    private fun abandonSpeakingAudioFocus() {
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return
        audioFocusRequest?.let {
            try {
                audioManager.abandonAudioFocusRequest(it)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("JavisRepository", "Falha ao soltar foco de áudio: ${e.message}")
            }
        }
        audioFocusRequest = null
    }

    private suspend fun speakWithAndroidTts(text: String) {
        androidTts.speechRate = prefs.speechRate.first()
        androidTts.pitch = prefs.ttsPitch.first()
        androidTts.speak(text, onStart = { _isSpeaking.value = true })
    }

    suspend fun speak(text: String) = withContext(Dispatchers.Main.immediate) {
        coroutineScope {
            val owner = coroutineContext.job
            speechJob?.cancel()
            speechJob = owner
            try {
                // Let the previous player's cancellation finish before taking audio focus.
                speechMutex.withLock {
                    ensureActive()
                    requestSpeakingAudioFocus()
                    try {
                        val useElevenLabs = prefs.useElevenLabs.first()
                        val key = prefs.elevenLabsApiKey.first()
                        if (useElevenLabs && key.isNotBlank()) {
                            elevenLabsTts.apiKey = key
                            elevenLabsTts.voiceId = prefs.elevenLabsVoiceId.first().ifBlank { ElevenLabsTts.DEFAULT_VOICE_ID }
                            val result = elevenLabsTts.speak(text, onStart = { _isSpeaking.value = true })
                            ensureActive()
                            if (result.isFailure) {
                                Log.w("JavisRepository", "ElevenLabs indisponível; tentando TTS Android")
                                speakWithAndroidTts(text)
                            }
                        } else if (!com.gabi.assistant.voice.GeminiTts.speak(context, text) { _isSpeaking.value = true }) {
                            speakWithAndroidTts(text)
                        }
                    } finally {
                        abandonSpeakingAudioFocus()
                        _isSpeaking.value = false
                    }
                }
            } finally {
                if (speechJob === owner) speechJob = null
            }
        }
    }

    fun stopSpeaking() {
        speechJob?.cancel()
        elevenLabsTts.stopSpeaking()
        androidTts.stop()
    }

    suspend fun executeCommand(cmd: ParsedCommand) {
        when (cmd.type) {
            CommandType.OPEN_APP -> launchApp(cmd.target)
            CommandType.SEARCH_WEB -> searchWeb(cmd.target)
            CommandType.SEARCH_YOUTUBE -> searchYoutube(cmd.target)
            CommandType.SEARCH_SPOTIFY -> searchSpotify(cmd.target)
            CommandType.OPEN_SETTINGS -> openSettings()
            CommandType.TAKE_PHOTO -> openCamera()
            CommandType.OPEN_WHATSAPP_CHAT -> openWhatsAppChat(cmd.target)
            else -> {}
        }
    }

    /**
     * Devolve uma frase pra falar no lugar da genérica de quem chamou, só quando o
     * resultado real precisa ser dito (por ora, só o WhatsApp — as outras ações são
     * fire-and-forget e não têm como falhar de um jeito que valha explicar por voz).
     */
    suspend fun executeConfirmedCommand(cmd: ParsedCommand): String? {
        return when (cmd.type) {
            // Oito dígitos ou mais é um número, não o nome de um contato.
            CommandType.CALL_CONTACT ->
                if (cmd.target.count { it.isDigit() } >= 8) callNumber(cmd.target) else callContact(cmd.target)
            CommandType.CALL_NUMBER -> callNumber(cmd.target)
            CommandType.SET_ALARM -> { setAlarm(cmd.target); null }
            CommandType.SEND_WHATSAPP -> whatsAppResultMessage(sendWhatsAppMessage(cmd.target, cmd.extra), cmd.target)
            else -> { executeCommand(cmd); null }
        }
    }

    private fun whatsAppResultMessage(result: WhatsAppSendResult, contact: String): String = when (result) {
        WhatsAppSendResult.Success -> "Pronto! Mandei a mensagem pra $contact no WhatsApp."
        WhatsAppSendResult.AccessibilityDisabled ->
            "Não consegui — o serviço de acessibilidade da Gabi não está ativado. Vai em Ajustes, permissões, e ativa o serviço de acessibilidade."
        WhatsAppSendResult.ContactNotFound ->
            "Abri o WhatsApp mas não achei \"$contact\" nem na lista de conversas nem na busca."
        WhatsAppSendResult.SendFailed ->
            "Abri a conversa com $contact mas não consegui escrever ou enviar a mensagem."
    }

    fun launchApp(packageNameOrAlias: String) {
        val pkg = commandParser.getPackageName(packageNameOrAlias)
        val intent = commandParser.getLaunchIntent(pkg)
            ?: Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { context.startActivity(intent) } catch (_: Exception) {}
    }

    fun searchWeb(query: String) {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { context.startActivity(intent) } catch (_: Exception) {}
    }

    fun searchYoutube(query: String) {
        val ytIntent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra("query", query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(ytIntent)
        } catch (_: Exception) {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(query)}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { context.startActivity(webIntent) } catch (_: Exception) {}
        }
    }

    /**
     * Antes disso, "toca uma música"/"abre o Spotify" só existia como OPEN_APP — abria
     * o Spotify na tela inicial dele e parava aí, mas a IA respondia em texto como se
     * tivesse escolhido e tocado alguma coisa (alucinação: ela narra a ação sem ter
     * ferramenta nenhuma pra executá-la de verdade). Reportado em 24/08/2026 ("ela
     * disse que ia botar uma música... e não fez nada").
     *
     * O deep link `spotify:search:<query>` é o mais conhecido, mas é um esquema não
     * documentado oficialmente e com bug reportado pela própria comunidade Spotify:
     * abre o app mas a tela de resultados fica em branco. A documentação oficial da
     * Spotify só cobre link pra conteúdo já identificado por ID (`spotify:track:...`),
     * não busca livre por texto — pra buscar de verdade precisaria da Web API deles
     * (search endpoint, com Client ID/Secret gerados de graça em
     * developer.spotify.com/dashboard) resolvendo o texto pra um ID de faixa antes de
     * linkar. Isso ainda não foi implementado (depende do usuário criar essa chave).
     * **Atualizado em 26/08/2026**: agora, se o usuário configurou um Client ID/Secret
     * da Spotify em Ajustes, tenta resolver a busca pra uma faixa específica via
     * `SpotifyClient` (Web API de verdade) e abre `spotify:track:<id>` — esse formato
     * É documentado e confirmado ao vivo abrindo/tocando a faixa direto, sem precisar
     * o usuário escolher entre resultados. Sem chave configurada (ou se a busca não
     * achar nada), cai pro link de busca de sempre — confirmado ao vivo abrindo
     * certinho na tela de resultados (usuário ainda escolhe/toca manualmente).
     */
    suspend fun searchSpotify(query: String) {
        // Chave própria do usuário (Ajustes) tem prioridade; senão usa a nativa do
        // app (`local.properties`, mesmo padrão do GROQ_API_KEY) — dá pra funcionar
        // "de fábrica" sem precisar digitar nada em Ajustes.
        val clientId = prefs.spotifyClientId.first().ifBlank { com.gabi.assistant.GabiKeys.SPOTIFY_CLIENT_ID }
        val clientSecret = prefs.spotifyClientSecret.first().ifBlank { com.gabi.assistant.GabiKeys.SPOTIFY_CLIENT_SECRET }
        if (clientId.isNotBlank() && clientSecret.isNotBlank()) {
            spotifyClient.clientId = clientId
            spotifyClient.clientSecret = clientSecret
            val trackUri = try {
                spotifyClient.resolveTrackUri(query)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("JavisRepository", "searchSpotify: exceção resolvendo track URI: ${e.message}", e)
                null
            }
            if (trackUri != null) {
                val playIntent = Intent(Intent.ACTION_VIEW, Uri.parse(trackUri))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    context.startActivity(playIntent)
                    return
                } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                    Log.e("JavisRepository", "searchSpotify: falha abrindo $trackUri: ${e.message}", e)
                }
            }
        }

        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://open.spotify.com/search/${Uri.encode(query)}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(webIntent)
        } catch (_: Exception) {
            val appIntent = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:${Uri.encode(query)}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { context.startActivity(appIntent) } catch (_: Exception) {}
        }
    }

    fun openSettings() {
        val intent = Intent(android.provider.Settings.ACTION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { context.startActivity(intent) } catch (_: Exception) {}
    }

    fun openCamera() {
        val intent = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { context.startActivity(intent) } catch (_: Exception) {}
    }

    fun openWhatsAppChat(contactName: String) {
        launchApp(commandParser.resolveWhatsAppPackage())
    }

    /**
     * Antes essa função só devolvia Boolean, e o `Não consegui" genérico da falha
     * (quando dava) não distinguia "serviço de acessibilidade desligado" de
     * "contato não achado" de "achei o chat mas não consegui escrever" — cada motivo
     * pede uma ação diferente do usuário, e sem isso ela ficava muda sobre qual.
     */
    suspend fun sendWhatsAppMessage(contact: String, message: String): WhatsAppSendResult {
        launchApp(commandParser.resolveWhatsAppPackage())
        kotlinx.coroutines.delay(2000)
        val acc = JavisAccessibilityService.getInstance() ?: return WhatsAppSendResult.AccessibilityDisabled
        // As chamadas de acessibilidade usam Thread.sleep internamente (inclusive o
        // fallback de busca, que pode dormir ~1s a mais) — tira isso da thread
        // principal pra não travar a UI enquanto espera a tela do WhatsApp responder.
        val opened = withContext(Dispatchers.IO) { acc.openWhatsAppChatByName(contact) }
        if (!opened) return WhatsAppSendResult.ContactNotFound
        kotlinx.coroutines.delay(1500)
        val sent = withContext(Dispatchers.IO) { acc.whatsAppSendMessage(message) }
        return if (sent) WhatsAppSendResult.Success else WhatsAppSendResult.SendFailed
    }

    /** Devolve null quando a ligação saiu; senão, o que dizer à pessoa. */
    fun callContact(name: String): String? {
        val number = runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$name%"),
                null
            )?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
        if (number != null) return callNumber(number)
        openDialer(null)
        return "Não achei $name nos seus contatos. Abri o discador."
    }

    fun callNumber(number: String): String? {
        val uri = Uri.fromParts("tel", number.filter { it.isDigit() || it in "+*#" }, null)
        val allowed = context.checkSelfPermission(android.Manifest.permission.CALL_PHONE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        // Pelo sistema de telefonia: um Intent de ligar abre "Completar ação usando" e para ali.
        if (allowed && runCatching { telecom().placeCall(uri, null) }.isSuccess) return null
        return if (openDialer(uri)) {
            "Abri o discador com o número, é só tocar em ligar. Para eu ligar sozinha, permita o Telefone nas permissões."
        } else {
            "Não consegui abrir a ligação neste celular."
        }
    }

    private fun telecom() = context.getSystemService(android.telecom.TelecomManager::class.java)

    /** Abre o aplicativo de telefone do aparelho, sem perguntar qual usar. */
    private fun openDialer(uri: Uri?): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent.setPackage(telecom().defaultDialerPackage))
    }.isSuccess

    fun setAlarm(description: String) {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(AlarmClock.EXTRA_MESSAGE, "Alarme da Gabi")
        }
        try { context.startActivity(intent) } catch (_: Exception) {}
    }

    /**
     * `getInstance()` sozinho tratava "serviço não bound agora" como "permissão nunca
     * concedida" — mas o Android desconecta o listener sem avisar (ex.: app em background
     * há muito tempo) mesmo com a permissão real intacta em Configurações. Aqui checamos
     * o OS primeiro e, se a permissão existe mas o serviço caiu, pedimos rebind.
     */
    private fun resolveNotificationService(): JavisNotificationListenerService? {
        JavisNotificationListenerService.getInstance()?.let { return it }
        if (JavisNotificationListenerService.hasAccess(context)) {
            JavisNotificationListenerService.requestRebind(context)
        }
        return null
    }

    fun readNotifications(): String {
        val service = resolveNotificationService()
            ?: return if (JavisNotificationListenerService.hasAccess(context))
                "Só um segundo, deixa eu me reconectar às notificações. Pergunta de novo em alguns segundos."
            else "O acesso às notificações não está ativado. Vá nas Configurações para permitir."
        val items = service.getFilteredNotifications()
        if (items.isEmpty()) return "Você não tem notificações ativas agora."
        // Antes pegava até 10 notificações com o texto INTEIRO — pra quem tem grupo de
        // WhatsApp movimentado (ou spam de grupo de venda), isso virava um muro de
        // texto gigante, ilegível/impossível de ouvir em voz alta. Confirmado ao vivo
        // em 26/08/2026: um "leia minhas notificações" trouxe uma parede de mensagens
        // de grupos aleatórios de venda de conta e chip. Agora limita bem mais e corta
        // cada texto num tamanho falável.
        val shown = items.take(5)
        val summary = shown.joinToString("\n") {
            val text = it.text.take(80).let { t -> if (it.text.length > 80) "$t…" else t }
            "De ${it.appName}: ${it.title} — $text"
        }
        val extra = items.size - shown.size
        return if (extra > 0) "$summary\n\n(e mais $extra notificaç${if (extra == 1) "ão" else "ões"})" else summary
    }

    /** Pausa a música tocando agora (Spotify) — reaproveita o acesso de notificações
     *  que o serviço já tem (MediaController), sem permissão nova. */
    fun pauseMedia(): String {
        val service = resolveNotificationService()
            ?: return if (JavisNotificationListenerService.hasAccess(context))
                "Só um segundo, deixa eu me reconectar. Pergunta de novo em alguns segundos."
            else "Não consigo controlar mídia sem o acesso a notificações ativado. Vá nas Configurações para permitir."
        return if (service.pauseSpotify()) "Pronto, pausei a música." else "Não achei nenhuma música tocando pra pausar."
    }

    /** Prévia de emails novos — lê a notificação do Gmail (remetente/assunto/trecho), não o corpo completo. */
    fun readGmailPreview(): String {
        val service = resolveNotificationService()
            ?: return if (JavisNotificationListenerService.hasAccess(context))
                "Só um segundo, deixa eu me reconectar às notificações. Pergunta de novo em alguns segundos."
            else "O acesso às notificações não está ativado. Vá nas Configurações para permitir, aí eu consigo avisar quando chegar email."
        val emails = service.getFilteredNotifications().filter { it.packageName == GMAIL_PACKAGE }
        if (emails.isEmpty()) return "Não tem nenhum email novo agora."
        val list = emails.take(5).joinToString("\n") { "${it.title} — ${it.text}" }
        return "Você tem ${emails.size} email${if (emails.size > 1) "s" else ""} novo${if (emails.size > 1) "s" else ""}:\n$list"
    }

    /** Lê os próximos compromissos da agenda do sistema (todos os calendários visíveis). */
    fun readUpcomingEvents(days: Int = 7): String {
        return try {
            val projection = arrayOf(
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN
            )
            val now = System.currentTimeMillis()
            val end = now + days * 24L * 60 * 60 * 1000
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().apply {
                ContentUris.appendId(this, now)
                ContentUris.appendId(this, end)
            }.build()

            val events = mutableListOf<Pair<String, Long>>()
            context.contentResolver.query(uri, projection, null, null, "${CalendarContract.Instances.BEGIN} ASC")
                ?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val title = cursor.getString(0) ?: "(sem título)"
                        val begin = cursor.getLong(1)
                        events.add(title to begin)
                    }
                }

            if (events.isEmpty()) return "Você não tem nenhum compromisso agendado pros próximos $days dias."
            val fmt = SimpleDateFormat("EEEE, dd/MM 'às' HH:mm", Locale("pt", "BR"))
            val list = events.take(10).joinToString("\n") { (title, begin) -> "$title — ${fmt.format(Date(begin))}" }
            "Seus próximos compromissos:\n$list"
        } catch (e: SecurityException) {
            "Preciso da permissão de Agenda pra ler seus compromissos. Vá em Ajustes > Permissões pra liberar."
        } catch (e: Exception) {
            "Não consegui acessar a agenda agora."
        }
    }

    /** Cria um evento de verdade na agenda do usuário (não é um lembrete interno do app). */
    fun createCalendarEvent(title: String, startAtMillis: Long, durationMinutes: Int = 60): String {
        return try {
            val calendarId = defaultWritableCalendarId()
                ?: return "Não achei nenhuma agenda configurada no aparelho pra criar o compromisso."

            val values = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, calendarId)
                put(CalendarContract.Events.TITLE, title.ifBlank { "Compromisso" })
                put(CalendarContract.Events.DTSTART, startAtMillis)
                put(CalendarContract.Events.DTEND, startAtMillis + durationMinutes * 60 * 1000L)
                put(CalendarContract.Events.EVENT_TIMEZONE, java.util.TimeZone.getDefault().id)
            }
            val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
            if (uri == null) {
                "Não consegui criar o compromisso na agenda."
            } else {
                "Pronto! Criei \"$title\" na sua agenda pra ${formatReminderTime(startAtMillis)}."
            }
        } catch (e: SecurityException) {
            "Preciso da permissão de Agenda pra criar compromissos. Vá em Ajustes > Permissões pra liberar."
        } catch (e: Exception) {
            "Não consegui criar o compromisso agora."
        }
    }

    private fun defaultWritableCalendarId(): Long? {
        val projection = arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL)
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI, projection,
            "${CalendarContract.Calendars.VISIBLE} = 1 AND ${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?",
            arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString()),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getLong(0)
        }
        return null
    }

    suspend fun getGreeting(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val userName = memoryManager.getUserName()
        val name = if (userName != null) ", $userName" else ""
        if (com.gabi.assistant.ui.theme.GabiStyle.skin) return "Moshi moshi$name! Ara, ara, que bom te ver. O que vamos fazer?"
        return when (hour) {
            in 5..11 -> "Bom dia$name. Aqui é a Gabi. Como posso ajudar?"
            in 12..16 -> "Boa tarde$name. A Gabi está pronta. O que você precisa?"
            in 17..20 -> "Boa noite$name. A Gabi à disposição."
            else -> "Oi$name, já é tarde. Mas a Gabi tá aqui — o que houve?"
        }
    }


    private fun formatReminderTime(millis: Long): String {
        val now = Calendar.getInstance()
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val hm = SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(Date(millis))
        val today = now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR)
        val tomorrowCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
        val isTomorrow = cal.get(Calendar.YEAR) == tomorrowCal.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == tomorrowCal.get(Calendar.DAY_OF_YEAR)
        val day = when {
            today -> "hoje"
            isTomorrow -> "amanhã"
            else -> SimpleDateFormat("dd/MM", Locale("pt", "BR")).format(Date(millis))
        }
        return "$day às $hm"
    }

    suspend fun clearHistory() = messageDao.deleteAll()
}
