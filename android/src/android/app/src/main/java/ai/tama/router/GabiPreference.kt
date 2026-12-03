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

    // Trabalho (computador e código): os modelos da NVIDIA que sabem programar vêm primeiro.
    private val WORK = listOf(
        "nvidia/nemotron-3-ultra-550b-a55b", "moonshotai/kimi-k3.1-pro",
        "mistralai/mistral-large-4-1t-a52b", "minimaxai/minimax-m3.1-flash",
    )

    /** Aparecem na lista de modelos, mas não são de conversa (filtros, detectores, vetores). */
    fun worksAsAgent(modelId: String): Boolean {
        val id = modelId.lowercase()
        return ai.tama.providers.GabiModelTest.testable(id) &&
            listOf("guard", "safety", "pii", "calibration", "retriever", "detector", "gliner", "live").none { it in id }
    }

    /**
     * Posição no computador, escolhida sozinha pelo tipo de pedido. Trabalho com ferramentas: NVIDIA,
     * Groq, OpenRouter, os demais e só por último o Gemini, que é o de conversar, escrever e falar.
     * Conversa: a ordem do dono (Gemini, Groq, NVIDIA, OpenRouter).
     */
    fun computerRank(modelId: String, type: com.openminis.app.data.model.ProviderType, base: String, tools: Boolean): Int {
        if (!tools) return providerRank(type, base) * 100 + rank(modelId)
        val provider = when (providerRank(type, base)) {
            2 -> 0 // NVIDIA
            1 -> 1 // Groq
            3 -> 2 // OpenRouter
            0 -> 4 // Gemini
            else -> 3
        }
        val work = WORK.indexOf(modelId).takeIf { it >= 0 } ?: (WORK.size + rank(modelId))
        return provider * 100 + work
    }
}
