package com.Consnow.features.auth.data

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalAccountDataTest {

    private class FakePrefs(val map: MutableMap<String, Any?>) : SharedPreferences {
        override fun getAll(): MutableMap<String, *> = map
        override fun getString(key: String?, defValue: String?) = map[key] as String? ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?) =
            map[key] as MutableSet<String>? ?: defValues
        override fun getInt(key: String?, defValue: Int) = map[key] as Int? ?: defValue
        override fun getLong(key: String?, defValue: Long) = map[key] as Long? ?: defValue
        override fun getFloat(key: String?, defValue: Float) = map[key] as Float? ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean) = map[key] as Boolean? ?: defValue
        override fun contains(key: String?) = map.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private fun set(key: String?, value: Any?): SharedPreferences.Editor = apply { map[key!!] = value }
            override fun putString(key: String?, value: String?) = set(key, value)
            override fun putStringSet(key: String?, values: MutableSet<String>?) = set(key, values)
            override fun putInt(key: String?, value: Int) = set(key, value)
            override fun putLong(key: String?, value: Long) = set(key, value)
            override fun putFloat(key: String?, value: Float) = set(key, value)
            override fun putBoolean(key: String?, value: Boolean) = set(key, value)
            override fun remove(key: String?): SharedPreferences.Editor = apply { map.remove(key) }
            override fun clear(): SharedPreferences.Editor = apply { map.clear() }
            override fun commit() = true
            override fun apply() {}
        }
    }

    @Test fun `last moved time is removed and other keys stay`() {
        val prefs = FakePrefs(mutableMapOf("last_active_at" to "2026-12-08T10:00:00Z", "other" to "keep"))
        clearAccountPrefs(prefs)
        assertEquals(mapOf<String, Any?>("other" to "keep"), prefs.map)
    }
}
