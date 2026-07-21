package com.expensetracker.saviour.data.stores

import android.content.Context
import android.content.SharedPreferences

/**
 * Lightweight namespaced SharedPreferences wrapper.
 * Equivalent to UserDefaults on iOS, with per-user namespacing.
 */
class PreferenceStore(context: Context, name: String = "saviour_prefs") {
    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(name, Context.MODE_PRIVATE)

    fun getString(key: String): String? = prefs.getString(key, null)
    fun setString(key: String, value: String?) {
        prefs.edit().apply {
            if (value == null) remove(key) else putString(key, value)
        }.apply()
    }
    fun remove(key: String) { prefs.edit().remove(key).apply() }
    fun keys(prefix: String): List<String> =
        prefs.all.keys.filter { it.startsWith(prefix) }
}
