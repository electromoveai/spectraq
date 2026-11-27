package com.spectraq.app.obd.fake

import com.spectraq.app.obd.ObdTransport
import kotlinx.coroutines.delay

/**
 * Realistic ELM327 in-memory simulator providing Maruti XL6 OBD-II telemetry responses.
 * Enables zero-hardware unit testing, regression testing, and interactive Demo Mode.
 */
class FakeAdapter(
    var simulateLatencyMs: Long = 10L,
    initialHasFaults: Boolean = true
) : ObdTransport {

    private var connected = false
    private var lastWrittenCommand = ""
    private var hasFaults = initialHasFaults

    // Dynamic vehicle state
    var dynamicRpm: Double = 1726.0
    var dynamicSpeed: Double = 42.0
    var dynamicCoolant: Double = 96.0
    var dynamicLoad: Double = 34.0
    var dynamicThrottle: Double = 18.0
    var dynamicMap: Double = 48.0
    var dynamicMaf: Double = 15.2
    var dynamicIat: Double = 33.0
    var dynamicAmbient: Double = 28.0
    var dynamicStft: Double = 0.8
    var dynamicLtft: Double = 1.8
    var dynamicTiming: Double = 14.0
    var dynamicFuelLevel: Double = 65.0
    var dynamicVoltage: Double = 14.1
    var dynamicRunTime: Double = 120.0

    override val isConnected: Boolean
        get() = connected

    override suspend fun open() {
        if (simulateLatencyMs > 0) delay(simulateLatencyMs)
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
        if (simulateLatencyMs > 0) delay(simulateLatencyMs)

        val clean = lastWrittenCommand.replace(" ", "").replace("\r", "")

        val response = when {
            clean.startsWith("ATZ") -> "ELM327 v1.5\r"
            clean.startsWith("ATE") || clean.startsWith("ATL") ||
            clean.startsWith("ATS") || clean.startsWith("ATSP") -> "OK\r"

            clean == "0100" -> "41 00 BE 3F B8 11\r" // Supported PIDs

            clean == "0101" -> {
                // Byte A: 0x81 (MIL ON = 1, DTC count = 1) if hasFaults, else 0x00 (MIL OFF, 0 DTCs)
                if (hasFaults) "41 01 81 07 65 04\r" else "41 01 00 07 65 04\r"
            }

            clean == "0104" -> {
                // Engine Load formula: A * 100 / 255 => A = Load * 255 / 100
                val byteA = (dynamicLoad * 255.0 / 100.0).toInt().coerceIn(0, 255)
                val hexA = byteA.toString(16).uppercase().padStart(2, '0')
                "41 04 $hexA\r"
            }

            clean == "0111" -> {
                // Throttle position formula: A * 100 / 255
                val byteA = (dynamicThrottle * 255.0 / 100.0).toInt().coerceIn(0, 255)
                val hexA = byteA.toString(16).uppercase().padStart(2, '0')
                "41 11 $hexA\r"
            }

            clean == "010B" -> {
                // MAP formula: A
                val byteA = dynamicMap.toInt().coerceIn(0, 255)
                val hexA = byteA.toString(16).uppercase().padStart(2, '0')
                "41 0B $hexA\r"
            }

            clean == "0110" -> {
                // MAF formula: ((A * 256) + B) / 100 => raw = MAF * 100
                val raw = (dynamicMaf * 100.0).toInt().coerceIn(0, 65535)
                val byteA = (raw shr 8) and 0xFF
                val byteB = raw and 0xFF
                val hexA = byteA.toString(16).uppercase().padStart(2, '0')
                val hexB = byteB.toString(16).uppercase().padStart(2, '0')
                "41 10 $hexA $hexB\r"
            }

            clean == "010F" -> {
                // IAT formula: A - 40 => A = temp + 40
                val byteA = (dynamicIat.toInt() + 40).coerceIn(0, 255)
                val hexA = byteA.toString(16).uppercase().padStart(2, '0')
                "41 0F $hexA\r"
            }

            clean == "0146" -> {
                // Ambient temp formula: A - 40 => A = temp + 40
                val byteA = (dynamicAmbient.toInt() + 40).coerceIn(0, 255)
                val hexA = byteA.toString(16).uppercase().padStart(2, '0')
                "41 46 $hexA\r"
            }

            clean == "0106" -> {
                // STFT formula: (A - 128) * 100 / 128 => A = (STFT * 128 / 100) + 128
                val byteA = ((dynamicStft * 128.0 / 100.0) + 128.0).toInt().coerceIn(0, 255)
                val hexA = byteA.toString(16).uppercase().padStart(2, '0')
                "41 06 $hexA\r"
            }

            clean == "0107" -> {
                // LTFT formula: (A - 128) * 100 / 128 => A = (LTFT * 128 / 100) + 128
                val byteA = ((dynamicLtft * 128.0 / 100.0) + 128.0).toInt().coerceIn(0, 255)
                val hexA = byteA.toString(16).uppercase().padStart(2, '0')
                "41 07 $hexA\r"
            }

            clean == "010E" -> {
                // Timing advance formula: (A / 2) - 64 => A = (timing + 64) * 2
                val byteA = ((dynamicTiming + 64.0) * 2.0).toInt().coerceIn(0, 255)
                val hexA = byteA.toString(16).uppercase().padStart(2, '0')
                "41 0E $hexA\r"
            }

            clean == "012F" -> {
                // Fuel level formula: A * 100 / 255
                val byteA = (dynamicFuelLevel * 255.0 / 100.0).toInt().coerceIn(0, 255)
                val hexA = byteA.toString(16).uppercase().padStart(2, '0')
                "41 2F $hexA\r"
            }

            clean == "0142" -> {
                // Battery voltage formula: ((A * 256) + B) / 1000 => raw = voltage * 1000
                val raw = (dynamicVoltage * 1000.0).toInt().coerceIn(0, 65535)
                val byteA = (raw shr 8) and 0xFF
                val byteB = raw and 0xFF
                val hexA = byteA.toString(16).uppercase().padStart(2, '0')
                val hexB = byteB.toString(16).uppercase().padStart(2, '0')
                "41 42 $hexA $hexB\r"
            }

            clean == "011F" -> {
                // Run time formula: (A * 256) + B
                val raw = dynamicRunTime.toInt().coerceIn(0, 65535)
                val byteA = (raw shr 8) and 0xFF
                val byteB = raw and 0xFF
                val hexA = byteA.toString(16).uppercase().padStart(2, '0')
                val hexB = byteB.toString(16).uppercase().padStart(2, '0')
                "41 1F $hexA $hexB\r"
            }

            clean == "0105" -> {
                // Coolant temp formula: A - 40 => A = temp + 40
                val byteA = (dynamicCoolant.toInt() + 40).coerceIn(0, 255)
                val hexA = byteA.toString(16).uppercase().padStart(2, '0')
                "41 05 $hexA\r"
            }

            clean == "010C" -> {
                // RPM formula: ((A * 256) + B) / 4 => raw = RPM * 4
                val raw = (dynamicRpm * 4).toInt().coerceIn(0, 65535)
                val byteA = (raw shr 8) and 0xFF
                val byteB = raw and 0xFF
                val hexA = byteA.toString(16).uppercase().padStart(2, '0')
                val hexB = byteB.toString(16).uppercase().padStart(2, '0')
                "41 0C $hexA $hexB\r"
            }

            clean == "010D" -> {
                // Speed formula: A
                val byteA = dynamicSpeed.toInt().coerceIn(0, 255)
                val hexA = byteA.toString(16).uppercase().padStart(2, '0')
                "41 0D $hexA\r"
            }

            clean == "0103" -> {
                // PID 0103: Fuel system status - Byte A: 0x02 (closed_loop)
                "41 03 02 00\r"
            }

            clean == "03" -> {
                // Mode 03 stored DTCs: P0217 Engine Coolant Over Temperature
                // 02 17 -> P0217
                if (hasFaults) {
                    "43 01 02 17 00 00 00\r"
                } else {
                    "43 00 00 00 00 00 00\r"
                }
            }

            clean == "07" -> {
                // Mode 07 pending DTCs: none for overheating scenario
                "47 00\r"
            }

            clean == "0A" -> {
                // Mode 0A permanent DTCs: P0217 for overheating scenario
                if (hasFaults) {
                    "4A 01 02 17 00 00 00\r"
                } else {
                    "4A 00\r"
                }
            }

            clean.startsWith("02") -> {
                // Mode 02 Freeze frame commands: 02PP00
                if (!hasFaults) {
                    if (clean == "020200") "42 02 00 00 00\r" else "NO DATA\r"
                } else {
                    when (clean) {
                        "020200" -> "42 02 00 02 17\r" // DTC P0217
                        "020300" -> "42 03 00 02 00\r" // Fuel system status: closed_loop
                        "020400" -> "42 04 00 5A\r"    // Load: 35.3% (90 * 100 / 255 = 35.29%)
                        "020500" -> "42 05 00 98\r"    // Coolant temp: 112 °C (152 - 40)
                        "020600" -> "42 06 00 82\r"    // STFT: 1.6% ((130 - 128) * 100 / 128 = 1.56%)
                        "020700" -> "42 07 00 84\r"    // LTFT: 3.1% ((132 - 128) * 100 / 128 = 3.125%)
                        "020B00" -> "42 0B 00 21\r"    // MAP: 33 kPa
                        "020C00" -> "42 0C 00 0D 48\r" // RPM: 850 (3400 / 4)
                        "020D00" -> "42 0D 00 00\r"    // Speed: 0 km/h
                        "021000" -> "42 10 00 01 40\r" // MAF: 3.2 g/s (320 / 100)
                        "021100" -> "42 11 00 24\r"    // Throttle position: 14.1% (36 * 100 / 255 = 14.11%)
                        else -> "NO DATA\r"
                    }
                }
            }

            clean == "04" -> {
                // Mode 04: Clear diagnostic trouble codes
                hasFaults = false
                "44\r"
            }

            else -> "NO DATA\r"
        }

        return "$response>"
    }

    /**
     * Resets simulated vehicle DTCs for testing.
     */
    fun injectFault(faultActive: Boolean = true) {
        this.hasFaults = faultActive
    }
}
