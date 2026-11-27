package com.spectraq.app.obd.bluetooth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentAdapterStoreTest {

    @Test
    fun `store keeps at most 5, newest first`() {
        val store = FakeRecentAdapterStore(maxCapacity = 5)

        store.addRecentAdapter("MAC-1", "Adapter 1", 1000L)
        store.addRecentAdapter("MAC-2", "Adapter 2", 2000L)
        store.addRecentAdapter("MAC-3", "Adapter 3", 3000L)
        store.addRecentAdapter("MAC-4", "Adapter 4", 4000L)
        store.addRecentAdapter("MAC-5", "Adapter 5", 5000L)
        store.addRecentAdapter("MAC-6", "Adapter 6", 6000L)

        val list = store.getRecentAdapters()
        assertEquals(5, list.size)

        // Newest first: MAC-6 down to MAC-2; MAC-1 is dropped
        assertEquals("MAC-6", list[0].address)
        assertEquals("MAC-5", list[1].address)
        assertEquals("MAC-4", list[2].address)
        assertEquals("MAC-3", list[3].address)
        assertEquals("MAC-2", list[4].address)
    }

    @Test
    fun `adding already existing adapter moves it to front with updated timestamp and name`() {
        val store = FakeRecentAdapterStore(maxCapacity = 5)

        store.addRecentAdapter("MAC-1", "Adapter Old", 1000L)
        store.addRecentAdapter("MAC-2", "Adapter 2", 2000L)
        store.addRecentAdapter("MAC-1", "Adapter New", 5000L)

        val list = store.getRecentAdapters()
        assertEquals(2, list.size)

        assertEquals("MAC-1", list[0].address)
        assertEquals("Adapter New", list[0].name)
        assertEquals(5000L, list[0].lastConnectedAtMs)

        assertEquals("MAC-2", list[1].address)
        assertEquals(2000L, list[1].lastConnectedAtMs)
    }

    @Test
    fun `JSON serialization and deserialization handles recent adapters correctly`() {
        val original = listOf(
            RecentAdapter("00:11:22:33:44:55", "MODAXE OBDII", 1728871800000L),
            RecentAdapter("AA:BB:CC:DD:EE:FF", "OBDII Bench", 1728870000000L)
        )

        val json = SharedPreferencesRecentAdapterStore.serialize(original)
        assertTrue(json.contains("MODAXE OBDII"))
        assertTrue(json.contains("00:11:22:33:44:55"))

        val deserialized = SharedPreferencesRecentAdapterStore.deserialize(json)
        assertEquals(2, deserialized.size)
        assertEquals("00:11:22:33:44:55", deserialized[0].address)
        assertEquals("MODAXE OBDII", deserialized[0].name)
        assertEquals(1728871800000L, deserialized[0].lastConnectedAtMs)

        assertEquals("AA:BB:CC:DD:EE:FF", deserialized[1].address)
        assertEquals("OBDII Bench", deserialized[1].name)
        assertEquals(1728870000000L, deserialized[1].lastConnectedAtMs)
    }
}
