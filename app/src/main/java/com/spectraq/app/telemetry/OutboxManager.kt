package com.spectraq.app.telemetry

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class OutboxEntryType {
    SEGMENT,
    SNAPSHOT
}

/**
 * Gzip compressed segment ready for upload or persistent caching.
 */
data class OutboxEntry(
    val segmentId: String,
    val sessionId: String,
    val compressedBytes: ByteArray,
    val rawByteSize: Int,
    val enqueuedEpochMs: Long = System.currentTimeMillis(),
    var retryCount: Int = 0,
    val rawJson: String = "",
    val type: OutboxEntryType = OutboxEntryType.SEGMENT
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as OutboxEntry
        return segmentId == other.segmentId
    }

    override fun hashCode(): Int = segmentId.hashCode()
}

/**
 * Manages the offline diagnostic telemetry queue with GZIP compression and
 * idempotent synchronization status.
 */
class OutboxManager {
    private val queue = ConcurrentLinkedQueue<OutboxEntry>()
    private val syncMutex = Mutex()
    private var _totalSnapshotsEnqueued = 0
    private var _totalSegmentsEnqueued = 0

    /**
     * Total number of diagnostic snapshots enqueued over the lifetime of this OutboxManager.
     */
    val totalSnapshotsEnqueued: Int
        get() = _totalSnapshotsEnqueued

    /**
     * Total number of telemetry segments enqueued over the lifetime of this OutboxManager.
     */
    val totalSegmentsEnqueued: Int
        get() = _totalSegmentsEnqueued

    /**
     * Number of segments waiting for cloud upload.
     */
    val pendingCount: Int
        get() = queue.size

    /**
     * Pending snapshot entries in the outbox queue.
     */
    val snapshotEntries: List<OutboxEntry>
        get() = queue.filter { it.type == OutboxEntryType.SNAPSHOT }

    /**
     * Pending segment entries in the outbox queue.
     */
    val segmentEntries: List<OutboxEntry>
        get() = queue.filter { it.type == OutboxEntryType.SEGMENT }

    /**
     * All pending entries in the outbox queue.
     */
    val allEntries: List<OutboxEntry>
        get() = queue.toList()

    /**
     * Compresses a JSON serialized segment with GZIP and enqueues it.
     */
    fun enqueue(
        segmentId: String,
        sessionId: String,
        jsonPayload: String,
        type: OutboxEntryType = OutboxEntryType.SEGMENT
    ): OutboxEntry {
        if (type == OutboxEntryType.SEGMENT) {
            _totalSegmentsEnqueued++
        }
        val rawBytes = jsonPayload.toByteArray(StandardCharsets.UTF_8)
        val compressedBytes = compressGzip(rawBytes)

        val entry = OutboxEntry(
            segmentId = segmentId,
            sessionId = sessionId,
            compressedBytes = compressedBytes,
            rawByteSize = rawBytes.size,
            rawJson = jsonPayload,
            type = type
        )
        queue.add(entry)
        return entry
    }

    /**
     * Compresses a JSON serialized diagnostic snapshot with GZIP and enqueues it.
     */
    fun enqueueSnapshot(
        snapshotId: String,
        sessionId: String,
        jsonPayload: String
    ): OutboxEntry {
        _totalSnapshotsEnqueued++
        return enqueue(
            segmentId = snapshotId,
            sessionId = sessionId,
            jsonPayload = jsonPayload,
            type = OutboxEntryType.SNAPSHOT
        )
    }

    /**
     * Drains pending entries in batch to an external uploader function.
     * Retains entries that fail to upload for subsequent retry.
     */
    suspend fun drainAndUpload(
        uploader: suspend (List<OutboxEntry>) -> Set<String>
    ): Int = syncMutex.withLock {
        if (queue.isEmpty()) return 0

        val snapshot = queue.toList()
        val acknowledgedIds = try {
            uploader(snapshot)
        } catch (e: Exception) {
            emptySet()
        }

        if (acknowledgedIds.isNotEmpty()) {
            queue.removeIf { it.segmentId in acknowledgedIds }
        }

        return acknowledgedIds.size
    }

    /**
     * Verifies if the outbox is completely clear (required for Mode 04 gate prerequisite).
     */
    fun isCompletelySynced(): Boolean = queue.isEmpty()

    private fun compressGzip(data: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(data) }
        return bos.toByteArray()
    }
}
