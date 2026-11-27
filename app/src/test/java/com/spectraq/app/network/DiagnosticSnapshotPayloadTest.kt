package com.spectraq.app.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticSnapshotPayloadTest {

    @Test
    fun `toJson serializes all fields matching backend contract exactly`() {
        val payload = DiagnosticSnapshotPayload(
            snapshotId = "550e8400-e29b-41d4-a716-446655440000",
            takenAtMs = 1791836981510L,
            recordingId = "rec-session-42",
            milOn = true,
            storedCodes = listOf("P0217"),
            pendingCodes = emptyList(),
            permanentCodes = listOf("P0217"),
            fuelSystemStatus = "closed_loop",
            freezeFrame = FreezeFrameData(
                dtc = "P0217",
                values = mapOf(
                    "obd2.fuel_system_status" to "closed_loop",
                    "obd2.engine_load" to 35.3,
                    "obd2.coolant_temp" to 112.0,
                    "obd2.short_term_fuel_trim" to 1.6,
                    "obd2.long_term_fuel_trim" to 3.1,
                    "obd2.intake_pressure" to 33.0,
                    "obd2.rpm" to 850.0,
                    "obd2.speed" to 0.0,
                    "obd2.maf" to 3.2,
                    "obd2.throttle_pos" to 14.1
                )
            )
        )
        val json = payload.toJson()

        // Contract field names
        assertTrue(json.contains(""""snapshot_id":"550e8400-e29b-41d4-a716-446655440000""""))
        assertTrue(json.contains(""""taken_at_ms":1791836981510"""))
        assertTrue(json.contains(""""recording_id":"rec-session-42""""))
        assertTrue(json.contains(""""mil_on":true"""))
        assertTrue(json.contains(""""stored_codes":["P0217"]"""))
        assertTrue(json.contains(""""pending_codes":[]"""))
        assertTrue(json.contains(""""permanent_codes":["P0217"]"""))
        assertTrue(json.contains(""""fuel_system_status":"closed_loop""""))
        assertTrue(json.contains(""""freeze_frame":{"""))
        assertTrue(json.contains(""""dtc":"P0217""""))
        assertTrue(json.contains(""""obd2.fuel_system_status":"closed_loop""""))
        assertTrue(json.contains(""""obd2.engine_load":35.3"""))
        assertTrue(json.contains(""""obd2.coolant_temp":112.0"""))
        assertTrue(json.contains(""""obd2.short_term_fuel_trim":1.6"""))
        assertTrue(json.contains(""""obd2.long_term_fuel_trim":3.1"""))
        assertTrue(json.contains(""""obd2.intake_pressure":33.0"""))
        assertTrue(json.contains(""""obd2.rpm":850.0"""))
        assertTrue(json.contains(""""obd2.speed":0.0"""))
        assertTrue(json.contains(""""obd2.maf":3.2"""))
        assertTrue(json.contains(""""obd2.throttle_pos":14.1"""))
    }

    @Test
    fun `toJson handles absence rule with nulls when freeze frame and optional fields are absent`() {
        val payload = DiagnosticSnapshotPayload(
            snapshotId = "550e8400-e29b-41d4-a716-446655440001",
            takenAtMs = 1791836981510L,
            recordingId = null,
            milOn = false,
            storedCodes = emptyList(),
            pendingCodes = listOf("P0301"),
            permanentCodes = emptyList(),
            fuelSystemStatus = null,
            freezeFrame = null
        )
        val json = payload.toJson()

        assertTrue(json.contains(""""snapshot_id":"550e8400-e29b-41d4-a716-446655440001""""))
        assertTrue(json.contains(""""recording_id":null"""))
        assertTrue(json.contains(""""mil_on":false"""))
        assertTrue(json.contains(""""stored_codes":[]"""))
        assertTrue(json.contains(""""pending_codes":["P0301"]"""))
        assertTrue(json.contains(""""permanent_codes":[]"""))
        assertTrue(json.contains(""""fuel_system_status":null"""))
        assertTrue(json.contains(""""freeze_frame":null"""))
    }
}
