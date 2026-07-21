package com.expensetracker.saviour.data.sms

import android.util.Log
import java.math.BigDecimal

/**
 * Full SMS detection pipeline — orchestrates filtering, extraction, confidence
 * scoring, Gemini enrichment, and category classification.
 *
 * Pipeline stages:
 *   1. Filter  — reject OTPs, promos, credits, non-transactional text
 *   2. Extract — amount, type, merchant, account, reference, date via [TransactionExtractor]
 *   3. Score   — confidence 0–100 based on what was extracted
 *   4. Enrich  — if confidence < [GEMINI_THRESHOLD], call Gemini to fill gaps
 *   5. Classify — merchant → category via [MerchantClassifier] (learned → DB → Gemini → other)
 *   6. Return  — [ParsedTransaction] or null if amount missing or score < [MIN_CONFIDENCE]
 *
 * @param classifier       Category classifier (includes learned-mapping lookup).
 * @param geminiAnalyzer   Optional Gemini enricher; null disables Gemini entirely.
 */
class TransactionDetectionEngine(
    private val classifier: MerchantClassifier,
    private val geminiAnalyzer: GeminiSmsAnalyzer? = null,
) {

    companion object {
        private const val TAG = "TransactionDetectionEngine"

        /** Minimum confidence to surface a result at all (amount must be present = 30). */
        const val MIN_CONFIDENCE = 30

        /** Below this, Gemini enrichment is attempted to fill missing fields. */
        const val GEMINI_THRESHOLD = 70
    }

    /**
     * Run the full pipeline on [smsBody].
     *
     * Returns null when:
     *   - Message is an OTP, promotional, or credit
     *   - No amount could be extracted
     *   - Confidence < [MIN_CONFIDENCE]
     */
    suspend fun detect(smsBody: String): ParsedTransaction? {
        val text = smsBody.trim()
        if (text.isEmpty()) return null

        // ── Stage 1: Filter ───────────────────────────────────────────────────
        if (TransactionExtractor.isOtp(text)) {
            Log.d(TAG, "Skipped — OTP")
            return null
        }
        if (TransactionExtractor.isPromotional(text)) {
            Log.d(TAG, "Skipped — promotional")
            return null
        }
        if (TransactionExtractor.isCredit(text)) {
            Log.d(TAG, "Skipped — credit/refund")
            return null
        }
        if (TransactionExtractor.isFailedTransaction(text)) {
            Log.d(TAG, "Skipped — failed/declined/reversed transaction")
            return null
        }
        if (TransactionExtractor.isBillReminder(text)) {
            Log.d(TAG, "Skipped — bill-due reminder, not a completed transaction")
            return null
        }
        if (TransactionExtractor.isCreditCardBillPayment(text)) {
            Log.d(TAG, "Skipped — credit card bill payment, not an individual expense")
            return null
        }
        if (TransactionExtractor.isWalletLoad(text)) {
            Log.d(TAG, "Skipped — wallet/prepaid card top-up, not an expense")
            return null
        }
        if (!TransactionExtractor.isTransactional(text)) {
            Log.d(TAG, "Skipped — not transactional")
            return null
        }

        // ── Stage 2: Extract ──────────────────────────────────────────────────
        val type      = TransactionExtractor.extractTransactionType(text)
        val amount    = TransactionExtractor.extractAmount(text)
        var merchant  = TransactionExtractor.extractMerchant(text)
        var account   = TransactionExtractor.extractAccount(text)
        var reference = TransactionExtractor.extractReference(text)
        var date      = TransactionExtractor.extractDate(text)

        if (amount == null || amount <= BigDecimal.ZERO) {
            Log.d(TAG, "Skipped — no valid amount")
            return null
        }

        // ── Stage 3: Score ────────────────────────────────────────────────────
        val confidence = TransactionExtractor.computeConfidence(
            amount    = amount,
            merchant  = merchant,
            type      = type,
            account   = account,
            reference = reference,
            rawText   = text,
        )
        Log.d(TAG, "Confidence: $confidence | amount=$amount merchant='$merchant' account=$account ref=$reference")

        if (confidence < MIN_CONFIDENCE) {
            Log.d(TAG, "Skipped — confidence $confidence < $MIN_CONFIDENCE")
            return null
        }

        // ── Stage 4: Gemini enrichment (low-confidence only) ──────────────────
        var source = ParseSource.regex
        if (confidence < GEMINI_THRESHOLD) {
            val gemini = runCatching {
                geminiAnalyzer?.analyze(text)
            }.getOrNull()

            if (gemini != null) {
                source = ParseSource.gemini
                // Only fill fields that regex failed to extract
                if (merchant.isBlank() && !gemini.merchant.isNullOrBlank()) merchant = gemini.merchant
                if (account == null   && !gemini.account.isNullOrBlank())   account  = gemini.account
                if (reference == null && !gemini.reference.isNullOrBlank()) reference = gemini.reference
                if (date == null      && !gemini.date.isNullOrBlank())      date     = gemini.date
                Log.d(TAG, "Gemini enriched: merchant='$merchant' account=$account ref=$reference")
            }
        }

        // ── Stage 5: Classify ─────────────────────────────────────────────────
        val category = classifier.classify(
            merchant   = merchant,
            smsText    = text,
            confidence = confidence,
        )

        return ParsedTransaction(
            type      = type,
            amount    = amount,
            account   = account,
            merchant  = merchant,
            date      = date,
            reference = reference,
            category  = category,
            confidence = confidence,
            rawSms    = text,
            source    = source,
        )
    }
}
