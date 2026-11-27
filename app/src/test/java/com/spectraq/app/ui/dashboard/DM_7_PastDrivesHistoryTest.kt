package com.spectraq.app.ui.dashboard

import com.spectraq.app.coach.DriveSummary
import com.spectraq.app.coach.parseDriveDetailJson
import com.spectraq.app.coach.parseDrivesJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Requirement DM-7: history list parses API JSON and shows drives newest first.
 */
class DM_7_PastDrivesHistoryTest {

    @Test
    fun `DM-7 parseDrivesJson parses drives list and orders newest start first with correct fields`() {
        // Feeds a /coach/drives JSON with 3 drives in mixed order (one with null max_rpm)
        val jsonPayload = """
            {
                "drives": [
                    {
                        "log_id": "drive-older",
                        "start": 1792315183.1,
                        "end": 1792317806.9,
                        "minutes": 43.7,
                        "max_speed": 92.0,
                        "max_rpm": 5070.0,
                        "comment_count": 3
                    },
                    {
                        "log_id": "drive-newest",
                        "start": 1792400000.0,
                        "end": 1792403600.0,
                        "minutes": 60.0,
                        "max_speed": 105.5,
                        "max_rpm": null,
                        "comment_count": 7
                    },
                    {
                        "log_id": "drive-middle",
                        "start": 1792350000.0,
                        "end": 1792351800.0,
                        "minutes": 30.0,
                        "max_speed": 80.0,
                        "max_rpm": 4200.0,
                        "comment_count": 1
                    }
                ],
                "now": 1792405000.0
            }
        """.trimIndent()

        val drives = parseDrivesJson(jsonPayload)

        // Asserts parseDrivesJson returns them newest first (descending start)
        assertEquals(3, drives.size)

        // 1. Newest drive (start = 1792400000.0)
        val newest = drives[0]
        assertEquals("drive-newest", newest.logId)
        assertEquals(1792400000.0, newest.start, 0.001)
        assertEquals(1792403600.0, newest.end, 0.001)
        assertEquals(60.0, newest.minutes, 0.001)
        assertEquals(105.5, newest.maxSpeed!!, 0.001)
        assertNull("max_rpm should be null when payload specifies null", newest.maxRpm)
        assertEquals(7, newest.commentCount)

        // 2. Middle drive (start = 1792350000.0)
        val middle = drives[1]
        assertEquals("drive-middle", middle.logId)
        assertEquals(1792350000.0, middle.start, 0.001)
        assertEquals(1792351800.0, middle.end, 0.001)
        assertEquals(30.0, middle.minutes, 0.001)
        assertEquals(80.0, middle.maxSpeed!!, 0.001)
        assertEquals(4200.0, middle.maxRpm!!, 0.001)
        assertEquals(1, middle.commentCount)

        // 3. Older drive (start = 1792315183.1)
        val older = drives[2]
        assertEquals("drive-older", older.logId)
        assertEquals(1792315183.1, older.start, 0.001)
        assertEquals(1792317806.9, older.end, 0.001)
        assertEquals(43.7, older.minutes, 0.001)
        assertEquals(92.0, older.maxSpeed!!, 0.001)
        assertEquals(5070.0, older.maxRpm!!, 0.001)
        assertEquals(3, older.commentCount)
    }

