package ai.tama.providers

import com.openminis.app.data.model.ProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Teste de um modelo com a chave da pessoa: um pedido mínimo ao próprio provedor. Nenhuma lista
 * de preços guardada no app decide nada.
 */
internal object GabiModelTest {
    /** null = o provedor não respondeu agora; o modelo fica como está. */
    enum class Result(val rotulo: String) { WORKS("funciona"), CHARGES("cobra"), BLOCKED("não liberado") }

    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).callTimeout(30, TimeUnit.SECONDS)
            .followRedirects(false).build()
    }

    /** Provedores sem faixa gratuita: todo pedido atendido é cobrado, então nem se pede. */
    fun alwaysCharges(type: ProviderType, base: String): Boolean =
        type == ProviderType.anthropic || type == ProviderType.xAI || ProviderEndpoints.isOfficialOpenAIBase(base)

    /** Só conversa é testada: pedir imagem ou voz geraria um arquivo de verdade. */
    fun testable(modelId: String): Boolean {
        val id = modelId.lowercase()
        return listOf("image", "imagen", "whisper", "tts", "embed", "veo", "dall", "audio", "rerank", "banana", "lyria").none { it in id }
    }

    fun classify(code: Int, body: String): Result? {
        val text = body.lowercase()
        val money = listOf("insufficient", "payment required", "billing", "credit").any { it in text }
        return when {
            code in 200..299 -> Result.WORKS
            code == 402 -> Result.CHARGES
            // 429 é o limite do momento; "limit: 0" quer dizer que a faixa gratuita não inclui o modelo.
            code == 429 -> if ("limit: 0" in text || "insufficient" in text) Result.CHARGES else Result.WORKS
            code == 401 || code == 403 -> if (money) Result.CHARGES else Result.BLOCKED
            code == 404 || code == 410 -> Result.BLOCKED
            code == 400 || code == 422 -> when {
                money -> Result.CHARGES
                // Frases vistas no teste real de 03/12 (Gemini e Groq): o modelo não serve para conversa.
                listOf("not found", "decommission", "deprecated", "does not exist", "no longer", "api key not valid",
                    "only supports", "only available through", "terms acceptance").any { it in text } -> Result.BLOCKED
                else -> Result.WORKS // respondeu; só não gostou de um parâmetro
            }
            else -> null
        }
    }

    /** Preços que a própria OpenRouter informa agora: os modelos que cobram. */
    suspend fun openRouterPaid(): Set<String> = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(Request.Builder().url(ProviderEndpoints.OPENROUTER_BASE + "/v1/models").build()).execute().use { r ->
                val data = JSONObject(r.body?.string().orEmpty()).getJSONArray("data")
                (0 until data.length()).map { data.getJSONObject(it) }.filter { m ->
                    val price = m.optJSONObject("pricing") ?: return@filter false
                    listOf("prompt", "completion", "request").any { (price.optString(it).toDoubleOrNull() ?: 0.0) > 0.0 }
                }.map { it.getString("id") }.toSet()
            }
        }.getOrDefault(emptySet())
    }

    suspend fun test(type: ProviderType, base: String, key: String, modelId: String): Result? = withContext(Dispatchers.IO) {
        if (!KeyDestinationGuard.permits(key, base)) return@withContext null
        runCatching {
            val root = base.trimEnd('/')
            val request = if (type == ProviderType.gemini) {
                val body = JSONObject()
                    .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "oi")))))
                    .put("generationConfig", JSONObject().put("maxOutputTokens", 1))
                Request.Builder().url("$root/models/${modelId.removePrefix("models/")}:generateContent")
                    .header("x-goog-api-key", key)
                    .post(body.toString().toRequestBody("application/json".toMediaType()))
            } else {
                val body = JSONObject().put("model", modelId).put("max_tokens", 1)
                    .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "oi")))
                Request.Builder().url("$root/chat/completions")
                    .header("Authorization", "Bearer $key")
                    .post(body.toString().toRequestBody("application/json".toMediaType()))
            }
            http.newCall(request.build()).execute().use { classify(it.code, it.peekBody(4_000).string()) }
        }.getOrNull()
    }
}
