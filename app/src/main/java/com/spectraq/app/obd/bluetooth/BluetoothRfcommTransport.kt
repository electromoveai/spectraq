package com.spectraq.app.obd.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import com.spectraq.app.obd.ObdTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Standard Bluetooth RFCOMM Serial Port Profile (SPP) transport for generic ELM327 adapters
 * (e.g. Vgate iCar Pro Bluetooth, OBDLink, generic mini ELM327).
 */
class BluetoothRfcommTransport(
    private val device: BluetoothDevice
) : ObdTransport {

    companion object {
        // Standard SPP (Serial Port Profile) UUID for ELM327 OBD-II adapters
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    private var socket: BluetoothSocket? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null
    private var connected: Boolean = false

    override val isConnected: Boolean
        get() = connected && socket?.isConnected == true

    @SuppressLint("MissingPermission")
    override suspend fun open() = withContext(Dispatchers.IO) {
        if (isConnected) return@withContext

        try {
            // Attempt standard RFCOMM socket first
            var btSocket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            try {
                btSocket.connect()
            } catch (e: Exception) {
                // Fallback to insecure RFCOMM socket if standard connection fails
                btSocket.close()
                btSocket = device.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
                btSocket.connect()
            }

            socket = btSocket
            inputStream = btSocket.inputStream
            outputStream = btSocket.outputStream
            connected = true
        } catch (e: Exception) {
            close()
            throw RuntimeException("Failed to establish Bluetooth RFCOMM connection to ${device.name ?: device.address}: ${e.message}", e)
        }
    }

    override suspend fun close() = withContext(Dispatchers.IO) {
        connected = false
        try {
            inputStream?.close()
        } catch (_: Exception) {}
        try {
            outputStream?.close()
        } catch (_: Exception) {}
        try {
            socket?.close()
        } catch (_: Exception) {}
        inputStream = null
        outputStream = null
        socket = null
    }

    override suspend fun write(data: String) = withContext(Dispatchers.IO) {
        val out = outputStream ?: throw IllegalStateException("Bluetooth transport not connected")
        out.write(data.toByteArray(Charsets.US_ASCII))
        out.flush()
    }

    override suspend fun readUntilPrompt(timeoutMs: Long): String = withContext(Dispatchers.IO) {
        val inStream = inputStream ?: throw IllegalStateException("Bluetooth transport not connected")
        val buffer = StringBuilder()

        val readJob = withTimeoutOrNull(timeoutMs) {
            while (connected) {
                if (inStream.available() > 0) {
                    val b = inStream.read()
                    if (b == -1) break
                    val c = b.toChar()
                    buffer.append(c)
                    if (c == '>') {
                        break
                    }
                } else {
                    kotlinx.coroutines.delay(5L)
                }
            }
            buffer.toString()
        }

        readJob ?: buffer.toString()
    }
}
