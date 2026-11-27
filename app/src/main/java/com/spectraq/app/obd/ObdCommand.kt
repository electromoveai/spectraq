package com.spectraq.app.obd

/**
 * Encapsulates MIL (Check Engine Light) and stored DTC count.
 */
data class MilStatus(
    val milOn: Boolean,
    val dtcCount: Int
)

/**
 * Base abstraction for an OBD-II command.
 */
abstract class ObdCommand<T>(
    val rawCommand: String,
    val name: String
) {
    /**
     * Parses the raw ASCII ELM327 adapter response into a typed metric.
     * Returns null if response is invalid, empty, or unread (preserves the absence rule).
     */
    abstract fun parse(response: String): T?

    /**
     * Utility to extract hexadecimal bytes from an ELM327 response line.
     * Handles multiline, spaces, headers (e.g. "7E8 04410C1AF8"), and prompts.
     */
    protected fun extractHexBytes(response: String, expectedModeResponse: String, expectedPid: String? = null): List<Int> {
        val clean = response.trim().uppercase()
        if (clean.contains("NO DATA") || clean.contains("ERROR") || clean.contains("UNABLE TO CONNECT") || clean.contains("?")) {
            return emptyList()
        }

        // Clean out whitespace, carriage returns, and prompt characters
        val rawNoSpaces = clean.replace(" ", "").replace("\r", "").replace("\n", "").replace(">", "")

        // Look for the response marker, e.g. "410C" for Mode 01 PID 0C
        val targetMarker = if (expectedPid != null) "$expectedModeResponse$expectedPid" else expectedModeResponse
        val markerIndex = rawNoSpaces.indexOf(targetMarker)
        if (markerIndex == -1) return emptyList()

        val dataString = rawNoSpaces.substring(markerIndex + targetMarker.length)
        val bytes = mutableListOf<Int>()
        var i = 0
        while (i + 1 < dataString.length) {
            val byteStr = dataString.substring(i, i + 2)
            val byteVal = byteStr.toIntOrNull(16) ?: break
            bytes.add(byteVal)
            i += 2
        }
        return bytes
    }
}

/**
 * Raw AT configuration command for ELM327 setup.
 */
class RawAtCommand(cmd: String) : ObdCommand<String>(cmd, "AT Configuration") {
    override fun parse(response: String): String = response.trim().replace("\r", "").replace(">", "")
}

/**
 * PID 010C: Engine Speed (RPM).
 * Formula: ((A * 256) + B) / 4.0
 */
class RPMCommand : ObdCommand<Double>("010C", "Engine Speed") {
    override fun parse(response: String): Double? {
        val bytes = extractHexBytes(response, "41", "0C")
        if (bytes.size < 2) return null
        val a = bytes[0]
        val b = bytes[1]
        return ((a * 256) + b) / 4.0
    }
}

/**
 * PID 010D: Vehicle Speed (km/h).
 * Formula: A
 */
class SpeedCommand : ObdCommand<Double>("010D", "Vehicle Speed") {
    override fun parse(response: String): Double? {
        val bytes = extractHexBytes(response, "41", "0D")
        if (bytes.isEmpty()) return null
        return bytes[0].toDouble()
    }
}

/**
 * PID 0105: Engine Coolant Temperature (°C).
 * Formula: A - 40
 */
class CoolantCommand : ObdCommand<Double>("0105", "Coolant Temperature") {
    override fun parse(response: String): Double? {
        val bytes = extractHexBytes(response, "41", "05")
        if (bytes.isEmpty()) return null
        return (bytes[0] - 40).toDouble()
    }
}

/**
 * PID 0104: Calculated Engine Load (%).
 * Formula: A * 100 / 255
 */
class EngineLoadCommand : ObdCommand<Double>("0104", "Engine Load") {
    override fun parse(response: String): Double? {
        val bytes = extractHexBytes(response, "41", "04")
        if (bytes.isEmpty()) return null
        return (bytes[0] * 100.0) / 255.0
    }
}

/**
 * PID 0111: Throttle Position / TPS (%).
 * Formula: A * 100 / 255
 */
class ThrottlePositionCommand : ObdCommand<Double>("0111", "Throttle Position") {
    override fun parse(response: String): Double? {
        val bytes = extractHexBytes(response, "41", "11")
        if (bytes.isEmpty()) return null
        return (bytes[0] * 100.0) / 255.0
    }
}

