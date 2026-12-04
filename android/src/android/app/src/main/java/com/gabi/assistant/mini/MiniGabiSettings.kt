package com.gabi.assistant.mini

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.gabi.assistant.accessibility.JavisAccessibilityService
import com.gabi.assistant.ui.theme.CyanAccent
import com.gabi.assistant.ui.theme.TextPrimary
import com.gabi.assistant.ui.theme.TextSecondary

/** Ligar a miniatura e escolher o tamanho. */
@Composable
fun MiniGabiSettings() {
    val context = LocalContext.current
    var on by remember { mutableStateOf(MiniGabi.enabled(context)) }
    var size by remember { mutableFloatStateOf(MiniGabi.size(context).toFloat()) }
    val accessibility by JavisAccessibilityService.isEnabled.collectAsState()

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Gabi passeando no celular", color = TextPrimary)
                Text(
                    "Em miniatura, por cima dos outros aplicativos. Toque nela para abrir, arraste para mudar de lugar.",
                    color = TextSecondary, style = MaterialTheme.typography.bodySmall,
                )
            }
            Switch(
                checked = on,
                onCheckedChange = { on = it; MiniGabi.setEnabled(context, it) },
                colors = SwitchDefaults.colors(checkedThumbColor = CyanAccent, checkedTrackColor = CyanAccent.copy(0.3f)),
            )
        }
        if (on) {
            if (!accessibility) {
                Text(
                    "Para ela aparecer, ligue o serviço \"Gabi HB V4 - voz e celular\" na acessibilidade.",
                    color = TextSecondary, style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                    Text("Abrir acessibilidade", color = CyanAccent)
                }
            }
            Text("Tamanho", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            Slider(
                value = size,
                onValueChange = { size = it },
                onValueChangeFinished = { MiniGabi.setSize(context, size.toInt()) },
                valueRange = MiniGabi.SIZE_MIN.toFloat()..MiniGabi.SIZE_MAX.toFloat(),
                colors = SliderDefaults.colors(thumbColor = CyanAccent, activeTrackColor = CyanAccent),
            )
        }
    }
}
