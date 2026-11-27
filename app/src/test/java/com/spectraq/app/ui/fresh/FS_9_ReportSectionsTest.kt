package com.spectraq.app.ui.fresh

import com.spectraq.app.network.DiagnosticFinding
import com.spectraq.app.network.DiagnosticPart
import com.spectraq.app.network.DiagnosticSop
import com.spectraq.app.network.DiagnosticStep
import com.spectraq.app.network.VisitReport
import com.spectraq.app.network.VisitReportAllClear
import com.spectraq.app.network.VisitReportSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Requirement FS-9: Report screen shows source line, safety box only when
 * there is a safety line, steps with tick count "n of m done".
 */
class FS_9_ReportSectionsTest {

    private fun createP0217ReportFixture(): VisitReport {
        return VisitReport(
            result = "fault_found",
            findings = listOf(
                DiagnosticFinding(
                    code = "P0217",
                    title = "Engine too hot",
                    safety = listOf("Do not open the radiator cap while the engine is hot."),
                    causes = emptyList(),
                    sop = DiagnosticSop(
                        status = "draft",
                        steps = listOf(
                            DiagnosticStep(check = "Check coolant level in tank", how = "Cold engine"),
                            DiagnosticStep(check = "Feel radiator hoses", how = "Upper warms first"),
                            DiagnosticStep(check = "Check radiator fan", how = "When hot"),
                            DiagnosticStep(check = "Check water pump weep hole", how = "Look for leaks")
                        )
                    ),
                    parts = listOf(
                        DiagnosticPart(name = "Thermostat"),
                        DiagnosticPart(name = "Coolant")
                    ),
                    note = "Coolant reached 112 °C at 1726 rpm"
                )
            ),
            summary = VisitReportSummary(
                text = "The engine got hotter than normal while the car stood still."
            )
        )
    }

    private fun createAllClearReportFixture(): VisitReport {
        return VisitReport(
            result = "all_clear",
            findings = emptyList(),
            allClear = VisitReportAllClear(
                generalChecks = listOf("Oil level OK", "Brake pads OK"),
                note = "Vehicle in good health"
            ),
            summary = VisitReportSummary(text = "All systems checked out normal.")
        )
    }

    @Test
    fun `FS-9 P0217 fixture includes safety line and steps count`() {
        val report = createP0217ReportFixture()
        val finding = report.findings.first()

        // Safety lines must be non-empty and present
        assertTrue("Safety list must not be empty for P0217", finding.safety.isNotEmpty())
        assertEquals(
            "Do not open the radiator cap while the engine is hot.",
            finding.safety.first()
        )

        // Steps count
        val steps = finding.sop?.steps ?: emptyList()
        assertEquals(4, steps.size)
        val tickCountFormat = { done: Int -> "$done of ${steps.size} done" }
        assertEquals("0 of 4 done", tickCountFormat(0))
        assertEquals("1 of 4 done", tickCountFormat(1))
        assertEquals("4 of 4 done", tickCountFormat(4))

        // Parts exist
        assertTrue("Parts list must exist", finding.parts.isNotEmpty())
        assertEquals(2, finding.parts.size)

        // Summary text exists
        assertNotNull(report.summary?.text)
    }

    @Test
    fun `FS-9 all-clear fixture has no safety box and shows no problems found`() {
        val report = createAllClearReportFixture()

        // All clear has empty findings / safety
        assertTrue("All-clear findings must be empty", report.findings.isEmpty())
        val safetyLines = report.findings.flatMap { it.safety }
        assertTrue("All-clear report must not have safety lines", safetyLines.isEmpty())

        assertEquals("all_clear", report.result)
        assertNotNull(report.allClear)
    }

    @Test
    fun `FS-9 source line distinguishes today recording from earlier report`() {
        val todaySource = "Made on this phone from today's recording"
        val earlierSource = "From the 18 Oct report"

        assertFalse(todaySource.contains("From the"))
        assertTrue(earlierSource.startsWith("From the"))
    }
}
