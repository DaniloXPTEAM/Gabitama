package com.gabi.assistant.voice

import java.text.Normalizer

/** Regras de interpretação de fala usadas tanto pelo caminho antigo (reconhecedor do
 *  Android) quanto pelo Gemini Live (transcrição da fala do usuário). */
object SpeechMatching {

    /**
     * Minúsculo, sem acento, sem pontuação — o reconhecedor de voz às vezes devolve
     * "Sim." ou "Sim!" com pontuação, o que quebrava o match antigo (só tirava acento,
     * não pontuação) e fazia respostas curtas caírem como "ambíguas" à toa.
     */
    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("[\\p{InCombiningDiacriticalMarks}]"), "")
            .lowercase()
            .filter { it.isLetter() || it.isWhitespace() }
            .trim()

    /**
     * true = confirmou, false = recusou, null = não deu pra saber (não é resposta de sim/não).
     * Checa negativas primeiro porque "não" nunca deve cair no match de "n"/prefixos de "sim".
     */
    fun matchesConfirmation(text: String): Boolean? {
        val norm = normalize(text)
        val noWords = listOf("nao", "cancela", "cancelar", "esquece", "deixa pra la", "para", "no", "nunca", "negativo")
        val yesWords = listOf(
            "sim", "pode", "manda", "mandar", "envia", "enviar", "confirma", "confirmar",
            "isso", "claro", "faz", "faça", "vai", "ok", "certo", "positivo", "yes", "sure"
        )
        if (noWords.any { norm == it || norm.startsWith("$it ") }) return false
        if (yesWords.any { norm == it || norm.startsWith("$it ") }) return true
        return null
    }

    /** "Gabi, vai dormir" / "se desliga" / "para de ouvir" — desliga o modo contínuo por voz. */
    fun matchesSleepCommand(text: String): Boolean {
        val norm = normalize(text)
        val sleepPhrases = listOf(
            "vai dormir", "pode dormir", "se desliga", "desliga", "desativa",
            "para de ouvir", "para de escutar", "pare de ouvir", "pare de escutar",
            "parar de ouvir", "parar de escutar", "boa noite"
        )
        return sleepPhrases.any { norm.contains(it) }
    }
}
