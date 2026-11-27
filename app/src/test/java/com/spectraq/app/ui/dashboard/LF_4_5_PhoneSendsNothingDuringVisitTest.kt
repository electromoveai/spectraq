package com.spectraq.app.ui.dashboard

import com.spectraq.app.network.ApiResult
import com.spectraq.app.network.RemoteJobSummary
import com.spectraq.app.network.VisitReport
import com.spectraq.app.obd.fake.FakeAdapter
import com.spectraq.app.report.FileKnowledgeSource
import com.spectraq.app.telemetry.OutboxManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class LF_4_5_PhoneSendsNothingDuringVisitTest {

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
    fun `the app-path factory gives liveUpload = false`() = runTest(testDispatcher) {
        val appVm = LiveTelemetryViewModel.Factory.create(LiveTelemetryViewModel::class.java)
        assertFalse("App-path Factory must create ViewModel with liveUpload = false", appVm.liveUpload)
        assertFalse("App-path Factory must have demo off", appVm.uiState.value.isDemoMode)

        val createAppVm = LiveTelemetryViewModel.createAppViewModel()
        assertFalse("createAppViewModel must provide liveUpload = false", createAppVm.liveUpload)

        val defaultVm = LiveTelemetryViewModel(autoStartDemo = false, autoFetchJob = false)
        assertTrue("Default constructor must keep liveUpload = true for existing tests", defaultVm.liveUpload)
        defaultVm.disconnect()
        runCurrent()
    }

    @Test
    fun `with liveUpload = false a 30-second fake recording puts 0 entries in outbox and makes 0 API calls while session log has readings and snapshot event`() =
        runTest(testDispatcher) {
            val sessionRoot = tempFolder.newFolder("sessions_live_off")
            val outbox = OutboxManager()
            val fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = true)

            var apiCallCount = 0
            val failingReportFetcher: suspend (String) -> ApiResult<VisitReport> = {
                apiCallCount++
                throw AssertionError("No reportFetcher API call expected during recording")
            }
            val failingJobsFetcher: suspend () -> ApiResult<List<RemoteJobSummary>> = {
                apiCallCount++
                throw AssertionError("No jobsFetcher API call expected during recording")
            }

            val viewModel = LiveTelemetryViewModel(
                fakeAdapter = fakeAdapter,
                outbox = outbox,
                autoStartDemo = false,
                autoFetchJob = false,
                autoSyncOutbox = true,
                liveUpload = false,
                reportFetcher = failingReportFetcher,
                jobsFetcher = failingJobsFetcher
            )
            viewModel.sessionRoot = sessionRoot

            // Connect fake adapter as real vehicle
            viewModel.connectRealAdapter(fakeAdapter, "Fake ELM327")
            testScheduler.advanceTimeBy(500L)
            runCurrent()

            // Run recording for 30 seconds (3 segment intervals of 10s each)
            testScheduler.advanceTimeBy(30_000L)
            runCurrent()

            // Invariants: 0 entries in outbox, 0 pending, 0 API calls
            assertEquals("Outbox pending count must be 0 with liveUpload = false", 0, outbox.pendingCount)
            assertEquals("Total segments enqueued must be 0", 0, outbox.totalSegmentsEnqueued)
            assertEquals("Total snapshots enqueued must be 0", 0, outbox.totalSnapshotsEnqueued)
            assertEquals("Segment entries list must be empty", 0, outbox.segmentEntries.size)
            assertEquals("Snapshot entries list must be empty", 0, outbox.snapshotEntries.size)
            assertEquals("UI outboxPendingCount must be 0", 0, viewModel.uiState.value.outboxPendingCount)
            assertEquals("Zero API calls must have been made", 0, apiCallCount)

            // Stop polling before ending test
            viewModel.disconnect()
            runCurrent()

            // Check session log on disk
            val jobDir = File(sessionRoot, "job-001")
            assertTrue("Job directory should exist", jobDir.exists() && jobDir.isDirectory)
            val sessionDirs = jobDir.listFiles()?.filter { it.isDirectory } ?: emptyList()
            assertEquals("Exactly one session directory should exist", 1, sessionDirs.size)

            val logFile = File(sessionDirs.first(), "log.jsonl")
            assertTrue("log.jsonl must exist on disk", logFile.exists())

            val lines = logFile.readLines(Charsets.UTF_8).filter { it.isNotBlank() }
            val events = lines.map { JSONObject(it) }

            // Verify session log has readings
            val readings = events.filter { it.optString("k") == "r" }
            assertTrue("Session log must contain telemetry readings", readings.isNotEmpty())
            assertTrue("Session log must contain rpm readings", readings.any { it.optString("s") == "rpm" })
            assertTrue("Session log must contain speed readings", readings.any { it.optString("s") == "speed" })

            // Verify session log has snapshot event
            val snapshotEvent = events.find { it.optString("k") == "e" && it.optString("e") == "snapshot" }
            assertNotNull("Session log must contain snapshot event", snapshotEvent)
            val snapPayload = snapshotEvent!!.getJSONObject("d")
            assertTrue("Snapshot event must have stored_codes", snapPayload.has("stored_codes"))
            assertTrue("Stored codes must not be empty", snapPayload.getJSONArray("stored_codes").length() > 0)
        }

    @Test
    fun `What's wrong on the app path saves a phone report and calls no network`() =
        runTest(testDispatcher) {
            val sessionRoot = tempFolder.newFolder("sessions_report")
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

            var networkCalls = 0
            val failingNetworkFetcher: suspend (String) -> ApiResult<VisitReport> = {
                networkCalls++
                throw AssertionError("Network reportFetcher must NEVER be called by What's wrong (analyseLog)!")
            }

            val knowledge = FileKnowledgeSource(File("../../contracts/knowledge"))

            // App-path configuration: liveUpload = false
            val viewModel = LiveTelemetryViewModel(
                fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = false),
                autoStartDemo = false,
                autoFetchJob = false,
                autoSyncOutbox = false,
                liveUpload = false,
                reportFetcher = failingNetworkFetcher,
                knowledgeSource = knowledge
            )
            viewModel.sessionRoot = sessionRoot
            runCurrent()

            // Trigger "What's wrong?" (which runs analyseLog)
            viewModel.analyseLog()
            runCurrent()

            assertEquals("Zero network calls must be made", 0, networkCalls)
            assertNotNull("visitReport must be populated", viewModel.uiState.value.visitReport)
            assertNull("No report error expected", viewModel.uiState.value.reportError)
            assertEquals(
                "Built on this phone from the session log · saved as report-1",
                viewModel.uiState.value.localReportNote
            )

            val savedReportFile = File(sessionDir, "report-1.json")
            assertTrue("report-1.json must exist in session directory", savedReportFile.exists())

            val reportJson = JSONObject(savedReportFile.readText(Charsets.UTF_8))
            assertEquals("phone", reportJson.getString("source"))
            assertTrue(reportJson.has("report"))
        }

    @Test
    fun `checklist item 2 follows the report file`() = runTest(testDispatcher) {
        val sessionRoot = tempFolder.newFolder("sessions_checklist")
        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = false,
            liveUpload = false
        )
        viewModel.sessionRoot = sessionRoot
        runCurrent()

        // Initially no session folder exists
        assertFalse("Checklist item 2 must be false with no sessions", viewModel.uiState.value.hasPhoneReport)
        assertFalse(viewModel.hasReportForActiveCar())

        // Create session 1 without report
        val jobDir = File(sessionRoot, "job-001")
        val session1Dir = File(jobDir, "session-001")
        session1Dir.mkdirs()
        File(session1Dir, "meta.json").writeText(
            """{"job_id":"job-001","session_id":"session-001","started_at":1000,"ended_at":2000,"bytes":100,"uploaded":false}""",
            Charsets.UTF_8
        )
        File(session1Dir, "log.jsonl").writeText("""{"k":"h","v":1}""" + "\n", Charsets.UTF_8)

        viewModel.refreshSessionsList()
        assertFalse("Checklist item 2 must be false when session has no report", viewModel.uiState.value.hasPhoneReport)
        assertFalse(viewModel.hasReportForActiveCar())

        // Add report-1.json to session 1
        File(session1Dir, "report-1.json").writeText("""{"source":"phone"}""", Charsets.UTF_8)
        viewModel.refreshSessionsList()
        assertTrue("Checklist item 2 must be true when newest session has report", viewModel.uiState.value.hasPhoneReport)
        assertTrue(viewModel.hasReportForActiveCar())

        // Create session 2 (newer started_at) without report
        val session2Dir = File(jobDir, "session-002")
        session2Dir.mkdirs()
        File(session2Dir, "meta.json").writeText(
            """{"job_id":"job-001","session_id":"session-002","started_at":3000,"ended_at":4000,"bytes":100,"uploaded":false}""",
            Charsets.UTF_8
        )
        File(session2Dir, "log.jsonl").writeText("""{"k":"h","v":1}""" + "\n", Charsets.UTF_8)

        viewModel.refreshSessionsList()
        assertFalse(
            "Checklist item 2 must be false when the newest session has no report (even if older session has one)",
            viewModel.uiState.value.hasPhoneReport
        )
        assertFalse(viewModel.hasReportForActiveCar())

        // Add report-1.json to session 2
        File(session2Dir, "report-1.json").writeText("""{"source":"phone"}""", Charsets.UTF_8)
        viewModel.refreshSessionsList()
        assertTrue("Checklist item 2 must be true when newest session now has report", viewModel.uiState.value.hasPhoneReport)
        assertTrue(viewModel.hasReportForActiveCar())

        // Switch active car to job-002 which has no reports
        viewModel.selectJob("job-002")
        runCurrent()
        assertFalse("Checklist item 2 must be false for job with no reports", viewModel.uiState.value.hasPhoneReport)

        // Switch back to job-001
        viewModel.selectJob("job-001")
        runCurrent()
        assertTrue("Checklist item 2 must be true when switching back to car with report", viewModel.uiState.value.hasPhoneReport)
    }

    @Test
    fun `stop recording ends recording and sends nothing when live upload is off`() = runTest(testDispatcher) {
        val outbox = OutboxManager()
        val viewModel = LiveTelemetryViewModel(
            outbox = outbox,
            autoStartDemo = false,
            autoFetchJob = false,
            liveUpload = false
        )

        // isDriveActive starts as true
        assertTrue("Recording starts active", viewModel.uiState.value.isDriveActive)

        // Stop recording
        viewModel.stopRecording()
        runCurrent()

        // Recording is stopped
        assertFalse("Recording must be stopped", viewModel.uiState.value.isDriveActive)
        assertEquals("No entries enqueued in outbox", 0, outbox.pendingCount)
    }
}
