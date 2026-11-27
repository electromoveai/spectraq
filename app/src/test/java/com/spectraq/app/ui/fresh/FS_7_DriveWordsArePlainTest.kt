package com.spectraq.app.ui.fresh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Requirement FS-7: Drive words and tags per §5.4; "1 comment" singular; "not spoken".
 */
class FS_7_DriveWordsArePlainTest {

    @Test
    fun `FS-7 each raw rule maps to plain words`() {
        assertEquals("Hard brake", ruleWords("harsh_brake"))
        assertEquals("Hard brake", ruleWords("harsh_braking"))

        assertEquals("Quick start", ruleWords("harsh_accel"))
        assertEquals("Quick start", ruleWords("harsh_acceleration"))

        assertEquals("High revs", ruleWords("over_rev"))
        assertEquals("High revs", ruleWords("over_revving"))

        assertEquals("Good driving", ruleWords("praise"))
        assertEquals("Good driving", ruleWords("smooth_driving"))

        assertEquals("Drive summary", ruleWords("stop_summary"))

        assertEquals("Engine hot", ruleWords("urgent_coolant"))
        assertEquals("Battery low", ruleWords("urgent_battery"))
        assertEquals("Fault code", ruleWords("urgent_fault"))
    }

    @Test
    fun `FS-7 unknown rule capitalizes first letter and replaces underscores with space`() {
        assertEquals("Lane drift", ruleWords("lane_drift"))
        assertEquals("Cornering fast", ruleWords("cornering_fast"))
    }

    @Test
    fun `FS-7 comment count text distinguishes singular from plural`() {
        assertEquals("1 comment", commentCountText(1))
        assertEquals("0 comments", commentCountText(0))
        assertEquals("5 comments", commentCountText(5))
        assertNotEquals("1 comments", commentCountText(1))
    }

    @Test
    fun `FS-7 drive tags standing for speed under 5 or null`() {
        assertEquals("standing", driveTag(maxSpeed = null, minutes = 10.0))
        assertEquals("standing", driveTag(maxSpeed = 4.0, minutes = 10.0))
        assertEquals("standing", driveTag(maxSpeed = 0.0, minutes = 1.0))
    }

    @Test
    fun `FS-7 drive tags short for minutes under 2 and speed at least 5`() {
        assertEquals("short", driveTag(maxSpeed = 18.0, minutes = 1.5))
        assertEquals("short", driveTag(maxSpeed = 60.0, minutes = 0.8))
    }

    @Test
    fun `FS-7 drive tags null for normal drives`() {
        assertNull(driveTag(maxSpeed = 66.0, minutes = 43.7))
        assertNull(driveTag(maxSpeed = 30.0, minutes = 2.0))
    }

    @Test
    fun `FS-7 drive row subtitle shows en dash for null speed or rpm`() {
        assertEquals(
            "Top speed – · top rpm – · 1 comment",
            driveRowSubtitle(maxSpeed = null, maxRpm = null, commentCount = 1)
        )
        assertEquals(
            "Top speed 66 km/h · top 5070 rpm · 5 comments",
            driveRowSubtitle(maxSpeed = 66.0, maxRpm = 5070.0, commentCount = 5)
        )
    }

    @Test
    fun `FS-7 coach text normalizes kmh to km per h`() {
        assertEquals(
            "Speed reached 65 km/h on highway",
            cleanCoachText("Speed reached 65 kmh on highway")
        )
    }

    @Test
    fun `FS-7 drive detail message when failed shows cant-reach text and never no-comments`() {
        val msg = driveDetailMessage(loading = false, failed = true, commentCount = 0)
        assertEquals("Can't reach the workshop. Check the phone's internet, then tap Retry.", msg)
        assertNotEquals("No coach comments on this drive. Smooth driving, or the coach was off.", msg)

        val msgWithComments = driveDetailMessage(loading = false, failed = true, commentCount = 3)
        assertEquals("Can't reach the workshop. Check the phone's internet, then tap Retry.", msgWithComments)
        assertNotEquals("No coach comments on this drive. Smooth driving, or the coach was off.", msgWithComments)
    }

    @Test
    fun `FS-7 drive detail message when loading shows loading text`() {
        assertEquals("Loading coach comments…", driveDetailMessage(loading = true, failed = false, commentCount = 0))
        assertEquals("Loading coach comments…", driveDetailMessage(loading = true, failed = false, commentCount = 5))
    }

    @Test
    fun `FS-7 drive detail message when 0 comments and not failed shows no-comments text`() {
        assertEquals(
            "No coach comments on this drive. Smooth driving, or the coach was off.",
            driveDetailMessage(loading = false, failed = false, commentCount = 0)
        )
    }

    @Test
    fun `FS-7 drive detail message when greater than 0 comments returns null`() {
        assertNull(driveDetailMessage(loading = false, failed = false, commentCount = 1))
        assertNull(driveDetailMessage(loading = false, failed = false, commentCount = 5))
    }
}
