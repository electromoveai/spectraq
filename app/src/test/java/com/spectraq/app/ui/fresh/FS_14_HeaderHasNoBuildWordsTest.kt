package com.spectraq.app.ui.fresh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Requirement FS-14: Header has no build words: the header shows only "SpectraQ".
 * The version moves to the Start footer as "Version <VERSION_NAME>".
 */
class FS_14_HeaderHasNoBuildWordsTest {

    @Test
    fun `FS-14 header text shows only SpectraQ`() {
        val title = freshHeaderTitle()
        assertEquals("SpectraQ", title)
    }

    @Test
    fun `FS-14 header text has no build words or version`() {
        val title = freshHeaderTitle()
        val forbidden = listOf("build", "drive build", "1.", "v1", "version")
        for (word in forbidden) {
            assertFalse(
                "Header title must not contain '$word'. Found in '$title'",
                title.contains(word, ignoreCase = true)
            )
        }
    }

    @Test
    fun `FS-14 start footer version line formats as Version followed by version name`() {
        assertEquals("Version 1.3-drive", startFooterVersionText("1.3-drive"))
        assertEquals("Version 2.0.1", startFooterVersionText("2.0.1"))
    }
}
