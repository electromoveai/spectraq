package com.spectraq.app.session

import com.spectraq.app.network.ApiResult
import com.spectraq.app.network.BundleReceipt
import com.spectraq.app.network.RemoteJobSummary
import com.spectraq.app.ui.dashboard.ConnectionStatus
import com.spectraq.app.ui.dashboard.LiveTelemetryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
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
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class SignOffViewModelTest {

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

    private fun createSession(root: File, jobId: String, sessionId: String, startedAt: Long = 1000L): File {
        val dir = File(File(root, jobId), sessionId)
        dir.mkdirs()
        File(dir, "log.jsonl").writeText("{\"k\":\"h\",\"started\":$startedAt}\n", Charsets.UTF_8)
        File(dir, "meta.json").writeText(
            """{"jobId":"$jobId","sessionId":"$sessionId","startedAt":$startedAt,"endedAt":${startedAt + 1000},"lines":1,"bytes":25,"uploaded":false}""",
            Charsets.UTF_8
        )
        return dir
    }

    @Test
    fun `Sign Work Order without any session for the job sets error message`() = runTest(testDispatcher) {
        val root = tempFolder.root
        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = false
        )
        viewModel.sessionRoot = root
        advanceUntilIdle()

        viewModel.signWorkOrder()
        advanceUntilIdle()

        assertEquals("No recorded session for this car", viewModel.uiState.value.errorMessage)
        assertFalse("Work order must not be marked completed without a session", viewModel.uiState.value.isWorkOrderCompleted)
    }

    @Test
    fun `Sign Work Order ends recording if running and uploads newest session`() = runTest(testDispatcher) {
        val root = tempFolder.root
        var signOffCalledWithSessionId: String? = null
        var currentTime = 20_000L

        val fakeUploader = SignOffUploader(
            sessionRoot = root,
            uploader = { jobId, sessionId, body ->
                signOffCalledWithSessionId = sessionId
                val sha = org.json.JSONObject(body).getString("log_sha256")
                ApiResult.Success(BundleReceipt(sessionId = sessionId, logSha256 = sha))
            },
            clock = { currentTime }
        )

        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = false,
            clock = { currentTime },
            signOffUploader = fakeUploader
        )
        viewModel.sessionRoot = root
        advanceUntilIdle()

        // Connect real adapter session
        val transport = TestObdTransport()
        viewModel.connectRealAdapter(
            transport = transport,
            deviceName = "OBD-Test",
            deviceAddress = "00:11:22:33:44:55",
            recordingId = "active-recording-123"
        )
        testScheduler.advanceTimeBy(50L)
        assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)

        // Tapping Sign Work Order should end the recording (same as disconnect)
        viewModel.signWorkOrder(notes = "Work done")
        advanceUntilIdle()

        assertEquals(ConnectionStatus.DISCONNECTED, viewModel.uiState.value.connectionStatus)
        assertTrue(viewModel.uiState.value.isWorkOrderCompleted)
        assertNull(viewModel.uiState.value.errorMessage)
        assertEquals("active-recording-123", signOffCalledWithSessionId)
        assertEquals("uploaded", viewModel.uiState.value.uploadStatus["active-recording-123"])
    }

    @Test
    fun `Sign Work Order with failure retains folder and sets waiting to upload status`() = runTest(testDispatcher) {
        val root = tempFolder.root
        val sessionDir = createSession(root, "job-001", "sess-fail-1")

        val fakeUploader = SignOffUploader(
            sessionRoot = root,
            uploader = { _, _, _ ->
                ApiResult.Error("Server 500 error", statusCode = 500)
            }
        )

        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = false,
            signOffUploader = fakeUploader
        )
        viewModel.sessionRoot = root
        advanceUntilIdle()

        viewModel.signWorkOrder()
        advanceUntilIdle()

        assertTrue(sessionDir.exists())
        assertEquals("waiting to upload", viewModel.uiState.value.uploadStatus["sess-fail-1"])
        val sessionSummary = viewModel.uiState.value.sessions.find { it.sessionId == "sess-fail-1" }
        assertEquals("waiting to upload", sessionSummary?.uploadStatus)
    }

    @Test
    fun `Sign Work Order with 409 sets needs attention status in UI state`() = runTest(testDispatcher) {
        val root = tempFolder.root
        createSession(root, "job-001", "sess-409-ui")

        val fakeUploader = SignOffUploader(
            sessionRoot = root,
            uploader = { _, _, _ ->
                ApiResult.Error("same session with other content", statusCode = 409)
            }
        )

        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = false,
            signOffUploader = fakeUploader
        )
        viewModel.sessionRoot = root
        advanceUntilIdle()

        viewModel.signWorkOrder()
        advanceUntilIdle()

        val expected = "needs attention: same session with other content"
        assertEquals(expected, viewModel.uiState.value.uploadStatus["sess-409-ui"])
        val sessionSummary = viewModel.uiState.value.sessions.find { it.sessionId == "sess-409-ui" }
        assertEquals(expected, sessionSummary?.uploadStatus)
    }

    @Test
    fun `retryPending retries pending sessions and updates UI state`() = runTest(testDispatcher) {
        val root = tempFolder.root
        val sessionDir = createSession(root, "job-001", "sess-retry-ui")
        var currentTime = 1000L

        // Write initial signoff.json marked as attempted 1 time at 1000L
        File(sessionDir, "signoff.json").writeText(
            """{"signed_off_at":"2026-10-14T00:00:00Z","notes":"note","attempts":1,"last_attempt_at":1000}""",
            Charsets.UTF_8
        )

        var uploadSucceeded = false
        val fakeUploader = SignOffUploader(
            sessionRoot = root,
            uploader = { _, sessionId, body ->
                uploadSucceeded = true
                val sha = org.json.JSONObject(body).getString("log_sha256")
                ApiResult.Success(BundleReceipt(sessionId = sessionId, logSha256 = sha))
            },
            clock = { currentTime }
        )

        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = false,
            clock = { currentTime },
            signOffUploader = fakeUploader
        )
        viewModel.sessionRoot = root
        advanceUntilIdle()

        assertFalse("Should not have retried yet because delay has not passed", uploadSucceeded)

        // Advance clock past 30s delay (delay for attempt 1 is 30_000ms)
        currentTime = 35_000L
        viewModel.retryPending()
        advanceUntilIdle()

        assertTrue("Upload should have succeeded upon retryPending", uploadSucceeded)
        assertFalse("Session dir should be deleted", sessionDir.exists())
    }
}

private class TestObdTransport : com.spectraq.app.obd.ObdTransport {
    private var connected = false
    private var lastCmd = ""

    override val isConnected: Boolean get() = connected

    override suspend fun open() {
        connected = true
    }

    override suspend fun close() {
        connected = false
    }

    override suspend fun write(data: String) {
        lastCmd = data.trim().uppercase()
    }

    override suspend fun readUntilPrompt(timeoutMs: Long): String {
        if (!connected) return "UNABLE TO CONNECT\r>"
        val clean = lastCmd.replace(" ", "").replace("\r", "")
        val response = when {
            clean.startsWith("AT") -> "OK\r"
            clean == "010C" -> "41 0C 0F A0\r" // 1000 RPM
            clean == "010D" -> "41 0D 32\r"
            clean == "0111" -> "41 11 20\r"
            clean == "0104" -> "41 04 40\r"
            clean == "0105" -> "41 05 5A\r"
            clean == "0101" -> "41 01 81 07 65 04\r"
            clean == "03" -> "43 00\r"
            clean == "07" -> "47 00\r"
            clean == "0A" -> "4A 00\r"
            clean == "0103" -> "41 03 01 00\r"
            else -> "NO DATA\r"
        }
        return "$response>"
    }
}
