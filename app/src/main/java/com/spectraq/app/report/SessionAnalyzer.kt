package com.spectraq.app.report

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

object SessionAnalyzer {

    fun inputFrom(
        logFile: File,
        vehicle: JSONObject? = null,
        today: String = LocalDate.now().toString()
    ): JSONObject {
        if (!logFile.exists() || !logFile.isFile) {
            throw IllegalStateException("No scan in this session yet")
        }

        var latestSnapshot: JSONObject? = null
        val codesEvents = LinkedHashSet<String>()
        var lastMil: Boolean? = null

        logFile.useLines { lines ->
            for (line in lines) {
                if (line.isBlank()) continue
                val lineObj = try {
                    JSONObject(line)
                } catch (_: Exception) {
                    continue
                }

                if (lineObj.optString("k") == "e") {
                    val eventType = lineObj.optString("e")
                    val dataObj = lineObj.optJSONObject("d")
                        ?: runCatching { JSONObject(lineObj.optString("d")) }.getOrNull()

                    if (dataObj != null) {
                        when (eventType) {
                            "snapshot" -> {
                                latestSnapshot = dataObj
                            }
                            "codes" -> {
                                val codesArr = dataObj.optJSONArray("codes") ?: dataObj.optJSONArray("dtcs")
                                if (codesArr != null) {
                                    for (i in 0 until codesArr.length()) {
                                        val code = codesArr.optString(i).trim().uppercase()
                                        if (code.isNotEmpty()) {
                                            codesEvents.add(code)
                                        }
                                    }
                                }
                            }
                            "mil" -> {
                                if (dataObj.has("mil_on")) {
                                    lastMil = dataObj.optBoolean("mil_on")
                                } else if (dataObj.has("active")) {
                                    lastMil = dataObj.optBoolean("active")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (latestSnapshot == null) {
            throw IllegalStateException("No scan in this session yet")
        }

        val storedCodesSet = LinkedHashSet<String>()
        val snapStoredArr = latestSnapshot!!.optJSONArray("stored_codes")
        if (snapStoredArr != null) {
            for (i in 0 until snapStoredArr.length()) {
                val code = snapStoredArr.optString(i).trim().uppercase()
                if (code.isNotEmpty()) {
                    storedCodesSet.add(code)
                }
            }
        }
        storedCodesSet.addAll(codesEvents)

        val finalMilOn = lastMil ?: latestSnapshot!!.optBoolean("mil_on", false)

        val freezeFrame = if (latestSnapshot!!.has("freeze_frame") && !latestSnapshot!!.isNull("freeze_frame")) {
            latestSnapshot!!.get("freeze_frame")
        } else {
            JSONObject.NULL
        }

        val fuelSystemStatus = if (latestSnapshot!!.has("fuel_system_status") && !latestSnapshot!!.isNull("fuel_system_status")) {
            latestSnapshot!!.optString("fuel_system_status")
        } else {
            JSONObject.NULL
        }

        val pendingCodes = latestSnapshot!!.optJSONArray("pending_codes") ?: JSONArray()
        val permanentCodes = latestSnapshot!!.optJSONArray("permanent_codes") ?: JSONArray()

        val snapshotObj = JSONObject().apply {
            put("mil_on", finalMilOn)
            put("stored_codes", JSONArray(storedCodesSet.toList()))
            put("pending_codes", pendingCodes)
            put("permanent_codes", permanentCodes)
            put("fuel_system_status", fuelSystemStatus)
            put("freeze_frame", freezeFrame)
        }

        val vehicleObj = vehicle ?: JSONObject().apply {
            put("make", JSONObject.NULL)
            put("model", JSONObject.NULL)
        }

        return JSONObject().apply {
            put("snapshot", snapshotObj)
            put("warning_lights", JSONArray())
            put("vehicle", vehicleObj)
            put("km_reading", JSONObject.NULL)
            put("last_service", JSONObject.NULL)
            put("today", today)
        }
    }

    fun inputFrom(
        logFile: File,
        make: String?,
        model: String?,
        today: String = LocalDate.now().toString()
    ): JSONObject {
        val vehicleObj = JSONObject().apply {
            put("make", make ?: JSONObject.NULL)
            put("model", model ?: JSONObject.NULL)
        }
        return inputFrom(logFile, vehicleObj, today)
    }
}
