package com.spectraq.app.ui.dashboard

import com.spectraq.app.network.ApiResult
import com.spectraq.app.network.IngestResponse
import com.spectraq.app.obd.fake.FakeAdapter
import com.spectraq.app.telemetry.OutboxManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Requirement DM-5: Failed live upload is retried next tick, no single failure stops later uploads,
 * and Bluetooth drops keep the session and auto-retry connecting every 15 s.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DM_5_FailedUploadRetriedNextTickTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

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
    fun `DM-5 failed upload stays in outbox and is retried on next 10s tick`() = runTest(testDispatcher) {
        val sessionRoot = tempFolder.newFolder("sessions_dm5_retry")
        val outbox = OutboxManager()
        val fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = false)

        var uploadAttempts = 0
        var shouldFail = true

        val customUploader: suspend (String, String) -> ApiResult<IngestResponse> = { _, _ ->
            uploadAttempts++
            if (shouldFail) {
                ApiResult.Error("HTTP 500: Server error", statusCode = 500)
            } else {
                ApiResult.Success(IngestResponse(ok = true, recordingId = "rec-1", insertedCount = 1, duplicateCount = 0, message = "OK"))
            }
        }

        val viewModel = LiveTelemetryViewModel(
            fakeAdapter = fakeAdapter,
            outbox = outbox,
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = true,
            liveUpload = true,
            isDriveMode = true,
            clock = { testScheduler.currentTime },
            segmentUploader = customUploader,
            snapshotUploader = { _, _ -> ApiResult.Success(IngestResponse(ok = true, recordingId = "rec-snap", insertedCount = 1, duplicateCount = 0, message = "OK")) }
        )
        viewModel.sessionRoot = sessionRoot

        try {
            viewModel.connectRealAdapter(fakeAdapter, "Fake ELM327")
            testScheduler.advanceTimeBy(500L)
            runCurrent()

            // Tick 1 (10 seconds elapsed) -> upload fails with HTTP 500
            testScheduler.advanceTimeBy(10_000L)
            runCurrent()

            assertTrue("Upload must have been attempted at tick 1", uploadAttempts >= 1)
            assertEquals("Failed segment must stay in outbox", 1, outbox.pendingCount)
            assertEquals("UI outboxPendingCount must show 1", 1, viewModel.uiState.value.outboxPendingCount)

            // Server is fixed before tick 2
            shouldFail = false
            val attemptsBeforeTick2 = uploadAttempts

            // Tick 2 (20 seconds elapsed) -> retries pending segment and flushes next segment
            testScheduler.advanceTimeBy(10_000L)
            runCurrent()

            assertTrue("Tick 2 must retry pending outbox items", uploadAttempts > attemptsBeforeTick2)
            assertEquals("All pending segments in outbox must be cleared upon successful retry", 0, outbox.pendingCount)
            assertEquals("UI outboxPendingCount must be 0", 0, viewModel.uiState.value.outboxPendingCount)
        } finally {
            viewModel.disconnect()
            runCurrent()
        }
    }

    @Test
    fun `DM-5 no single failure stops later uploads in the same batch`() = runTest(testDispatcher) {
        val outbox = OutboxManager()
        val fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = false)

        val failedIds = mutableSetOf<String>()
        val successIds = mutableSetOf<String>()

        // Pre-enqueue two segments
        val entry1 = outbox.enqueue("seg-1", "session-1", """{"idx":0}""")
        val entry2 = outbox.enqueue("seg-2", "session-1", """{"idx":1}""")

        val selectiveUploader: suspend (String, String) -> ApiResult<IngestResponse> = { _, jsonPayload ->
            if (jsonPayload.contains("seg-1") || jsonPayload.contains("\"idx\":0")) {
                failedIds.add("seg-1")
                ApiResult.Error("HTTP 500 error on seg-1", statusCode = 500)
            } else {
                successIds.add("seg-2")
                ApiResult.Success(IngestResponse(ok = true, recordingId = "rec-1", insertedCount = 1, duplicateCount = 0, message = "OK"))
            }
        }

        val viewModel = LiveTelemetryViewModel(
            fakeAdapter = fakeAdapter,
            outbox = outbox,
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = false,
            liveUpload = true,
            isDriveMode = true,
            clock = { testScheduler.currentTime },
            segmentUploader = selectiveUploader
        )

        try {
            // Drain outbox manually
            viewModel.syncOutboxNow()
            runCurrent()

            assertTrue("seg-1 must have been attempted", failedIds.contains("seg-1"))
            assertTrue("seg-2 must have been attempted despite seg-1 failure", successIds.contains("seg-2"))

            // seg-2 was removed, seg-1 stays in outbox
            assertEquals(1, outbox.pendingCount)
            assertEquals("seg-1", outbox.allEntries[0].segmentId)
        } finally {
            viewModel.disconnect()
            runCurrent()
        }
    }

    @Test
    fun `DM-5 Bluetooth drop shows disconnection, keeps session, and auto-retries every 15 s`() = runTest(testDispatcher) {
        val sessionRoot = tempFolder.newFolder("sessions_dm5_bt")
        val outbox = OutboxManager()
        val fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = false)

        val viewModel = LiveTelemetryViewModel(
            fakeAdapter = fakeAdapter,
            outbox = outbox,
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = false,
            liveUpload = true,
            isDriveMode = true,
            clock = { testScheduler.currentTime }
        )
        viewModel.sessionRoot = sessionRoot

        try {
            viewModel.connectRealAdapter(fakeAdapter, "Vgate iCar Pro")
            testScheduler.advanceTimeBy(500L)
            runCurrent()

            val activeSessionId = viewModel.uiState.value.activeSessionId
            assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)
            assertTrue("Session must be active", viewModel.uiState.value.isDriveActive)

            // Simulate Bluetooth connection dropping (e.g. socket read error)
            viewModel.handleBluetoothDrop("read failed, socket might closed or timeout, read ret: -1")
            runCurrent()

            // 1. Show it:
            assertEquals("ConnectionStatus must transition to DISCONNECTED", ConnectionStatus.DISCONNECTED, viewModel.uiState.value.connectionStatus)
            assertNotNull("Error message must explain the Bluetooth drop", viewModel.uiState.value.errorMessage)
            assertTrue(
                "Error message must mention Bluetooth disconnect",
                viewModel.uiState.value.errorMessage!!.contains("Bluetooth disconnected")
            )

            // 2. Keep the session:
            assertEquals("Active session ID must be preserved during Bluetooth drop", activeSessionId, viewModel.uiState.value.activeSessionId)
            assertTrue("isDriveActive must remain true to keep the session alive", viewModel.uiState.value.isDriveActive)

            // 3. Auto-retry every 15 s:
            testScheduler.advanceTimeBy(15_000L)
            runCurrent()

            // Reconnected successfully after 15 s!
            assertEquals("Must reconnect after 15s retry tick", ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)
            assertEquals("Active session ID must still match original session", activeSessionId, viewModel.uiState.value.activeSessionId)
            assertEquals(null, viewModel.uiState.value.errorMessage)
        } finally {
            viewModel.disconnect()
            runCurrent()
        }
    }
}
