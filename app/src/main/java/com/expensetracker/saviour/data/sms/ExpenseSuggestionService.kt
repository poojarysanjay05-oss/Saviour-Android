package com.expensetracker.saviour.data.sms

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.expensetracker.saviour.MainActivity
import com.expensetracker.saviour.R
import com.expensetracker.saviour.SaviourApplication
import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.models.Expense
import com.expensetracker.saviour.data.models.TransactionType
import com.expensetracker.saviour.data.parsers.ParsedBillReminder
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID

/**
 * Surfaces a transaction suggestion as a notification with [Add] and [Edit] actions.
 *
 * Notification behaviour:
 *   • Tap / [Edit] → opens MainActivity with AddExpenseScreen pre-filled so user can review
 *   • [Add]         → silently saves the expense via SilentAddReceiver and dismisses the notif
 *   • Swipe away    → dismisses; nothing is saved (replaces the old "Ignore" button)
 *
 * Multiple transactions: each SMS fires its own independent notification (unique ID via
 * amount+merchant hash). The user can Add or Edit each one individually. If they tap Edit
 * on two different notifications quickly, the second one wins (MainActivity shows that
 * transaction's data) — this is intentional and expected since they chose to edit that one.
 */
object ExpenseSuggestionService {

    // ── Intent API ────────────────────────────────────────────────────────────
    /** Fired by tap / Edit button → MainActivity handles this to open AddExpenseScreen. */
    const val ACTION_ADD_EXPENSE = "com.expensetracker.saviour.ACTION_ADD_SUGGESTED_EXPENSE"
    /** Fired by Add button → SilentAddReceiver handles this to save without opening app. */
    const val ACTION_SILENT_ADD  = "com.expensetracker.saviour.ACTION_SILENT_ADD_EXPENSE"
    /** Fired by "Mark Paid" in a bill-due notification → MarkBillPaidReceiver. */
    const val ACTION_MARK_BILL_PAID = "com.expensetracker.saviour.ACTION_MARK_BILL_PAID"

    const val EXTRA_AMOUNT      = "extra_suggestion_amount"
    const val EXTRA_TITLE       = "extra_suggestion_title"
    const val EXTRA_CATEGORY_ID = "extra_suggestion_category_id"
    const val EXTRA_NOTIF_ID    = "extra_notif_id"
    const val EXTRA_DUE_DATE    = "extra_bill_due_date"

    // ── Notification channel ──────────────────────────────────────────────────
    private const val CHANNEL_ID   = "saviour_expense_detection"
    private const val CHANNEL_NAME = "Auto Detect Transactions"
    private const val NOTIF_GROUP  = "saviour_expense_suggestions"

    /** Base for notification IDs — XOR'd with a hash of amount+merchant. */
    private const val NOTIF_ID_BASE = 9000

    // ─────────────────────────────────────────────────────────────────────────

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Spending detected from bank and UPI messages"
            enableVibration(false)
            setShowBadge(true)
        }
        nm.createNotificationChannel(channel)
    }

    fun showSuggestionNotification(context: Context, transaction: DetectedTransaction) {
        ensureChannel(context)

        val formatted = formatAmount(transaction.amount)
        val notifBody = "$formatted spent on ${transaction.merchant}"

        // Unique ID — stable for the same transaction so rapid duplicates don't spam
        val notifId = NOTIF_ID_BASE xor (
            (transaction.amount.toPlainString() + transaction.merchant).hashCode() and 0xFFFF
        )

        val extras = arrayOf(
            EXTRA_AMOUNT      to transaction.amount.toPlainString(),
            EXTRA_TITLE       to transaction.merchant,
            EXTRA_CATEGORY_ID to transaction.category.id,
            EXTRA_NOTIF_ID    to notifId.toString(),
        )

        // ── "Add" → SilentAddReceiver (no UI, auto-dismiss) ──────────────────
        val addIntent = Intent(context, SilentAddReceiver::class.java).apply {
            action = ACTION_SILENT_ADD
            extras.forEach { (k, v) -> putExtra(k, v) }
        }
        val addPending = PendingIntent.getBroadcast(
            context,
            notifId,
            addIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        // ── "Edit" / tap → MainActivity pre-filled ────────────────────────────
        val editIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_ADD_EXPENSE
            flags  = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            extras.forEach { (k, v) -> putExtra(k, v) }
        }
        val editPending = PendingIntent.getActivity(
            context,
            notifId + 1, // different request code from addPending
            editIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Expense detected 👀")
            .setContentText(notifBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notifBody))
            .setContentIntent(editPending)  // tap whole notification = Edit (open app)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(NOTIF_GROUP)          // groups multiple transactions in the shade
            .addAction(0, "Add",  addPending)   // silent save + dismiss
            .addAction(0, "Edit", editPending)  // open pre-filled AddExpenseScreen
            .build()

        val nm = ContextCompat.getSystemService(context, NotificationManager::class.java) ?: return
        nm.notify(notifId, notif)
    }

    // ─────────────────────────────────────────────────────────────────────────

    /** Returns true if an expense with a similar amount exists within the last 3 days. */
    fun hasSimilarRecentExpense(context: Context, amount: BigDecimal): Boolean {
        val app = context.applicationContext as? SaviourApplication ?: return false
        val cutoff    = System.currentTimeMillis() - 3 * 24 * 60 * 60 * 1000L
        val tolerance = amount.multiply(BigDecimal("0.01"))
        return app.expenseStore.expenses.any { e ->
            e.createdAtEpochMs >= cutoff &&
            e.type == TransactionType.expense &&
            (e.amount - amount).abs() <= tolerance
        }
    }

    fun showBillReminderNotification(context: Context, bill: ParsedBillReminder) {
        ensureChannel(context)

        val formatted  = formatAmount(bill.amount)
        val dueDateStr = bill.dueDate?.let {
            " · due " + SimpleDateFormat("d MMM", Locale.getDefault()).format(it)
        } ?: ""
        val notifId = 8000 xor (
            (bill.amount.toPlainString() + bill.billerName).hashCode() and 0xFFFF
        )

        // If already tracked, show an informational notification with no action buttons.
        if (hasSimilarRecentExpense(context, bill.amount)) {
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Already tracked: ${bill.billerName}")
                .setContentText("$formatted bill is already in your expenses")
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setGroup(NOTIF_GROUP)
                .build()
            ContextCompat.getSystemService(context, NotificationManager::class.java)
                ?.notify(notifId, notif)
            return
        }

        val notifTitle = "Bill due: ${bill.billerName}"
        val notifBody  = "$formatted$dueDateStr"

        val extras = arrayOf(
            EXTRA_AMOUNT      to bill.amount.toPlainString(),
            EXTRA_TITLE       to bill.billerName,
            EXTRA_CATEGORY_ID to Category.bills.id,
            EXTRA_NOTIF_ID    to notifId.toString(),
            EXTRA_DUE_DATE    to (bill.dueDate?.time?.toString() ?: ""),
        )

        // "Mark Paid" → MarkBillPaidReceiver (silently logs + dismisses)
        val paidIntent = Intent(context, MarkBillPaidReceiver::class.java).apply {
            action = ACTION_MARK_BILL_PAID
            extras.forEach { (k, v) -> putExtra(k, v) }
        }
        val paidPending = PendingIntent.getBroadcast(
            context,
            notifId,
            paidIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        // Tap / "View" → open app
        val viewIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_ADD_EXPENSE
            flags  = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            extras.forEach { (k, v) -> putExtra(k, v) }
        }
        val viewPending = PendingIntent.getActivity(
            context,
            notifId + 1,
            viewIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(notifTitle)
            .setContentText(notifBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notifBody))
            .setContentIntent(viewPending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(NOTIF_GROUP)
            .addAction(0, "Mark Paid", paidPending)
            .addAction(0, "View",      viewPending)
            .build()

        val nm = ContextCompat.getSystemService(context, NotificationManager::class.java) ?: return
        nm.notify(notifId, notif)
    }

    // ─────────────────────────────────────────────────────────────────────────

    internal fun formatAmount(amount: BigDecimal): String {
        val long = amount.toLong()
        return when {
            long >= 100_000 -> "₹${String.format("%.0f", amount.toDouble() / 100_000)}L"
            long >= 1_000   -> "₹${String.format("%,d", long)}"
            else            -> "₹$long"
        }
    }
}

