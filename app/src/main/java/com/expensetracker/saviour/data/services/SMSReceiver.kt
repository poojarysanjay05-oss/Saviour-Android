package com.expensetracker.saviour.data.services

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.expensetracker.saviour.SaviourApplication
import com.expensetracker.saviour.data.parsers.SMSBillParser
import com.expensetracker.saviour.data.sms.ExpenseSuggestionService
import com.expensetracker.saviour.data.sms.SmsExpenseDraft
import com.expensetracker.saviour.data.sms.SmsParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Receives NEW incoming SMS messages via the system broadcast.
 *
 * IMPORTANT:
 *   • Only processes messages delivered in real-time via the SMS_RECEIVED broadcast.
 *   • Does NOT read the SMS inbox (content://sms/inbox) — no historical data is accessed.
 *   • Silently no-ops if Auto Detect Transactions is disabled in Settings.
 *   • Skips OTPs, promotions, and credit/refund messages automatically.
 *   • No expense is ever created without explicit user confirmation.
 *
 * Detection pipeline ([SmsParser]):
 *   1. Regex extraction — instant, synchronous.
 *   2. Gemini enrichment — only if confidence < 70%; runs within the goAsync() budget.
 *   3. Notification — shown with Add / Edit actions.
 *
 * Uses [goAsync] + a supervised [CoroutineScope] so Gemini calls (≤ 8 s timeout)
 * can complete within the 10-second BroadcastReceiver window.
 */
class SMSReceiver : BroadcastReceiver() {

    companion object {
        const val PREF_SMS_DETECTION_ENABLED = "smsDetectionEnabled"
        private const val PREFS_NAME = "saviour_prefs"
        private const val TAG = "SMSReceiver"

        /**
         * Short-lived in-memory guard against Android broadcast re-deliveries
         * (the same SMS_RECEIVED broadcast arriving twice within seconds).
         *
         * This is intentionally NOT persisted — we only block exact duplicate
         * broadcasts that arrive within [BROADCAST_DEDUP_TTL_MS]. Once the TTL
         * expires the same SMS body can be re-detected freely, so:
         *   • User skips the review draft → can receive and re-detect the same
         *     SMS content later (e.g. a recurring charge notification).
         *   • Actual Android re-delivery of the same broadcast → blocked for 30 s.
         *
         * The "expense already added" gate is handled by [SaviourApplication.enqueueSmsReview]
         * checking whether the same rawSms is already in the pending queue.
         */
        private val recentFingerprints = HashMap<String, Long>()
        private const val BROADCAST_DEDUP_TTL_MS = 30_000L

        fun isRecentBroadcastDuplicate(sender: String, body: String): Boolean {
            val fingerprint = MessageDigest.getInstance("SHA-256")
                .digest("$sender\n$body".toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            val now = System.currentTimeMillis()
            synchronized(recentFingerprints) {
                recentFingerprints.entries.removeAll { now - it.value > BROADCAST_DEDUP_TTL_MS }
                if (recentFingerprints.containsKey(fingerprint)) return true
                recentFingerprints[fingerprint] = now
            }
            return false
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "onReceive: ${intent.action}")
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(PREF_SMS_DETECTION_ENABLED, false)) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val sender  = messages[0].originatingAddress.orEmpty()
        val fullBody = messages.joinToString("") { it.messageBody ?: "" }.trim()
        if (fullBody.isEmpty()) return

        // Guard against same broadcast arriving twice within 30 seconds
        if (isRecentBroadcastDuplicate(sender, fullBody)) {
            Log.d(TAG, "Duplicate broadcast — skipping")
            return
        }

        // Use goAsync() so coroutines can run after onReceive returns.
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            try {
                val result = SmsParser(context).parse(fullBody)
                Log.d(TAG, "Detection result: $result")
                if (result != null) {
                    val dateLabel = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
                        .format(Date())
                    val draft = SmsExpenseDraft(
                        title     = result.merchant.ifBlank { "Unknown" },
                        category  = result.category,
                        amount    = result.amount,
                        dateLabel = dateLabel,
                        rawSms    = result.rawSms,
                    )
                    // Push to in-app review queue (survives process kill — persisted to disk)
                    (context.applicationContext as? SaviourApplication)
                        ?.enqueueSmsReview(draft)

                    // Also show a notification for when the app is in the background
                    ExpenseSuggestionService.showSuggestionNotification(
                        context,
                        result.toDetectedTransaction(),
                    )
                } else {
                    // Not a transaction — check if it's a bill-due reminder
                    val bill = SMSBillParser.detect(fullBody)
                    if (bill != null) {
                        Log.d(TAG, "Bill reminder detected: ${bill.billerName} ${bill.amount}")
                        ExpenseSuggestionService.showBillReminderNotification(context, bill)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Detection failed: ${e.message}")
            } finally {
                pending.finish()
            }
        }
    }
}
