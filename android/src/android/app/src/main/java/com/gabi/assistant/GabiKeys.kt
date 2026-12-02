package com.gabi.assistant

import android.content.Context
import com.novoagentehb.app.data.security.SecureKeyVault

/** Chaves cadastradas no aparelho (cofre cifrado). Nenhuma chave vai dentro do APK. */
object GabiKeys {
    private var vault: SecureKeyVault? = null

    fun init(context: Context) {
        if (vault == null) vault = runCatching { SecureKeyVault(context.applicationContext) }.getOrNull()
    }

    private fun get(name: String): String = runCatching { vault?.get(name).orEmpty() }.getOrDefault("")

    val GEMINI_API_KEY: String get() = get(SecureKeyVault.KEY_GEMINI)
    val OPENROUTER_API_KEY: String get() = get(SecureKeyVault.KEY_OPENROUTER)
    val SPOTIFY_CLIENT_ID: String get() = get(SecureKeyVault.KEY_SPOTIFY_CLIENT_ID)
    val SPOTIFY_CLIENT_SECRET: String get() = get(SecureKeyVault.KEY_SPOTIFY_CLIENT_SECRET)
}
