package com.spectraq.app.telemetry

import java.util.UUID

/**
 * Metric summary aggregate over a 10-second tumbling slice.
 */
data class MetricSummary(
    val min: Double,
    val avg: Double,
    val max: Double,
    val last: Double
)

data class TelemetrySegment(
    val segmentId: String = UUID.randomUUID().toString(),
    val sessionId: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val sampleCount: Int,
    val metrics: Map<String, MetricSummary>,
    val dtcs: List<String>
) {
    /**
     * Serializes this single segment into backend IngestSegmentsPayload JSON format.
     */
    fun toIngestPayloadJson(segmentIdx: Int = 0): String {
        val signalsJson = metrics.entries.joinToString(",") { (key, stats) ->
            "\"$key\":{\"min\":${stats.min},\"avg\":${stats.avg},\"max\":${stats.max},\"last\":${stats.last},\"sample_count\":$sampleCount}"
        }
        val dtcsJson = dtcs.joinToString(",") { "\"$it\"" }
        return """{"recording_id":"$sessionId","segments":[{"idx":$segmentIdx,"start_epoch_ms":$startEpochMs,"end_epoch_ms":$endEpochMs,"signals":{$signalsJson},"new_codes":[$dtcsJson]}]}"""
    }

    /**
     * Serializes this segment item as an element of the "segments" list in IngestSegmentsPayload.
     */
    fun toSegmentItemJson(segmentIdx: Int = 0): String {
        val signalsJson = metrics.entries.joinToString(",") { (key, stats) ->
            "\"$key\":{\"min\":${stats.min},\"avg\":${stats.avg},\"max\":${stats.max},\"last\":${stats.last},\"sample_count\":$sampleCount}"
        }
        val dtcsJson = dtcs.joinToString(",") { "\"$it\"" }
        return """{"idx":$segmentIdx,"start_epoch_ms":$startEpochMs,"end_epoch_ms":$endEpochMs,"signals":{$signalsJson},"new_codes":[$dtcsJson]}"""
    }

    companion object {
        fun batchToIngestPayloadJson(recordingId: String, itemsJson: List<String>): String {
            return """{"recording_id":"$recordingId","segments":[${itemsJson.joinToString(",")}]}"""
        }
    }
}

/**
 * In-memory buffer collecting raw samples and flushing 10-second tumbling segments.
 * Adheres strictly to the absence rule: missing PIDs are omitted, never defaulted to 0.0.
 */
class SegmentAggregator(
    val sessionId: String,
    val segmentDurationMs: Long = 10_000L,
    initialStartEpochMs: Long = System.currentTimeMillis()
) {
    private var windowStartMs: Long = initialStartEpochMs
    private val rawSamples = mutableMapOf<String, MutableList<Double>>()
    private val observedDtcs = mutableSetOf<String>()
    private var totalSampleTicks: Int = 0

    /**
     * Purges raw sample buffer and resets window start time.
     */
    fun clear(startEpochMs: Long = System.currentTimeMillis()) {
        rawSamples.clear()
        observedDtcs.clear()
        totalSampleTicks = 0
        windowStartMs = startEpochMs
    }

    /**
     * Records an instantaneous PID sample. Null values are strictly ignored.
     */
    fun recordSample(metricKey: String, value: Double?) {
        if (value != null) {
            rawSamples.getOrPut(metricKey) { mutableListOf() }.add(value)
        }
        totalSampleTicks++
    }

    /**
     * Records detected trouble codes for inclusion in the segment.
     */
    fun recordDtcs(codes: List<String>) {
        observedDtcs.addAll(codes)
    }

    /**
     * Checks if the 10-second tumbling window has elapsed.
     */
    fun isWindowElapsed(nowMs: Long = System.currentTimeMillis()): Boolean {
        return (nowMs - windowStartMs) >= segmentDurationMs
    }

    /**
     * Closes the current 10-second tumbling window, computes `{min, avg, max, last}`,
     * purges raw in-memory samples, and starts the next window.
     */
    fun flushSegment(nowMs: Long = System.currentTimeMillis()): TelemetrySegment {
        val windowEndMs = nowMs

        val summaryMetrics = mutableMapOf<String, MetricSummary>()
        for ((metricKey, values) in rawSamples) {
            if (values.isNotEmpty()) {
                val min = values.minOrNull() ?: 0.0
                val max = values.maxOrNull() ?: 0.0
                val avg = values.average()
                val last = values.last()
                summaryMetrics[metricKey] = MetricSummary(min = min, avg = avg, max = max, last = last)
            }
        }

        val segment = TelemetrySegment(
            sessionId = sessionId,
            startEpochMs = windowStartMs,
            endEpochMs = windowEndMs,
            sampleCount = totalSampleTicks,
            metrics = summaryMetrics,
            dtcs = observedDtcs.toList()
        )

        // Reset for the next tumbling window
        rawSamples.clear()
        observedDtcs.clear()
        totalSampleTicks = 0
        windowStartMs = windowEndMs

        return segment
    }
}
