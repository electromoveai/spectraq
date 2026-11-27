package com.spectraq.app.ui.fresh

import com.spectraq.app.ui.dashboard.ConnectionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Requirement FS-3: One adapter status from the real link state;
 * "ready" only when CONNECTED and not demo. Start enabled only when ready (or demo).
 */
class FS_3_AdapterStatusTellsTheTruthTest {

    @Test
    fun `FS-3 row 1 READY when connected and not demo`() {
        val ui = adapterStatus(
            connectionStatus = ConnectionStatus.CONNECTED,
            bluetoothOn = true,
            isDemo = false,
            deviceName = "MODAXE OBDII"
        )
        assertEquals(AdapterState.READY, ui.state)
        assertEquals(FreshColorToken.GREEN, ui.dotColor)
        assertEquals("Adapter ready — MODAXE OBDII", ui.message)
        assertEquals("Plugged in and talking to the car.", ui.hint)
        assertNull(ui.actionText)
        assertTrue(ui.startEnabled)
        assertNull(ui.startReason)
    }

    @Test
    fun `FS-3 row 2 LOOKING when connecting`() {
        val ui = adapterStatus(
            connectionStatus = ConnectionStatus.CONNECTING,
            bluetoothOn = true,
            isDemo = false
        )
        assertEquals(AdapterState.LOOKING, ui.state)
        assertEquals(FreshColorToken.AMBER, ui.dotColor)
        assertEquals("Looking for adapter…", ui.message)
        assertEquals("Turn the key to ON. Keep the phone near the car.", ui.hint)
        assertNull(ui.actionText)
        assertFalse(ui.startEnabled)
        assertEquals("Wait for the adapter to be found.", ui.startReason)
    }

    @Test
    fun `FS-3 row 3 BUSY when disconnected with RFCOMM or socket failure`() {
        val errors = listOf(
            "Failed to establish Bluetooth RFCOMM connection to MODAXE: read failed, socket might closed or timeout, read ret: -1",
            "socket closed",
            "RFCOMM failure"
        )
        for (err in errors) {
            val ui = adapterStatus(
                connectionStatus = ConnectionStatus.DISCONNECTED,
                bluetoothOn = true,
                lastError = err,
                isDemo = false
            )
            assertEquals(AdapterState.BUSY, ui.state)
            assertEquals(FreshColorToken.RED, ui.dotColor)
            assertEquals("Adapter busy", ui.message)
            assertEquals("Another app may be using it. Close other OBD apps, then tap Retry.", ui.hint)
            assertEquals("Retry", ui.actionText)
            assertFalse(ui.startEnabled)
            assertEquals("Start works when the adapter is ready.", ui.startReason)
        }
    }

    @Test
    fun `FS-3 row 4 NO_ANSWER when disconnected and adapter did not respond to AT commands`() {
        val ui = adapterStatus(
            connectionStatus = ConnectionStatus.DISCONNECTED,
            bluetoothOn = true,
            lastError = "Adapter did not respond to AT commands. Verify ignition is ON.",
            isDemo = false
        )
        assertEquals(AdapterState.NO_ANSWER, ui.state)
        assertEquals(FreshColorToken.RED, ui.dotColor)
        assertEquals("Adapter not answering", ui.message)
        assertEquals("Turn the key to ON, unplug and replug the adapter, then tap Retry.", ui.hint)
        assertEquals("Retry", ui.actionText)
        assertFalse(ui.startEnabled)
        assertEquals("Start works when the adapter is ready.", ui.startReason)
    }

    @Test
    fun `FS-3 row 5 BT_OFF when bluetooth is switched off`() {
        val ui = adapterStatus(
            connectionStatus = ConnectionStatus.DISCONNECTED,
            bluetoothOn = false,
            isDemo = false
        )
        assertEquals(AdapterState.BT_OFF, ui.state)
        assertEquals(FreshColorToken.RED, ui.dotColor)
        assertEquals("Bluetooth is off", ui.message)
        assertEquals("Turn Bluetooth on to reach the adapter.", ui.hint)
        assertEquals("Turn Bluetooth on", ui.actionText)
        assertFalse(ui.startEnabled)
        assertEquals("Turn Bluetooth on first.", ui.startReason)
    }

