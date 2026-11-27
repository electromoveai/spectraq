package com.spectraq.app.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat

data class GpsReading(
    val latitude: Double,
    val longitude: Double,
    val speedKmh: Double?
)

interface GpsProvider {
    fun getCurrentReading(): GpsReading?
    fun start() {}
    fun stop() {}
}

class LocationManagerGpsProvider(
    private val context: Context
) : GpsProvider, LocationListener {

    private val locationManager: LocationManager? by lazy {
        try {
            context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        } catch (_: Exception) {
            null
        }
    }

    @Volatile
    private var lastLocation: Location? = null
    private var isStarted = false

    override fun start() {
        if (isStarted) return
        val lm = locationManager ?: return
        try {
            val hasFine = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val hasCoarse = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

            if (!hasFine && !hasCoarse) {
                return
            }

            if (hasFine && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1000L,
                    0f,
                    this,
                    Looper.getMainLooper()
                )
            }
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    1000L,
                    0f,
                    this,
                    Looper.getMainLooper()
                )
            }

            val lastGps = if (hasFine) {
                try { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) } catch (_: SecurityException) { null }
            } else null
            val lastNet = try { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) } catch (_: SecurityException) { null }
            lastLocation = lastGps ?: lastNet
            isStarted = true
        } catch (_: SecurityException) {
            // Permission denied or revoked at runtime: continue safely without GPS
        } catch (_: Exception) {
            // Invariant: never crash
        }
    }

    override fun stop() {
        if (!isStarted) return
        try {
            locationManager?.removeUpdates(this)
        } catch (_: Exception) {
        } finally {
            isStarted = false
        }
    }

    override fun onLocationChanged(location: Location) {
        lastLocation = location
    }

    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}
    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    override fun getCurrentReading(): GpsReading? {
        val loc = lastLocation ?: return null
        val speedKmh = if (loc.hasSpeed()) (loc.speed * 3.6) else null
        return GpsReading(
            latitude = loc.latitude,
            longitude = loc.longitude,
            speedKmh = speedKmh
        )
    }
}
