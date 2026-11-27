package com.spectraq.app.network

import com.spectraq.app.BuildConfig

/**
 * Global network configuration for connecting the SpectraQ mobile scanner to the backend.
 */
object NetworkConfig {
    /**
     * Default local server address requested by user.
     * Accessible via local network.
     */
    const val LOCALHOST_URL = "http://127.0.0.1:8000"
    const val EMULATOR_URL = "http://10.0.2.2:8000"
    val REMOTE_URL: String = BuildConfig.SERVER_URL
    const val DEFAULT_LOCAL_URL = LOCALHOST_URL

    private var currentBaseUrl: String = if (BuildConfig.DRIVE_MODE && REMOTE_URL.isNotEmpty()) REMOTE_URL else DEFAULT_LOCAL_URL

    /**
     * Retrieves the active base URL ensuring trailing slash is omitted.
     */
    fun getBaseUrl(): String = currentBaseUrl.trimEnd('/')

    /**
     * Updates the active base URL at runtime.
     */
    fun setBaseUrl(url: String) {
        val cleanUrl = url.trim().trimEnd('/')
        if (cleanUrl.isNotEmpty()) {
            currentBaseUrl = cleanUrl
        }
    }
}
