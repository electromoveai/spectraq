package com.spectraq.app.session

import com.spectraq.app.network.RemoteJobSummary
import com.spectraq.app.ui.dashboard.formatSessionRowTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SessionDurationAndTitleTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `row title from openJobs and the fallback`() {
        val openJobs = listOf(
            RemoteJobSummary(
                id = "job-001",
                make = "Maruti",
                model = "XL6",
                regNo = "MH12AB1234",
                complaint = "Brake inspection",
                status = "open"
            ),
            RemoteJobSummary(
                id = "job-002",
                make = "Hyundai",
                model = "Creta",
                regNo = "KA05CD5678",
                complaint = "AC repair",
                status = "open"
            )
        )

        // Title from openJobs formatted as "<make> <model> · <regNo>"
        assertEquals("Maruti XL6 · MH12AB1234", formatSessionRowTitle("job-001", openJobs))
        assertEquals("Hyundai Creta · KA05CD5678", formatSessionRowTitle("job-002", openJobs))

        // Fallback when job is not in openJobs: "Car <first 8 chars of job id>"
        assertEquals("Car job-003", formatSessionRowTitle("job-003", openJobs))
        assertEquals("Car job-001", formatSessionRowTitle("job-001", emptyList()))
        assertEquals("Car 12345678", formatSessionRowTitle("1234567890", emptyList()))
        assertEquals("Car abc", formatSessionRowTitle("abc", emptyList()))
    }

    @Test
    fun `duration from the last log line when endedAt is missing`() {
        val root = tempFolder.root
        val jobDir = File(root, "job-001")
        val sessionDir = File(jobDir, "sess-crash")
        sessionDir.mkdirs()

        val startedAt = 10_000L
        val lastTimestamp = 35_500L

        // App was killed, so endedAt is null in meta.json
        File(sessionDir, "meta.json").writeText(
            """{"jobId":"job-001","sessionId":"sess-crash","startedAt":$startedAt,"endedAt":null,"lines":4,"bytes":150,"uploaded":false}""",
            Charsets.UTF_8
        )

        // log.jsonl carries lines with timestamps "t"
        File(sessionDir, "log.jsonl").writeText(
            """
            {"k":"h","started":$startedAt}
            {"t":15000,"k":"r","s":"rpm","v":1800}
            {"t":25000,"k":"r","s":"speed","v":45}
            {"t":$lastTimestamp,"k":"r","s":"throttle","v":20}
            """.trimIndent() + "\n",
            Charsets.UTF_8
        )

        val store = SessionStore(root)
        val sessions = store.list()

        assertEquals(1, sessions.size)
        val session = sessions.first()
        assertEquals("sess-crash", session.sessionId)
        assertEquals(startedAt, session.startedAt)

        // durationS must be (lastTimestamp - startedAt) / 1000 = (35500 - 10000) / 1000 = 25s
        assertEquals(25L, session.durationS)

        // Without signoff.json, status words must be "not sent yet"
        assertEquals("not sent yet", session.uploadStatus)
    }

    @Test
    fun `duration uses endedAt when present in meta json`() {
        val root = tempFolder.root
        val sessionDir = File(File(root, "job-001"), "sess-normal")
        sessionDir.mkdirs()

        val startedAt = 10_000L
        val endedAt = 40_000L

        File(sessionDir, "meta.json").writeText(
            """{"jobId":"job-001","sessionId":"sess-normal","startedAt":$startedAt,"endedAt":$endedAt,"lines":2,"bytes":80,"uploaded":false}""",
            Charsets.UTF_8
        )
        File(sessionDir, "log.jsonl").writeText(
            """
            {"k":"h","started":$startedAt}
            {"t":25000,"k":"r","s":"rpm","v":1800}
            """.trimIndent() + "\n",
            Charsets.UTF_8
        )

        val store = SessionStore(root)
        val sessions = store.list()
        val session = sessions.first()

        // When endedAt is present, uses (endedAt - startedAt) / 1000 = 30s
        assertEquals(30L, session.durationS)
    }

    @Test
    fun `readLastTimestamp handles empty and non-existent files gracefully`() {
        val root = tempFolder.root
        val emptyFile = File(root, "empty.jsonl")
        emptyFile.createNewFile()
        assertNull(SessionStore.readLastTimestamp(emptyFile))

        val nonExistent = File(root, "non_existent.jsonl")
        assertNull(SessionStore.readLastTimestamp(nonExistent))
    }
}
