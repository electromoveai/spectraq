package com.spectraq.app.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.net.CookieHandler
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Native Android HTTP networking client for connecting SpectraQ Mobile to the backend.
 * Features automated session cookie persistence and GZIP compression.
 */
object ApiClient {
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 20_000

    private val cookieManager = CookieManager(null, CookiePolicy.ACCEPT_ALL)
    private var csrfToken: String? = null
    private var sessionToken: String? = null

    /**
     * Active 6-digit mechanic PIN used for automatic session authentication.
     */
    var activePin: String = "222222"

    init {
        CookieHandler.setDefault(cookieManager)
    }

    /**
     * Attempts to automatically find which backend endpoint is active and reachable
     * across Android Studio Emulator (10.0.2.2:8000), Localhost (127.0.0.1:8000), and the remote server from SERVER_URL.
     */
    suspend fun autoDiscoverBackend(): String = withContext(Dispatchers.IO) {
        val candidates = (listOf(
            NetworkConfig.getBaseUrl(),
            NetworkConfig.EMULATOR_URL,
            NetworkConfig.LOCALHOST_URL
        ) + listOf(NetworkConfig.REMOTE_URL).filter { it.isNotEmpty() }).distinct()

        for (candidate in candidates) {
            try {
                val url = URL("${candidate.trimEnd('/')}/health/ready")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 1200
                    readTimeout = 1200
                }
                if (conn.responseCode == 200) {
                    conn.disconnect()
                    NetworkConfig.setBaseUrl(candidate)
                    return@withContext candidate
                }
                conn.disconnect()
            } catch (_: Exception) {}
        }
        NetworkConfig.getBaseUrl()
    }

    /**
     * Ensures an active authenticated session exists, logging in with activePin if needed.
     */
    suspend fun ensureSession(): Boolean {
        if (sessionToken != null) return true
        val res = pinLogin(activePin)
        if (res is ApiResult.Success) return true

        // If initial attempt fails, attempt auto-discovering active server IP/port and retry
        autoDiscoverBackend()
        return pinLogin(activePin) is ApiResult.Success
    }

    /**
     * Resets stored cookies and tokens upon logout.
     */
    fun clearSession() {
        cookieManager.cookieStore.removeAll()
        csrfToken = null
        sessionToken = null
    }

    /**
     * Pings backend readiness probe (/health/ready).
     */
    suspend fun pingHealth(): ApiResult<Boolean> = withContext(Dispatchers.IO) {
        try {
            val url = URL("${NetworkConfig.getBaseUrl()}/health/ready")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
            }
            val code = conn.responseCode
            conn.disconnect()
            if (code == 200) ApiResult.Success(true)
            else ApiResult.Error("Backend returned HTTP $code", statusCode = code)
        } catch (e: Exception) {
            ApiResult.Error("Unable to connect to backend: ${e.message}", cause = e)
        }
    }

    /**
     * Authenticates mechanic using fast 6-digit garage PIN (POST /api/v1/auth/pin-login).
     */
    suspend fun pinLogin(pin: String): ApiResult<RemoteUserSession> = withContext(Dispatchers.IO) {
        try {
            val endpoint = "${NetworkConfig.getBaseUrl()}/api/v1/auth/pin-login"
            val reqBody = JSONObject().apply { put("pin", pin.trim()) }.toString()

            val response = executeRequest(
                endpoint = endpoint,
                method = "POST",
                body = reqBody
            )

            if (response.statusCode in 200..299) {
                val json = JSONObject(response.body)
                val userObj = json.optJSONObject("user")
                    ?: return@withContext ApiResult.Error("Missing user object in response", statusCode = response.statusCode)
                val shopObj = json.optJSONObject("shop")

                // Extract CSRF token and raw session token
                val csrf = json.optString("csrf_token", "")
                if (csrf.isNotEmpty()) {
                    csrfToken = csrf
                }
                val rawToken = json.optString("token", "")
                if (rawToken.isNotEmpty()) {
                    sessionToken = rawToken
                }

                val session = RemoteUserSession(
                    userId = userObj.optString("id", ""),
                    name = userObj.optString("name", "Mechanic"),
                    email = userObj.optString("email", ""),
                    role = userObj.optString("role", "mechanic"),
                    shopId = userObj.optString("shop_id", shopObj?.optString("id", "") ?: ""),
                    shopName = userObj.optString("shop_name", shopObj?.optString("name", "") ?: "")
                )
                ApiResult.Success(session)
            } else {
                val errorMsg = extractErrorMessage(response.body, "Authentication failed (HTTP ${response.statusCode})")
                ApiResult.Error(errorMsg, statusCode = response.statusCode)
            }
        } catch (e: Exception) {
            ApiResult.Error("Network error during login: ${e.message}", cause = e)
        }
    }

    /**
     * Retrieves active workshop work orders (GET /api/v1/jobs).
     */
    suspend fun fetchJobs(): ApiResult<List<RemoteJobSummary>> = withContext(Dispatchers.IO) {
        ensureSession()
        try {
            val endpoint = "${NetworkConfig.getBaseUrl()}/api/v1/jobs"
            val response = executeRequest(endpoint = endpoint, method = "GET")

            if (response.statusCode in 200..299) {
                val jsonArray = JSONArray(response.body)
                val jobs = mutableListOf<RemoteJobSummary>()

                for (i in 0 until jsonArray.length()) {
                    val item = jsonArray.getJSONObject(i)
                    val vehObj = item.optJSONObject("vehicle")
                    jobs.add(
                        RemoteJobSummary(
                            id = item.optString("id", ""),
                            regNo = vehObj?.optString("reg_no", "") ?: item.optString("vehicle_reg_no", "UNKNOWN"),
                            complaint = item.optString("complaint", "Diagnostic scan"),
                            status = item.optString("status", "open"),
                            make = vehObj?.optString("make", "") ?: "",
                            model = vehObj?.optString("model", "") ?: ""
                        )
                    )
                }
                ApiResult.Success(jobs)
            } else {
                val errorMsg = extractErrorMessage(response.body, "Failed to load jobs (HTTP ${response.statusCode})")
                ApiResult.Error(errorMsg, statusCode = response.statusCode)
            }
        } catch (e: Exception) {
            ApiResult.Error("Network error fetching jobs: ${e.message}", cause = e)
        }
    }

    /**
     * Transmits 10-second diagnostic segments to the backend database (POST /api/v1/jobs/{job_id}/segments).
     * Automatically applies GZIP compression for bandwidth optimization.
     */
    suspend fun ingestSegments(
        jobId: String,
        jsonPayload: String,
        compressGzip: Boolean = true
    ): ApiResult<IngestResponse> = withContext(Dispatchers.IO) {
        ensureSession()
        try {
            val endpoint = "${NetworkConfig.getBaseUrl()}/api/v1/jobs/$jobId/segments"

            val bodyBytes = jsonPayload.toByteArray(StandardCharsets.UTF_8)
            val finalBytes = if (compressGzip) compressGzipBytes(bodyBytes) else bodyBytes

            val headers = mutableMapOf<String, String>()
            if (compressGzip) {
                headers["Content-Encoding"] = "gzip"
            }

            val response = executeRawRequest(
                endpoint = endpoint,
                method = "POST",
                bodyBytes = finalBytes,
                extraHeaders = headers
            )

            if (response.statusCode in 200..299) {
                val json = JSONObject(response.body)
                val result = IngestResponse(
                    ok = json.optBoolean("ok", true),
                    recordingId = json.optString("recording_id", ""),
                    insertedCount = json.optInt("inserted_segments", json.optInt("saved", 0)),
                    duplicateCount = json.optInt("duplicate_segments", 0),
                    message = json.optString("message", "Segments stored successfully")
                )
                ApiResult.Success(result)
            } else {
                val errorMsg = extractErrorMessage(response.body, "Failed to store telemetry (HTTP ${response.statusCode})")
                ApiResult.Error(errorMsg, statusCode = response.statusCode)
            }
        } catch (e: Exception) {
            ApiResult.Error("Network error storing telemetry: ${e.message}", cause = e)
        }
    }

    /**
     * Transmits a diagnostic snapshot to the backend (POST /api/v1/jobs/{job_id}/snapshot).
     * Automatically applies GZIP compression for bandwidth optimization.
     */
    suspend fun ingestSnapshot(
        jobId: String,
        jsonPayload: String,
        compressGzip: Boolean = true
    ): ApiResult<SnapshotResponse> = withContext(Dispatchers.IO) {
        ensureSession()
        try {
            val endpoint = "${NetworkConfig.getBaseUrl()}/api/v1/jobs/$jobId/snapshot"

            val bodyBytes = jsonPayload.toByteArray(StandardCharsets.UTF_8)
            val finalBytes = if (compressGzip) compressGzipBytes(bodyBytes) else bodyBytes

            val headers = mutableMapOf<String, String>()
            if (compressGzip) {
                headers["Content-Encoding"] = "gzip"
            }

            val response = executeRawRequest(
                endpoint = endpoint,
                method = "POST",
                bodyBytes = finalBytes,
                extraHeaders = headers
            )

            if (response.statusCode in 200..299) {
                val json = JSONObject(response.body)
                val result = SnapshotResponse(
                    saved = json.optBoolean("saved", true),
                    snapshotId = json.optString("snapshot_id", ""),
                    jobId = json.optString("job_id", jobId),
                    duplicate = json.optBoolean("duplicate", false)
                )
                ApiResult.Success(result)
            } else {
                val errorMsg = extractErrorMessage(response.body, "Failed to store snapshot (HTTP ${response.statusCode})")
                ApiResult.Error(errorMsg, statusCode = response.statusCode)
            }
        } catch (e: Exception) {
            ApiResult.Error("Network error storing snapshot: ${e.message}", cause = e)
        }
    }

    /**
     * Uploads the full session bundle at work order sign-off (POST /api/v1/jobs/{job_id}/sessions/{session_id}/bundle).
     */
    suspend fun uploadSessionBundle(
        jobId: String,
        sessionId: String,
        bodyJson: String
    ): ApiResult<BundleReceipt> = withContext(Dispatchers.IO) {
        ensureSession()
        try {
            val endpoint = "${NetworkConfig.getBaseUrl()}/api/v1/jobs/$jobId/sessions/$sessionId/bundle"
            val bodyBytes = bodyJson.toByteArray(StandardCharsets.UTF_8)

            val response = executeRawRequest(
                endpoint = endpoint,
                method = "POST",
                bodyBytes = bodyBytes
            )

            if (response.statusCode in 200..299) {
                val receipt = BundleReceipt.fromJson(response.body)
                ApiResult.Success(receipt)
            } else {
                val errorMsg = extractErrorMessage(response.body, "Failed to upload session bundle (HTTP ${response.statusCode})")
                ApiResult.Error(errorMsg, statusCode = response.statusCode)
            }
        } catch (e: Exception) {
            ApiResult.Error("Network error uploading session bundle: ${e.message}", cause = e)
        }
    }

    /**
     * Requests the visit report for a given job (POST /api/v1/jobs/{job_id}/report).
     */
    suspend fun fetchReport(jobId: String): ApiResult<VisitReport> = withContext(Dispatchers.IO) {
        ensureSession()
        try {
            val endpoint = "${NetworkConfig.getBaseUrl()}/api/v1/jobs/$jobId/report"
            val reqBody = JSONObject().apply {
                put("km_reading", JSONObject.NULL)
                put("warning_lights", JSONArray())
            }.toString()

            val response = executeRequest(
                endpoint = endpoint,
                method = "POST",
                body = reqBody
            )

            if (response.statusCode in 200..299) {
                val report = VisitReport.fromJson(response.body)
                ApiResult.Success(report)
            } else {
                val errorMsg = extractErrorMessage(response.body, "Failed to load report (HTTP ${response.statusCode})")
                ApiResult.Error(errorMsg, statusCode = response.statusCode)
            }
        } catch (e: Exception) {
            ApiResult.Error("Network error fetching report: ${e.message}", cause = e)
        }
    }

    // --- Internal Helpers ---

    private data class HttpResponse(val statusCode: Int, val body: String)

    private fun executeRequest(
        endpoint: String,
        method: String,
        body: String? = null
    ): HttpResponse {
        val bodyBytes = body?.toByteArray(StandardCharsets.UTF_8)
        return executeRawRequest(endpoint, method, bodyBytes)
    }

    private fun executeRawRequest(
        endpoint: String,
        method: String,
        bodyBytes: ByteArray? = null,
        extraHeaders: Map<String, String> = emptyMap()
    ): HttpResponse {
        val url = URL(endpoint)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doInput = true

            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")

            // Attach Bearer token if session established
            sessionToken?.let { setRequestProperty("Authorization", "Bearer $it") }

            // Attach CSRF token if present
            csrfToken?.let { setRequestProperty("X-CSRF-Token", it) }

            // Attach cookies stored in CookieManager
            val cookies = cookieManager.get(URI(endpoint), emptyMap())["Cookie"]
            if (!cookies.isNullOrEmpty()) {
                setRequestProperty("Cookie", cookies.joinToString("; "))
            }

            for ((k, v) in extraHeaders) {
                setRequestProperty(k, v)
            }

            if (bodyBytes != null && bodyBytes.isNotEmpty()) {
                doOutput = true
                outputStream.use { os ->
                    os.write(bodyBytes)
                    os.flush()
                }
            }
        }

        val statusCode = conn.responseCode

        // Save Set-Cookie headers
        val headerFields = conn.headerFields
        val setCookies = headerFields["Set-Cookie"]
        if (setCookies != null) {
            cookieManager.put(URI(endpoint), mapOf("Set-Cookie" to setCookies))
            // Check for CSRF token in cookies
            for (cookie in setCookies) {
                if (cookie.contains("spectraq_csrf=")) {
                    val token = cookie.substringAfter("spectraq_csrf=").substringBefore(";")
                    csrfToken = token
                }
            }
        }

        val stream: InputStream? = if (statusCode in 200..299) conn.inputStream else conn.errorStream
        val responseBody = if (stream != null) {
            val isGzip = conn.contentEncoding?.contains("gzip") == true
            val inputStream = if (isGzip) GZIPInputStream(stream) else stream
            BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8)).use { it.readText() }
        } else {
            ""
        }

        conn.disconnect()
        return HttpResponse(statusCode, responseBody)
    }

    private fun compressGzipBytes(data: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(data) }
        return bos.toByteArray()
    }

    private fun extractErrorMessage(responseBody: String, fallback: String): String {
        return try {
            val json = JSONObject(responseBody)
            when {
                json.has("detail") -> {
                    val detail = json.get("detail")
                    if (detail is String) detail else detail.toString()
                }
                json.has("message") -> json.getString("message")
                else -> fallback
            }
        } catch (_: Exception) {
            if (responseBody.isNotBlank()) responseBody else fallback
        }
    }
}
