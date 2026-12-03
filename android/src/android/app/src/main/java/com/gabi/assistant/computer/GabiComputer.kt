package com.gabi.assistant.computer

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.openminis.app.MinisApp
import com.openminis.app.debug.HeadlessChatRunner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * O computador da Gabi. Ela é a agente mestra: manda a tarefa para cá, o agente do TAMA V2
 * trabalha sem abrir a tela (com todas as ferramentas) e a conversa com ela continua.
 * É sempre a mesma conversa do computador, para um "agora muda a cor" mexer no mesmo arquivo.
 */
object GabiComputer {
    private const val PREFS = "gabi_computer"
    private const val SESSION = "session"
    private const val LAST = "last_result"
    private const val LIMIT_MS = 15 * 60 * 1000L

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
                id?.let { HeadlessChatRunner.currentTool(it) }?.let { append("Agora usando: $it. ") }
                if (running.size > 1) append("Na fila: ${running.drop(1).joinToString("; ")}. ")
            }
            if (last != null) append("Última coisa que terminei: ${last.take(400)}")
        }
    }

    /** [onDone] recebe o que a Gabi deve dizer quando a tarefa terminar. */
    fun start(context: Context, task: String, onDone: suspend (String) -> Unit): String {
        val app = context.applicationContext
        val busy = _tasks.value.isNotEmpty()
        _tasks.update { it + task }
        scope.launch {
            val reply = try {
                oneAtATime.withLock { run(app, task) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Não consegui terminar no meu computador."
            } finally {
                _tasks.update { it - task }
            }
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(LAST, "$task -> $reply").apply()
            runCatching { onDone(reply) }
        }
        return if (busy) "Anotei. Faço assim que terminar a outra tarefa no meu computador."
        else "Certo, já comecei no meu computador. Pode continuar falando comigo que eu aviso quando terminar."
    }

    private suspend fun run(context: Context, task: String): String {
        startedAt = System.currentTimeMillis()
        // Ferramentas pelas palavras-chave do pedido; no computador o mínimo é arquivo e terminal.
        val profile = maxOf(ai.tama.router.TurnRouter.route(task).profile, ai.tama.router.Profile.BASIC)
        val session = sessionId(context)
        // A resposta lida depois é a última da conversa: sem esta contagem, uma tarefa que falhou
        // seria entregue com o resultado da anterior.
        suspend fun history() = (context as MinisApp).chatRepository.dao.loadMessages(session)
        val before = history().size
        val since = System.currentTimeMillis()
        val result = HeadlessChatRunner.prompt(
            context, session, task, wait = true, timeoutMs = LIMIT_MS, profile = profile,
        )
        GabiExport.saveWork(context, session, since)
        // Terminou de verdade = a última mensagem é uma resposta final, sem erro e sem ferramenta pendente.
        val last = history().drop(before).lastOrNull { it.role == "assistant" || it.partsJson.contains("\"toolResult\"") }
        val finished = last != null && last.role == "assistant" && last.errorInfo.isNullOrBlank() &&
            !last.partsJson.contains("\"toolUse\"") && !result.responseText.isNullOrBlank()
        if (!result.timedOut && result.responseText != "no_provider_resolved_in_5s" && !finished) {
            return "Parei no meio da tarefa no meu computador. Os arquivos que fiz estão lá; abra para ver ou peça para eu continuar."
        }
        val text = result.responseText?.trim().orEmpty()
        return when {
            result.timedOut -> "A tarefa no computador está demorando. Abra o computador para acompanhar."
            text == "no_provider_resolved_in_5s" -> "Meu computador não achou nenhum provedor. Cadastre um em Ajustes."
            text.isEmpty() -> "Parei no meio da tarefa no meu computador."
            else -> "Terminei no computador.\n\n$text"
        }
    }

    internal suspend fun sessionId(context: Context): String {
        val app = context as MinisApp
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(SESSION, null)?.takeIf { app.chatRepository.getSession(it) != null }?.let { return it }
        val model = app.providerRepository.allVisibleEntries().firstOrNull()?.baseModel?.id ?: "unknown"
        return app.chatRepository.createSession(modelId = model, title = "Computador da Gabi").id
            .also { prefs.edit().putString(SESSION, it).apply() }
    }

    /** Abre o computador na conversa em que ela está trabalhando. */
    fun open(context: Context) {
        val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(SESSION, null)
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
