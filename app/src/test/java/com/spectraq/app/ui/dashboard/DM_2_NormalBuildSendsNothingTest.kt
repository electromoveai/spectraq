package com.spectraq.app.ui.dashboard

import com.spectraq.app.BuildConfig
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
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Requirement DM-2: Normal build still sends nothing during visits (LF-4.5 local-first invariant).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DM_2_NormalBuildSendsNothingTest {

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
    fun `DM-2 normal build defaults have DRIVE_MODE false and liveUpload false`() = runTest(testDispatcher) {
        assertFalse("Normal debug build has BuildConfig.DRIVE_MODE = false", BuildConfig.DRIVE_MODE)

        val factoryVm = LiveTelemetryViewModel.Factory.create(LiveTelemetryViewModel::class.java)
        assertFalse("Normal Factory must produce liveUpload = false", factoryVm.liveUpload)
        assertFalse("Normal Factory must have isDriveMode = false", factoryVm.uiState.value.isDriveMode)

        val appVm = LiveTelemetryViewModel.createAppViewModel()
        assertFalse("Normal createAppViewModel must produce liveUpload = false", appVm.liveUpload)
        assertFalse("Normal createAppViewModel must have isDriveMode = false", appVm.uiState.value.isDriveMode)
    }

    @Test
    fun `DM-2 normal build with liveUpload false enqueues 0 segments and 0 snapshots`() =
        runTest(testDispatcher) {
            val sessionRoot = tempFolder.newFolder("sessions_dm2_local_first")
            val outbox = OutboxManager()
            val fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = true)

            var apiCallCount = 0
            val failingReportFetcher: suspend (String) -> ApiResult<VisitReport> = {
                apiCallCount++
                throw AssertionError("No reportFetcher API call expected in normal build")
            }
            val failingJobsFetcher: suspend () -> ApiResult<List<RemoteJobSummary>> = {
                apiCallCount++
                throw AssertionError("No jobsFetcher API call expected in normal build")
            }

            val viewModel = LiveTelemetryViewModel(
                fakeAdapter = fakeAdapter,
                outbox = outbox,
                autoStartDemo = false,
                autoFetchJob = false,
                autoSyncOutbox = true,
                liveUpload = false,
                isDriveMode = false,
                reportFetcher = failingReportFetcher,
                jobsFetcher = failingJobsFetcher,
                clock = { testScheduler.currentTime }
            )
            viewModel.sessionRoot = sessionRoot

            try {
                viewModel.connectRealAdapter(fakeAdapter, "Fake ELM327")
                testScheduler.advanceTimeBy(500L)
                runCurrent()

                // Run for 30 seconds
                testScheduler.advanceTimeBy(30_000L)
                runCurrent()

                // Strict local-first verification: zero live uploads
                assertEquals("Outbox pending count must be 0 in normal build", 0, outbox.pendingCount)
                assertEquals("Total segments enqueued must be 0 in normal build", 0, outbox.totalSegmentsEnqueued)
                assertEquals("Total snapshots enqueued must be 0 in normal build", 0, outbox.totalSnapshotsEnqueued)
                assertEquals("Zero network calls made during visit", 0, apiCallCount)
            } finally {
                viewModel.disconnect()
                runCurrent()
            }
        }
}
