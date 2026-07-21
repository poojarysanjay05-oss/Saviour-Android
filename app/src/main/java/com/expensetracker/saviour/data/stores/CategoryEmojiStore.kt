package com.expensetracker.saviour.data.stores

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

class CategoryEmojiStore(context: Context) {
    private val prefs = PreferenceStore(context)
    private val key = "customCategoryEmojis"

    val overrides = mutableStateMapOf<String, String>()

    init { load() }

    private fun load() {
        val raw = prefs.getString(key) ?: return
        runCatching { Json.decodeFromString(MapSerializer(String.serializer(), String.serializer()), raw) }
            .getOrNull()?.let { decoded -> decoded.forEach { (k, v) -> overrides[k] = v } }
    }

    private fun save() {
        prefs.setString(key, Json.encodeToString(MapSerializer(String.serializer(), String.serializer()), overrides.toMap()))
    }
}
