package com.spectraq.app.network

import org.json.JSONObject

/**
 * Result wrapper for mobile-backend network interactions.
 */
sealed class ApiResult<out T> {
    data class Success<out T>(val data: T) : ApiResult<T>()
    data class Error(
        val message: String,
        val statusCode: Int? = null,
        val cause: Throwable? = null
    ) : ApiResult<Nothing>()
}

/**
 * Session data returned by backend /api/v1/auth/pin-login.
 */
data class RemoteUserSession(
    val userId: String,
    val name: String,
    val email: String,
    val role: String,
    val shopId: String,
    val shopName: String
)

/**
 * Open repair job summary retrieved from backend /api/v1/jobs.
 */
data class RemoteJobSummary(
    val id: String,
    val regNo: String,
    val complaint: String,
    val status: String,
    val make: String = "",
    val model: String = ""
)

/**
 * Confirmation payload returned by backend /api/v1/jobs/{id}/segments.
 */
data class IngestResponse(
    val ok: Boolean,
    val recordingId: String,
    val insertedCount: Int,
    val duplicateCount: Int,
    val message: String
)

/**
 * Freeze frame details captured at fault time.
 */
data class FreezeFrameData(
    val dtc: String,
    val values: Map<String, Any>
)

/**
 * Diagnostic snapshot payload matching contract v0 (ELEA-910 slice 1).
 */
data class DiagnosticSnapshotPayload(
    val snapshotId: String,
    val takenAtMs: Long,
    val recordingId: String?,
    val milOn: Boolean,
    val storedCodes: List<String>,
    val pendingCodes: List<String>,
    val permanentCodes: List<String>,
    val fuelSystemStatus: String?,
    val freezeFrame: FreezeFrameData?
) {
    fun toJson(): String {
        val recIdJson = if (recordingId != null) "\"$recordingId\"" else "null"
        val storedJson = storedCodes.joinToString(",") { "\"$it\"" }
        val pendingJson = pendingCodes.joinToString(",") { "\"$it\"" }
        val permanentJson = permanentCodes.joinToString(",") { "\"$it\"" }
        val fuelSysJson = if (fuelSystemStatus != null) "\"$fuelSystemStatus\"" else "null"

        val freezeFrameJson = if (freezeFrame != null) {
            val valuesJson = freezeFrame.values.entries.joinToString(",") { (k, v) ->
                when (v) {
                    is Number -> "\"$k\":$v"
                    is Boolean -> "\"$k\":$v"
                    null -> "\"$k\":null"
                    else -> "\"$k\":\"$v\""
                }
            }
            """{"dtc":"${freezeFrame.dtc}","values":{$valuesJson}}"""
        } else {
            "null"
        }

        return """{"snapshot_id":"$snapshotId","taken_at_ms":$takenAtMs,"recording_id":$recIdJson,"mil_on":$milOn,"stored_codes":[$storedJson],"pending_codes":[$pendingJson],"permanent_codes":[$permanentJson],"fuel_system_status":$fuelSysJson,"freeze_frame":$freezeFrameJson}"""
    }
}

/**
 * Response payload returned by backend POST /api/v1/jobs/{id}/snapshot.
 */
data class SnapshotResponse(
    val saved: Boolean,
    val snapshotId: String,
    val jobId: String,
    val duplicate: Boolean = false
)

/**
 * Response payload returned by backend POST /api/v1/jobs/{job_id}/sessions/{session_id}/bundle.
 */
data class BundleReceipt(
    val sessionId: String,
    val logSha256: String,
    val lines: Long = 0L,
    val slices: Int = 0,
    val reports: Int = 0,
    val duplicate: Boolean = false
) {
    companion object {
        fun fromJson(jsonStr: String): BundleReceipt {
            val json = JSONObject(jsonStr)
            val reportsVal = if (json.has("reports")) {
                val r = json.get("reports")
                when (r) {
                    is Number -> r.toInt()
                    is org.json.JSONArray -> r.length()
                    else -> 0
                }
            } else 0

            return BundleReceipt(
                sessionId = json.optString("session_id", ""),
                logSha256 = json.optString("log_sha256", ""),
                lines = json.optLong("lines", 0L),
                slices = json.optInt("slices", 0),
                reports = reportsVal,
                duplicate = json.optBoolean("duplicate", false)
            )
        }
    }
}

/**
 * Visit report returned by backend POST /api/v1/jobs/{id}/report.
 */
