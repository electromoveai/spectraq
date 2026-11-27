package com.spectraq.app.session

import com.spectraq.app.network.ApiResult
import com.spectraq.app.network.BundleReceipt
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.GZIPInputStream

class SignOffUploaderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createSessionFolder(
        jobId: String = "job-001",
        sessionId: String = "session-001",
        logContent: String = "{\"k\":\"h\",\"v\":1}\n{\"k\":\"r\",\"s\":\"rpm\",\"v\":1200}\n",
        metaContent: String = "{\"jobId\":\"$jobId\",\"sessionId\":\"$sessionId\",\"startedAt\":1000,\"endedAt\":2000,\"lines\":2,\"bytes\":50,\"uploaded\":false}",
        reportFiles: Map<String, String> = emptyMap()
    ): File {
        val root = tempFolder.root
        val jobDir = File(root, jobId)
        val sessionDir = File(jobDir, sessionId)
        sessionDir.mkdirs()

        val logFile = File(sessionDir, "log.jsonl")
        logFile.writeText(logContent, Charsets.UTF_8)

        val metaFile = File(sessionDir, "meta.json")
        metaFile.writeText(metaContent, Charsets.UTF_8)

        for ((name, content) in reportFiles) {
            val rFile = File(sessionDir, name)
            rFile.writeText(content, Charsets.UTF_8)
        }

        return sessionDir
    }

    private fun computeSha256(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun decompressGzip(bytes: ByteArray): ByteArray {
        val inputStream = GZIPInputStream(ByteArrayInputStream(bytes))
        return inputStream.readBytes()
    }

    @Test
    fun `success deletes the folder`() = runBlocking {
        val sessionDir = createSessionFolder("job-success", "sess-1")
        val logBytes = File(sessionDir, "log.jsonl").readBytes()
        val expectedSha = computeSha256(logBytes)

        val uploader = SignOffUploader(
            sessionRoot = tempFolder.root,
            uploader = { jobId, sessionId, body ->
                ApiResult.Success(
                    BundleReceipt(
                        sessionId = sessionId,
                        logSha256 = expectedSha,
                        lines = 2,
                        slices = 1,
                        reports = 0,
                        duplicate = false
                    )
                )
            }
        )

        val result = uploader.signOff("job-success", "sess-1", "Repair finished")

        assertTrue("Upload must succeed", result is ApiResult.Success)
        assertFalse("Session folder must be deleted upon confirmed checksum", sessionDir.exists())
        assertEquals("uploaded", uploader.getStatus("job-success", "sess-1"))
    }

    @Test
    fun `network error keeps the folder and a later retryPending uploads it`() = runBlocking {
        val sessionDir = createSessionFolder("job-net", "sess-net")
        val logBytes = File(sessionDir, "log.jsonl").readBytes()
        val expectedSha = computeSha256(logBytes)

        var currentTime = 100_000L
        var shouldFail = true

        val uploader = SignOffUploader(
            sessionRoot = tempFolder.root,
            uploader = { jobId, sessionId, body ->
                if (shouldFail) {
                    ApiResult.Error("Network failure", statusCode = null)
                } else {
                    ApiResult.Success(
                        BundleReceipt(
                            sessionId = sessionId,
                            logSha256 = expectedSha
                        )
                    )
                }
            },
            clock = { currentTime }
        )

        // 1. Initial attempt fails
        val result = uploader.signOff("job-net", "sess-net", "Mechanic note")
        assertTrue("Initial attempt returns error", result is ApiResult.Error)
        assertTrue("Session folder must NOT be deleted on error", sessionDir.exists())

        val signoffFile = File(sessionDir, "signoff.json")
        assertTrue("signoff.json must exist", signoffFile.exists())
        val signoffJson = JSONObject(signoffFile.readText(Charsets.UTF_8))
        assertEquals(1, signoffJson.getInt("attempts"))
        assertEquals("Network failure", signoffJson.getString("last_error"))
        assertEquals(100_000L, signoffJson.getLong("last_attempt_at"))
        assertEquals("waiting to upload", uploader.getStatus("job-net", "sess-net"))

        // 2. Retry before delay (30s) -> should NOT attempt
        currentTime = 110_000L // 10s elapsed
        shouldFail = false
        val retried1 = uploader.retryPending()
        assertTrue("Must not retry before backoff delay", retried1.isEmpty())
        assertTrue("Session folder still exists", sessionDir.exists())

        // 3. Retry after delay (30s) -> should attempt and succeed
        currentTime = 131_000L // 31s elapsed
        val retried2 = uploader.retryPending()
        assertEquals(1, retried2.size)
        assertTrue(retried2[0] is ApiResult.Success)
        assertFalse("Session folder must be deleted after successful retry", sessionDir.exists())
        assertEquals("uploaded", uploader.getStatus("job-net", "sess-net"))
    }

    @Test
    fun `wrong log_sha256 in the answer keeps the folder`() = runBlocking {
        val sessionDir = createSessionFolder("job-mismatch", "sess-mismatch")

        val uploader = SignOffUploader(
            sessionRoot = tempFolder.root,
            uploader = { jobId, sessionId, body ->
                ApiResult.Success(
                    BundleReceipt(
                        sessionId = sessionId,
                        logSha256 = "deadbeef1234wronghash"
                    )
                )
            }
        )

        val result = uploader.signOff("job-mismatch", "sess-mismatch", null)

        assertTrue("Must return error on checksum mismatch", result is ApiResult.Error)
        val err = result as ApiResult.Error
        assertEquals(400, err.statusCode)
        assertTrue(err.message.contains("checksum mismatch"))

        assertTrue("Folder must NOT be deleted when checksum mismatches", sessionDir.exists())
        val signoffFile = File(sessionDir, "signoff.json")
        val signoffJson = JSONObject(signoffFile.readText(Charsets.UTF_8))
        assertEquals(1, signoffJson.getInt("attempts"))
        assertTrue(signoffJson.getString("last_error").contains("checksum mismatch"))
    }

    @Test
    fun `409 stops retrying`() = runBlocking {
        val sessionDir = createSessionFolder("job-409", "sess-409")
        var currentTime = 10_000L
        var uploadCalls = 0

        val uploader = SignOffUploader(
            sessionRoot = tempFolder.root,
            uploader = { _, _, _ ->
                uploadCalls++
                ApiResult.Error("same session with other content", statusCode = 409)
            },
            clock = { currentTime }
        )

        val result = uploader.signOff("job-409", "sess-409")
        assertTrue(result is ApiResult.Error)
        assertEquals(1, uploadCalls)
        assertTrue("Folder must be kept", sessionDir.exists())

        val signoffFile = File(sessionDir, "signoff.json")
        val signoffJson = JSONObject(signoffFile.readText(Charsets.UTF_8))
        assertTrue("needs_attention must be true on 409", signoffJson.getBoolean("needs_attention"))
        assertEquals("needs attention: same session with other content", uploader.getStatus("job-409", "sess-409"))

        // Advance time by 1 hour and attempt retry
        currentTime = 4_000_000L
        val retried = uploader.retryPending()
        assertTrue("retryPending must not retry sessions that need attention", retried.isEmpty())
        assertEquals("uploader must not be called again", 1, uploadCalls)
        assertTrue(sessionDir.exists())
    }

    @Test
    fun `413 stops retrying`() = runBlocking {
        val sessionDir = createSessionFolder("job-413", "sess-413")
        var uploadCalls = 0

        val uploader = SignOffUploader(
            sessionRoot = tempFolder.root,
            uploader = { _, _, _ ->
                uploadCalls++
                ApiResult.Error("log over 20 MB", statusCode = 413)
            },
            clock = { 50_000L }
        )

        val result = uploader.signOff("job-413", "sess-413")
        assertTrue(result is ApiResult.Error)
        assertEquals(1, uploadCalls)

        assertEquals("needs attention: log over 20 MB", uploader.getStatus("job-413", "sess-413"))

        val retried = uploader.retryPending()
        assertTrue(retried.isEmpty())
        assertEquals(1, uploadCalls)
    }

    @Test
    fun `the body has the right sha256 of the raw log and base64 gzip that decodes back to the same bytes`() = runBlocking {
        val rawLogText = "{\"k\":\"h\",\"started\":1000}\n{\"k\":\"r\",\"s\":\"speed\",\"v\":65.5}\n{\"k\":\"e\",\"e\":\"disconnect\"}\n"
        val sessionDir = createSessionFolder("job-body", "sess-body", logContent = rawLogText)
        val rawBytes = rawLogText.toByteArray(Charsets.UTF_8)
        val expectedSha = computeSha256(rawBytes)

        var capturedBody: String? = null

        val uploader = SignOffUploader(
            sessionRoot = tempFolder.root,
            uploader = { _, _, body ->
                capturedBody = body
                ApiResult.Success(BundleReceipt("sess-body", expectedSha))
            }
        )

        uploader.signOff("job-body", "sess-body")

        assertNotNull("Uploader must have received body", capturedBody)
        val bodyJson = JSONObject(capturedBody!!)

        // Check SHA256 in body matches raw bytes SHA256
        val bodySha = bodyJson.getString("log_sha256")
        assertEquals(expectedSha, bodySha)

        // Decode base64 gzip and decompress
        val b64Gz = bodyJson.getString("log_gz_b64")
        val gzBytes = Base64.getDecoder().decode(b64Gz)
        val decompressedBytes = decompressGzip(gzBytes)
        assertArrayEquals(rawBytes, decompressedBytes)
        assertEquals(rawLogText, String(decompressedBytes, Charsets.UTF_8))
    }

    @Test
    fun `reports and notes are in the body`() = runBlocking {
        val report1 = """{"result":"fault_found","dtcs":["P0217"]}"""
        val report2 = """{"result":"all_clear","dtcs":[]}"""
        val sessionDir = createSessionFolder(
            jobId = "job-rep",
            sessionId = "sess-rep",
            reportFiles = mapOf(
                "report-1.json" to report1,
                "report-2.json" to report2
            )
        )

        var capturedBody: String? = null
        val uploader = SignOffUploader(
            sessionRoot = tempFolder.root,
            uploader = { _, _, body ->
                capturedBody = body
                ApiResult.Success(BundleReceipt("sess-rep", JSONObject(body).getString("log_sha256")))
            }
        )

        uploader.signOff("job-rep", "sess-rep", notes = "Coolant sensor replaced, test drive ok")

        assertNotNull(capturedBody)
        val bodyJson = JSONObject(capturedBody!!)

        // Verify notes
        assertEquals("Coolant sensor replaced, test drive ok", bodyJson.getString("notes"))

        // Verify reports array
        val reportsArr = bodyJson.getJSONArray("reports")
        assertEquals(2, reportsArr.length())

        val r1 = reportsArr.getJSONObject(0)
        assertEquals("report-1.json", r1.getString("name"))
        assertEquals("fault_found", r1.getJSONObject("content").getString("result"))

        val r2 = reportsArr.getJSONObject(1)
        assertEquals("report-2.json", r2.getString("name"))
        assertEquals("all_clear", r2.getJSONObject("content").getString("result"))

        // Verify signed_off_at is ISO 8601 UTC string
        assertTrue(bodyJson.has("signed_off_at"))
        val signedOffAt = bodyJson.getString("signed_off_at")
        assertTrue(signedOffAt.endsWith("Z"))
    }

    @Test
    fun `signoff_json is written before the first attempt`() = runBlocking {
        val sessionDir = createSessionFolder("job-signfirst", "sess-signfirst")
        var signoffExistsDuringUpload = false

        val uploader = SignOffUploader(
            sessionRoot = tempFolder.root,
            uploader = { _, _, body ->
                val signoffFile = File(sessionDir, "signoff.json")
                signoffExistsDuringUpload = signoffFile.exists() && signoffFile.length() > 0
                ApiResult.Success(BundleReceipt("sess-signfirst", JSONObject(body).getString("log_sha256")))
            }
        )

        uploader.signOff("job-signfirst", "sess-signfirst", notes = "Pre-upload check")

        assertTrue("signoff.json must be written before the uploader is called", signoffExistsDuringUpload)
    }

    @Test
    fun `retry delay schedule follows 30s 1min 2min 5min and 10min`() {
        val uploader = SignOffUploader(tempFolder.root)
        assertEquals(0L, uploader.getRetryDelayMs(0))
        assertEquals(30_000L, uploader.getRetryDelayMs(1))
        assertEquals(60_000L, uploader.getRetryDelayMs(2))
        assertEquals(120_000L, uploader.getRetryDelayMs(3))
        assertEquals(300_000L, uploader.getRetryDelayMs(4))
        assertEquals(600_000L, uploader.getRetryDelayMs(5))
        assertEquals(600_000L, uploader.getRetryDelayMs(10))
    }

    @Test
    fun `never deletes folder without signoff_json`() = runBlocking {
        val sessionDir = createSessionFolder("job-nosign", "sess-nosign")
        // No signoff.json created

        val uploader = SignOffUploader(
            sessionRoot = tempFolder.root,
            uploader = { _, _, _ -> ApiResult.Success(BundleReceipt("sess-nosign", "any")) }
        )

        val retried = uploader.retryPending()
        assertTrue(retried.isEmpty())
        assertTrue("Session without signoff.json must never be deleted", sessionDir.exists())
    }
}
