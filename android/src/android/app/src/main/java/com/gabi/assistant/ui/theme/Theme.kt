package com.gabi.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Paleta "Céu de Outono" — dourado/teal sobre azul-noite, em torno da
// personagem real da Gabi (ver mockup aprovado). Nomes antigos (Cyan/Orange/
// Blue) mantidos porque são referenciados em vários arquivos — só os valores
// mudaram, pra não precisar renomear em todo o app.
val CyanAccent: Color get() = Color(if (GabiStyle.hunter) 0xFF7FD9AE else 0xFFFFCF8C)
val OrangeAccent: Color get() = Color(if (GabiStyle.hunter) 0xFFE5646B else 0xFFD9A35C)
val BlueAccent: Color get() = Color(if (GabiStyle.hunter) 0xFFB99BE8 else 0xFF5FB8AC)
val DarkBg: Color get() = Color(if (GabiStyle.hunter) 0xFF100E22 else 0xFF120F11)
val SurfaceDark: Color get() = Color(if (GabiStyle.hunter) 0xFF1A1733 else 0xFF1B1618)
val SurfaceMid: Color get() = Color(if (GabiStyle.hunter) 0xFF272248 else 0xFF261F20)
val TextPrimary = Color(0xFFF5F1ED)
val TextSecondary = Color(0xFFB5A9A5)
val ErrorRed = Color(0xFFFF4D6A)
val SuccessGreen = Color(0xFF00E5B0)
/** Verde de marca do Spotify — usado só na caixinha de som reativa do Quarto da Gabi,
 *  pra ficar claramente reconhecível como "isso é o Spotify tocando" à primeira vista. */
val SpotifyGreen = Color(0xFF1ED760)

private fun javisColorScheme() = darkColorScheme(
    primary = CyanAccent,
    secondary = BlueAccent,
    tertiary = SuccessGreen,
    background = DarkBg,
    surface = SurfaceDark,
    surfaceVariant = SurfaceMid,
    onPrimary = DarkBg,
    onSecondary = TextPrimary,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary,
    error = ErrorRed
)

@Composable
fun JavisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = javisColorScheme(),
        typography = JavisTypography,
        content = content
    )
}
