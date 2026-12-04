package com.gabi.assistant.computer

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gabi.assistant.ui.theme.CyanAccent
import com.gabi.assistant.ui.theme.SurfaceMid
import com.gabi.assistant.ui.theme.TextPrimary
import com.openminis.app.BuildConfig
import com.openminis.app.ui.navigation.Routes
import io.github.nanomuse.ui.home.HomeTab

/**
 * Diz à pessoa onde ela está. As telas do Tama V2 servem a dois lugares: o computador da Gabi
 * (conversa de trabalho, terminal, arquivos, ajustes) e páginas que são dela (Metas, Ideias, Feed,
 * Biblioteca). A faixa no topo nomeia o lugar e traz o caminho de volta.
 */
object GabiShell {
    val enabled = BuildConfig.APPLICATION_ID == "com.novoagentehb.app.debug"

    /** Página da Gabi aberta; null = a pessoa está no computador. */
    var page by mutableStateOf<HomeTab?>(null)

    /** Tela que o computador deve mostrar assim que estiver na frente. */
    var route by mutableStateOf<String?>(null)

    /** Programa aberto pela tela do computador: ao fechar, volta para ela. */
    var fromDesk = false
    var leftHome = false

    fun openComputer(context: Context, to: String) {
        page = null
        fromDesk = to != Routes.SESSION_LIST
        leftHome = false
        route = to
        show(context)
    }

    fun openPage(context: Context, tab: HomeTab) {
        page = tab
        fromDesk = false
        route = Routes.SESSION_LIST
        show(context)
    }

    private fun show(context: Context) {
        runCatching {
            io.github.nanomuse.ui.onboarding.FirstRunSetup.markDone(context)
            io.github.nanomuse.ui.onboarding.FirstRunSetup.markSourceChosen(context)
            context.startActivity(Intent(context, com.openminis.app.MainActivity::class.java))
        }
    }

    /** A pessoa pediu para voltar à Gabi: a tela inicial dela. */
    var goHome by mutableStateOf(false)

    fun backToGabi(context: Context) {
        goHome = true
        fromDesk = false
        showGabi(context)
    }

    /** Traz a Gabi para a frente na tela em que ela estava. */
    fun showGabi(context: Context) {
        context.startActivity(
            Intent(context, com.gabi.assistant.MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
    }
}

/** Telas que são dela, e não do computador: alma, memória, habilidades, rotinas e ajustes do app. */
private val HERS = listOf(
    "soul", "memory", "skill", "minis_skills", "scheduled", "appearance", "permissions",
    "system_permissions", "background", "about", "backup", "restore", "logs",
    "nanomuse/system_files", "nanomuse/memory_import", "nanomuse/hands", "nanomuse/profile",
)

/** [route] é a rota da tela aberta no momento. */
@Composable
fun GabiPlaceBar(route: String?) {
    val context = LocalContext.current
    LaunchedEffect(route) {
        if (route == null || !GabiShell.fromDesk) return@LaunchedEffect
        if (route != Routes.SESSION_LIST) GabiShell.leftHome = true
        else if (GabiShell.leftHome && GabiShell.route == null) {
            GabiShell.fromDesk = false
            GabiShell.showGabi(context)
        }
    }
    val home = route == null || route == Routes.SESSION_LIST
    val page = GabiShell.page.takeIf { home }
    val hers = route != null && HERS.any { route.startsWith(it) }
    val title = when {
        page == HomeTab.GOALS -> "Metas da Gabi"
        page == HomeTab.IDEAS -> "Ideias da Gabi"
        page == HomeTab.FEED -> "Feed da Gabi"
        page == HomeTab.LIBRARY -> "Biblioteca da Gabi"
        hers -> "Ajustes da Gabi"
        else -> "Computador da Gabi"
    }
    Row(
        Modifier.fillMaxWidth().background(SurfaceMid).statusBarsPadding().padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (title == "Computador da Gabi") {
            Icon(Icons.Filled.Computer, contentDescription = null, tint = CyanAccent, modifier = Modifier.padding(end = 8.dp))
        }
        Text(title, color = TextPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        TextButton(onClick = { GabiShell.backToGabi(context) }) { Text("Voltar para a Gabi", color = CyanAccent) }
    }
}
