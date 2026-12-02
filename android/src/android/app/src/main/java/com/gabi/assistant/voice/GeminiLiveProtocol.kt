package com.gabi.assistant.voice

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * Mensagens de ida e volta do protocolo BidiGenerateContent do Gemini Live
 * (`wss://generativelanguage.googleapis.com/ws/...BidiGenerateContent`).
 *
 * Isolado de qualquer API de áudio/WebSocket do Android de propósito — só monta
 * e interpreta JSON, pra dar pra testar sem emulador/aparelho (ver
 * GeminiLiveProtocolTest). O formato foi confirmado com testes reais por
 * `curl`/script Python em 17/11/2026, não é só documentação lida.
 */
object GeminiLiveProtocol {
    const val MODEL = "models/gemini-3.8-live"
    const val DEFAULT_VOICE = "Kore"
    const val INPUT_SAMPLE_RATE = 16_000
    const val OUTPUT_SAMPLE_RATE = 24_000

    fun buildSetupMessage(
        systemPrompt: String,
        tools: JsonArray,
        voiceName: String = DEFAULT_VOICE,
    ): String {
        val msg = JsonObject().apply {
            add("setup", JsonObject().apply {
                addProperty("model", MODEL)
                add("generationConfig", JsonObject().apply {
                    add("responseModalities", JsonArray().apply { add("AUDIO") })
                    add("speechConfig", JsonObject().apply {
                        add("voiceConfig", JsonObject().apply {
                            add("prebuiltVoiceConfig", JsonObject().apply {
                                addProperty("voiceName", voiceName)
                            })
                        })
                    })
                })
                add("systemInstruction", JsonObject().apply {
                    add("parts", JsonArray().apply {
                        add(JsonObject().apply { addProperty("text", systemPrompt) })
                    })
                })
                add("inputAudioTranscription", JsonObject())
                add("outputAudioTranscription", JsonObject())
                if (tools.size() > 0) {
                    add("tools", JsonArray().apply {
                        add(JsonObject().apply { add("functionDeclarations", tools) })
                    })
                }
            })
        }
        return msg.toString()
    }

    fun buildAudioChunkMessage(base64Pcm: String, sampleRate: Int = INPUT_SAMPLE_RATE): String =
        JsonObject().apply {
            add("realtimeInput", JsonObject().apply {
                add("audio", JsonObject().apply {
                    addProperty("data", base64Pcm)
                    addProperty("mimeType", "audio/pcm;rate=$sampleRate")
                })
            })
        }.toString()

    fun buildTextInputMessage(text: String): String =
        JsonObject().apply {
            add("realtimeInput", JsonObject().apply { addProperty("text", text) })
        }.toString()

    fun buildToolResponseMessage(responses: List<ToolCallResult>): String =
        JsonObject().apply {
            add("toolResponse", JsonObject().apply {
                add("functionResponses", JsonArray().apply {
                    responses.forEach { r ->
                        add(JsonObject().apply {
                            addProperty("id", r.id)
                            addProperty("name", r.name)
                            add("response", JsonObject().apply { addProperty("output", r.output) })
                        })
                    }
                })
            })
        }.toString()

    /** Interpreta uma mensagem recebida do servidor. Nunca lança por formato
     *  inesperado — vira [GeminiLiveEvent.Unknown], pra um campo novo da API
     *  não derrubar a sessão inteira. */
    fun parseServerMessage(raw: String): GeminiLiveEvent {
        val root = try {
            JsonParser.parseString(raw).asJsonObject
        } catch (e: Exception) {
            return GeminiLiveEvent.Unknown(raw)
        }

        if (root.has("setupComplete")) return GeminiLiveEvent.SetupComplete

        root.getAsJsonObject("toolCall")?.let { toolCall ->
            val calls = toolCall.getAsJsonArray("functionCalls")?.map { el ->
                val obj = el.asJsonObject
                PendingToolCall(
                    id = obj.get("id")?.asString.orEmpty(),
                    name = obj.get("name")?.asString.orEmpty(),
                    args = obj.getAsJsonObject("args") ?: JsonObject(),
                )
            } ?: emptyList()
            return GeminiLiveEvent.ToolCall(calls)
        }

        val serverContent = root.getAsJsonObject("serverContent") ?: return GeminiLiveEvent.Unknown(raw)

        if (serverContent.get("interrupted")?.asBoolean == true) return GeminiLiveEvent.Interrupted

        serverContent.getAsJsonObject("modelTurn")?.getAsJsonArray("parts")?.forEach { part ->
            part.asJsonObject.getAsJsonObject("inlineData")?.get("data")?.asString?.let { base64 ->
                return GeminiLiveEvent.AudioChunk(base64)
            }
        }

        serverContent.getAsJsonObject("outputTranscription")?.get("text")?.asString?.let {
            return GeminiLiveEvent.OutputTranscript(it)
        }
        serverContent.getAsJsonObject("inputTranscription")?.get("text")?.asString?.let {
            return GeminiLiveEvent.InputTranscript(it)
        }

        if (serverContent.get("turnComplete")?.asBoolean == true) return GeminiLiveEvent.TurnComplete

        return GeminiLiveEvent.Unknown(raw)
    }

    /** Transcrição da fala dela quando vem na MESMA mensagem do áudio — o
     *  [parseServerMessage] devolve só o áudio nesse caso. Só serve pra log. */
    fun outputTranscriptIn(raw: String): String? = try {
        JsonParser.parseString(raw).asJsonObject
            .getAsJsonObject("serverContent")
            ?.getAsJsonObject("outputTranscription")
            ?.get("text")?.asString
    } catch (e: Exception) {
        null
    }
}

data class PendingToolCall(val id: String, val name: String, val args: JsonObject)
data class ToolCallResult(val id: String, val name: String, val output: String)

sealed class GeminiLiveEvent {
    object SetupComplete : GeminiLiveEvent()
    data class AudioChunk(val base64Pcm: String) : GeminiLiveEvent()
    data class ToolCall(val calls: List<PendingToolCall>) : GeminiLiveEvent()
    data class InputTranscript(val text: String) : GeminiLiveEvent()
    data class OutputTranscript(val text: String) : GeminiLiveEvent()
    object Interrupted : GeminiLiveEvent()
    object TurnComplete : GeminiLiveEvent()
    data class Unknown(val raw: String) : GeminiLiveEvent()
}
