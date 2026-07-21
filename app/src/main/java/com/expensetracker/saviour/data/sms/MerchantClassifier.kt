package com.expensetracker.saviour.data.sms

import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.parsers.MerchantMapping

/**
 * Four-stage category classification pipeline for a detected merchant.
 *
 * Priority (highest → lowest):
 *   1. **Learned mapping** — user explicitly corrected this merchant before.
 *      Stored in [MerchantLearningRepository]. Always wins.
 *   2. **Static merchant database** — [MerchantMapping] covers ~250 Indian
 *      merchants and keyword rules. Fast, offline, zero-latency.
 *   3. **Gemini fallback** — only attempted when the caller's [confidence]
 *      is below [GEMINI_CONFIDENCE_THRESHOLD]. Sends the raw SMS to the model
 *      for category inference. Skipped if [geminiAnalyzer] is null or key absent.
 *   4. **Other** — safe default when all stages fail.
 *
 * Thread-safety: all methods are suspend functions; the class itself is stateless
 * beyond its constructor parameters.
 */
class MerchantClassifier(
    private val learningRepo: MerchantLearningRepository,
    private val geminiAnalyzer: GeminiSmsAnalyzer? = null,
) {

    companion object {
        /** Confidence below this triggers a Gemini category-inference call. */
        const val GEMINI_CONFIDENCE_THRESHOLD = 70
    }

    /**
     * Classify [merchant] into a [Category].
     *
     * @param merchant   Extracted merchant name (may be blank).
     * @param smsText    Full raw SMS — used by static DB and Gemini.
     * @param confidence Extraction confidence 0–100 from [TransactionExtractor].
     */
    suspend fun classify(merchant: String, smsText: String, confidence: Int): Category {
        // Stage 1 — learned mappings (explicit user corrections)
        if (merchant.isNotBlank()) {
            val learned = learningRepo.getLearnedCategory(merchant)
            if (learned != null) return learned
        }

        // Stage 2 — static merchant/keyword database
        val staticCategory = MerchantMapping.bestCategory(merchant = merchant, smsText = smsText)
        if (staticCategory.id != "other") return staticCategory

        // Stage 3 — Gemini fallback (only for low-confidence extractions)
        if (confidence < GEMINI_CONFIDENCE_THRESHOLD && geminiAnalyzer != null) {
            val geminiCategory = geminiAnalyzer.categorize(smsText)
            if (geminiCategory != null && geminiCategory.id != "other") return geminiCategory
        }

        // Stage 4 — safe default
        return Category.other
    }

    /**
     * Record a user correction so future detections from the same merchant
     * are automatically categorized correctly.
     *
     * Call this whenever the user changes the category of a detected expense.
     */
    fun learn(merchant: String, category: Category) {
        learningRepo.learnMapping(merchant, category)
    }
}
