package com.spectraq.app.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SessionStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun testSessionStoreListsNewestFirst() {
        val root = tempFolder.root

        // Session A: older
        val logA = SessionLog(root, "job-A", "session-A", clock = { 10_000L })
        logA.writeReading("rpm", 800.0)
        logA.close()

        // Session B: newest
        val logB = SessionLog(root, "job-B", "session-B", clock = { 30_000L })
        logB.writeReading("rpm", 1200.0)
        logB.close()

        // Session C: in-between
        val logC = SessionLog(root, "job-C", "session-C", clock = { 20_000L })
        logC.writeReading("rpm", 1000.0)
        logC.close()

        val store = SessionStore(root)
        val sessions = store.list()

        assertEquals(3, sessions.size)
        // Newest first order: B (30_000), C (20_000), A (10_000)
        assertEquals("session-B", sessions[0].sessionId)
        assertEquals("job-B", sessions[0].jobId)
        assertEquals(30_000L, sessions[0].startedAt)

        assertEquals("session-C", sessions[1].sessionId)
        assertEquals("job-C", sessions[1].jobId)
        assertEquals(20_000L, sessions[1].startedAt)

        assertEquals("session-A", sessions[2].sessionId)
        assertEquals("job-A", sessions[2].jobId)
        assertEquals(10_000L, sessions[2].startedAt)

        for (s in sessions) {
            assertTrue(s.sizeBytes > 0)
            assertFalse(s.uploaded)
        }
    }

    @Test
    fun testLowSpaceWithInjectedSize() {
        val root = tempFolder.root
        val mb200 = 200L * 1024L * 1024L

        // Under 200 MB -> true
        var fakeSpace = mb200 - 1L
        val storeLow = SessionStore(root, usableSpace = { fakeSpace })
        assertTrue(storeLow.lowSpace())

        // Under 200 MB (100 MB) -> true
        fakeSpace = 100L * 1024L * 1024L
        assertTrue(storeLow.lowSpace())

        // Exactly 200 MB -> false
        fakeSpace = mb200
        val storeExact = SessionStore(root, usableSpace = { fakeSpace })
        assertFalse(storeExact.lowSpace())

        // Over 200 MB -> false
        fakeSpace = mb200 + 1024L * 1024L
        val storeHigh = SessionStore(root, usableSpace = { fakeSpace })
        assertFalse(storeHigh.lowSpace())
    }
}
