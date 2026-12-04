package com.gabi.assistant.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.gabi.assistant.computer.GabiComputer
import com.gabi.assistant.computer.GabiShell
import com.gabi.assistant.ui.theme.*
import com.openminis.app.ui.navigation.Routes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private class App(val name: String, val icon: ImageVector, val open: () -> Unit)

/** O computador da Gabi, em jeito de tablet: o que ela está fazendo e os programas dele. */
@Composable
fun ComputerScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tasks by GabiComputer.tasks.collectAsState()
    val status by produceState("", tasks) {
        while (true) {
            value = GabiComputer.status(context)
            delay(3_000L)
        }
    }

    /** Telas que precisam da conversa em que ela está trabalhando. */
    fun inWork(route: (String) -> String) {
        scope.launch {
            val session = runCatching { GabiComputer.sessionId(context.applicationContext) }.getOrNull() ?: return@launch
            GabiShell.openComputer(context, route(session))
        }
    }

    val apps = listOf(
        App("Trabalho", Icons.Filled.Forum) { GabiComputer.open(context) },
        App("Terminal", Icons.Filled.Terminal) { inWork { Routes.terminal(sessionId = it) } },
        App("Arquivos", Icons.Filled.Folder) { inWork { Routes.chatFiles(it) } },
        App("Pastas", Icons.Filled.FolderShared) { GabiShell.openComputer(context, Routes.SHARED_FOLDERS) },
        App("Programação", Icons.Filled.Code) { GabiShell.openComputer(context, io.github.nanomuse.ui.coding.ROUTE_CODING) },
        App("Conectores", Icons.Filled.Extension) {
            GabiShell.openComputer(context, io.github.nanomuse.ui.connectors.ROUTE_CONNECTORS)
        },
        App("MCP", Icons.Filled.Hub) { GabiShell.openComputer(context, Routes.MCP) },
        App("Ajustes do computador", Icons.Filled.Settings) { GabiShell.openComputer(context, Routes.SETTINGS) },
    )

    Column(Modifier.fillMaxSize().background(DarkBg).statusBarsPadding().navigationBarsPadding().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Voltar para a Gabi", tint = TextPrimary)
            }
            Text("Computador da Gabi", color = CyanAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        // A moldura do tablet.
        Column(
            Modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)).background(SurfaceDark)
                .border(BorderStroke(6.dp, SurfaceMid), RoundedCornerShape(28.dp))
                .padding(18.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SurfaceMid).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("O que ela está fazendo", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Text(
                    status.replace(Regex("[*`#]+"), "").replace(Regex("\\s+"), " ").trim(),
                    color = TextSecondary, fontSize = 13.sp, maxLines = 5,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                if (tasks.isNotEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth(), color = CyanAccent)
            }
            apps.chunked(3).forEach { line ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    line.forEach { app ->
                        Column(
                            Modifier.weight(1f).clickable(onClick = app.open).padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier.size(60.dp).clip(RoundedCornerShape(16.dp)).background(SurfaceMid),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(app.icon, contentDescription = app.name, tint = CyanAccent, modifier = Modifier.size(30.dp))
                            }
                            Text(app.name, color = TextPrimary, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                    repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
