package com.spectraq.app.obd.bluetooth

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

interface RecentAdapterStore {
    fun getRecentAdapters(): List<RecentAdapter>
    fun addRecentAdapter(address: String, name: String, timestampMs: Long)
    fun addRecentAdapter(adapter: RecentAdapter) {
        addRecentAdapter(adapter.address, adapter.name, adapter.lastConnectedAtMs)
    }
}

class SharedPreferencesRecentAdapterStore(
    private val prefs: SharedPreferences
) : RecentAdapterStore {

    constructor(context: Context, prefsName: String = PREFS_NAME) : this(
        context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    )

    companion object {
        const val PREFS_NAME = "spectraq_bluetooth"
        const val KEY_RECENT_ADAPTERS = "recent_adapters"
        const val MAX_RECENT_ADAPTERS = 5

        fun serialize(list: List<RecentAdapter>): String {
            val array = JSONArray()
            for (item in list) {
                val obj = JSONObject()
                obj.put("address", item.address)
                obj.put("name", item.name)
                obj.put("lastConnectedAtMs", item.lastConnectedAtMs)
                array.put(obj)
            }
            return array.toString()
        }

        fun deserialize(jsonString: String): List<RecentAdapter> {
            if (jsonString.isBlank()) return emptyList()
            val list = mutableListOf<RecentAdapter>()
            try {
                val array = JSONArray(jsonString)
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    list.add(
                        RecentAdapter(
                            address = obj.optString("address", ""),
                            name = obj.optString("name", ""),
                            lastConnectedAtMs = obj.optLong("lastConnectedAtMs", 0L)
                        )
                    )
                }
            } catch (_: Exception) {
                return emptyList()
            }
            return list
        }
    }

    override fun getRecentAdapters(): List<RecentAdapter> {
        val json = prefs.getString(KEY_RECENT_ADAPTERS, null) ?: return emptyList()
        return deserialize(json)
    }

    override fun addRecentAdapter(address: String, name: String, timestampMs: Long) {
        val current = getRecentAdapters().toMutableList()
        current.removeAll { it.address.equals(address, ignoreCase = true) }
        current.add(0, RecentAdapter(address = address, name = name, lastConnectedAtMs = timestampMs))
        val trimmed = current.take(MAX_RECENT_ADAPTERS)
        prefs.edit().putString(KEY_RECENT_ADAPTERS, serialize(trimmed)).apply()
    }
}

/**
 * In-memory fake implementation of RecentAdapterStore for unit testing without Android stubs.
 */
class FakeRecentAdapterStore(
    private val maxCapacity: Int = 5
) : RecentAdapterStore {
    private val adapters = mutableListOf<RecentAdapter>()

    override fun getRecentAdapters(): List<RecentAdapter> = adapters.toList()

    override fun addRecentAdapter(address: String, name: String, timestampMs: Long) {
        adapters.removeAll { it.address.equals(address, ignoreCase = true) }
        adapters.add(0, RecentAdapter(address = address, name = name, lastConnectedAtMs = timestampMs))
        if (adapters.size > maxCapacity) {
            val trimmed = adapters.take(maxCapacity)
            adapters.clear()
            adapters.addAll(trimmed)
        }
    }

    fun clear() {
        adapters.clear()
    }
}
