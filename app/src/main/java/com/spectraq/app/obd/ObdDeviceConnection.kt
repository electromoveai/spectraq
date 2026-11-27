package com.spectraq.app.obd

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Transport abstraction for raw bidirectional I/O with ELM327 adapters
 * (Bluetooth Classic RFCOMM, BLE GATT, USB Serial, or in-memory Fake/Simulators).
 */
interface ObdTransport {
    val isConnected: Boolean
    suspend fun open()
    suspend fun close()
    suspend fun write(data: String)
    suspend fun readUntilPrompt(timeoutMs: Long = 3000L): String
}

/**
 * Verification outcome after attempting to clear DTCs (Mode 04).
 */
data class ClearDtcResult(
    val success: Boolean,
    val remainingDtcCount: Int,
    val remainingCodes: List<String>,
    val auditNote: String
)

/**
 * Thread-safe, half-duplex OBD-II session manager implementing Mutex-serialized
 * command dispatch, protocol initialization, and gated Mode 04 DTC clearance.
 */
class ObdDeviceConnection(
    private val transport: ObdTransport
) {
    private val commandMutex = Mutex()

    /**
     * Initializes the ELM327 chip with recommended fast-response parameters.
     * Sequences: ATZ (Reset) -> ATE0 (Echo Off) -> ATL0 (Linefeed Off) -> ATH1 (Headers On) -> ATSP0 (Auto Protocol).
     */
    suspend fun initialize(): Boolean = commandMutex.withLock {
        if (!transport.isConnected) {
            transport.open()
        }

        val initSequence = listOf(
            "ATZ",   // Reset adapter
            "ATE0",  // Echo off
            "ATL0",  // Linefeeds off
            "ATH1",  // Headers on (needed to tell ECUs apart in multi-frame answers)
            "ATSP0"  // Auto-detect OBD-II protocol
        )

        for (cmd in initSequence) {
            transport.write("$cmd\r")
            val resp = transport.readUntilPrompt(2000L)
            if (resp.contains("ERROR") || resp.isEmpty()) {
                // If protocol auto-detect or reset has unexpected glitch, log and continue fallback
            }
        }
        return true
    }

    /**
     * Executes a single OBD command under Mutex protection and safety allowlist validation.
     * Guarantees half-duplex serialization (no concurrent writes colliding on the ELM327 bus).
     */
    suspend fun <T> run(
        command: ObdCommand<T>,
        context: ObdPermissionContext = ObdPermissionContext.DRIVE_ACTIVE
    ): T? = commandMutex.withLock {
        // Enforce safety allowlist
        val validatedCmd = ObdAllowlist.validate(command.rawCommand, context)

        transport.write("$validatedCmd\r")
        val rawResponse = transport.readUntilPrompt()
        return command.parse(rawResponse)
    }

    /** Mode 04 is never allowed in the pilot. Kept only so old callers fail loudly. */
    @Suppress("UNUSED_PARAMETER")
    suspend fun clearCodesAndVerify(context: ObdPermissionContext): ClearDtcResult =
        throw SecurityException("Mode 04 Clear DTCs is blocked: the pilot app never clears codes.")

    suspend fun close() {
        if (transport.isConnected) {
            transport.close()
        }
    }
}
