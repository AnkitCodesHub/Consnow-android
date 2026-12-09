package com.Consnow.core.datastore

import android.content.Context

/** One yes/no flag that survives app restarts. */
interface FlagStore {
    fun isSet(): Boolean
    fun set()
}

class PrefsFlagStore(context: Context, private val key: String) : FlagStore {
    private val prefs = context.applicationContext.getSharedPreferences("consnow_notices", Context.MODE_PRIVATE)
    override fun isSet() = prefs.getBoolean(key, false)
    override fun set() { prefs.edit().putBoolean(key, true).apply() }
}
