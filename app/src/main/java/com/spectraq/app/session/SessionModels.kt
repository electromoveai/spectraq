package com.spectraq.app.session

import org.json.JSONObject

data class SessionSummary(
    val jobId: String,
    val sessionId: String,
    val startedAt: Long,
    val durationS: Long,
    val sizeBytes: Long,
    val uploaded: Boolean,
    val uploadStatus: String = if (uploaded) "uploaded" else "not sent yet"
)

data class SessionMeta(
    val jobId: String,
    val sessionId: String,
    val startedAt: Long,
    val endedAt: Long?,
    val lines: Long,
    val bytes: Long,
    val uploaded: Boolean = false
) {
    fun toJson(): String {
        val endedAtJson = if (endedAt != null) "$endedAt" else "null"
        return """{"jobId":"$jobId","sessionId":"$sessionId","startedAt":$startedAt,"endedAt":$endedAtJson,"lines":$lines,"bytes":$bytes,"uploaded":$uploaded}"""
    }

    companion object {
        fun fromJson(jsonStr: String): SessionMeta {
            val obj = JSONObject(jsonStr)
            val ended = if (obj.has("endedAt") && !obj.isNull("endedAt")) {
                obj.optLong("endedAt")
            } else {
                null
            }
            return SessionMeta(
                jobId = obj.optString("jobId", obj.optString("job", "")),
                sessionId = obj.optString("sessionId", obj.optString("session", "")),
                startedAt = obj.optLong("startedAt", obj.optLong("started", 0L)),
                endedAt = ended,
                lines = obj.optLong("lines", 0L),
                bytes = obj.optLong("bytes", 0L),
                uploaded = obj.optBoolean("uploaded", false)
            )
        }
    }
}

data class UploadedSession(
    val job: String,
    val session: String,
    val uploadedAt: Long,
    val lines: Long,
    val reports: Int
) {
    val jobId: String get() = job
    val sessionId: String get() = session

    companion object {
        fun fromJson(jsonStr: String): UploadedSession {
            val obj = JSONObject(jsonStr)
            return UploadedSession(
                job = obj.optString("job", obj.optString("jobId", "")),
                session = obj.optString("session", obj.optString("sessionId", "")),
                uploadedAt = obj.optLong("uploaded_at", obj.optLong("uploadedAt", 0L)),
                lines = obj.optLong("lines", 0L),
                reports = obj.optInt("reports", 0)
            )
        }
    }

    fun toJson(): String {
        return JSONObject().apply {
            put("job", job)
            put("session", session)
            put("uploaded_at", uploadedAt)
            put("lines", lines)
            put("reports", reports)
        }.toString()
    }
}
