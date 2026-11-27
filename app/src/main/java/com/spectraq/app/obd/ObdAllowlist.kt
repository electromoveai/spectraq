package com.spectraq.app.obd

/**
 * Contextual operational state for OBD-II command gatekeeping.
 */
enum class ObdPermissionContext {
    /**
     * Active diagnostic drive or live telemetry stream.
     * Mode 04 (Clear DTCs) is strictly forbidden to preserve freeze-frame data.
     */
    DRIVE_ACTIVE,

    /**
     * Post-repair state where session is stopped, outbox is synced to cloud,
     * and work order is signed off. Mode 04 is unlocked.
     */
    POST_WORKORDER_DONE
}

/**
 * Thrown when an OBD command violates fail-closed safety invariants.
 */
class SecurityException(message: String) : RuntimeException(message)

/**
 * Fail-closed security allowlist gate protecting vehicle ECUs from unauthorized writes
 * or premature clearing of Diagnostic Trouble Codes.
 */
object ObdAllowlist {
    /**
     * Read-only commands permitted during active driving sessions.
     */
    private val READ_ONLY_COMMANDS = setOf(
        "0100", // Supported PIDs 01-20
        "0101", // MIL status + DTC count
        "0103", // Fuel system status
        "0104", // Calculated Engine Load
        "0105", // Engine coolant temperature
        "0106", // Short Term Fuel Trim - Bank 1
        "0107", // Long Term Fuel Trim - Bank 1
        "010B", // Intake Manifold Absolute Pressure (MAP)
        "010C", // Engine speed / RPM
        "010D", // Vehicle speed
        "010E", // Timing Advance
        "010F", // Intake Air Temperature (IAT)
        "0110", // Mass Air Flow (MAF)
        "0111", // Throttle Position (TPS)
        "011F", // Run Time Since Engine Start
        "012F", // Fuel Tank Level
        "0142", // Control Module / Battery Voltage
        "0146", // Ambient Air Temperature
        "020200", // Freeze frame DTC
        "020300", // Freeze frame Fuel system status
        "020400", // Freeze frame Calculated Engine Load
        "020500", // Freeze frame Engine coolant temperature
        "020600", // Freeze frame Short Term Fuel Trim
        "020700", // Freeze frame Long Term Fuel Trim
        "020B00", // Freeze frame Intake Manifold Pressure
        "020C00", // Freeze frame Engine speed / RPM
        "020D00", // Freeze frame Vehicle speed
        "021000", // Freeze frame Mass Air Flow
        "021100", // Freeze frame Throttle Position
        "03",   // Read stored diagnostic trouble codes
        "07",   // Read pending diagnostic trouble codes
        "0A"    // Read permanent diagnostic trouble codes
    )

    /**
     * Validates an outbound OBD command against the current operational context.
     * Throws [SecurityException] if the command is not permitted.
     */
    fun validate(rawCommand: String, context: ObdPermissionContext = ObdPermissionContext.DRIVE_ACTIVE): String {
        val clean = rawCommand.trim().uppercase().replace(" ", "")

        // AT adapter configuration commands are always permitted
        if (clean.startsWith("AT")) {
            return rawCommand.trim()
        }

        // Mode 04 (Clear DTCs) is never allowed in the pilot (founder decision 2026-10-10).
        if (clean == "04" || clean.startsWith("04")) {
            throw SecurityException("Mode 04 (Clear DTCs) is BLOCKED. The pilot app never clears codes.")
        }

        // Standard read-only commands (Mode 01, Mode 02 freeze frame 02PP00, Mode 03, Mode 07, Mode 0A)
        val isFreezeFrame = clean.startsWith("02") && clean.endsWith("00") && clean.length == 6
        if (!READ_ONLY_COMMANDS.contains(clean) && !isFreezeFrame) {
            throw SecurityException("Command '$rawCommand' is not permitted by the safety allowlist.")
        }

        return rawCommand.trim()
    }
}
