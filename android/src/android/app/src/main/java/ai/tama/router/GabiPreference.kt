package ai.tama.router

/** Ordem de preferência da conversa quando há vários modelos; os demais vêm depois. */
internal object GabiPreference {
    private val ORDER = listOf(
        "openai/gpt-oss-120b", "qwen/qwen3.8-27b", "gemini-3.6-flash", "gemini-2.5-flash",
        "inclusionai/ling-3.2-flash:free", "gemma-4-31b-it", "openai/gpt-oss-20b", "google/gemma-3-12b-it",
    )

    fun rank(modelId: String): Int = ORDER.indexOf(modelId).takeIf { it >= 0 } ?: ORDER.size
}
