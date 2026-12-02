package com.gabi.assistant.ai

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject

/**
 * Converte as ferramentas da Gabi (`GabiTools.definitions`, formato OpenAI/JSON
 * Schema com `"type": "object"`/`"string"` em minúsculo) pro formato que o
 * Gemini Live espera (`functionDeclarations`, mesma estrutura de schema, só com
 * os valores de `"type"` em MAIÚSCULO: OBJECT, STRING, NUMBER, etc.).
 *
 * Não reinterpreta nada além disso — é uma transcrição de formato, não uma
 * tradução de significado. Testável sem Android (ver GeminiToolFormatTest).
 */
object GeminiToolFormat {

    fun toFunctionDeclarations(tools: List<ToolDef>): JsonArray =
        JsonArray().apply {
            tools.forEach { tool ->
                add(JsonObject().apply {
                    addProperty("name", tool.function.name)
                    addProperty("description", tool.function.description)
                    add("parameters", uppercaseTypes(tool.function.parameters))
                })
            }
        }

    /** Copia o JSON recursivamente, deixando tudo igual exceto o VALOR do
     *  campo "type" (quando é uma string), que vira maiúsculo. */
    private fun uppercaseTypes(element: JsonElement): JsonElement = when {
        element.isJsonObject -> JsonObject().also { out ->
            element.asJsonObject.entrySet().forEach { (key, value) ->
                if (key == "type" && value.isJsonPrimitive && value.asJsonPrimitive.isString) {
                    out.addProperty(key, value.asString.uppercase())
                } else {
                    out.add(key, uppercaseTypes(value))
                }
            }
        }
        element.isJsonArray -> JsonArray().also { out ->
            element.asJsonArray.forEach { out.add(uppercaseTypes(it)) }
        }
        else -> element
    }
}
