package com.spectraq.app.report

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

object ReportCore {

    private const val DRAFT_NOTICE = "Draft — not yet checked by a master mechanic"

    private val STANDARD_OBD_TITLES = mapOf(
        "P0300" to "Random/Multiple Cylinder Misfire Detected",
        "P0301" to "Cylinder 1 Misfire Detected",
        "P0171" to "System Too Lean (Bank 1)",
        "P0420" to "Catalyst System Efficiency Below Threshold (Bank 1)",
        "P0115" to "Engine Coolant Temperature Circuit Malfunction",
        "P0217" to "Engine Coolant Over Temperature Condition",
        "P0101" to "Mass or Volume Air Flow Circuit Range/Performance",
        "P0500" to "Vehicle Speed Sensor Malfunction"
    )

    fun build(input: JSONObject, knowledge: KnowledgeSource): JSONObject {
        val snapshot = input.optJSONObject("snapshot")
        val warningLights = input.optStringList("warning_lights")
        val vehicle = input.optJSONObject("vehicle")
        val vehicleModel = vehicle?.optNullableString("model")
        val kmReading = if (input.has("km_reading") && !input.isNull("km_reading")) {
            input.optLong("km_reading")
        } else {
            null
        }
        val lastService = input.optJSONObject("last_service")
        val today = input.optNullableString("today")

        // 1. Determine result category
        val result = determineResult(snapshot, warningLights)

        // 2. Findings (only when fault_found)
        val findings = if (result == "fault_found") {
            buildFindings(
                stored = snapshot?.optStringList("stored_codes") ?: emptyList(),
                pending = snapshot?.optStringList("pending_codes") ?: emptyList(),
                permanent = snapshot?.optStringList("permanent_codes") ?: emptyList(),
                freezeFrame = snapshot?.optJSONObject("freeze_frame"),
                knowledge = knowledge
            )
        } else {
            emptyList()
        }

        // 3. Warning lights entries
        val manualCheck = if (result == "manual_check") {
            buildWarningLightsEntries(warningLights, vehicleModel, knowledge)
        } else {
            null
        }

        val lights = if (result == "fault_found") {
            buildWarningLightsEntries(warningLights, vehicleModel, knowledge)
        } else {
            null
        }

        // 4. all_clear payload
        val allClear = if (result == "all_clear") {
            buildAllClearPure(
                model = vehicleModel,
                kmReading = kmReading,
                lastService = lastService,
                today = today,
                knowledge = knowledge
            )
        } else {
            null
        }

        // 5. Draft banner
        val hasDraftSop = findings.any { f ->
            val sop = f.optJSONObject("sop")
            sop != null && sop.optString("status") == "draft"
        }
        val draftBanner = if (hasDraftSop) DRAFT_NOTICE else null

        // 6. Template summary (pure string)
        val templateSummary = generateTemplateSummary(
            result = result,
            findings = findings,
            warningLights = warningLights,
            freezeFrame = snapshot?.optJSONObject("freeze_frame"),
            allClear = allClear
        )

        // 7. Assemble report dictionary
        val out = JSONObject()
        out.put("result", result)
        out.put("findings", JSONArray(findings))
        out.put("manual_check", manualCheck?.let { JSONArray(it) } ?: JSONObject.NULL)
        out.put("all_clear", allClear ?: JSONObject.NULL)
        out.put("draft_banner", draftBanner ?: JSONObject.NULL)
        out.put("template_summary", templateSummary)
        if (result == "fault_found") {
            out.put("lights", JSONArray(lights ?: emptyList<JSONObject>()))
        }

        return out
    }

    private fun determineResult(snapshot: JSONObject?, warningLights: List<String>): String {
        if (snapshot == null) {
            return if (warningLights.isNotEmpty()) "manual_check" else "all_clear"
        }
        val stored = snapshot.optStringList("stored_codes")
        val pending = snapshot.optStringList("pending_codes")
        val permanent = snapshot.optStringList("permanent_codes")
        val milOn = snapshot.optBoolean("mil_on", false)

        val hasCodes = stored.isNotEmpty() || pending.isNotEmpty() || permanent.isNotEmpty()
        if (hasCodes || milOn) {
            return "fault_found"
        }
        if (warningLights.isNotEmpty()) {
            return "manual_check"
        }
        return "all_clear"
    }

