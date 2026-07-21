package com.expensetracker.saviour.data.parsers

import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.models.Expense
import com.expensetracker.saviour.data.models.TransactionType
import java.math.BigDecimal
import java.util.Date
import java.util.UUID

enum class PaymentSource(val display: String) {
    GPAY("GPay"),
    PHONEPE("PhonePe"),
    PAYTM("Paytm"),
    CASH("Cash"),
    BANK_TRANSFER("Bank Transfer"),
}

data class IndiaParseResult(
    val expense: Expense,
    val paymentSource: PaymentSource?,
)

object IndiaExpenseParser {

    fun parse(input: String, customCategories: List<Category> = emptyList()): IndiaParseResult? {
        val lower = input.lowercase().trim()
        parseUPI(lower, customCategories)?.let { return it }
        parseCash(lower, customCategories)?.let { return it }
        parseKnownMerchant(lower, input)?.let { return it }
        parseIndianTerm(lower, customCategories)?.let { return it }
        return null
    }

    private val upiPrefixes: List<Pair<String, PaymentSource>> = listOf(
        "gpay to " to PaymentSource.GPAY,
        "gpay "    to PaymentSource.GPAY,
        "google pay to " to PaymentSource.GPAY,
        "google pay "    to PaymentSource.GPAY,
        "phonepe to " to PaymentSource.PHONEPE,
        "phonepe "    to PaymentSource.PHONEPE,
        "phone pe "   to PaymentSource.PHONEPE,
        "paytm to " to PaymentSource.PAYTM,
        "paytm "    to PaymentSource.PAYTM,
        "upi to " to PaymentSource.GPAY,
        "upi "    to PaymentSource.GPAY,
    )

    private fun parseUPI(lower: String, customCategories: List<Category>): IndiaParseResult? {
        for ((prefix, source) in upiPrefixes) {
            if (!lower.startsWith(prefix)) continue
            val rest = lower.removePrefix(prefix)
            val (title, amount) = splitTitleAmount(rest) ?: continue
            if (title.isEmpty()) continue
            val category = MerchantMapping.inferCategory(title)
                .let { if (it == Category.other) inferFromCustom(title, customCategories) else it }
            return IndiaParseResult(
                expense = Expense(
                    id = UUID.randomUUID().toString(),
                    title = title.titleCased(),
                    amount = amount,
                    category = category,
                    createdAtEpochMs = Date().time,
                    type = TransactionType.expense,
                ),
                paymentSource = source,
            )
        }
        return null
    }

    private fun parseCash(lower: String, customCategories: List<Category>): IndiaParseResult? {
        if (!lower.startsWith("cash ")) return null
        val rest = lower.removePrefix("cash ")
        val (title, amount) = splitTitleAmount(rest) ?: return null
        if (title.isEmpty()) return null
        val category = MerchantMapping.inferCategory(title)
            .let { if (it == Category.other) inferFromCustom(title, customCategories) else it }
        return IndiaParseResult(
            expense = Expense(
                id = UUID.randomUUID().toString(),
                title = title.titleCased(),
                amount = amount,
                category = category,
                createdAtEpochMs = Date().time,
                type = TransactionType.expense,
            ),
            paymentSource = PaymentSource.CASH,
        )
    }

    private fun parseKnownMerchant(lower: String, original: String): IndiaParseResult? {
        val cat = MerchantMapping.inferCategory(lower)
        if (cat == Category.other) return null
        val amount = ExpenseParser.parseAmount(lower) ?: return null
        if (amount.signum() <= 0) return null
        val title = ExpenseParser.cleanTitle(original)
        return IndiaParseResult(
            expense = Expense(
                id = UUID.randomUUID().toString(),
                title = title.titleCased(),
                amount = amount,
                category = cat,
                createdAtEpochMs = Date().time,
                type = TransactionType.expense,
            ),
            paymentSource = null,
        )
    }

    /** "chai 30", "auto 50", "metro 60", etc. */
    private fun parseIndianTerm(lower: String, customCategories: List<Category>): IndiaParseResult? {
        val amount = ExpenseParser.parseAmount(lower) ?: return null
        if (amount.signum() <= 0) return null
        // Use number-stripped text (before filler removal) for category inference
        val stripped = lower.replace(Regex("\\d+(?:\\.\\d+)?\\s*k?"), "").trim()
        val cat = MerchantMapping.inferCategory(stripped)
            .let { if (it == Category.other) inferFromCustom(stripped, customCategories) else it }
        if (cat == Category.other) return null
        val title = ExpenseParser.cleanTitle(lower)
        return IndiaParseResult(
            expense = Expense(
                id = UUID.randomUUID().toString(),
                title = title.titleCased(),
                amount = amount,
                category = cat,
                createdAtEpochMs = Date().time,
                type = TransactionType.expense,
            ),
            paymentSource = null,
        )
    }

    private fun inferFromCustom(title: String, customCategories: List<Category>): Category {
        for (c in customCategories) if (title.contains(c.name.lowercase())) return c
        return Category.other
    }

    private fun splitTitleAmount(s: String): Pair<String, BigDecimal>? {
        val amount = ExpenseParser.parseAmount(s) ?: return null
        if (amount.signum() <= 0) return null
        val title = ExpenseParser.cleanTitle(s)
        return title to amount
    }
}

private fun String.titleCased(): String = split(" ").joinToString(" ") { w ->
    w.lowercase().replaceFirstChar { it.titlecase() }
}
