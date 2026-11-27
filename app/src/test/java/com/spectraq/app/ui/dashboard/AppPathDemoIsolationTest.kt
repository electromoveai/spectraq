package com.spectraq.app.ui.dashboard

import com.spectraq.app.obd.fake.FakeAdapter
import com.spectraq.app.telemetry.OutboxManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class AppPathDemoIsolationTest {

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
    fun `the app-path ViewModel starts with demo off`() = runTest(testDispatcher) {
        // App path uses LiveTelemetryViewModel.Factory
        val viewModel = LiveTelemetryViewModel.Factory.create(LiveTelemetryViewModel::class.java)

        // Demo is OFF
        assertFalse("App-path ViewModel must have demo mode OFF", viewModel.uiState.value.isDemoMode)
        assertEquals(ConnectionStatus.DISCONNECTED, viewModel.uiState.value.connectionStatus)
        assertEquals("Disconnected", viewModel.uiState.value.connectedDeviceName)
        assertNull(viewModel.uiState.value.rpm)
        assertNull(viewModel.uiState.value.speed)

        // Existing tests default (construct without autoStartDemo param) must still have demo ON
        val defaultVm = LiveTelemetryViewModel(
            fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = false),
            autoFetchJob = false,
            autoSyncOutbox = false
        )
        assertTrue("Default constructor must keep autoStartDemo=true for existing tests", defaultVm.uiState.value.isDemoMode)
        testScheduler.advanceTimeBy(1000L)
        runCurrent()
        defaultVm.disconnect()
        runCurrent()
    }

    @Test
    fun `demo writes no session folder`() = runTest(testDispatcher) {
        val root = tempFolder.root
        val outbox = OutboxManager()
        val fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = true)

        val viewModel = LiveTelemetryViewModel(
            fakeAdapter = fakeAdapter,
            outbox = outbox,
            autoStartDemo = true,
            autoFetchJob = false,
            autoSyncOutbox = false
        )
        viewModel.sessionRoot = root

        // Advance virtual time to let demo initialization and polling ticks execute
        testScheduler.advanceTimeBy(1000L)
        runCurrent()

        // Advance time to run demo polling ticks
        testScheduler.advanceTimeBy(10_000L)
        runCurrent()

        // Calling diagnostics actions while in demo must not write any folders
        viewModel.analyseLog()
        runCurrent()

        viewModel.stopDriveAndSyncOutbox()
        runCurrent()

        viewModel.signWorkOrder()
        runCurrent()

        // Demo mode invariants
        assertTrue(viewModel.uiState.value.isDemoMode)

        // Root directory must contain NO files or session folders created by demo
        val rootContents = root.listFiles() ?: emptyArray()
        assertTrue(
            "Demo must never create any session folders on disk, but found: ${rootContents.map { it.name }}",
            rootContents.isEmpty()
        )

        viewModel.disconnect()
        runCurrent()
        val afterDisconnectContents = root.listFiles() ?: emptyArray()
        assertTrue("No files should exist after disconnect", afterDisconnectContents.isEmpty())
    }
}
