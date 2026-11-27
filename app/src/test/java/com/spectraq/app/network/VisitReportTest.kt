package com.spectraq.app.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisitReportTest {

    @Test
    fun `parse report-example-p0217 json from resources`() {
        val stream = javaClass.classLoader?.getResourceAsStream("report-example-p0217.json")
            ?: error("Resource report-example-p0217.json not found")
        val jsonStr = stream.bufferedReader().use { it.readText() }

        val report = VisitReport.fromJson(jsonStr)

        assertEquals("fault_found", report.result)
        assertEquals(1, report.findings.size)

        val finding = report.findings[0]
        assertEquals("P0217", finding.code)
        assertEquals("stop_now", finding.severity)
        assertEquals(3, finding.causes.size)
        assertEquals("Thermostat stuck closed", finding.causes[0].title)

        assertNotNull(finding.sop)
        assertEquals(3, finding.sop?.steps?.size)

        assertTrue("Expected parts to be present", finding.parts.isNotEmpty())
        assertTrue("All parts should be without price", finding.parts.all { it.priceInrMin == null && it.priceInrMax == null })

        assertEquals("Draft — not yet checked by a master mechanic", report.draftBanner)
        assertNotNull(report.summary)
        assertEquals("gemma", report.summary?.source)
    }

    @Test
    fun `parse an all_clear report`() {
        val jsonStr = """
            {
              "result": "all_clear",
              "header": {
                "job_id": "job-002",
                "vehicle": {"make": "Maruti", "model": "XL6"},
                "complaint": "Periodic maintenance",
                "km_reading": 20000,
                "warning_lights": []
              },
              "findings": [],
              "all_clear": {
                "service_due": "30000 km",
                "general_checks": ["Brake fluid", "Tire pressure", "Coolant level"],
                "note": "Service schedule loads with knowledge batch 1"
              },
              "manual_check": null,
              "draft_banner": null,
              "summary": {
                "text": "All vehicle systems are within normal limits.",
                "source": "template"
              }
            }
        """.trimIndent()

        val report = VisitReport.fromJson(jsonStr)

        assertEquals("all_clear", report.result)
        assertTrue(report.findings.isEmpty())
        assertNotNull(report.allClear)
        assertEquals("Service schedule loads with knowledge batch 1", report.allClear?.note)
        assertEquals(listOf("Brake fluid", "Tire pressure", "Coolant level"), report.allClear?.generalChecks)
        assertNull(report.draftBanner)
        assertNotNull(report.summary)
        assertEquals("All vehicle systems are within normal limits.", report.summary?.text)
    }

    @Test
    fun `parse a report with unknown extra keys and missing optional keys without crashing`() {
        val jsonStr = """
            {
              "result": "fault_found",
              "extra_unknown_key": "some_value",
              "future_array": [1, 2, {"nested": true}],
              "findings": [
                {
                  "code": "P0171",
                  "title": "System Too Lean (Bank 1)",
                  "severity": "soon",
                  "unknown_nested_obj": {"flag": true}
                }
              ]
            }
        """.trimIndent()

        val report = VisitReport.fromJson(jsonStr)

        assertEquals("fault_found", report.result)
        assertEquals(1, report.findings.size)

        val finding = report.findings[0]
        assertEquals("P0171", finding.code)
        assertEquals("System Too Lean (Bank 1)", finding.title)
        assertEquals("soon", finding.severity)
        assertTrue(finding.codeState.isEmpty())
        assertTrue(finding.safety.isEmpty())
        assertTrue(finding.causes.isEmpty())
        assertNull(finding.sop)
        assertTrue(finding.parts.isEmpty())
        assertNull(finding.note)
        assertNull(finding.rcca)

        assertNull(report.allClear)
        assertTrue(report.manualCheck.isEmpty())
        assertNull(report.draftBanner)
        assertNull(report.timing)
        assertNull(report.summary)
    }
}
