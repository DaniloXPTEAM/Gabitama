package com.gabi.assistant.ui.theme

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color

/**
 * Aparência dos lados da Gabi. Além da padrão, o tema infantil "caçadora", inspirado em Demon
 * Slayer: noite azulada, glicínias, o xadrez verde e preto e a Gabi com o uniforme borboleta.
 * A arte do uniforme foi gerada para o aplicativo; nenhuma imagem do anime vai nele.
 */
object GabiStyle {
    private const val PREFS = "gabi_ui"
    private const val KEY = "tema"
    const val PADRAO = "padrao"
    const val CACADORA = "cacadora"

    var current by mutableStateOf(PADRAO)
        private set
    val hunter get() = current == CACADORA

    fun load(context: Context) {
        chosen = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("uniforme", false)
        current = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, PADRAO) ?: PADRAO
    }

    fun set(context: Context, id: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, id).apply()
        current = id
    }

    const val UNIFORME = "uniforme_borboleta"
    private const val LOOK = "gabi-look-borboleta.png"
    private const val KEY_LOOK = "uniforme"

    /** Uniforme borboleta escolhido no guarda-roupa. O tema caçadora também o veste. */
    private var chosen by mutableStateOf(false)
    val uniform get() = hunter || chosen

    fun choose(context: Context, outfitId: String?) {
        chosen = outfitId == UNIFORME
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_LOOK, chosen).apply()
    }

    /** Pasta dos quadros animados. "walking" (correndo de lado) só existe com o uniforme. */
    fun folder(state: String): String = (if (uniform) "avatar_borboleta/" else "avatar/") + state

    /** Desenho parado: com o uniforme, as poses em pé usam a mesma arte e as demais têm a sua. */
    fun image(path: String): String = when {
        !uniform -> path
        path in listOf("gabi-idle.png", "gabi-listening.png", "gabi-talking.png") -> LOOK
        path in listOf("gabi-comer.png", "gabi-ler.png", "gabi-dormir.png", "gabi-computador.png") -> miniImage(path)
        else -> path
    }

    /** Poses paradas da miniatura (comer, ler, dormir, computador) na versão com o uniforme. */
    fun miniImage(path: String): String =
        if (uniform) path.replace("gabi-", "gabi-look-borboleta-") else path
}

/** Enfeite do tema: cachos de glicínia no alto e uma faixa xadrez embaixo da área. */
@Composable
fun HunterDecoration(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val petal = size.width / 90f
        val lengths = listOf(9, 14, 7, 5, 4, 3, 3, 4, 5, 7, 13, 9)
        lengths.forEachIndexed { column, count ->
            val x = size.width * (column + 0.5f) / lengths.size
            repeat(count) { i ->
                val sway = if (i % 2 == 0) -petal * 0.7f else petal * 0.7f
                val radius = petal * (1.15f - i * 0.05f)
                val color = if (i % 3 == 0) Color(0xFFD8C4FF) else Color(0xFF9F7FE0)
                drawCircle(color.copy(alpha = 0.55f), radius, Offset(x + sway, petal * 1.7f * i + petal))
            }
        }
        val cell = size.width / 28f
        val base = size.height - cell * 2
        for (row in 0 until 2) {
            for (col in 0 until 28) {
                val color = if ((row + col) % 2 == 0) Color(0xFF2EA070) else Color(0xFF16191B)
                drawRect(color.copy(alpha = 0.55f), Offset(col * cell, base + row * cell), Size(cell, cell))
            }
        }
    }
}
