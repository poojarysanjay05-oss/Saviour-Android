package com.expensetracker.saviour.data.sms

import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.parsers.MerchantMapping
import java.math.BigDecimal

/**
 * Three-stage detection pipeline for incoming SMS:
 *
 *   Stage 1 — Filter:  Reject OTPs, promos, and personal messages fast.
 *   Stage 2 — Parse:   Extract amount + merchant via regex.
 *   Stage 3 — Enrich:  Map merchant → category via MerchantMapping.
 *
 * AI fallback (Stage 4) is wired in ExpenseSuggestionService when confidence < threshold.
 * All processing is local; no network calls happen here.
 */
object TransactionDetector {

    // ── Confidence thresholds ─────────────────────────────────────────────────
    /** Minimum overall confidence to surface a suggestion at all. */
    private const val MIN_CONFIDENCE = 0.45f
    /** Below this, the caller should attempt an AI fallback. */
    const val AI_FALLBACK_THRESHOLD = 0.65f

    // ── Transaction signal keywords ───────────────────────────────────────────
    private val DEBIT_SIGNALS = listOf(
        "debited", "deducted", "spent", "payment", "paid", "purchase",
        "withdrawal", "charged", "debit", "transaction", "trf"
    )
    private val AMOUNT_SIGNALS = listOf("inr", "rs.", "rs ", "₹", "rupees")
    // Matches "debited by 56.00" — no currency prefix, common in SBI/UPI SMS
    private val RAW_DEBIT_AMOUNT = Regex("""(?i)(?:debited|deducted|charged)\s+(?:by|of|for)\s+([0-9,]+(?:\.[0-9]{1,2})?)""")
    private val UPI_SIGNALS = listOf("upi", "imps", "neft", "rtgs", "paytm", "phonepe",
        "googlepay", "gpay", "bhim", "cred", "slice", "razorpay")

    // ── Bill-due signals (not completed transactions) ────────────────────────
    private val BILL_DUE_SIGNALS = listOf(
        "is due for payment", "due for payment", "bill is due", "payment is due",
        "minimum amount due", "minimum due", "is overdue",
        "outstanding amount", "amount due", "due on", "due by",
    )

    // ── OTP patterns (regex) ──────────────────────────────────────────────────
    private val OTP_PATTERNS = listOf(
        Regex("""(?i)\botp\b"""),
        Regex("""(?i)\bone.time.pass"""),
        Regex("""(?i)\bverification.code\b"""),
        Regex("""(?i)\bpasscode\b"""),
        Regex("""(?i)do not share.*\d{4,8}"""),
        Regex("""(?i)\d{4,8}.*\bis\b.*\b(otp|code|pin)\b"""),
    )

    // ── Promotional patterns ──────────────────────────────────────────────────
    private val PROMO_KEYWORDS = listOf(
        "congratulations", "you've won", "you have won", "click here", "tap here",
        "limited offer", "exclusive offer", "discount", "cashback offer",
        "subscribe now", "unsubscribe", "t&c apply", "t & c", "t&c", "tc apply",
        "visit our", "download now", "install now", "winner", "lottery",
        "free gift", "redeem now", "hurry", "expire", "last chance",
        "earn", "reward", "cashback on", "pts per", "points per", "points on",
        "link your", "apply now", "apply:", "register now",
        "upgrade your", "get rewarded", "spend and earn",
    )

    // ── Credit signals (we skip credits — not expenses) ───────────────────────
    private val CREDIT_SIGNALS = listOf(
        "credited", "received", "refunded", "refund", "cashback received",
        "money added", "account credited"
    )

