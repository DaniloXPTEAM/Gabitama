package com.gabi.assistant.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

/** Abertura comercial: toca quando o aplicativo é aberto, com "Pular" e "Não mostrar mais". */
object Opening {
    private const val PREFS = "gabi_ui"
    private const val HIDDEN = "abertura_desligada"

    /** Uma vez por processo: voltar do computador ou da miniatura não repete. */
    private var shown = false

    fun take(context: Context): Boolean {
        if (shown) return false
        shown = true
        return !context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(HIDDEN, false)
    }

    fun neverAgain(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(HIDDEN, true).apply()
    }
}

@Composable
fun OpeningVideo(onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val close by rememberUpdatedState(onClose)
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri("asset:///abertura/abertura.mp4"))
            repeatMode = Player.REPEAT_MODE_OFF
            prepare()
        }
    }
    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) close()
            }
            override fun onPlayerError(error: PlaybackException) { close() }
        }
        val observer = LifecycleEventObserver { _, _ ->
            player.playWhenReady = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        player.addListener(listener)
        lifecycle.addObserver(observer)
        player.playWhenReady = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        onDispose {
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.release()
        }
    }
    BackHandler { close() }
    // O clickable vazio impede que toques passem para a tela que está por baixo.
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(interactionSource = null, indication = null) {}) {
        AndroidView(modifier = Modifier.fillMaxSize(), factory = {
            PlayerView(it).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                this.player = player
            }
        })
        OpeningButton("Pular", Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(16.dp)) { close() }
        Column(
            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Sombra: o fim do vídeo é uma luz clara e o nome precisa continuar legível.
            Text(
                "Gabi",
                color = Color.White,
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.8f), blurRadius = 24f))
            )
            Spacer(Modifier.height(12.dp))
            OpeningButton("Não mostrar mais", Modifier) {
                Opening.neverAgain(context)
                close()
            }
        }
    }
}

@Composable
private fun OpeningButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    Text(
        label,
        color = Color.White,
        fontSize = 15.sp,
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp)
    )
}
