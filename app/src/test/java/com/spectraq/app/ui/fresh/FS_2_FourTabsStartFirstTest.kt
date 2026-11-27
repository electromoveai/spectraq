package com.spectraq.app.ui.fresh

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Requirement FS-2: Four tabs Start, Live, Drives, Report in this order; Start is the default.
 */
class FS_2_FourTabsStartFirstTest {

    @Test
    fun `FS-2 four tabs are Start, Live, Drives, Report in exact order`() {
        val expected = listOf(
            FreshTab.START,
            FreshTab.LIVE,
            FreshTab.DRIVES,
            FreshTab.REPORT
        )
        assertEquals("FreshTab entries must match exact 4 tabs in order", expected, FreshTab.entries)
    }

    @Test
    fun `FS-2 Start is the default tab`() {
        assertEquals("Start must be the default tab", FreshTab.START, FreshTab.DEFAULT)
    }

    @Test
    fun `FS-2 tab titles match the spec exactly`() {
        assertEquals("Start", FreshTab.START.title)
        assertEquals("Live", FreshTab.LIVE.title)
        assertEquals("Drives", FreshTab.DRIVES.title)
        assertEquals("Report", FreshTab.REPORT.title)
    }
}
