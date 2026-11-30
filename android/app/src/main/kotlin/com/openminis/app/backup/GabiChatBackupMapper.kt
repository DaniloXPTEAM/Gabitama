package com.openminis.app.backup

import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Converte o chat da Gabi (tabela `chat_messages`) para os registros portáveis
 * `SessionV2` e `MessageV2` usados pelo backup do Tama V2.
 *
 * Função pura: não acessa o banco. A leitura da Room fica em outra camada.
 *
 * Decisões de mapeamento:
 * - Uma sessão por `sessionId` do GabiTama, com título "Gabi".
 * - Papéis: USER→user, ASSISTANT→assistant, SYSTEM→system.
 * - RECEIPT (recibo de tarefa da interface) não é conversa e não entra no pacote.
 * - `parts` usa o formato ContentPart do Tama: `[{"type":"text","value":"..."}]`.
 * - Datas em ISO-8601 UTC com segundos, como o exportador do Tama.
 */
data class GabiChatRow(
    val id: Long,
    val sessionId: String,
    val role: String,
    val content: String,
    val modelUsed: String?,
    val createdAt: Long,
)

data class GabiChatPackageCounts(
    val sessions: Int,
    val messages: Int,
    val skippedReceipts: Int,
)

object GabiChatBackupMapper {
    const val SESSION_TITLE = "Gabi"
    const val SOURCE = "gabitama"
    private const val LAST_MESSAGE_MAX = 200

    fun portableRole(role: String): String? = when (role.uppercase(Locale.ROOT)) {
        "USER" -> "user"
        "ASSISTANT" -> "assistant"
        "SYSTEM" -> "system"
        else -> null
    }

    fun iso8601(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(millis)

    fun messageRecord(row: GabiChatRow, role: String, sortOrder: Int): JsonObject = buildJsonObject {
        put("id", JsonPrimitive("gabi-${row.id}"))
        put("sessionId", JsonPrimitive(row.sessionId))
        put("role", JsonPrimitive(role))
        put(
            "parts",
            buildJsonArray {
                add(
                    buildJsonObject {
                        put("type", JsonPrimitive("text"))
                        put("value", JsonPrimitive(row.content))
                    }
                )
            },
        )
        put("createdAt", JsonPrimitive(iso8601(row.createdAt)))
        put("tokenUsage", JsonNull)
        put("reasoningContent", JsonNull)
        put("streamInterruptCount", JsonPrimitive(0))
        put("sortOrder", JsonPrimitive(sortOrder))
        row.modelUsed?.takeIf { it.isNotBlank() }?.let { put("modelId", JsonPrimitive(it)) }
    }

    fun sessionRecord(sessionId: String, rows: List<GabiChatRow>): JsonObject {
        val first = rows.minOf { it.createdAt }
        val last = rows.maxOf { it.createdAt }
        val lastRow = rows.maxByOrNull { it.createdAt }
        val lastText = lastRow?.content?.take(LAST_MESSAGE_MAX)
        val modelId = rows.lastOrNull { !it.modelUsed.isNullOrBlank() }?.modelUsed ?: ""
        return buildJsonObject {
            put("id", JsonPrimitive(sessionId))
            put("title", JsonPrimitive(SESSION_TITLE))
            put("category", JsonNull)
            put("modelId", JsonPrimitive(modelId))
            put("createdAt", JsonPrimitive(iso8601(first)))
            put("updatedAt", JsonPrimitive(iso8601(last)))
            put("lastMessage", lastText?.let { JsonPrimitive(it) } ?: JsonNull)
            put("source", JsonPrimitive(SOURCE))
            put("pinnedAt", JsonNull)
            put("folderId", JsonNull)
            put("memoryEnabled", JsonPrimitive(false))
            put("modelBinding", JsonNull)
            put("editCount", JsonPrimitive(0))
            put("thinkingOverride", JsonNull)
        }
    }

    /**
     * Escreve `sessions` e `messages` em [dataDir], no mesmo formato de
     * [BackupJsonlWriter] usado pelo exportador do Tama.
     */
    fun writePackage(dataDir: File, rows: List<GabiChatRow>): GabiChatPackageCounts {
        val portable = rows.mapNotNull { row ->
            portableRole(row.role)?.let { role -> Triple(row, role, Unit) }
        }
        val skipped = rows.size - portable.size
        val grouped = portable.groupBy { it.first.sessionId }.toSortedMap()

        var sessionCount = 0
        var messageCount = 0
        BackupJsonlWriter(dataDir, "sessions").use { sessions ->
            BackupJsonlWriter(dataDir, "messages").use { messages ->
                for ((sessionId, items) in grouped) {
                    val ordered = items.sortedWith(compareBy({ it.first.createdAt }, { it.first.id }))
                    val sessionRows = ordered.map { it.first }
                    sessions.write("SessionV2", 1, sessionRecord(sessionId, sessionRows))
                    sessionCount += 1
                    ordered.forEachIndexed { index, (row, role, _) ->
                        messages.write("MessageV2", 1, messageRecord(row, role, index))
                        messageCount += 1
                    }
                }
            }
        }
        return GabiChatPackageCounts(sessions = sessionCount, messages = messageCount, skippedReceipts = skipped)
    }
}
