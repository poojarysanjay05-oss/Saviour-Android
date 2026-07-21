package com.expensetracker.saviour.data.stores

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.expensetracker.saviour.data.models.Category
import kotlinx.serialization.json.Json
import java.util.UUID

class CategoryStore(context: Context) {
    private val prefs = PreferenceStore(context)
    private val legacyKey = "customCategories"

    private var userId: String? = null
    var customCategories by mutableStateOf<List<Category>>(emptyList())
        private set

    val all: List<Category> get() = Category.allBuiltIn + customCategories

    private val key: String? get() = userId?.let { "customCategories.$it" }

    fun configureForUser(uid: String) {
        if (uid == userId) return
        userId = uid
        load()
    }

    fun clearForSignedOutUser() {
        userId = null
        customCategories = emptyList()
    }

    fun addCategory(name: String, emoji: String) {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return
        if (all.any { it.name.equals(trimmedName, ignoreCase = true) }) return
        val finalEmoji = emoji.trim().take(1).ifEmpty { "📌" }
        customCategories = customCategories + Category(
            id = UUID.randomUUID().toString(),
            name = trimmedName,
            defaultEmoji = finalEmoji,
            isBuiltIn = false,
        )
        save()
    }

    fun deleteCategory(category: Category) {
        if (category.isBuiltIn) return
        customCategories = customCategories.filterNot { it.id == category.id }
        save()
    }

    fun updateCategory(category: Category, newName: String, newEmoji: String) {
        if (category.isBuiltIn) return
        val trimmedName = newName.trim()
        if (trimmedName.isEmpty()) return
        val finalEmoji = newEmoji.trim().take(1).ifEmpty { category.defaultEmoji }
        
        customCategories = customCategories.map {
            if (it.id == category.id) it.copy(name = trimmedName, defaultEmoji = finalEmoji)
            else it
        }
        save()
    }

    private fun load() {
        val k = key ?: return run { customCategories = emptyList() }
        val raw = prefs.getString(k)
        customCategories = if (raw == null) {
            prefs.remove(legacyKey)
            emptyList()
        } else {
            runCatching { Json.decodeFromString<List<Category>>(raw) }.getOrDefault(emptyList())
        }
    }

    private fun save() {
        val k = key ?: return
        prefs.setString(k, Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(Category.serializer()), customCategories))
    }
}
