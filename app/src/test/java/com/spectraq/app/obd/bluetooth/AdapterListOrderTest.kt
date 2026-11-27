package com.spectraq.app.obd.bluetooth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdapterListOrderTest {

    @Test
    fun `26-device mix like field finding puts MODAXE OBDII and OBDII Bench in OBD adapters and others in Other devices`() {
        val devices = listOf(
            // Devices from founder's phone field finding
            AdapterEntry("AA:01", "XFW-BT", true, BluetoothMajorDeviceClass.AUDIO_VIDEO),
            AdapterEntry("AA:02", "Xcent", true, BluetoothMajorDeviceClass.AUDIO_VIDEO),
            AdapterEntry("AA:03", "JBL PARTYBOX 310", true, BluetoothMajorDeviceClass.AUDIO_VIDEO),
            AdapterEntry("AA:04", "My Skoda 0947", true, BluetoothMajorDeviceClass.AUDIO_VIDEO),
            AdapterEntry("AA:05", "MODAXE OBDII", true, null),
            AdapterEntry("AA:06", "OBDII Bench", true, null),

            // Headphones, speakers, cars, personal gadgets
            AdapterEntry("AA:07", "Sony WH-1000XM4", true, BluetoothMajorDeviceClass.AUDIO_VIDEO),
            AdapterEntry("AA:08", "AirPods Pro", true, BluetoothMajorDeviceClass.AUDIO_VIDEO),
            AdapterEntry("AA:09", "Bose QC35", true, BluetoothMajorDeviceClass.AUDIO_VIDEO),
            AdapterEntry("AA:10", "Boat Rockerz 450", true, BluetoothMajorDeviceClass.AUDIO_VIDEO),
            AdapterEntry("AA:11", "JBL Flip 6", true, BluetoothMajorDeviceClass.AUDIO_VIDEO),
            AdapterEntry("AA:12", "Echo Dot", true, BluetoothMajorDeviceClass.AUDIO_VIDEO),
            AdapterEntry("AA:13", "Hyundai Creta", true, BluetoothMajorDeviceClass.AUDIO_VIDEO),
            AdapterEntry("AA:14", "Maruti Brezza", true, BluetoothMajorDeviceClass.AUDIO_VIDEO),
            AdapterEntry("AA:15", "Galaxy Watch 6", true, BluetoothMajorDeviceClass.WEARABLE),
            AdapterEntry("AA:16", "Apple Watch Series 9", true, BluetoothMajorDeviceClass.WEARABLE),
            AdapterEntry("AA:17", "Garmin Forerunner", true, BluetoothMajorDeviceClass.WEARABLE),
            AdapterEntry("AA:18", "Pixel 8 Pro", true, BluetoothMajorDeviceClass.PHONE),
            AdapterEntry("AA:19", "iPhone 15", true, BluetoothMajorDeviceClass.PHONE),
            AdapterEntry("AA:20", "MacBook Pro", true, BluetoothMajorDeviceClass.COMPUTER),
            AdapterEntry("AA:21", "Dell XPS", true, BluetoothMajorDeviceClass.COMPUTER),
            AdapterEntry("AA:22", "Logitech MX Master 3S", true, BluetoothMajorDeviceClass.PERIPHERAL),
            AdapterEntry("AA:23", "Magic Keyboard", true, BluetoothMajorDeviceClass.PERIPHERAL),
            AdapterEntry("AA:24", "HP LaserJet Pro", true, BluetoothMajorDeviceClass.IMAGING),
            AdapterEntry("AA:25", "Canon TS8300", true, BluetoothMajorDeviceClass.IMAGING),
            AdapterEntry("AA:26", "Sphero Star Wars Droid", true, BluetoothMajorDeviceClass.TOY)
        )

        assertEquals(26, devices.size)

        val sections = orderAdapters(
            entries = devices,
            connectedAddress = null,
            recentList = emptyList()
        )

        // Connected and Recent are empty, so sections should only be "OBD adapters" and "Other devices (24)"
        assertEquals(2, sections.size)

        val obdSection = sections.firstOrNull { it.title == "OBD adapters" }
        assertNotNull("OBD adapters section must be present", obdSection)
        val obdNames = obdSection!!.items.map { it.name }
        assertEquals(listOf("MODAXE OBDII", "OBDII Bench"), obdNames)

        val otherSection = sections.firstOrNull { it.title.startsWith("Other devices") }
        assertNotNull("Other devices section must be present", otherSection)
        assertEquals("Other devices (24)", otherSection!!.title)
        assertEquals(24, otherSection.items.size)

        val otherNames = otherSection.items.map { it.name }
        assertTrue(otherNames.contains("XFW-BT"))
        assertTrue(otherNames.contains("Xcent"))
        assertTrue(otherNames.contains("JBL PARTYBOX 310"))
        assertTrue(otherNames.contains("My Skoda 0947"))
        assertTrue(otherNames.contains("Sony WH-1000XM4"))
        assertTrue(otherNames.contains("AirPods Pro"))
        assertFalse(otherNames.contains("MODAXE OBDII"))
        assertFalse(otherNames.contains("OBDII Bench"))
    }

    @Test
    fun `connected adapter is first and is not repeated in Recent`() {
        val connectedAddress = "AA:BB:CC:DD:EE:01"
        val recentAddress = "AA:BB:CC:DD:EE:02"

        val devices = listOf(
            AdapterEntry(connectedAddress, "OBDII Bench", isBonded = true),
            AdapterEntry(recentAddress, "MODAXE OBDII", isBonded = true),
            AdapterEntry("AA:BB:CC:DD:EE:03", "Vgate iCar Pro", isBonded = true)
        )

        val recentList = listOf(
            RecentAdapter(connectedAddress, "OBDII Bench", 5000L),
            RecentAdapter(recentAddress, "MODAXE OBDII", 4000L)
        )

        val sections = orderAdapters(
            entries = devices,
            connectedAddress = connectedAddress,
            recentList = recentList
        )

        // 1. First section must be "Connected"
        assertEquals("Connected", sections[0].title)
        assertEquals(1, sections[0].items.size)
        assertEquals(connectedAddress, sections[0].items[0].address)
        assertEquals("CONNECTED", sections[0].items[0].badge)

        // 2. Second section must be "Recent", not containing the connected adapter
        assertEquals("Recent", sections[1].title)
        assertEquals(1, sections[1].items.size)
        assertEquals(recentAddress, sections[1].items[0].address)
        assertEquals("PAIRED", sections[1].items[0].badge)
        assertNotNull(sections[1].items[0].subtitle)
        assertTrue(sections[1].items[0].subtitle!!.startsWith("Last used "))

        // 3. Third section is "OBD adapters"
        assertEquals("OBD adapters", sections[2].title)
        assertEquals(listOf("Vgate iCar Pro"), sections[2].items.map { it.name })
    }

    @Test
    fun `Recent is newest first and at most 3`() {
        val recentList = listOf(
            RecentAdapter("00:01", "Adapter 1", 1000L),
            RecentAdapter("00:05", "Adapter 5", 5000L),
            RecentAdapter("00:02", "Adapter 2", 2000L),
            RecentAdapter("00:04", "Adapter 4", 4000L),
            RecentAdapter("00:03", "Adapter 3", 3000L)
        )

        val sections = orderAdapters(
            entries = emptyList(),
            connectedAddress = null,
            recentList = recentList
        )

        val recentSection = sections.firstOrNull { it.title == "Recent" }
        assertNotNull(recentSection)
        assertEquals(3, recentSection!!.items.size)

        // Newest first: Adapter 5 (5000L), Adapter 4 (4000L), Adapter 3 (3000L)
        assertEquals("Adapter 5", recentSection.items[0].name)
        assertEquals("Adapter 4", recentSection.items[1].name)
        assertEquals("Adapter 3", recentSection.items[2].name)

        assertTrue(recentSection.items[0].subtitle!!.startsWith("Last used "))
        assertTrue(recentSection.items[1].subtitle!!.startsWith("Last used "))
        assertTrue(recentSection.items[2].subtitle!!.startsWith("Last used "))
    }

    @Test
    fun `speaker named SCAN BOX with class AUDIO_VIDEO goes to Other devices`() {
        val devices = listOf(
            AdapterEntry("11:22:33", "SCAN BOX", true, BluetoothMajorDeviceClass.AUDIO_VIDEO),
            AdapterEntry("44:55:66", "Vgate iCar Pro", true, null)
        )

        val sections = orderAdapters(
            entries = devices,
            connectedAddress = null,
            recentList = emptyList()
        )

        val obdSection = sections.first { it.title == "OBD adapters" }
        assertEquals(listOf("Vgate iCar Pro"), obdSection.items.map { it.name })

        val otherSection = sections.first { it.title.startsWith("Other devices") }
        assertEquals(listOf("SCAN BOX"), otherSection.items.map { it.name })
    }

    @Test
    fun `OBD-named stick that reports COMPUTER or PERIPHERAL class stays in OBD adapters`() {
        // Bench stick "OBDII Bench" (ESP32) reports class 0x02C110 = major COMPUTER.
        val devices = listOf(
            AdapterEntry("F0:24:F9:96:72:0A", "OBDII Bench", true, BluetoothMajorDeviceClass.COMPUTER),
            AdapterEntry("AA:30", "ELM327 v1.5", true, BluetoothMajorDeviceClass.PERIPHERAL),
            AdapterEntry("AA:20", "MacBook Pro", true, BluetoothMajorDeviceClass.COMPUTER)
        )

        val sections = orderAdapters(
            entries = devices,
            connectedAddress = null,
            recentList = emptyList()
        )

        val obdSection = sections.first { it.title == "OBD adapters" }
        assertEquals(listOf("ELM327 v1.5", "OBDII Bench"), obdSection.items.map { it.name })
        val otherSection = sections.first { it.title.startsWith("Other devices") }
        assertEquals(listOf("MacBook Pro"), otherSection.items.map { it.name })
    }

    @Test
    fun `all excluded device classes go to Other devices even with OBD keywords in name`() {
        val excludedClasses = listOf(
            BluetoothMajorDeviceClass.AUDIO_VIDEO,
            BluetoothMajorDeviceClass.PHONE,
            BluetoothMajorDeviceClass.WEARABLE,
            BluetoothMajorDeviceClass.IMAGING,
            BluetoothMajorDeviceClass.TOY
        )

        val devices = excludedClasses.mapIndexed { index, cls ->
            AdapterEntry("MAC:$index", "OBD Device $index", true, cls)
        }

        val sections = orderAdapters(
            entries = devices,
            connectedAddress = null,
            recentList = emptyList()
        )

        assertNull("OBD section must be null when all devices have excluded class", sections.firstOrNull { it.title == "OBD adapters" })
        val otherSection = sections.firstOrNull { it.title.startsWith("Other devices") }
        assertNotNull(otherSection)
        assertEquals(5, otherSection!!.items.size)
    }

    @Test
    fun `nearby OBD devices are ordered by rssi strongest first`() {
        val devices = listOf(
            // Paired OBD
            AdapterEntry("00:01", "Vgate Paired", isBonded = true, rssi = null),
            AdapterEntry("00:02", "Carista Paired", isBonded = true, rssi = null),

            // Nearby (unpaired) OBD with various rssi signals
            AdapterEntry("00:03", "OBDLink Weak", isBonded = false, rssi = -90),
            AdapterEntry("00:04", "Kiwi Strong", isBonded = false, rssi = -42),
            AdapterEntry("00:05", "Veepeak Medium", isBonded = false, rssi = -65)
        )

        val sections = orderAdapters(
            entries = devices,
            connectedAddress = null,
            recentList = emptyList()
        )

        val obdSection = sections.first { it.title == "OBD adapters" }
        assertEquals(5, obdSection.items.size)

        // Paired first (A-Z): Carista Paired, Vgate Paired
        assertEquals("Carista Paired", obdSection.items[0].name)
        assertEquals("PAIRED", obdSection.items[0].badge)

        assertEquals("Vgate Paired", obdSection.items[1].name)
        assertEquals("PAIRED", obdSection.items[1].badge)

        // Nearby next, strongest rssi first: Kiwi (-42), Veepeak (-65), OBDLink (-90)
        assertEquals("Kiwi Strong", obdSection.items[2].name)
        assertEquals("NEARBY", obdSection.items[2].badge)

        assertEquals("Veepeak Medium", obdSection.items[3].name)
        assertEquals("NEARBY", obdSection.items[3].badge)

        assertEquals("OBDLink Weak", obdSection.items[4].name)
        assertEquals("NEARBY", obdSection.items[4].badge)
    }

    @Test
    fun `empty sections are omitted`() {
        val devices = listOf(
            AdapterEntry("00:01", "OBDII Bench", isBonded = true)
        )

        val sections = orderAdapters(
            entries = devices,
            connectedAddress = null,
            recentList = emptyList()
        )

        assertEquals(1, sections.size)
        assertEquals("OBD adapters", sections[0].title)
    }

    @Test
    fun `new keywords MODAXE, VEEPEAK, KIWI are recognized as OBD candidates`() {
        assertTrue(isObdCandidate("MODAXE OBDII"))
        assertTrue(isObdCandidate("MODAXE SCANNER"))
        assertTrue(isObdCandidate("Veepeak OBDCheck BLE"))
        assertTrue(isObdCandidate("Kiwi 3 OBD"))
    }
}
