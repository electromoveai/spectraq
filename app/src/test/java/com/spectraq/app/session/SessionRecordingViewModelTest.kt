package com.spectraq.app.session

import com.spectraq.app.obd.ObdTransport
import com.spectraq.app.telemetry.OutboxManager
import com.spectraq.app.ui.dashboard.ConnectionStatus
import com.spectraq.app.ui.dashboard.LiveTelemetryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class SessionRecordingViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testDemoModeWritesNothing() = runTest {
        val root = tempFolder.root
        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = true,
            autoFetchJob = false,
            autoSyncOutbox = false
        )
        viewModel.sessionRoot = root

        testScheduler.advanceTimeBy(3000L)

        // Demo mode is active
        assertTrue(viewModel.uiState.value.isDemoMode)

        // Session directory in root should contain no session files
        val files = root.listFiles() ?: emptyArray()
        assertEquals(0, files.size)

        viewModel.disconnect()
        assertEquals(0, viewModel.uiState.value.sessions.size)
    }

    @Test
    fun testTier2ValuesAppearOncePer5TicksNotEveryTick() = runTest {
        val root = tempFolder.root
        var fakeClockTime = 100_000L
        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = false,
            clock = { fakeClockTime }
        )
        viewModel.sessionRoot = root

        val transport = BenchCarTransport()
        viewModel.connectRealAdapter(
            transport = transport,
            deviceName = "Bench OBD-II",
            deviceAddress = "AA:BB:CC:DD:EE:FF",
            recordingId = "test-session-tier2"
        )

        testScheduler.advanceTimeBy(50L) // connect & initialize and run tick 1 immediately
        assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)

        // Advance 9 delays of 200ms = runs ticks 2 to 10 (total 10 ticks)
        for (i in 1..9) {
            fakeClockTime += 200L
            testScheduler.advanceTimeBy(200L)
        }

        fakeClockTime += 500L
        viewModel.disconnect()
        testScheduler.advanceTimeBy(100L)

        val sessionDir = File(File(root, viewModel.uiState.value.activeJobId), "test-session-tier2")
        val logFile = File(sessionDir, "log.jsonl")
        assertTrue(logFile.exists())

        val lines = logFile.readLines()
        val readingLines = lines.mapNotNull {
            try {
                val obj = JSONObject(it)
                if (obj.optString("k") == "r") obj else null
            } catch (_: Exception) {
                null
            }
        }

        val rpmCount = readingLines.count { it.getString("s") == "rpm" }
        val speedCount = readingLines.count { it.getString("s") == "speed" }
        val loadCount = readingLines.count { it.getString("s") == "load" }
        val coolantCount = readingLines.count { it.getString("s") == "coolant" }

        // Tier 1 (RPM, Speed) recorded every tick = 10 times
        assertEquals(10, rpmCount)
        assertEquals(10, speedCount)

        // Tier 2 (Load, Coolant) recorded only on step % 5 == 1 (step 1 and step 6) = 2 times
        assertEquals(2, loadCount)
        assertEquals(2, coolantCount)
    }

    @Test
    fun testRealCarWritesConnectReadingsCodesSnapshotAndDisconnect() = runTest {
        val root = tempFolder.root
        var fakeClockTime = 500_000L
        val outbox = OutboxManager()
        val viewModel = LiveTelemetryViewModel(
            outbox = outbox,
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = false,
            clock = { fakeClockTime }
        )
        viewModel.sessionRoot = root

        val transport = BenchCarTransport()
        viewModel.connectRealAdapter(
            transport = transport,
            deviceName = "Bench OBD-II",
            deviceAddress = "00:11:22:33:44:55",
            recordingId = "rec-real-001"
        )

        testScheduler.advanceTimeBy(50L) // connect & initialize
        assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)

        // Advance past step 1 (which reads tier 1, tier 2, tier 3 + codes + triggers snapshot)
        fakeClockTime += 250L
        testScheduler.advanceTimeBy(250L)

        fakeClockTime += 1000L
        viewModel.disconnect()
        testScheduler.advanceTimeBy(100L)

        val sessionDir = File(File(root, "job-001"), "rec-real-001")
        val logFile = File(sessionDir, "log.jsonl")
        val metaFile = File(sessionDir, "meta.json")
        assertTrue(logFile.exists())
        assertTrue(metaFile.exists())

        val lines = logFile.readLines()
        val parsedLines = lines.map { JSONObject(it) }

        // 1. Header
        val header = parsedLines.first { it.optString("k") == "h" }
        assertEquals(1, header.getInt("v"))
        assertEquals("job-001", header.getString("job"))
        assertEquals("rec-real-001", header.getString("session"))
        assertEquals("Bench OBD-II", header.getString("device"))

        // 2. Events: connect, codes, snapshot, disconnect
        val events = parsedLines.filter { it.optString("k") == "e" }
        val eventTypes = events.map { it.getString("e") }

        assertTrue("Expected 'connect' event", eventTypes.contains("connect"))
        val connectEvent = events.first { it.getString("e") == "connect" }
        val connectData = connectEvent.getJSONObject("d")
        assertEquals("Bench OBD-II", connectData.getString("name"))
        assertEquals("00:11:22:33:44:55", connectData.getString("address"))

        assertTrue("Expected 'codes' event", eventTypes.contains("codes"))
        val codesEvent = events.first { it.getString("e") == "codes" }
        val codesArr = codesEvent.getJSONObject("d").getJSONArray("codes")
        assertEquals("P0301", codesArr.getString(0))

        assertTrue("Expected 'snapshot' event", eventTypes.contains("snapshot"))
        val snapshotEvent = events.first { it.getString("e") == "snapshot" }
        val snapshotData = snapshotEvent.getJSONObject("d")
        assertEquals("rec-real-001", snapshotData.getString("recording_id"))
        assertTrue(snapshotData.getBoolean("mil_on"))

        assertTrue("Expected 'disconnect' event", eventTypes.contains("disconnect"))

        // 3. Readings
        val readings = parsedLines.filter { it.optString("k") == "r" }
        assertTrue(readings.isNotEmpty())
        val signals = readings.map { it.getString("s") }.toSet()
        assertTrue(signals.contains("rpm"))
        assertTrue(signals.contains("speed"))
        assertTrue(signals.contains("throttle"))
        assertTrue(signals.contains("load"))
        assertTrue(signals.contains("coolant"))

        // 4. Meta JSON
        val meta = SessionMeta.fromJson(metaFile.readText())
        assertEquals("job-001", meta.jobId)
        assertEquals("rec-real-001", meta.sessionId)
        assertNotNull(meta.endedAt)
        assertTrue(meta.lines > 0)
        assertTrue(meta.bytes > 0)
        assertFalse(meta.uploaded)

        // 5. Exposed in uiState
        val sessionsInUi = viewModel.uiState.value.sessions
        assertEquals(1, sessionsInUi.size)
        assertEquals("job-001", sessionsInUi[0].jobId)
        assertEquals("rec-real-001", sessionsInUi[0].sessionId)
        assertFalse(sessionsInUi[0].uploaded)
    }
}

