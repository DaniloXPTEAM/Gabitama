package com.gabi.assistant.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Base64
import android.util.Log
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** A resposta escrita lida com a mesma voz da conversa ao vivo (Kore). */
object GeminiTts {
    // Os dois devolvem WAV. Se um estiver sem cota, vai o outro.
    private val MODELS = listOf("gemini-3.8-flash-tts", "gemini-3.8-flash-lite-tts")

    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).callTimeout(25, TimeUnit.SECONDS).build()
    }

    /** false = não deu para usar a voz do Gemini; quem chamou usa a do Android. */
    suspend fun speak(context: Context, text: String, onStart: () -> Unit): Boolean {
        val key = com.gabi.assistant.GabiKeys.GEMINI_API_KEY
        val spoken = text.replace(Regex("!?\\[[^\\]]*]\\([^)]*\\)|[*_#`]|https?://\\S+"), " ").trim().take(900)
        if (key.isBlank() || spoken.isBlank()) return false
        val audio = withContext(Dispatchers.IO) { MODELS.firstNotNullOfOrNull { create(it, key, spoken) } } ?: return false
        val file = File(context.cacheDir, "gabi-fala.wav").apply { writeBytes(audio) }
        return try {
            play(file, onStart)
            true
        } catch (e: java.io.IOException) {
            false
        } catch (e: IllegalStateException) {
            // CancellationException passa adiante: é a pessoa parando a fala.
            if (e is kotlinx.coroutines.CancellationException) throw e
            false
        }
    }

    private fun create(model: String, key: String, text: String): ByteArray? = runCatching {
        val body = """{"contents":[{"parts":[{"text":${com.google.gson.Gson().toJson(text)}}]}],""" +
            """"generationConfig":{"responseModalities":["AUDIO"],"speechConfig":{"voiceConfig":""" +
            """{"prebuiltVoiceConfig":{"voiceName":"${GeminiLiveProtocol.DEFAULT_VOICE}"}}}}}"""
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .header("x-goog-api-key", key)
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(request).execute().use { r ->
            check(r.isSuccessful) { "HTTP ${r.code}" }
            val data = JsonParser.parseString(r.body?.string().orEmpty()).asJsonObject
                .getAsJsonArray("candidates")[0].asJsonObject.getAsJsonObject("content")
                .getAsJsonArray("parts")[0].asJsonObject.getAsJsonObject("inlineData").get("data").asString
            Base64.decode(data, Base64.DEFAULT)
        }
    }.onFailure { Log.w("GeminiTts", "$model falhou: ${it.message?.take(40)}") }.getOrNull()

    private suspend fun play(file: File, onStart: () -> Unit) = withContext(Dispatchers.Main) {
        val player = MediaPlayer()
        try {
            suspendCancellableCoroutine<Unit> { done ->
                player.setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                )
                player.setDataSource(file.absolutePath)
                player.setOnCompletionListener { if (done.isActive) done.resume(Unit) }
                player.setOnErrorListener { _, _, _ -> if (done.isActive) done.resume(Unit); true }
                player.prepare()
                onStart()
                player.start()
            }
        } finally {
            player.release()
        }
    }
}