/**
 * PID 010B: Intake Manifold Absolute Pressure / MAP (kPa).
 * Formula: A
 */
class IntakeManifoldPressureCommand : ObdCommand<Double>("010B", "Intake Manifold Pressure") {
    override fun parse(response: String): Double? {
        val bytes = extractHexBytes(response, "41", "0B")
        if (bytes.isEmpty()) return null
        return bytes[0].toDouble()
    }
}

/**
 * PID 0110: Mass Air Flow Rate / MAF (g/s).
 * Formula: ((A * 256) + B) / 100
 */
class MassAirFlowCommand : ObdCommand<Double>("0110", "Mass Air Flow") {
    override fun parse(response: String): Double? {
        val bytes = extractHexBytes(response, "41", "10")
        if (bytes.size < 2) return null
        return ((bytes[0] * 256) + bytes[1]) / 100.0
    }
}

/**
 * PID 010F: Intake Air Temperature / IAT (°C).
 * Formula: A - 40
 */
class IntakeAirTempCommand : ObdCommand<Double>("010F", "Intake Air Temp") {
    override fun parse(response: String): Double? {
        val bytes = extractHexBytes(response, "41", "0F")
        if (bytes.isEmpty()) return null
        return (bytes[0] - 40).toDouble()
    }
}

/**
 * PID 0146: Ambient Air Temperature (°C).
 * Formula: A - 40
 */
class AmbientAirTempCommand : ObdCommand<Double>("0146", "Ambient Air Temp") {
    override fun parse(response: String): Double? {
        val bytes = extractHexBytes(response, "41", "46")
        if (bytes.isEmpty()) return null
        return (bytes[0] - 40).toDouble()
    }
}

/**
 * PID 0106: Short Term Fuel Trim - Bank 1 / STFT (%).
 * Formula: (A - 128) * 100 / 128
 */
class ShortTermFuelTrimCommand : ObdCommand<Double>("0106", "Short Term Fuel Trim") {
    override fun parse(response: String): Double? {
        val bytes = extractHexBytes(response, "41", "06")
        if (bytes.isEmpty()) return null
        return ((bytes[0] - 128) * 100.0) / 128.0
    }
}

/**
 * PID 0107: Long Term Fuel Trim - Bank 1 / LTFT (%).
 * Formula: (A - 128) * 100 / 128
 */
class LongTermFuelTrimCommand : ObdCommand<Double>("0107", "Long Term Fuel Trim") {
    override fun parse(response: String): Double? {
        val bytes = extractHexBytes(response, "41", "07")
        if (bytes.isEmpty()) return null
        return ((bytes[0] - 128) * 100.0) / 128.0
    }
}

/**
 * PID 010E: Ignition Timing Advance (° before TDC).
 * Formula: (A / 2) - 64
 */
class TimingAdvanceCommand : ObdCommand<Double>("010E", "Timing Advance") {
    override fun parse(response: String): Double? {
        val bytes = extractHexBytes(response, "41", "0E")
        if (bytes.isEmpty()) return null
        return (bytes[0] / 2.0) - 64.0
    }
}

/**
 * PID 012F: Fuel Tank Level Input (%).
 * Formula: A * 100 / 255
 */
class FuelLevelCommand : ObdCommand<Double>("012F", "Fuel Level") {
    override fun parse(response: String): Double? {
        val bytes = extractHexBytes(response, "41", "2F")
        if (bytes.isEmpty()) return null
        return (bytes[0] * 100.0) / 255.0
    }
}

/**
 * PID 0142: Control Module / Battery Voltage (V).
 * Formula: ((A * 256) + B) / 1000
 */
class ControlModuleVoltageCommand : ObdCommand<Double>("0142", "Battery Voltage") {
    override fun parse(response: String): Double? {
        val bytes = extractHexBytes(response, "41", "42")
        if (bytes.size < 2) return null
        return ((bytes[0] * 256) + bytes[1]) / 1000.0
    }
}

/**
 * PID 011F: Run Time Since Engine Start (seconds).
 * Formula: (A * 256) + B
 */
class EngineRunTimeCommand : ObdCommand<Double>("011F", "Engine Run Time") {
    override fun parse(response: String): Double? {
        val bytes = extractHexBytes(response, "41", "1F")
        if (bytes.size < 2) return null
        return ((bytes[0] * 256) + bytes[1]).toDouble()
    }
}

/**
 * PID 0101: Monitor status since DTCs cleared (MIL & DTC count).
 * MIL On: bit 7 of byte A
 * DTC Count: byte A & 0x7F
 */
