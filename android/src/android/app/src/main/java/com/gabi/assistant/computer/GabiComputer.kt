package com.gabi.assistant.computer

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.gabi.assistant.JavisApplication
import com.openminis.app.MinisApp
import com.openminis.app.data.AutoCompactPrefs
import com.openminis.app.debug.HeadlessChatRunner
import com.openminis.app.service.SessionActivityTracker
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * O computador da Gabi. Ela é a agente mestra: manda a tarefa para cá, o agente do TAMA V2
 * trabalha sem abrir a tela (com todas as ferramentas) e a conversa com ela continua.
 * Um ajuste ("agora muda a cor") continua na conversa em que está; um pedido de coisa nova abre
 * outra, senão o modelo segue o assunto anterior. Tarefa grande vira um plano em fases
 * (PLANO.md) e ela chama uma fase de cada vez até acabar.
 */
object GabiComputer {
    private const val PREFS = "gabi_computer"
    private const val SESSION = "session"
    private const val LAST = "last_result"
    private const val TURN_LIMIT_MS = 15 * 60 * 1000L
    private const val TASK_LIMIT_MS = 3 * 60 * 60 * 1000L
    private const val MAX_TURNS = 40
    /** Tentativas seguidas sem avançar antes de desistir. */
    private const val ATTEMPTS = 4
    /** Presença própria: segura o serviço em segundo plano entre uma fase e outra. */
    private const val KEEP_ALIVE = "gabi-computer-task"
    private const val NOTIFICATION_ID = 4801
    private const val DONE = "Terminei no computador."
    private const val PLAN_FILE = "PLANO.md"
    private const val PLAN_RULE =
        "Se a tarefa for grande (mais de uns 10 minutos de trabalho), primeiro escreva o arquivo $PLAN_FILE " +
            "na pasta de trabalho com fases pequenas, uma por linha no formato \"- [ ] fase\". Faça uma fase " +
            "por resposta, confira, marque \"- [x]\" e encerre a resposta: eu chamo a próxima. " +
            "Se for pequena, faça tudo agora, sem plano."
    private val openPhase = Regex("(?m)^\\s*[-*] \\[ \\]")
    private val donePhase = Regex("(?m)^\\s*[-*] \\[[xX]\\]")
    /** "faz um...", "cria uma...", "monta um novo...": coisa nova, e não mudança no que já existe. */
    private val newWork = Regex(
        "\\b(?:faz|faça|faca|fazer|cria|crie|criar|monta|monte|montar|desenvolve|desenvolva|gera|gere|programa|programe)\\b" +
            "[^.!?]{0,60}?\\b(?:um|uma|novo|nova)\\b",
        RegexOption.IGNORE_CASE,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val oneAtATime = Mutex()

    private val _tasks = MutableStateFlow<List<String>>(emptyList())
    /** Tarefas em andamento; a primeira é a que está sendo feita. */
    val tasks = _tasks.asStateFlow()

    private var startedAt = 0L

    /** O que ela está fazendo agora, o que está na fila e o último resultado: para ela consultar. */
    fun status(context: Context): String {
        val running = _tasks.value
        val last = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(LAST, null)
        val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(SESSION, null)
        return buildString {
            if (running.isEmpty()) append("Meu computador está livre. ")
            else {
                val minutes = (System.currentTimeMillis() - startedAt) / 60_000
                append("Estou fazendo: ${running.first()} (há $minutes min). ")
                id?.let { plan(context, it, startedAt) }?.let { (done, total) -> append("Fases prontas: $done de $total. ") }
                id?.let { HeadlessChatRunner.currentTool(it) }?.let { append("Agora usando: $it. ") }
                if (running.size > 1) append("Na fila: ${running.drop(1).joinToString("; ")}. ")
            }
            if (last != null) append("Última coisa que terminei: ${last.take(400)}")
        }
    }

    /** Se a última tarefa terminou bem. */
    fun lastFinished(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(LAST, null)?.contains(" -> $DONE") == true

    /** [onDone] recebe o que a Gabi deve dizer quando a tarefa terminar. */
    fun start(context: Context, task: String, onDone: suspend (String) -> Unit): String {
        val app = context.applicationContext
        val busy = _tasks.value.isNotEmpty()
        _tasks.update { it + task }
        scope.launch {
            val reply = try {
                oneAtATime.withLock {
                    SessionActivityTracker.setPresent(KEEP_ALIVE)
                    try {
                        run(app, task)
                    } finally {
                        SessionActivityTracker.setAbsent(KEEP_ALIVE)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Não consegui terminar no meu computador."
            } finally {
                _tasks.update { it - task }
            }
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(LAST, "$task -> $reply").apply()
            runCatching { notifyEnd(app, reply) }
            runCatching { onDone(reply) }
        }
        return if (busy) "Anotei. Faço assim que terminar a outra tarefa no meu computador."
        else "Certo, já comecei no meu computador. Pode continuar falando comigo que eu aviso quando terminar."
    }

    /** Som e vibração no celular quando o computador termina ou para. */
    private fun notifyEnd(context: Context, reply: String) {
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, com.gabi.assistant.MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, JavisApplication.CHANNEL_COMPUTER)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(if (reply.startsWith(DONE)) "Gabi terminou no computador" else "Gabi parou no computador")
            .setContentText(reply.take(200))
            .setStyle(NotificationCompat.BigTextStyle().bigText(reply.take(600)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification)
    }

    /** Fases feitas e total do plano mexido nesta tarefa; null se ela não fez plano. */
    private fun plan(context: Context, session: String, since: Long): Pair<Int, Int>? {
        val file = File(context.filesDir, "minis-sessions/$session/workspace").walkTopDown().maxDepth(3)
            .firstOrNull { it.isFile && it.name.equals(PLAN_FILE, ignoreCase = true) && it.lastModified() >= since }
            ?: return null
        val text = runCatching { file.readText() }.getOrNull() ?: return null
        val done = donePhase.findAll(text).count()
        return done to done + openPhase.findAll(text).count()
    }

    private suspend fun run(context: Context, task: String): String {
        startedAt = System.currentTimeMillis()
        // Conversa longa se resume sozinha: sem isto ela pararia para perguntar, sem ninguém na tela.
        AutoCompactPrefs.setEnabled(context, true)
        // Ferramentas pelas palavras-chave do pedido; no computador o mínimo é arquivo e terminal.
        val profile = maxOf(ai.tama.router.TurnRouter.route(task).profile, ai.tama.router.Profile.BASIC)
        val creating = newWork.containsMatchIn(task)
        val session = sessionId(context, fresh = creating)
        suspend fun history() = (context as MinisApp).chatRepository.dao.loadMessages(session)
        val since = System.currentTimeMillis()
        val deadline = since + TASK_LIMIT_MS
        val resume = "Continue de onde parou até terminar. Confira o que já está feito antes de refazer. Tarefa: $task"
        var message = "$task\n\n$PLAN_RULE"
        var failures = 0
        var turns = 0
        // Os modelos gratuitos param no meio (cota, servidor ocupado): em vez de desistir, ela
        // retoma de onde parou, e o roteador escolhe outro modelo.
        while (failures < ATTEMPTS && turns < MAX_TURNS && System.currentTimeMillis() < deadline) {
            turns++
            val before = history().size
            val result = HeadlessChatRunner.prompt(
                context, session, message, wait = true, timeoutMs = TURN_LIMIT_MS, profile = profile,
            )
            // Passou do tempo mas ainda está trabalhando: espera em vez de largar.
            while (SessionActivityTracker.isActive(session) && System.currentTimeMillis() < deadline) delay(10_000L)
            GabiExport.saveWork(context, session, since)
            val text = result.responseText?.trim().orEmpty()
            if (text == "no_provider_resolved_in_5s") return "Meu computador não achou nenhum provedor. Cadastre um em Ajustes."
            val rows = history().drop(before)
            val last = rows.lastOrNull { it.role == "assistant" || it.partsJson.contains("\"toolResult\"") }
            // Resposta fechada = a última mensagem é final, sem erro e sem ferramenta pendente.
            val answered = !result.timedOut && last != null && last.role == "assistant" &&
                last.errorInfo.isNullOrBlank() && !last.partsJson.contains("\"toolUse\"") && text.isNotEmpty()
            val worked = rows.any { it.partsJson.contains("\"toolUse\"") }
            val phases = plan(context, session, since)
            val pending = phases != null && phases.first < phases.second
            // Coisa nova sem usar nenhuma ferramenta é só conversa: não fez.
            if (answered && !pending && (!creating || history().any { it.partsJson.contains("\"toolUse\"") })) {
                return "$DONE\n\n$text"
            }
            if (worked && (answered || result.timedOut)) {
                failures = 0
                message = if (pending) "Faça a próxima fase pendente do $PLAN_FILE, confira e marque. Tarefa: $task" else resume
                delay(5_000L)
            } else {
                failures++
                message = resume
                if (failures < ATTEMPTS) delay(failures * 20_000L) // dá tempo de a cota por minuto voltar
            }
        }
        val progress = plan(context, session, since)?.let { (done, total) -> " Fiz $done de $total fases." }.orEmpty()
        return "Parei no meio da tarefa no meu computador.$progress Os arquivos que fiz estão lá; " +
            "abra para ver ou peça para eu continuar."
    }

    internal suspend fun sessionId(context: Context, fresh: Boolean = false): String {
        val app = context as MinisApp
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!fresh) prefs.getString(SESSION, null)?.takeIf { app.chatRepository.getSession(it) != null }?.let { return it }
        val model = app.providerRepository.allVisibleEntries().firstOrNull()?.baseModel?.id ?: "unknown"
        return app.chatRepository.createSession(modelId = model, title = "Computador da Gabi").id
            .also { prefs.edit().putString(SESSION, it).apply() }
    }

    /** Abre o computador na conversa em que ela está trabalhando. */
    fun open(context: Context) {
        val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(SESSION, null)
        GabiShell.page = null
        GabiShell.fromDesk = false
        runCatching {
            io.github.nanomuse.ui.onboarding.FirstRunSetup.markDone(context)
            io.github.nanomuse.ui.onboarding.FirstRunSetup.markSourceChosen(context)
            context.startActivity(
                Intent(context, com.openminis.app.MainActivity::class.java).apply {
                    if (id != null) {
                        action = Intent.ACTION_VIEW
                        data = Uri.parse("minis://session/$id")
                    }
                }
            )
        }
    }
}
