package com.spectraq.app.telemetry

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream

class OutboxManagerTest {

    @Test
    fun `enqueues segment and compresses with GZIP`() {
        val outbox = OutboxManager()
        val jsonPayload = """{"sessionId":"test-session","metrics":{"rpm":{"avg":2200.0}}}"""

        val entry = outbox.enqueue("seg-001", "test-session", jsonPayload)

        assertEquals("seg-001", entry.segmentId)
        assertEquals(1, outbox.pendingCount)
        assertFalse(outbox.isCompletelySynced())

        // Verify GZIP decompression reproduces original JSON
        val decompressed = GZIPInputStream(ByteArrayInputStream(entry.compressedBytes))
            .bufferedReader(StandardCharsets.UTF_8)
            .readText()
        assertEquals(jsonPayload, decompressed)
    }

    @Test
    fun `drainAndUpload removes acknowledged segments and preserves failures`() = runTest {
        val outbox = OutboxManager()
        outbox.enqueue("seg-001", "session-1", "payload-1")
        outbox.enqueue("seg-002", "session-1", "payload-2")

        assertEquals(2, outbox.pendingCount)

        // Simulate cloud uploader that only acknowledges seg-001
        val drained = outbox.drainAndUpload { entries ->
            setOf("seg-001")
        }

        assertEquals(1, drained)
        assertEquals(1, outbox.pendingCount)
        assertFalse(outbox.isCompletelySynced())

        // Drain the remaining segment
        outbox.drainAndUpload { entries ->
            entries.map { it.segmentId }.toSet()
        }

        assertEquals(0, outbox.pendingCount)
        assertTrue(outbox.isCompletelySynced())
    }

    @Test
    fun `enqueues snapshot and compresses with GZIP`() {
        val outbox = OutboxManager()
        val snapshotId = "snap-uuid-999"
        val jsonPayload = """{"snapshot_id":"$snapshotId","mil_on":true,"stored_codes":["P0217"]}"""

        val entry = outbox.enqueueSnapshot(snapshotId, "session-snap", jsonPayload)

        assertEquals(snapshotId, entry.segmentId)
        assertEquals("session-snap", entry.sessionId)
        assertEquals(OutboxEntryType.SNAPSHOT, entry.type)
        assertEquals(1, outbox.pendingCount)

        // Verify GZIP decompression reproduces original snapshot JSON
        val decompressed = GZIPInputStream(ByteArrayInputStream(entry.compressedBytes))
            .bufferedReader(StandardCharsets.UTF_8)
            .readText()
        assertEquals(jsonPayload, decompressed)
    }

    @Test
    fun `outbox retry keeps the same snapshot_id across failed upload attempts`() = runTest {
        val outbox = OutboxManager()
        val initialSnapshotId = "snapshot-uuid-fixed-1234"
        val payload = """{"snapshot_id":"$initialSnapshotId","mil_on":true}"""

        outbox.enqueueSnapshot(initialSnapshotId, "session-1", payload)
        assertEquals(1, outbox.pendingCount)

        val seenSnapshotIds = mutableListOf<String>()

        // 1st attempt: simulate network failure (returns empty set of acknowledged IDs)
        val drained1 = outbox.drainAndUpload { entries ->
            for (e in entries) {
                seenSnapshotIds.add(e.segmentId)
            }
            emptySet() // failed upload
        }
        assertEquals(0, drained1)
        assertEquals(1, outbox.pendingCount)
        assertEquals(1, seenSnapshotIds.size)
        assertEquals(initialSnapshotId, seenSnapshotIds[0])

        // 2nd attempt (retry): verify the exact same snapshot_id is retried
        val drained2 = outbox.drainAndUpload { entries ->
            for (e in entries) {
                seenSnapshotIds.add(e.segmentId)
            }
            setOf(initialSnapshotId) // success on retry
        }
        assertEquals(1, drained2)
        assertEquals(0, outbox.pendingCount)
        assertEquals(2, seenSnapshotIds.size)
        assertEquals(initialSnapshotId, seenSnapshotIds[1])
        assertTrue(outbox.isCompletelySynced())
    }
}
