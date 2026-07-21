package com.expensetracker.saviour.data.models

import kotlinx.serialization.Serializable

@Serializable
data class Category(
    val id: String,
    val name: String,
    val defaultEmoji: String,
    val isBuiltIn: Boolean,
    val iconRes: Int? = null,
) {
    companion object {
        val food          = Category("food",          "Food",          "🍔", true)
        val transport     = Category("transport",     "Transport",     "🚕", true)
        val shopping      = Category("shopping",      "Shopping",      "🛍️", true)
        val entertainment = Category("entertainment", "Entertainment", "🎭", true)
        val bills         = Category("bills",         "Bills",         "💸", true)
        val health        = Category("health",        "Health",        "🏥", true)
        val groceries     = Category("groceries",     "Groceries",     "🛒", true)
        val rent          = Category("rent",          "Rent",          "🏘️", true)
        val family        = Category("family",        "Family",        "👨‍👩‍👧‍👦", true)
        val pets          = Category("pets",          "Pets",          "🐾", true)
        val other         = Category("other",         "Other",         "✨", true)

        val allBuiltIn: List<Category> = listOf(
            food, groceries, transport, bills, rent,
            shopping, entertainment, health, family, pets, other
        )

        fun from(id: String): Category =
            allBuiltIn.firstOrNull { it.id == id.lowercase() } ?: other
    }
}
