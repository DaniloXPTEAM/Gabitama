package com.novoagentehb.app.ui.home

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.novoagentehb.app.agent.models.ProviderFailure
import com.novoagentehb.app.agent.orchestrator.TaskStatus
import com.novoagentehb.app.app.navigation.Screen
import com.novoagentehb.app.design.ActiveExecutionBanner
import com.novoagentehb.app.design.ConfirmActionBar
import com.novoagentehb.app.design.GabiAtmosphericBackdrop
import com.novoagentehb.app.design.GabiBottomBar
import com.novoagentehb.app.design.GabiCircleActionButton
import com.novoagentehb.app.design.GabiFeaturedSurface
import com.novoagentehb.app.design.GabiTokens
import com.novoagentehb.app.design.GlassInfoCard
import com.novoagentehb.app.design.ProviderFailureCard
import com.novoagentehb.app.design.ProviderFailureDetailDialog
import com.novoagentehb.app.gabi.GabiAssetImage
import com.novoagentehb.app.gabi.HBActivity
import com.novoagentehb.app.gabi.HBCharacterStage
import com.novoagentehb.app.gabi.HBMotionTruth
import com.novoagentehb.app.gabi.HBStageCharacter
import com.novoagentehb.app.gabi.HBVisualSource
import com.novoagentehb.app.gabi.LiveSessionState
import com.novoagentehb.app.gabi.rememberReduceMotionEnabled

