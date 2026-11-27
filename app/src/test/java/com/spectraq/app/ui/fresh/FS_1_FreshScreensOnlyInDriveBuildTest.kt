package com.spectraq.app.ui.fresh

import com.spectraq.app.BuildConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Requirement FS-1: Fresh screens show only when BuildConfig.FRESH_SCREENS is true:
 * true in `drive`, false in `debug` and `release`. The normal app's screens are unchanged.
 */
class FS_1_FreshScreensOnlyInDriveBuildTest {

    @Test
    fun `FS-1 debug test build has FRESH_SCREENS set to false`() {
        assertFalse(
            "BuildConfig.FRESH_SCREENS must be false in debug unit test build",
            BuildConfig.FRESH_SCREENS
        )
    }

    @Test
    fun `FS-1 Navigation entry for Main checks BuildConfig FRESH_SCREENS`() {
        val candidatePaths = listOf(
            File("src/main/java/com/spectraq/app/Navigation.kt"),
            File("app/src/main/java/com/spectraq/app/Navigation.kt"),
            File("mobile/app/src/main/java/com/spectraq/app/Navigation.kt")
        )
        val navFile = candidatePaths.firstOrNull { it.exists() }
        assertTrue("Navigation.kt must exist", navFile != null && navFile.exists())

        val content = navFile!!.readText(Charsets.UTF_8)
        assertTrue(
            "Navigation.kt must branch on BuildConfig.FRESH_SCREENS",
            content.contains("if (BuildConfig.FRESH_SCREENS)")
        )
        assertTrue(
            "Navigation.kt must call FreshApp when flag is true",
            content.contains("FreshApp")
        )
        assertTrue(
            "Navigation.kt must call LiveTelemetryScreen when flag is false",
            content.contains("LiveTelemetryScreen")
        )
    }
}
