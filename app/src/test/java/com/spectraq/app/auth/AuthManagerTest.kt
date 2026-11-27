package com.spectraq.app.auth

import com.spectraq.app.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AuthManagerTest {

    private lateinit var authManager: AuthManager

    @Before
    fun setUp() {
        authManager = AuthManager(lockoutDurationMs = 15 * 60 * 1000L)
    }

    @Test
    fun `initial state is unauthenticated with no lockout`() {
        assertEquals(AuthState.Unauthenticated, authManager.authState.value)
        assertFalse(authManager.isLockedOut())
        assertEquals(0L, authManager.getRemainingLockoutSeconds())
        assertNull(authManager.currentSession)
    }

    @Test
    fun `valid pin authenticates mechanic and establishes active session`() {
        val result = authManager.authenticate(mechanicId = "mech_demo", pin = "000000")

        assertTrue(result is AuthResult.Success)
        val session = (result as AuthResult.Success).session
        assertEquals("mech_demo", session.userId)
        assertEquals("Demo mechanic", session.mechanicName)
        assertEquals("mechanic", session.role)
        assertEquals("shop_1042", session.shopId)

        assertEquals(AuthState.Authenticated(session), authManager.authState.value)
        assertEquals(session, authManager.currentSession)
    }

    @Test
    fun `master shop pin authenticates successfully`() {
        val result = authManager.loginWithShopPin(AuthManager.MASTER_SHOP_PIN)

        assertTrue(result is AuthResult.Success)
        val session = (result as AuthResult.Success).session
        assertNotNull(session)
        assertEquals("shop_1042", session.shopId)
    }

    @Test
    fun `only the demo profile is hardcoded`() {
        val profiles = AuthManager.PILOT_MECHANICS
        assertEquals(1, profiles.size)
        assertEquals("mech_demo", profiles.first().id)
        assertEquals(BuildConfig.DEMO_PIN, profiles.first().pin)
        assertEquals(profiles, authManager.getAvailableProfiles())
    }

    @Test
    fun `no bench login bypass without a pin`() {
        assertTrue(authManager.authenticate("mech_demo", "123457") is AuthResult.Failure)
        assertNull(authManager.currentSession)
    }

    @Test
    fun `incorrect pin decrements attempts remaining`() {
        val res1 = authManager.authenticate(mechanicId = "mech_demo", pin = "111111")
        assertTrue(res1 is AuthResult.Failure)
        assertEquals(4, (res1 as AuthResult.Failure).attemptsRemaining)

        val res2 = authManager.authenticate(mechanicId = "mech_demo", pin = "111111")
        assertTrue(res2 is AuthResult.Failure)
        assertEquals(3, (res2 as AuthResult.Failure).attemptsRemaining)

        assertFalse(authManager.isLockedOut())
    }

    @Test
    fun `five consecutive failed attempts triggers 15-minute lockout`() {
        val testTime = 1000000L

        repeat(4) {
            val res = authManager.authenticate("mech_demo", "111111", currentTimeMs = testTime)
            assertTrue(res is AuthResult.Failure)
        }

        // 5th failed attempt -> locks account
        val fifthRes = authManager.authenticate("mech_demo", "111111", currentTimeMs = testTime)
        assertTrue(fifthRes is AuthResult.LockedOut)
        val lockedResult = fifthRes as AuthResult.LockedOut
        assertEquals(900L, lockedResult.lockoutSeconds)

        assertTrue(authManager.isLockedOut(currentTimeMs = testTime))
        assertEquals(900L, authManager.getRemainingLockoutSeconds(currentTimeMs = testTime))
    }

    @Test
    fun `authentication rejected during active lockout window even with correct pin`() {
        val testTime = 1000000L

        repeat(5) {
            authManager.authenticate("mech_demo", "111111", currentTimeMs = testTime)
        }

        // Attempt during lockout with valid PIN
        val res = authManager.authenticate("mech_demo", "000000", currentTimeMs = testTime + 30000L)
        assertTrue(res is AuthResult.LockedOut)
        assertEquals(870L, (res as AuthResult.LockedOut).lockoutSeconds)
    }

    @Test
    fun `lockout expires automatically after duration and allows subsequent login`() {
        val testTime = 1000000L
        val lockoutDuration = 15 * 60 * 1000L

        repeat(5) {
            authManager.authenticate("mech_demo", "111111", currentTimeMs = testTime)
        }
        assertTrue(authManager.isLockedOut(currentTimeMs = testTime + 1000L))

        // Time advanced beyond lockout window
        val afterExpiry = testTime + lockoutDuration + 1000L
        assertFalse(authManager.isLockedOut(currentTimeMs = afterExpiry))

        // Login succeeds
        val res = authManager.authenticate("mech_demo", "000000", currentTimeMs = afterExpiry)
        assertTrue(res is AuthResult.Success)
    }

    @Test
    fun `successful login resets failure counter`() {
        val testTime = 1000000L

        // 3 failed attempts
        repeat(3) {
            authManager.authenticate("mech_demo", "111111", currentTimeMs = testTime)
        }

        // Successful login resets counter
        val success = authManager.authenticate("mech_demo", "000000", currentTimeMs = testTime)
        assertTrue(success is AuthResult.Success)

        // Logout
        authManager.logout()

        // Next failure should have 4 attempts remaining, NOT 1
        val nextFail = authManager.authenticate("mech_demo", "111111", currentTimeMs = testTime)
        assertTrue(nextFail is AuthResult.Failure)
        assertEquals(4, (nextFail as AuthResult.Failure).attemptsRemaining)
    }

    @Test
    fun `logout clears active session`() {
        authManager.authenticate("mech_demo", BuildConfig.DEMO_PIN)
        assertNotNull(authManager.currentSession)

        authManager.logout()
        assertNull(authManager.currentSession)
        assertEquals(AuthState.Unauthenticated, authManager.authState.value)
    }
}
