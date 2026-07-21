package com.expensetracker.saviour.data.sms

import com.expensetracker.saviour.data.models.Category
import java.math.BigDecimal

/** Whether the SMS describes money leaving or entering the account. */
enum class SmsTransactionType { debit, credit, unknown }

/** Which stage of the pipeline produced the final result. */
enum class ParseSource { regex, gemini }

/**
 * Fully-structured representation of a parsed bank/UPI transaction SMS.
 *
 * Confidence scoring (0–100):
 *   +30 — amount extracted
 *   +30 — merchant extracted
 *   +20 — debit keyword found
 *   +10 — account (last 4–6 digits) found
 *   +10 — reference/transaction number found
 *
 * When confidence < 70, [TransactionDetectionEngine] attempts Gemini enrichment
 * to fill in missing fields before returning a result.
 */
data class ParsedTransaction(
    val type: SmsTransactionType,
    val amount: BigDecimal,
    /** Last 4–6 digits of the account or card number, e.g. "4065". */
    val account: String?,
    /** Payee or merchant name, title-cased. Empty string if unknown. */
    val merchant: String,
    /** Raw date string extracted from SMS, e.g. "01Jun26". */
    val date: String?,
    /** Reference or UPI transaction number. */
    val reference: String?,
    val category: Category,
    /** Extraction confidence, 0–100. */
    val confidence: Int,
    val rawSms: String,
    val source: ParseSource = ParseSource.regex,
) {
    /**
     * Bridge to the existing [DetectedTransaction] model used by
     * [ExpenseSuggestionService]. Keeps backward compatibility while the
     * rest of the codebase migrates to [ParsedTransaction].
     */
    fun toDetectedTransaction() = DetectedTransaction(
        amount = amount,
        merchant = merchant.ifBlank { "Others" },
        category = category,
        rawSms = rawSms,
        source = SmsTransactionSource,
        confidence = confidence / 100f,
    )
}
