package com.novoagentehb.app

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.novoagentehb.app.gabi.GeminiLiveEvent
import com.novoagentehb.app.gabi.GeminiLiveVoiceClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.ByteString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

/**
 * Live network chain against a real OkHttp WebSocket served by MockWebServer. The production URL is
 * rewritten only inside this test client (application interceptor), so the code under test is the
 * real client, handshake and frame parsing. Proves the wire behaviour, NOT audible output or
 * capture on a device.
 */
class GeminiLiveMockServerChainUnitTest {

    private lateinit var server: MockWebServer
    private val received = CopyOnWriteArrayList<String>()

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    /** Sends every request to the local server, keeping the real OkHttp WebSocket stack. */
    private fun clientFor(): GeminiLiveVoiceClient {
        val target = server.url("/live")
        val rewrite = okhttp3.Interceptor { chain ->
            val req = chain.request().newBuilder().url(target).build()
            chain.proceed(req)
        }
        val http = OkHttpClient.Builder()
            .addInterceptor(rewrite)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
        return GeminiLiveVoiceClient(http, Gson())
    }

    private fun serverSocketListener(
        onSetup: (WebSocket) -> Unit = { ws -> ws.send("{\"setupComplete\":{}}") },
        onClientText: (WebSocket, String) -> Unit = { _, _ -> },
    ) = object : WebSocketListener() {
        override fun onMessage(webSocket: WebSocket, text: String) {
            received += text
            if (text.contains("setup")) onSetup(webSocket) else onClientText(webSocket, text)
        }
        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            onMessage(webSocket, bytes.utf8())
        }

        // Completes the close handshake started by the client (disconnect sends close(1000) without
        // waiting). Without this reply the server socket stays open and MockWebServer.shutdown() fails.
        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(code, reason)
        }
    }

    private fun awaitTrue(timeoutMs: Long = 5_000, condition: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return true
            Thread.sleep(20)
        }
        return condition()
    }

    @Test
    fun handshakeSendAudioReceiveAudioAndInterruptThenDisconnect() = runBlocking {
        server.enqueue(MockResponse().withWebSocketUpgrade(serverSocketListener(onClientText = { ws, text ->
            if (text.contains("realtimeInput")) {
                ws.send("{\"serverContent\":{\"modelTurn\":{\"parts\":[{\"inlineData\":{\"mimeType\":\"audio/pcm;rate=24000\",\"data\":\"${Base64.getEncoder().encodeToString(byteArrayOf(9, 8, 7, 6))}\"}}]}}}")
                ws.send("{\"serverContent\":{\"interrupted\":true}}")
            }
        })))
        val client = clientFor()
        val events = CopyOnWriteArrayList<GeminiLiveEvent>()
        val collector = launch(Dispatchers.Default) { client.events.collect { events += it } }

        assertTrue(client.connect("synthetic-key", model = "gemini-3.8-live", systemInstruction = "test"))
        assertTrue("setupComplete must mark the session ready", awaitTrue { client.connected.value })
        assertTrue(client.sendPcm16AudioChunk(byteArrayOf(1, 2, 3, 4)))

        assertTrue("audio chunk must reach the server", awaitTrue { received.any { it.contains("realtimeInput") } })
        val sent = received.first { it.contains("realtimeInput") }
        val data = JsonParser.parseString(sent).asJsonObject
            .getAsJsonObject("realtimeInput").getAsJsonObject("audio").get("data").asString
        assertEquals(listOf<Byte>(1, 2, 3, 4), Base64.getDecoder().decode(data).toList())

        assertTrue("model audio must be decoded", awaitTrue {
            events.any { it is GeminiLiveEvent.AudioOutput && it.pcm24k.toList() == listOf<Byte>(9, 8, 7, 6) }
        })
        assertTrue("barge-in must be reported", awaitTrue { events.any { it is GeminiLiveEvent.Interrupted } })

        client.disconnect()
        assertFalse(client.connected.value)
        assertFalse("nothing may be sent after disconnect", client.sendPcm16AudioChunk(byteArrayOf(5)))
        collector.cancel()
    }

    @Test
    fun silentServerNeverMarksSessionReady() {
        server.enqueue(MockResponse().withWebSocketUpgrade(serverSocketListener(onSetup = { /* no reply */ })))
        val client = clientFor()
        assertTrue(client.connect("synthetic-key", systemInstruction = "test"))
        Thread.sleep(800)
        assertFalse("no setupComplete means no ready session", client.connected.value)
        assertFalse(client.sendPcm16AudioChunk(byteArrayOf(1)))
        client.disconnect()
    }

    @Test
    fun serverFailureIsReportedAsConnectionFailureWithoutRawText() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503).setBody("{\"error\":{\"message\":\"secret-token-123\"}}"))
        val client = clientFor()
        val failures = CopyOnWriteArrayList<GeminiLiveEvent.ConnectionFailed>()
        val collector = launch(Dispatchers.Default) {
            client.events.collect { if (it is GeminiLiveEvent.ConnectionFailed) failures += it }
        }
        client.connect("synthetic-key", systemInstruction = "test")
        assertTrue("handshake failure must be reported", awaitTrue { failures.isNotEmpty() })
        assertFalse(client.connected.value)
        assertFalse("raw provider text must not reach the event", failures.any { it.reason.contains("secret-token-123") })
        collector.cancel()
    }

    @Test
    fun audioIsRefusedAfterTheServerClosesTheSocket() = runBlocking {
        server.enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send("{\"setupComplete\":{}}")
                webSocket.close(1001, "going away")
            }
        }))
        val client = clientFor()
        val ends = CopyOnWriteArrayList<GeminiLiveEvent>()
        val collector = launch(Dispatchers.Default) {
            client.events.collect { if (it is GeminiLiveEvent.Closed || it is GeminiLiveEvent.ConnectionFailed) ends += it }
        }
        client.connect("synthetic-key", systemInstruction = "test")
        assertTrue("server close must end the session", awaitTrue(5_000) { ends.isNotEmpty() })
        assertFalse(client.connected.value)
        assertFalse("no audio may be sent on a closed socket", client.sendPcm16AudioChunk(byteArrayOf(1, 2)))
        client.disconnect()
        collector.cancel()
    }
}
