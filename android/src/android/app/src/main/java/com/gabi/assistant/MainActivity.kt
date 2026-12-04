package com.gabi.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.gabi.assistant.ui.navigation.JavisNavGraph
import com.gabi.assistant.ui.theme.JavisTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    // Compose observa isso pra decidir se liga o modo de escuta contínua sozinho
    // assim que a tela sobe — ver comentário em handleVoiceTriggerIntent().
    private val autoStartListening = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        handleVoiceTriggerIntent(intent)

        // Quem chamou a Gabi pela voz quer falar logo: sem abertura.
        val opening = savedInstanceState == null && !autoStartListening.value &&
            com.gabi.assistant.ui.screens.Opening.take(this)

        // O pedido de avisos espera a abertura terminar.
        if (savedInstanceState == null && !opening) askForNotifications()

        setContent {
            JavisTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    var showOpening by remember { mutableStateOf(opening) }
                    Box {
                        JavisNavGraph(autoStartListening = autoStartListening)
                        if (showOpening) {
                            com.gabi.assistant.ui.screens.OpeningVideo(onClose = {
                                if (showOpening) {
                                    showOpening = false
                                    askForNotifications()
                                }
                            })
                        }
                    }
                }
            }
        }
    }

    /** Sem isto o Android 13+ não mostra o aviso de que o computador terminou. */
    private fun askForNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleVoiceTriggerIntent(intent)
    }

    /**
     * Disparado pelo widget de atalho da tela inicial (`GabiWidgetProvider`). Antes
     * chamava `JavisVoiceService`/`speechRecognizer` direto daqui — funcionava só às
     * vezes: se o app abria do zero (cold start), o resultado da fala podia chegar
     * ANTES do `ChatViewModel` existir e começar a observar `speechRecognizer.events`
     * (StateFlow só entrega o valor mais recente pra quem se inscreve depois — um
     * resultado que já passou se perde). Agora só marca a intenção aqui; quem liga o
     * modo contínuo de verdade é o `ChatViewModel`, através do mesmo caminho testado
     * do toque manual na Gabi — sem essa corrida.
     */
    private fun handleVoiceTriggerIntent(intent: Intent?) {
        if (intent?.action == ACTION_VOICE_TRIGGER) {
            autoStartListening.value = true
        }
    }

    companion object {
        const val ACTION_VOICE_TRIGGER = "com.gabi.assistant.ACTION_VOICE_TRIGGER"
    }
}