    @Test
    fun `FS-3 row 6 LOST when connection dropped during recording`() {
        val ui = adapterStatus(
            connectionStatus = ConnectionStatus.DISCONNECTED,
            bluetoothOn = true,
            lastError = "Bluetooth disconnected: connection lost. Auto-retrying every 15s...",
            isRecording = true,
            isDemo = false
        )
        assertEquals(AdapterState.LOST, ui.state)
        assertEquals(FreshColorToken.AMBER, ui.dotColor)
        assertEquals("Adapter lost — reconnecting", ui.message)
        assertEquals("Recording is paused, nothing is lost.", ui.hint)
        assertNull(ui.actionText)
        assertFalse(ui.startEnabled)
    }

    @Test
    fun `FS-3 row 7 NONE when no adapter chosen and no error`() {
        val ui = adapterStatus(
            connectionStatus = ConnectionStatus.DISCONNECTED,
            bluetoothOn = true,
            lastError = null,
            isDemo = false
        )
        assertEquals(AdapterState.NONE, ui.state)
        assertEquals(FreshColorToken.INK2, ui.dotColor)
        assertEquals("No adapter chosen", ui.message)
        assertEquals("Plug the adapter into the car, then choose it.", ui.hint)
        assertEquals("Choose adapter", ui.actionText)
        assertTrue(ui.startEnabled)
        assertNull(ui.startReason)
    }

    @Test
    fun `FS-3 row 8 DEMO mode shows simulated data banner`() {
        val ui = adapterStatus(
            connectionStatus = ConnectionStatus.CONNECTED,
            bluetoothOn = true,
            isDemo = true
        )
        assertEquals(AdapterState.DEMO, ui.state)
        assertEquals(FreshColorToken.AMBER, ui.dotColor)
        assertEquals("DEMO — simulated data", ui.message)
        assertEquals("Nothing is recorded or sent.", ui.hint)
        assertEquals("Stop demo", ui.actionText)
        assertTrue(ui.startEnabled)
        assertNull(ui.startReason)
    }

    @Test
    fun `FS-3 disconnected with an RFCOMM error is never ready`() {
        val ui = adapterStatus(
            connectionStatus = ConnectionStatus.DISCONNECTED,
            bluetoothOn = true,
            lastError = "Failed to establish Bluetooth RFCOMM connection to X: read failed, socket might closed or timeout, read ret: -1"
        )
        assertNotEquals(AdapterState.READY, ui.state)
        assertFalse("Start must not be enabled when disconnected with RFCOMM error", ui.startEnabled)
    }

    @Test
    fun `FS-3 connecting never enables Start`() {
        val ui = adapterStatus(
            connectionStatus = ConnectionStatus.CONNECTING,
            bluetoothOn = true
        )
        assertFalse("Connecting must never enable Start", ui.startEnabled)
    }

    @Test
    fun `FS-3 carLines never contains petrol or any fuel word when not given`() {
        val fuelWords = listOf("petrol", "diesel", "cng", "electric", "hybrid", "fuel", "lpg")
        val testCases = listOf(
            carLines("MH12 XX 0000", null),
            carLines("MH12 XX 0000", ""),
            carLines("KA01 AB 1234", "   "),
            carLines("DL3C 5678", "Check brake pads"),
            carLines("", null)
        )
        for (pair in testCases) {
            val combined = "${pair.first} ${pair.second.orEmpty()}".lowercase()
            for (fuel in fuelWords) {
                assertFalse(
                    "carLines must not contain '$fuel' when not given (was '$combined')",
                    combined.split(Regex("[^a-z0-9]+")).contains(fuel)
                )
            }
        }
    }

    @Test
    fun `FS-3 carLines blank complaint yields null second line`() {
        val emptyComplaint = carLines("MH12 XX 0000", "")
        assertEquals("MH12 XX 0000", emptyComplaint.first)
        assertNull(emptyComplaint.second)

        val whitespaceComplaint = carLines("MH12 XX 0000", "   ")
        assertEquals("MH12 XX 0000", whitespaceComplaint.first)
        assertNull(whitespaceComplaint.second)

        val nullComplaint = carLines("MH12 XX 0000", null)
        assertEquals("MH12 XX 0000", nullComplaint.first)
        assertNull(nullComplaint.second)
    }

    @Test
    fun `FS-3 carLines with complaint preserves complaint on second line`() {
        val result = carLines("MH12 XX 0000", "Brakes squeaking")
        assertEquals("MH12 XX 0000", result.first)
        assertEquals("Brakes squeaking", result.second)
    }
}
