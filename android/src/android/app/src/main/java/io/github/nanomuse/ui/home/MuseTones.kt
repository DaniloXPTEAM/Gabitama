package io.github.nanomuse.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.openminis.app.ui.theme.ChatColors

/** The TAMA home shell's warm surfaces, following the app's own theme override. */
object MuseTones {
    val isDark: Boolean
        @Composable @ReadOnlyComposable get() = ChatColors.isDark

    /** Cards, pills, round buttons, sheets and the drawer. */
    val surface: Color
        @Composable @ReadOnlyComposable get() = if (isDark) Color(0xFF1B1618) else Color(0xFFFFFDFC)

    /** A selected row, the active segment and the disc under the face. */
    val fill: Color
        @Composable @ReadOnlyComposable get() = if (isDark) Color(0xFF2E2425) else Color(0xFFF4E2E4)

    val bubble: Color
        @Composable @ReadOnlyComposable get() = if (isDark) Color(0xFF261F20) else Color(0xFFF4E2E4)

    val disc: Color
        @Composable @ReadOnlyComposable get() = if (isDark) Color(0xFF3A2D22) else Color(0xFFF9D9DE)

    val hairline: Color
        @Composable @ReadOnlyComposable get() = if (isDark) Color(0xFF3E302E) else Color(0xFFE7D3D2)

    val canvas: Color
        @Composable @ReadOnlyComposable get() = if (isDark) Color(0xFF120F11) else Color(0xFFFBF5F4)

    /** Filled actions use white text. Accent is for text/icons directly on a themed surface. */
    val action: Color = Color(0xFF8E4A4A)
    val accent: Color
        @Composable @ReadOnlyComposable get() = if (isDark) Color(0xFFFFCF8C) else action
}
