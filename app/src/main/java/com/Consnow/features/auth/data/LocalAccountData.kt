package com.Consnow.features.auth.data

import android.content.SharedPreferences

/** Removes the signed-out account's values from the shared "consnow_prefs" file. */
fun clearAccountPrefs(prefs: SharedPreferences) {
    prefs.edit().remove("last_active_at").apply()
}
