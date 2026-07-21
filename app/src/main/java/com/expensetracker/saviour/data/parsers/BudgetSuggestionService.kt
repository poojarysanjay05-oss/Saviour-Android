package com.expensetracker.saviour.data.parsers

import com.expensetracker.saviour.data.models.Category

object BudgetSuggestionService {

    fun parseBudgetCommand(input: String, customCategories: List<Category>): Triple<String, String, Double>? {
        // "food budget 5000" / "set food budget 5k" / "budget for food 10k"
        val patterns = listOf(
            Regex("(?i)(?:set\\s+)?(\\w+)\\s+(?:monthly\\s+)?budget(?:\\s+(?:is|to|=|at))?\\s+(\\d+(?:\\.\\d+)?)(k)?"),
            Regex("(?i)budget\\s+for\\s+(\\w+)\\s+(\\d+(?:\\.\\d+)?)(k)?"),
        )
        val all = Category.allBuiltIn + customCategories
        for (re in patterns) {
            val m = re.find(input) ?: continue
            val catStr = m.groupValues[1].lowercase()
            val num = m.groupValues[2].toDoubleOrNull() ?: continue
            val isK = m.groupValues.getOrNull(3).equals("k", ignoreCase = true)
            val amount = if (isK) num * 1000 else num
            val cat = all.firstOrNull { it.name.lowercase() == catStr || it.id == catStr } ?: continue
            return Triple(cat.id, cat.name, amount)
        }
        return null
    }

    fun parseBudgetAmount(input: String): Double? {
        val cleaned = input.lowercase().replace(",", "").trim()
        val m = Regex("^(\\d+(?:\\.\\d+)?)(k)?\$").find(cleaned) ?: return null
        val num = m.groupValues[1].toDoubleOrNull() ?: return null
        return if (m.groupValues.getOrNull(2).equals("k", ignoreCase = true)) num * 1000 else num
    }
}
