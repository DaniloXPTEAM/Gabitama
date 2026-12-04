package com.gabi.assistant.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gabi.assistant.ui.theme.*
import com.openminis.app.R

/** Avatar da tela principal. A Gabi é o padrão; os outros são opção de quem usa. */
object GabiAvatarChoice {
    private const val PREFS = "gabi_ui"
    private const val KEY = "avatar"
    const val GABI = "gabi"

    data class Opcao(val id: String, val nome: String, val imagem: Int?)

    val OPCOES = listOf(
        Opcao(GABI, "Gabi", null),
        Opcao("dragao", "Dragãozinho", R.drawable.nm_pet_dragon),
        Opcao("mariposa", "Mariposa do crepúsculo", R.drawable.nm_preset_dusk_moth),
        Opcao("musgo", "Mensageiro de musgo", R.drawable.nm_preset_moss_courier),
        Opcao("mares", "Inventor das marés", R.drawable.nm_preset_tide_tinker),
        Opcao("bolota", "Bolota de cobre", R.drawable.nm_preset_copper_acorn),
    )

    fun current(context: Context): Opcao {
        val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, GABI)
        return OPCOES.firstOrNull { it.id == id } ?: OPCOES.first()
    }

    fun set(context: Context, id: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, id).apply()
    }
}

/** Abre uma tela de configuração do TAMA V2, que continua por trás. */
private fun abrir(context: Context, pagina: String) {
    com.gabi.assistant.computer.GabiShell.page = null
    com.gabi.assistant.computer.GabiShell.fromDesk = false
    runCatching {
        io.github.nanomuse.ui.onboarding.FirstRunSetup.markDone(context)
        io.github.nanomuse.ui.onboarding.FirstRunSetup.markSourceChosen(context)
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("minis://settings/$pagina"))
                .setClass(context, com.openminis.app.MainActivity::class.java)
        )
    }
}

private val ITENS = listOf(
    "Como ela é" to listOf(
        Triple("Alma (Soul)", "Jeito e personalidade da Gabi", "soul"),
        Triple("Memória", "O que ela guarda de você", "memory"),
        Triple("Arquivos do sistema", "SOUL, USER, GLOBAL e os outros", "sysfiles"),
    ),
    "O que ela faz" to listOf(
        Triple("Rotinas e metas", "O que ela faz por conta própria", "routines"),
        Triple("Habilidades", "Ensinar coisas novas", "skills"),
        Triple("Mãos", "Usar o celular por você", "hands"),
    ),
    "Computadores" to listOf(
        Triple("Computadores", "Máquinas ligadas", "computers"),
        Triple("Variáveis de ambiente", "Para o computador dela", "environments"),
    ),
    "Aparência" to listOf(
        Triple("Tema claro ou escuro", "Cores e jeito das telas", "appearance"),
    ),
    "Celular" to listOf(
        Triple("Permissões", "O que o aplicativo pode fazer", "permissions"),
        Triple("Segundo plano e notificações", "Para ela continuar trabalhando", "background"),
        Triple("Armazenamento", "Espaço usado", "storage"),
        Triple("Rede", "Proxy e conexões", "network"),
        Triple("Pasta compartilhada", "Arquivos que o celular e o computador enxergam", "shared"),
        Triple("Pastas externas", "Liberar uma pasta do celular para o computador", "mounts"),
    ),
    "Segurança e sobre" to listOf(
        Triple("Cópia e restauração", "Guardar e recuperar os dados", "backup"),
        Triple("Controle de dados", "O que fica guardado", "data"),
        Triple("Registros", "Para achar erros", "logs"),
        Triple("Sobre", "Versão e informações", "about"),
    ),
)

@Composable
fun AdvancedSettingsPage() {
    val context = LocalContext.current
    var avatar by remember { mutableStateOf(GabiAvatarChoice.current(context).id) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text(
            "Mais ajustes",
            style = MaterialTheme.typography.headlineMedium,
            color = CyanAccent,
            modifier = Modifier.padding(16.dp)
        )

        SettingsSection("Tema infantil") {
            listOf(
                com.gabi.assistant.ui.theme.GabiStyle.PADRAO to "Sem tema (visual de sempre)",
                com.gabi.assistant.ui.theme.GabiStyle.CACADORA to "1 · Caçadora (estilo Demon Slayer)",
            ).forEach { (id, nome) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(nome, color = TextPrimary, modifier = Modifier.weight(1f))
                    if (com.gabi.assistant.ui.theme.GabiStyle.current == id) {
                        Text("Em uso", color = SuccessGreen, style = MaterialTheme.typography.bodySmall)
                    } else {
                        TextButton(onClick = { com.gabi.assistant.ui.theme.GabiStyle.set(context, id) }) {
                            Text("Usar este", color = CyanAccent)
                        }
                    }
                }
            }
        }

        SettingsSection("Avatar") {
            GabiAvatarChoice.OPCOES.forEach { o ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (o.imagem != null) {
                        Image(painterResource(o.imagem), contentDescription = o.nome, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)))
                    } else {
                        com.gabi.assistant.ui.components.GabiAssetImage(fileName = "gabi-idle.png", modifier = Modifier.size(44.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(o.nome, color = TextPrimary, modifier = Modifier.weight(1f))
                    if (avatar == o.id) {
                        Text("Em uso", color = SuccessGreen, style = MaterialTheme.typography.bodySmall)
                    } else {
                        TextButton(onClick = { GabiAvatarChoice.set(context, o.id); avatar = o.id }) {
                            Text("Usar este", color = CyanAccent)
                        }
                    }
                }
            }
        }

        ITENS.forEach { (grupo, itens) ->
            SettingsSection(grupo) {
                itens.forEach { (titulo, descricao, pagina) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SurfaceMid)
                            .clickable { abrir(context, pagina) }.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(titulo, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            Text(descricao, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextSecondary)
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
