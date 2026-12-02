package com.gabi.assistant.ai

import com.google.gson.annotations.SerializedName

/**
 * Modelos genéricos do formato de chat compatível com a OpenAI (usado por
 * qualquer provedor que exponha essa API, hoje só o OpenRouter). Ficavam
 * dentro de `DeepSeekProvider.kt`, de onde o `OpenRouterProvider` os
 * reaproveitava — extraídos pra cá quando o Groq/DeepSeek deixaram de ser
 * provedores próprios (17/11/2026, adoção do Gemini Live como voz/IA
 * primária, com OpenRouter como única rede de segurança).
 */
data class DsRequest(
    val model: String,
    val messages: List<DsMessage>,
    val temperature: Float,
    @SerializedName("max_tokens") val maxTokens: Int
)

data class DsMessage(val role: String, val content: String)
data class DsResponse(val choices: List<DsChoice>)
data class DsChoice(val message: DsMessage)
