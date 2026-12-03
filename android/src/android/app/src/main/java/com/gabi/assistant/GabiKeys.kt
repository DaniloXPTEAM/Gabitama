package com.gabi.assistant

import android.content.Context
import com.novoagentehb.app.data.security.SecureKeyVault

/** Chaves cadastradas no aparelho (cofre cifrado). Nenhuma chave vai dentro do APK. */
object GabiKeys {
    private var vault: SecureKeyVault? = null
    private var app: Context? = null

    fun init(context: Context) {
        app = context.applicationContext
        if (vault == null) vault = runCatching { SecureKeyVault(context.applicationContext) }.getOrNull()
    }

    private fun get(name: String): String = runCatching { vault?.get(name).orEmpty() }.getOrDefault("")

    /** Chave cadastrada em Ajustes > Provedores, quando o cofre antigo não tiver. */
    private fun doProvedor(tipo: com.openminis.app.data.model.ProviderType): String = runCatching {
        val repo = (app as? com.openminis.app.MinisApp)?.providerRepositoryOrNull ?: return ""
        repo.instances.filter { it.isEnabled && it.providerType == tipo }
            .firstNotNullOfOrNull { repo.loadApiKey(it.id)?.takeIf { k -> k.isNotBlank() } }.orEmpty()
    }.getOrDefault("")

    val GEMINI_API_KEY: String get() = get(SecureKeyVault.KEY_GEMINI)
        .ifBlank { doProvedor(com.openminis.app.data.model.ProviderType.gemini) }
    val OPENROUTER_API_KEY: String get() = get(SecureKeyVault.KEY_OPENROUTER)
        .ifBlank { doProvedor(com.openminis.app.data.model.ProviderType.openRouter) }
    val SPOTIFY_CLIENT_ID: String get() = get(SecureKeyVault.KEY_SPOTIFY_CLIENT_ID)
    val SPOTIFY_CLIENT_SECRET: String get() = get(SecureKeyVault.KEY_SPOTIFY_CLIENT_SECRET)
}
