package com.gabi.assistant.ai

import android.content.Context
import com.gabi.assistant.data.model.AiMessage
import com.openminis.app.MinisApp
import com.openminis.app.data.model.ProviderInstance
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
 * Reserva da conversa escrita da Gabi: se o provedor principal falhar, tenta os provedores
 * gratuitos cadastrados em Ajustes > Provedores, um depois do outro. Só os três abaixo, com os
 * modelos que o dono já usa no TAMA V2; nenhum outro é chamado sozinho.
 */
object GabiProviders {

    private data class Alvo(val base: String, val modelos: List<String>, val chave: String)

    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).callTimeout(45, TimeUnit.SECONDS).build()
    }

    private fun alvo(p: ProviderInstance, chave: String): Alvo? {
        val url = p.effectiveBaseURL.orEmpty().lowercase()
        return when {
            p.providerType == ProviderType.openRouter || "openrouter.ai" in url ->
                Alvo("https://openrouter.ai/api/v1", listOf("inclusionai/ling-3.2-flash:free"), chave)
            "api.groq.com" in url ->
                Alvo("https://api.groq.com/openai/v1", listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b"), chave)
            "integrate.api.nvidia.com" in url ->
                Alvo("https://integrate.api.nvidia.com/v1", listOf("google/gemma-3-12b-it"), chave)
            else -> null
        }
    }

    private fun alvos(context: Context): List<Alvo> {
        val repo = (context.applicationContext as? MinisApp)?.providerRepositoryOrNull ?: return emptyList()
        return repo.instances.filter { it.isEnabled }.mapNotNull { p ->
            val chave = repo.loadApiKey(p.id)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            alvo(p, chave)
        }
    }

    /** Resposta do primeiro provedor que conseguir, ou null se nenhum conseguir. */
    suspend fun fallbackChat(context: Context, messages: List<AiMessage>, systemPrompt: String): String? =
        withContext(Dispatchers.IO) {
            val corpo = JSONArray().put(JSONObject().put("role", "system").put("content", systemPrompt))
            messages.forEach { corpo.put(JSONObject().put("role", it.role).put("content", it.content)) }
            for (a in runCatching { alvos(context) }.getOrDefault(emptyList())) {
                for (modelo in a.modelos) {
                    val resposta = runCatching {
                        val json = JSONObject().put("model", modelo).put("messages", corpo).put("max_tokens", 600)
                        val request = Request.Builder()
                            .url(a.base + "/chat/completions")
                            .header("Authorization", "Bearer " + a.chave)
                            .post(json.toString().toRequestBody("application/json".toMediaType()))
                            .build()
                        http.newCall(request).execute().use { r ->
                            if (!r.isSuccessful) null
                            else JSONObject(r.body?.string().orEmpty()).getJSONArray("choices")
                                .getJSONObject(0).getJSONObject("message").optString("content").trim()
                        }
                    }.getOrNull()
                    if (!resposta.isNullOrBlank() && resposta != "null") return@withContext resposta
                }
            }
            null
        }
}
