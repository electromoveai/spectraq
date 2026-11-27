package com.spectraq.app.ui.fresh

import com.spectraq.app.ui.dashboard.ConnectionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Requirement FS-4: No raw engineer error text on fresh screens; plain message + action.
 */
class FS_4_PlainErrorWordsTest {

    private val forbiddenSubstrings = listOf(
        "RFCOMM",
        "read ret",
        "AT commands",
        "Exception",
        "socket"
    )

    private fun assertNoEngineerWords(ui: AdapterUi) {
        val combined = "${ui.message} ${ui.hint} ${ui.actionText ?: ""} ${ui.startReason ?: ""}"
        for (forbidden in forbiddenSubstrings) {
            assertFalse(
                "Fresh adapter UI output must not contain raw engineer word '$forbidden'. Found in: $combined",
                combined.contains(forbidden, ignoreCase = true)
            )
        }
    }

    @Test
    fun `FS-4 RFCOMM and socket failure input maps to plain BUSY state without technical jargon`() {
        val rawInput = "Failed to establish Bluetooth RFCOMM connection to X: read failed, socket might closed or timeout, read ret: -1"
        val ui = adapterStatus(
            connectionStatus = ConnectionStatus.DISCONNECTED,
            bluetoothOn = true,
            lastError = rawInput
        )

        assertEquals(AdapterState.BUSY, ui.state)
        assertEquals("Adapter busy", ui.message)
        assertEquals("Another app may be using it. Close other OBD apps, then tap Retry.", ui.hint)
        assertEquals("Retry", ui.actionText)

        assertNoEngineerWords(ui)
    }

    @Test
    fun `FS-4 AT commands timeout input maps to plain NO_ANSWER state without technical jargon`() {
        val rawInput = "Adapter did not respond to AT commands. Verify ignition is ON."
        val ui = adapterStatus(
            connectionStatus = ConnectionStatus.DISCONNECTED,
            bluetoothOn = true,
            lastError = rawInput
        )

        assertEquals(AdapterState.NO_ANSWER, ui.state)
        assertEquals("Adapter not answering", ui.message)
        assertEquals("Turn the key to ON, unplug and replug the adapter, then tap Retry.", ui.hint)
        assertEquals("Retry", ui.actionText)

        assertNoEngineerWords(ui)
    }

    @Test
    fun `FS-4 generic runtime exception maps to plain words without Exception class name`() {
        val rawInput = "java.io.IOException: Bluetooth connection failed: Broken pipe"
        val ui = adapterStatus(
            connectionStatus = ConnectionStatus.DISCONNECTED,
            bluetoothOn = true,
            lastError = rawInput
        )

        assertEquals(AdapterState.BUSY, ui.state)
        assertNoEngineerWords(ui)
    }
}
