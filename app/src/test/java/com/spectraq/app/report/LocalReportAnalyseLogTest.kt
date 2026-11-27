package com.spectraq.app.report

import com.spectraq.app.network.ApiResult
import com.spectraq.app.network.RemoteJobSummary
import com.spectraq.app.network.VisitReport
import com.spectraq.app.obd.fake.FakeAdapter
import com.spectraq.app.ui.dashboard.LiveTelemetryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class LocalReportAnalyseLogTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()
    private val knowledge = FileKnowledgeSource(File("../../contracts/knowledge"))

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testAnalyseLogSavesReport1ThenReport2AndNeverCallsNetwork() = runTest(testDispatcher) {
        val sessionRoot = tempFolder.newFolder("sessions")
        val jobDir = File(sessionRoot, "job-001")
        val sessionDir = File(jobDir, "session-001")
        sessionDir.mkdirs()

        val metaFile = File(sessionDir, "meta.json")
        metaFile.writeText(
            """{"job_id":"job-001","session_id":"session-001","started_at":1000,"ended_at":2000,"bytes":500,"uploaded":false}""",
            Charsets.UTF_8
        )

        val logFile = File(sessionDir, "log.jsonl")
        logFile.writeText(
            """
            {"k":"h","v":1,"job":"job-001","session":"session-001","device":"TestDevice","started":1000}
            {"t":1010,"k":"e","e":"connect","d":{"name":"TestDevice"}}
            {"t":1020,"k":"e","e":"snapshot","d":{"snapshot_id":"snap-001","taken_at_ms":1020,"recording_id":null,"mil_on":true,"stored_codes":["P0217"],"pending_codes":[],"permanent_codes":[],"fuel_system_status":"closed_loop","freeze_frame":{"dtc":"P0217","values":{"coolant":112,"rpm":850}}}}
            {"t":1030,"k":"r","s":"rpm","v":850}
            {"t":1040,"k":"e","e":"disconnect","d":{}}
            """.trimIndent(),
            Charsets.UTF_8
        )

        val failingNetworkFetcher: suspend (String) -> ApiResult<VisitReport> = {
            throw AssertionError("Network reportFetcher must NEVER be called by analyseLog!")
        }

        val testJobsFetcher: suspend () -> ApiResult<List<RemoteJobSummary>> = {
            ApiResult.Success(
                listOf(
                    RemoteJobSummary(
                        id = "job-001",
                        status = "open",
                        complaint = "Overheating",
                        make = "Maruti",
                        model = "Swift",
                        regNo = "MH01AB1234"
                    )
                )
            )
        }

        val viewModel = LiveTelemetryViewModel(
            fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = false),
            autoStartDemo = false,
            autoFetchJob = true,
            autoSyncOutbox = false,
            reportFetcher = failingNetworkFetcher,
            jobsFetcher = testJobsFetcher,
            knowledgeSource = knowledge
        )
        viewModel.sessionRoot = sessionRoot
        advanceUntilIdle()

        // 1. First tap: analyseLog() -> should create report-1.json
        viewModel.analyseLog()
        advanceUntilIdle()

        val report1File = File(sessionDir, "report-1.json")
        assertTrue("report-1.json must be created on first tap", report1File.exists())

        val report1Content = JSONObject(report1File.readText(Charsets.UTF_8))
        assertTrue("report-1.json must contain created_at", report1Content.has("created_at"))
        assertEquals("phone", report1Content.getString("source"))
        assertTrue("report-1.json must contain input", report1Content.has("input"))
        assertTrue("report-1.json must contain report", report1Content.has("report"))

        val uiState1 = viewModel.uiState.value
        assertNotNull("visitReport must be set after analyseLog", uiState1.visitReport)
        assertEquals("fault_found", uiState1.visitReport?.result)
        assertEquals(null, uiState1.reportError)
        assertEquals(
            "Built on this phone from the session log · saved as report-1",
            uiState1.localReportNote
        )

        // 2. Second tap: analyseLog() -> should create report-2.json
        viewModel.analyseLog()
        advanceUntilIdle()

        val report2File = File(sessionDir, "report-2.json")
        assertTrue("report-2.json must be created on second tap", report2File.exists())

        val report2Content = JSONObject(report2File.readText(Charsets.UTF_8))
        assertEquals("phone", report2Content.getString("source"))

        val uiState2 = viewModel.uiState.value
        assertNotNull("visitReport must still be set after second tap", uiState2.visitReport)
        assertEquals(null, uiState2.reportError)
        assertEquals(
            "Built on this phone from the session log · saved as report-2",
            uiState2.localReportNote
        )
    }

    @Test
    fun testAnalyseLogWithNoSnapshotSetsReportError() = runTest(testDispatcher) {
        val sessionRoot = tempFolder.newFolder("sessions")
        val jobDir = File(sessionRoot, "job-001")
        val sessionDir = File(jobDir, "session-empty")
        sessionDir.mkdirs()

        val metaFile = File(sessionDir, "meta.json")
        metaFile.writeText(
            """{"job_id":"job-001","session_id":"session-empty","started_at":1000,"ended_at":2000,"bytes":100,"uploaded":false}""",
            Charsets.UTF_8
        )

        val logFile = File(sessionDir, "log.jsonl")
        logFile.writeText(
            """
            {"k":"h","v":1,"job":"job-001","session":"session-empty","device":"TestDevice","started":1000}
            {"t":1010,"k":"e","e":"connect","d":{"name":"TestDevice"}}
            {"t":1020,"k":"r","s":"rpm","v":850}
            {"t":1030,"k":"e","e":"disconnect","d":{}}
            """.trimIndent(),
            Charsets.UTF_8
        )

        val failingNetworkFetcher: suspend (String) -> ApiResult<VisitReport> = {
            throw AssertionError("Network reportFetcher must not be called")
        }

        val viewModel = LiveTelemetryViewModel(
            fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = false),
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = false,
            reportFetcher = failingNetworkFetcher,
            knowledgeSource = knowledge
        )
        viewModel.sessionRoot = sessionRoot
        advanceUntilIdle()

        viewModel.analyseLog()
        advanceUntilIdle()

        assertEquals("No scan in this session yet", viewModel.uiState.value.reportError)
    }
}
