package com.spectraq.app.ui.dashboard

import com.spectraq.app.location.GpsProvider
import com.spectraq.app.location.GpsReading
import com.spectraq.app.obd.fake.FakeAdapter
import com.spectraq.app.telemetry.OutboxManager
import com.spectraq.app.telemetry.SegmentAggregator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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

/**
 * Requirement DM-3: GPS values sampled via LocationManager become gps.* segment signals.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DM_3_GpsSignalsTest {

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

    class TestGpsProvider(
        var activeReading: GpsReading? = null
    ) : GpsProvider {
        var startCallCount = 0
        var stopCallCount = 0

        override fun getCurrentReading(): GpsReading? = activeReading

        override fun start() {
            startCallCount++
        }

        override fun stop() {
            stopCallCount++
        }
    }

    @Test
    fun `DM-3 GPS values become gps_lat, gps_lon, and gps_speed in 10-second segments`() =
        runTest(testDispatcher) {
            val sessionRoot = tempFolder.newFolder("sessions_dm3")
            val outbox = OutboxManager()
            val fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = false)

            val gpsProvider = TestGpsProvider(
                activeReading = GpsReading(
                    latitude = 12.9716,
                    longitude = 77.5946,
                    speedKmh = 42.5
                )
            )

            val viewModel = LiveTelemetryViewModel(
                fakeAdapter = fakeAdapter,
                outbox = outbox,
                autoStartDemo = false,
                autoFetchJob = false,
                autoSyncOutbox = false,
                liveUpload = true,
                isDriveMode = true,
                gpsProvider = gpsProvider,
                clock = { testScheduler.currentTime }
            )
            viewModel.sessionRoot = sessionRoot

            try {
                viewModel.connectRealAdapter(fakeAdapter, "Fake ELM327")
                testScheduler.advanceTimeBy(500L)
                runCurrent()
                assertEquals("gpsProvider.start() must be called on connect in Drive Mode", 1, gpsProvider.startCallCount)

                // Change GPS reading midway to verify aggregation
                gpsProvider.activeReading = GpsReading(
                    latitude = 12.9720,
                    longitude = 77.5950,
                    speedKmh = 50.0
                )

                // Run for 10 seconds to complete first segment window
                testScheduler.advanceTimeBy(10_000L)
                runCurrent()

                // Verify segment was enqueued
                assertTrue("At least 1 segment must be enqueued in outbox", outbox.segmentEntries.isNotEmpty())
                val firstSegmentPayload = outbox.segmentEntries.first().rawJson
                val payloadObj = JSONObject(firstSegmentPayload)
                val segmentsArray = payloadObj.getJSONArray("segments")
                val seg0 = segmentsArray.getJSONObject(0)
                val signalsObj = seg0.getJSONObject("signals")

                // DM-3 Invariant: signal keys are "gps.lat", "gps.lon", "gps.speed"
                assertTrue("Segment signals must contain gps.lat", signalsObj.has("gps.lat"))
                assertTrue("Segment signals must contain gps.lon", signalsObj.has("gps.lon"))
                assertTrue("Segment signals must contain gps.speed", signalsObj.has("gps.speed"))

                val latStats = signalsObj.getJSONObject("gps.lat")
                assertEquals("gps.lat min", 12.9716, latStats.getDouble("min"), 0.0001)
                assertEquals("gps.lat max", 12.9720, latStats.getDouble("max"), 0.0001)
                assertEquals("gps.lat last", 12.9720, latStats.getDouble("last"), 0.0001)

                val lonStats = signalsObj.getJSONObject("gps.lon")
                assertEquals("gps.lon min", 77.5946, lonStats.getDouble("min"), 0.0001)
                assertEquals("gps.lon max", 77.5950, lonStats.getDouble("max"), 0.0001)

                val speedStats = signalsObj.getJSONObject("gps.speed")
                assertEquals("gps.speed min (km/h)", 42.5, speedStats.getDouble("min"), 0.1)
                assertEquals("gps.speed max (km/h)", 50.0, speedStats.getDouble("max"), 0.1)
                assertEquals("gps.speed last (km/h)", 50.0, speedStats.getDouble("last"), 0.1)

                // Verify session log on disk contains gps readings
                val jobDir = File(sessionRoot, "job-001")
                val sessionDir = jobDir.listFiles()?.first { it.isDirectory }!!
                val logFile = File(sessionDir, "log.jsonl")
                assertTrue("log.jsonl must exist", logFile.exists())

                val lines = logFile.readLines(Charsets.UTF_8).filter { it.isNotBlank() }
                val readings = lines.map { JSONObject(it) }.filter { it.optString("k") == "r" }

                assertTrue("Session log must record gps.lat", readings.any { it.optString("s") == "gps.lat" })
                assertTrue("Session log must record gps.lon", readings.any { it.optString("s") == "gps.lon" })
                assertTrue("Session log must record gps.speed", readings.any { it.optString("s") == "gps.speed" })
            } finally {
                viewModel.disconnect()
                assertTrue("gpsProvider.stop() must be called on disconnect", gpsProvider.stopCallCount >= 1)
                runCurrent()
            }
        }

    @Test
    fun `DM-3 when GPS permission denied or no GPS fix recording continues without GPS signals`() =
        runTest(testDispatcher) {
            val sessionRoot = tempFolder.newFolder("sessions_dm3_nogps")
            val outbox = OutboxManager()
            val fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = false)

            val gpsProvider = TestGpsProvider(activeReading = null) // No fix / permission denied

            val viewModel = LiveTelemetryViewModel(
                fakeAdapter = fakeAdapter,
                outbox = outbox,
                autoStartDemo = false,
                autoFetchJob = false,
                autoSyncOutbox = false,
                liveUpload = true,
                isDriveMode = true,
                gpsProvider = gpsProvider,
                clock = { testScheduler.currentTime }
            )
            viewModel.sessionRoot = sessionRoot

            try {
                viewModel.connectRealAdapter(fakeAdapter, "Fake ELM327")
                testScheduler.advanceTimeBy(10_500L)
                runCurrent()

                assertTrue("Segment should still be flushed without GPS", outbox.segmentEntries.isNotEmpty())
                val payloadObj = JSONObject(outbox.segmentEntries.first().rawJson)
                val signalsObj = payloadObj.getJSONArray("segments").getJSONObject(0).getJSONObject("signals")

                // Absence invariant: missing GPS signals are omitted, NEVER defaulted to 0.0
                assertFalse("gps.lat must be omitted when no fix", signalsObj.has("gps.lat"))
                assertFalse("gps.lon must be omitted when no fix", signalsObj.has("gps.lon"))
                assertFalse("gps.speed must be omitted when no fix", signalsObj.has("gps.speed"))

                // Standard OBD signals are still present
                assertTrue("rpm must be present", signalsObj.has("rpm"))
            } finally {
                viewModel.disconnect()
                runCurrent()
            }
        }

    @Test
    fun `DM-3 when location has no speed gps_speed is omitted while lat and lon are recorded`() =
        runTest(testDispatcher) {
            val sessionRoot = tempFolder.newFolder("sessions_dm3_nospeed")
            val outbox = OutboxManager()
            val fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = false)

            val gpsProvider = TestGpsProvider(
                activeReading = GpsReading(
                    latitude = 28.6139,
                    longitude = 77.2090,
                    speedKmh = null // No speed available
                )
            )

            val viewModel = LiveTelemetryViewModel(
                fakeAdapter = fakeAdapter,
                outbox = outbox,
                autoStartDemo = false,
                autoFetchJob = false,
                autoSyncOutbox = false,
                liveUpload = true,
                isDriveMode = true,
                gpsProvider = gpsProvider,
                clock = { testScheduler.currentTime }
            )
            viewModel.sessionRoot = sessionRoot

            try {
                viewModel.connectRealAdapter(fakeAdapter, "Fake ELM327")
                testScheduler.advanceTimeBy(10_500L)
                runCurrent()

                val payloadObj = JSONObject(outbox.segmentEntries.first().rawJson)
                val signalsObj = payloadObj.getJSONArray("segments").getJSONObject(0).getJSONObject("signals")

                assertTrue("gps.lat must be recorded", signalsObj.has("gps.lat"))
                assertTrue("gps.lon must be recorded", signalsObj.has("gps.lon"))
                assertFalse("gps.speed must be omitted when speed is null", signalsObj.has("gps.speed"))
            } finally {
                viewModel.disconnect()
                runCurrent()
            }
        }
}
