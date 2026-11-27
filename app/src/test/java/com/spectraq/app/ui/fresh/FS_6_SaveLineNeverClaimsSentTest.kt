package com.spectraq.app.ui.fresh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Requirement FS-6: Save/send line per §5.2; never "Saved to workshop server";
 * "Sent to workshop ✓" only when every session is uploaded.
 */
class FS_6_SaveLineNeverClaimsSentTest {

    private fun assertNeverClaimsSavedToWorkshopServer(ui: SaveUi) {
        val texts = listOfNotNull(ui.text, ui.boxText, ui.footerText)
        for (t in texts) {
            assertFalse(
                "Save line must never contain 'Saved to workshop server'",
                t.contains("Saved to workshop server", ignoreCase = true)
            )
        }
    }

    @Test
    fun `FS-6 row 1 normal build pending 0 still says not sent yet`() {
        val ui = saveStatus(
            liveUpload = false,
            pendingCount = 0,
            lastLiveSendOk = null,
            signState = SignState.NOT_SIGNED
        )
        assertEquals("Saved on this phone · not sent yet", ui.text)
        assertEquals(FreshColorToken.INK2, ui.color)
        assertNeverClaimsSavedToWorkshopServer(ui)
    }

    @Test
    fun `FS-6 row 2 drive build with send OK and 0 waiting says sent live all caught up`() {
        val ui = saveStatus(
            liveUpload = true,
            pendingCount = 0,
            lastLiveSendOk = true,
            signState = SignState.NOT_SIGNED
        )
        assertEquals("Sent live to the workshop · all caught up", ui.text)
        assertEquals(FreshColorToken.OK, ui.color)
        assertNeverClaimsSavedToWorkshopServer(ui)
    }

    @Test
    fun `FS-6 row 3 drive build with waiting greater than 0 says n waiting to send`() {
        val ui = saveStatus(
            liveUpload = true,
            pendingCount = 3,
            lastLiveSendOk = true,
            signState = SignState.NOT_SIGNED
        )
        assertEquals("Saved on this phone · 3 waiting to send", ui.text)
        assertEquals(FreshColorToken.WARN, ui.color)
        assertNeverClaimsSavedToWorkshopServer(ui)
    }

    @Test
    fun `FS-6 row 3 drive build with last send failed says waiting to send`() {
        val ui = saveStatus(
            liveUpload = true,
            pendingCount = 1,
            lastLiveSendOk = false,
            signState = SignState.NOT_SIGNED
        )
        assertEquals("Saved on this phone · 1 waiting to send", ui.text)
        assertEquals(FreshColorToken.WARN, ui.color)
        assertNeverClaimsSavedToWorkshopServer(ui)
    }

    @Test
    fun `FS-6 row 4 signing says sending to the workshop`() {
        val ui = saveStatus(
            liveUpload = false,
            pendingCount = 0,
            lastLiveSendOk = null,
            signState = SignState.SIGNING
        )
        assertEquals("Sending to the workshop…", ui.text)
        assertEquals(FreshColorToken.INK2, ui.color)
        assertNeverClaimsSavedToWorkshopServer(ui)
    }

    @Test
    fun `FS-6 row 5 signed and all uploaded shows sent box and footer`() {
        val ui = saveStatus(
            liveUpload = false,
            pendingCount = 0,
            lastLiveSendOk = null,
            signState = SignState.SIGNED_ALL_UPLOADED
        )
        assertEquals("Sent to workshop ✓ · removed from this phone", ui.boxText)
        assertEquals(FreshColorToken.OK, ui.boxColor)
        assertEquals(FreshColorToken.OK_BG, ui.boxBgColor)
        assertEquals("Signed today. Copy kept at the workshop.", ui.footerText)
        assertFalse(ui.showRetry)
        assertFalse("Cannot sign again after work order signed", ui.canSign)
        assertNeverClaimsSavedToWorkshopServer(ui)
    }

    @Test
    fun `FS-6 row 6 signed but session waiting to upload shows not sent box and retry`() {
        val ui = saveStatus(
            liveUpload = false,
            pendingCount = 0,
            lastLiveSendOk = null,
            signState = SignState.SIGNED_FAILED
        )
        assertEquals("Not sent — no internet. It stays on this phone; we retry automatically.", ui.boxText)
        assertEquals(FreshColorToken.WARN, ui.boxColor)
        assertEquals(FreshColorToken.WARN_BG, ui.boxBgColor)
        assertEquals("Signed · waiting for internet", ui.footerText)
        assertTrue("Retry button must be shown when signed but not sent", ui.showRetry)
        assertFalse(ui.canSign)
        assertNeverClaimsSavedToWorkshopServer(ui)
    }

    @Test
    fun `FS-6 row 7 nothing recorded for this car shows plain line and disables sign`() {
        val ui = saveStatus(
            liveUpload = false,
            pendingCount = 0,
            lastLiveSendOk = null,
            signState = SignState.NOTHING_RECORDED
        )
        assertEquals("Nothing recorded yet for this car.", ui.text)
        assertEquals(FreshColorToken.INK2, ui.color)
        assertFalse("Sign must be disabled when nothing recorded for this car", ui.canSign)
        assertNeverClaimsSavedToWorkshopServer(ui)
    }
}
