package com.gabi.assistant.ai

import android.content.Context
import android.util.Log
import com.gabi.assistant.data.model.AiMessage
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.openminis.app.MinisApp
import com.openminis.app.data.model.ProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * A conversa escrita da Gabi, na ordem do dono: Gemini, Groq, NVIDIA, OpenRouter e depois os
 * outros cadastrados (FreeLLMAPI, roteadores locais). Todos recebem as ferramentas dela. Nenhum
 * nome de modelo fixo decide: só entram modelos cadastrados (e testados pela chave); a lista de
 * preferência só ordena os que existem.
 */
object GabiBrain {
    private const val TAG = "GabiBrain"
    private const val PER_PROVIDER = 3

    /** Modelo que acabou de recusar (cota ou servidor ocupado) vai para o fim da fila até este instante. */
    private val restingUntil = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private data class Target(val type: ProviderType, val base: String, val key: String, val models: List<String>)

    private val gson = Gson()
    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).callTimeout(40, TimeUnit.SECONDS).build()
    }

    private fun targets(context: Context): List<Target> {
        val repo = (context.applicationContext as? MinisApp)?.providerRepositoryOrNull
        val registered = repo?.instances.orEmpty().filter { it.isEnabled }.mapNotNull { p ->
            if (p.effectiveBaseURL.orEmpty().contains("nanomuse")) return@mapNotNull null
            if (p.providerType == ProviderType.anthropic) return@mapNotNull null
            val vault = when (p.providerType) {
                ProviderType.gemini -> com.gabi.assistant.GabiKeys.GEMINI_API_KEY
                ProviderType.openRouter -> com.gabi.assistant.GabiKeys.OPENROUTER_API_KEY
                else -> ""
            }
            // Um endereço local pode não pedir chave.
            val key = vault.ifBlank { repo?.loadApiKey(p.id).orEmpty() }
            val base = ai.tama.providers.ProviderEndpoints.factoryBase(p.providerType, p.customBaseURL, p.appendV1Suffix)
                ?: return@mapNotNull null
            val models = repo?.entriesFor(p.id).orEmpty().filter { !it.isHidden }.map { it.baseModel.id }
                .filter { ai.tama.providers.GabiModelTest.testable(it) && "live" !in it && "guard" !in it }
                .sortedBy { ai.tama.router.GabiPreference.rank(it) }
            if (models.isEmpty()) null else Target(p.providerType, base, key, models.take(PER_PROVIDER))
        }.toMutableList()
        // A chave do Gemini guardada pela Gabi vale mesmo sem o provedor cadastrado.
        val gemini = com.gabi.assistant.GabiKeys.GEMINI_API_KEY
        if (gemini.isNotBlank() && registered.none { it.type == ProviderType.gemini }) {
            registered += Target(
                ProviderType.gemini, "https://generativelanguage.googleapis.com/v1beta", gemini,
                listOf("gemini-flash-latest", "gemini-flash-lite-latest"),
            )
        }
        return registered.sortedBy { ai.tama.router.GabiPreference.providerRank(it.type, it.base) }
    }

    /** Resposta ou pedido de ferramenta do primeiro modelo que conseguir. */
    suspend fun chat(context: Context, messages: List<AiMessage>, systemPrompt: String, tools: Boolean): Result<ToolMessage> =
        withContext(Dispatchers.IO) {
            var last: Throwable = IllegalStateException("Nenhum provedor cadastrado")
            val now = android.os.SystemClock.elapsedRealtime()
            // A ordem do dono continua; só quem está descansando passa para o fim (e ainda é tentado).
            val queue = targets(context).flatMap { t -> t.models.map { t to it } }
                .sortedBy { (t, m) -> if ((restingUntil[t.base + "|" + m] ?: 0L) > now) 1 else 0 }
            val refused = HashSet<Target>()
            for ((target, model) in queue) {
                if (target in refused) continue
                currentCoroutineContext().ensureActive()
                val attempt = runCatching {
                    if (target.type == ProviderType.gemini) gemini(target, model, messages, systemPrompt, tools)
                    else openAi(target, model, messages, systemPrompt, tools)
                }
                attempt.getOrNull()?.let {
                    restingUntil.remove(target.base + "|" + model)
                    Log.i(TAG, "respondeu: $model" + if (it.toolCalls.isNullOrEmpty()) "" else " (ferramenta)")
                    return@withContext Result.success(it)
                }
                last = attempt.exceptionOrNull() ?: IllegalStateException("resposta vazia")
                // Só o código e o nome do modelo: nada da conversa vai para o registro.
                Log.w(TAG, "$model falhou: ${last.message?.take(60)}")
                val rest = when (last.message) { "HTTP 429" -> 5 * 60_000L; "HTTP 503" -> 60_000L; else -> 0L }
                if (rest > 0) restingUntil[target.base + "|" + model] = android.os.SystemClock.elapsedRealtime() + rest
                // Chave recusada: os outros modelos do mesmo provedor também falhariam.
                if (last.message?.startsWith("HTTP 401") == true) refused.add(target)
            }
            Result.failure(last)
        }

    private fun post(request: Request.Builder, body: JsonObject): JsonObject =
        http.newCall(request.post(gson.toJson(body).toRequestBody("application/json".toMediaType())).build()).execute().use {
            check(it.isSuccessful) { "HTTP ${it.code}" }
            JsonParser.parseString(it.body?.string().orEmpty()).asJsonObject
        }

    private fun openAi(t: Target, model: String, messages: List<AiMessage>, system: String, tools: Boolean): ToolMessage? {
        val list = JsonArray()
        fun add(role: String, content: String) =
            list.add(JsonObject().apply { addProperty("role", role); addProperty("content", content) })
        add("system", system)
        messages.forEach { add(it.role, it.content) }
        val body = JsonObject().apply {
            addProperty("model", model)
            add("messages", list)
            addProperty("max_tokens", 900)
            if (tools) add("tools", gson.toJsonTree(GabiTools.definitions))
        }
        val request = Request.Builder().url(t.base.trimEnd('/') + "/chat/completions")
        if (t.key.isNotBlank()) request.header("Authorization", "Bearer ${t.key}")
        val message = post(request, body).getAsJsonArray("choices")[0].asJsonObject.getAsJsonObject("message")
        return gson.fromJson(message, ToolMessage::class.java)
            ?.takeIf { !it.toolCalls.isNullOrEmpty() || !it.content.isNullOrBlank() }
    }

    private fun gemini(t: Target, model: String, messages: List<AiMessage>, system: String, tools: Boolean): ToolMessage? {
        fun part(text: String) = JsonArray().apply { add(JsonObject().apply { addProperty("text", text) }) }
        val contents = JsonArray()
        messages.forEach { m ->
            contents.add(JsonObject().apply {
                addProperty("role", if (m.role == "assistant") "model" else "user")
                add("parts", part(m.content))
            })
        }
        val body = JsonObject().apply {
            add("systemInstruction", JsonObject().apply { add("parts", part(system)) })
            add("contents", contents)
            if (tools) add("tools", JsonArray().apply {
                add(JsonObject().apply {
                    add("functionDeclarations", GeminiToolFormat.toFunctionDeclarations(GabiTools.definitions))
                })
            })
        }
        val request = Request.Builder()
            .url("${t.base.trimEnd('/')}/models/${model.removePrefix("models/")}:generateContent")
            .header("x-goog-api-key", t.key)
        val parts = post(request, body).getAsJsonArray("candidates")[0].asJsonObject
            .getAsJsonObject("content").getAsJsonArray("parts").map { it.asJsonObject }
        val call = parts.firstOrNull { it.has("functionCall") }?.getAsJsonObject("functionCall")
        if (call != null) {
            val args = call.get("args")?.toString() ?: "{}"
            return ToolMessage(
                role = "assistant",
                toolCalls = listOf(ToolCall(id = "gemini", function = ToolCallFunction(call.get("name").asString, args))),
            )
        }
        val text = parts.filter { it.has("text") && !it.has("thought") }.joinToString("") { it.get("text").asString }.trim()
        return if (text.isBlank()) null else ToolMessage(role = "assistant", content = text)
    }
}
