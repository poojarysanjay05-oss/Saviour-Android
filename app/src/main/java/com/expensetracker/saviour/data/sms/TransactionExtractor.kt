package com.expensetracker.saviour.data.sms

import java.math.BigDecimal

/**
 * Pure, Android-free regex extractors for Indian bank / UPI SMS messages.
 *
 * Every function is a pure transformation on a String — no I/O, no side effects,
 * fully unit-testable on the JVM without Robolectric.
 *
 * Design notes:
 *  • Word token [W] intentionally excludes spaces to avoid JVM regex non-greedy
 *    lookahead failures. Multi-word names use an optional second token.
 *  • RAW_DEBIT_AMOUNT handles SBI-style "debited by 56.00" with no currency prefix.
 *  • All patterns are lazy-initialised once and reused across calls.
 */
object TransactionExtractor {

    // ── Word token ────────────────────────────────────────────────────────────
    /** Starts with a letter; allows alphanumeric plus limited punctuation, no space. */
    private val W = """[A-Za-z][A-Za-z0-9\-&.\']+"""

    // ── Filter patterns ───────────────────────────────────────────────────────
    private val OTP_PATTERNS = listOf(
        Regex("""(?i)\botp\b"""),
        Regex("""(?i)\bone.time.pass"""),
        Regex("""(?i)\bverification.code\b"""),
        Regex("""(?i)\bpasscode\b"""),
        Regex("""(?i)do not share.*\d{4,8}"""),
        Regex("""(?i)\d{4,8}.*\bis\b.*\b(otp|code|pin)\b"""),
    )

    private val PROMO_KEYWORDS = listOf(
        "congratulations", "you've won", "you have won", "click here", "tap here",
        "limited offer", "exclusive offer", "discount", "cashback offer",
        "subscribe now", "unsubscribe", "t&c apply", "t & c", "t&c", "tc apply",
        "visit our", "download now", "install now", "winner", "lottery",
        "free gift", "redeem now", "hurry", "expire", "last chance",
        // Rewards / card-marketing language
        "earn", "reward", "cashback on", "pts per", "points per", "points on",
        "link your", "link kotak", "apply now", "apply:", "register now",
        "upgrade your", "get rewarded", "spend and earn",
    )

    // ── Transaction type keywords ─────────────────────────────────────────────
    val DEBIT_SIGNALS = listOf(
        "debited", "deducted", "spent", "payment", "paid", "purchase",
        "withdrawal", "withdrawn", "charged", "debit", "transaction", "trf",
    )
    val CREDIT_SIGNALS = listOf(
        "credited", "received", "refunded", "refund", "cashback received",
        "money added", "account credited",
    )

    /** Messages matching any of these describe a failed/reversed transaction — not an expense. */
    private val FAILURE_SIGNALS = listOf(
        "failed", "unsuccessful", "declined", "not debited", "not deducted",
        "reversal", "reversed", "cancelled", "timed out", "timeout",
    )
    private val AMOUNT_SIGNALS = listOf("inr", "rs.", "rs ", "₹", "rupees")

    /**
     * Word-boundary regex for UPI platform names. Using a regex (not plain contains)
     * prevents short tokens like "cred" from matching inside "credit".
     */
    private val UPI_SIGNAL_RE = Regex("""(?i)\b(upi|imps|neft|rtgs|paytm|phonepe|googlepay|gpay|bhim|cred|slice|razorpay)\b""")

    // ── Amount patterns ───────────────────────────────────────────────────────
    /** SBI / UPI-style: "debited by 56.00" with no currency prefix. */
    private val RAW_DEBIT_AMOUNT = Regex("""(?i)(?:debited|deducted|charged)\s+(?:by|of|for)\s+([0-9,]+(?:\.[0-9]{1,2})?)""")

