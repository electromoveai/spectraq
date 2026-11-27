package com.spectraq.app.ui.dashboard

import com.spectraq.app.network.ApiResult
import com.spectraq.app.network.DiagnosticFinding
import com.spectraq.app.network.RemoteJobSummary
import com.spectraq.app.network.VisitReport
import com.spectraq.app.obd.ObdTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LiveTelemetryJobPickerTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class MockRealTransport : ObdTransport {
        private var connected = false
        override val isConnected: Boolean get() = connected
        override suspend fun open() { connected = true }
        override suspend fun close() { connected = false }
        override suspend fun write(data: String) {}
        override suspend fun readUntilPrompt(timeoutMs: Long): String = "OK\r>"
    }

    @Test
    fun `the newest open job is the default`() = runTest {
        val job1 = RemoteJobSummary(
            id = "job-newest",
            regNo = "KA01A1111",
            complaint = "Check engine light",
            status = "open",
            make = "Hyundai",
            model = "i20"
        )
        val job2 = RemoteJobSummary(
            id = "job-older",
            regNo = "KA01B2222",
            complaint = "Brake noise",
            status = "open",
            make = "Maruti",
            model = "Swift"
        )

        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = true,
            autoSyncOutbox = false,
            jobsFetcher = { ApiResult.Success(listOf(job1, job2)) }
        )

        testScheduler.advanceUntilIdle()

        assertEquals("job-newest", viewModel.uiState.value.activeJobId)
        assertEquals(listOf(job1, job2), viewModel.uiState.value.openJobs)

        viewModel.disconnect()
    }

    @Test
    fun `the newest open job ignores closed jobs returned first`() = runTest {
        val closedJob = RemoteJobSummary(
            id = "job-closed",
            regNo = "KA01C3333",
            complaint = "Oil service",
            status = "completed",
            make = "Honda",
            model = "City"
        )
        val openJob1 = RemoteJobSummary(
            id = "job-open-1",
            regNo = "KA01D4444",
            complaint = "Overheating",
            status = "open",
            make = "Tata",
            model = "Nexon"
        )
        val openJob2 = RemoteJobSummary(
            id = "job-open-2",
            regNo = "KA01E5555",
            complaint = "Battery drain",
            status = "open",
            make = "Mahindra",
            model = "XUV700"
        )

        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = true,
            autoSyncOutbox = false,
            jobsFetcher = { ApiResult.Success(listOf(closedJob, openJob1, openJob2)) }
        )

        testScheduler.advanceUntilIdle()

        // Default must be the newest OPEN job, not the completed one
        assertEquals("job-open-1", viewModel.uiState.value.activeJobId)
        assertEquals(listOf(openJob1, openJob2), viewModel.uiState.value.openJobs)

        viewModel.disconnect()
    }

    @Test
    fun `selecting a job changes activeJobId and clears the report`() = runTest {
        val job1 = RemoteJobSummary(
            id = "job-1",
            regNo = "KA01A1111",
            complaint = "Check engine light",
            status = "open",
            make = "Hyundai",
            model = "i20"
        )
        val job2 = RemoteJobSummary(
            id = "job-2",
            regNo = "KA01B2222",
            complaint = "Brake squeal",
            status = "open",
            make = "Maruti",
            model = "Swift"
        )
        val report = VisitReport(
            result = "fault_found",
            findings = listOf(DiagnosticFinding(code = "P0301", title = "Cylinder 1 Misfire"))
        )

        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = true,
            autoSyncOutbox = false,
            jobsFetcher = { ApiResult.Success(listOf(job1, job2)) },
            reportFetcher = { ApiResult.Success(report) }
        )

        testScheduler.advanceUntilIdle()
        assertEquals("job-1", viewModel.uiState.value.activeJobId)

        // Request report on initial active job
        viewModel.requestWhatWrong()
        testScheduler.advanceUntilIdle()
        assertEquals(report, viewModel.uiState.value.visitReport)

        // Select second job
        val selected = viewModel.selectJob("job-2")
        assertTrue(selected)
        assertEquals("job-2", viewModel.uiState.value.activeJobId)

        // Verifications: report is cleared, error cleared, snapshotSent false
        assertNull(viewModel.uiState.value.visitReport)
        assertNull(viewModel.uiState.value.reportError)
        assertFalse(viewModel.uiState.value.snapshotSent)

        viewModel.disconnect()
    }

    @Test
    fun `selecting is refused while connected to a real adapter`() = runTest {
        val job1 = RemoteJobSummary(
            id = "job-1",
            regNo = "KA01A1111",
            complaint = "Check engine light",
            status = "open",
            make = "Hyundai",
            model = "i20"
        )
        val job2 = RemoteJobSummary(
            id = "job-2",
            regNo = "KA01B2222",
            complaint = "Brake squeal",
            status = "open",
            make = "Maruti",
            model = "Swift"
        )
        val report = VisitReport(result = "all_clear")

        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = true,
            autoSyncOutbox = false,
            jobsFetcher = { ApiResult.Success(listOf(job1, job2)) },
            reportFetcher = { ApiResult.Success(report) }
        )

        testScheduler.advanceUntilIdle()

        // Connect to real OBD adapter
        viewModel.connectRealAdapter(MockRealTransport(), "Real ELM327")
        testScheduler.advanceTimeBy(500L)
        assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)
        assertFalse(viewModel.uiState.value.isDemoMode)

        // Get report
        viewModel.requestWhatWrong()
        testScheduler.advanceTimeBy(500L)
        assertEquals(report, viewModel.uiState.value.visitReport)

        // Attempt to select job while connected to real vehicle
        val selected = viewModel.selectJob("job-2")
        assertFalse("Selecting car must be refused while connected to a real adapter", selected)

        // Invariants: activeJobId remains unchanged, report is NOT cleared
        assertEquals("job-1", viewModel.uiState.value.activeJobId)
        assertEquals(report, viewModel.uiState.value.visitReport)

        // Once disconnected, car change is allowed
        viewModel.disconnect()
        testScheduler.advanceTimeBy(100L)
        assertEquals(ConnectionStatus.DISCONNECTED, viewModel.uiState.value.connectionStatus)

        val selectedAfterDisconnect = viewModel.selectJob("job-2")
        assertTrue("Selecting car is allowed after disconnect", selectedAfterDisconnect)
        assertEquals("job-2", viewModel.uiState.value.activeJobId)
        assertNull(viewModel.uiState.value.visitReport)
    }

    @Test
    fun `with no open jobs the list is empty and activeJobId stays unchanged`() = runTest {
        // Case 1: Empty list returned
        val viewModelEmpty = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = true,
            autoSyncOutbox = false,
            jobsFetcher = { ApiResult.Success(emptyList()) }
        )
        testScheduler.advanceUntilIdle()
        assertTrue(viewModelEmpty.uiState.value.openJobs.isEmpty())
        assertEquals("job-001", viewModelEmpty.uiState.value.activeJobId)
        viewModelEmpty.disconnect()

        // Case 2: Only non-open jobs returned
        val closedJob = RemoteJobSummary(
            id = "job-closed",
            regNo = "KA01C3333",
            complaint = "Oil service",
            status = "completed",
            make = "Honda",
            model = "City"
        )
        val viewModelClosed = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = true,
            autoSyncOutbox = false,
            jobsFetcher = { ApiResult.Success(listOf(closedJob)) }
        )
        testScheduler.advanceUntilIdle()
        assertTrue(viewModelClosed.uiState.value.openJobs.isEmpty())
        assertEquals("job-001", viewModelClosed.uiState.value.activeJobId)
        viewModelClosed.disconnect()
    }

    @Test
    fun `refreshing jobs updates list without overriding user selection`() = runTest {
        val job1 = RemoteJobSummary(id = "job-1", regNo = "KA01A1111", complaint = "Engine", status = "open")
        val job2 = RemoteJobSummary(id = "job-2", regNo = "KA01B2222", complaint = "Brakes", status = "open")
        val jobNew = RemoteJobSummary(id = "job-new", regNo = "KA01Z9999", complaint = "Ac leak", status = "open")

        var currentBackendJobs = listOf(job1, job2)

        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = true,
            autoSyncOutbox = false,
            jobsFetcher = { ApiResult.Success(currentBackendJobs) }
        )
        testScheduler.advanceUntilIdle()
        assertEquals("job-1", viewModel.uiState.value.activeJobId)

        // Mechanic selects job-2
        viewModel.selectJob("job-2")
        assertEquals("job-2", viewModel.uiState.value.activeJobId)

        // A new car arrives at intake and is now newest in backend
        currentBackendJobs = listOf(jobNew, job1, job2)

        // Mechanic taps refresh in the dialog
        viewModel.fetchActiveJob()
        testScheduler.advanceUntilIdle()

        // Open jobs list is updated, but user's selected car is preserved
        assertEquals(listOf(jobNew, job1, job2), viewModel.uiState.value.openJobs)
        assertEquals("job-2", viewModel.uiState.value.activeJobId)

        viewModel.disconnect()
    }

    @Test
    fun `selecting is allowed in demo mode even when connected`() = runTest {
        val job1 = RemoteJobSummary(id = "job-1", regNo = "KA01A1111", complaint = "Engine", status = "open")
        val job2 = RemoteJobSummary(id = "job-2", regNo = "KA01B2222", complaint = "Brakes", status = "open")

        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = true,
            autoFetchJob = true,
            autoSyncOutbox = false,
            jobsFetcher = { ApiResult.Success(listOf(job1, job2)) }
        )
        testScheduler.advanceTimeBy(500L)

        // Demo mode is connected
        assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)
        assertTrue(viewModel.uiState.value.isDemoMode)

        // Selecting is allowed in demo mode
        val selected = viewModel.selectJob("job-2")
        assertTrue(selected)
        assertEquals("job-2", viewModel.uiState.value.activeJobId)

        viewModel.disconnect()
        testScheduler.advanceTimeBy(100L)
    }
}
