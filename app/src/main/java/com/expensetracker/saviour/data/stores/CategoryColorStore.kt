package com.expensetracker.saviour.data.stores

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color
import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.ui.theme.ThemeColors
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

class CategoryColorStore(context: Context) {
    private val prefs = PreferenceStore(context)
    private val key = "customCategoryColors"

    val overrides = mutableStateMapOf<String, String>()

    init { load() }

    /** Returns the color for [category], using live [themeColors] for theme-aware defaults. */
    fun color(category: Category, themeColors: ThemeColors): Color {
        overrides[category.id]?.let { hex -> hexToColor(hex)?.let { return it } }
        return when (category.id) {
            "food"          -> themeColors.FoodPastel
            "transport"     -> themeColors.TransportPastel
            "shopping"      -> themeColors.ShoppingPastel
            "entertainment" -> themeColors.EntertainmentPastel
            "bills"         -> themeColors.BillsPastel
            "health"        -> themeColors.HealthPastel
            "groceries"     -> themeColors.GroceriesPastel
            "other"         -> themeColors.OtherPastel
            else            -> Color(0xFFE0E0E0)
        }
    }

    fun setColor(color: Color, category: Category) {
        overrides[category.id] = colorToHex(color)
        save()
    }

    fun resetColor(category: Category) {
        overrides.remove(category.id)
        save()
    }

    fun isCustomised(category: Category): Boolean = overrides.containsKey(category.id)

    private fun hexToColor(hex: String): Color? {
        val cleaned = hex.trim().removePrefix("#")
        if (cleaned.length != 6) return null
        return runCatching { Color(android.graphics.Color.parseColor("#$cleaned")) }.getOrNull()
    }

    private fun colorToHex(c: Color): String {
        val argb = c.value.toLong()
        val r = (argb shr 48 and 0xFF).toInt()
        val g = (argb shr 32 and 0xFF).toInt()
        val b = (argb shr 16 and 0xFF).toInt()
        return String.format("%02X%02X%02X", r, g, b)
    }

    private fun load() {
        val raw = prefs.getString(key) ?: return
        runCatching { Json.decodeFromString(MapSerializer(String.serializer(), String.serializer()), raw) }
            .getOrNull()?.let { decoded -> decoded.forEach { (k, v) -> overrides[k] = v } }
    }

    private fun save() {
        prefs.setString(key, Json.encodeToString(MapSerializer(String.serializer(), String.serializer()), overrides.toMap()))
    }
}
