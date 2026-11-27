package com.spectraq.app.obd.bluetooth

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Representation of an adapter/device entry with pure Kotlin types (no android.*).
 */
data class AdapterEntry(
    val address: String,
    val name: String,
    val isBonded: Boolean,
    val majorDeviceClass: Int? = null,
    val rssi: Int? = null,
    val subtitle: String? = null,
    val badge: String? = null,
    val isLikelyObd: Boolean = false
)

/**
 * Stored recent adapter information.
 */
data class RecentAdapter(
    val address: String,
    val name: String,
    val lastConnectedAtMs: Long
)

/**
 * A grouped section for the Bluetooth scanner dialog.
 */
data class AdapterSection(
    val title: String,
    val items: List<AdapterEntry>
)

/**
 * Android BluetoothClass.Device.Major integer constants.
 */
object BluetoothMajorDeviceClass {
    const val MISC = 0
    const val COMPUTER = 256
    const val PHONE = 512
    const val NETWORKING = 768
    const val AUDIO_VIDEO = 1024
    const val PERIPHERAL = 1280
    const val IMAGING = 1536
    const val WEARABLE = 1792
    const val TOY = 2048
    const val HEALTH = 2304
    const val UNCATEGORIZED = 7936

    // COMPUTER and PERIPHERAL are not here: ESP32-based sticks and many ELM327 clones
    // report those classes (the bench stick "OBDII Bench" reports COMPUTER, 0x02C110).
    val EXCLUDED_FROM_OBD = setOf(
        AUDIO_VIDEO,
        PHONE,
        WEARABLE,
        IMAGING,
        TOY
    )
}

val OBD_KEYWORDS = listOf(
    "OBD", "ELM", "VGATE", "ICAR", "VLINKER", "VIECAR",
    "SCAN", "KONNWEI", "CARISTA", "BAFX", "OBDLINK",
    "MODAXE", "VEEPEAK", "KIWI"
)

fun isObdCandidate(name: String): Boolean {
    val upper = name.uppercase()
    return OBD_KEYWORDS.any { upper.contains(it) }
}

fun isExcludedDeviceClass(majorDeviceClass: Int?): Boolean {
    return majorDeviceClass != null && majorDeviceClass in BluetoothMajorDeviceClass.EXCLUDED_FROM_OBD
}

fun formatLastUsed(epochMs: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
    val sdf = SimpleDateFormat("d MMM, HH:mm", Locale.US).apply {
        this.timeZone = timeZone
    }
    return "Last used ${sdf.format(Date(epochMs))}"
}

/**
 * Pure Kotlin adapter ordering function.
 * Sections in order:
 * 1. "Connected": the adapter this app is connected to now, badge "CONNECTED".
 * 2. "Recent": adapters connected to before, newest first, max 3, not connected one. Subtitle "Last used <d MMM, HH:mm>".
 * 3. "OBD adapters": other devices passing isObdCandidate (and not excluded class). Paired first (A-Z), nearby by rssi (strongest first).
 * 4. "Other devices (n)": all other devices, name A-Z.
 * Empty sections are omitted.
 */