data class VisitReport(
    val result: String,
    val header: VisitReportHeader? = null,
    val findings: List<DiagnosticFinding> = emptyList(),
    val allClear: VisitReportAllClear? = null,
    val manualCheck: List<DiagnosticManualCheckItem> = emptyList(),
    val draftBanner: String? = null,
    val timing: VisitReportTiming? = null,
    val summary: VisitReportSummary? = null
) {
    companion object {
        fun fromJson(jsonStr: String): VisitReport {
            return fromJsonObject(JSONObject(jsonStr))
        }

        fun fromJsonObject(root: JSONObject): VisitReport {
            val result = root.optString("result", "fault_found")
            val draftBanner = root.optNullableString("draft_banner")

            // header
            val header = if (root.has("header") && !root.isNull("header")) {
                val hObj = root.optJSONObject("header")
                if (hObj != null) {
                    VisitReportHeader(
                        jobId = hObj.optNullableString("job_id"),
                        complaint = hObj.optNullableString("complaint"),
                        kmReading = if (hObj.has("km_reading") && !hObj.isNull("km_reading")) hObj.optLong("km_reading") else null,
                        warningLights = hObj.optStringList("warning_lights")
                    )
                } else null
            } else null

            // findings
            val findings = mutableListOf<DiagnosticFinding>()
            val findingsArr = root.optJSONArray("findings")
            if (findingsArr != null) {
                for (i in 0 until findingsArr.length()) {
                    val fObj = findingsArr.optJSONObject(i) ?: continue
                    findings.add(parseFinding(fObj))
                }
            }

            // all_clear
            val allClear = if (root.has("all_clear") && !root.isNull("all_clear")) {
                val acObj = root.optJSONObject("all_clear")
                if (acObj != null) {
                    VisitReportAllClear(
                        serviceDue = acObj.optNullableString("service_due"),
                        generalChecks = acObj.optStringList("general_checks"),
                        note = acObj.optNullableString("note")
                    )
                } else null
            } else null

            // manual_check
            val manualCheck = mutableListOf<DiagnosticManualCheckItem>()
            val mcArr = root.optJSONArray("manual_check")
            if (mcArr != null) {
                for (i in 0 until mcArr.length()) {
                    val mcObj = mcArr.optJSONObject(i) ?: continue
                    manualCheck.add(
                        DiagnosticManualCheckItem(
                            light = mcObj.optString("light", ""),
                            meaning = mcObj.optNullableString("meaning"),
                            note = mcObj.optNullableString("note")
                        )
                    )
                }
            }

            // timing
            val timing = if (root.has("timing") && !root.isNull("timing")) {
                val tObj = root.optJSONObject("timing")
                if (tObj != null) {
                    VisitReportTiming(
                        scanStartedAt = tObj.optNullableString("scan_started_at"),
                        reportShownAt = tObj.optNullableString("report_shown_at"),
                        causeConfirmedAt = tObj.optNullableString("cause_confirmed_at"),
                        workDoneAt = tObj.optNullableString("work_done_at")
                    )
                } else null
            } else null

            // summary
            val summary = if (root.has("summary") && !root.isNull("summary")) {
                val sObj = root.optJSONObject("summary")
                if (sObj != null) {
                    VisitReportSummary(
                        text = sObj.optString("text", ""),
                        source = sObj.optNullableString("source")
                    )
                } else null
            } else null

            return VisitReport(
                result = result,
                header = header,
                findings = findings,
                allClear = allClear,
                manualCheck = manualCheck,
                draftBanner = draftBanner,
                timing = timing,
                summary = summary
            )
        }

        private fun parseFinding(fObj: JSONObject): DiagnosticFinding {
            val code = fObj.optString("code", "")
            val title = fObj.optString("title", "")
            val severity = fObj.optString("severity", "info")
            val codeState = fObj.optStringList("code_state")
            val safety = fObj.optStringList("safety")

            // causes
            val causes = mutableListOf<DiagnosticCause>()
            val causesArr = fObj.optJSONArray("causes")
            if (causesArr != null) {
                for (i in 0 until causesArr.length()) {
                    val cObj = causesArr.optJSONObject(i) ?: continue
                    causes.add(
                        DiagnosticCause(
                            id = cObj.optNullableString("id"),
                            title = cObj.optString("title", ""),
                            description = cObj.optNullableString("description"),
                            source = cObj.optNullableString("source"),
                            evidenceUsed = cObj.optStringList("evidence_used"),
                            evidenceMissing = cObj.optStringList("evidence_missing")
                        )
                    )
                }
            }

            // sop
            val sop = if (fObj.has("sop") && !fObj.isNull("sop")) {
                val sObj = fObj.optJSONObject("sop")
                if (sObj != null) {
                    val steps = mutableListOf<DiagnosticStep>()
                    val stArr = sObj.optJSONArray("steps")
                    if (stArr != null) {
                        for (i in 0 until stArr.length()) {
                            val stObj = stArr.optJSONObject(i) ?: continue
                            steps.add(
                                DiagnosticStep(
                                    id = stObj.optNullableString("id"),
                                    check = stObj.optString("check", ""),
                                    how = stObj.optString("how", ""),
                                    ifYes = stObj.optNullableString("if_yes"),
                                    ifNo = stObj.optNullableString("if_no"),
                                    source = stObj.optNullableString("source")
                                )
                            )
                        }
                    }
                    DiagnosticSop(
                        id = sObj.optNullableString("id"),
                        title = sObj.optNullableString("title"),
                        status = sObj.optNullableString("status"),
                        steps = steps
                    )
                } else null
            } else null

            // parts
            val parts = mutableListOf<DiagnosticPart>()
            val partsArr = fObj.optJSONArray("parts")
            if (partsArr != null) {
                for (i in 0 until partsArr.length()) {
                    val pObj = partsArr.optJSONObject(i) ?: continue
                    val pMin = pObj.optNullableDouble("price_inr_min")
                    val pMax = pObj.optNullableDouble("price_inr_max")
                    val hours = pObj.optNullableDouble("labour_hours")
                    val sample = pObj.optNullableBoolean("sample")
                    parts.add(
                        DiagnosticPart(
                            name = pObj.optString("name", pObj.optString("part_name", "")),
                            partName = pObj.optNullableString("part_name"),
                            qty = pObj.optInt("qty", 1),
                            priceInrMin = pMin,
                            priceInrMax = pMax,
                            priceSource = pObj.optNullableString("price_source"),
                            sample = sample,
                            labourHours = hours
                        )
                    )
                }
            }

            // rcca
            val rcca = if (fObj.has("rcca") && !fObj.isNull("rcca")) {
                val rObj = fObj.optJSONObject("rcca")
                if (rObj != null) {
                    DiagnosticRcca(
                        rootCauseId = rObj.optNullableString("root_cause_id"),
                        correctiveAction = rObj.optNullableString("corrective_action"),
                        partsUsed = rObj.optStringList("parts_used"),
                        verification = rObj.optNullableString("verification"),
                        clearCodesNote = rObj.optNullableString("clear_codes_note")
                    )
                } else null
            } else null

            val note = fObj.optNullableString("note")

            return DiagnosticFinding(
                code = code,
                title = title,
                codeState = codeState,
                severity = severity,
                safety = safety,
                causes = causes,
                sop = sop,
                parts = parts,
                rcca = rcca,
                note = note
            )
        }

        private fun JSONObject.optNullableString(key: String): String? {
            return if (has(key) && !isNull(key)) {
                val str = optString(key)
                if (str == "null" && isNull(key)) null else str
            } else null
        }

        private fun JSONObject.optNullableDouble(key: String): Double? {
            return if (has(key) && !isNull(key)) {
                val d = optDouble(key)
                if (d.isNaN()) null else d
            } else null
        }

        private fun JSONObject.optNullableBoolean(key: String): Boolean? {
            return if (has(key) && !isNull(key)) {
                optBoolean(key)
            } else null
        }

        private fun JSONObject.optStringList(key: String): List<String> {
            val arr = optJSONArray(key) ?: return emptyList()
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                if (!arr.isNull(i)) {
                    list.add(arr.optString(i))
                }
            }
            return list
        }
    }
}

