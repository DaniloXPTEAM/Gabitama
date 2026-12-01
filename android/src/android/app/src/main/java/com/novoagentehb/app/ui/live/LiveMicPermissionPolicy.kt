package com.novoagentehb.app.ui.live

/**
 * Política única de permissão do microfone para o botão Gemini Live, usada pelo Chat e pela Home.
 * Função pura (sem Android), para que as transições sejam testadas em JVM.
 */
object LiveMicPermissionPolicy {

    enum class Action {
        /** Permissão já concedida: inicia ou encerra a sessão Live. */
        START_LIVE,
        /** Permissão ausente: pede ao sistema e lembra que a sessão Live é o destino. */
        REQUEST_PERMISSION,
        /** Negada após a tentativa do usuário: informa o motivo na tela. */
        REPORT_DENIED,
        /** Negada sem tentativa Live pendente (ex.: o microfone do ditado): nada a fazer. */
        IGNORE,
    }

    /** Toque no botão Gemini Live. */
    fun onLiveTap(granted: Boolean): Action =
        if (granted) Action.START_LIVE else Action.REQUEST_PERMISSION

    /** Resultado do diálogo do sistema para a tentativa iniciada pelo botão Live. */
    fun onPermissionResult(granted: Boolean, liveRequestPending: Boolean): Action = when {
        granted && liveRequestPending -> Action.START_LIVE
        granted -> Action.IGNORE
        liveRequestPending -> Action.REPORT_DENIED
        else -> Action.IGNORE
    }
}
