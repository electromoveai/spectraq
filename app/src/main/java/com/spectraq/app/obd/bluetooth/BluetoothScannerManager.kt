package com.spectraq.app.obd.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Representation of a discovered or bonded Bluetooth adapter.
 */
data class DiscoveredDevice(
    val name: String,
    val address: String,
    val isBonded: Boolean,
    val isLikelyObd: Boolean,
    val device: BluetoothDevice,
    val majorDeviceClass: Int? = null,
    val rssi: Int? = null
)

fun DiscoveredDevice.toAdapterEntry(): AdapterEntry = AdapterEntry(
    address = address,
    name = name,
    isBonded = isBonded,
    majorDeviceClass = majorDeviceClass,
    rssi = rssi,
    badge = if (isBonded) "PAIRED" else "NEARBY",
    isLikelyObd = isLikelyObd
)

/**
 * Robust manager for Bluetooth adapter discovery, bonded device enumeration,
 * runtime permission validation, and fail-safe error handling.
 */
class BluetoothScannerManager(
    private val context: Context,
    private val bluetoothAdapter: BluetoothAdapter? = BluetoothAdapter.getDefaultAdapter()
) {
    private val _devices = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    val devices: StateFlow<List<DiscoveredDevice>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanError = MutableStateFlow<String?>(null)
    val scanError: StateFlow<String?> = _scanError.asStateFlow()

    val isBluetoothEnabled: Boolean
        get() = try { bluetoothAdapter?.isEnabled == true } catch (_: Exception) { false }

    /**
     * Checks if all required Bluetooth permissions are granted by the user.
     */
    fun hasRequiredPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context?, intent: Intent?) {
            try {
                when (intent?.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        }

                        if (device != null && device.address != null) {
                            val name = try { device.name ?: "Unknown Device" } catch (_: SecurityException) { "Unknown Device" }
                            val isLikelyObd = isObdCandidate(name)
                            val majorClass = try { device.bluetoothClass?.majorDeviceClass } catch (_: SecurityException) { null }
                            val rssiShort = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                            val rssi: Int? = if (rssiShort != Short.MIN_VALUE) rssiShort.toInt() else null

                            _devices.update { currentList ->
                                val existingIndex = currentList.indexOfFirst { it.address == device.address }
                                if (existingIndex >= 0) {
                                    val existing = currentList[existingIndex]
                                    val updated = existing.copy(
                                        majorDeviceClass = existing.majorDeviceClass ?: majorClass,
                                        rssi = rssi ?: existing.rssi
                                    )
                                    currentList.toMutableList().apply { set(existingIndex, updated) }
                                } else {
                                    currentList + DiscoveredDevice(
                                        name = name,
                                        address = device.address,
                                        isBonded = try { device.bondState == BluetoothDevice.BOND_BONDED } catch (_: SecurityException) { false },
                                        isLikelyObd = isLikelyObd,
                                        device = device,
                                        majorDeviceClass = majorClass,
                                        rssi = rssi
                                    )
                                }
                            }
                        }
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        _isScanning.value = false
                    }
                }
            } catch (e: Exception) {
                _scanError.value = "Discovery event error: ${e.message}"
            }
        }
    }

    private var isReceiverRegistered = false

    /**
     * Loads already paired/bonded Bluetooth devices and begins active discovery for nearby adapters.
     * Wrapped in fail-closed safety blocks to guarantee zero crashes if permissions are withheld.
     */
    @SuppressLint("MissingPermission")
    fun startScan() {
        _scanError.value = null

        val adapter = bluetoothAdapter
        if (adapter == null) {
            _scanError.value = "Bluetooth hardware not detected on this device."
            return
        }

        if (!adapter.isEnabled) {
            _scanError.value = "Bluetooth is turned off. Please turn on Bluetooth in settings."
            return
        }

        if (!hasRequiredPermissions()) {
            _scanError.value = "Bluetooth permissions required to discover nearby scanners."
            return
        }

        try {
            // 1. Enumerate bonded/paired devices
            val bonded = try { adapter.bondedDevices ?: emptySet() } catch (e: SecurityException) { emptySet() }
            val initialList = bonded.map { dev ->
                val name = try { dev.name ?: "Unknown Device" } catch (_: SecurityException) { "Unknown Device" }
                val majorClass = try { dev.bluetoothClass?.majorDeviceClass } catch (_: SecurityException) { null }
                DiscoveredDevice(
                    name = name,
                    address = dev.address,
                    isBonded = true,
                    isLikelyObd = isObdCandidate(name),
                    device = dev,
                    majorDeviceClass = majorClass,
                    rssi = null
                )
            }
            _devices.value = initialList

            // 2. Register receiver with Android 14 (API 34+) RECEIVER_EXPORTED flag
            if (!isReceiverRegistered) {
                val filter = IntentFilter().apply {
                    addAction(BluetoothDevice.ACTION_FOUND)
                    addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
                }
                ContextCompat.registerReceiver(
                    context,
                    receiver,
                    filter,
                    ContextCompat.RECEIVER_EXPORTED
                )
                isReceiverRegistered = true
            }

            // 3. Start discovery
            if (adapter.isDiscovering) {
                adapter.cancelDiscovery()
            }
            _isScanning.value = true
            adapter.startDiscovery()
        } catch (e: SecurityException) {
            _isScanning.value = false
            _scanError.value = "Permission denied: ${e.message}"
        } catch (e: Exception) {
            _isScanning.value = false
            _scanError.value = "Failed to start Bluetooth scan: ${e.message}"
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        try {
            if (bluetoothAdapter?.isDiscovering == true) {
                bluetoothAdapter.cancelDiscovery()
            }
        } catch (_: SecurityException) {}
        _isScanning.value = false
    }

    fun cleanup() {
        stopScan()
        if (isReceiverRegistered) {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Exception) {}
            isReceiverRegistered = false
        }
    }

    companion object {
        val OBD_KEYWORDS = listOf(
            "OBD", "ELM", "VGATE", "ICAR", "VLINKER", "VIECAR",
            "SCAN", "KONNWEI", "CARISTA", "BAFX", "OBDLINK",
            "MODAXE", "VEEPEAK", "KIWI"
        )

        fun isObdCandidate(name: String): Boolean {
            val upper = name.uppercase()
            return OBD_KEYWORDS.any { upper.contains(it) }
        }
    }
}