class MilCommand : ObdCommand<MilStatus>("0101", "MIL Status") {
    override fun parse(response: String): MilStatus? {
        val bytes = extractHexBytes(response, "41", "01")
        if (bytes.isEmpty()) return null
        val a = bytes[0]
        return MilStatus(
            milOn = (a and 0x80) != 0,
            dtcCount = a and 0x7F
        )
    }
}

/**
 * Shared decoder for OBD-II Diagnostic Trouble Codes across Mode 03, Mode 07, Mode 0A, and Mode 02.
 */
object DtcDecoder {
    /** One byte list per ECU. Lines that are not ISO-TP framed are passed through whole. */
    fun framedPayloads(upper: String): List<List<Int>> {
        val byEcu = LinkedHashMap<String, MutableList<Int>>()
        val expected = HashMap<String, Int>()
        for (rawLine in upper.split('\r', '\n')) {
            var s = rawLine.replace(" ", "").replace(">", "")
            if (s.isEmpty() || !s.all { it in "0123456789ABCDEF" }) continue
            var ecu = ""
            if (s.length % 2 == 1 && s.length >= 3) { ecu = s.take(3); s = s.drop(3) }
            val bytes = s.chunked(2).mapNotNull { it.toIntOrNull(16) }
            if (bytes.isEmpty()) continue
            val buf = byEcu.getOrPut(ecu) { mutableListOf() }
            when (bytes[0] shr 4) {
                0 -> buf.addAll(bytes.drop(1).take(bytes[0] and 0x0F))
                1 -> if (bytes.size >= 2) {
                    expected[ecu] = ((bytes[0] and 0x0F) shl 8) or bytes[1]
                    buf.addAll(bytes.drop(2))
                }
                2 -> buf.addAll(bytes.drop(1))
                else -> buf.addAll(bytes)
            }
        }
        return byEcu.map { (ecu, buf) -> expected[ecu]?.let { buf.take(it) } ?: buf }
    }

    fun decodeDtcBytes(b1: Int, b2: Int): String? {
        if (b1 == 0 && b2 == 0) return null
        val prefix = when ((b1 and 0xC0) shr 6) { 0 -> "P"; 1 -> "C"; 2 -> "B"; else -> "U" }
        val d2 = (b1 and 0x30) shr 4
        return "$prefix$d2${(b1 and 0x0F).toString(16).uppercase()}${((b2 and 0xF0) shr 4).toString(16).uppercase()}${(b2 and 0x0F).toString(16).uppercase()}"
    }

    fun decodePairs(afterMode: List<Int>): List<String> {
        val hasCount = afterMode.isNotEmpty() &&
            (afterMode.size % 2 == 1 || (afterMode[0] > 0 && afterMode[0] <= (afterMode.size - 1) / 2))
        val data = if (hasCount) afterMode.drop(1) else afterMode
        val out = mutableListOf<String>()
        var i = 0
        while (i + 1 < data.size) {
            val code = decodeDtcBytes(data[i], data[i + 1])
            if (code != null) out.add(code)
            i += 2
        }
        return out
    }

    fun parseDtcResponse(response: String, modeByte: Int): List<String>? {
        val upper = response.trim().uppercase()
        if (upper.contains("NO DATA") || upper.contains("?") || upper.contains("ERROR") || upper.contains("UNABLE TO CONNECT")) {
            return null
        }
        val payloads = framedPayloads(upper)
        val codes = LinkedHashSet<String>()
        var foundMode = false
        for (payload in payloads) {
            val at = payload.indexOf(modeByte)
            if (at == -1) continue
            foundMode = true
            codes.addAll(decodePairs(payload.drop(at + 1)))
        }
        return if (foundMode) codes.toList() else null
    }
}

/**
 * Mode 03: Request Stored Diagnostic Trouble Codes.
 * Accepts single-line answers ("43 01 02 17") and ISO-TP framed answers from one or more ECUs
 * ("7E8 10 08 43 03 02 17 03 / 7E8 21 01 71 00 00 00 00"). Frames are joined per ECU, padding is
 * cut by the declared length, and the code list of every ECU is merged without repeats.
 */