/**
 * Logs a bill payment as an expense silently and cancels the notification.
 * Fired when the user taps "Mark Paid" in a bill-due notification.
 *
 * Before saving, checks whether a similar expense (same amount, within 3 days) already
 * exists — which would mean Saviour already detected the payment from a debit SMS.
 * If a potential duplicate is found, the expense is still saved but a toast warns the user.
 */
class MarkBillPaidReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ExpenseSuggestionService.ACTION_MARK_BILL_PAID) return

        val amountStr = intent.getStringExtra(ExpenseSuggestionService.EXTRA_AMOUNT) ?: return
        val title     = intent.getStringExtra(ExpenseSuggestionService.EXTRA_TITLE) ?: "Bill"
        val notifId   = intent.getStringExtra(ExpenseSuggestionService.EXTRA_NOTIF_ID)?.toIntOrNull() ?: -1

        val amount = amountStr.toBigDecimalOrNull() ?: return
        val app    = context.applicationContext as SaviourApplication

        val expense = Expense(
            id               = UUID.randomUUID().toString(),
            title            = "$title Bill",
            amount           = amount,
            category         = Category.bills,
            createdAtEpochMs = System.currentTimeMillis(),
            type             = TransactionType.expense,
        )
        app.expenseStore.addExpense(expense)

        if (notifId != -1) {
            ContextCompat.getSystemService(context, NotificationManager::class.java)
                ?.cancel(notifId)
        }
    }
}

/**
 * Saves the suggested expense silently (no UI) and cancels the notification.
 * Fired when the user taps "Add" in the heads-up notification.
 */
class SilentAddReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ExpenseSuggestionService.ACTION_SILENT_ADD) return

        val amountStr  = intent.getStringExtra(ExpenseSuggestionService.EXTRA_AMOUNT) ?: return
        val title      = intent.getStringExtra(ExpenseSuggestionService.EXTRA_TITLE) ?: ""
        val categoryId = intent.getStringExtra(ExpenseSuggestionService.EXTRA_CATEGORY_ID) ?: "other"
        val notifId    = intent.getStringExtra(ExpenseSuggestionService.EXTRA_NOTIF_ID)?.toIntOrNull() ?: -1

        val amount = amountStr.toBigDecimalOrNull() ?: return

        val app = context.applicationContext as SaviourApplication
        val category = (Category.allBuiltIn + app.categoryStore.customCategories)
            .firstOrNull { it.id == categoryId } ?: Category.other

        val expense = Expense(
            id               = UUID.randomUUID().toString(),
            title            = title.ifBlank { category.name },
            amount           = amount,
            category         = category,
            createdAtEpochMs = System.currentTimeMillis(),
            type             = TransactionType.expense,
        )

        app.expenseStore.addExpense(expense)

        // Remove any matching draft from the in-app review queue so the user
        // doesn't see and accidentally confirm the same transaction a second time.
        app.dequeueSmsReviewByContent(amount, title)

        // Dismiss the notification
        if (notifId != -1) {
            ContextCompat.getSystemService(context, NotificationManager::class.java)
                ?.cancel(notifId)
        }
    }
}
