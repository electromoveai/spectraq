package com.spectraq.app.obd.bluetooth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothScannerManagerTest {

    @Test
    fun `isObdCandidate correctly detects OBD-II adapter brand names`() {
        val obdNames = listOf(
            "Vgate iCar Pro",
            "OBDII",
            "ELM327 v1.5",
            "vLinker FD+",
            "Viecar 4.0",
            "Konnwei KW902",
            "OBDLink MX+",
            "Carista",
            "BAFX Products OBD"
        )

        for (name in obdNames) {
            assertTrue("Expected '$name' to be recognized as OBD candidate", BluetoothScannerManager.isObdCandidate(name))
        }
    }

    @Test
    fun `isObdCandidate rejects non-OBD devices`() {
        val nonObdNames = listOf(
            "AirPods Pro",
            "Samsung QLED TV",
            "Sony WH-1000XM4",
            "Boat Rockerz",
            "JBL Flip 5",
            "Logitech MX Master",
            "Pixel Buds"
        )

        for (name in nonObdNames) {
            assertFalse("Expected '$name' to not be recognized as OBD candidate", BluetoothScannerManager.isObdCandidate(name))
        }
    }
}
