package com.gabi.assistant.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.gabi.assistant.ui.components.JavisBottomBar
import com.gabi.assistant.ui.theme.*
import com.openminis.app.MinisApp
import com.openminis.app.data.model.ProviderCredential
import com.openminis.app.data.model.ProviderInstance
import com.openminis.app.data.model.VoiceProviderTemplate
import com.openminis.app.data.repository.ProviderRepository
import io.github.nanomuse.cloud.OwnKeyPresets
import io.github.nanomuse.cloud.ProviderCatalogue
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * Provedores da Gabi: a pessoa só escolhe o provedor e cola a chave. O cadastro, o cofre da
 * chave e a lista de modelos são os mesmos do TAMA V2 (ProviderRepository); aqui só muda a
 * aparência. Escolher qual modelo usar em cada pedido não é tarefa de quem usa.
 */

/** Gratuitos que o dono usa: aparecem primeiro. */
private val PRINCIPAIS = listOf("agnes", "openrouter", "groq", "gemini", "nvidia")

private fun repositorio(app: android.content.Context): ProviderRepository? =
    (app.applicationContext as? MinisApp)?.providerRepositoryOrNull

private fun modelosPreProntos(context: android.content.Context): List<VoiceProviderTemplate> {
    val catalogo = runCatching {
        ProviderCatalogue.load(context).map { OwnKeyPresets.template(it, mainland = false, chinese = false) }
    }.getOrDefault(emptyList())
    val todos = listOf(OwnKeyPresets.agnesPreset()) + catalogo.filter { it.id != OwnKeyPresets.AGNES && it.baseURL.isNotBlank() }
    return todos.distinctBy { it.id }
        .sortedBy { t -> PRINCIPAIS.indexOf(t.id).let { if (it < 0) PRINCIPAIS.size else it } }
}

private fun cadastrar(repo: ProviderRepository, t: VoiceProviderTemplate, chave: String): ProviderInstance? = runCatching {
    val instancia = ProviderInstance(
        id = UUID.randomUUID().toString(),
        label = t.name,
        providerType = t.providerType,
        credentialType = ProviderCredential.apiKey,
        customBaseURL = ai.tama.providers.ProviderEndpoints.storageBase(t.providerType, t.baseURL.trim(), t.appendV1),
        appendV1Suffix = t.appendV1,
    )
    instancia.takeIf { repo.addApiKeyInstanceChecked(it, chave.trim()) }
}.getOrNull()

/** Teste da chave, o mesmo do TAMA V2: só leitura, não gasta nada. */
private suspend fun testarChave(t: VoiceProviderTemplate, chave: String): String {
    val destino = ai.tama.providers.ProviderEndpoints.factoryBase(
        t.providerType,
        ai.tama.providers.ProviderEndpoints.storageBase(t.providerType, t.baseURL.trim(), t.appendV1),
        t.appendV1,
    )
    val plano = ai.tama.providers.KeyProbePlan.create(t.providerType, destino)
        ?: return "Este provedor não tem teste de chave. Salve e experimente."
    if (!ai.tama.providers.KeyProbePlan.validKey(chave) || !ai.tama.providers.KeyDestinationGuard.permits(chave, destino)) {
        return "Essa chave não parece ser deste provedor."
    }
    return when (runCatching { ai.tama.providers.KeyProbe.check(plano, chave).outcome }.getOrNull()) {
        ai.tama.providers.KeyProbePlan.Outcome.ACCEPTED -> "Chave aceita."
        ai.tama.providers.KeyProbePlan.Outcome.REJECTED -> "Chave recusada."
        ai.tama.providers.KeyProbePlan.Outcome.ZERO_SPEND -> "Chave aceita, com limite de gasto zero: só gratuitos."
        ai.tama.providers.KeyProbePlan.Outcome.NO_CREDIT -> "Chave aceita, sem crédito: modelos pagos vão cobrar ou falhar."
        ai.tama.providers.KeyProbePlan.Outcome.DENIED -> "O provedor negou o acesso desta chave."
        else -> "Não consegui testar agora."
    }
}