    private val AMOUNT_PATTERNS = listOf(
        // Highest priority: debit-contextual patterns — amount is NEXT to the debit keyword,
        // so the balance ("Avl Bal: ₹8,200. Rs.500 debited") can't be picked up first.
        // "Rs.500 debited" / "₹320 debited" / "INR 1200 charged"
        Regex("""(?i)(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)\s+(?:debited|deducted|charged|paid|spent)"""),
        // "debited by 56.00" — SBI/UPI style, no currency prefix
        RAW_DEBIT_AMOUNT,
        // "debited Rs 500" / "debited ₹500"
        Regex("""(?i)debited\s+(?:rs\.?|₹|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)"""),
        // Fallback: bare currency prefix — only if no debit-contextual match above
        Regex("""₹\s*([0-9,]+(?:\.[0-9]{1,2})?)"""),
        Regex("""(?i)(?:inr|rs\.?)\s*([0-9,]+(?:\.[0-9]{1,2})?)"""),
        // "amount of 1234" / "amount Rs 500"
        Regex("""(?i)(?:amount|of)\s+(?:rs\.?\s*)?([0-9,]+(?:\.[0-9]{1,2})?)"""),
    )

    // ── Merchant patterns ─────────────────────────────────────────────────────
    private val MERCHANT_PATTERNS by lazy { listOf(
        // "to VPA merchant@bank" or "to merchant@handle"
        Regex("""(?i)\bto\s+(?:VPA\s+)?($W)@"""),
        // "paid to MERCHANT via/on/for"
        Regex("""(?i)\bpaid\s+to\s+($W(?:\s+$W)?)\s+(?:via|on|for)\b"""),
        // "at MERCHANT on," — stop before date/noise
        Regex("""(?i)\bat\s+($W(?:\s+$W)?)\s*(?=\s+on\b|[,.]|\s+\d|\Z)"""),
        // "spent on MERCHANT using/via/at/through" — e.g. "Rs.500 spent on Swiggy using UPI"
        Regex("""(?i)\bspent\s+on\s+($W(?:\s+$W)?)\s+(?:using|via|at|through)\b"""),
        // "MERCHANT/UPI" handle
        Regex("""([A-Z][A-Za-z0-9\-&.\']+)/UPI"""),
        // "trf to MERCHANT Refno/on/…" — SBI transfer style; allow up to 3 words
        // e.g. "trf to Groww Invest Tec Refno" needs 3 tokens before the terminator
        Regex("""(?i)\btrf\s+to\s+($W(?:\s+$W){0,2})\s+(?:refno|ref|on|upi|${'$'})"""),
        // "to MERCHANT via PLATFORM" — multi-word payee before "via" (e.g. "to Sharma Store via GPay")
        Regex("""(?i)\bto\s+($W(?:\s+$W)?)\s+via\b"""),
        // "to MERCHANT on/via/ref/…" — single-word payee
        Regex("""(?i)\bto\s+($W)\s+(?:on|via|refno|ref|upi|by|avl|bal)\b"""),
        // "for payee MERCHANT" — IOB / some NEFT formats: "debited for payee Wint Wealth for Rs."
        Regex("""(?i)\bfor\s+payee\s+($W(?:\s+$W)?)\s+(?:for|on|ref|via|\d|${'$'})"""),
        // "for MERCHANT subscription/bill/…" — must come before generic "for X on" to avoid over-capture
        Regex("""(?i)\bfor\s+($W)\s+(?:subscription|bill|purchase|recharge|emi)\b"""),
        // "for MERCHANT on DATE" — common in HDFC: "for Zomato on 09-Jun-26"
        Regex("""(?i)\bfor\s+($W(?:\s+$W)?)\s+on\b"""),
        // "Merchant: NAME" explicit label
        Regex("""(?i)\bmerchant[:\s]+($W)\b"""),
        // "via PLATFORM to MERCHANT" — platform may be 1-2 words (e.g. "GPay" or "Google Pay")
        Regex("""(?i)via\s+\S+(?:\s+\S+)?\s+to\s+($W)(?:\s|[.,]|${'$'})"""),
    ) }

    private val BANK_VPA_SUFFIX = Regex(
        """(?i)(hdfc|sbi|icici|axis|kotak|yes|iob|pnb|ubi|okaxis|oksbi|okicici|paytm|ybl|upi|hdfcbank|aubank)$"""
    )