class TroubleCodesCommand : ObdCommand<List<String>>("03", "Diagnostic Trouble Codes") {
    override fun parse(response: String): List<String>? {
        val upper = response.trim().uppercase()
        if (upper.contains("NO DATA") || upper.contains("ERROR") || upper.contains("UNABLE TO CONNECT")) return emptyList()

        val codes = LinkedHashSet<String>()
        for (payload in DtcDecoder.framedPayloads(upper)) {
            val at = payload.indexOf(0x43)
            if (at == -1) continue
            codes.addAll(DtcDecoder.decodePairs(payload.drop(at + 1)))
        }
        return codes.toList()
    }
}

/**
 * Mode 07: Request Pending Diagnostic Trouble Codes.
 * Response "47 ...": Uses the same code encoding as Mode 03 ("43 ...").
 * Absence rule: returns null if car responds with NO DATA, ?, or error.
 */
class PendingCodesCommand : ObdCommand<List<String>>("07", "Pending Diagnostic Trouble Codes") {
    override fun parse(response: String): List<String>? = DtcDecoder.parseDtcResponse(response, 0x47)
}

/**
 * Mode 0A: Request Permanent Diagnostic Trouble Codes.
 * Response "4A ...": Uses the same code encoding as Mode 03 ("43 ...").
 * Absence rule: returns null if car responds with NO DATA, ?, or error.
 */
class PermanentCodesCommand : ObdCommand<List<String>>("0A", "Permanent Diagnostic Trouble Codes") {
    override fun parse(response: String): List<String>? = DtcDecoder.parseDtcResponse(response, 0x4A)
}

/**
 * Mode 01 PID 03: Fuel System Status.
 * Response "41 03 A B".
 * Byte A (system 1):
 *   0x01 -> "open_loop_cold"
 *   0x02 -> "closed_loop"
 *   0x04 -> "open_loop_load"
 *   0x08 -> "open_loop_fault"
 *   0x10 -> "closed_loop_fault"
 *   0x00 or other -> null
 */
class FuelSystemStatusCommand : ObdCommand<String>("0103", "Fuel System Status") {
    override fun parse(response: String): String? {
        val bytes = extractHexBytes(response, "41", "03")
        if (bytes.isEmpty()) return null
        return decodeFuelSystemStatusByte(bytes[0])
    }

    companion object {
        fun decodeFuelSystemStatusByte(byteA: Int): String? {
            return when (byteA) {
                0x01 -> "open_loop_cold"
                0x02 -> "closed_loop"
                0x04 -> "open_loop_load"
                0x08 -> "open_loop_fault"
                0x10 -> "closed_loop_fault"
                else -> null
            }
        }
    }
}

/**
 * Mode 02 PID PP frame 00: Freeze Frame value.
 * Request "02PP00", Response "42 PP 00 <data>".
 * Data bytes decode exactly like Mode 01 PID PP ("41 PP <data>").
 * PID 02: DTC that stored the freeze frame ("42 02 00 X Y", 0000 = no freeze frame).
 */
class FreezeFrameCommand(val pid: String) : ObdCommand<Any?>("02${pid.trim().uppercase()}00", "Freeze Frame $pid") {
    val cleanPid = pid.trim().uppercase()

    override fun parse(response: String): Any? {
        val upper = response.trim().uppercase()
        if (upper.contains("NO DATA") || upper.contains("?") || upper.contains("ERROR") || upper.contains("UNABLE TO CONNECT")) {
            return null
        }
        val bytes = extractHexBytes(response, "42", "${cleanPid}00")
        if (bytes.isEmpty()) return null

        return when (cleanPid) {
            "02" -> {
                if (bytes.size < 2) return null
                if (bytes[0] == 0 && bytes[1] == 0) return null
                DtcDecoder.decodeDtcBytes(bytes[0], bytes[1])
            }
            "03" -> FuelSystemStatusCommand.decodeFuelSystemStatusByte(bytes[0])
            "04" -> (bytes[0] * 100.0) / 255.0
            "05" -> (bytes[0] - 40).toDouble()
            "06" -> ((bytes[0] - 128) * 100.0) / 128.0
            "07" -> ((bytes[0] - 128) * 100.0) / 128.0
            "0B" -> bytes[0].toDouble()
            "0C" -> {
                if (bytes.size < 2) return null
                ((bytes[0] * 256) + bytes[1]) / 4.0
            }
            "0D" -> bytes[0].toDouble()
            "10" -> {
                if (bytes.size < 2) return null
                ((bytes[0] * 256) + bytes[1]) / 100.0
            }
            "11" -> (bytes[0] * 100.0) / 255.0
            else -> null
        }
    }
}
