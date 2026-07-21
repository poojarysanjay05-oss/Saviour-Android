package com.expensetracker.saviour.data.sms

/**
 * Common interface for all transaction detection sources.
 * Designed for future extensibility — SMS today, notification listener tomorrow.
 *
 * Future sources to implement:
 *   - NotificationTransactionSource (bank/UPI app notifications)
 *   - EmailTransactionSource (bank email alerts)
 */
interface TransactionSource {
    /** Stable identifier used for logging and preferences. */
    val sourceId: String
    /** Human-readable name shown in settings. */
    val displayName: String
}

/** Live incoming SMS via BroadcastReceiver. Does NOT read inbox history. */
data object SmsTransactionSource : TransactionSource {
    override val sourceId = "sms"
    override val displayName = "Bank & UPI SMS"
}
