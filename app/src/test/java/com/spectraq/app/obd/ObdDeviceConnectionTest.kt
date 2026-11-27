package com.spectraq.app.obd

import com.spectraq.app.obd.fake.FakeAdapter
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdDeviceConnectionTest {

    @Test
    fun `initialize successfully negotiates with adapter`() = runTest {
        val fakeAdapter = FakeAdapter(simulateLatencyMs = 0L)
        val connection = ObdDeviceConnection(fakeAdapter)

        val success = connection.initialize()
        assertTrue(success)
        assertTrue(fakeAdapter.isConnected)
    }

    @Test
    fun `run command dispatches and parses live PIDs correctly`() = runTest {
        val fakeAdapter = FakeAdapter(simulateLatencyMs = 0L)
        val connection = ObdDeviceConnection(fakeAdapter)
        connection.initialize()

        val rpm = connection.run(RPMCommand(), ObdPermissionContext.DRIVE_ACTIVE)
        assertNotNull(rpm)
        assertEquals(1726.0, rpm!!, 0.001)

        val speed = connection.run(SpeedCommand(), ObdPermissionContext.DRIVE_ACTIVE)
        assertNotNull(speed)
        assertEquals(42.0, speed!!, 0.001)

        val coolant = connection.run(CoolantCommand(), ObdPermissionContext.DRIVE_ACTIVE)
        assertNotNull(coolant)
        assertEquals(96.0, coolant!!, 0.001)
    }

    @Test
    fun `clearCodesAndVerify is blocked during DRIVE_ACTIVE context`() = runTest {
        val fakeAdapter = FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = true)
        val connection = ObdDeviceConnection(fakeAdapter)
        connection.initialize()

        var caught: SecurityException? = null
        try {
            connection.clearCodesAndVerify(ObdPermissionContext.DRIVE_ACTIVE)
        } catch (e: SecurityException) {
            caught = e
        }
        assertNotNull("Expected SecurityException to be thrown", caught)
        assertTrue(caught!!.message!!.contains("blocked"))
    }

    @Test
    fun `clearCodesAndVerify is blocked even after work order completion`() = runTest {
        val connection = ObdDeviceConnection(FakeAdapter(simulateLatencyMs = 0L, initialHasFaults = true))
        connection.initialize()
        var caught: SecurityException? = null
        try {
            connection.clearCodesAndVerify(ObdPermissionContext.POST_WORKORDER_DONE)
        } catch (e: SecurityException) {
            caught = e
        }
        assertNotNull(caught)
    }
}