    private val MERCHANT_NOISE = setOf("bank", "a/c", "avl", "bal", "lmt")
    private val FALLBACK_NOISE = setOf(
        "UPI", "IMPS", "NEFT", "RTGS", "INR", "RS", "VIA", "ON", "AT", "FOR",
        "THE", "SMS", "OTP", "VPA", "REF", "BAL", "HDFC", "SBI", "ICICI",
        "AXIS", "KOTAK", "YES", "PNB", "IOB", "UBI", "BANK", "CARD",
    )

    // ── Account patterns ──────────────────────────────────────────────────────
    private val ACCOUNT_PATTERNS = listOf(
        // "A/C X4065" / "a/c XX1234" / "A.C 4065"
        Regex("""(?i)a[/.]?c\s*[xX*]{0,6}(\d{4,6})"""),
        // "Account XXXX1234"
        Regex("""(?i)account\s+[xX*]{0,6}(\d{4,6})"""),
        // "Ac XX4065"
        Regex("""(?i)\bac\s+[xX*]{0,4}(\d{4,6})"""),
        // "card XX1234" or "card ending 1234"
        Regex("""(?i)card\s+(?:ending\s+)?[xX*]{0,4}(\d{4,6})"""),
        // "X4065" standalone
        Regex("""[Xx*]+(\d{4,6})"""),
    )

    // ── Reference patterns ────────────────────────────────────────────────────
    private val REFERENCE_PATTERNS = listOf(
        Regex("""(?i)refno\s+(\d{8,18})"""),
        Regex("""(?i)ref(?:\s*no[.:]?)?\s+(\d{8,18})"""),
        Regex("""(?i)upi\s*ref\s*(?:no\.?)?\s*:?\s*(\d{8,18})"""),
        Regex("""(?i)txn\s*(?:id|no)[.:]?\s*([A-Za-z0-9]{8,18})"""),
        Regex("""(?i)transaction\s*(?:id|no)[.:]?\s*([A-Za-z0-9]{8,18})"""),
        Regex("""(?i)\brrn\b\s*[:\-]?\s*(\d{8,18})"""),
    )

    // ── Date patterns ─────────────────────────────────────────────────────────
    private val DATE_PATTERNS = listOf(
        // "01Jun26", "15Jan2024"
        Regex("""(\d{1,2}[A-Za-z]{3}\d{2,4})"""),
        // "15-01-24" / "15/01/2024"
        Regex("""(\d{1,2}[-/]\d{1,2}[-/]\d{2,4})"""),
        // "15 Jan 2024"
        Regex("""(\d{1,2}\s+[A-Za-z]{3}\s+\d{2,4})"""),
    )

    // ─────────────────────────────────────────────────────────────────────────
    // Filter predicates
    // ─────────────────────────────────────────────────────────────────────────

    private val BILL_DUE_SIGNALS = listOf(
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
    )

    /**
     * Returns true if the message is a bill-due / payment-reminder notification
     * (e.g. Airtel Black Bill, credit card statement due). These are NOT completed
     * transactions and must not be surfaced as expense suggestions.
     */
    fun isBillReminder(text: String): Boolean {
        val lower = text.lowercase()
        return BILL_DUE_SIGNALS.any { lower.contains(it) }
    }

    // Wallet / prepaid card top-up signals — money moved TO a card/wallet, not spent.
    // e.g. "NCMC card loaded with Rs.500", "FASTag wallet loaded", "Paytm wallet topped up"
    private val WALLET_LOAD_SIGNALS = listOf(
        "loaded with rs", "loaded with inr", "loaded with ₹",
        "is loaded with", "card loaded", "wallet loaded",
        "wallet recharged", "fastag.*loaded", "prepaid.*loaded",
        "topped up", "top-up successful", "topup successful",
        "recharge successful",
    )

    /** Returns true if the message describes a wallet/prepaid card top-up, not an expense. */
    fun isWalletLoad(text: String): Boolean {
        val lower = text.lowercase()
        return WALLET_LOAD_SIGNALS.any { lower.contains(it) }
    }

