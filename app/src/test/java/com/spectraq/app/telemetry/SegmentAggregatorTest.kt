package com.spectraq.app.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SegmentAggregatorTest {

    @Test
    fun `segment aggregates min avg max and last correctly across 10s window`() {
        val aggregator = SegmentAggregator(sessionId = "session-test-1", segmentDurationMs = 10_000L)

        // Record RPM samples: 1000, 2000, 3000
        aggregator.recordSample("rpm", 1000.0)
        aggregator.recordSample("rpm", 2000.0)
        aggregator.recordSample("rpm", 3000.0)

        // Record Speed samples: 40, 50
        aggregator.recordSample("speed", 40.0)
        aggregator.recordSample("speed", 50.0)

        // Record DTCs
        aggregator.recordDtcs(listOf("P0217"))

        val segment = aggregator.flushSegment()

        assertEquals("session-test-1", segment.sessionId)
        assertEquals(5, segment.sampleCount)
        assertEquals(listOf("P0217"), segment.dtcs)

        val rpmSummary = segment.metrics["rpm"]
        assertNotNull(rpmSummary)
        assertEquals(1000.0, rpmSummary!!.min, 0.001)
        assertEquals(2000.0, rpmSummary.avg, 0.001)
        assertEquals(3000.0, rpmSummary.max, 0.001)
        assertEquals(3000.0, rpmSummary.last, 0.001)

        val speedSummary = segment.metrics["speed"]
        assertNotNull(speedSummary)
        assertEquals(40.0, speedSummary!!.min, 0.001)
        assertEquals(45.0, speedSummary.avg, 0.001)
        assertEquals(50.0, speedSummary.max, 0.001)
        assertEquals(50.0, speedSummary.last, 0.001)
    }

    @Test
    fun `absence invariant - unread metrics are omitted from segment never defaulted to 0`() {
        val aggregator = SegmentAggregator(sessionId = "session-test-2")

        // Coolant is missing / null
        aggregator.recordSample("coolant", null)
        aggregator.recordSample("rpm", 1500.0)

        val segment = aggregator.flushSegment()

        assertNull("Missing metric must be omitted or null, never 0.0", segment.metrics["coolant"])
        assertNotNull(segment.metrics["rpm"])
    }

    @Test
    fun `purges raw buffer upon flushing segment`() {
        val aggregator = SegmentAggregator(sessionId = "session-test-3")
        aggregator.recordSample("rpm", 1200.0)

        val seg1 = aggregator.flushSegment()
        assertEquals(1, seg1.sampleCount)

        // Second flush immediately after should be clean
        val seg2 = aggregator.flushSegment()
        assertEquals(0, seg2.sampleCount)
        assertTrue(seg2.metrics.isEmpty())
        assertTrue(seg2.dtcs.isEmpty())
    }
}
