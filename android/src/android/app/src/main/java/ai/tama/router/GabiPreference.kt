package ai.tama.router

/** Ordem de preferência da conversa quando há vários modelos; os demais vêm depois. */
internal object GabiPreference {
    private val ORDER = listOf(
        "openai/gpt-oss-120b", "qwen/qwen3.8-27b", "gemini-3.6-flash", "gemini-2.5-flash",
        "inclusionai/ling-3.2-flash:free", "gemma-4-31b-it", "openai/gpt-oss-20b", "google/gemma-3-12b-it",
    )

    // Trabalho com ferramentas (o computador): o modelo grande da NVIDIA primeiro.
    private val WORK = listOf(
        "nvidia/nemotron-3-ultra-550b-a55b", "openai/gpt-oss-120b", "gemini-3.6-flash", "qwen/qwen3.8-27b",
    )

    /** O modelo que a Gabi usa para falar: fica só para ela, para não faltar cota. */
    fun reservedForVoice(modelId: String): Boolean = modelId.removePrefix("models/") ==
        com.gabi.assistant.voice.GeminiLiveProtocol.MODEL.removePrefix("models/")

    fun rank(modelId: String, tools: Boolean = false): Int {
        val order = if (tools) WORK + ORDER.filterNot { it in WORK } else ORDER
        return order.indexOf(modelId).takeIf { it >= 0 } ?: order.size
    }
}
