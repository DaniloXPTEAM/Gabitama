package com.gabi.assistant.computer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gabi.assistant.ui.theme.CyanAccent
import com.gabi.assistant.ui.theme.SurfaceMid
import com.gabi.assistant.ui.theme.TextPrimary

/** A linha que conta o que ela está fazendo no computador; só aparece enquanto há tarefa. */
@Composable
fun GabiComputerBar() {
    val tasks by GabiComputer.tasks.collectAsState()
    val context = LocalContext.current
    val current = tasks.firstOrNull() ?: return
    Row(
        Modifier.fillMaxWidth().background(SurfaceMid).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "No computador: $current", color = TextPrimary, style = MaterialTheme.typography.bodySmall,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { GabiComputer.open(context) }) { Text("Abrir", color = CyanAccent) }
    }
}
