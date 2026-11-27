package com.spectraq.app.auth

/**
 * Represents an authenticated technician or workshop session.
 */
data class UserSession(
    val userId: String,
    val mechanicName: String,
    val role: String, // "mechanic" | "owner"
    val shopId: String,
    val shopName: String,
    val loginTimestamp: Long = System.currentTimeMillis()
)

/**
 * Pre-configured technician profile for workshop pilot.
 */
data class MechanicProfile(
    val id: String,
    val name: String,
    val role: String,
    val pin: String
)