/** Quadro curto para os Ajustes: o que está em uso e um botão para ver mais. */
@Composable
fun ProvidersSummarySection(onVerMais: () -> Unit) {
    val repo = repositorio(LocalContext.current)
    SettingsSection("Provedores de inteligência") {
        if (repo == null) {
            Text("O app ainda está iniciando.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        } else {
            val config by repo.config.collectAsState()
            val ativos = config.instances.filter { it.isEnabled && !it.effectiveBaseURL.orEmpty().contains("nanomuse") }
            if (ativos.isEmpty()) {
                Text("Nenhum provedor cadastrado ainda.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            ativos.forEach { p ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(p.label, color = TextPrimary, modifier = Modifier.weight(1f))
                    Text("${repo.entriesFor(p.id).size} modelos", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onVerMais,
            colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = DarkBg),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Adicionar / ver mais", color = androidx.compose.ui.graphics.Color(0xFF2A1A08), fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
fun ProvidersScreen(navController: NavController) {
    val context = LocalContext.current
    val repo = repositorio(context)
    val disponiveis = remember { modelosPreProntos(context) }
    var verTodos by remember { mutableStateOf(false) }
    var escolhido by remember { mutableStateOf<VoiceProviderTemplate?>(null) }
    var remover by remember { mutableStateOf<ProviderInstance?>(null) }
    var trocarChave by remember { mutableStateOf<ProviderInstance?>(null) }
    var aviso by remember { mutableStateOf<String?>(null) }
    var local by remember { mutableStateOf(false) }
    var modelosDe by remember { mutableStateOf<ProviderInstance?>(null) }
    var buscando by remember { mutableStateOf(false) }
    var resultados by remember { mutableStateOf(mapOf<String, ai.tama.providers.GabiModelTest.Result>()) }
    var testando by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val escopo = rememberCoroutineScope()

    fun abrirModelos(p: ProviderInstance) {
        val r = repo ?: return
        modelosDe = p
        buscando = true
        resultados = emptyMap()
        testando?.cancel()
        testando = escopo.launch {
            runCatching { r.refreshModelsInBackground(p).join() }
            // O teste da chave: um pedido a cada modelo, com o resultado aparecendo na lista.
            withContext(Dispatchers.IO) {
                runCatching {
                    r.gabiTestModels(p.id) { id, res -> escopo.launch { resultados = resultados + (id to res) } }
                }
            }
            buscando = false
        }
    }

    Scaffold(bottomBar = { JavisBottomBar(navController) }, containerColor = DarkBg) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { navController.popBackStack() }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Voltar", tint = TextPrimary)
                }
                Text("Provedores", style = MaterialTheme.typography.headlineMedium, color = CyanAccent)
            }
            aviso?.let {
                Text(it, color = CyanAccent, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
            }
            if (repo == null) {
                Text("O app ainda está iniciando. Volte em instantes.", color = TextSecondary, modifier = Modifier.padding(16.dp))
                return@Column
            }
            val config by repo.config.collectAsState()

            SettingsSection("Em uso") {
                if (config.instances.isEmpty()) {
                    Text("Nenhum ainda. Escolha um abaixo.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
                config.instances.filter { !it.effectiveBaseURL.orEmpty().contains("nanomuse") }.forEach { p ->
                    val semChave = repo.loadApiKey(p.id).isNullOrBlank()
                    Row(
                        Modifier.fillMaxWidth().clickable { aviso = null; trocarChave = p }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(p.label, color = TextPrimary)
                            Text(
                                if (semChave) "Sem chave. Toque para colar." else "${repo.entriesFor(p.id).size} modelos · toque para trocar a chave",
                                color = if (semChave) CyanAccent else TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        IconButton(onClick = { remover = p }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remover ${p.label}", tint = TextSecondary)
                        }
                    }
                }
            }

            SettingsSection("Adicionar") {
                val lista = if (verTodos) disponiveis else disponiveis.filter { it.id in PRINCIPAIS }
                lista.forEach { t ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SurfaceMid)
                            .clickable { aviso = null; escolhido = t }.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(t.name, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            if (t.id !in PRINCIPAIS) {
                                Text("Pode cobrar na sua conta", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Icon(Icons.Default.Add, contentDescription = null, tint = CyanAccent)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SurfaceMid)
                        .clickable { aviso = null; local = true }.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Endereço local ou próprio", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text("FreeLLMAPI, roteadores", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.Default.Add, contentDescription = null, tint = CyanAccent)
                }
                TextButton(onClick = { verTodos = !verTodos }) {
                    Text(if (verTodos) "Ver menos" else "Explorar mais", color = CyanAccent)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    escolhido?.let { t ->
        var chave by remember(t.id) { mutableStateOf("") }
        var resultado by remember(t.id) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { escolhido = null },
            containerColor = SurfaceDark,
            title = { Text(t.name, color = CyanAccent) },
            text = {
                Column {
                OutlinedTextField(
                    value = chave,
                    onValueChange = { chave = it },
                    label = { Text("Chave deste provedor") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanAccent, unfocusedBorderColor = TextSecondary.copy(0.4f),
                        focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
                        focusedLabelColor = CyanAccent, unfocusedLabelColor = TextSecondary, cursorColor = CyanAccent
                    )
                )
                TextButton(enabled = chave.isNotBlank(), onClick = {
                    resultado = "Testando…"
                    escopo.launch { resultado = testarChave(t, chave.trim()) }
                }) { Text("Testar chave", color = CyanAccent) }
                resultado?.let { Text(it, color = TextSecondary, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(enabled = chave.isNotBlank() && repo != null, onClick = {
                    val novo = repo?.let { cadastrar(it, t, chave) }
                    aviso = if (novo != null) "${t.name} adicionado." else "Não consegui salvar ${t.name}. Confira a chave."
                    escolhido = null
                    novo?.let(::abrirModelos)
                }) { Text("Salvar", color = CyanAccent) }
            },
            dismissButton = { TextButton(onClick = { escolhido = null }) { Text("Cancelar", color = TextSecondary) } }
        )
    }

    if (local) {
        var nome by remember { mutableStateOf("") }
        var endereco by remember { mutableStateOf("") }
        var chave by remember { mutableStateOf("") }
        val cores = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = CyanAccent, unfocusedBorderColor = TextSecondary.copy(0.4f),
            focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
            focusedLabelColor = CyanAccent, unfocusedLabelColor = TextSecondary, cursorColor = CyanAccent
        )
        AlertDialog(
            onDismissRequest = { local = false },
            containerColor = SurfaceDark,
            title = { Text("Endereço local ou próprio", color = CyanAccent) },
            text = {
                Column {
                    OutlinedTextField(nome, { nome = it }, label = { Text("Nome") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(), colors = cores)
                    OutlinedTextField(endereco, { endereco = it }, label = { Text("Endereço (http://...)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(), colors = cores)
                    OutlinedTextField(chave, { chave = it }, label = { Text("Chave, se pedir") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), colors = cores)
                }
            },
            confirmButton = {
                TextButton(enabled = endereco.startsWith("http") && repo != null, onClick = {
                    val instancia = ProviderInstance(
                        id = UUID.randomUUID().toString(),
                        label = nome.ifBlank { "Local" },
                        providerType = com.openminis.app.data.model.ProviderType.openAI,
                        credentialType = ProviderCredential.apiKey,
                        customBaseURL = endereco.trim().trimEnd('/'),
                        appendV1Suffix = true,
                    )
                    // Sem chave, vai um marcador: o cadastro exige algum valor.
                    val ok = runCatching { repo?.addApiKeyInstanceChecked(instancia, chave.trim().ifBlank { "local" }) == true }
                        .getOrDefault(false)
                    aviso = if (ok) "${instancia.label} adicionado." else "Não consegui salvar este endereço."
                    local = false
                    if (ok) abrirModelos(instancia)
                }) { Text("Salvar", color = CyanAccent) }
            },
            dismissButton = { TextButton(onClick = { local = false }) { Text("Cancelar", color = TextSecondary) } }
        )
    }

    trocarChave?.let { p ->
        var chave by remember(p.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { trocarChave = null },
            containerColor = SurfaceDark,
            title = { Text(p.label, color = CyanAccent) },
            text = {
                OutlinedTextField(
                    value = chave,
                    onValueChange = { chave = it },
                    label = { Text("Chave deste provedor") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanAccent, unfocusedBorderColor = TextSecondary.copy(0.4f),
                        focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
                        focusedLabelColor = CyanAccent, unfocusedLabelColor = TextSecondary, cursorColor = CyanAccent
                    )
                )
            },
            confirmButton = {
                TextButton(enabled = chave.isNotBlank() && repo != null, onClick = {
                    val ok = runCatching { repo?.saveApiKeyChecked(p.id, chave.trim()) == true }.getOrDefault(false)
                    if (ok) repo?.refreshModelsInBackground(p)
                    aviso = if (ok) "Chave de ${p.label} salva." else "Não consegui salvar a chave de ${p.label}."
                    trocarChave = null
                }) { Text("Salvar", color = CyanAccent) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { trocarChave = null; abrirModelos(p) }) { Text("Ver modelos", color = CyanAccent) }
                    TextButton(onClick = { trocarChave = null }) { Text("Cancelar", color = TextSecondary) }
                }
            }
        )
    }

    modelosDe?.takeIf { repo != null }?.let { p ->
        val r = repo!!
        val config by r.config.collectAsState()
        val modelos = config.modelEntries.filter { it.providerInstanceId == p.id }
        fun aplicar(soGratuitos: Boolean) {
            val achados = resultados
            modelosDe = null
            escopo.launch {
                // A gravação não pode ser na linha da tela.
                val sobraram = withContext(Dispatchers.IO) { runCatching { r.gabiApplyChoice(p.id, soGratuitos, achados) }.getOrDefault(0) }
                aviso = "${p.label}: $sobraram modelos em uso."
            }
        }
        AlertDialog(
            onDismissRequest = { modelosDe = null },
            containerColor = SurfaceDark,
            title = { Text("Modelos de ${p.label}", color = CyanAccent) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        if (buscando) "Testando a chave em cada modelo… ${resultados.size} de ${modelos.size}"
                        else "Teste terminado: ${resultados.count { it.value == ai.tama.providers.GabiModelTest.Result.WORKS }} funcionam, " +
                            "${resultados.count { it.value == ai.tama.providers.GabiModelTest.Result.CHARGES }} cobram, " +
                            "${resultados.count { it.value == ai.tama.providers.GabiModelTest.Result.BLOCKED }} não liberados.",
                        color = TextSecondary, style = MaterialTheme.typography.bodySmall
                    )
                    modelos.forEach { e ->
                        val res = resultados[e.baseModel.id]
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text(e.baseModel.id, color = TextPrimary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                (res?.rotulo ?: "") +
                                    if (res == ai.tama.providers.GabiModelTest.Result.BLOCKED) r.gabiListNote(p.id, e.baseModel.id) else "", color = if (res == ai.tama.providers.GabiModelTest.Result.WORKS) SuccessGreen else TextSecondary,
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = { TextButton(enabled = !buscando, onClick = { aplicar(true) }) { Text("Usar somente gratuitos", color = CyanAccent) } },
            dismissButton = { TextButton(enabled = !buscando, onClick = { aplicar(false) }) { Text("Usar tudo", color = TextSecondary) } }
        )
    }

    remover?.let { p ->
        AlertDialog(
            onDismissRequest = { remover = null },
            containerColor = SurfaceDark,
            title = { Text("Remover ${p.label}?", color = CyanAccent) },
            text = { Text("A chave deste provedor será apagada do aparelho.", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = { runCatching { repo?.removeInstance(p.id) }; remover = null }) {
                    Text("Remover", color = ErrorRed)
                }
            },
            dismissButton = { TextButton(onClick = { remover = null }) { Text("Cancelar", color = TextSecondary) } }
        )
    }
}
