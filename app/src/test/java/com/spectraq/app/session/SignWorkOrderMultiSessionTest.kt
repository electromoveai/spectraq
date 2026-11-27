package com.spectraq.app.session

import com.spectraq.app.network.ApiResult
import com.spectraq.app.network.BundleReceipt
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class SignWorkOrderMultiSessionTest {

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

    private fun createSession(root: File, jobId: String, sessionId: String, startedAt: Long): File {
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
    fun `Sign Work Order uploads two unsent sessions of the job and leaves another job's session alone`() = runTest(testDispatcher) {
        val root = tempFolder.root
        // Job-001 has two unsent sessions (session-1 started earlier than session-2)
        val sess1Dir = createSession(root, "job-001", "sess-1", startedAt = 1000L)
        val sess2Dir = createSession(root, "job-001", "sess-2", startedAt = 2000L)
        // Job-002 has an unsent session
        val otherJobDir = createSession(root, "job-002", "sess-other", startedAt = 1500L)

        val uploadOrder = mutableListOf<String>()
        val signoffNotes = mutableMapOf<String, String?>()

        val fakeUploader = SignOffUploader(
            sessionRoot = root,
            uploader = { jobId, sessionId, body ->
                uploadOrder.add("$jobId/$sessionId")
                val obj = JSONObject(body)
                val notes = if (obj.has("notes") && !obj.isNull("notes")) obj.getString("notes") else null
                signoffNotes["$jobId/$sessionId"] = notes
                val sha = obj.getString("log_sha256")
                ApiResult.Success(BundleReceipt(sessionId = sessionId, logSha256 = sha))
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

        // Active job is "job-001" by default
        assertEquals("job-001", viewModel.uiState.value.activeJobId)

        viewModel.signWorkOrder(notes = "Routine service completed")
        advanceUntilIdle()

        // 1. Both sessions of active job were uploaded oldest first
        assertEquals(listOf("job-001/sess-1", "job-001/sess-2"), uploadOrder)
        assertEquals("Routine service completed", signoffNotes["job-001/sess-1"])
        assertEquals("Routine service completed", signoffNotes["job-001/sess-2"])

        // 2. Both session directories of active job were deleted after successful upload
        assertFalse("sess-1 directory should be removed after upload", sess1Dir.exists())
        assertFalse("sess-2 directory should be removed after upload", sess2Dir.exists())

        // 3. The other job's session directory is untouched
        assertTrue("job-002 session must be left alone", otherJobDir.exists())
        val otherSignoff = File(otherJobDir, "signoff.json")
        assertFalse("job-002 session must not have signoff.json written", otherSignoff.exists())

        // 4. UI state reflections
        assertTrue(viewModel.uiState.value.isWorkOrderCompleted)
        assertNull(viewModel.uiState.value.errorMessage)
        assertEquals("uploaded", viewModel.uiState.value.uploadStatus["sess-1"])
        assertEquals("uploaded", viewModel.uiState.value.uploadStatus["sess-2"])
    }

    @Test
    fun `one failure still uploads the other`() = runTest(testDispatcher) {
        val root = tempFolder.root
        // Job-001 has two unsent sessions
        val sess1Dir = createSession(root, "job-001", "sess-fail", startedAt = 1000L)
        val sess2Dir = createSession(root, "job-001", "sess-ok", startedAt = 2000L)

        val uploadAttempts = mutableListOf<String>()

        val fakeUploader = SignOffUploader(
            sessionRoot = root,
            uploader = { jobId, sessionId, body ->
                uploadAttempts.add(sessionId)
                if (sessionId == "sess-fail") {
                    ApiResult.Error("500 Internal Server Error", statusCode = 500)
                } else {
                    val sha = JSONObject(body).getString("log_sha256")
                    ApiResult.Success(BundleReceipt(sessionId = sessionId, logSha256 = sha))
                }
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

        viewModel.signWorkOrder(notes = "Brake pads replaced")
        advanceUntilIdle()

        // Verify both sessions were attempted despite the first failing
        assertEquals(listOf("sess-fail", "sess-ok"), uploadAttempts)

        // Session 1 failed: folder kept, signoff.json written, marked waiting to upload
        assertTrue("Failed session directory must be retained", sess1Dir.exists())
        val signoff1 = File(sess1Dir, "signoff.json")
        assertTrue("signoff.json must be written for failed session", signoff1.exists())
        val signoff1Json = JSONObject(signoff1.readText(Charsets.UTF_8))
        assertEquals("Brake pads replaced", signoff1Json.getString("notes"))
        assertEquals("waiting to upload", viewModel.uiState.value.uploadStatus["sess-fail"])

        // Session 2 succeeded: folder deleted, marked uploaded
        assertFalse("Succeeded session directory must be deleted", sess2Dir.exists())
        assertEquals("uploaded", viewModel.uiState.value.uploadStatus["sess-ok"])

        // Work order completed flag is set
        assertTrue(viewModel.uiState.value.isWorkOrderCompleted)
    }
}
