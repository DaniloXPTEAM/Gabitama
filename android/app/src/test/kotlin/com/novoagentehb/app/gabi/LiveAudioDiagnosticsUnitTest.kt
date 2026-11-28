package com.novoagentehb.app.gabi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sanitized Live audio counters. Proves the report reflects exactly what was recorded and never
 * exposes raw audio, keys or provider payloads. Does not prove audible output on a device.
 */
class LiveAudioDiagnosticsUnitTest {

    @Test
    fun countersStartAtZeroAndResetBetweenSessions() {
        val d = LiveAudioDiagnostics()
        d.onAudioSent(1280); d.onAudioReceived(4800); d.onPlaybackWritten(4800); d.onInterrupted()
        d.reset()
        val s = d.snapshot()
        assertEquals(0L, s.bytesSent)
        assertEquals(0L, s.bytesReceived)
        assertEquals(0L, s.bytesWritten)
        assertEquals(0, s.interruptions)
        assertFalse(s.playbackStarted)
    }

    @Test
    fun playbackCountsOnlyBytesActuallyAccepted() {
        val d = LiveAudioDiagnostics()
        d.onPlaybackWritten(0)
        d.onPlaybackWritten(-6)
        assertFalse(d.snapshot().playbackStarted)
        d.onPlaybackWritten(960)
        d.onPlaybackWritten(40)
        val s = d.snapshot()
        assertTrue(s.playbackStarted)
        assertEquals(1000L, s.bytesWritten)
    }

    @Test
    fun blockedCaptureReportsReasonAndPermissionError() {
        val d = LiveAudioDiagnostics()
        d.onMicPermission(LiveAudioDiagnostics.MicPermission.DENIED)
        d.onCaptureBlocked(LiveAudioDiagnostics.CaptureBlock.NO_PERMISSION)
        d.onError(LiveAudioDiagnostics.ErrorCategory.PERMISSION)
        val text = d.render().joinToString("\n")
        assertTrue(text.contains("Permissão do microfone: denied"))
        assertTrue(text.contains("Captura PCM: bloqueada (sem permissão)"))
        assertTrue(text.contains("Última categoria de erro: permission"))
    }

    @Test
    fun startedCaptureClearsPreviousBlockReason() {
        val d = LiveAudioDiagnostics()
        d.onCaptureBlocked(LiveAudioDiagnostics.CaptureBlock.NO_PERMISSION)
        d.onCaptureStarted()
        assertTrue(d.render().joinToString("\n").contains("Captura PCM: iniciada"))
    }

    @Test
    fun renderNeverLeaksSecretsOrRawProviderText() {
        val d = LiveAudioDiagnostics()
        d.onModelResolved("gemini-3.8-live?key=AIzaSyFAKEKEY1234567890abcdefghijklmnop")
        d.onCaptureBlocked(LiveAudioDiagnostics.CaptureBlock.START_FAILED)
        val text = d.render().joinToString("\n")
        assertTrue(text.contains("Modelo Live efetivo: oculto (formato inválido)"))
        assertFalse(text.contains("AIzaSy"))
    }

    @Test
    fun validModelIdIsShownAndInvalidOneIsHidden() {
        val d = LiveAudioDiagnostics()
        d.onModelResolved("gemini-3.8-live")
        assertTrue(d.render().joinToString("\n").contains("Modelo Live efetivo: gemini-3.8-live"))
    }

    @Test
    fun reconnectsInterruptionsAndResumesAreCounted() {
        val d = LiveAudioDiagnostics()
        d.onReconnected(); d.onReconnected()
        d.onInterrupted()
        d.onResumed()
        val s = d.snapshot()
        assertEquals(2, s.reconnects)
        assertEquals(1, s.interruptions)
        assertEquals(1, s.resumes)
    }
}
