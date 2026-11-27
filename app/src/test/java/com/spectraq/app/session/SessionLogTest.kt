package com.spectraq.app.session

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SessionLogTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun testHeaderAndReadingsReadBack() {
        var now = 1_700_000_000_000L
        val log = SessionLog(
            rootDir = tempFolder.root,
            jobId = "job-101",
            sessionId = "session-202",
            clock = { now },
            device = "OBDLink MX+"
        )

        now += 100
        log.writeReading("rpm", 2500.0)
        now += 100
        log.writeReading("speed", 60.0)
        log.close()

        val lines = log.readLines()
        assertEquals(3, lines.size)

        // 1. Header
        val header = JSONObject(lines[0])
        assertEquals("h", header.getString("k"))
        assertEquals(1, header.getInt("v"))
        assertEquals("job-101", header.getString("job"))
        assertEquals("session-202", header.getString("session"))
        assertEquals("OBDLink MX+", header.getString("device"))
        assertEquals(1_700_000_000_000L, header.getLong("started"))

        // 2. Reading RPM
        val rpmObj = JSONObject(lines[1])
        assertEquals("r", rpmObj.getString("k"))
        assertEquals("rpm", rpmObj.getString("s"))
        assertEquals(2500.0, rpmObj.getDouble("v"), 0.001)
        assertEquals(1_700_000_000_100L, rpmObj.getLong("t"))

        // 3. Reading Speed
        val speedObj = JSONObject(lines[2])
        assertEquals("r", speedObj.getString("k"))
        assertEquals("speed", speedObj.getString("s"))
        assertEquals(60.0, speedObj.getDouble("v"), 0.001)
        assertEquals(1_700_000_000_200L, speedObj.getLong("t"))
    }

    @Test
    fun testCrashSafetyDropsAtMostLastSecond() {
        var now = 10_000L
        val log = SessionLog(
            rootDir = tempFolder.root,
            jobId = "job-crash",
            sessionId = "session-crash",
            clock = { now },
            device = "ELM327"
        )

        // t=10_000: reading 1
        log.writeReading("rpm", 1000.0)

        // t=10_500: reading 2
        now = 10_500L
        log.writeReading("rpm", 1100.0)

        // t=11_000: 1.0s passed since start (10_000) -> triggers flush
        now = 11_000L
        log.writeReading("rpm", 1200.0)

        // t=11_500: reading 4
        now = 11_500L
        log.writeReading("rpm", 1300.0)

        // t=12_000: 1.0s passed since last flush (11_000) -> triggers flush
        now = 12_000L
        log.writeReading("rpm", 1400.0)

        // t=12_500: reading 6
        now = 12_500L
        log.writeReading("rpm", 1500.0)

        // t=13_000: 1.0s passed since last flush (12_000) -> triggers flush
        now = 13_000L
        log.writeReading("rpm", 1600.0)

        // t=13_400: only 400ms passed since last flush (13_000)
        now = 13_400L
        log.writeReading("rpm", 1700.0)

        // Simulated crash: DROP the writer without calling close()
        // Do NOT call log.close()

        val linesOnDisk = log.readLines()
        // Header + readings at 10000, 10500, 11000, 11500, 12000, 12500, 13000 = 8 lines
        assertEquals(8, linesOnDisk.size)

        // Verify the last line written to disk is the one from t=13_000
        val lastLineObj = JSONObject(linesOnDisk.last())
        assertEquals("rpm", lastLineObj.getString("s"))
        assertEquals(1600.0, lastLineObj.getDouble("v"), 0.001)
        assertEquals(13_000L, lastLineObj.getLong("t"))

        // Meta file was written on the 13_000 flush and endedAt is null because session never closed
        val meta = log.readMeta()
        assertNotNull(meta)
        assertNull(meta?.endedAt)
        assertEquals(8L, meta?.lines)
    }

    @Test
    fun testAbsentReadingWritesNoLine() {
        val log = SessionLog(
            rootDir = tempFolder.root,
            jobId = "job-absent",
            sessionId = "session-absent",
            clock = { 5000L }
        )

        log.writeReading("load", null)
        log.writeReading("maf", null)
        log.writeReading("timing", null)
        log.close()

        val lines = log.readLines()
        assertEquals(1, lines.size) // Only header line
        val header = JSONObject(lines[0])
        assertEquals("h", header.getString("k"))
    }

    @Test
    fun testMetaJsonEndedAtSetOnClose() {
        var now = 20_000L
        val log = SessionLog(
            rootDir = tempFolder.root,
            jobId = "job-meta",
            sessionId = "session-meta",
            clock = { now }
        )

        // Check meta while still open
        val metaWhileOpen = log.readMeta()
        assertNotNull(metaWhileOpen)
        assertNull(metaWhileOpen?.endedAt)
        assertEquals(20_000L, metaWhileOpen?.startedAt)

        now = 25_500L
        log.close()

        val metaAfterClose = log.readMeta()
        assertNotNull(metaAfterClose)
        assertEquals(25_500L, metaAfterClose?.endedAt)
        assertEquals(20_000L, metaAfterClose?.startedAt)
        assertTrue(metaAfterClose!!.lines >= 1)
        assertTrue(metaAfterClose.bytes > 0)
        assertEquals(false, metaAfterClose.uploaded)
    }
}
