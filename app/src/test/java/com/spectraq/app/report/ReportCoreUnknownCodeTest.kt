package com.spectraq.app.report

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Unit tests for unknown-but-well-formed OBD-II code handling.
 *
 * Tests parseObdGeneralMeaning indirectly through lookupObdTitle,
 * which is called by buildFindings → build().
 */
class ReportCoreUnknownCodeTest {

    /**
     * Helper to build a minimal input JSONObject that triggers
     * a fault_found result so buildFindings (and thus lookupObdTitle)
     * is exercised.
     */
    private fun buildInput(storedCode: String): JSONObject {
        val input = JSONObject()
        input.put("snapshot", JSONObject().apply {
            put("stored_codes", JSONArray(listOf(storedCode)))
            put("pending_codes", JSONArray(emptyList<String>()))
            put("permanent_codes", JSONArray(emptyList<String>()))
            put("mil_on", false)
        })
        input.put("warning_lights", JSONArray(emptyList<String>()))
        input.put("vehicle", JSONObject().apply {
            put("model", "Swift")
        })
        return input
    }

    private val knowledge = EmptyKnowledgeSource()

    // Test 1: Known code P0300 returns its exact title unchanged
    @Test
    fun testKnownCodeP0300Unchanged() {
        val input = buildInput("P0300")
        val result = ReportCore.build(input, knowledge)
        val findings = result.getJSONArray("findings")
        assertEquals(1, findings.length())
        assertEquals("Random/Multiple Cylinder Misfire Detected", findings.getJSONObject(0).getString("title"))
    }

    // Test 2: Known code P0420 returns its exact title unchanged
    @Test
    fun testKnownCodeP0420Unchanged() {
        val input = buildInput("P0420")
        val result = ReportCore.build(input, knowledge)
        val findings = result.getJSONArray("findings")
        assertEquals(1, findings.length())
        assertEquals("Catalyst System Efficiency Below Threshold (Bank 1)", findings.getJSONObject(0).getString("title"))
    }

    // Test 3: Unknown P0430 — P0 generic + emissions control subsystem
    @Test
    fun testUnknownP0GenericEmissions() {
        val input = buildInput("P0430")
        val result = ReportCore.build(input, knowledge)
        val findings = result.getJSONArray("findings")
        assertEquals(1, findings.length())
        assertEquals(
            "P0430 · Powertrain (engine / gearbox), generic code, emissions control (general meaning, not checked)",
            findings.getJSONObject(0).getString("title")
        )
    }

    // Test 4: C1234 — chassis, manufacturer-specific code
    @Test
    fun testUnknownC1234ChassisGeneric() {
        val input = buildInput("C1234")
        val result = ReportCore.build(input, knowledge)
        val findings = result.getJSONArray("findings")
        assertEquals(1, findings.length())
        assertEquals(
            "C1234 · Chassis, manufacturer-specific code (general meaning, not checked)",
            findings.getJSONObject(0).getString("title")
        )
    }

    // Test 5: U0100 — network/communication, generic code
    @Test
    fun testUnknownU0100NetworkGeneric() {
        val input = buildInput("U0100")
        val result = ReportCore.build(input, knowledge)
        val findings = result.getJSONArray("findings")
        assertEquals(1, findings.length())
        assertEquals(
            "U0100 · Network / communication, generic code (general meaning, not checked)",
            findings.getJSONObject(0).getString("title")
        )
    }

    // Test 6: P1234 — manufacturer-specific code, no subsystem hint
    @Test
    fun testUnknownP1ManufacturerSpecific() {
        val input = buildInput("P1234")
        val result = ReportCore.build(input, knowledge)
        val findings = result.getJSONArray("findings")
        assertEquals(1, findings.length())
        assertEquals(
            "P1234 · Powertrain (engine / gearbox), manufacturer-specific code (general meaning, not checked)",
            findings.getJSONObject(0).getString("title")
        )
    }

