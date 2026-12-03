package ai.tama.router

/** Ordem de preferência da conversa quando há vários modelos; os demais vêm depois. */
internal object GabiPreference {
    // Só ordena os modelos que existem no cadastro; um nome que sumiu não faz falta.
    private val ORDER = listOf(
        "gemini-flash-latest", "gemini-3.8-flash", "gemini-flash-lite-latest", "gemma-4-31b-it",
        "openai/gpt-oss-120b", "qwen/qwen3.8-27b", "openai/gpt-oss-20b",
        "nvidia/nemotron-3-ultra-550b-a55b", "moonshotai/kimi-k3.1-pro",
        "nvidia/nemotron-3-ultra-550b-a55b:free", "nvidia/nemotron-3.5-lightning:free",
    )

    /** Ordem dos provedores definida pelo dono: Gemini, Groq, NVIDIA, OpenRouter, os demais. */
    fun providerRank(type: com.openminis.app.data.model.ProviderType, base: String): Int = when {
        type == com.openminis.app.data.model.ProviderType.gemini -> 0
        "api.groq.com" in base -> 1
        "integrate.api.nvidia.com" in base -> 2
        type == com.openminis.app.data.model.ProviderType.openRouter -> 3
        else -> 4
    }

    /** O modelo que a Gabi usa para falar: fica só para ela, para não faltar cota. */
    fun reservedForVoice(modelId: String): Boolean = modelId.removePrefix("models/") ==
        com.gabi.assistant.voice.GeminiLiveProtocol.MODEL.removePrefix("models/")

    fun rank(modelId: String): Int = ORDER.indexOf(modelId).takeIf { it >= 0 } ?: ORDER.size

    /** Posição no computador: no trabalho com ferramentas o 550B vem antes; depois a ordem dos provedores. */
    fun computerRank(modelId: String, type: com.openminis.app.data.model.ProviderType, base: String, tools: Boolean): Int =
        if (tools && modelId == "nvidia/nemotron-3-ultra-550b-a55b") 0
        else 1 + providerRank(type, base) * 100 + rank(modelId)
}
