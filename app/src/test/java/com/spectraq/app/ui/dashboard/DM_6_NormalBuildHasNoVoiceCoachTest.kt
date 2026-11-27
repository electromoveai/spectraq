package com.spectraq.app.ui.dashboard

import com.spectraq.app.BuildConfig
import com.spectraq.app.network.ApiResult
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Requirement DM-6: Normal build has no voice coach (LF-4.5 local-first integrity).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DM_6_NormalBuildHasNoVoiceCoachTest {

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
    fun `DM-6 normal build defaults have no voice coach and DRIVE_MODE false`() {
        assertFalse("Normal build must have BuildConfig.DRIVE_MODE = false", BuildConfig.DRIVE_MODE)

        val factoryVm = LiveTelemetryViewModel.Factory.create(LiveTelemetryViewModel::class.java)
        assertFalse("Normal Factory produces ViewModel with isDriveMode = false", factoryVm.uiState.value.isDriveMode)
        assertFalse("Normal Factory produces ViewModel with liveUpload = false", factoryVm.liveUpload)
        assertNull("Normal Factory must have voiceCoach = null", factoryVm.voiceCoach)

        val appVm = LiveTelemetryViewModel.createAppViewModel()
        assertFalse("Normal createAppViewModel produces ViewModel with isDriveMode = false", appVm.uiState.value.isDriveMode)
        assertFalse("Normal createAppViewModel produces ViewModel with liveUpload = false", appVm.liveUpload)
        assertNull("Normal createAppViewModel must have voiceCoach = null", appVm.voiceCoach)
    }

    @Test
    fun `DM-6 normal build recording does not poll coach or speak and enqueues 0 live segments`() = runTest(testDispatcher) {
        val sessionRoot = tempFolder.newFolder("sessions_dm6_normal")
        val outbox = OutboxManager()
        val fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = false)

        var apiCallCount = 0
        val failingJobsFetcher: suspend () -> ApiResult<List<RemoteJobSummary>> = {
            apiCallCount++
            throw AssertionError("No jobsFetcher call expected in normal build test")
        }
        val failingReportFetcher: suspend (String) -> ApiResult<VisitReport> = {
            apiCallCount++
            throw AssertionError("No reportFetcher call expected in normal build test")
        }

        val viewModel = LiveTelemetryViewModel(
            fakeAdapter = fakeAdapter,
            outbox = outbox,
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = true,
            liveUpload = false,
            isDriveMode = false,
            voiceCoach = null,
            jobsFetcher = failingJobsFetcher,
            reportFetcher = failingReportFetcher,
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

            // Verify voice coach is strictly null and nothing spoken
            assertNull("Voice coach must remain null in normal build", viewModel.voiceCoach)
            assertNull("No spoken lines in normal build", viewModel.uiState.value.lastSpokenLine)

            // Verify strict local-first integrity: 0 segments enqueued
            assertEquals("Normal build must enqueue 0 live segments", 0, outbox.pendingCount)
            assertEquals("Normal build must enqueue 0 live segments total", 0, outbox.totalSegmentsEnqueued)
            assertEquals("Normal build makes 0 backend API calls during visit", 0, apiCallCount)
        } finally {
            viewModel.disconnect()
            runCurrent()
        }
    }

    @Test
    fun `DM-6 toggle and test voice operations are safe when voiceCoach is null in normal build`() {
        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = false,
            liveUpload = false,
            isDriveMode = false,
            voiceCoach = null
        )

        assertNull(viewModel.voiceCoach)

        // Toggling voice coach updates state cleanly without NPE
        viewModel.toggleVoiceCoach(false)
        assertFalse(viewModel.uiState.value.voiceCoachEnabled)

        viewModel.toggleVoiceCoach(true)
        assertTrue(viewModel.uiState.value.voiceCoachEnabled)

        // Calling testVoiceCoach updates status line without NPE
        viewModel.testVoiceCoach()
        assertEquals("Voice coach ready", viewModel.uiState.value.lastSpokenLine)
    }
}
