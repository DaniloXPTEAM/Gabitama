@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.gabi.assistant.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.gabi.assistant.ui.components.JavisBottomBar
import com.gabi.assistant.ui.navigation.Screen
import com.gabi.assistant.ui.theme.*
import com.gabi.assistant.ui.viewmodel.SettingsUiState
import com.gabi.assistant.ui.viewmodel.SettingsViewModel
import com.gabi.assistant.voice.ElevenLabsTts

@Composable
fun SettingsScreen(
    navController: NavController,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val saved by viewModel.savedMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var localState by remember(state) { mutableStateOf(state) }

    Scaffold(
        bottomBar = { JavisBottomBar(navController) },
        containerColor = DarkBg,
        snackbarHost = {
            saved?.let { msg ->
                Snackbar(
                    action = { TextButton(onClick = viewModel::dismissSaved) { Text("OK", color = CyanAccent) } },
                    containerColor = SurfaceMid
                ) { Text(msg, color = TextPrimary) }
            }
        }
    ) { padding ->
        val paginas = androidx.compose.foundation.pager.rememberPagerState { 2 }
        Column(Modifier.fillMaxSize().padding(padding)) {
        androidx.compose.foundation.pager.HorizontalPager(
            state = paginas,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { pagina ->
        if (pagina == 1) AdvancedSettingsPage() else
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                "Ajustes",
                style = MaterialTheme.typography.headlineMedium,
                color = CyanAccent,
                modifier = Modifier.padding(16.dp)
            )

            // ── IA ────────────────────────────────────────────────────────
            // A IA/voz primária da Gabi é o Gemini Live — o OpenRouter aqui é só a
            // rede de segurança em texto, usada quando o Gemini Live não está
            // disponível (sem internet, sem chave, fora do ar). Groq e DeepSeek
            // foram removidos (17/11/2026) — o OpenRouter sozinho já dá acesso a
            // muito mais modelos com uma chave só.
            Text(
                "Arraste para o lado para ver mais ajustes.",
                color = TextSecondary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            ProvidersSummarySection(onVerMais = { navController.navigate(Screen.Providers.route) })

            SettingsSection("IA de reserva (OpenRouter)") {
                Text(
                    "Usada só quando a Gabi não consegue falar com o Gemini Live. " +
                        "Opcional — sem chave própria, ela usa a chave nativa do app.",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                ApiKeyField(
                    label = "Chave da API OpenRouter",
                    value = localState.openRouterApiKey,
                    hint = "sk-or-…  (openrouter.ai/keys)",
                    onChange = { localState = localState.copy(openRouterApiKey = it) }
                )
                Spacer(Modifier.height(8.dp))
                ApiKeyField(
                    label = "Chave da API Anthropic (Claude)",
                    value = localState.anthropicApiKey,
                    hint = "sk-ant-…  (opcional — para 'falar com o Claude')",
                    onChange = { localState = localState.copy(anthropicApiKey = it) }
                )
            }

            // ── Spotify ──────────────────────────────────────────────────
            SettingsSection("Spotify") {
                Text(
                    "Opcional — sem isso, \"toca uma música\" só abre a busca no Spotify " +
                        "(você escolhe e toca manualmente). Com um Client ID/Secret grátis, " +
                        "a Gabi acha e já abre a faixa certa direto.",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                ApiKeyField(
                    label = "Spotify Client ID",
                    value = localState.spotifyClientId,
                    hint = "Crie um app grátis em developer.spotify.com/dashboard",
                    onChange = { localState = localState.copy(spotifyClientId = it) }
                )
                Spacer(Modifier.height(8.dp))
                ApiKeyField(
                    label = "Spotify Client Secret",
                    value = localState.spotifyClientSecret,
                    hint = "Também fica na página do app criado",
                    onChange = { localState = localState.copy(spotifyClientSecret = it) }
                )
            }

            // ── Voz ───────────────────────────────────────────────────────
            SettingsSection("Voz") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Usar voz IA da ElevenLabs", Modifier.weight(1f), color = TextPrimary)
                    Switch(
                        checked = localState.useElevenLabs,
                        onCheckedChange = { localState = localState.copy(useElevenLabs = it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = CyanAccent, checkedTrackColor = CyanAccent.copy(0.3f))
                    )
                }
                if (localState.useElevenLabs) {
                    Spacer(Modifier.height(8.dp))
                    ApiKeyField(
                        label = "Chave da API ElevenLabs",
                        value = localState.elevenLabsApiKey,
                        hint = "Plano grátis em elevenlabs.io",
                        onChange = { localState = localState.copy(elevenLabsApiKey = it) }
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("ID da voz", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                    Text("Padrão: Roberta — voz feminina pt-BR (conversacional)",
                        color = TextSecondary.copy(0.6f), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = localState.elevenLabsVoiceId,
                        onValueChange = { localState = localState.copy(elevenLabsVoiceId = it) },
                        placeholder = { Text(ElevenLabsTts.DEFAULT_VOICE_ID, color = TextSecondary) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors(),
                        shape = RoundedCornerShape(12.dp)
                    )
                } else {
                    Spacer(Modifier.height(12.dp))
                    Text("Velocidade: ${"%.1f".format(localState.speechRate)}x", color = TextPrimary)
                    Slider(
                        value = localState.speechRate,
                        onValueChange = { localState = localState.copy(speechRate = it) },
                        valueRange = 0.5f..2.0f,
                        colors = SliderDefaults.colors(thumbColor = CyanAccent, activeTrackColor = CyanAccent)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Tom: ${"%.2f".format(localState.ttsPitch)}", color = TextPrimary)
                    Slider(
                        value = localState.ttsPitch,
                        onValueChange = { localState = localState.copy(ttsPitch = it) },
                        valueRange = 0.5f..1.5f,
                        colors = SliderDefaults.colors(thumbColor = CyanAccent, activeTrackColor = CyanAccent)
                    )
                }
            }

            // ── Permissões ────────────────────────────────────────────────
            SettingsSection("Permissões do sistema") {
                PermissionButton(
                    label = "Acesso a notificações",
                    description = "Permitir que a Gabi leia notificações de todos os apps",
                    onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                )
                Spacer(Modifier.height(8.dp))
                PermissionButton(
                    label = "Serviço de acessibilidade",
                    description = "Ativar atalho global + automação de apps",
                    onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                )
                Spacer(Modifier.height(8.dp))
                PermissionButton(
                    label = "Revisar todas as permissões",
                    description = "Microfone, contatos, Bluetooth, agenda etc. — a mesma tela da primeira abertura",
                    onClick = { navController.navigate(Screen.Permissions.route) }
                )
            }

            // ── Recursos ──────────────────────────────────────────────────
            SettingsSection("Recursos") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Notificações", color = TextPrimary)
                        Text("Salvar notificações na Gabi", color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = localState.notificationsEnabled,
                        onCheckedChange = { localState = localState.copy(notificationsEnabled = it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = CyanAccent, checkedTrackColor = CyanAccent.copy(0.3f))
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Avisos proativos", color = TextPrimary)
                        Text("A Gabi avisa sozinha quando chega WhatsApp ou email novo, e pergunta se quer que ela leia", color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = localState.proactiveNotifications,
                        onCheckedChange = { localState = localState.copy(proactiveNotifications = it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = CyanAccent, checkedTrackColor = CyanAccent.copy(0.3f))
                    )
                }
            }

            // ── Arquivos ──────────────────────────────────────────────────
            SettingsSection("Arquivos") {
                PermissionButton(
                    label = "Gerenciar arquivos",
                    description = "Navegar, abrir, renomear e apagar arquivos de uma pasta escolhida",
                    onClick = { navController.navigate(Screen.Files.route) }
                )
            }

            // ── Dados ─────────────────────────────────────────────────────
            SettingsSection("Dados") {
                OutlinedButton(
                    onClick = viewModel::clearMemory,
                    border = BorderStroke(1.dp, ErrorRed.copy(0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.DeleteSweep, null, tint = ErrorRed)
                    Spacer(Modifier.width(8.dp))
                    Text("Limpar memória", color = ErrorRed)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = viewModel::clearHistory,
                    border = BorderStroke(1.dp, ErrorRed.copy(0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.History, null, tint = ErrorRed)
                    Spacer(Modifier.width(8.dp))
                    Text("Limpar histórico de conversas", color = ErrorRed)
                }
            }

            // ── Salvar ────────────────────────────────────────────────────
            Button(
                onClick = { viewModel.save(localState) },
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
            ) {
                Icon(Icons.Default.Save, null, tint = DarkBg)
                Spacer(Modifier.width(8.dp))
                Text("Salvar ajustes", color = DarkBg, fontWeight = FontWeight.Bold)
            }

            // Resolve a confusão real de testar um APK antigo achando que era o mais
            // novo (vários "app-debug.apk" com o mesmo nome baixados ao longo do dia) —
            // dá pra conferir aqui, sem precisar perguntar, qual build está instalado.
            Text(
                "Build: ${com.openminis.app.BuildConfig.BUILD_TIME}",
                color = TextSecondary.copy(0.5f),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            Spacer(Modifier.height(16.dp))
        }
        }
        // Para ninguém deixar de achar a segunda página.
        Text(
            if (paginas.currentPage == 0) "Página 1 de 2  ●○   Deslize para o lado para ver mais  ›"
            else "‹  Página 2 de 2  ○●",
            color = CyanAccent, style = MaterialTheme.typography.bodySmall,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
        }
    }
}

@Composable
fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceDark)
            .padding(16.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = CyanAccent.copy(0.8f),
            fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        content()
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
fun ApiKeyField(label: String, value: String, hint: String, onChange: (String) -> Unit) {
    var visible by remember { mutableStateOf(false) }
    Text(label, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
    Spacer(Modifier.height(4.dp))
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(hint, color = TextSecondary.copy(0.5f), style = MaterialTheme.typography.bodySmall) },
        modifier = Modifier.fillMaxWidth(),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    null, tint = TextSecondary
                )
            }
        },
        colors = fieldColors(),
        shape = RoundedCornerShape(12.dp),
        singleLine = true
    )
}

@Composable
fun PermissionButton(label: String, description: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceMid)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = TextPrimary, fontWeight = FontWeight.Medium)
            Text(description, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.Default.OpenInNew, null, tint = CyanAccent.copy(0.6f), modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CyanAccent.copy(0.5f),
    unfocusedBorderColor = TextSecondary.copy(0.2f),
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = CyanAccent
)