    @Test
    fun `DM-7 parseDriveDetailJson parses detail with old entries missing seg_t and spoken`() {
        // Old entries missing seg_t, idx, spoken, backfill.
        // Provided in mixed time order to verify sorting by time.
        val jsonPayload = """
            {
                "summary": {
                    "log_id": "drive-sample",
                    "start": 1792315183.1,
                    "end": 1792317806.9,
                    "minutes": 43.7,
                    "max_speed": 92.0,
                    "max_rpm": null,
                    "comment_count": 3
                },
                "comments": [
                    {
                        "t": 1792316000.0,
                        "id": "c-old-1",
                        "rule": "harsh_brake",
                        "text": "Brake progressively into corner",
                        "urgent": false,
                        "log_id": "drive-sample"
                    },
                    {
                        "t": 1792315500.0,
                        "seg_t": 1792315490.0,
                        "idx": 45,
                        "id": "c-new-first",
                        "rule": "over_rev",
                        "text": "High revs. Shift up sooner.",
                        "urgent": true,
                        "log_id": "drive-sample",
                        "spoken": false,
                        "backfill": true
                    },
                    {
                        "t": 1792317000.0,
                        "id": "c-old-late",
                        "rule": "speeding",
                        "text": "Vehicle speed high",
                        "urgent": false,
                        "log_id": "drive-sample"
                    }
                ]
            }
        """.trimIndent()

        val (summary, comments) = parseDriveDetailJson(jsonPayload)

        // Summary assertions
        assertNotNull(summary)
        assertEquals("drive-sample", summary!!.logId)
        assertEquals(1792315183.1, summary.start, 0.001)
        assertEquals(1792317806.9, summary.end, 0.001)
        assertEquals(43.7, summary.minutes, 0.001)
        assertEquals(92.0, summary.maxSpeed!!, 0.001)
        assertNull("max_rpm is null", summary.maxRpm)
        assertEquals(3, summary.commentCount)

        // Comments assertions: 3 comments sorted chronologically by time
        assertEquals(3, comments.size)

        // 1st comment in time order: c-new-first (segT = 1792315490.0)
        val first = comments[0]
        assertEquals("c-new-first", first.id)
        assertEquals(1792315500.0, first.t, 0.001)
        assertEquals(1792315490.0, first.segT, 0.001)
        assertEquals("over_rev", first.rule)
        assertEquals("High revs. Shift up sooner.", first.text)
        assertTrue("urgent is true", first.urgent)
        assertFalse("spoken is false", first.spoken)
        assertTrue("backfill is true", first.backfill)

        // 2nd comment in time order: c-old-1 (missing seg_t -> falls back to t = 1792316000.0; missing spoken -> true)
        val second = comments[1]
        assertEquals("c-old-1", second.id)
        assertEquals(1792316000.0, second.t, 0.001)
        assertEquals("segT must fall back to t when seg_t is missing", 1792316000.0, second.segT, 0.001)
        assertEquals("harsh_brake", second.rule)
        assertEquals("Brake progressively into corner", second.text)
        assertFalse("urgent is false", second.urgent)
        assertTrue("spoken must default to true when missing in old entry", second.spoken)
        assertFalse("backfill must default to false when missing", second.backfill)

        // 3rd comment in time order: c-old-late (missing seg_t -> falls back to t = 1792317000.0; missing spoken -> true)
        val third = comments[2]
        assertEquals("c-old-late", third.id)
        assertEquals(1792317000.0, third.t, 0.001)
        assertEquals("segT must fall back to t when seg_t is missing", 1792317000.0, third.segT, 0.001)
        assertEquals("speeding", third.rule)
        assertEquals("Vehicle speed high", third.text)
        assertFalse("urgent is false", third.urgent)
        assertTrue("spoken must default to true when missing in old entry", third.spoken)
        assertFalse("backfill must default to false when missing", third.backfill)
    }

    @Test
    fun `DM-7 parseDrivesJson returns empty list on empty or invalid json`() {
        assertEquals(emptyList<DriveSummary>(), parseDrivesJson("""{"drives": []}"""))
        assertEquals(emptyList<DriveSummary>(), parseDrivesJson("""{}"""))
    }

    @Test
    fun `DM-7 parseDriveDetailJson handles missing summary or empty comments`() {
        val (summary, comments) = parseDriveDetailJson("""{"comments": []}""")
        assertNull(summary)
        assertTrue(comments.isEmpty())
    }

    @Test
    fun `DM-7 parseDrivesJson handles null or omitted max_speed and max_rpm`() {
        val jsonPayload = """
            {
                "drives": [
                    {
                        "log_id": "drive-null-metrics",
                        "start": 1792300000.0,
                        "end": 1792301000.0,
                        "minutes": 16.6,
                        "max_speed": null,
                        "comment_count": 0
                    }
                ]
            }
        """.trimIndent()
        val drives = parseDrivesJson(jsonPayload)
        assertEquals(1, drives.size)
        assertNull("maxSpeed must be null when null in JSON", drives[0].maxSpeed)
        assertNull("maxRpm must be null when omitted in JSON", drives[0].maxRpm)
        assertEquals(0, drives[0].commentCount)
    }

    @Test
    fun `DM-7 parseDriveDetailJson handles explicit spoken true and null seg_t`() {
        val jsonPayload = """
            {
                "summary": null,
                "comments": [
                    {
                        "t": 1792300100.0,
                        "seg_t": null,
                        "id": "c-explicit-spoken",
                        "rule": "good_shift",
                        "text": "Optimal gear selected",
                        "urgent": false,
                        "spoken": true
                    }
                ]
            }
        """.trimIndent()
        val (summary, comments) = parseDriveDetailJson(jsonPayload)
        assertNull(summary)
        assertEquals(1, comments.size)
        assertEquals(1792300100.0, comments[0].segT, 0.001)
        assertTrue(comments[0].spoken)
        assertFalse(comments[0].urgent)
    }
}
