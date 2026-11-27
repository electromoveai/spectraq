package com.spectraq.app.ui.dashboard

import com.spectraq.app.obd.ObdTransport
import com.spectraq.app.obd.bluetooth.FakeRecentAdapterStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LiveTelemetryRecentAdapterTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class MockSuccessTransport : ObdTransport {
        private var connected = false
        override val isConnected: Boolean get() = connected
        override suspend fun open() { connected = true }
        override suspend fun close() { connected = false }
        override suspend fun write(data: String) {}
        override suspend fun readUntilPrompt(timeoutMs: Long): String = "OK\r>"
    }

    private class MockFailingTransport : ObdTransport {
        override val isConnected: Boolean get() = false
        override suspend fun open() { throw RuntimeException("Connection refused") }
        override suspend fun close() {}
        override suspend fun write(data: String) {}
        override suspend fun readUntilPrompt(timeoutMs: Long): String = "UNABLE TO CONNECT\r>"
    }

    @Test
    fun `recent store ignores demo mode`() = runTest {
        val fakeStore = FakeRecentAdapterStore()
        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = true,
            autoFetchJob = false,
            autoSyncOutbox = false,
            recentStore = fakeStore
        )

        testScheduler.advanceTimeBy(1000L)

        // Demo mode is active
        assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)
        assertEquals(true, viewModel.uiState.value.isDemoMode)
        assertNull(viewModel.uiState.value.connectedDeviceAddress)

        // Store must be empty (demo is never written)
        assertEquals(0, fakeStore.getRecentAdapters().size)

        // Call connectDemo explicitly
        viewModel.connectDemo()
        testScheduler.advanceTimeBy(1000L)
        assertEquals(0, fakeStore.getRecentAdapters().size)
        assertNull(viewModel.uiState.value.connectedDeviceAddress)

        viewModel.disconnect()
    }

    @Test
    fun `recent store is not written for failed connection`() = runTest {
        val fakeStore = FakeRecentAdapterStore()
        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = false,
            recentStore = fakeStore
        )

        val failingTransport = MockFailingTransport()
        viewModel.connectRealAdapter(
            transport = failingTransport,
            deviceName = "Bad Scanner",
            deviceAddress = "00:FAIL:00:00"
        )
        testScheduler.advanceTimeBy(1000L)

        assertEquals(ConnectionStatus.DISCONNECTED, viewModel.uiState.value.connectionStatus)
        assertNull(viewModel.uiState.value.connectedDeviceAddress)
        assertEquals(0, fakeStore.getRecentAdapters().size)

        viewModel.disconnect()
    }

    @Test
    fun `recent store writes only after real connection reaches CONNECTED`() = runTest {
        val fakeStore = FakeRecentAdapterStore()
        val testTime = 1728871800000L
        val viewModel = LiveTelemetryViewModel(
            autoStartDemo = false,
            autoFetchJob = false,
            autoSyncOutbox = false,
            clock = { testTime },
            recentStore = fakeStore
        )

        val successTransport = MockSuccessTransport()
        viewModel.connectRealAdapter(
            transport = successTransport,
            deviceName = "MODAXE OBDII",
            deviceAddress = "AA:BB:CC:DD:EE:99"
        )

        // Before advancing time, status is CONNECTING
        assertEquals(ConnectionStatus.CONNECTING, viewModel.uiState.value.connectionStatus)
        assertEquals("AA:BB:CC:DD:EE:99", viewModel.uiState.value.connectedDeviceAddress)
        assertEquals(0, fakeStore.getRecentAdapters().size)

        // Advance virtual time to complete initialize
        testScheduler.advanceTimeBy(500L)

        assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)
        assertEquals(false, viewModel.uiState.value.isDemoMode)
        assertEquals("AA:BB:CC:DD:EE:99", viewModel.uiState.value.connectedDeviceAddress)

        // Store now contains the connected adapter
        val recents = fakeStore.getRecentAdapters()
        assertEquals(1, recents.size)
        assertEquals("AA:BB:CC:DD:EE:99", recents[0].address)
        assertEquals("MODAXE OBDII", recents[0].name)
        assertEquals(testTime, recents[0].lastConnectedAtMs)

        // Disconnecting clears connectedDeviceAddress but preserves store
        viewModel.disconnect()
        assertNull(viewModel.uiState.value.connectedDeviceAddress)
        assertEquals(1, fakeStore.getRecentAdapters().size)
    }
}
