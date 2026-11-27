package com.spectraq.app.ui.dashboard

import com.spectraq.app.network.ApiResult
import com.spectraq.app.network.NetworkConfig
import com.spectraq.app.network.RemoteJobSummary
import com.spectraq.app.network.VisitReport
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Requirement DM-1: Drive build uploads live telemetry to backend during recording.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DM_1_DriveBuildUploadsLiveTest {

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
    fun `DM-1 drive build ViewModel has liveUpload and isDriveMode enabled`() = runTest(testDispatcher) {
        val driveVm = LiveTelemetryViewModel.createAppViewModel(
            liveUpload = true,
            isDriveMode = true
        )
        assertTrue("Drive mode ViewModel must have liveUpload = true", driveVm.liveUpload)
        assertTrue("Drive mode ViewModel must have isDriveMode = true in uiState", driveVm.uiState.value.isDriveMode)
        driveVm.disconnect()
        runCurrent()
    }

    @Test
    fun `DM-1 in drive mode a 30-second recording uploads live segments and snapshots to outbox`() =
        runTest(testDispatcher) {
            val sessionRoot = tempFolder.newFolder("sessions_dm1_live")
            val outbox = OutboxManager()
            val fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = true)

            val viewModel = LiveTelemetryViewModel(
                fakeAdapter = fakeAdapter,
                outbox = outbox,
                autoStartDemo = false,
                autoFetchJob = false,
                autoSyncOutbox = false, // We inspect outbox directly
                liveUpload = true,
                isDriveMode = true,
                clock = { testScheduler.currentTime }
            )
            viewModel.sessionRoot = sessionRoot

            try {
                viewModel.connectRealAdapter(fakeAdapter, "Fake ELM327")
                testScheduler.advanceTimeBy(500L)
                runCurrent()

                // Run recording for 30 seconds (3 segment intervals of 10s each)
                testScheduler.advanceTimeBy(30_000L)
                runCurrent()

                // DM-1 Verification: segments and snapshots ARE enqueued for live upload
                assertTrue("Total segments enqueued must be > 0", outbox.totalSegmentsEnqueued >= 3)
                assertTrue("Outbox must have pending segments", outbox.segmentEntries.isNotEmpty())
                assertTrue("Total snapshots enqueued must be >= 1", outbox.totalSnapshotsEnqueued >= 1)
                assertTrue("Outbox must have pending snapshot", outbox.snapshotEntries.isNotEmpty())
                assertTrue("UI segmentCount must be >= 3", viewModel.uiState.value.segmentCount >= 3)
                assertTrue("UI outboxPendingCount must reflect pending entries", viewModel.uiState.value.outboxPendingCount > 0)
            } finally {
                viewModel.disconnect()
                runCurrent()
            }
        }

    @Test
    fun `DM-1 drive mode config points base URL to REMOTE_URL`() {
        assertEquals(
            "REMOTE_URL must be the server URL given to the build (spectraq.serverUrl)",
            com.spectraq.app.BuildConfig.SERVER_URL,
            NetworkConfig.REMOTE_URL
        )
    }
}
