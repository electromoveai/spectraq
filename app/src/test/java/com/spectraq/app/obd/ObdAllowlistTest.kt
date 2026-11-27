package com.spectraq.app.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ObdAllowlistTest {

    @Test
    fun `read-only PIDs are permitted during active drive session`() {
        val allowedPids = listOf(
            "0100", "0101", "0104", "0105", "0106", "0107", "010B",
            "010C", "010D", "010E", "010F", "0110", "0111", "011F",
            "012F", "0142", "0146", "03"
        )
        for (pid in allowedPids) {
            val result = ObdAllowlist.validate(pid, ObdPermissionContext.DRIVE_ACTIVE)
            assertEquals(pid, result)
        }
    }

    @Test
    fun `AT configuration commands are permitted in any context`() {
        val atCommands = listOf("ATZ", "ATE0", "ATL0", "ATH1", "ATSP0", "AT SP 0")
        for (cmd in atCommands) {
            val result = ObdAllowlist.validate(cmd, ObdPermissionContext.DRIVE_ACTIVE)
            assertEquals(cmd.trim(), result)
        }
    }

    @Test
    fun `mode 04 clear DTCs is blocked during active drive session`() {
        val exception = assertThrows(SecurityException::class.java) {
            ObdAllowlist.validate("04", ObdPermissionContext.DRIVE_ACTIVE)
        }
        assert(exception.message!!.contains("Mode 04 (Clear DTCs) is BLOCKED"))
    }

    @Test
    fun `mode 04 clear DTCs is never allowed, even after work order completion`() {
        val exception = assertThrows(SecurityException::class.java) {
            ObdAllowlist.validate("04", ObdPermissionContext.POST_WORKORDER_DONE)
        }
        assert(exception.message!!.contains("BLOCKED"))
    }

    @Test
    fun `snapshot commands 07, 0A, 0103, and 02PP00 freeze frames are permitted`() {
        val snapshotCommands = listOf(
            "07", "0A", "0103",
            "020200", "020300", "020400", "020500", "020600",
            "020700", "020B00", "020C00", "020D00", "021000", "021100"
        )
        for (cmd in snapshotCommands) {
            val result = ObdAllowlist.validate(cmd, ObdPermissionContext.DRIVE_ACTIVE)
            assertEquals(cmd, result)
        }
    }

    @Test
    fun `mode 04 variations are blocked in all contexts`() {
        val mode04Variations = listOf("04", "0400", "04 00", "040000")
        for (cmd in mode04Variations) {
            assertThrows(SecurityException::class.java) {
                ObdAllowlist.validate(cmd, ObdPermissionContext.DRIVE_ACTIVE)
            }
            assertThrows(SecurityException::class.java) {
                ObdAllowlist.validate(cmd, ObdPermissionContext.POST_WORKORDER_DONE)
            }
        }
    }

    @Test
    fun `unauthorized write or arbitrary commands throw SecurityException`() {
        val blockedCommands = listOf("2E 01 02", "08", "27 01", "3E 80")
        for (cmd in blockedCommands) {
            assertThrows(SecurityException::class.java) {
                ObdAllowlist.validate(cmd, ObdPermissionContext.DRIVE_ACTIVE)
            }
        }
    }
}
