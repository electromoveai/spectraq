package com.spectraq.app.auth

/**
 * High-level authentication state for navigation and UI reactivity.
 */
sealed interface AuthState {
    data object Unauthenticated : AuthState
    data class Authenticated(val session: UserSession) : AuthState
    data class Locked(val remainingSeconds: Long, val message: String) : AuthState
}

/**
 * Result returned by authentication operations.
 */
sealed interface AuthResult {
    data class Success(val session: UserSession) : AuthResult
    data class Failure(val message: String, val attemptsRemaining: Int) : AuthResult
    data class LockedOut(val lockoutSeconds: Long, val message: String) : AuthResult
}
