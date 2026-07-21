package com.expensetracker.saviour.data.parsers

import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.models.TransactionType
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ParsedSMSTransaction(
    val amount: BigDecimal,
    val type: TransactionType,
    val merchant: String,
    val category: Category,
    val date: Date,
    val rawText: String,
)

/**
 * Pure-Kotlin port of SMSTransactionParser.swift. Operates only on text the user
 * pastes/types into chat — Android doesn't allow background SMS reads without
 * special user-granted permissions, and we deliberately don't ask for those.
 */
object SMSTransactionParser {

    private val transactionSignals = listOf(
        "debited", "credited", "upi", "neft", "imps", "rtgs",
        "a/c", "acct", "txn", "trxn", "avl bal", "available balance",
        "transaction", "payment", "transferred", "spent",
    )

    private val CC_BILL_PAYMENT_PATTERNS = listOf(
        Regex("""(?i)credit\s*card\s+bill"""),
        Regex("""(?i)towards\s+(?:your\s+)?credit\s*card"""),
        Regex("""(?i)(?:payment|paid)\s+(?:for|towards)\s+(?:your\s+)?(?:credit\s*card|cc\b)"""),
        Regex("""(?i)cc\s+bill"""),
        Regex("""(?i)credit\s*card\s+payment\s+(?:of|is|was|has)\b"""),
        Regex("""(?i)bill\s+payment\s+(?:for|towards|of)\s+(?:your\s+)?(?:credit\s*card|cc)\b"""),
        Regex("""(?i)your\s+credit\s*card\s+(?:has\s+been\s+paid|payment\s+(?:is|was|has))"""),
        Regex("""(?i)autopay\s+(?:for|towards)\s+(?:your\s+)?(?:credit\s*card|cc)\b"""),
    )

    // Strong bank-specific tokens that appear in real transaction SMS but never in promo SMS.
    // If a URL is present but at least one of these tokens is also present, it's a
    // genuine bank alert (e.g. SBI / HDFC dispute links), not a marketing message.
    // NOTE: " ending " has a leading space to match "card ending 3982" but NOT "spending".
    private val strongBankTokens = listOf(
        "a/c", "acct", "txn", "trxn", " ending ", "ref no", "upi ref",
        "neft", "imps", "rtgs", "avl bal", "avbl bal",
    )

    private val WALLET_LOAD_SIGNALS = listOf(
        "loaded with rs", "loaded with inr", "loaded with ₹",
        "is loaded with", "card loaded", "wallet loaded",
        "wallet recharged", "topped up", "top-up successful",
        "topup successful", "recharge successful",
    )

    fun looksLikeTransaction(text: String): Boolean {
        if (SMSBillParser.looksLikeBillReminder(text)) return false
        if (CC_BILL_PAYMENT_PATTERNS.any { it.containsMatchIn(text) }) return false
        if (WALLET_LOAD_SIGNALS.any { text.lowercase().contains(it) }) return false
        val lower = text.lowercase()
        // URLs signal promo/marketing SMS — UNLESS a strong bank token is also present
        // (e.g. SBI credit card alerts include a dispute URL but also say "Trxn." and "ending XXXX").
        if ((lower.contains("http://") || lower.contains("https://")) &&
            strongBankTokens.none { lower.contains(it) }) return false
        val hasAmountIndicator = lower.contains("rs.") || lower.contains("rs ") ||
                lower.contains("inr ") || lower.contains("inr.") || text.contains("₹")
        if (!hasAmountIndicator) return false
        return transactionSignals.any { lower.contains(it) }
    }

    fun detect(text: String): ParsedSMSTransaction? {
        val trimmed = text.trim()
        if (!looksLikeTransaction(trimmed)) return null
        val amount = extractAmount(trimmed) ?: return null
        if (amount.signum() <= 0) return null

        val type = extractType(trimmed)
        val merchant = extractMerchant(trimmed)
        val category = MerchantMapping.bestCategory(merchant = merchant, smsText = trimmed)
        val date = extractDate(trimmed)

        return ParsedSMSTransaction(
            amount = amount,
            type = type,
            merchant = merchant.ifEmpty { "Unknown" },
            category = category,
            date = date,
            rawText = trimmed,
        )
    }

    // ---- Date ----

    private fun extractDate(text: String): Date {
        val patterns = listOf(
            "\\b(\\d{2}-\\d{2}-\\d{4})\\b"  to "dd-MM-yyyy",
            "\\b(\\d{2}/\\d{2}/\\d{4})\\b"  to "dd/MM/yyyy",
            "\\b(\\d{2}-[A-Za-z]{3}-\\d{4})\\b" to "dd-MMM-yyyy",
            "\\b(\\d{2}-[A-Za-z]{3}-\\d{2})\\b" to "dd-MMM-yy",
            "\\b(\\d{2}/\\d{2}/\\d{2})\\b"  to "dd/MM/yy",
            "\\b(\\d{2}[A-Za-z]{3}\\d{4})\\b" to "ddMMMyyyy",
            "\\b(\\d{2}[A-Za-z]{3}\\d{2})\\b" to "ddMMMyy",
        )
        for ((re, fmt) in patterns) {
            val m = Regex(re, RegexOption.IGNORE_CASE).find(text) ?: continue
            val captured = m.groupValues.getOrNull(1) ?: continue
            val df = SimpleDateFormat(fmt, Locale.US)
            df.parse(captured)?.let { return it }
        }
        return Date()
    }

    // ---- Amount ----

    private fun extractAmount(text: String): BigDecimal? {
        // Looks for "rs", "inr" or "₹" followed by a number.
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

    private fun extractType(text: String): TransactionType {
        val lower = text.lowercase()
        return when {
            lower.contains("credited") || lower.contains("received") || lower.contains("refund") -> TransactionType.income
            else -> TransactionType.expense
        }
    }

    private fun extractMerchant(text: String): String {
        val patterns = listOf(
            // "spent on Blinkit using/via/at/through"
            Regex("(?i)\\bspent\\s+on\\s+([A-Za-z0-9][A-Za-z0-9 .&-]{1,39})\\s+(?:using|via|at|through)\\b"),
            // "paid to Merchant via/on/for"
            Regex("(?i)\\bpaid\\s+to\\s+([A-Za-z0-9][A-Za-z0-9 .&-]{1,39})\\s+(?:via|on|for)\\b"),
            // "for payee Merchant for/on/ref"
            Regex("(?i)\\bfor\\s+payee\\s+([A-Za-z0-9][A-Za-z0-9 .&-]{1,39})\\s+(?:for|on|ref)\\b"),
            // "at/to Merchant"
            Regex("(?i)\\b(?:at|to)\\s+([A-Za-z0-9 .&-]{3,40})"),
            // "Merchant/UPI"
            Regex("(?i)\\b([A-Z][A-Z0-9 .&-]{2,40})/UPI"),
        )
        for (p in patterns) {
            val m = p.find(text) ?: continue
            val cap = m.groupValues.getOrNull(1)?.trim() ?: continue
            if (cap.length >= 2) return cap.titleCased()
        }
        return ""
    }
}

private fun String.titleCased(): String = split(" ").joinToString(" ") { w ->
    w.lowercase().replaceFirstChar { it.titlecase() }
}
