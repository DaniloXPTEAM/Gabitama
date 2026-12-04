package com.gabi.assistant.ui.theme

import android.content.Context
import android.graphics.Bitmap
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
 * Slayer: noite azulada, glicínias, o xadrez verde e preto e a Gabi com um vestido nesse xadrez.
 * Tudo desenhado aqui; nenhuma imagem do anime vai no aplicativo.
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
        current = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, PADRAO) ?: PADRAO
    }

    fun set(context: Context, id: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, id).apply()
        current = id
    }

    /** Só as poses em pé têm o vestido vermelho inteiro à vista; nas outras o filtro pegaria o cabelo. */
    fun wears(path: String) = hunter && (path.startsWith("avatar/") || path.endsWith("gabi-idle.png"))

    /** Pinta o vestido vermelho (o maior pedaço vermelho contínuo) com o xadrez verde e preto. */
    fun dress(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val red = BooleanArray(w * h)
        for (i in (h * 36 / 100) * w until w * h) {
            val c = px[i]
            val r = c shr 16 and 255
            red[i] = c ushr 24 > 200 && r > 70 && (c shr 8 and 255) * 100 < r * 28 && (c and 255) * 100 < r * 22
        }
        var best = IntArray(0)
        val stack = IntArray(w * h)
        val group = IntArray(w * h)
        for (start in red.indices) {
            if (!red[start]) continue
            var top = 0
            var size = 0
            red[start] = false
            stack[top++] = start
            while (top > 0) {
                val i = stack[--top]
                group[size++] = i
                val x = i % w
                if (x > 0 && red[i - 1]) { red[i - 1] = false; stack[top++] = i - 1 }
                if (x < w - 1 && red[i + 1]) { red[i + 1] = false; stack[top++] = i + 1 }
                if (i >= w && red[i - w]) { red[i - w] = false; stack[top++] = i - w }
                if (i < w * h - w && red[i + w]) { red[i + w] = false; stack[top++] = i + w }
            }
            if (size > best.size) best = group.copyOf(size)
        }
        if (best.size * 100 < w * h) return source
        val cell = (h / 40).coerceAtLeast(2)
        for (i in best) {
            val c = px[i]
            val light = c shr 16 and 255
            val green = ((i % w) / cell + (i / w) / cell) % 2 == 0
            fun shade(v: Int) = (v * light / 190).coerceAtMost(255)
            val r = shade(if (green) 46 else 30)
            val g = shade(if (green) 160 else 34)
            val b = shade(if (green) 112 else 36)
            px[i] = (c and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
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