@Composable
fun HomeScreen(
    navController: NavController,
    autoStartListening: MutableState<Boolean>? = null,
    onOpenTama: (() -> Unit)? = null,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val hbState by viewModel.hbState.collectAsState()
    val turnState by viewModel.turnState.collectAsState()
    val voiceState by viewModel.voiceState.collectAsState()
    val weather by viewModel.weather.collectAsState()
    val recent by viewModel.recentMessages.collectAsState()
    val spotifyPlaying by viewModel.spotifyPlaying.collectAsState()
    val activeGoalsCount by viewModel.activeGoalsCount.collectAsState()
    val unreadFeedCount by viewModel.unreadFeedCount.collectAsState()
    val voiceError by viewModel.voiceError.collectAsState()

    var quickPrompt by remember { mutableStateOf("") }
    var detailFailure by remember { mutableStateOf<ProviderFailure?>(null) }
    var pendingLiveAfterPermission by remember { mutableStateOf(false) }

    val audioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val liveWasPending = pendingLiveAfterPermission
        pendingLiveAfterPermission = false
        when (com.novoagentehb.app.ui.live.LiveMicPermissionPolicy.onPermissionResult(granted, liveWasPending)) {
            com.novoagentehb.app.ui.live.LiveMicPermissionPolicy.Action.START_LIVE -> viewModel.onLiveTap(true)
            com.novoagentehb.app.ui.live.LiveMicPermissionPolicy.Action.REPORT_DENIED -> viewModel.reportLiveMicrophoneDenied()
            com.novoagentehb.app.ui.live.LiveMicPermissionPolicy.Action.IGNORE ->
                if (granted) viewModel.onMicTap(true)
            com.novoagentehb.app.ui.live.LiveMicPermissionPolicy.Action.REQUEST_PERMISSION -> Unit
        }
    }

    val triggerMic = autoStartListening?.value == true
    LaunchedEffect(triggerMic) {
        if (triggerMic) {
            autoStartListening?.value = false
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            if (granted) viewModel.onMicTap(true) else audioLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val processing = turnState.status == TaskStatus.PLANNING ||
        turnState.status == TaskStatus.EXECUTING ||
        turnState.status == TaskStatus.VERIFYING

    // Sincronizado com HBCharacterController: mantém estritamente a fase selecionada
    // (`FullSceneStageVideo` em medalhão circular p/ idade1/idade2) ou `avatar/idle` transparente em repouso.
    val homeVisualSource = when {
        hbState.visualSource is HBVisualSource.FullSceneStageVideo -> hbState.visualSource
        hbState.activity is HBActivity.Listening ||
            hbState.activity is HBActivity.Speaking ||
            hbState.activity is HBActivity.Thinking ||
            hbState.activity is HBActivity.Working ||
            hbState.activity is HBActivity.Success ||
            hbState.activity is HBActivity.Error ||
            hbState.activity is HBActivity.Cancelled ||
            hbState.activity is HBActivity.Eating ||
            hbState.activity is HBActivity.TapReaction -> hbState.visualSource
        else -> HBVisualSource.AvatarWebp("idle", "gabi-idle.png")
    }

    val liveActive = voiceState.liveSessionState == LiveSessionState.ACTIVE ||
        voiceState.liveSessionState == LiveSessionState.CONNECTING ||
        voiceState.liveSessionState == LiveSessionState.RECONNECTING

    Scaffold(
        containerColor = GabiTokens.NightBg,
        bottomBar = { GabiBottomBar(navController, activeStage = hbState.stage) }
    ) { innerPadding ->
        GabiAtmosphericBackdrop {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(innerPadding)
                    .imePadding(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val reduceMotion = rememberReduceMotionEnabled()
                    // Palco Hero R1.4.1: HB animada em destaque (vídeo em movimento na moldura circular para idade1/idade2;
                    // `avatar/idle` ou sequência transparente do estado para Infância; estático apenas se `reduceMotion` ativo)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(400.dp)
                            // Tocar na Gabi começa (ou encerra) a conversa por voz, sem passar por texto.
                            .clickable {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                    PackageManager.PERMISSION_GRANTED
                                when (com.novoagentehb.app.ui.live.LiveMicPermissionPolicy.onLiveTap(granted)) {
                                    com.novoagentehb.app.ui.live.LiveMicPermissionPolicy.Action.START_LIVE -> viewModel.onLiveTap(true)
                                    else -> {
                                        pendingLiveAfterPermission = true
                                        audioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        GabiAssetImage(
                            fileName = "theme/gabitama_stage_halo.png",
                            contentScale = ContentScale.Fit,
                            alpha = 0.72f,
                            modifier = Modifier
                                .size(360.dp)
                                .align(Alignment.Center)
                        )

                        HBStageCharacter(
                            visualSource = homeVisualSource,
                            activity = hbState.activity,
                            reduceMotion = reduceMotion,
                            preferCircularStageMedallion = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(372.dp)
                                .align(Alignment.TopCenter)
                        )

                        // Pílula flutuante de status e fase inspirada no conceito Tama V2
                        val pillText = voiceState.partialTranscript.ifBlank { hbState.caption }
                        Surface(
                            shape = CircleShape,
                            color = GabiTokens.SurfaceDark.copy(alpha = 0.94f),
                            border = BorderStroke(1.dp, GabiTokens.CopperAccent.copy(alpha = 0.48f)),
                            shadowElevation = 4.dp,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = hbState.stage.ageGroupLabel,
                                    color = GabiTokens.CopperAccent,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "·",
                                    color = GabiTokens.TextSecondary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Text(
                                    text = pillText,
                                    color = GabiTokens.TextPrimary,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 220.dp)
                                )
                            }
                        }
                    }

                    if (homeVisualSource is HBVisualSource.FullSceneStageVideo ||
                        !hbState.hasDedicatedStateAnimation ||
                        reduceMotion
                    ) {
                        Spacer(Modifier.height(4.dp))
                        val honestyHint = when {
                            reduceMotion -> "Movimento reduzido (acessibilidade) · quadro estático ativo"
                            homeVisualSource is HBVisualSource.FullSceneStageVideo &&
                                hbState.motionTruth == HBMotionTruth.STAGE_PRESERVED_IDLE_ONLY ->
                                "Idade preservada (${hbState.stage.ageGroupLabel}) · vídeo idle em moldura circular (clipe do estado e recorte alfa pendentes)"
                            homeVisualSource is HBVisualSource.FullSceneStageVideo ->
                                "Vídeo completo (${hbState.stage.id}) em moldura circular provisória · recorte alfa pendente"
                            else -> hbState.motionTruth.badgeLabel
                        }
                        Text(
                            text = honestyHint,
                            color = GabiTokens.AmberAccent,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    val shownError = voiceState.liveConnectionError ?: voiceError
                    if (shownError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = shownError,
                            color = GabiTokens.ErrorRed,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (processing) {
                        Spacer(Modifier.height(10.dp))
                        ActiveExecutionBanner(
                            statusLabel = turnState.activeTaskDescription,
                            onStop = { viewModel.stopAll() }
                        )
                    }

                    turnState.pendingConfirmation?.let { pending ->
                        Spacer(Modifier.height(10.dp))
                        ConfirmActionBar(
                            prompt = pending.promptToUser,
                            onConfirm = { viewModel.resolveConfirmation(true) },
                            onCancel = { viewModel.resolveConfirmation(false) }
                        )
                    }

                    turnState.lastProviderFailure?.let { failure ->
                        Spacer(Modifier.height(8.dp))
                        ProviderFailureCard(
                            failure = failure,
                            onOpenDetails = { detailFailure = failure },
                            onOpenSettings = { navController.navigate(Screen.Settings.route) },
                            onRetry = { viewModel.retryLastPrompt() }
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally)
                    ) {
                        if (onOpenTama != null) {
                            GabiCircleActionButton(
                                icon = Icons.Default.Computer,
                                contentDescription = "Computador da Gabi",
                                size = 56.dp,
                                onClick = onOpenTama
                            )
                        }
                        GabiCircleActionButton(
                            icon = Icons.Default.Psychology,
                            contentDescription = "Memória",
                            size = 56.dp,
                            onClick = { navController.navigate(Screen.Memory.route) }
                        )
                        GabiCircleActionButton(
                            icon = Icons.Default.TrackChanges,
                            contentDescription = "Metas",
                            size = 56.dp,
                            onClick = { navController.navigate(Screen.Goals.route) }
                        )
                        GabiCircleActionButton(
                            icon = Icons.Default.Folder,
                            contentDescription = "Arquivos",
                            size = 56.dp,
                            onClick = { navController.navigate(Screen.Library.route) }
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }

    detailFailure?.let {
        ProviderFailureDetailDialog(failure = it, onDismiss = { detailFailure = null })
    }
}