    private fun getSortedCodes(stored: List<String>, pending: List<String>, permanent: List<String>): List<String> {
        val seen = mutableSetOf<String>()
        val uniqueCodes = mutableListOf<String>()
        for (list in listOf(stored, pending, permanent)) {
            for (c in list) {
                val norm = c.trim().uppercase()
                if (norm.isNotEmpty() && seen.add(norm)) {
                    uniqueCodes.add(norm)
                }
            }
        }
        val priority = mapOf("P0217" to 0, "P0301" to 1, "P0171" to 2)
        uniqueCodes.sortWith(compareBy({ priority[it] ?: 99 }, { it }))
        return uniqueCodes
    }

    private fun determineCodeState(code: String, stored: List<String>, pending: List<String>, permanent: List<String>): List<String> {
        val norm = code.trim().uppercase()
        val storedNorm = stored.map { it.trim().uppercase() }.toSet()
        val pendingNorm = pending.map { it.trim().uppercase() }.toSet()
        val permNorm = permanent.map { it.trim().uppercase() }.toSet()

        val states = mutableListOf<String>()
        if (norm in storedNorm) states.add("stored")
        if (norm in pendingNorm) states.add("pending")
        if (norm in permNorm) states.add("permanent")
        return states
    }

    private fun determineSeverity(code: String): String {
        val norm = code.trim().uppercase()
        return if (norm == "P0217") "stop_now" else "soon"
    }

    private fun lookupObdTitle(code: String): String {
        val norm = code.trim().uppercase()
        // 1. Lookup known code first
        STANDARD_OBD_TITLES[norm]?.let { return it }
        // 2. Try to build a general meaning from SAE J2012 structure
        parseObdGeneralMeaning(norm)?.let { return it }
        // 3. Fall through to raw text (malformed input)
        return norm
    }

    /**
     * Build a general descriptive title for a well-formed OBD-II code
     * that is not in the known-terms map. Returns null if the code
     * does not match the expected format.
     *
     * Format: {CODE} · {System}, {Scope}, {Subsystem if applicable} (general meaning, not checked)
     */
    private fun parseObdGeneralMeaning(code: String): String? {
        // Validate: exactly 5 chars, first is P/C/B/U, rest are hex digits
        if (code.length != 5) return null
        val letter = code[0]
        if (letter !in listOf('P', 'C', 'B', 'U')) return null
        for (i in 1 until 5) {
            if (!code[i].inHexDigit()) return null
        }

        // System category
        val system = when (letter) {
            'P' -> "Powertrain (engine / gearbox)"
            'C' -> "Chassis"
            'B' -> "Body"
            'U' -> "Network / communication"
            else -> return null
        }

        // Scope (2nd character)
        val scope = when (code[1]) {
            '0' -> "generic code"
            '1' -> "manufacturer-specific code"
            '2', '3' -> "generic or manufacturer-specific"
            in '4'..'7' -> "generic or manufacturer-specific"
            else -> "manufacturer-specific code"
        }

        // Subsystem (3rd character) — only for P0 and P2 codes
        val subsystem = if (letter == 'P' && code[1] in listOf('0', '2')) {
            when (code[2]) {
                '0' -> ", fuel and air metering"
                '1' -> ", fuel and air metering"
                '2' -> ", fuel and air metering (injector circuit)"
                '3' -> ", ignition or misfire"
                '4' -> ", emissions control"
                '5' -> ", speed, idle control"
                '6' -> ", computer and output circuits"
                '7' -> ", transmission"
                '8' -> ", transmission"
                else -> null
            }
        } else {
            null
        }

        val suffix = " (general meaning, not checked)"
        val subsystemPart = subsystem ?: ""
        return "$code · $system, $scope$subsystemPart$suffix"
    }

    private fun Char.inHexDigit(): Boolean = this in '0'..'9' || this in 'A'..'F'

