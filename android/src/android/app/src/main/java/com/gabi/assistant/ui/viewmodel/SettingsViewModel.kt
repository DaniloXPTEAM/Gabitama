package com.gabi.assistant.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gabi.assistant.domain.JavisRepository
import com.gabi.assistant.memory.MemoryManager
import com.gabi.assistant.storage.JavisPreferences
import com.gabi.assistant.voice.ElevenLabsTts
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val elevenLabsApiKey: String = "",
    val openRouterApiKey: String = "",
    val anthropicApiKey: String = "",
    val elevenLabsVoiceId: String = "",
    val speechRate: Float = 1.0f,
    val ttsPitch: Float = 1.15f,   // tom feminino caloroso (acima de 1.0)
    val useElevenLabs: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val continuousMode: Boolean = false,
    val proactiveNotifications: Boolean = false,
    val spotifyClientId: String = "",
    val spotifyClientSecret: String = ""
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val prefs: JavisPreferences,
    private val memoryManager: MemoryManager,
    private val repository: JavisRepository
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = combine(
        combine(
            prefs.elevenLabsApiKey,
            prefs.openRouterApiKey,
            prefs.elevenLabsVoiceId,
            prefs.anthropicApiKey
        ) { el, openRouter, voiceId, anthropic ->
            PartialA(el, openRouter, voiceId, anthropic)
        },
        combine(
            prefs.speechRate,
            prefs.ttsPitch,
            prefs.useElevenLabs,
            prefs.notificationsEnabled,
            prefs.continuousMode
        ) { rate, pitch, useEl, notif, cont ->
            PartialB(rate, pitch, useEl, notif, cont)
        },
        prefs.proactiveNotifications,
        combine(prefs.spotifyClientId, prefs.spotifyClientSecret) { id, secret -> PartialC(id, secret) }
    ) { a, b, proactive, c ->
        SettingsUiState(
            elevenLabsApiKey = a.elevenLabsApiKey,
            openRouterApiKey = a.openRouterApiKey,
            anthropicApiKey = a.anthropicApiKey,
            elevenLabsVoiceId = a.elevenLabsVoiceId,
            speechRate = b.speechRate,
            ttsPitch = b.ttsPitch,
            useElevenLabs = b.useElevenLabs,
            notificationsEnabled = b.notificationsEnabled,
            continuousMode = b.continuousMode,
            proactiveNotifications = proactive,
            spotifyClientId = c.spotifyClientId,
            spotifyClientSecret = c.spotifyClientSecret
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState())

    private val _savedMessage = MutableStateFlow<String?>(null)
    val savedMessage: StateFlow<String?> = _savedMessage

    fun save(state: SettingsUiState) {
        viewModelScope.launch {
            prefs.setElevenLabsApiKey(state.elevenLabsApiKey)
            prefs.setOpenRouterApiKey(state.openRouterApiKey)
            prefs.setAnthropicApiKey(state.anthropicApiKey)
            prefs.setElevenLabsVoiceId(
                state.elevenLabsVoiceId.ifBlank { ElevenLabsTts.DEFAULT_VOICE_ID }
            )
            prefs.setSpeechRate(state.speechRate)
            prefs.setTtsPitch(state.ttsPitch)
            prefs.setUseElevenLabs(state.useElevenLabs)
            prefs.setNotificationsEnabled(state.notificationsEnabled)
            prefs.setContinuousMode(state.continuousMode)
            prefs.setProactiveNotifications(state.proactiveNotifications)
            prefs.setSpotifyClientId(state.spotifyClientId)
            prefs.setSpotifyClientSecret(state.spotifyClientSecret)
            _savedMessage.value = "Ajustes salvos"
        }
    }

    fun clearMemory() {
        viewModelScope.launch {
            memoryManager.clearAll()
            _savedMessage.value = "Memória limpa"
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            _savedMessage.value = "Histórico de conversas limpo"
        }
    }

    fun dismissSaved() {
        _savedMessage.value = null
    }

    private data class PartialA(
        val elevenLabsApiKey: String,
        val openRouterApiKey: String,
        val elevenLabsVoiceId: String,
        val anthropicApiKey: String
    )

    private data class PartialB(
        val speechRate: Float,
        val ttsPitch: Float,
        val useElevenLabs: Boolean,
        val notificationsEnabled: Boolean,
        val continuousMode: Boolean
    )

    private data class PartialC(
        val spotifyClientId: String,
        val spotifyClientSecret: String
    )
}
