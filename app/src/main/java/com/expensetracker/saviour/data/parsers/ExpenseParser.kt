package com.expensetracker.saviour.data.parsers

import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.models.Expense
import com.expensetracker.saviour.data.models.TransactionType
import java.math.BigDecimal
import java.util.Date
import java.util.UUID

/**
 * Generic "title amount" expense parser. The India parser falls back to this for
 * non-Indian inputs. Mirrors ExpenseParser used by ExpenseModels.swift on iOS.
 */
object ExpenseParser {

    fun parse(input: String, customCategories: List<Category> = emptyList()): Expense? {
        val amount = parseAmount(input) ?: return null
        if (amount.signum() <= 0) return null
        // Use full stripped text for category inference (more keyword surface)
        val stripped = input
            .replace(Regex("(?i)(₹|rs\\.?|inr)\\s*\\d+(?:[,.]\\d+)?k?"), "")
            .replace(Regex("\\b\\d+(?:[,.]\\d+)?k?\\b"), "")
            .trim()
        val title = cleanTitle(input)
        val cat = MerchantMapping.inferCategory(stripped)
            .let { if (it == Category.other) {
                customCategories.firstOrNull { c -> stripped.lowercase().contains(c.name.lowercase()) } ?: Category.other
            } else it }
        return Expense(
            id = UUID.randomUUID().toString(),
            title = title.titleCased(),
            amount = amount,
            category = cat,
            createdAtEpochMs = Date().time,
            type = TransactionType.expense,
        )
    }

    /**
     * Strips currency symbols, numbers, and Hindi/English filler words from
     * natural-language / voice input, returning at most 3 meaningful words.
     *
     * "₹5 petrol Bhara Maine scooter mein" → "Petrol Scooter"
     * "zomato 450 for dinner"              → "Zomato"
     */
    fun cleanTitle(raw: String): String {
        val fillers = setOf(
            // Hindi pronouns & postpositions
            "maine", "meine", "mene", "mein", "me", "ka", "ke", "ki",
            "ko", "se", "pe", "par", "ne", "hi", "bhi", "jo", "toh",
            // Hindi verbs / participles
            "bhara", "bhare", "bharke", "diya", "diye", "liya", "liye",
            "kiya", "kiye", "kara", "kare", "dala", "dale", "hua", "hui",
            "hue", "hai", "hain", "tha", "thi",
            // Hindi possessives / misc
            "mera", "meri", "mere", "apna", "apni", "apne",
            "yeh", "ye", "woh", "wo", "aur", "ek", "isko", "usko",
            // English fillers
            "for", "on", "at", "a", "an", "my", "to", "i", "in", "of",
            "from", "with", "some", "this", "that", "it", "is", "was",
            "spent", "spend", "paid", "pay", "bought", "buy",
            "got", "get", "used", "use", "took", "take", "had", "have",
            "done", "do", "did", "the"
        )
        return raw
            .replace(Regex("(?i)(₹|rs\\.?|inr)\\s*\\d+(?:[,.]\\d+)?k?"), "")
            .replace(Regex("\\b\\d+(?:[,.]\\d+)?k?\\b"), "")
            .replace(Regex("[^a-zA-Z\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 }
            .filter { it.lowercase() !in fillers }
            .take(3)
            .joinToString(" ")
            .trim()
            .ifEmpty { "Expense" }
    }

    /** Extracts the first plausible number, honouring k/K (×1000). */
    fun parseAmount(text: String): BigDecimal? {
        val cleaned = text.lowercase()
            .replace("₹", "")
            .replace(Regex("rs\\.?"), "")
            .replace(Regex("inr\\.?"), "")
            .replace(",", "")
            .trim()
        val m = Regex("([0-9]+(?:\\.[0-9]+)?)(k)?").find(cleaned) ?: return null
        val number = m.groupValues[1].toDoubleOrNull() ?: return null
        val multiplier = if (m.groupValues[2].equals("k", ignoreCase = true)) 1000.0 else 1.0
        return BigDecimal.valueOf(number * multiplier)
    }

    /** "delete coffee" / "remove uber" → (title) for fuzzy match. */
    fun parseDeleteRequest(input: String): String? {
        val verbs = listOf("delete", "remove", "undo", "erase")
        val lower = input.lowercase().trim()
        for (v in verbs) {
            if (lower.startsWith("$v ")) return lower.removePrefix("$v ").trim()
            if (lower == v) return ""
        }
        return null
    }
}

private fun String.titleCased(): String = split(" ").joinToString(" ") { w ->
    w.lowercase().replaceFirstChar { it.titlecase() }
}