    // Regexes that identify a credit-card BILL PAYMENT (settling the CC balance),
    // as opposed to a credit-card TRANSACTION (swiping at a merchant).
    // CC bill payments must not be double-counted as individual expenses.
    private val CC_BILL_PAYMENT_PATTERNS = listOf(
        Regex("""(?i)credit\s*card\s+bill"""),                                    // "credit card bill payment"
        Regex("""(?i)towards\s+(?:your\s+)?credit\s*card"""),                    // "towards credit card"
        Regex("""(?i)(?:payment|paid)\s+(?:for|towards)\s+(?:your\s+)?(?:credit\s*card|cc\b)"""), // "paid for credit card"
        Regex("""(?i)cc\s+bill"""),                                               // "cc bill"
        Regex("""(?i)credit\s*card\s+payment\s+(?:of|is|was|has)\b"""),          // "CC payment of Rs X"
        Regex("""(?i)bill\s+payment\s+(?:for|towards|of)\s+(?:your\s+)?(?:credit\s*card|cc)\b"""), // "bill payment for CC"
        Regex("""(?i)your\s+credit\s*card\s+(?:has\s+been\s+paid|payment\s+(?:is|was|has))"""),    // "your CC has been paid"
        Regex("""(?i)autopay\s+(?:for|towards)\s+(?:your\s+)?(?:credit\s*card|cc)\b"""),           // "autopay for CC"
        // Acknowledgement messages: "Thank you for payment of INR X towards your FIRST Select Credit Card"
        // The card's own name (e.g. "FIRST Select") sits between "your" and "Credit Card", so we
        // use a lazy wildcard to bridge that gap.
        Regex("""(?i)towards\s+your\s+.{1,40}credit\s*card"""),                  // "towards your <name> Credit Card"
        Regex("""(?i)thank\s*you\s+for\s+(?:your\s+)?payment"""),                // "Thank you for payment" — always an ack
        Regex("""(?i)payment\s+(?:of|received)\b.{0,60}credit\s*card"""),        // "payment of INR X … credit card"
    )

    /**
     * Returns true if the message confirms a credit-card bill payment (settling the
     * balance), NOT a point-of-sale credit-card transaction. CC bill payments are
     * already represented by the individual expense entries logged when the card
     * was swiped, so they must not be double-counted.
     */
    fun isCreditCardBillPayment(text: String): Boolean =
        CC_BILL_PAYMENT_PATTERNS.any { it.containsMatchIn(text) }

    fun isOtp(text: String): Boolean =
        OTP_PATTERNS.any { it.containsMatchIn(text) }

    fun isPromotional(text: String): Boolean {
        val lower = text.lowercase()
        // Real bank transaction SMS never contain URLs — any URL is a strong promo signal.
        // One URL + one keyword is enough to classify as promotional.
        val hasUrl = lower.contains("http://") || lower.contains("https://")
        val keywordCount = PROMO_KEYWORDS.count { lower.contains(it) }
        return if (hasUrl) keywordCount >= 1 else keywordCount >= 2
    }

    fun isCredit(text: String): Boolean {
        val lower = text.lowercase()
        return CREDIT_SIGNALS.any { lower.contains(it) }
    }

    /** Returns true if the message describes a failed, declined, or reversed transaction. */
    fun isFailedTransaction(text: String): Boolean {
        val lower = text.lowercase()
        return FAILURE_SIGNALS.any { lower.contains(it) }
    }

