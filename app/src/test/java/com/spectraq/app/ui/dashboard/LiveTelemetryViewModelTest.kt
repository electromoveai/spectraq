package com.spectraq.app.ui.dashboard

import com.spectraq.app.obd.ObdTransport
import com.spectraq.app.obd.fake.FakeAdapter
import com.spectraq.app.telemetry.OutboxEntryType
import com.spectraq.app.telemetry.OutboxManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import com.spectraq.app.network.ApiResult
import com.spectraq.app.network.DiagnosticFinding
import com.spectraq.app.network.VisitReport
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LiveTelemetryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `demo session does not take or enqueue any snapshot`() = runTest {
        val outbox = OutboxManager()
        val fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = true)
        val viewModel = LiveTelemetryViewModel(
            fakeAdapter = fakeAdapter,
            outbox = outbox,
            autoStartDemo = true,
            autoFetchJob = false,
            autoSyncOutbox = false
        )

        // Advance virtual time to let demo initialization and polling ticks execute
        testScheduler.advanceTimeBy(1000L)

        // Demo mode invariants
        assertTrue(viewModel.uiState.value.isDemoMode)
        assertFalse(viewModel.uiState.value.snapshotSent)
        assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)

        // Demo mode still displays live values and DTCs on screen
        assertTrue(viewModel.uiState.value.dtcs.isNotEmpty())
        assertEquals(listOf("P0217"), viewModel.uiState.value.dtcs)

        // Outbox must contain ZERO snapshots
        assertEquals(0, outbox.totalSnapshotsEnqueued)
        assertEquals(0, outbox.snapshotEntries.size)

        // Advance through multiple additional polling cycles (past step 25, 50, etc.)
        testScheduler.advanceTimeBy(10_000L)

        // Still nothing enqueued
        assertEquals(0, outbox.totalSnapshotsEnqueued)
        assertEquals(0, outbox.snapshotEntries.size)

        viewModel.disconnect()
    }

    @Test
    fun `real session takes and enqueues exactly one snapshot`() = runTest {
        val outbox = OutboxManager()
        val realAdapter = BenchCarTransport()
        val viewModel = LiveTelemetryViewModel(
            outbox = outbox,
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = false
        )

        // Connect to real vehicle adapter
        viewModel.connectRealAdapter(realAdapter, "Bench Car ELM327")
        testScheduler.advanceTimeBy(500L)

        // Real connection invariants
        assertFalse(viewModel.uiState.value.isDemoMode)
        assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)
        assertEquals(listOf("P0301"), viewModel.uiState.value.dtcs)

        // Exactly one snapshot must be enqueued
        assertEquals(1, outbox.totalSnapshotsEnqueued)
        assertEquals(1, outbox.snapshotEntries.size)

        val snapshot = outbox.snapshotEntries.first()
        assertEquals(OutboxEntryType.SNAPSHOT, snapshot.type)
        // Verify real bench car DTC is present
        assertTrue(snapshot.rawJson.contains("P0301"))
        assertFalse(snapshot.rawJson.contains("P0217"))

        // Advance virtual time across multiple subsequent DTC polling intervals
        testScheduler.advanceTimeBy(10_000L)

        // Retains exactly one snapshot (never duplicates in same real session)
        assertEquals(1, outbox.totalSnapshotsEnqueued)
        assertEquals(1, outbox.snapshotEntries.size)

        viewModel.disconnect()
    }

    @Test
    fun `switching from demo to real enqueues exactly one snapshot which is the real one`() = runTest {
        val outbox = OutboxManager()
        val fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = true)
        val realAdapter = BenchCarTransport()
        val viewModel = LiveTelemetryViewModel(
            fakeAdapter = fakeAdapter,
            outbox = outbox,
            autoStartDemo = true,
            autoFetchJob = false,
            autoSyncOutbox = false
        )

        // 1. App starts in demo mode
        testScheduler.advanceTimeBy(1000L)
        assertTrue(viewModel.uiState.value.isDemoMode)
        assertEquals(0, outbox.totalSnapshotsEnqueued)
        assertEquals(0, outbox.snapshotEntries.size)

        // 2. Mechanic switches connection from demo simulator to real Bluetooth adapter
        viewModel.connectRealAdapter(realAdapter, "Bench Car ELM327")
        testScheduler.advanceTimeBy(500L)

        // 3. Invariants after switching: real mode active, exactly one snapshot enqueued
        assertFalse(viewModel.uiState.value.isDemoMode)
        assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)
        assertEquals(1, outbox.totalSnapshotsEnqueued)
        assertEquals(1, outbox.snapshotEntries.size)

        // 4. Verify the snapshot is the real car's snapshot (NOT the fake adapter demo values)
        val snapshot = outbox.snapshotEntries.first()
        assertEquals(OutboxEntryType.SNAPSHOT, snapshot.type)
        assertTrue("Expected snapshot to contain real DTC P0301", snapshot.rawJson.contains("P0301"))
        assertFalse("Snapshot must not contain fake DTC P0217", snapshot.rawJson.contains("P0217"))

        // Verify bench car freeze frame values are present instead of FakeAdapter values:
        // Bench car: MAP 60, MAF 8.5, Throttle 12.5
        // FakeAdapter: MAP 33, MAF 3.2, Throttle 14.1
        assertTrue(snapshot.rawJson.contains(""""obd2.intake_pressure":60"""))
        assertTrue(snapshot.rawJson.contains(""""obd2.maf":8.5"""))
        assertFalse(snapshot.rawJson.contains(""""obd2.intake_pressure":33"""))
        assertFalse(snapshot.rawJson.contains(""""obd2.maf":3.2"""))

        // 5. Polling continues during the real drive: verify no additional snapshot is taken
        testScheduler.advanceTimeBy(10_000L)
        assertEquals(1, outbox.totalSnapshotsEnqueued)
        assertEquals(1, outbox.snapshotEntries.size)

        viewModel.disconnect()
    }

    @Test
    fun `failed upload retries reuse the exact same snapshot_id`() = runTest {
        val outbox = OutboxManager()
        val realAdapter = BenchCarTransport()
        val viewModel = LiveTelemetryViewModel(
            outbox = outbox,
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = false
        )

        viewModel.connectRealAdapter(realAdapter, "Bench Car")
        testScheduler.advanceTimeBy(500L)

        assertEquals(1, outbox.snapshotEntries.size)
        val initialSnapshotId = outbox.snapshotEntries.first().segmentId

        val seenSnapshotIds = mutableListOf<String>()

        // 1st attempt: simulate network upload failure
        val drained1 = outbox.drainAndUpload { entries ->
            entries.forEach { seenSnapshotIds.add(it.segmentId) }
            emptySet() // upload failed
        }
        assertEquals(0, drained1)
        assertEquals(1, outbox.snapshotEntries.size)
        assertEquals(initialSnapshotId, seenSnapshotIds[0])

        // 2nd attempt: retry reuses same snapshot_id
        val drained2 = outbox.drainAndUpload { entries ->
            entries.forEach { seenSnapshotIds.add(it.segmentId) }
            setOf(initialSnapshotId) // success
        }
        assertEquals(1, drained2)
        assertEquals(0, outbox.snapshotEntries.size)
        assertEquals(2, seenSnapshotIds.size)
        assertEquals(initialSnapshotId, seenSnapshotIds[1])

        viewModel.disconnect()
    }

    @Test
    fun `demo session enqueues zero segments`() = runTest {
        val outbox = OutboxManager()
        val fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = true)
        val viewModel = LiveTelemetryViewModel(
            fakeAdapter = fakeAdapter,
            outbox = outbox,
            autoStartDemo = true,
            autoFetchJob = false,
            autoSyncOutbox = false,
            clock = { testScheduler.currentTime }
        )

        try {
            // Advance through multiple 10s windows in demo mode
            testScheduler.advanceTimeBy(25_000L)

            // Demo mode invariants: values still show on screen and are aggregated locally
            assertTrue(viewModel.uiState.value.isDemoMode)
            assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)
            assertTrue(viewModel.uiState.value.rpm != null && viewModel.uiState.value.rpm!! > 0)
            assertTrue(viewModel.uiState.value.speed != null)
            assertTrue(viewModel.uiState.value.throttle != null)
            assertEquals(listOf("P0217"), viewModel.uiState.value.dtcs)

            // Zero segments or snapshots enqueued to outbox for upload
            assertEquals(0, outbox.totalSegmentsEnqueued)
            assertEquals(0, outbox.segmentEntries.size)
            assertEquals(0, outbox.totalSnapshotsEnqueued)
            assertEquals(0, outbox.snapshotEntries.size)
            assertEquals(0, outbox.pendingCount)
            assertEquals(0, viewModel.uiState.value.segmentCount)
            assertEquals(0, viewModel.uiState.value.outboxPendingCount)
        } finally {
            viewModel.disconnect()
        }
    }

    @Test
    fun `real session enqueues segments`() = runTest {
        val outbox = OutboxManager()
        val realAdapter = BenchCarTransport()
        val viewModel = LiveTelemetryViewModel(
            outbox = outbox,
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = false,
            clock = { testScheduler.currentTime }
        )

        try {
            viewModel.connectRealAdapter(realAdapter, "Bench Car ELM327")
            testScheduler.advanceTimeBy(500L)

            val activeSessionId = viewModel.uiState.value.activeSessionId
            assertFalse(viewModel.uiState.value.isDemoMode)
            assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)

            // Advance past one 10s segment window
            testScheduler.advanceTimeBy(10_000L)

            // Invariants: exactly 1 segment enqueued
            assertEquals(1, outbox.totalSegmentsEnqueued)
            assertEquals(1, outbox.segmentEntries.size)
            assertEquals(1, viewModel.uiState.value.segmentCount)

            val entry = outbox.segmentEntries.first()
            assertEquals(activeSessionId, entry.sessionId)
            assertEquals(OutboxEntryType.SEGMENT, entry.type)

            // Verify payload JSON structure, recording_id, idx, and real car metrics
            val payload = entry.rawJson
            assertTrue(payload.contains(""""recording_id":"$activeSessionId""""))
            assertTrue(payload.contains(""""idx":0"""))
            // Bench car: RPM 1000, Speed 50, Throttle 12.5, MAP 60, MAF 8.5
            assertTrue(payload.contains(""""rpm":{"min":1000.0,"avg":1000.0,"max":1000.0,"last":1000.0"""))
            assertTrue(payload.contains(""""speed":{"min":50.0,"avg":50.0,"max":50.0,"last":50.0"""))
            assertTrue(payload.contains(""""throttle":{"min":12.5"""))
            assertTrue(payload.contains(""""map":{"min":60.0,"avg":60.0,"max":60.0,"last":60.0"""))
            assertTrue(payload.contains(""""maf":{"min":8.5,"avg":8.5,"max":8.5,"last":8.5"""))

            // Ensure no FakeAdapter values present
            assertFalse(payload.contains("1889"))
            assertFalse(payload.contains("16.7"))
            assertFalse(payload.contains("23.9"))

            // Advance another 10s window to verify 2nd segment enqueued with incremented idx
            testScheduler.advanceTimeBy(10_000L)
            assertEquals(2, outbox.totalSegmentsEnqueued)
            assertEquals(2, outbox.segmentEntries.size)
            assertEquals(2, viewModel.uiState.value.segmentCount)
            val entry2 = outbox.segmentEntries[1]
            assertTrue(entry2.rawJson.contains(""""idx":1"""))
            assertEquals(activeSessionId, entry2.sessionId)
        } finally {
            viewModel.disconnect()
        }
    }

    @Test
    fun `switching from demo to real enqueues only real slices under a new recording id`() = runTest {
        val outbox = OutboxManager()
        val fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = true)
        val realAdapter = BenchCarTransport()
        val viewModel = LiveTelemetryViewModel(
            fakeAdapter = fakeAdapter,
            outbox = outbox,
            autoStartDemo = true,
            autoFetchJob = false,
            autoSyncOutbox = false,
            clock = { testScheduler.currentTime }
        )

        try {
            // 1. App starts in demo mode - let demo run for 15s (1 full 10s window + 5s mid-window)
            testScheduler.advanceTimeBy(15_000L)
            assertTrue(viewModel.uiState.value.isDemoMode)
            val demoRecordingId = viewModel.uiState.value.activeSessionId

            // Zero demo segments and snapshots enqueued
            assertEquals(0, outbox.totalSegmentsEnqueued)
            assertEquals(0, outbox.segmentEntries.size)
            assertEquals(0, outbox.totalSnapshotsEnqueued)
            assertEquals(0, outbox.snapshotEntries.size)
            assertEquals(0, outbox.pendingCount)

            // 2. Mechanic switches connection from demo simulator to real Bluetooth adapter
            viewModel.connectRealAdapter(realAdapter, "Bench Car ELM327")
            testScheduler.advanceTimeBy(500L)

            // Invariants after switching: real mode active, fresh recording id generated
            assertFalse(viewModel.uiState.value.isDemoMode)
            val realRecordingId = viewModel.uiState.value.activeSessionId
            assertNotEquals(demoRecordingId, realRecordingId)
            assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)
            assertEquals(0, viewModel.uiState.value.segmentCount)

            // 3. Advance 10s to complete the first real segment window
            testScheduler.advanceTimeBy(10_000L)

            // Exactly 1 real segment must be enqueued
            assertEquals(1, outbox.totalSegmentsEnqueued)
            assertEquals(1, outbox.segmentEntries.size)
            assertEquals(1, viewModel.uiState.value.segmentCount)

            val segment = outbox.segmentEntries.first()
            assertEquals(OutboxEntryType.SEGMENT, segment.type)
            assertEquals(realRecordingId, segment.sessionId)

            // Verify payload JSON: new recording id, idx 0, only real car metrics
            val payload = segment.rawJson
            assertTrue(payload.contains(""""recording_id":"$realRecordingId""""))
            assertFalse(payload.contains(demoRecordingId))
            assertTrue(payload.contains(""""idx":0"""))

            // Bench car: RPM 1000, Speed 50, Throttle 12.5, MAP 60, MAF 8.5
            assertTrue(payload.contains(""""rpm":{"min":1000.0,"avg":1000.0,"max":1000.0,"last":1000.0"""))
            assertTrue(payload.contains(""""speed":{"min":50.0,"avg":50.0,"max":50.0,"last":50.0"""))
            assertTrue(payload.contains(""""throttle":{"min":12.5"""))
            assertTrue(payload.contains(""""map":{"min":60.0,"avg":60.0,"max":60.0,"last":60.0"""))
            assertTrue(payload.contains(""""maf":{"min":8.5,"avg":8.5,"max":8.5,"last":8.5"""))

            // Must NOT contain FakeAdapter values:
            // FakeAdapter values: RPM ~1800, Speed ~45, Throttle ~22, MAP ~52, MAF ~15.5-16.7
            assertFalse("Must not contain demo FakeAdapter MAF 16.7", payload.contains("16.7"))
            assertFalse("Must not contain demo FakeAdapter throttle 23.9", payload.contains("23.9"))
            assertFalse("Must not contain demo FakeAdapter rpm 1889", payload.contains("1889"))

            // Exactly one snapshot was also enqueued under the real recording id
            assertEquals(1, outbox.totalSnapshotsEnqueued)
            assertEquals(1, outbox.snapshotEntries.size)
            val snapshot = outbox.snapshotEntries.first()
            assertEquals(realRecordingId, snapshot.sessionId)
            assertTrue(snapshot.rawJson.contains(""""recording_id":"$realRecordingId""""))
            assertTrue(snapshot.rawJson.contains("P0301"))
            assertFalse(snapshot.rawJson.contains("P0217"))
        } finally {
            viewModel.disconnect()
        }
    }

    @Test
    fun `what wrong in demo mode does not send request`() = runTest {
        var fetcherCalled = false
        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = true,
            autoFetchJob = false,
            autoSyncOutbox = false,
            reportFetcher = {
                fetcherCalled = true
                ApiResult.Success(VisitReport(result = "all_clear"))
            }
        )

        testScheduler.advanceTimeBy(500L)
        assertTrue(viewModel.uiState.value.isDemoMode)

        viewModel.requestWhatWrong()
        testScheduler.advanceTimeBy(500L)

        assertFalse("Request must not be sent in demo mode", fetcherCalled)
        assertFalse(viewModel.uiState.value.isLoadingReport)
        assertNull(viewModel.uiState.value.visitReport)
        assertNull(viewModel.uiState.value.reportError)

        viewModel.disconnect()
    }

    @Test
    fun `what wrong on 409 sets No scan message`() = runTest {
        val realAdapter = BenchCarTransport()
        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = false,
            reportFetcher = {
                ApiResult.Error("No scan for this job yet", statusCode = 409)
            }
        )

        viewModel.connectRealAdapter(realAdapter, "Bench Car ELM327")
        testScheduler.advanceTimeBy(500L)
        assertFalse(viewModel.uiState.value.isDemoMode)

        viewModel.requestWhatWrong()
        testScheduler.advanceTimeBy(500L)

        assertFalse(viewModel.uiState.value.isLoadingReport)
        assertNull(viewModel.uiState.value.visitReport)
        assertEquals("No scan for this job yet. Connect to the car first.", viewModel.uiState.value.reportError)

        viewModel.disconnect()
    }

    @Test
    fun `what wrong on success updates visitReport in real mode`() = runTest {
        val realAdapter = BenchCarTransport()
        val expectedReport = VisitReport(
            result = "fault_found",
            findings = listOf(
                DiagnosticFinding(
                    code = "P0217",
                    title = "Engine Coolant Over Temperature Condition",
                    severity = "stop_now"
                )
            )
        )
        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = false,
            reportFetcher = {
                ApiResult.Success(expectedReport)
            }
        )

        viewModel.connectRealAdapter(realAdapter, "Bench Car ELM327")
        testScheduler.advanceTimeBy(500L)
        assertFalse(viewModel.uiState.value.isDemoMode)

        viewModel.requestWhatWrong()
        testScheduler.advanceTimeBy(500L)

        assertFalse(viewModel.uiState.value.isLoadingReport)
        assertEquals(expectedReport, viewModel.uiState.value.visitReport)
        assertNull(viewModel.uiState.value.reportError)

        viewModel.disconnect()
    }
}

