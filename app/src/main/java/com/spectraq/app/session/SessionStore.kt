package com.spectraq.app.session

import java.io.File

class SessionStore(
    private val rootDir: File,
    private val usableSpace: () -> Long = { rootDir.usableSpace }
) {
    companion object {
        const val LOW_SPACE_THRESHOLD_BYTES = 200L * 1024L * 1024L // 200 MB

        fun readLastTimestamp(logFile: File): Long? {
            if (!logFile.exists() || !logFile.isFile) return null
            val length = logFile.length()
            if (length <= 0L) return null

            return try {
                java.io.RandomAccessFile(logFile, "r").use { raf ->
                    val bytesToRead = minOf(length, 8192L).toInt()
                    val startPos = length - bytesToRead
                    raf.seek(startPos)
                    val buffer = ByteArray(bytesToRead)
                    raf.readFully(buffer)
                    val text = String(buffer, Charsets.UTF_8)
                    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    for (i in lines.indices.reversed()) {
                        val line = lines[i]
                        try {
                            val obj = org.json.JSONObject(line)
                            if (obj.has("t")) {
                                return@use obj.getLong("t")
                            } else if (obj.has("started")) {
                                return@use obj.getLong("started")
                            }
                        } catch (_: Exception) {
                            // Skip partial or malformed line at boundary
                        }
                    }
                    null
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    fun lowSpace(): Boolean {
        return usableSpace() < LOW_SPACE_THRESHOLD_BYTES
    }

    fun list(): List<SessionSummary> {
        if (!rootDir.exists() || !rootDir.isDirectory) return emptyList()
        val results = mutableListOf<SessionSummary>()
        val jobDirs = rootDir.listFiles() ?: return emptyList()

        for (jobDir in jobDirs) {
            if (jobDir.name == "uploaded.jsonl") continue
            if (!jobDir.isDirectory) continue
            val sessionDirs = jobDir.listFiles() ?: continue

            for (sessionDir in sessionDirs) {
                if (!sessionDir.isDirectory) continue
                val metaFile = File(sessionDir, "meta.json")
                val logFile = File(sessionDir, "log.jsonl")

                if (!metaFile.exists() && !logFile.exists()) continue

                val meta = if (metaFile.exists()) {
                    try {
                        SessionMeta.fromJson(metaFile.readText(Charsets.UTF_8))
                    } catch (_: Exception) {
                        null
                    }
                } else null

                val jobId = meta?.jobId?.ifBlank { null } ?: jobDir.name
                val sessionId = meta?.sessionId?.ifBlank { null } ?: sessionDir.name
                val startedAt = meta?.startedAt ?: 0L
                val endedAt = meta?.endedAt
                val durationS = if (endedAt != null && endedAt >= startedAt) {
                    (endedAt - startedAt) / 1000L
                } else {
                    val lastTime = readLastTimestamp(logFile)
                    if (lastTime != null && lastTime >= startedAt) {
                        (lastTime - startedAt) / 1000L
                    } else {
                        0L
                    }
                }
                val sizeBytes = meta?.bytes ?: if (logFile.exists()) logFile.length() else 0L
                val uploaded = meta?.uploaded ?: false

                val signoffFile = File(sessionDir, "signoff.json")
                val uploadStatus = if (signoffFile.exists()) {
                    try {
                        val obj = org.json.JSONObject(signoffFile.readText(Charsets.UTF_8))
                        if (obj.optBoolean("needs_attention", false) || obj.has("needs_attention_reason")) {
                            val reason = obj.optString("needs_attention_reason", obj.optString("last_error", "attention required"))
                            "needs attention: $reason"
                        } else {
                            "waiting to upload"
                        }
                    } catch (_: Exception) {
                        "waiting to upload"
                    }
                } else if (uploaded) {
                    "uploaded"
                } else {
                    "not sent yet"
                }

                results.add(
                    SessionSummary(
                        jobId = jobId,
                        sessionId = sessionId,
                        startedAt = startedAt,
                        durationS = durationS,
                        sizeBytes = sizeBytes,
                        uploaded = uploaded,
                        uploadStatus = uploadStatus
                    )
                )
            }
        }

        return results.sortedByDescending { it.startedAt }
    }

    fun listUploaded(jobId: String? = null, limit: Int = 5): List<UploadedSession> {
        val file = File(rootDir, "uploaded.jsonl")
        if (!file.exists() || !file.isFile) return emptyList()
        val lines = try {
            file.readLines(Charsets.UTF_8)
        } catch (_: Exception) {
            return emptyList()
        }
        val records = mutableListOf<UploadedSession>()
        for (line in lines) {
            if (line.isBlank()) continue
            try {
                records.add(UploadedSession.fromJson(line))
            } catch (_: Exception) {
            }
        }
        val filtered = if (jobId != null) {
            records.filter { it.job == jobId }
        } else {
            records
        }
        return filtered.sortedByDescending { it.uploadedAt }.take(limit)
    }

    fun getUploadedSessions(jobId: String, limit: Int = 5): List<UploadedSession> {
        return listUploaded(jobId, limit)
    }
}
