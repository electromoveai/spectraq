package com.spectraq.app.ui.fresh

import com.spectraq.app.coach.DriveComment
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Requirement FS-8: Replay strip places comment markers at their time share of the drive;
 * Play goes through comments in order.
 */
class FS_8_ReplayMarkersTest {

    @Test
    fun `FS-8 marker fraction for start, middle, and end`() {
        val start = 1000.0
        val end = 2000.0

        assertEquals(0.0f, markerFraction(1000.0, start, end), 0.001f)
        assertEquals(0.5f, markerFraction(1500.0, start, end), 0.001f)
        assertEquals(1.0f, markerFraction(2000.0, start, end), 0.001f)
    }

    @Test
    fun `FS-8 marker fraction clamps timestamps outside 0 to 1 range`() {
        val start = 1000.0
        val end = 2000.0

        assertEquals(0.0f, markerFraction(500.0, start, end), 0.001f)
        assertEquals(1.0f, markerFraction(2500.0, start, end), 0.001f)
    }

    @Test
    fun `FS-8 play order iterates comments sorted by t`() {
        val rawComments = listOf(
            DriveComment(id = "3", t = 1500.0, segT = 1500.0, rule = "harsh_brake", text = "Third", urgent = false, spoken = true, backfill = false),
            DriveComment(id = "1", t = 1100.0, segT = 1100.0, rule = "praise", text = "First", urgent = false, spoken = true, backfill = false),
            DriveComment(id = "4", t = 1900.0, segT = 1900.0, rule = "over_rev", text = "Fourth", urgent = false, spoken = false, backfill = false),
            DriveComment(id = "2", t = 1250.0, segT = 1250.0, rule = "harsh_accel", text = "Second", urgent = false, spoken = false, backfill = false)
        )

        val playOrder = rawComments.sortedBy { it.t }
        assertEquals(listOf("1", "2", "3", "4"), playOrder.map { it.id })
    }

    @Test
    fun `FS-8 commentMoment returns segT drive moment`() {
        val comment = DriveComment(
            id = "c1",
            t = 1792493956.0,    // 20 Oct 10:59:16 (backfill time)
            segT = 1792335213.0, // 18 Oct 14:53:33 (drive moment)
            rule = "harsh_brake",
            text = "Hard brake",
            urgent = false,
            spoken = true,
            backfill = true
        )
        assertEquals(1792335213.0, commentMoment(comment), 0.001)
    }

    @Test
    fun `FS-8 backfilled comment gets marker inside 0 to 1 at segT share`() {
        val start = 1000.0
        val end = 2000.0
        val backfilledComment = DriveComment(
            id = "c-backfill",
            t = 5000.0,          // t is well after drive end (2000.0)
            segT = 1250.0,       // segT is inside the drive at 25%
            rule = "harsh_brake",
            text = "Hard brake",
            urgent = false,
            spoken = true,
            backfill = true
        )

        val fraction = markerFraction(commentMoment(backfilledComment), start, end)
        assertEquals(0.25f, fraction, 0.001f)
    }

    @Test
    fun `FS-8 play order sorts by segT`() {
        val rawComments = listOf(
            DriveComment(id = "3", t = 1500.0, segT = 1500.0, rule = "harsh_brake", text = "Third", urgent = false, spoken = true, backfill = false),
            DriveComment(id = "1", t = 9999.0, segT = 1100.0, rule = "praise", text = "First (backfilled)", urgent = false, spoken = true, backfill = true),
            DriveComment(id = "4", t = 1900.0, segT = 1900.0, rule = "over_rev", text = "Fourth", urgent = false, spoken = false, backfill = false),
            DriveComment(id = "2", t = 8888.0, segT = 1250.0, rule = "harsh_accel", text = "Second (backfilled)", urgent = false, spoken = false, backfill = true)
        )

        val playOrder = rawComments.sortedBy { commentMoment(it) }
        assertEquals(listOf("1", "2", "3", "4"), playOrder.map { it.id })
    }
}
