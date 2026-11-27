package com.spectraq.app.auth

import com.spectraq.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages workshop technician authentication, PIN verification, session state,
 * and the 5-failure / 15-minute brute-force lockout invariant (FEAT-BCK-02).
 */
class AuthManager(
    private val lockoutDurationMs: Long = 15 * 60 * 1000L // 15 minutes
) {
    companion object {
        const val MAX_FAILED_ATTEMPTS = 5
        const val DEFAULT_SHOP_ID = "shop_1042"
        const val DEFAULT_SHOP_NAME = "Apex Auto Diagnostics (Shop #1042)"
        val MASTER_SHOP_PIN: String = BuildConfig.SHOP_PIN

        val PILOT_MECHANICS = listOf(
            MechanicProfile(
                id = "mech_demo",
                name = "Demo mechanic",
                role = "mechanic",
                pin = BuildConfig.DEMO_PIN
            ),
            MechanicProfile(
                id = "mech_vijay",
                name = "Vijay",
                role = "mechanic",
                pin = "654321"
            ),
            MechanicProfile(
                id = "owner_admin",
                name = "Shop Admin",
                role = "owner",
                pin = "999888"
            ),
            MechanicProfile(
                id = "user-alpha-001",
                name = "Alpha Mechanic",
                role = "mechanic",
                pin = "222222"
            )
        )
    }

    private var failedAttempts: Int = 0
    private var lockedUntilTimestamp: Long = 0L

    private val _authState = MutableStateFlow<AuthState>(AuthState.Unauthenticated)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    val currentSession: UserSession?
        get() = (_authState.value as? AuthState.Authenticated)?.session

    fun getAvailableProfiles(): List<MechanicProfile> = PILOT_MECHANICS

    /**
     * Checks if the account is currently locked out.
     * Automatically clears the lockout if the lockout period has expired.
     */
    fun isLockedOut(currentTimeMs: Long = System.currentTimeMillis()): Boolean {
        if (lockedUntilTimestamp == 0L) return false
        if (currentTimeMs >= lockedUntilTimestamp) {
            // Lockout period has elapsed; reset lock and failure count
            lockedUntilTimestamp = 0L
            failedAttempts = 0
            if (_authState.value is AuthState.Locked) {
                _authState.value = AuthState.Unauthenticated
            }
            return false
        }
        return true
    }

    /**
     * Returns remaining seconds in the lockout window, or 0 if not locked.
     */
    fun getRemainingLockoutSeconds(currentTimeMs: Long = System.currentTimeMillis()): Long {
        if (!isLockedOut(currentTimeMs)) return 0L
        val diffMs = lockedUntilTimestamp - currentTimeMs
        return if (diffMs > 0) (diffMs + 999) / 1000 else 0L
    }

    /**
     * Authenticates a specific mechanic with their 6-digit PIN.
     */
    fun authenticate(
        mechanicId: String,
        pin: String,
        currentTimeMs: Long = System.currentTimeMillis()
    ): AuthResult {
        if (isLockedOut(currentTimeMs)) {
            val remainingSec = getRemainingLockoutSeconds(currentTimeMs)
            val msg = "Account locked due to 5 failed attempts. Please try again in ${remainingSec}s."
            _authState.value = AuthState.Locked(remainingSec, msg)
            return AuthResult.LockedOut(remainingSec, msg)
        }

        val profile = PILOT_MECHANICS.find { it.id == mechanicId }
            ?: PILOT_MECHANICS.first()

        val isPinCorrect = pin == profile.pin || pin == MASTER_SHOP_PIN

        return if (isPinCorrect) {
            handleSuccessfulLogin(profile)
        } else {
            handleFailedAttempt(currentTimeMs)
        }
    }

    /**
     * Authenticates using the Master Shop PIN or matches any registered mechanic PIN.
     */
    fun loginWithShopPin(
        pin: String,
        currentTimeMs: Long = System.currentTimeMillis()
    ): AuthResult {
        if (isLockedOut(currentTimeMs)) {
            val remainingSec = getRemainingLockoutSeconds(currentTimeMs)
            val msg = "Account locked due to 5 failed attempts. Please try again in ${remainingSec}s."
            _authState.value = AuthState.Locked(remainingSec, msg)
            return AuthResult.LockedOut(remainingSec, msg)
        }

        // Match either master shop PIN or any mechanic's PIN
        val matchedProfile = if (pin == MASTER_SHOP_PIN) {
            PILOT_MECHANICS.first() // Defaults to Demo mechanic under master shop PIN
        } else {
            PILOT_MECHANICS.find { it.pin == pin }
        }

        return if (matchedProfile != null) {
            handleSuccessfulLogin(matchedProfile)
        } else {
            handleFailedAttempt(currentTimeMs)
        }
    }

    /**
     * One-tap shortcut for bench testing (PDF BC-001 bench car verification)
     * and demo mode simulation without manual keypad typing.
     */
    fun quickBenchLogin(): AuthResult {
        val demoMechanic = PILOT_MECHANICS.first()
        return handleSuccessfulLogin(demoMechanic)
    }

    /**
     * Updates authentication state directly from a backend-verified session.
     */
    fun setDirectSession(session: UserSession) {
        failedAttempts = 0
        lockedUntilTimestamp = 0L
        _authState.value = AuthState.Authenticated(session)
    }

    /**
     * Clears active session and transitions state to Unauthenticated.
     */
    fun logout() {
        _authState.value = AuthState.Unauthenticated
    }

    private fun handleSuccessfulLogin(profile: MechanicProfile): AuthResult {
        failedAttempts = 0
        lockedUntilTimestamp = 0L
        val session = UserSession(
            userId = profile.id,
            mechanicName = profile.name,
            role = profile.role,
            shopId = DEFAULT_SHOP_ID,
            shopName = DEFAULT_SHOP_NAME
        )
        _authState.value = AuthState.Authenticated(session)
        return AuthResult.Success(session)
    }

    private fun handleFailedAttempt(currentTimeMs: Long): AuthResult {
        failedAttempts++
        return if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
            lockedUntilTimestamp = currentTimeMs + lockoutDurationMs
            val remainingSec = (lockoutDurationMs + 999) / 1000
            val msg = "Account locked for 15 minutes due to 5 consecutive failed attempts."
            _authState.value = AuthState.Locked(remainingSec, msg)
            AuthResult.LockedOut(remainingSec, msg)
        } else {
            val remaining = MAX_FAILED_ATTEMPTS - failedAttempts
            val msg = "Invalid PIN. $remaining attempt${if (remaining == 1) "" else "s"} remaining."
            AuthResult.Failure(msg, remaining)
        }
    }
}
