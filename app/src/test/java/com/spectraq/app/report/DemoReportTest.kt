package com.spectraq.app.report

import com.spectraq.app.network.ApiResult
import com.spectraq.app.network.RemoteJobSummary
import com.spectraq.app.network.VisitReport
import com.spectraq.app.obd.fake.FakeAdapter
import com.spectraq.app.ui.dashboard.LiveTelemetryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DemoReportTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /**
     * In demo mode, analyseLog() should NOT return early. Instead it should
     * produce a demo VisitReport that is clearly labelled as demo data.
     */
    @Test
    fun testDemoModeAnalysesLogAndSetsDemoReport() = runTest(testDispatcher) {
        // Fake fetchers – the real implementation in demo mode should NOT call the network.
        val failingNetworkFetcher: suspend (String) -> ApiResult<VisitReport> = {
            throw AssertionError("Network reportFetcher must NEVER be called in demo mode!")
        }

        val viewModel = LiveTelemetryViewModel(
            fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = true),
            autoStartDemo = true,
            autoFetchJob = false,
            autoSyncOutbox = false,
            reportFetcher = failingNetworkFetcher
        )

        // Always stop the demo loop, even when an assert fails; otherwise the test never ends.
        try {
            testScheduler.advanceTimeBy(1000L)

            // Verify we start in demo mode with no report
            val preState = viewModel.uiState.value
            assertEquals(true, preState.isDemoMode)
            assertEquals(null, preState.visitReport)
            assertEquals(null, preState.localReportNote)

            // Call analyseLog – in demo mode this must set a demo report instead of returning.
            viewModel.analyseLog()
            // Demo mode polls gauges forever, so advanceUntilIdle() would never return: advance a fixed time.
            testScheduler.advanceTimeBy(1000L)

            val postState = viewModel.uiState.value
            assertNotNull("visitReport must be set in demo mode after analyseLog()", postState.visitReport)
            assertEquals("Demo report – not from a real vehicle", postState.visitReport?.result)
            assertEquals("Demo mode: this report uses sample data", postState.localReportNote)
            assertNotNull("findings must be present", postState.visitReport?.findings?.firstOrNull())
            assertEquals(null, postState.reportError)
        } finally {
            viewModel.disconnect()
        }
    }
}
