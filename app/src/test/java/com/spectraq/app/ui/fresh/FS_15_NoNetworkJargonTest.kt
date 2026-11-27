package com.spectraq.app.ui.fresh

import com.spectraq.app.ui.dashboard.ConnectionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Requirement FS-15: Plain words on fresh screens.
 * Start footer (drive mode) = "Data goes live to the workshop while you drive."
 * Coach errors = "Can't reach the workshop. Check the phone's internet, then tap Retry."
 * No user-facing text from FreshLogic contains "Tailscale", "LAN", or "build".
 */
class FS_15_NoNetworkJargonTest {

    private val forbiddenWords = listOf("Tailscale", "LAN", "build")

    @Test
    fun `FS-15 start footer drive mode has exact plain words`() {
        val driveFooter = startFooterText(isDriveMode = true)
        assertEquals("Data goes live to the workshop while you drive.", driveFooter)
    }

    @Test
    fun `FS-15 coach error has exact plain words and no network jargon`() {
        val expected = "Can't reach the workshop. Check the phone's internet, then tap Retry."
        assertEquals(expected, coachErrorMessage())
        assertEquals(expected, driveDetailMessage(failed = true))
    }

    @Test
    fun `FS-15 no user text in FreshLogic contains forbidden jargon`() {
        val sampleTexts = listOf(
            coachErrorMessage(),
            driveDetailMessage(loading = false, failed = true, commentCount = 0) ?: "",
            driveDetailMessage(loading = true, failed = false, commentCount = 0) ?: "",
            driveDetailMessage(loading = false, failed = false, commentCount = 0) ?: "",
            startFooterText(isDriveMode = true),
            startFooterText(isDriveMode = false),
            freshHeaderTitle()
        )

        for (text in sampleTexts) {
            for (forbidden in forbiddenWords) {
                assertFalse(
                    "User text must not contain '$forbidden'. Found in: '$text'",
                    text.contains(forbidden, ignoreCase = true)
                )
            }
        }
    }
}
