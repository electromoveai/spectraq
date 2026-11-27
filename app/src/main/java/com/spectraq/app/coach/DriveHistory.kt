package com.spectraq.app.coach

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Summary statistics for a single past drive.
 */
data class DriveSummary(
    val logId: String,
    val start: Double,
    val end: Double,
    val minutes: Double,
    val maxSpeed: Double?,
    val maxRpm: Double?,
    val commentCount: Int
)

/**
 * Single coach comment recorded during a drive session.
 */
data class DriveComment(
    val id: String,
    val t: Double,
    val segT: Double,
    val rule: String,
    val text: String,
    val urgent: Boolean,
    val spoken: Boolean,
    val backfill: Boolean
)

/**
 * Parses /coach/drives JSON payload and returns list of drives sorted newest first (descending start).
 */
fun parseDrivesJson(json: String): List<DriveSummary> {
    val root = JSONObject(json)
    val drivesArray = root.optJSONArray("drives") ?: return emptyList()
    val list = mutableListOf<DriveSummary>()
    for (i in 0 until drivesArray.length()) {
        val obj = drivesArray.getJSONObject(i)
        list.add(parseSingleDriveSummary(obj))
    }
    return list.sortedByDescending { it.start }
}

/**
 * Parses /coach/drives/<log_id> JSON payload and returns pair of optional summary and
 * comments sorted chronologically by time.
 */
fun parseDriveDetailJson(json: String): Pair<DriveSummary?, List<DriveComment>> {
    val root = JSONObject(json)
    val summary = if (root.has("summary") && !root.isNull("summary")) {
        parseSingleDriveSummary(root.getJSONObject("summary"))
    } else {
        null
    }

    val commentsArray = root.optJSONArray("comments")
    val comments = mutableListOf<DriveComment>()
    if (commentsArray != null) {
        for (i in 0 until commentsArray.length()) {
            val obj = commentsArray.getJSONObject(i)
            val id = obj.optString("id", "")
            val t = obj.optDouble("t", 0.0)
            val segT = if (obj.has("seg_t") && !obj.isNull("seg_t")) {
                val s = obj.optDouble("seg_t")
                if (s.isNaN()) t else s
            } else {
                t
            }
            val rule = obj.optString("rule", "")
            val text = obj.optString("text", "")
            val urgent = obj.optBoolean("urgent", false)
            val spoken = if (obj.has("spoken") && !obj.isNull("spoken")) {
                obj.optBoolean("spoken", true)
            } else {
                true
            }
            val backfill = if (obj.has("backfill") && !obj.isNull("backfill")) {
                obj.optBoolean("backfill", false)
            } else {
                false
            }
            comments.add(
                DriveComment(
                    id = id,
                    t = t,
                    segT = segT,
                    rule = rule,
                    text = text,
                    urgent = urgent,
                    spoken = spoken,
                    backfill = backfill
                )
            )
        }
    }
    val sortedComments = comments.sortedWith(compareBy<DriveComment> { it.segT }.thenBy { it.t })
    return Pair(summary, sortedComments)
}

private fun parseSingleDriveSummary(obj: JSONObject): DriveSummary {
    val logId = obj.optString("log_id", "")
    val start = obj.optDouble("start", 0.0)
    val end = obj.optDouble("end", 0.0)
    val minutes = obj.optDouble("minutes", 0.0)
    val maxSpeed = if (obj.has("max_speed") && !obj.isNull("max_speed")) {
        val v = obj.optDouble("max_speed")
        if (v.isNaN()) null else v
    } else {
        null
    }
    val maxRpm = if (obj.has("max_rpm") && !obj.isNull("max_rpm")) {
        val v = obj.optDouble("max_rpm")
        if (v.isNaN()) null else v
    } else {
        null
    }
    val commentCount = obj.optInt("comment_count", 0)
    return DriveSummary(
        logId = logId,
        start = start,
        end = end,
        minutes = minutes,
        maxSpeed = maxSpeed,
        maxRpm = maxRpm,
        commentCount = commentCount
    )
}

/**
 * Fetches list of past drives from coach server. Returns null on network error.
 */
suspend fun fetchDrives(baseUrl: String = DriveVoiceCoach.getCoachBaseUrl()): List<DriveSummary>? =
    withContext(Dispatchers.IO) {
        try {
            val url = URL("${baseUrl.trimEnd('/')}/coach/drives")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return@withContext null
            }
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            conn.disconnect()
            parseDrivesJson(body)
        } catch (_: Exception) {
            null
        }
    }

/**
 * Fetches detail and comments for a single drive from coach server. Returns null on network error.
 */
suspend fun fetchDriveDetail(
    baseUrl: String = DriveVoiceCoach.getCoachBaseUrl(),
    logId: String
): Pair<DriveSummary?, List<DriveComment>>? =
    withContext(Dispatchers.IO) {
        try {
            val encodedId = URLEncoder.encode(logId, "UTF-8")
            val url = URL("${baseUrl.trimEnd('/')}/coach/drives/$encodedId")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return@withContext null
            }
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            conn.disconnect()
            parseDriveDetailJson(body)
        } catch (_: Exception) {
            null
        }
    }