    /**
     * Returns true if the message contains at least one debit/UPI signal AND
     * an amount signal (currency-prefixed or raw "debited by N" style).
     */
    fun isTransactional(text: String): Boolean {
        val lower = text.lowercase()
        val hasSignal = DEBIT_SIGNALS.any { lower.contains(it) } ||
                        UPI_SIGNAL_RE.containsMatchIn(text)
        if (!hasSignal) return false
        val hasPrefixed = AMOUNT_SIGNALS.any { lower.contains(it) }
        val hasRaw = RAW_DEBIT_AMOUNT.containsMatchIn(text)
        return hasPrefixed || hasRaw
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Extractors
    // ─────────────────────────────────────────────────────────────────────────

    fun extractTransactionType(text: String): SmsTransactionType {
        val lower = text.lowercase()
        return when {
            CREDIT_SIGNALS.any { lower.contains(it) } -> SmsTransactionType.credit
            DEBIT_SIGNALS.any { lower.contains(it) }  -> SmsTransactionType.debit
            UPI_SIGNAL_RE.containsMatchIn(text)        -> SmsTransactionType.debit
            else                                       -> SmsTransactionType.unknown
        }
    }

    fun extractAmount(text: String): BigDecimal? {
        for (pattern in AMOUNT_PATTERNS) {
            val match = pattern.find(text) ?: continue
            val raw = match.groupValues[1].replace(",", "")
            return runCatching { BigDecimal(raw) }.getOrNull() ?: continue
        }
        return null
    }

    fun extractMerchant(text: String): String {
        MERCHANT_PATTERNS.forEachIndexed { idx, pattern ->
            val cap = pattern.find(text)?.groupValues?.getOrNull(1)?.trim()
                ?: return@forEachIndexed
            if (cap.length < 2) return@forEachIndexed
            val lower = cap.lowercase()
            if (MERCHANT_NOISE.any { lower.contains(it) }) return@forEachIndexed
            if (cap.matches(Regex("[xX*0-9]+"))) return@forEachIndexed

            val cleaned = when (idx) {
                // VPA: strip bank domain suffix
                0 -> BANK_VPA_SUFFIX.replace(cap, "").trimEnd('.', '-', '@', ' ')
                else -> cap.replace(
                    Regex("""(?i)\s+(on|via|ref|upi|by|at|dated)\s*$"""), ""
                ).trimEnd(' ', '.', ',')
            }
            if (cleaned.length >= 2) return cleaned.titleCased()
        }
        return extractFallbackMerchant(text)
    }

    fun extractAccount(text: String): String? {
        for (pattern in ACCOUNT_PATTERNS) {
            val digits = pattern.find(text)?.groupValues?.getOrNull(1) ?: continue
            if (digits.length in 4..6) return digits
        }
        return null
    }

    fun extractReference(text: String): String? {
        for (pattern in REFERENCE_PATTERNS) {
            val ref = pattern.find(text)?.groupValues?.getOrNull(1) ?: continue
            if (ref.length >= 8) return ref
        }
        return null
    }

    fun extractDate(text: String): String? {
        for (pattern in DATE_PATTERNS) {
            val match = pattern.find(text) ?: continue
            return match.groupValues[1]
        }
        return null
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Confidence scoring
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Confidence score 0–100 based purely on extraction quality.
     *
     *   +30 — amount extracted
     *   +30 — merchant extracted (non-blank)
     *   +20 — debit keyword found in text
     *   +10 — account found
     *   +10 — reference/transaction number found
     */
    fun computeConfidence(
        amount: BigDecimal?,
        merchant: String,
        type: SmsTransactionType,
        account: String?,
        reference: String?,
        rawText: String = "",
    ): Int {
        var score = 0
        if (amount != null && amount > BigDecimal.ZERO)  score += 30
        if (merchant.isNotBlank())                        score += 30
        if (type == SmsTransactionType.debit ||
            (rawText.isNotBlank() && DEBIT_SIGNALS.any { rawText.lowercase().contains(it) }))
            score += 20
        if (account != null)                              score += 10
        if (reference != null)                            score += 10
        return score
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Helpers
    // ─────────────────────────────────────────────────────────────────────────

    private fun extractFallbackMerchant(text: String): String =
        Regex("""[A-Z]{3,}""").findAll(text)
            .map { it.value }
            .firstOrNull { word ->
                word !in FALLBACK_NOISE &&
                !word.all { it == word[0] }   // skip masked sequences like XXXXX or *****
            }
            ?.titleCased() ?: ""

    private fun String.titleCased(): String =
        split(" ").joinToString(" ") { w ->
            w.lowercase().replaceFirstChar { it.titlecase() }
        }
}