fun orderAdapters(
    entries: List<AdapterEntry>,
    connectedAddress: String?,
    recentList: List<RecentAdapter>
): List<AdapterSection> {
    val distinctEntries = entries.distinctBy { it.address.lowercase() }
    val entriesByAddress = distinctEntries.associateBy { it.address.lowercase() }
    val consumedAddresses = mutableSetOf<String>()

    // 1. "Connected"
    val connectedSection: AdapterSection? = if (!connectedAddress.isNullOrBlank()) {
        val lowerAddr = connectedAddress.lowercase()
        val base = entriesByAddress[lowerAddr]
            ?: recentList.firstOrNull { it.address.equals(connectedAddress, ignoreCase = true) }?.let {
                AdapterEntry(
                    address = it.address,
                    name = it.name,
                    isBonded = true
                )
            }
            ?: AdapterEntry(
                address = connectedAddress,
                name = connectedAddress,
                isBonded = true
            )

        consumedAddresses.add(lowerAddr)
        val item = base.copy(
            badge = "CONNECTED",
            subtitle = null,
            isLikelyObd = isObdCandidate(base.name) && !isExcludedDeviceClass(base.majorDeviceClass)
        )
        AdapterSection("Connected", listOf(item))
    } else {
        null
    }

    // 2. "Recent"
    val unconsumedRecent = recentList
        .filter { it.address.lowercase() !in consumedAddresses }
        .sortedByDescending { it.lastConnectedAtMs }
        .distinctBy { it.address.lowercase() }
        .take(3)

    val recentItems = unconsumedRecent.map { recent ->
        val lowerAddr = recent.address.lowercase()
        consumedAddresses.add(lowerAddr)
        val base = entriesByAddress[lowerAddr]
        val name = base?.name ?: recent.name
        val majorClass = base?.majorDeviceClass
        val rssi = base?.rssi
        AdapterEntry(
            address = recent.address,
            name = name,
            isBonded = true,
            majorDeviceClass = majorClass,
            rssi = rssi,
            subtitle = formatLastUsed(recent.lastConnectedAtMs),
            badge = "PAIRED",
            isLikelyObd = isObdCandidate(name) && !isExcludedDeviceClass(majorClass)
        )
    }
    val recentSection: AdapterSection? = if (recentItems.isNotEmpty()) {
        AdapterSection("Recent", recentItems)
    } else {
        null
    }

    // Remaining entries for OBD and Other devices
    val remainingEntries = distinctEntries.filter { it.address.lowercase() !in consumedAddresses }

    val (obdCandidates, otherDevices) = remainingEntries.partition { entry ->
        isObdCandidate(entry.name) && !isExcludedDeviceClass(entry.majorDeviceClass)
    }

    // 3. "OBD adapters"
    val pairedObd = obdCandidates
        .filter { it.isBonded }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        .map {
            it.copy(
                badge = "PAIRED",
                subtitle = null,
                isLikelyObd = true
            )
        }

    val nearbyObd = obdCandidates
        .filter { !it.isBonded }
        .sortedWith(
            compareByDescending<AdapterEntry> { it.rssi ?: Int.MIN_VALUE }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        )
        .map {
            it.copy(
                badge = "NEARBY",
                subtitle = null,
                isLikelyObd = true
            )
        }

    val obdItems = pairedObd + nearbyObd
    val obdSection: AdapterSection? = if (obdItems.isNotEmpty()) {
        AdapterSection("OBD adapters", obdItems)
    } else {
        null
    }

    // 4. "Other devices (n)"
    val sortedOther = otherDevices
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        .map {
            it.copy(
                badge = if (it.isBonded) "PAIRED" else "NEARBY",
                subtitle = null,
                isLikelyObd = false
            )
        }

    val otherSection: AdapterSection? = if (sortedOther.isNotEmpty()) {
        AdapterSection("Other devices (${sortedOther.size})", sortedOther)
    } else {
        null
    }

    return listOfNotNull(connectedSection, recentSection, obdSection, otherSection)
}

object AdapterListOrder {
    val OBD_KEYWORDS = com.spectraq.app.obd.bluetooth.OBD_KEYWORDS

    fun isObdCandidate(name: String): Boolean = com.spectraq.app.obd.bluetooth.isObdCandidate(name)

    fun isExcludedDeviceClass(majorDeviceClass: Int?): Boolean = com.spectraq.app.obd.bluetooth.isExcludedDeviceClass(majorDeviceClass)

    fun orderAdapters(
        entries: List<AdapterEntry>,
        connectedAddress: String?,
        recentList: List<RecentAdapter>
    ): List<AdapterSection> = com.spectraq.app.obd.bluetooth.orderAdapters(entries, connectedAddress, recentList)
}
