package com.gabi.assistant.ai

import android.content.Context
import com.openminis.app.MinisApp
import java.text.Normalizer
import java.util.Locale

/**
 * O que a Gabi sabe e decide sem depender do modelo: os pedidos claros de computador e imagem
 * (mini cérebro) e as habilidades dela, para conversar sabendo do assunto.
 */
object GabiMind {
    private const val BODY_LIMIT = 6_000

    private fun plain(text: String): String = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").trim()

    private const val OPENING = "^(?:gabi[, ]+)?(?:por favor[, ]+|pfv[, ]+)?(?:voce pode |pode |quero que voce |eu quero que voce )?"
    private const val MAKE = "(?:faz|faca|fazer|cria|crie|criar|monta|monte|montar|desenvolve|desenvolva|gera|gere|programa|programe)"
    private val image = Regex(
        "$OPENING(?:(?:$MAKE) (?:uma? )?(?:imagem|desenho|ilustracao|figura)|desenha|desenhe|desenhar)\\b",
    )
    private val computer = Regex(
        "$OPENING$MAKE (?:para mim |pra mim )?(?:um |uma |o |a )?(?:\\w+ )?" +
            "(?:site|pagina|html|programa|aplicativo|app|sistema|jogo|planilha|script|codigo)\\b",
    )
    private val ownComputer = Regex("\\b(?:usa|use|no|pelo) (?:o )?(?:seu )?computador\\b")

    // Ligação: só quando a frase é o pedido e termina no número ou no nome ("liga a luz" não entra).
    private val callNumber = Regex("$OPENING(?:liga|ligue|ligar) (?:para |pra |pro )?(?:o )?(?:n[uú]mero )?(\\+?\\d[\\d ()-]{6,}\\d)[.!]?$", RegexOption.IGNORE_CASE)
    private val callName = Regex(
        "$OPENING(?:liga|ligue|ligar) (?:para |pra |pro )(?:a |o )?(?!(?:meu|minha|mim)\\b)(\\p{L}{3,}(?: (?-i:\\p{Lu})\\p{L}+)?)[.!]?$",
        RegexOption.IGNORE_CASE,
    )

    private fun call(text: String): ParsedCommand? {
        val t = text.trim()
        val (type, who) = callNumber.find(t)?.let { CommandType.CALL_NUMBER to it.groupValues[1] }
            ?: callName.find(t)?.let { CommandType.CALL_CONTACT to it.groupValues[1] }
            ?: return null
        return ParsedCommand(type, target = who, requiresConfirmation = true, confirmationMessage = "Ligar para $who?")
    }

    /** Só o pedido inteiro e claro; pergunta ou dúvida segue para o modelo. */
    fun shortcut(text: String): ParsedCommand? {
        val t = plain(text)
        if (t.isEmpty() || t.length > 600 || t.endsWith("?") && !t.startsWith("voce pode") && !t.startsWith("pode")) return null
        call(text)?.let { return it }
        return when {
            image.containsMatchIn(t) -> ParsedCommand(CommandType.CREATE_IMAGE, target = text.trim())
            computer.containsMatchIn(t) || ownComputer.containsMatchIn(t) && Regex("\\b$MAKE\\b").containsMatchIn(t) ->
                ParsedCommand(CommandType.USE_COMPUTER, target = text.trim())
            else -> null
        }
    }

    data class Fact(val type: com.gabi.assistant.data.model.MemoryType, val key: String, val value: String)

    private const val NAME = "([\\p{L}]+(?: (?!e |que |mas )\\p{Lu}[\\p{L}]+){0,2})"
    private val myName = Regex("(?i:\\b(?:meu nome [ée]|me chamo|pode me chamar de)) +$NAME")
    private val relative = Regex(
        "(?i:\\b(?:minha|meu) +(esposa|mulher|marido|m[ãa]e|pai|filha|filho|irm[ãa]|irm[ãa]o|afilhada|afilhado|namorada|namorado|chefe))" +
            "(?i:(?: +(?:[ée]|se chama|chama)|,)) +(?i:(?:a |o ))?$NAME",
    )
    private val likes = Regex("(?i:^(?:gabi[, ]+)?(?:eu )?(?:gosto (?:muito )?de|adoro|prefiro)) +([^.,;!?]{3,60})")

    /** O que a pessoa afirmou sobre si nesta frase; pergunta não conta. */
    fun facts(text: String): List<Fact> {
        val t = text.trim()
        if (t.isEmpty() || t.length > 300 || t.endsWith("?")) return emptyList()
        val types = com.gabi.assistant.data.model.MemoryType.entries
        fun type(name: String) = types.first { it.name == name }
        return buildList {
            myName.find(t)?.let { add(Fact(type("USER_NAME"), "nome_usuario", it.groupValues[1])) }
            relative.find(t)?.let {
                val who = it.groupValues[1].lowercase(Locale.ROOT)
                // "minha esposa, a Luciane": só vale se vier um nome próprio.
                if (it.groupValues[2].first().isUpperCase()) {
                    add(Fact(type("FACT"), "relacao_" + plain(who), "$who: ${it.groupValues[2]}"))
                }
            }
            likes.find(t)?.let {
                val what = it.groupValues[1].trim()
                add(Fact(type("PREFERENCE"), "gosta_" + plain(what).replace(Regex("\\W+"), "_").take(30), "gosta de $what"))
            }
        }
    }

    /**
     * As habilidades ligadas: sempre o nome e a descrição; o texto inteiro daquela de que a pessoa
     * está falando. [about] nulo (conversa por voz) leva o texto das que couberem.
     */
    fun skills(context: Context, about: String?): String = runCatching {
        val all = (context.applicationContext as MinisApp).skillRepository.skills.value
            .filter { it.isEnabled && it.name != "skill-creator" }
        if (all.isEmpty()) return ""
        val words = plain(about.orEmpty()).split(Regex("\\W+")).filter { it.length >= 5 }.toSet()
        var room = BODY_LIMIT
        buildString {
            append("\n\nSuas habilidades (fale e aja como quem domina o assunto; para executar, use o computador):\n")
            all.forEach { append("- ").append(it.name).append(": ").append(it.description.take(1_024)).append('\n') }
            all.forEach { skill ->
                val subject = plain(skill.name + " " + skill.description).split(Regex("\\W+")).toSet()
                if (room > 0 && skill.body.isNotBlank() && (about == null || words.any { it in subject })) {
                    val body = skill.body.take(room)
                    append("\nHabilidade \"").append(skill.name).append("\":\n").append(body).append('\n')
                    room -= body.length
                }
            }
        }
    }.getOrDefault("")
}