data class VisitReportHeader(
    val jobId: String? = null,
    val complaint: String? = null,
    val kmReading: Long? = null,
    val warningLights: List<String> = emptyList()
)

data class DiagnosticFinding(
    val code: String,
    val title: String,
    val codeState: List<String> = emptyList(),
    val severity: String = "info",
    val safety: List<String> = emptyList(),
    val causes: List<DiagnosticCause> = emptyList(),
    val sop: DiagnosticSop? = null,
    val parts: List<DiagnosticPart> = emptyList(),
    val rcca: DiagnosticRcca? = null,
    val note: String? = null
)

data class DiagnosticCause(
    val id: String? = null,
    val title: String,
    val description: String? = null,
    val source: String? = null,
    val evidenceUsed: List<String> = emptyList(),
    val evidenceMissing: List<String> = emptyList()
)

data class DiagnosticSop(
    val id: String? = null,
    val title: String? = null,
    val status: String? = null,
    val steps: List<DiagnosticStep> = emptyList()
)

data class DiagnosticStep(
    val id: String? = null,
    val check: String = "",
    val how: String = "",
    val ifYes: String? = null,
    val ifNo: String? = null,
    val source: String? = null
)

data class DiagnosticPart(
    val name: String,
    val partName: String? = null,
    val qty: Int = 1,
    val priceInrMin: Double? = null,
    val priceInrMax: Double? = null,
    val priceSource: String? = null,
    val sample: Boolean? = null,
    val labourHours: Double? = null
)

data class DiagnosticRcca(
    val rootCauseId: String? = null,
    val correctiveAction: String? = null,
    val partsUsed: List<String> = emptyList(),
    val verification: String? = null,
    val clearCodesNote: String? = null
)

data class VisitReportAllClear(
    val serviceDue: String? = null,
    val generalChecks: List<String> = emptyList(),
    val note: String? = null
)

data class DiagnosticManualCheckItem(
    val light: String,
    val meaning: String? = null,
    val note: String? = null
)

data class VisitReportTiming(
    val scanStartedAt: String? = null,
    val reportShownAt: String? = null,
    val causeConfirmedAt: String? = null,
    val workDoneAt: String? = null
)

data class VisitReportSummary(
    val text: String,
    val source: String? = null
)