/**
 * In-memory simulator representing a physical bench vehicle with DTC P0301.
 */
private class BenchCarTransport : ObdTransport {
    private var connected = false
    private var lastWrittenCommand = ""

    override val isConnected: Boolean get() = connected

    override suspend fun open() {
        connected = true
    }

    override suspend fun close() {
        connected = false
    }

    override suspend fun write(data: String) {
        lastWrittenCommand = data.trim().uppercase()
    }

    override suspend fun readUntilPrompt(timeoutMs: Long): String {
        if (!connected) return "UNABLE TO CONNECT\r>"
        val clean = lastWrittenCommand.replace(" ", "").replace("\r", "")
        val response = when {
            clean.startsWith("ATZ") -> "ELM327 v1.5\r"
            clean.startsWith("ATE") || clean.startsWith("ATL") ||
            clean.startsWith("ATH") || clean.startsWith("ATSP") -> "OK\r"
            clean == "010C" -> "41 0C 0F A0\r" // 1000 RPM
            clean == "010D" -> "41 0D 32\r"    // 50 km/h
            clean == "0111" -> "41 11 20\r"    // 12.5% throttle
            clean == "0104" -> "41 04 40\r"    // 25.1% engine load
            clean == "0105" -> "41 05 5A\r"    // 50 °C coolant
            clean == "010B" -> "41 0B 3C\r"    // 60 kPa MAP
            clean == "0110" -> "41 10 03 52\r" // 8.5 g/s MAF
            clean == "010E" -> "41 0E 80\r"
            clean == "010F" -> "41 0F 46\r"
            clean == "0146" -> "41 46 44\r"
            clean == "0106" -> "41 06 80\r"
            clean == "0107" -> "41 07 80\r"
            clean == "012F" -> "41 2F 80\r"
            clean == "0142" -> "41 42 34 56\r"
            clean == "011F" -> "41 1F 00 64\r"
            clean == "0101" -> "41 01 81 07 65 04\r" // MIL ON
            clean == "03" -> "43 01 03 01\r"        // Stored DTC: P0301 (bench car)
            clean == "07" -> "47 00\r"              // No pending codes
            clean == "0A" -> "4A 00\r"              // No permanent codes
            clean == "0103" -> "41 03 01 00\r"      // open_loop
            clean.startsWith("02") -> {
                when (clean) {
                    "020200" -> "42 02 00 03 01\r" // DTC P0301
                    "020300" -> "42 03 00 01 00\r" // open_loop
                    "020400" -> "42 04 00 40\r"    // Load: 25.1%
                    "020500" -> "42 05 00 5A\r"    // Coolant: 50 °C
                    "020600" -> "42 06 00 80\r"    // STFT: 0.0%
                    "020700" -> "42 07 00 80\r"    // LTFT: 0.0%
                    "020B00" -> "42 0B 00 3C\r"    // MAP: 60 kPa (hex 3C = 60)
                    "020C00" -> "42 0C 00 0F A0\r" // RPM: 1000
                    "020D00" -> "42 0D 00 32\r"    // Speed: 50 km/h
                    "021000" -> "42 10 00 03 52\r" // MAF: 8.5 g/s ((3 * 256 + 82) / 100 = 8.5)
                    "021100" -> "42 11 00 20\r"    // Throttle: 12.5% (32 * 100 / 255 = 12.5%)
                    else -> "NO DATA\r"
                }
            }
            else -> "NO DATA\r"
        }
        return "$response>"
    }
}
