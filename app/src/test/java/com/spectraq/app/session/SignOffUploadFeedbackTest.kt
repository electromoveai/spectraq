package com.spectraq.app.session

import com.spectraq.app.network.ApiResult
import com.spectraq.app.network.BundleReceipt
import com.spectraq.app.obd.ObdTransport
import com.spectraq.app.ui.dashboard.ConnectionStatus
import com.spectraq.app.ui.dashboard.LiveTelemetryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

@OptIn(ExperimentalCoroutinesApi::class)
class SignOffUploadFeedbackTest {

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

    private fun computeSha256(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun createSessionFolder(
        jobId: String,
        sessionId: String,
        logContent: String = "{\"k\":\"h\",\"v\":1}\n",
        reportFiles: Map<String, String> = emptyMap()
    ): File {
        val root = tempFolder.root
        val jobDir = File(root, jobId)
        val sessionDir = File(jobDir, sessionId)
        sessionDir.mkdirs()

        val logFile = File(sessionDir, "log.jsonl")
        logFile.writeText(logContent, Charsets.UTF_8)

        val metaFile = File(sessionDir, "meta.json")
        metaFile.writeText(
            """{"jobId":"$jobId","sessionId":"$sessionId","startedAt":1000,"endedAt":2000,"lines":1,"bytes":${logContent.length},"uploaded":false}""",
            Charsets.UTF_8
        )

        for ((name, content) in reportFiles) {
            val rFile = File(sessionDir, name)
            rFile.writeText(content, Charsets.UTF_8)
        }

        return sessionDir
    }

    @Test
    fun `success writes the uploaded jsonl line with the server lines before the folder is gone`() = runBlocking {
        val root = tempFolder.root
        val sessionDir = createSessionFolder(
            jobId = "job-101",
            sessionId = "sess-202",
            reportFiles = mapOf(
                "report-1.json" to "{\"summary\":\"ok\"}",
                "report-2.json" to "{\"summary\":\"clear\"}"
            )
        )
        val logBytes = File(sessionDir, "log.jsonl").readBytes()
        val expectedSha = computeSha256(logBytes)
        val expectedClockMs = 123456789L
        val expectedServerLines = 9876L

        var folderExistedWhenRecorded = false
        var uploadedFileExistedWhenRecorded = false
        var recordedLinesInFileWhenRecorded: String? = null

        val uploader = SignOffUploader(
            sessionRoot = root,
            uploader = { _, sessionId, _ ->
                ApiResult.Success(
                    BundleReceipt(
                        sessionId = sessionId,
                        logSha256 = expectedSha,
                        lines = expectedServerLines,
                        slices = 1,
                        reports = 2
                    )
                )
            },
            clock = { expectedClockMs },
            onUploadRecorded = { dir ->
                folderExistedWhenRecorded = dir.exists()
                val uploadedFile = File(root, "uploaded.jsonl")
                uploadedFileExistedWhenRecorded = uploadedFile.exists()
                if (uploadedFileExistedWhenRecorded) {
                    recordedLinesInFileWhenRecorded = uploadedFile.readText(Charsets.UTF_8)
                }
            }
        )

        val result = uploader.signOff("job-101", "sess-202")

        assertTrue("Upload must succeed", result is ApiResult.Success)
        assertTrue("Session folder must still exist when uploaded.jsonl is written", folderExistedWhenRecorded)
        assertTrue("uploaded.jsonl must exist when callback runs", uploadedFileExistedWhenRecorded)
        assertNotNull(recordedLinesInFileWhenRecorded)

        // Verify the content written before deletion
        val uploadedLine = JSONObject(recordedLinesInFileWhenRecorded!!.trim())
        assertEquals("job-101", uploadedLine.getString("job"))
        assertEquals("sess-202", uploadedLine.getString("session"))
        assertEquals(expectedClockMs, uploadedLine.getLong("uploaded_at"))
        assertEquals(expectedServerLines, uploadedLine.getLong("lines"))
        assertEquals(2, uploadedLine.getInt("reports"))

        // After signOff, folder must be gone
        assertFalse("Session folder must be deleted after confirmed upload", sessionDir.exists())

        // File must still persist after session folder is gone
        val uploadedFile = File(root, "uploaded.jsonl")
        assertTrue(uploadedFile.exists())
    }

    @Test
    fun `a network error writes nothing`() = runBlocking {
        val root = tempFolder.root
        val sessionDir = createSessionFolder("job-net", "sess-net")

        val uploader = SignOffUploader(
            sessionRoot = root,
            uploader = { _, _, _ ->
                ApiResult.Error("Network timeout: connection failed")
            },
            clock = { 50000L }
        )

        val result = uploader.signOff("job-net", "sess-net")

        assertTrue("Result must be error", result is ApiResult.Error)
        assertTrue("Session folder must be retained on error", sessionDir.exists())

        val uploadedFile = File(root, "uploaded.jsonl")
        assertFalse("uploaded.jsonl must not be written on network error", uploadedFile.exists())
    }

    @Test
    fun `the list of uploads for a job is newest first and capped at 5`() {
        val root = tempFolder.root
        val store = SessionStore(root)

        // Write 7 uploads for job-A with different timestamps and 2 uploads for job-B
        val uploadedFile = File(root, "uploaded.jsonl")
        val lines = listOf(
            JSONObject(mapOf("job" to "job-A", "session" to "s1", "uploaded_at" to 1000L, "lines" to 10, "reports" to 0)).toString(),
            JSONObject(mapOf("job" to "job-B", "session" to "sb1", "uploaded_at" to 1500L, "lines" to 15, "reports" to 0)).toString(),
            JSONObject(mapOf("job" to "job-A", "session" to "s2", "uploaded_at" to 2000L, "lines" to 20, "reports" to 1)).toString(),
            JSONObject(mapOf("job" to "job-A", "session" to "s3", "uploaded_at" to 3000L, "lines" to 30, "reports" to 1)).toString(),
            JSONObject(mapOf("job" to "job-A", "session" to "s4", "uploaded_at" to 4000L, "lines" to 40, "reports" to 0)).toString(),
            JSONObject(mapOf("job" to "job-B", "session" to "sb2", "uploaded_at" to 4500L, "lines" to 45, "reports" to 0)).toString(),
            JSONObject(mapOf("job" to "job-A", "session" to "s5", "uploaded_at" to 5000L, "lines" to 50, "reports" to 2)).toString(),
            JSONObject(mapOf("job" to "job-A", "session" to "s6", "uploaded_at" to 6000L, "lines" to 60, "reports" to 2)).toString(),
            JSONObject(mapOf("job" to "job-A", "session" to "s7", "uploaded_at" to 7000L, "lines" to 70, "reports" to 1)).toString()
        )
        uploadedFile.writeText(lines.joinToString("\n") + "\n", Charsets.UTF_8)

        val uploadsJobA = store.listUploaded("job-A")
        assertEquals("List of uploads for job-A must be capped at 5", 5, uploadsJobA.size)

        // Newest first order
        assertEquals("s7", uploadsJobA[0].session)
        assertEquals(7000L, uploadsJobA[0].uploadedAt)
        assertEquals(70L, uploadsJobA[0].lines)

        assertEquals("s6", uploadsJobA[1].session)
        assertEquals(6000L, uploadsJobA[1].uploadedAt)
        assertEquals(60L, uploadsJobA[1].lines)

        assertEquals("s5", uploadsJobA[2].session)
        assertEquals(5000L, uploadsJobA[2].uploadedAt)
        assertEquals(50L, uploadsJobA[2].lines)

        assertEquals("s4", uploadsJobA[3].session)
        assertEquals(4000L, uploadsJobA[3].uploadedAt)
        assertEquals(40L, uploadsJobA[3].lines)

        assertEquals("s3", uploadsJobA[4].session)
        assertEquals(3000L, uploadsJobA[4].uploadedAt)
        assertEquals(30L, uploadsJobA[4].lines)

        // getUploadedSessions alias produces same result
        val aliasJobA = store.getUploadedSessions("job-A")
        assertEquals(5, aliasJobA.size)
        assertEquals(7000L, aliasJobA[0].uploadedAt)

        // Job-B has 2 uploads
        val uploadsJobB = store.listUploaded("job-B")
        assertEquals(2, uploadsJobB.size)
        assertEquals(4500L, uploadsJobB[0].uploadedAt)
        assertEquals(1500L, uploadsJobB[1].uploadedAt)

        // Job-C has 0 uploads
        val uploadsJobC = store.listUploaded("job-C")
        assertTrue(uploadsJobC.isEmpty())

        // SessionStore.list() must NEVER treat uploaded.jsonl as a job folder
        val sessionsOnDisk = store.list()
        assertTrue("uploaded.jsonl must not be treated as a job folder", sessionsOnDisk.isEmpty())
    }

    @Test
    fun `after signWorkOrder isDriveActive is false`() = runTest(testDispatcher) {
        val root = tempFolder.root
        createSessionFolder("job-001", "sess-test")

        val fakeUploader = SignOffUploader(
            sessionRoot = root,
            uploader = { _, sessionId, _ ->
                ApiResult.Success(BundleReceipt(sessionId = sessionId, logSha256 = "dummy", lines = 50))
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

        // isDriveActive starts as true
        assertTrue("isDriveActive must default to true", viewModel.uiState.value.isDriveActive)

        viewModel.signWorkOrder()
        advanceUntilIdle()

        // After signWorkOrder, isDriveActive must be false
        assertFalse("isDriveActive must be false after signWorkOrder", viewModel.uiState.value.isDriveActive)
        assertTrue("Checklist item 1 (!isDriveActive) must be satisfied", !viewModel.uiState.value.isDriveActive)

        // Connecting again sets isDriveActive back to true
        viewModel.connectDemo()
        testScheduler.advanceTimeBy(100L)
        assertTrue("Connecting again sets isDriveActive true", viewModel.uiState.value.isDriveActive)
        viewModel.disconnect()
    }

    @Test
    fun `signWorkOrder when recording is running ends recording and sets isDriveActive false`() = runTest(testDispatcher) {
        val root = tempFolder.root
        var signOffInvoked = false

        val fakeUploader = SignOffUploader(
            sessionRoot = root,
            uploader = { _, sessionId, body ->
                signOffInvoked = true
                val sha = JSONObject(body).getString("log_sha256")
                ApiResult.Success(BundleReceipt(sessionId = sessionId, logSha256 = sha, lines = 100))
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

        // Connect a transport to simulate active recording
        val transport = object : ObdTransport {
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
                    else -> "NO DATA\r"
                }
                return "$response>"
            }
        }

        viewModel.connectRealAdapter(
            transport = transport,
            deviceName = "OBD-Live",
            deviceAddress = "11:22:33:44:55:66",
            recordingId = "active-rec-01"
        )
        testScheduler.advanceTimeBy(50L)

        assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)
        assertTrue(viewModel.uiState.value.isDriveActive)

        viewModel.signWorkOrder()
        advanceUntilIdle()

        assertEquals(ConnectionStatus.DISCONNECTED, viewModel.uiState.value.connectionStatus)
        assertFalse("isDriveActive must be false after signWorkOrder ends recording", viewModel.uiState.value.isDriveActive)
        assertTrue("signOff must have been invoked", signOffInvoked)
        assertEquals("uploaded", viewModel.uiState.value.uploadStatus["active-rec-01"])

        // UI state now has uploaded session with server lines
        assertEquals(1, viewModel.uiState.value.uploadedSessions.size)
        assertEquals(100L, viewModel.uiState.value.uploadedSessions.first().lines)

        viewModel.disconnect()
    }

    @Test
    fun `uploaded jsonl keeps only newest 50 lines`() = runBlocking {
        val root = tempFolder.root
        val uploader = SignOffUploader(
            sessionRoot = root,
            uploader = { _, sessionId, _ ->
                ApiResult.Success(BundleReceipt(sessionId = sessionId, logSha256 = "sha", lines = 10))
            }
        )

        // Prepopulate uploaded.jsonl with 49 lines
        val uploadedFile = File(root, "uploaded.jsonl")
        val lines = (1..49).map { i ->
            JSONObject(mapOf("job" to "job-001", "session" to "s-$i", "uploaded_at" to (i * 1000L), "lines" to i, "reports" to 0)).toString()
        }
        uploadedFile.writeText(lines.joinToString("\n") + "\n", Charsets.UTF_8)

        // Add 50th
        val s50 = createSessionFolder("job-001", "s-50")
        val sha50 = computeSha256(File(s50, "log.jsonl").readBytes())
        val u50 = SignOffUploader(root, uploader = { _, sid, _ -> ApiResult.Success(BundleReceipt(sessionId = sid, logSha256 = sha50, lines = 50)) })
        u50.signOff("job-001", "s-50")

        assertEquals(50, uploadedFile.readLines().filter { it.isNotBlank() }.size)

        // Add 51st -> should drop line 1 (s-1) and keep 50
        val s51 = createSessionFolder("job-001", "s-51")
        val sha51 = computeSha256(File(s51, "log.jsonl").readBytes())
        val u51 = SignOffUploader(root, uploader = { _, sid, _ -> ApiResult.Success(BundleReceipt(sessionId = sid, logSha256 = sha51, lines = 51)) })
        u51.signOff("job-001", "s-51")

        val currentLines = uploadedFile.readLines().filter { it.isNotBlank() }
        assertEquals(50, currentLines.size)
        val firstRecord = JSONObject(currentLines.first())
        assertEquals("s-2", firstRecord.getString("session"))
        val lastRecord = JSONObject(currentLines.last())
        assertEquals("s-51", lastRecord.getString("session"))
    }

    @Test
    fun `failure to write uploaded jsonl does not block folder delete or change result`() = runBlocking {
        val root = tempFolder.root
        val sessionDir = createSessionFolder("job-err", "sess-err")
        val sha = computeSha256(File(sessionDir, "log.jsonl").readBytes())

        // Create uploaded.jsonl as a directory so writing to it will fail
        val unwritable = File(root, "uploaded.jsonl")
        unwritable.mkdir()

        val uploader = SignOffUploader(
            sessionRoot = root,
            uploader = { _, sid, _ ->
                ApiResult.Success(BundleReceipt(sessionId = sid, logSha256 = sha, lines = 99))
            }
        )

        val result = uploader.signOff("job-err", "sess-err")

        assertTrue("Upload must succeed even if writing uploaded.jsonl throws", result is ApiResult.Success)
        assertFalse("Session folder must still be deleted", sessionDir.exists())
    }
}
