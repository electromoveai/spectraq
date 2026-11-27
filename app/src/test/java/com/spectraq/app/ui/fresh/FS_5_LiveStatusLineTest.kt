package com.spectraq.app.ui.fresh

import com.spectraq.app.ui.dashboard.ConnectionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Requirement FS-5: Live status line priority and wording per §5.3; missing value shows "–".
 */
class FS_5_LiveStatusLineTest {

    @Test
    fun `FS-5 adapter lost beats engine hot`() {
        val ui = liveStatusLine(
            adapterLost = true,
            coolant = 106.0,
            rpm = 5200.0,
            speed = 80.0
        )
        assertEquals(
            "Adapter lost — reconnecting. Recording is paused, nothing is lost.",
            ui.message
        )
        assertEquals(LiveStatusStyle.WARN, ui.style)
    }

    @Test
    fun `FS-5 coolant 106 C shows engine too hot`() {
        val ui = liveStatusLine(
            adapterLost = false,
            coolant = 106.0,
            rpm = 1800.0,
            speed = 30.0
        )
        assertEquals(
            "Engine too hot — 106 °C. Pull over safely and let it idle.",
            ui.message
        )
        assertEquals(LiveStatusStyle.BAD, ui.style)
    }

    @Test
    fun `FS-5 coolant 101 C shows engine getting warm`() {
        val ui = liveStatusLine(
            adapterLost = false,
            coolant = 101.0,
            rpm = 2000.0,
            speed = 45.0
        )
        assertEquals(
            "Engine getting warm — 101 °C. Watch it.",
            ui.message
        )
        assertEquals(LiveStatusStyle.WARN, ui.style)
    }

    @Test
    fun `FS-5 rpm 5070 shows high revs`() {
        val ui = liveStatusLine(
            adapterLost = false,
            coolant = 90.0,
            rpm = 5070.0,
            speed = 60.0
        )
        assertEquals(
            "High revs — 5070 rpm. Shift up sooner.",
            ui.message
        )
        assertEquals(LiveStatusStyle.WARN, ui.style)
    }

    @Test
    fun `FS-5 null telemetry values show waiting for first numbers`() {
        val ui = liveStatusLine(
            adapterLost = false,
            coolant = null,
            rpm = null,
            speed = null
        )
        assertEquals(
            "Waiting for the first numbers from the car…",
            ui.message
        )
        assertEquals(LiveStatusStyle.MUTED, ui.style)
    }

    @Test
    fun `FS-5 normal readings show all normal`() {
        val ui = liveStatusLine(
            adapterLost = false,
            coolant = 90.0,
            rpm = 1800.0,
            speed = 45.0
        )
        assertEquals(
            "All normal",
            ui.message
        )
        assertEquals(LiveStatusStyle.OK, ui.style)
    }

    @Test
    fun `FS-5 gauge text for null is en dash and not zero`() {
        val text = gaugeText(null)
        assertEquals("–", text)
    }

    @Test
    fun `FS-5 gauge text for real value formats rounded integer`() {
        assertEquals("42", gaugeText(42.3))
        assertEquals("100", gaugeText(99.6))
        assertEquals("0", gaugeText(0.0))
    }

    @Test
    fun `FS-5 demo never says Recording`() {
        val line = recordingLine(
            isDriveActive = true,
            connectionStatus = ConnectionStatus.CONNECTED,
            isDemoMode = true,
            timeStr = "00:12"
        )
        assertEquals("DEMO — simulated data · not recorded", line.text)
        assertEquals(RecordingKind.WARN, line.kind)
        assertEquals(FreshColorToken.WARN, line.colorToken)
        assertFalse("Demo must never say Recording", line.text.contains("Recording"))
        assertFalse("Demo recording dot must not show", line.isRecording)
        assertFalse("Demo recording dot must not show", line.showDot)
    }

    @Test
    fun `FS-5 real connected active shows Recording mm ss`() {
        val line = recordingLine(
            isDriveActive = true,
            connectionStatus = ConnectionStatus.CONNECTED,
            isDemoMode = false,
            timeStr = "01:23"
        )
        assertEquals("● Recording · 01:23", line.text)
        assertEquals(RecordingKind.OK, line.kind)
        assertEquals(FreshColorToken.OK, line.colorToken)
        assertTrue(line.isRecording)
        assertTrue(line.showDot)
    }

    @Test
    fun `FS-5 disconnected shows Not recording`() {
        val line = recordingLine(
            isDriveActive = false,
            connectionStatus = ConnectionStatus.DISCONNECTED,
            isDemoMode = false,
            timeStr = "00:00"
        )
        assertEquals("Not recording", line.text)
        assertEquals(RecordingKind.NEUTRAL, line.kind)
        assertEquals(FreshColorToken.INK2, line.colorToken)
        assertFalse(line.isRecording)
        assertFalse(line.showDot)
    }

    @Test
    fun `FS-5 disconnected while drive active shows Not recording`() {
        val line = recordingLine(
            isDriveActive = true,
            connectionStatus = ConnectionStatus.DISCONNECTED,
            isDemoMode = false,
            timeStr = "00:45"
        )
        assertEquals("Not recording", line.text)
        assertEquals(RecordingKind.NEUTRAL, line.kind)
        assertFalse(line.isRecording)
    }
}