    // Test 7: Non-OBD text XYZ — malformed, returns raw text
    @Test
    fun testNonOBDTextMalformed() {
        val input = buildInput("XYZ")
        val result = ReportCore.build(input, knowledge)
        val findings = result.getJSONArray("findings")
        assertEquals(1, findings.length())
        assertEquals("XYZ", findings.getJSONObject(0).getString("title"))
    }

    // Test 8: P04 — too short, malformed
    @Test
    fun testTooShortMalformed() {
        val input = buildInput("P04")
        val result = ReportCore.build(input, knowledge)
        val findings = result.getJSONArray("findings")
        assertEquals(1, findings.length())
        assertEquals("P04", findings.getJSONObject(0).getString("title"))
    }

    // Test 9: B0FFF — body, generic code
    @Test
    fun testUnknownB0FFFBodyGeneric() {
        val input = buildInput("B0FFF")
        val result = ReportCore.build(input, knowledge)
        val findings = result.getJSONArray("findings")
        assertEquals(1, findings.length())
        assertEquals(
            "B0FFF · Body, generic code (general meaning, not checked)",
            findings.getJSONObject(0).getString("title")
        )
    }

    // Test 10: P3AAA — generic or manufacturer-specific, no subsystem
    @Test
    fun testUnknownP3GenericOrMfr() {
        val input = buildInput("P3AAA")
        val result = ReportCore.build(input, knowledge)
        val findings = result.getJSONArray("findings")
        assertEquals(1, findings.length())
        assertEquals(
            "P3AAA · Powertrain (engine / gearbox), generic or manufacturer-specific (general meaning, not checked)",
            findings.getJSONObject(0).getString("title")
        )
    }

    // Test 11: Too long (6 chars)
    @Test
    fun testTooLongMalformed() {
        val input = buildInput("P04205")
        val result = ReportCore.build(input, knowledge)
        val findings = result.getJSONArray("findings")
        assertEquals(1, findings.length())
        assertEquals("P04205", findings.getJSONObject(0).getString("title"))
    }

    // Test 12: Lowercase mixed input — normalised to uppercase
    @Test
    fun testLowercaseInputNormalized() {
        val input = buildInput("p0430")
        val result = ReportCore.build(input, knowledge)
        val findings = result.getJSONArray("findings")
        assertEquals(1, findings.length())
        assertEquals(
            "P0430 · Powertrain (engine / gearbox), generic code, emissions control (general meaning, not checked)",
            findings.getJSONObject(0).getString("title")
        )
    }

    // Test 13: P2096 — generic or manufacturer-specific with subsystem
    @Test
    fun testP2GenericOrMfrWithSubsystem() {
        val input = buildInput("P2096")
        val result = ReportCore.build(input, knowledge)
        val findings = result.getJSONArray("findings")
        assertEquals(1, findings.length())
        assertEquals(
            "P2096 · Powertrain (engine / gearbox), generic or manufacturer-specific, fuel and air metering (general meaning, not checked)",
            findings.getJSONObject(0).getString("title")
        )
    }

    // Test 14: P8AAA — scope digit 8 (manufacturer-specific)
    @Test
    fun testScopeDigit8ManufacturerSpecific() {
        val input = buildInput("P8AAA")
        val result = ReportCore.build(input, knowledge)
        val findings = result.getJSONArray("findings")
        assertEquals(1, findings.length())
        assertEquals(
            "P8AAA · Powertrain (engine / gearbox), manufacturer-specific code (general meaning, not checked)",
            findings.getJSONObject(0).getString("title")
        )
    }

    /**
     * Minimal KnowledgeSource that throws for any read — sufficient for
     * testing lookupObdTitle path (no SOP code map lookup needed when
     * the code is not in STANDARD_OBD_TITLES).
     */
    private class EmptyKnowledgeSource : KnowledgeSource {
        override fun read(path: String): String {
            throw IllegalStateException("KnowledgeSource.read should not be called for unknown code test path")
        }
    }
}
