package com.spectraq.app.report

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SessionAnalyzerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val knowledge = FileKnowledgeSource(File("../../contracts/knowledge"))

    @Test
    fun testCodeInCodesEventAfterSnapshotIsInTheReport() {
        val logFile = tempFolder.newFile("log.jsonl")
        logFile.writeText(
            """
            {"k":"h","v":1,"job":"job-001","session":"s-001","device":"TestOBD","started":1000}
            {"t":1010,"k":"e","e":"connect","d":{"name":"TestOBD"}}
            {"t":1020,"k":"e","e":"snapshot","d":{"snapshot_id":"snap-1","taken_at_ms":1020,"recording_id":null,"mil_on":true,"stored_codes":["P0217"],"pending_codes":[],"permanent_codes":[],"fuel_system_status":"closed_loop","freeze_frame":{"dtc":"P0217","values":{"coolant":112,"rpm":850}}}}
            {"t":1030,"k":"r","s":"rpm","v":850}
            {"t":1040,"k":"e","e":"codes","d":{"codes":["P0301"]}}
            {"t":1050,"k":"e","e":"disconnect","d":{}}
            """.trimIndent(),
            Charsets.UTF_8
        )

        val vehicle = JSONObject().apply {
            put("make", "Maruti")
            put("model", "Swift")
        }

        val input = SessionAnalyzer.inputFrom(logFile, vehicle, "2026-10-14")
        val snapshotObj = input.getJSONObject("snapshot")
        val storedCodesArr = snapshotObj.getJSONArray("stored_codes")
        val storedCodesList = (0 until storedCodesArr.length()).map { storedCodesArr.getString(it) }

        assertTrue("Snapshot stored codes must contain P0217", storedCodesList.contains("P0217"))
        assertTrue("Stored codes must include P0301 from subsequent codes event", storedCodesList.contains("P0301"))

        // When fed to ReportCore, both trouble codes must appear in findings
        val report = ReportCore.build(input, knowledge)
        assertEquals("fault_found", report.getString("result"))

        val findings = report.getJSONArray("findings")
        val findingCodes = (0 until findings.length()).map { findings.getJSONObject(it).getString("code") }
        assertTrue("Findings must contain P0217", findingCodes.contains("P0217"))
        assertTrue("Findings must contain P0301", findingCodes.contains("P0301"))
    }

    @Test
    fun testMilFromLastMilEventOverridesSnapshotMil() {
        val logFile = tempFolder.newFile("log.jsonl")
        // Snapshot has mil_on = false, subsequent mil event has mil_on = true
        logFile.writeText(
            """
            {"k":"h","v":1,"job":"job-001","session":"s-001","device":"TestOBD","started":1000}
            {"t":1020,"k":"e","e":"snapshot","d":{"snapshot_id":"snap-1","taken_at_ms":1020,"recording_id":null,"mil_on":false,"stored_codes":["P0301"],"pending_codes":[],"permanent_codes":[],"fuel_system_status":"closed_loop","freeze_frame":null}}
            {"t":1040,"k":"e","e":"mil","d":{"mil_on":true,"active":true}}
            """.trimIndent(),
            Charsets.UTF_8
        )

        val input1 = SessionAnalyzer.inputFrom(logFile)
        assertTrue(
            "mil_on must be true from the later mil event",
            input1.getJSONObject("snapshot").getBoolean("mil_on")
        )

        // Now append a later mil event with mil_on = false
        logFile.appendText("\n{\"t\":1060,\"k\":\"e\",\"e\":\"mil\",\"d\":{\"mil_on\":false,\"active\":false}}\n")
        val input2 = SessionAnalyzer.inputFrom(logFile)
        assertFalse(
            "mil_on must be false from the last mil event",
            input2.getJSONObject("snapshot").getBoolean("mil_on")
        )
    }

    @Test
    fun testNoSnapshotGivesTheError() {
        val logFile = tempFolder.newFile("log.jsonl")
        logFile.writeText(
            """
            {"k":"h","v":1,"job":"job-001","session":"s-001","device":"TestOBD","started":1000}
            {"t":1010,"k":"e","e":"connect","d":{"name":"TestOBD"}}
            {"t":1020,"k":"r","s":"rpm","v":850}
            {"t":1030,"k":"e","e":"disconnect","d":{}}
            """.trimIndent(),
            Charsets.UTF_8
        )

        try {
            SessionAnalyzer.inputFrom(logFile)
            fail("Expected IllegalStateException when session has no snapshot")
        } catch (e: IllegalStateException) {
            assertEquals("No scan in this session yet", e.message)
        }
    }
}