/**
 * In-memory simulator representing a physical bench vehicle with DTC P0301.
 */
private class BenchCarTransport : ObdTransport {
    private var connected = false
    private var lastWrittenCommand = ""

    override val isConnected: Boolean get() = connected

    override suspend fun open() {
        connected = true
    }

    override suspend fun close() {
        connected = false
    }

    override suspend fun write(data: String) {
        lastWrittenCommand = data.trim().uppercase()
    }

    override suspend fun readUntilPrompt(timeoutMs: Long): String {
        if (!connected) return "UNABLE TO CONNECT\r>"
        val clean = lastWrittenCommand.replace(" ", "").replace("\r", "")
        val response = when {
            clean.startsWith("ATZ") -> "ELM327 v1.5\r"
            clean.startsWith("ATE") || clean.startsWith("ATL") ||
            clean.startsWith("ATH") || clean.startsWith("ATSP") -> "OK\r"
            clean == "010C" -> "41 0C 0F A0\r" // 1000 RPM
            clean == "010D" -> "41 0D 32\r"    // 50 km/h
            clean == "0111" -> "41 11 20\r"    // 12.5% throttle
            clean == "0104" -> "41 04 40\r"    // 25.1% engine load
            clean == "0105" -> "41 05 5A\r"    // 50 °C coolant
            clean == "010B" -> "41 0B 3C\r"    // 60 kPa MAP
            clean == "0110" -> "41 10 03 52\r" // 8.5 g/s MAF
            clean == "010E" -> "41 0E 80\r"
            clean == "010F" -> "41 0F 46\r"
            clean == "0146" -> "41 46 44\r"
            clean == "0106" -> "41 06 80\r"
            clean == "0107" -> "41 07 80\r"
            clean == "012F" -> "41 2F 80\r"
            clean == "0142" -> "41 42 34 56\r"
            clean == "011F" -> "41 1F 00 64\r"
            clean == "0101" -> "41 01 81 07 65 04\r" // MIL ON
            clean == "03" -> "43 01 03 01\r"        // Stored DTC: P0301 (bench car)
            clean == "07" -> "47 00\r"              // No pending codes
            clean == "0A" -> "4A 00\r"              // No permanent codes
            clean == "0103" -> "41 03 01 00\r"      // open_loop
            clean.startsWith("02") -> {
                when (clean) {
                    "020200" -> "42 02 00 03 01\r" // DTC P0301
                    "020300" -> "42 03 00 01 00\r" // open_loop
                    "020400" -> "42 04 00 40\r"    // Load: 25.1%
                    "020500" -> "42 05 00 5A\r"    // Coolant: 50 °C
                    "020600" -> "42 06 00 80\r"    // STFT: 0.0%
                    "020700" -> "42 07 00 80\r"    // LTFT: 0.0%
                    "020B00" -> "42 0B 00 3C\r"    // MAP: 60 kPa
                    "020C00" -> "42 0C 00 0F A0\r" // RPM: 1000
                    "020D00" -> "42 0D 00 32\r"    // Speed: 50 km/h
                    "021000" -> "42 10 00 03 52\r" // MAF: 8.5 g/s
                    "021100" -> "42 11 00 20\r"    // Throttle: 12.5%
                    else -> "NO DATA\r"
                }
            }
            else -> "NO DATA\r"
        }
        return "$response>"
    }
}
