package com.spectraq.app.session

import com.spectraq.app.network.ApiClient
import com.spectraq.app.network.ApiResult
import com.spectraq.app.network.BundleReceipt
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import java.util.Collections
import java.util.zip.GZIPOutputStream

class SignOffUploader @JvmOverloads constructor(
    val sessionRoot: File,
    private val uploader: suspend (jobId: String, sessionId: String, body: String) -> ApiResult<BundleReceipt> = { jobId, sessionId, body ->
        ApiClient.uploadSessionBundle(jobId, sessionId, body)
    },
    val clock: () -> Long = { System.currentTimeMillis() },
    private val onUploadRecorded: ((File) -> Unit)? = null
) {
    private val inProgressSessions = Collections.synchronizedSet(mutableSetOf<String>())
    private val completedSessions = Collections.synchronizedSet(mutableSetOf<String>())

    fun getRetryDelayMs(attempts: Int): Long {
        return when (attempts) {
            0 -> 0L
            1 -> 30_000L
            2 -> 60_000L
            3 -> 120_000L
            4 -> 300_000L
            else -> 600_000L
        }
    }

    fun buildBundleBody(
        sessionDir: File,
        signoffObj: JSONObject = if (File(sessionDir, "signoff.json").exists()) {
            try {
                JSONObject(File(sessionDir, "signoff.json").readText(Charsets.UTF_8))
            } catch (_: Exception) {
                JSONObject()
            }
        } else {
            JSONObject()
        }
    ): Pair<String, String> {
        val logFile = File(sessionDir, "log.jsonl")
        val logBytes = if (logFile.exists()) logFile.readBytes() else ByteArray(0)

        val md = MessageDigest.getInstance("SHA-256")
        val shaBytes = md.digest(logBytes)
        val logSha256 = shaBytes.joinToString("") { "%02x".format(it) }

        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(logBytes) }
        val gzBytes = bos.toByteArray()
        val logGzB64 = Base64.getEncoder().encodeToString(gzBytes)

        val metaFile = File(sessionDir, "meta.json")
        val metaObj = if (metaFile.exists()) {
            try {
                JSONObject(metaFile.readText(Charsets.UTF_8))
            } catch (_: Exception) {
                JSONObject()
            }
        } else {
            JSONObject()
        }

        val reportsArr = JSONArray()
        val reportFiles = sessionDir.listFiles { f ->
            f.isFile && f.name.startsWith("report-") && f.name.endsWith(".json")
        }?.sortedWith(compareBy({ it.name.length }, { it.name })) ?: emptyList()

        for (rf in reportFiles) {
            try {
                val rObj = JSONObject().apply {
                    put("name", rf.name)
                    put("content", JSONObject(rf.readText(Charsets.UTF_8)))
                }
                reportsArr.put(rObj)
            } catch (_: Exception) {
            }
        }

        val notes = if (signoffObj.has("notes") && !signoffObj.isNull("notes")) {
            signoffObj.getString("notes")
        } else null

        val signedOffAt = signoffObj.optString(
            "signed_off_at",
            java.time.Instant.ofEpochMilli(clock()).toString()
        )

        val bodyObj = JSONObject().apply {
            put("meta", metaObj)
            put("log_gz_b64", logGzB64)
            put("log_sha256", logSha256)
            put("reports", reportsArr)
            if (notes != null) {
                put("notes", notes)
            } else {
                put("notes", JSONObject.NULL)
            }
            put("signed_off_at", signedOffAt)
        }

        return Pair(bodyObj.toString(), logSha256)
    }

    suspend fun signOff(
        jobId: String,
        sessionId: String,
        notes: String? = null
    ): ApiResult<BundleReceipt> {
        val sessionDir = File(File(sessionRoot, jobId), sessionId)
        if (!sessionDir.exists() || !sessionDir.isDirectory) {
            return ApiResult.Error("Session directory does not exist: $jobId/$sessionId")
        }

        val signoffFile = File(sessionDir, "signoff.json")
        val signedOffAt = java.time.Instant.ofEpochMilli(clock()).toString()

        val signoffObj = if (signoffFile.exists()) {
            try {
                val existing = JSONObject(signoffFile.readText(Charsets.UTF_8))
                if (notes != null) existing.put("notes", notes)
                existing
            } catch (_: Exception) {
                JSONObject().apply {
                    put("signed_off_at", signedOffAt)
                    if (notes != null) put("notes", notes) else put("notes", JSONObject.NULL)
                    put("attempts", 0)
                }
            }
        } else {
            JSONObject().apply {
                put("signed_off_at", signedOffAt)
                if (notes != null) put("notes", notes) else put("notes", JSONObject.NULL)
                put("attempts", 0)
            }
        }

        // Writes signoff.json FIRST before trying upload
        signoffFile.writeText(signoffObj.toString(2), Charsets.UTF_8)

        return attemptUpload(jobId, sessionId, sessionDir, signoffFile, signoffObj)
    }

    private suspend fun attemptUpload(
        jobId: String,
        sessionId: String,
        sessionDir: File,
        signoffFile: File,
        signoffObj: JSONObject
    ): ApiResult<BundleReceipt> {
        val sessionKey = "$jobId/$sessionId"
        val (bodyJson, localSha256) = buildBundleBody(sessionDir, signoffObj)

        inProgressSessions.add(sessionKey)
        val result = try {
            uploader(jobId, sessionId, bodyJson)
        } catch (e: Exception) {
            ApiResult.Error("Network error uploading session bundle: ${e.message}", cause = e)
        } finally {
            inProgressSessions.remove(sessionKey)
        }

        if (result is ApiResult.Success) {
            val receipt = result.data
            if (receipt.logSha256.equals(localSha256, ignoreCase = true)) {
                val reportsCount = try {
                    JSONObject(bodyJson).optJSONArray("reports")?.length() ?: 0
                } catch (_: Exception) {
                    sessionDir.listFiles { f ->
                        f.isFile && f.name.startsWith("report-") && f.name.endsWith(".json")
                    }?.size ?: 0
                }
                recordUpload(jobId, sessionId, receipt, reportsCount)
                onUploadRecorded?.invoke(sessionDir)

                // Confirmed checksum matches local checksum: delete session folder
                sessionDir.deleteRecursively()
                val jobDir = sessionDir.parentFile
                if (jobDir != null && jobDir.listFiles()?.isEmpty() == true) {
                    jobDir.delete()
                }
                completedSessions.add(sessionKey)
                return result
            } else {
                // Checksum mismatch
                val currentAttempts = signoffObj.optInt("attempts", 0) + 1
                val errorMsg = "checksum mismatch: expected $localSha256 but got ${receipt.logSha256}"
                signoffObj.put("attempts", currentAttempts)
                signoffObj.put("last_attempt_at", clock())
                signoffObj.put("last_error", errorMsg)
                signoffFile.writeText(signoffObj.toString(2), Charsets.UTF_8)
                return ApiResult.Error(errorMsg, statusCode = 400)
            }
        } else if (result is ApiResult.Error) {
            val currentAttempts = signoffObj.optInt("attempts", 0) + 1
            signoffObj.put("attempts", currentAttempts)
            signoffObj.put("last_attempt_at", clock())
            signoffObj.put("last_error", result.message)
            if (result.statusCode == 409 || result.statusCode == 413) {
                signoffObj.put("needs_attention", true)
                val reason = result.message.ifBlank { "HTTP ${result.statusCode}" }
                signoffObj.put("needs_attention_reason", reason)
            }
            signoffFile.writeText(signoffObj.toString(2), Charsets.UTF_8)
            return result
        }

        return result
    }

    suspend fun retryPending(): List<ApiResult<BundleReceipt>> {
        if (!sessionRoot.exists() || !sessionRoot.isDirectory) return emptyList()
        val results = mutableListOf<ApiResult<BundleReceipt>>()
        val jobDirs = sessionRoot.listFiles() ?: return emptyList()

        for (jobDir in jobDirs) {
            if (jobDir.name == "uploaded.jsonl") continue
            if (!jobDir.isDirectory) continue
            val sessionDirs = jobDir.listFiles() ?: continue
            for (sessionDir in sessionDirs) {
                if (!sessionDir.isDirectory) continue
                val signoffFile = File(sessionDir, "signoff.json")
                if (!signoffFile.exists()) continue

                val signoffObj = try {
                    JSONObject(signoffFile.readText(Charsets.UTF_8))
                } catch (_: Exception) {
                    continue
                }

                // 409 or 413 stops retrying
                if (signoffObj.optBoolean("needs_attention", false)) {
                    continue
                }

                val sessionKey = "${jobDir.name}/${sessionDir.name}"
                if (inProgressSessions.contains(sessionKey)) {
                    continue
                }

                val attempts = signoffObj.optInt("attempts", 0)
                val lastAttemptAt = signoffObj.optLong("last_attempt_at", 0L)
                val delay = getRetryDelayMs(attempts)
                val now = clock()

                if (now - lastAttemptAt >= delay) {
                    val res = attemptUpload(jobDir.name, sessionDir.name, sessionDir, signoffFile, signoffObj)
                    results.add(res)
                }
            }
        }
        return results
    }

    fun getStatus(jobId: String, sessionId: String): String {
        val sessionDir = File(File(sessionRoot, jobId), sessionId)
        return getStatus(sessionDir, jobId, sessionId)
    }

    fun getStatus(
        sessionDir: File,
        jobId: String = sessionDir.parentFile?.name ?: "",
        sessionId: String = sessionDir.name
    ): String {
        val sessionKey = "$jobId/$sessionId"
        if (inProgressSessions.contains(sessionKey)) {
            return "uploading"
        }
        if (completedSessions.contains(sessionKey) || !sessionDir.exists()) {
            return "uploaded"
        }
        val signoffFile = File(sessionDir, "signoff.json")
        if (!signoffFile.exists()) {
            return "not sent yet"
        }
        val signoffObj = try {
            JSONObject(signoffFile.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            return "waiting to upload"
        }
        if (signoffObj.optBoolean("needs_attention", false) || signoffObj.has("needs_attention_reason")) {
            val reason = signoffObj.optString(
                "needs_attention_reason",
                signoffObj.optString("last_error", "attention required")
            )
            return "needs attention: $reason"
        }
        return "waiting to upload"
    }

    private fun recordUpload(
        jobId: String,
        sessionId: String,
        receipt: BundleReceipt,
        reportsCount: Int
    ) {
        try {
            val file = File(sessionRoot, "uploaded.jsonl")
            file.parentFile?.mkdirs()
            val record = UploadedSession(
                job = jobId,
                session = sessionId,
                uploadedAt = clock(),
                lines = receipt.lines,
                reports = reportsCount
            )
            val newLine = record.toJson()
            synchronized(uploadRecordLock) {
                val existingLines = if (file.exists()) {
                    file.readLines(Charsets.UTF_8).filter { it.isNotBlank() }
                } else {
                    emptyList()
                }
                val allLines = existingLines + newLine
                val linesToKeep = if (allLines.size > 50) {
                    allLines.takeLast(50)
                } else {
                    allLines
                }
                file.writeText(linesToKeep.joinToString("\n") + "\n", Charsets.UTF_8)
            }
        } catch (_: Throwable) {
            // A failure to write this file must not block the delete or change the result.
        }
    }

    companion object {
        private val uploadRecordLock = Any()
    }
}
