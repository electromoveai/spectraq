package com.spectraq.app.ui.fresh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Requirement FS-10: Sign work order asks to confirm first; confirm calls the existing
 * sign-off; "Not yet" does nothing.
 */
class FS_10_SignNeedsConfirmTest {

    @Test
    fun `FS-10 onSignTapped opens sheet without calling sign action`() {
        var signCalled = 0
        val state = SignConfirmState(onSignAction = { signCalled++ })

        assertFalse("Sheet must be closed initially", state.isSheetOpen)
        assertEquals(0, state.signCallCount)

        state.onSignTapped()

        assertTrue("Sheet must be open after onSignTapped", state.isSheetOpen)
        assertEquals("Sign action must not be called when tapping Sign button", 0, state.signCallCount)
        assertEquals(0, signCalled)
    }

    @Test
    fun `FS-10 onNotYet closes sheet without calling sign action`() {
        var signCalled = 0
        val state = SignConfirmState(onSignAction = { signCalled++ })

        state.onSignTapped()
        assertTrue(state.isSheetOpen)

        state.onNotYet()

        assertFalse("Sheet must be closed after onNotYet", state.isSheetOpen)
        assertEquals("Sign action must not be called when tapping Not yet", 0, state.signCallCount)
        assertEquals(0, signCalled)
    }

    @Test
    fun `FS-10 onConfirm closes sheet and calls sign action exactly once`() {
        var signCalled = 0
        val state = SignConfirmState(onSignAction = { signCalled++ })

        state.onSignTapped()
        assertTrue(state.isSheetOpen)

        state.onConfirm()

        assertFalse("Sheet must be closed after onConfirm", state.isSheetOpen)
        assertEquals("Sign action must be called once after confirmation", 1, state.signCallCount)
        assertEquals(1, signCalled)
    }
}
