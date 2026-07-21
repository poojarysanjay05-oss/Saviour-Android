package com.expensetracker.saviour.data.parsers

import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ParsedBillReminder(
    val billerName: String,
    val amount: BigDecimal,
    val dueDate: Date?,
    val rawText: String,
)

/**
 * Detects bill-due / payment-reminder SMS messages (e.g. Airtel, BSNL, credit card bills).
 * Distinct from [SMSTransactionParser] which handles completed debit/credit transactions.
 */
object SMSBillParser {

    private val dueSignals = listOf(
        "is due for payment",
        "due for payment",
        "bill is due",
        "payment is due",
        "minimum amount due",
        "minimum due",
        "is overdue",
        "outstanding amount",
        "amount due",
        "due on",
        "due by",
        "payment due",
    )

    fun looksLikeBillReminder(text: String): Boolean {
        val lower = text.lowercase()
        val hasAmount = lower.contains("rs") || lower.contains("inr") || text.contains("₹")
        if (!hasAmount) return false
        return dueSignals.any { lower.contains(it) }
    }

    fun detect(text: String): ParsedBillReminder? {
        val trimmed = text.trim()
        if (!looksLikeBillReminder(trimmed)) return null
        val amount = extractAmount(trimmed) ?: return null
        if (amount.signum() <= 0) return null
        val billerName = extractBillerName(trimmed)
        val dueDate = extractDueDate(trimmed)
        return ParsedBillReminder(
            billerName = billerName.ifEmpty { "Bill" },
            amount = amount,
            dueDate = dueDate,
            rawText = trimmed,
        )
    }

    // ---- Helpers ----

    private fun extractAmount(text: String): BigDecimal? {
        val patterns = listOf(
            "(?i)(?:rs\\.?|inr\\.?)\\s*([0-9]+(?:,[0-9]+)*(?:\\.[0-9]+)?)",
            "₹\\s*([0-9]+(?:,[0-9]+)*(?:\\.[0-9]+)?)",
        )
        for (p in patterns) {
            val m = Regex(p).find(text) ?: continue
            val raw = m.groupValues[1].replace(",", "")
            return runCatching { BigDecimal(raw) }.getOrNull()
        }
        return null
    }

    private fun extractBillerName(text: String): String {
        val patterns = listOf(
            Regex("(?i)[Yy]our\\s+(.+?)\\s+[Bb]ill\\s+(?:of|is|amount|due|for)"),
            Regex("(?i)[Yy]our\\s+(.+?)\\s+[Bb]ill\\b"),
        )
        for (p in patterns) {
            val m = p.find(text) ?: continue
            val raw = m.groupValues.getOrNull(1)?.trim() ?: continue
            if (raw.isNotEmpty() && raw.length <= 40) return raw
        }
        return ""
    }

    private fun extractDueDate(text: String): Date? {
        val patterns = listOf(
            "\\b(\\d{2}-[A-Za-z]{3}-\\d{2})\\b"  to "dd-MMM-yy",
            "\\b(\\d{2}-[A-Za-z]{3}-\\d{4})\\b"  to "dd-MMM-yyyy",
            "\\b(\\d{2}-\\d{2}-\\d{4})\\b"        to "dd-MM-yyyy",
            "\\b(\\d{2}/\\d{2}/\\d{4})\\b"        to "dd/MM/yyyy",
            "\\b(\\d{2}[A-Za-z]{3}\\d{4})\\b"     to "ddMMMyyyy",
            "\\b(\\d{2}[A-Za-z]{3}\\d{2})\\b"     to "ddMMMyy",
        )
        for ((re, fmt) in patterns) {
            val m = Regex(re, RegexOption.IGNORE_CASE).find(text) ?: continue
            val captured = m.groupValues.getOrNull(1) ?: continue
            val df = SimpleDateFormat(fmt, Locale.US)
            df.parse(captured)?.let { return it }
        }
        return null
    }
}
