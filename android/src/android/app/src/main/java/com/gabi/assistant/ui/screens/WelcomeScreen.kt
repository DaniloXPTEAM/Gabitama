package com.gabi.assistant.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gabi.assistant.ui.components.GabiAssetImage
import com.gabi.assistant.ui.theme.*

/** Primeira abertura: a Gabi se apresenta e conta o que faz, antes das permissões. */
@Composable
fun WelcomeScreen(onContinue: () -> Unit) {
    Column(Modifier.fillMaxSize().background(DarkBg).safeDrawingPadding()) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(16.dp))
            GabiAssetImage(fileName = "gabi-idle.png", modifier = Modifier.size(240.dp))
            Spacer(Modifier.height(16.dp))
            Text(
                "Oi! Eu sou a Gabi",
                style = MaterialTheme.typography.headlineMedium,
                color = CyanAccent,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                "Sua assistente pessoal, em todos os seus dispositivos.",
                color = TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)
            )
            WelcomeItem(
                Icons.Default.Chat,
                "Conversa, imagens e vídeo",
                "Converso com você, crio imagens e vídeos e uso ferramentas, habilidades e memória, no seu celular."
            )
            WelcomeItem(
                Icons.Default.TouchApp,
                "Mãos: eu uso o seu celular",
                "Reservo o trem, peço a comida, procuro algo em um aplicativo. Você acompanha e pode parar a qualquer momento."
            )
            WelcomeItem(
                Icons.Default.Computer,
                "Alcance: seus computadores, daqui",
                "Com o programa de computador instalado num Mac, Windows ou Linux e a mesma conta nos dois, você me passa trabalho pelo celular."
            )
            Spacer(Modifier.height(8.dp))
        }
        Text(
            "Para eu responder, cadastre depois a sua chave de API em Ajustes, na parte de provedores.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)
        )
        Button(
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
        ) {
            Text("Continuar", color = DarkBg, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun WelcomeItem(icon: ImageVector, title: String, description: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(12.dp))
            .background(SurfaceDark).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontWeight = FontWeight.Medium)
            Text(description, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}
