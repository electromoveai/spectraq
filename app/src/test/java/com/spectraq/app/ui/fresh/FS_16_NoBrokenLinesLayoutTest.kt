package com.spectraq.app.ui.fresh

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Requirement FS-16: No broken lines on 1080 px wide phone.
 * LiveScreen top row: left text gets weight(1f), adapter name gets maxLines = 1, overflow = TextOverflow.Ellipsis, 12 dp start padding.
 * JobPickerDialog: car name gets weight(1f), maxLines = 1, ellipsis; regNo gets maxLines = 1, softWrap = false, 8 dp start padding.
 */
class FS_16_NoBrokenLinesLayoutTest {

    @Test
    fun `FS-16 LiveScreen top row allocates weight to left text and single-line ellipsis to adapter name`() {
        val candidatePaths = listOf(
            File("src/main/java/com/spectraq/app/ui/fresh/LiveScreen.kt"),
            File("app/src/main/java/com/spectraq/app/ui/fresh/LiveScreen.kt"),
            File("mobile/app/src/main/java/com/spectraq/app/ui/fresh/LiveScreen.kt")
        )
        val file = candidatePaths.firstOrNull { it.exists() }
        assertTrue("LiveScreen.kt must exist", file != null && file.exists())

        val content = file!!.readText(Charsets.UTF_8)
        assertTrue(
            "LiveScreen top row left text must have weight(1f)",
            content.contains("Modifier.weight(1f)") || content.contains("weight(1f)")
        )
        assertTrue(
            "LiveScreen top row adapter name must have 12 dp start padding",
            content.contains("12.dp")
        )
        assertTrue(
            "LiveScreen adapter name must have maxLines = 1",
            content.contains("maxLines = 1")
        )
        assertTrue(
            "LiveScreen adapter name must have TextOverflow.Ellipsis",
            content.contains("TextOverflow.Ellipsis")
        )
    }

    @Test
    fun `FS-16 JobPickerDialog car name has weight and regNo does not break lines`() {
        val candidatePaths = listOf(
            File("src/main/java/com/spectraq/app/ui/dashboard/JobPickerDialog.kt"),
            File("app/src/main/java/com/spectraq/app/ui/dashboard/JobPickerDialog.kt"),
            File("mobile/app/src/main/java/com/spectraq/app/ui/dashboard/JobPickerDialog.kt")
        )
        val file = candidatePaths.firstOrNull { it.exists() }
        assertTrue("JobPickerDialog.kt must exist", file != null && file.exists())

        val content = file!!.readText(Charsets.UTF_8)
        assertTrue(
            "JobPickerDialog car name must have weight(1f)",
            content.contains("Modifier.weight(1f)") || content.contains("weight(1f)")
        )
        assertTrue(
            "JobPickerDialog regNo must have softWrap = false",
            content.contains("softWrap = false")
        )
        assertTrue(
            "JobPickerDialog regNo must have 8 dp start padding",
            content.contains("8.dp")
        )
    }
}