    // ─────────────────────────────────────────────────────────────────────────
    // Public API
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Full detection pipeline. Returns null if:
     *   - Message is an OTP, promo, or credit
     *   - No amount could be extracted
     *   - Overall confidence < MIN_CONFIDENCE
     */
    fun detect(smsBody: String, source: TransactionSource): DetectedTransaction? {
        val text = smsBody.trim()

        // Stage 1 — hard filters
        if (isOtp(text)) return null
        if (isPromotional(text)) return null
        if (isCredit(text)) return null
        if (isBillReminder(text)) return null              // bill-due SMS ≠ completed transaction
        if (isCreditCardBillPayment(text)) return null     // CC bill payment ≠ individual expense
        if (isWalletLoad(text)) return null                // wallet/prepaid top-up ≠ expense
        if (!looksTransactional(text)) return null

        // Stage 2 — parse
        val amount = extractAmount(text) ?: return null
        if (amount <= BigDecimal.ZERO) return null
        val merchant = extractMerchant(text)

        // Stage 3 — enrich
        val category = MerchantMapping.bestCategory(merchant = merchant, smsText = text)
        val confidence = computeConfidence(text, amount, merchant, category)

        if (confidence < MIN_CONFIDENCE) return null

        return DetectedTransaction(
            amount = amount,
            merchant = merchant.ifBlank { extractFallbackMerchant(text) },
            category = category,
            rawSms = text,
            source = source,
            confidence = confidence,
        )
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Stage 1 — Filters
    // ─────────────────────────────────────────────────────────────────────────

    private fun isOtp(text: String): Boolean =
        OTP_PATTERNS.any { it.containsMatchIn(text) }

    private fun isPromotional(text: String): Boolean {
        val lower = text.lowercase()
        val hasUrl = lower.contains("http://") || lower.contains("https://")
        val keywordCount = PROMO_KEYWORDS.count { lower.contains(it) }
        return if (hasUrl) keywordCount >= 1 else keywordCount >= 2
    }

    private fun isCredit(text: String): Boolean {
        val lower = text.lowercase()
        return CREDIT_SIGNALS.any { lower.contains(it) }
    }

    private fun isBillReminder(text: String): Boolean {
        val lower = text.lowercase()
        return BILL_DUE_SIGNALS.any { lower.contains(it) }
    }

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

    private fun isCreditCardBillPayment(text: String): Boolean =
        CC_BILL_PAYMENT_PATTERNS.any { it.containsMatchIn(text) }

    private val WALLET_LOAD_SIGNALS = listOf(
        "loaded with rs", "loaded with inr", "loaded with ₹",
        "is loaded with", "card loaded", "wallet loaded",
        "wallet recharged", "topped up", "top-up successful",
        "topup successful", "recharge successful",
    )

    private fun isWalletLoad(text: String): Boolean {
        val lower = text.lowercase()
        return WALLET_LOAD_SIGNALS.any { lower.contains(it) }
    }

    fun looksTransactional(text: String): Boolean {
        val lower = text.lowercase()
        val hasDebit = DEBIT_SIGNALS.any { lower.contains(it) }
        val hasUpi = UPI_SIGNALS.any { lower.contains(it) }
        if (!hasDebit && !hasUpi) return false
        // Accept prefixed amounts (₹/INR/Rs.) OR raw "debited by NUMBER" form (SBI UPI style)
        val hasPrefixedAmount = AMOUNT_SIGNALS.any { lower.contains(it) }
        val hasRawDebitAmount = RAW_DEBIT_AMOUNT.containsMatchIn(text)
        return hasPrefixedAmount || hasRawDebitAmount
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Stage 2 — Amount parsing
    // ─────────────────────────────────────────────────────────────────────────

    private val AMOUNT_PATTERNS = listOf(
        // ₹1,234.56 or ₹ 1234
        Regex("""₹\s*([0-9,]+(?:\.[0-9]{1,2})?)"""),
        // INR 1,234.56 or Rs. 1234
        Regex("""(?i)(?:inr|rs\.?)\s*([0-9,]+(?:\.[0-9]{1,2})?)"""),
        // "amount 1234" or "of Rs 1234"
        Regex("""(?i)(?:amount|of)\s+(?:rs\.?\s*)?([0-9,]+(?:\.[0-9]{1,2})?)"""),
        // "debited by 56.00" — SBI UPI style, no currency prefix
        RAW_DEBIT_AMOUNT,
    )

    fun extractAmount(text: String): BigDecimal? {
        for (pattern in AMOUNT_PATTERNS) {
            val match = pattern.find(text) ?: continue
            val raw = match.groupValues[1].replace(",", "")
            return runCatching { BigDecimal(raw) }.getOrNull()
        }
        return null
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Stage 2 — Merchant parsing
    // ─────────────────────────────────────────────────────────────────────────

    // Word token: starts with a letter, followed by alphanumeric + limited punctuation.
    // Deliberately NO space — using \s in the class with non-greedy quantifiers breaks
    // lookahead matching in the JVM regex engine. Multi-word names are handled by
    // optionally repeating the token once (e.g. "OLA CABS", "BIG BAZAAR").
    private val W = """[A-Za-z][A-Za-z0-9\-&.\']+"""

    private val MERCHANT_PATTERNS by lazy { listOf(
        // VPA: "to VPA merchant@bank" or "to merchant@upihandle" — extract part before @
        Regex("""(?i)\bto\s+(?:VPA\s+)?($W)@"""),
        // "paid to MERCHANT via/on/for"
        Regex("""(?i)\bpaid\s+to\s+($W(?:\s+$W)?)\s+(?:via|on|for)\b"""),
        // "at MERCHANT on/,/." — stop before date/noise word
        Regex("""(?i)\bat\s+($W(?:\s+$W)?)\s*(?=\s+on\b|[,.]|\s+\d|\Z)"""),
        // "spent on MERCHANT using/via/at/through" — e.g. "Rs.500 spent on Swiggy using UPI"
        Regex("""(?i)\bspent\s+on\s+($W(?:\s+$W)?)\s+(?:using|via|at|through)\b"""),
        // "MERCHANT/UPI" handle
        Regex("""([A-Z][A-Za-z0-9\-&.\']+)/UPI"""),
        // "trf to MERCHANT" — SBI/UPI transfer style; stop before Refno/on/date
        Regex("""(?i)\btrf\s+to\s+($W(?:\s+$W)?)\s+(?:refno|ref|on|upi|${'$'})"""),
        // "to MERCHANT on/via/ref/refno/upi/by"
        Regex("""(?i)\bto\s+($W)\s+(?:on|via|refno|ref|upi|by|avl|bal)\b"""),
        // "for MERCHANT subscription/bill/purchase/recharge/emi"
        Regex("""(?i)\bfor\s+($W)\s+(?:subscription|bill|purchase|recharge|emi)\b"""),
        // "Merchant: NAME" explicit label
        Regex("""(?i)\bmerchant[:\s]+($W)\b"""),
        // "via PLATFORM to MERCHANT"
        Regex("""(?i)via\s+\S+\s+to\s+($W)(?:\s|[.,]|${'$'})"""),
    ) }

    private val BANK_VPA_SUFFIX = Regex("""(?i)(hdfc|sbi|icici|axis|kotak|yes|iob|pnb|ubi|okaxis|oksbi|okicici|paytm|ybl|upi|hdfcbank|aubank)$""")

    fun extractMerchant(text: String): String {
        MERCHANT_PATTERNS.forEachIndexed { idx, pattern ->
            val cap = pattern.find(text)?.groupValues?.getOrNull(1)?.trim() ?: return@forEachIndexed
            if (cap.length < 2) return@forEachIndexed
            val lower = cap.lowercase()
            if (listOf("bank", "a/c", "avl", "bal", "lmt").any { lower.contains(it) }) return@forEachIndexed
            if (cap.matches(Regex("[xX*0-9]+"))) return@forEachIndexed
            val cleaned = when (idx) {
                // VPA — strip bank domain suffix after @
                0 -> BANK_VPA_SUFFIX.replace(cap, "").trimEnd('.', '-', '@', ' ')
                else -> cap.replace(Regex("""(?i)\s+(on|via|ref|upi|by|at|dated)\s*$"""), "").trimEnd(' ', '.', ',')
            }
            if (cleaned.length >= 2) return cleaned.titleCased()
        }
        return ""
    }

    private fun extractFallbackMerchant(text: String): String {
        // Last resort: first ALLCAPS token that isn't a bank name or noise word
        val noise = setOf(
            "UPI", "IMPS", "NEFT", "RTGS", "INR", "RS", "VIA", "ON", "AT", "FOR",
            "THE", "SMS", "OTP", "VPA", "REF", "BAL", "HDFC", "SBI", "ICICI",
            "AXIS", "KOTAK", "YES", "PNB", "IOB", "UBI", "BANK", "CARD",
        )
        return Regex("""[A-Z]{3,}""").findAll(text)
            .map { it.value }
            .firstOrNull { it !in noise }
            ?.titleCased() ?: ""
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Stage 3 — Confidence scoring
    // ─────────────────────────────────────────────────────────────────────────

    private fun computeConfidence(
        text: String,
        amount: BigDecimal,
        merchant: String,
        category: Category,
    ): Float {
        var score = 0f
        val lower = text.lowercase()

        // Amount found — base signal
        score += 0.35f

        // Strong debit keyword
        if (DEBIT_SIGNALS.any { lower.contains(it) }) score += 0.20f

        // UPI / payment rail keyword
        if (UPI_SIGNALS.any { lower.contains(it) }) score += 0.15f

        // Merchant extracted successfully
        if (merchant.isNotBlank()) score += 0.15f

        // Category resolved to non-other
        if (category.id != "other") score += 0.10f

        // Amount looks realistic (₹1 – ₹9,99,999)
        if (amount > BigDecimal("0") && amount < BigDecimal("999999")) score += 0.05f

        return score.coerceIn(0f, 1f)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Result model
// ─────────────────────────────────────────────────────────────────────────────

data class DetectedTransaction(
    val amount: BigDecimal,
    val merchant: String,
    val category: Category,
    val rawSms: String,
    val source: TransactionSource,
    /** 0.0–1.0. Below AI_FALLBACK_THRESHOLD, caller should run AI enrichment. */
    val confidence: Float,
)

// ─────────────────────────────────────────────────────────────────────────────
// Helpers
// ─────────────────────────────────────────────────────────────────────────────

private fun String.titleCased(): String =
    split(" ").joinToString(" ") { w ->
        w.lowercase().replaceFirstChar { it.titlecase() }
    }