    private fun formatFreezeFrameEvidence(code: String, freezeFrame: JSONObject?): List<String> {
        if (freezeFrame == null) return emptyList()
        val ffDtc = freezeFrame.optString("dtc", "").trim().uppercase()
        if (ffDtc != code.trim().uppercase()) return emptyList()

        val values = freezeFrame.optJSONObject("values") ?: return emptyList()

        fun getSignalVal(vararg aliases: String): Any? {
            for (a in aliases) {
                if (values.has(a) && !values.isNull(a)) {
                    return values.get(a)
                }
            }
            return null
        }

        fun fmt(v: Any?): String? = when (v) {
            null -> null
            is Double -> if (v.isNaN() || v.isInfinite()) null else v.toString()
            is Number -> v.toString()
            else -> v.toString()
        }

        val normCode = code.trim().uppercase()
        return when (normCode) {
            "P0217" -> {
                val coolant = getSignalVal("coolant", "coolant_temp", "obd2.coolant_temp")
                val rpm = getSignalVal("rpm", "obd2.rpm")
                val speed = getSignalVal("speed", "obd2.speed")

                val coolantText = if (coolant != null) "coolant ${fmt(coolant)} °C" else "coolant not reported"
                val rpmText = if (rpm != null) "${fmt(rpm)} rpm" else "rpm not reported"
                val speedText = if (speed != null) "${fmt(speed)} km/h" else "speed not reported"
                listOf("freeze frame: $coolantText, $rpmText, $speedText")
            }
            "P0301" -> {
                val rpm = getSignalVal("rpm", "obd2.rpm")
                val load = getSignalVal("load", "engine_load", "obd2.engine_load")
                val coolant = getSignalVal("coolant", "coolant_temp", "obd2.coolant_temp")
                val speed = getSignalVal("speed", "obd2.speed")

                val rpmText = if (rpm != null) "${fmt(rpm)} rpm" else "rpm not reported"
                val loadText = if (load != null) "load ${fmt(load)}%" else "load not reported"
                val coolantText = if (coolant != null) "coolant ${fmt(coolant)} °C" else "coolant not reported"
                val speedText = if (speed != null) "${fmt(speed)} km/h" else "speed not reported"
                listOf("freeze frame: $rpmText, $loadText, $coolantText, $speedText")
            }
            "P0171" -> {
                val stft = getSignalVal("stft", "stft_b1", "obd2.short_term_fuel_trim")
                val ltft = getSignalVal("ltft", "ltft_b1", "obd2.long_term_fuel_trim")
                val rpm = getSignalVal("rpm", "obd2.rpm")
                val load = getSignalVal("load", "engine_load", "obd2.engine_load")

                val stftText = if (stft != null) "STFT ${fmt(stft)}%" else "STFT not reported"
                val ltftText = if (ltft != null) "LTFT ${fmt(ltft)}%" else "LTFT not reported"
                val rpmText = if (rpm != null) "${fmt(rpm)} rpm" else "rpm not reported"
                val loadText = if (load != null) "load ${fmt(load)}%" else "load not reported"
                listOf("freeze frame: $stftText, $ltftText, $rpmText, $loadText")
            }
            else -> {
                val tokens = mutableListOf<String>()
                val keys = values.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = values.opt(k)
                    val cleanK = k.replace("obd2.", "").replace("_", " ")
                    if (v != null && v != JSONObject.NULL) {
                        tokens.add("$cleanK $v")
                    } else {
                        tokens.add("$cleanK not reported")
                    }
                }
                val line = if (tokens.isNotEmpty()) "freeze frame: ${tokens.joinToString(", ")}" else "freeze frame: not reported"
                listOf(line)
            }
        }
    }

    private fun getMissingEvidence(sopId: String?): List<String> {
        return when (sopId) {
            "sop_car_overheat" -> listOf("coolant level (look)", "radiator fan running at hot idle (look)")
            "sop_car_misfire" -> listOf("spark plug condition (inspect)", "ignition coil spark (test)")
            "sop_car_lean" -> listOf("intake vacuum leaks (smoke test)", "fuel pressure (mechanical gauge)")
            else -> listOf("visual inspection", "sensor wiring check")
        }
    }

    private fun derivePartName(causeTitle: String): String {
        val tl = causeTitle.lowercase()
        if ("thermostat" in tl) return "Thermostat"
        if ("coolant" in tl) return "Coolant"
        if ("water pump" in tl) return "Water pump"
        if ("ignition coil" in tl) return "Ignition coil"
        if ("spark plug" in tl) return "Spark plug"
        if ("injector" in tl) return "Fuel injector"
        if ("compression" in tl) return "Depends on compression test (no single part)"
        if ("vacuum leak" in tl) return "Intake manifold gasket / Vacuum hose"
        if ("mass air flow" in tl || "maf" in tl) return "Mass air flow sensor"
        if ("fuel pump" in tl) return "Fuel pump"
        if ("fuel pressure" in tl) return "Depends on fuel pressure test (pump, filter or regulator)"

        var cleaned = causeTitle
        val phrases = listOf(
            " failed", " stuck closed", " worn or fouled", " clogged",
            " contaminated", " below specification", " for cylinder one",
            " on cylinder one", " from leak"
        )
        for (phrase in phrases) {
            cleaned = cleaned.replace(Regex(Regex.escape(phrase), RegexOption.IGNORE_CASE), "")
        }
        return cleaned.trim().ifEmpty { causeTitle }
    }

    private fun createRccaStub(): JSONObject {
        val rcca = JSONObject()
        rcca.put("root_cause_id", JSONObject.NULL)
        rcca.put("corrective_action", JSONObject.NULL)
        rcca.put("parts_used", JSONArray())
        rcca.put("verification", "Code must not come back after a test drive; a permanent code clears by itself after drive cycles")
        rcca.put("clear_codes_note", "Clearing codes is not done in the app")
        return rcca
    }

    private fun loadSopCodeMap(knowledge: KnowledgeSource): Map<String, String> {
        val map = mutableMapOf<String, String>()
        try {
            val content = knowledge.read("sop_code_map.json")
            val arr = JSONArray(content)
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val code = item.optString("code").trim().uppercase()
                val sop = item.optString("sop").trim()
                if (code.isNotEmpty() && sop.isNotEmpty()) {
                    map[code] = sop
                }
            }
        } catch (_: Exception) {}
        return map
    }

    private fun loadSop(sopId: String, knowledge: KnowledgeSource): JSONObject? {
        return try {
            val content = knowledge.read("sops/$sopId.json")
            JSONObject(content)
        } catch (_: Exception) {
            null
        }
    }

    private fun buildFindings(
        stored: List<String>,
        pending: List<String>,
        permanent: List<String>,
        freezeFrame: JSONObject?,
        knowledge: KnowledgeSource
    ): List<JSONObject> {
        val sortedCodes = getSortedCodes(stored, pending, permanent)
        val codeMap = loadSopCodeMap(knowledge)

        val findings = mutableListOf<JSONObject>()
        for (code in sortedCodes) {
            val title = lookupObdTitle(code)
            val codeState = determineCodeState(code, stored, pending, permanent)
            val severity = determineSeverity(code)

            val sopId = codeMap[code]
            val sopData = if (sopId != null) loadSop(sopId, knowledge) else null

            if (sopData == null) {
                val finding = JSONObject()
                finding.put("code", code)
                finding.put("title", title)
                finding.put("code_state", JSONArray(codeState))
                finding.put("severity", severity)
                finding.put("safety", JSONArray())
                finding.put("causes", JSONArray())
                finding.put("sop", JSONObject.NULL)
                finding.put("parts", JSONArray())
                finding.put("rcca", createRccaStub())
                finding.put("note", "No fix steps for this code yet")
                findings.add(finding)
                continue
            }

            val safetyArr = sopData.optJSONArray("safety") ?: JSONArray()
            val evidenceUsed = formatFreezeFrameEvidence(code, freezeFrame)
            val evidenceMissing = getMissingEvidence(sopData.optString("id"))

            val rawCauses = sopData.optJSONArray("common_causes") ?: JSONArray()
            val causes = mutableListOf<JSONObject>()
            val parts = mutableListOf<JSONObject>()

            for (i in 0 until rawCauses.length()) {
                val c = rawCauses.optJSONObject(i) ?: continue
                if (c.optString("id") == "cause_not_found") {
                    continue
                }
                val causeDict = JSONObject()
                causeDict.put("id", c.opt("id") ?: JSONObject.NULL)
                causeDict.put("title", c.opt("title") ?: JSONObject.NULL)
                causeDict.put("description", c.opt("description") ?: JSONObject.NULL)
                causeDict.put("source", c.opt("source") ?: JSONObject.NULL)
                causeDict.put("evidence_used", JSONArray(evidenceUsed))
                causeDict.put("evidence_missing", JSONArray(evidenceMissing))
                causes.add(causeDict)

                val partName = derivePartName(c.optString("title", ""))
                val partObj = JSONObject()
                partObj.put("name", partName)
                partObj.put("part_name", partName)
                partObj.put("qty", 1)
                partObj.put("price_inr_min", JSONObject.NULL)
                partObj.put("price_inr_max", JSONObject.NULL)
                partObj.put("price_source", "not yet sourced")
                partObj.put("sample", true)
                partObj.put("labour_hours", JSONObject.NULL)
                parts.add(partObj)
            }

            val sopObj = JSONObject()
            sopObj.put("id", sopData.opt("id") ?: JSONObject.NULL)
            sopObj.put("title", sopData.opt("title") ?: JSONObject.NULL)
            sopObj.put("status", sopData.opt("status") ?: JSONObject.NULL)
            sopObj.put("steps", sopData.optJSONArray("steps") ?: JSONArray())

            val finding = JSONObject()
            finding.put("code", code)
            finding.put("title", title)
            finding.put("code_state", JSONArray(codeState))
            finding.put("severity", severity)
            finding.put("safety", safetyArr)
            finding.put("causes", JSONArray(causes))
            finding.put("sop", sopObj)
            finding.put("parts", JSONArray(parts))
            finding.put("rcca", createRccaStub())
            finding.put("note", JSONObject.NULL)
            findings.add(finding)
        }

        return findings
    }

    private fun loadWarningLights(knowledge: KnowledgeSource): JSONObject {
        return try {
            val content = knowledge.read("warning_lights.json")
            JSONObject(content)
        } catch (_: Exception) {
            JSONObject().put("lights", JSONArray())
        }
    }

    private fun loadServiceSchedule(knowledge: KnowledgeSource): JSONObject {
        return try {
            val content = knowledge.read("service_schedule.json")
            JSONObject(content)
        } catch (_: Exception) {
            JSONObject().put("schedule", JSONArray()).put("fluids", JSONArray())
        }
    }

    private fun matchVehicleModel(modelStr: String?): String? {
        if (modelStr.isNullOrBlank()) return null
        val m = modelStr.lowercase()
        if ("dzire" in m) return "Dzire"
        if ("swift" in m) return "Swift"
        if ("baleno" in m) return "Baleno"
        if ("ertiga" in m) return "Ertiga"
        if ("xl6" in m) return "XL6"
        return null
    }

    private fun buildWarningLightsEntries(
        warningLights: List<String>,
        vehicleModel: String?,
        knowledge: KnowledgeSource
    ): List<JSONObject> {
        val wlData = loadWarningLights(knowledge)
        val lightsArr = wlData.optJSONArray("lights") ?: JSONArray()
        val lightsById = mutableMapOf<String, JSONObject>()
        for (i in 0 until lightsArr.length()) {
            val l = lightsArr.optJSONObject(i) ?: continue
            lightsById[l.optString("id")] = l
        }

        val matchedModel = matchVehicleModel(vehicleModel)
        val entries = mutableListOf<JSONObject>()

        for (lightId in warningLights) {
            val lightDef = lightsById[lightId]
            if (lightDef == null) {
                val entry = JSONObject()
                entry.put("light", lightId)
                entry.put("meaning", JSONObject.NULL)
                entry.put("note", "Unknown light id")
                entries.add(entry)
                continue
            }

            val sources = lightDef.optJSONArray("sources")
            var selectedSource: JSONObject? = null
            if (matchedModel != null && sources != null) {
                for (sIdx in 0 until sources.length()) {
                    val s = sources.optJSONObject(sIdx) ?: continue
                    if (s.optString("model").equals(matchedModel, ignoreCase = true)) {
                        selectedSource = s
                        break
                    }
                }
            }
            if (selectedSource == null && sources != null && sources.length() > 0) {
                selectedSource = sources.optJSONObject(0)
            }

            val sourceDict = if (selectedSource != null) {
                JSONObject().apply {
                    put("model", selectedSource.optString("model"))
                    put("url", selectedSource.optString("url"))
                    put("page", selectedSource.optString("page"))
                }
            } else {
                null
            }

            val entry = JSONObject()
            entry.put("light", lightDef.optString("id"))
            entry.put("name", lightDef.opt("name") ?: JSONObject.NULL)
            entry.put("meaning", lightDef.opt("meaning_quote") ?: JSONObject.NULL)
            entry.put("what_to_do", lightDef.opt("action_quote") ?: JSONObject.NULL)
            entry.put("severity", lightDef.opt("severity") ?: JSONObject.NULL)
            entry.put("severity_note", lightDef.opt("severity_note") ?: JSONObject.NULL)
            entry.put("source", sourceDict ?: JSONObject.NULL)
            entries.add(entry)
        }

        val severityOrder = mapOf("stop_now" to 0, "soon" to 1, "info" to 2)
        entries.sortWith(compareBy { severityOrder[it.optString("severity")] ?: 99 })
        return entries
    }

    private fun buildAllClearPure(
        model: String?,
        kmReading: Long?,
        lastService: JSONObject?,
        today: String?,
        knowledge: KnowledgeSource
    ): JSONObject {
        val matchedModel = matchVehicleModel(model)
        if (matchedModel == null) {
            return JSONObject().apply {
                put("service_due", JSONObject.NULL)
                put("general_checks", JSONArray())
                put("note", "No service schedule for this model yet")
            }
        }

        val schedData = loadServiceSchedule(knowledge)
        val scheduleRows = schedData.optJSONArray("schedule") ?: JSONArray()
        var matchingSched: JSONObject? = null
        for (i in 0 until scheduleRows.length()) {
            val row = scheduleRows.optJSONObject(i) ?: continue
            if (row.optString("model").equals(matchedModel, ignoreCase = true)) {
                matchingSched = row
                break
            }
        }

        if (matchingSched == null) {
            return JSONObject().apply {
                put("service_due", JSONObject.NULL)
                put("general_checks", JSONArray())
                put("note", "No service schedule for this model yet")
            }
        }

        val intervalKm = matchingSched.getInt("interval_km")
        val intervalMonths = matchingSched.getInt("interval_months")
        val ruleQuote = matchingSched.getString("quote")

        val nextDueKm = if (kmReading != null) {
            ((kmReading / intervalKm) + 1) * intervalKm
        } else {
            null
        }

        var lastServiceAt: String? = null
        var nextDueByDate: String? = null

        if (lastService != null && lastService.has("date") && !lastService.isNull("date")) {
            val rawDate = lastService.optString("date").trim()
            try {
                if ("T" in rawDate) {
                    val odt = OffsetDateTime.parse(rawDate)
                    lastServiceAt = odt.toString()
                    nextDueByDate = odt.plusMonths(intervalMonths.toLong()).toString()
                } else {
                    val ld = LocalDate.parse(rawDate)
                    lastServiceAt = ld.toString()
                    nextDueByDate = ld.plusMonths(intervalMonths.toLong()).toString()
                }
            } catch (_: Exception) {
                lastServiceAt = rawDate
                nextDueByDate = null
            }
        }

        val serviceDue = JSONObject().apply {
            put("interval_km", intervalKm)
            put("interval_months", intervalMonths)
            put("rule_quote", ruleQuote)
            put("next_due_km", nextDueKm ?: JSONObject.NULL)
            put("last_service_at", lastServiceAt ?: JSONObject.NULL)
            put("next_due_by_date", nextDueByDate ?: JSONObject.NULL)
            put("note", "Next service when either is reached first. Check the service booklet for the last service date.")
            put("source", JSONObject().apply {
                put("page", matchingSched.getString("page"))
                put("url", matchingSched.getString("url"))
            })
        }

        val generalChecks = matchingSched.optJSONArray("items") ?: JSONArray()
        val generalChecksNote = "Items in the maintenance schedule; the manual page says which to inspect or replace at this interval"

        val allFluids = schedData.optJSONArray("fluids") ?: JSONArray()
        val fluids = JSONArray()
        for (i in 0 until allFluids.length()) {
            val f = allFluids.optJSONObject(i) ?: continue
            if (f.optString("model").equals(matchedModel, ignoreCase = true)) {
                fluids.put(JSONObject().apply {
                    put("item", f.getString("item"))
                    put("value", f.getString("value"))
                    put("source", JSONObject().apply {
                        put("page", f.getString("page"))
                        put("url", f.getString("url"))
                    })
                })
            }
        }

        return JSONObject().apply {
            put("fluids", fluids)
            put("general_checks", generalChecks)
            put("note", generalChecksNote)
            put("service_due", serviceDue)
        }
    }

    private fun generateTemplateSummary(
        result: String,
        findings: List<JSONObject>,
        warningLights: List<String>,
        freezeFrame: JSONObject?,
        allClear: JSONObject?
    ): String {
        if (result == "all_clear") {
            val serviceDue = allClear?.optJSONObject("service_due")
            val nextDueKm = if (serviceDue != null && serviceDue.has("next_due_km") && !serviceDue.isNull("next_due_km")) {
                serviceDue.optLong("next_due_km")
            } else {
                null
            }
            return if (nextDueKm != null) {
                "No stored, pending or permanent trouble codes were found and the malfunction indicator lamp is off. " +
                        "Next service is due at $nextDueKm km. " +
                        "Do the general service checks for this visit."
            } else {
                "No stored, pending or permanent trouble codes were found and the malfunction indicator lamp is off. " +
                        "Do the general service checks for this visit."
            }
        }

        if (result == "manual_check") {
            val lightsText = if (warningLights.isNotEmpty()) " (${warningLights.joinToString(", ")})" else ""
            return "No electronic trouble codes were detected, but dashboard warning lights were observed$lightsText. " +
                    "Perform manual visual and physical checks on the indicated subsystems."
        }

        // result == "fault_found"
        val codes = findings.mapNotNull { it.optString("code").ifEmpty { null } }
        if (codes.isEmpty()) {
            return "The check engine light (MIL) is on, but the scan found no stored, pending or permanent trouble code. " +
                    "Refer to standard manufacturer diagnostic procedures for isolation."
        }
        val codesStr = codes.joinToString(", ")
        val severities = findings.mapNotNull {
            val s = it.optString("severity").replace("_", " ")
            s.ifEmpty { null }
        }.distinct()
        val sevStr = if (severities.isNotEmpty()) severities.joinToString(", ") else "soon"

        val s1 = "Diagnostic scan confirmed trouble code $codesStr with $sevStr severity."

        val evidenceParts = mutableListOf<String>()
        val vals = freezeFrame?.optJSONObject("values")
        if (vals != null) {
            val sortedKeys = mutableListOf<String>()
            val it = vals.keys()
            while (it.hasNext()) {
                sortedKeys.add(it.next())
            }
            sortedKeys.sort()
            for (k in sortedKeys) {
                if (evidenceParts.size >= 2) break
                if (!vals.isNull(k)) {
                    val v = vals.get(k)
                    val cleanK = k.replace("obd2.", "").replace("_", " ")
                    evidenceParts.add("$cleanK at $v")
                }
            }
        }

        val s2 = if (evidenceParts.isNotEmpty()) {
            "Freeze frame snapshot captured ${evidenceParts.joinToString(", ")}."
        } else {
            "Telemetry indicates active fault state requiring workshop attention."
        }

        val causesTitles = mutableListOf<String>()
        outer@ for (f in findings) {
            val causes = f.optJSONArray("causes") ?: continue
            for (i in 0 until causes.length()) {
                val c = causes.optJSONObject(i) ?: continue
                val cTitle = c.optString("title")
                if (cTitle.isNotEmpty()) {
                    causesTitles.add(cTitle.lowercase())
                    if (causesTitles.size >= 3) break@outer
                }
            }
        }

        val s3 = if (causesTitles.isNotEmpty()) {
            "Primary diagnostic verification steps focus on ${causesTitles.take(3).joinToString(", ")}."
        } else {
            "Refer to standard manufacturer diagnostic procedures for isolation."
        }

        return "$s1 $s2 $s3"
    }

    private fun JSONObject.optStringList(key: String): List<String> {
        val arr = optJSONArray(key) ?: return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val s = arr.optString(i)
            if (s.isNotEmpty()) list.add(s)
        }
        return list
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key)
    }
}
