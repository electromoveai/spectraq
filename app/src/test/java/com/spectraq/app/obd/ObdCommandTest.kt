package com.spectraq.app.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdCommandTest {

    @Test
    fun `RPMCommand parses golden 1726 RPM response accurately`() {
        val cmd = RPMCommand()
        val result = cmd.parse("41 0C 1A F8\r>")
        assertNotNull(result)
        assertEquals(1726.0, result!!, 0.001)
    }

    @Test
    fun `RPMCommand handles raw CAN header frame 7E8 correctly`() {
        val cmd = RPMCommand()
        val result = cmd.parse("7E8 04 41 0C 1A F8\r>")
        assertNotNull(result)
        assertEquals(1726.0, result!!, 0.001)
    }

    @Test
    fun `SpeedCommand parses 42 kmh accurately`() {
        val cmd = SpeedCommand()
        val result = cmd.parse("41 0D 2A\r>")
        assertNotNull(result)
        assertEquals(42.0, result!!, 0.001)
    }

    @Test
    fun `CoolantCommand parses 96 degrees Celsius accurately`() {
        val cmd = CoolantCommand()
        val result = cmd.parse("41 05 88\r>")
        assertNotNull(result)
        assertEquals(96.0, result!!, 0.001)
    }

    @Test
    fun `MilCommand parses MIL On and DTC count`() {
        val cmd = MilCommand()
        val result = cmd.parse("41 01 81 07 65 04\r>")
        assertNotNull(result)
        assertTrue(result!!.milOn)
        assertEquals(1, result.dtcCount)
    }

    @Test
    fun `MilCommand parses MIL Off and 0 DTCs`() {
        val cmd = MilCommand()
        val result = cmd.parse("41 01 00 07 65 04\r>")
        assertNotNull(result)
        assertFalse(result!!.milOn)
        assertEquals(0, result.dtcCount)
    }

    @Test
    fun `TroubleCodesCommand decodes P0217 coolant over-temp correctly`() {
        val cmd = TroubleCodesCommand()
        val result = cmd.parse("43 01 02 17 00 00 00\r>")
        assertNotNull(result)
        assertEquals(listOf("P0217"), result)
    }

    @Test
    fun `TroubleCodesCommand decodes multiple DTCs without padding`() {
        val cmd = TroubleCodesCommand()
        // 02 17 -> P0217, 01 05 -> P0105
        val result = cmd.parse("43 02 02 17 01 05 00\r>")
        assertNotNull(result)
        assertEquals(listOf("P0217", "P0105"), result)
    }

    @Test
    fun `TroubleCodesCommand reads the bench golden multi-frame answer with headers`() {
        // Real bench-car answer (golden): P0217 P0301 P0171, ECU 7E9 has none
        val raw = "7E8 10 08 43 03 02 17 03 01\r7E8 21 01 71 00 00 00 00\r7E9 02 43 00\r\r>"
        assertEquals(listOf("P0217", "P0301", "P0171"), TroubleCodesCommand().parse(raw))
    }

    @Test
    fun `TroubleCodesCommand never invents codes from frame padding`() {
        val raw = "7E8 10 08 43 03 02 17 03 01\r7E8 21 01 71 00 00 00 00\r>"
        val codes = TroubleCodesCommand().parse(raw)!!
        assertEquals(3, codes.size)
    }

    @Test
    fun `Absence Invariant preserved - unread or error responses return null never 0`() {
        val rpmCmd = RPMCommand()
        val speedCmd = SpeedCommand()
        val coolantCmd = CoolantCommand()

        assertNull("NO DATA must return null, not 0.0", rpmCmd.parse("NO DATA\r>"))
        assertNull("ERROR must return null, not 0.0", speedCmd.parse("ERROR\r>"))
        assertNull("UNABLE TO CONNECT must return null, not 0.0", coolantCmd.parse("UNABLE TO CONNECT\r>"))
        assertNull("Empty response must return null, not 0.0", rpmCmd.parse(""))
    }

    @Test
    fun `EngineLoadCommand parses calculated engine load accurately`() {
        val cmd = EngineLoadCommand()
        // A = 0x57 (87) -> (87 * 100) / 255 = 34.117%
        val result = cmd.parse("41 04 57\r>")
        assertNotNull(result)
        assertEquals(34.117, result!!, 0.01)
    }

    @Test
    fun `ThrottlePositionCommand parses TPS accurately`() {
        val cmd = ThrottlePositionCommand()
        // A = 0x2E (46) -> (46 * 100) / 255 = 18.039%
        val result = cmd.parse("41 11 2E\r>")
        assertNotNull(result)
        assertEquals(18.039, result!!, 0.01)
    }

    @Test
    fun `IntakeManifoldPressureCommand parses MAP accurately`() {
        val cmd = IntakeManifoldPressureCommand()
        // A = 0x30 (48) -> 48 kPa
        val result = cmd.parse("41 0B 30\r>")
        assertNotNull(result)
        assertEquals(48.0, result!!, 0.001)
    }

    @Test
    fun `MassAirFlowCommand parses MAF rate accurately`() {
        val cmd = MassAirFlowCommand()
        // A = 0x05, B = 0xF0 -> (5 * 256 + 240) / 100 = 1520 / 100 = 15.2 g/s
        val result = cmd.parse("41 10 05 F0\r>")
        assertNotNull(result)
        assertEquals(15.2, result!!, 0.01)
    }

    @Test
    fun `IntakeAirTempCommand parses IAT accurately`() {
        val cmd = IntakeAirTempCommand()
        // A = 0x49 (73) -> 73 - 40 = 33 °C
        val result = cmd.parse("41 0F 49\r>")
        assertNotNull(result)
        assertEquals(33.0, result!!, 0.001)
    }

    @Test
    fun `AmbientAirTempCommand parses ambient temperature accurately`() {
        val cmd = AmbientAirTempCommand()
        // A = 0x44 (68) -> 68 - 40 = 28 °C
        val result = cmd.parse("41 46 44\r>")
        assertNotNull(result)
        assertEquals(28.0, result!!, 0.001)
    }

    @Test
    fun `FuelTrimCommands parse STFT and LTFT accurately`() {
        val stftCmd = ShortTermFuelTrimCommand()
        val ltftCmd = LongTermFuelTrimCommand()
        // STFT: A = 0x81 (129) -> (129 - 128) * 100 / 128 = 0.781%
        val stft = stftCmd.parse("41 06 81\r>")
        assertNotNull(stft)
        assertEquals(0.781, stft!!, 0.01)

        // LTFT: A = 0x82 (130) -> (130 - 128) * 100 / 128 = 1.562%
        val ltft = ltftCmd.parse("41 07 82\r>")
        assertNotNull(ltft)
        assertEquals(1.562, ltft!!, 0.01)
    }

    @Test
    fun `TimingAdvanceCommand parses timing advance accurately`() {
        val cmd = TimingAdvanceCommand()
        // A = 0x9C (156) -> (156 / 2) - 64 = 78 - 64 = 14.0 deg
        val result = cmd.parse("41 0E 9C\r>")
        assertNotNull(result)
        assertEquals(14.0, result!!, 0.001)
    }

    @Test
    fun `FuelLevelCommand parses fuel tank percentage accurately`() {
        val cmd = FuelLevelCommand()
        // A = 0xA6 (166) -> (166 * 100) / 255 = 65.098%
        val result = cmd.parse("41 2F A6\r>")
        assertNotNull(result)
        assertEquals(65.098, result!!, 0.01)
    }

    @Test
    fun `ControlModuleVoltageCommand parses battery voltage accurately`() {
        val cmd = ControlModuleVoltageCommand()
        // A = 0x37, B = 0x14 -> (55 * 256 + 20) / 1000 = 14100 / 1000 = 14.1 V
        val result = cmd.parse("41 42 37 14\r>")
        assertNotNull(result)
        assertEquals(14.1, result!!, 0.01)
    }

    @Test
    fun `EngineRunTimeCommand parses engine run time accurately`() {
        val cmd = EngineRunTimeCommand()
        // A = 0x00, B = 0x78 (120) -> 120.0 seconds
        val result = cmd.parse("41 1F 00 78\r>")
        assertNotNull(result)
        assertEquals(120.0, result!!, 0.001)
    }

    @Test
    fun `PendingCodesCommand decodes P0217 correctly`() {
        val cmd = PendingCodesCommand()
        val result = cmd.parse("47 01 02 17 00 00 00\r>")
        assertNotNull(result)
        assertEquals(listOf("P0217"), result)
    }

    @Test
    fun `PendingCodesCommand parses empty response as empty list`() {
        val cmd = PendingCodesCommand()
        val result = cmd.parse("47 00\r>")
        assertNotNull(result)
        assertTrue(result!!.isEmpty())
    }

    @Test
    fun `PendingCodesCommand handles multi-frame ISO-TP with CAN headers`() {
        val raw = "7E8 10 08 47 03 02 17 03 01\r7E8 21 01 71 00 00 00 00\r7E9 02 47 00\r\r>"
        val result = PendingCodesCommand().parse(raw)
        assertEquals(listOf("P0217", "P0301", "P0171"), result)
    }

    @Test
    fun `PendingCodesCommand returns null on NO DATA and question mark`() {
        val cmd = PendingCodesCommand()
        assertNull(cmd.parse("NO DATA\r>"))
        assertNull(cmd.parse("?\r>"))
        assertNull(cmd.parse("ERROR\r>"))
    }

    @Test
    fun `PermanentCodesCommand decodes P0217 correctly`() {
        val cmd = PermanentCodesCommand()
        val result = cmd.parse("4A 01 02 17 00 00 00\r>")
        assertNotNull(result)
        assertEquals(listOf("P0217"), result)
    }

    @Test
    fun `PermanentCodesCommand parses empty response as empty list`() {
        val cmd = PermanentCodesCommand()
        val result = cmd.parse("4A 00\r>")
        assertNotNull(result)
        assertTrue(result!!.isEmpty())
    }

    @Test
    fun `PermanentCodesCommand handles CAN headers`() {
        val cmd = PermanentCodesCommand()
        val result = cmd.parse("7E8 04 4A 01 02 17\r>")
        assertNotNull(result)
        assertEquals(listOf("P0217"), result)
    }

    @Test
    fun `PermanentCodesCommand returns null on NO DATA and question mark`() {
        val cmd = PermanentCodesCommand()
        assertNull(cmd.parse("NO DATA\r>"))
        assertNull(cmd.parse("?\r>"))
        assertNull(cmd.parse("ERROR\r>"))
    }

    @Test
    fun `FuelSystemStatusCommand decodes all status bytes correctly`() {
        val cmd = FuelSystemStatusCommand()
        assertEquals("open_loop_cold", cmd.parse("41 03 01 00\r>"))
        assertEquals("closed_loop", cmd.parse("41 03 02 00\r>"))
        assertEquals("open_loop_load", cmd.parse("41 03 04 00\r>"))
        assertEquals("open_loop_fault", cmd.parse("41 03 08 00\r>"))
        assertEquals("closed_loop_fault", cmd.parse("41 03 10 00\r>"))
    }

    @Test
    fun `FuelSystemStatusCommand handles CAN header frame`() {
        val cmd = FuelSystemStatusCommand()
        assertEquals("closed_loop", cmd.parse("7E8 04 41 03 02 00\r>"))
    }

    @Test
    fun `FuelSystemStatusCommand returns null for 00 or unsupported status`() {
        val cmd = FuelSystemStatusCommand()
        assertNull(cmd.parse("41 03 00 00\r>"))
        assertNull(cmd.parse("41 03 20 00\r>"))
    }

    @Test
    fun `FuelSystemStatusCommand returns null on NO DATA and question mark`() {
        val cmd = FuelSystemStatusCommand()
        assertNull(cmd.parse("NO DATA\r>"))
        assertNull(cmd.parse("?\r>"))
        assertNull(cmd.parse("ERROR\r>"))
    }

    @Test
    fun `FreezeFrameCommand 020200 decodes DTC correctly`() {
        val cmd = FreezeFrameCommand("02")
        assertEquals("P0217", cmd.parse("42 02 00 02 17\r>"))
        assertEquals("P0217", cmd.parse("7E8 05 42 02 00 02 17\r>"))
        // 00 00 means no freeze frame DTC stored
        assertNull(cmd.parse("42 02 00 00 00\r>"))
    }

    @Test
    fun `FreezeFrameCommand decodes fuel system status 03 correctly`() {
        val cmd = FreezeFrameCommand("03")
        assertEquals("closed_loop", cmd.parse("42 03 00 02 00\r>"))
        assertEquals("closed_loop", cmd.parse("7E8 05 42 03 00 02 00\r>"))
    }

    @Test
    fun `FreezeFrameCommand decodes numeric PIDs correctly`() {
        val loadCmd = FreezeFrameCommand("04")
        val load = loadCmd.parse("42 04 00 5A\r>")
        assertNotNull(load)
        assertEquals(35.294, (load as Double), 0.01)

        val coolantCmd = FreezeFrameCommand("05")
        val coolant = coolantCmd.parse("42 05 00 98\r>")
        assertNotNull(coolant)
        assertEquals(112.0, (coolant as Double), 0.01)

        val stftCmd = FreezeFrameCommand("06")
        val stft = stftCmd.parse("42 06 00 82\r>")
        assertNotNull(stft)
        assertEquals(1.562, (stft as Double), 0.01)

        val ltftCmd = FreezeFrameCommand("07")
        val ltft = ltftCmd.parse("42 07 00 84\r>")
        assertNotNull(ltft)
        assertEquals(3.125, (ltft as Double), 0.01)

        val mapCmd = FreezeFrameCommand("0B")
        val map = mapCmd.parse("42 0B 00 21\r>")
        assertNotNull(map)
        assertEquals(33.0, (map as Double), 0.01)

        val rpmCmd = FreezeFrameCommand("0C")
        val rpm = rpmCmd.parse("42 0C 00 0D 48\r>")
        assertNotNull(rpm)
        assertEquals(850.0, (rpm as Double), 0.01)

        val speedCmd = FreezeFrameCommand("0D")
        val speed = speedCmd.parse("42 0D 00 00\r>")
        assertNotNull(speed)
        assertEquals(0.0, (speed as Double), 0.01)

        val mafCmd = FreezeFrameCommand("10")
        val maf = mafCmd.parse("42 10 00 01 40\r>")
        assertNotNull(maf)
        assertEquals(3.2, (maf as Double), 0.01)

        val tpsCmd = FreezeFrameCommand("11")
        val tps = tpsCmd.parse("42 11 00 24\r>")
        assertNotNull(tps)
        assertEquals(14.117, (tps as Double), 0.01)
    }

    @Test
    fun `FreezeFrameCommand preserves absence rule returning null on NO DATA or question mark`() {
        val cmd = FreezeFrameCommand("05")
        assertNull(cmd.parse("NO DATA\r>"))
        assertNull(cmd.parse("?\r>"))
        assertNull(cmd.parse("ERROR\r>"))
        assertNull(cmd.parse(""))
    }
}
