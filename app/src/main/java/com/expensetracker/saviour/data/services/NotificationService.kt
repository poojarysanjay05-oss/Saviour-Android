package com.expensetracker.saviour.data.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.expensetracker.saviour.MainActivity
import com.expensetracker.saviour.R
import java.math.BigDecimal
import java.util.concurrent.TimeUnit

/**
 * Mirrors NotificationService.swift. Daily summaries here are scheduled with
 * AlarmManager rather than WorkManager for exact 9 PM firing — but for a clean
 * first cut we use WorkManager with a 24-hour period (drifts < 15 min on Android).
 * Swap to AlarmManager + setExactAndAllowWhileIdle for stricter timing if needed.
 */
object NotificationService {

    private const val CHANNEL_ID = "saviour_default"
    private const val CHANNEL_NAME = "Saviour"
    const val DAILY_SUMMARY_WORK = "daily_spend_summary"
    private const val SAVINGS_REMINDER_PREFIX = "savings_reminder_"
    private const val TRIAL_REMINDER_WORK = "trial_end_reminder"
    private const val TRIAL_REMINDER_DAY = 12L   // fire on Day 12 → "2 days left"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "Spending summaries and reminders" }
            nm.createNotificationChannel(channel)
        }
    }

    fun showSimple(context: Context, title: String, body: String, id: Int = 1) {
        ensureChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pending = PendingIntent.getActivity(
            context, 0, openIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        val nm = ContextCompat.getSystemService(context, NotificationManager::class.java) ?: return
        nm.notify(id, notif)
    }

    /** Schedules a repeating daily summary worker at the given hour/minute (24h). */
    fun scheduleDailySpendSummary(context: Context, hour: Int = 21, minute: Int = 0) {
        val request = PeriodicWorkRequestBuilder<DailySummaryWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(initialDelayUntilNext(hour, minute), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            DAILY_SUMMARY_WORK,
            androidx.work.ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun cancelDailySpendSummary(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(DAILY_SUMMARY_WORK)
    }

    fun scheduleSavingsReminder(
        context: Context,
        categoryId: String,
        categoryName: String,
        monthlySaving: BigDecimal,
    ) {
        val id = "$SAVINGS_REMINDER_PREFIX$categoryId"
        val request = PeriodicWorkRequestBuilder<SavingsReminderWorker>(7, TimeUnit.DAYS)
            .setInitialDelay(initialDelayUntilNextSunday19h(), TimeUnit.MILLISECONDS)
            .setInputData(androidx.work.Data.Builder()
                .putString("categoryName", categoryName)
                .putString("saving", monthlySaving.toPlainString())
                .build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            id, androidx.work.ExistingPeriodicWorkPolicy.UPDATE, request
        )
    }

    fun cancelSavingsReminder(context: Context, categoryId: String) {
        WorkManager.getInstance(context).cancelUniqueWork("$SAVINGS_REMINDER_PREFIX$categoryId")
    }

    /**
     * Schedules a one-shot notification for Day 12 of the trial (2 days before it ends).
     * [trialStartEpochMs] is when the trial began; the delay is calculated from now so
     * late scheduling (e.g. app opened on Day 3) still fires at the right wall-clock time.
     * Safe to call multiple times — KEEP_EXISTING means it won't reschedule if already queued.
     */
    fun scheduleTrialEndReminder(context: Context, trialStartEpochMs: Long) {
        val fireAtMs = trialStartEpochMs + TimeUnit.DAYS.toMillis(TRIAL_REMINDER_DAY)
        val delayMs = fireAtMs - System.currentTimeMillis()
        if (delayMs <= 0) return   // Day 12 already passed — skip

        val request = OneTimeWorkRequestBuilder<TrialReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            TRIAL_REMINDER_WORK,
            androidx.work.ExistingWorkPolicy.KEEP,
            request,
        )
    }

    /** Call when the user converts to a paid plan so the reminder is suppressed. */
    fun cancelTrialEndReminder(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(TRIAL_REMINDER_WORK)
    }

    private fun initialDelayUntilNext(hour: Int, minute: Int): Long {
        val now = java.util.Calendar.getInstance()
        val next = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, minute)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
            if (timeInMillis <= now.timeInMillis) add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        return next.timeInMillis - now.timeInMillis
    }

    private fun initialDelayUntilNextSunday19h(): Long {
        val now = java.util.Calendar.getInstance()
        val next = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.DAY_OF_WEEK, java.util.Calendar.SUNDAY)
            set(java.util.Calendar.HOUR_OF_DAY, 19)
            set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            if (timeInMillis <= now.timeInMillis) add(java.util.Calendar.WEEK_OF_YEAR, 1)
        }
        return next.timeInMillis - now.timeInMillis
    }
}

// --- Workers ---

class DailySummaryWorker(
    appContext: Context,
    params: androidx.work.WorkerParameters,
) : androidx.work.CoroutineWorker(appContext, params) {
    override suspend fun doWork(): androidx.work.ListenableWorker.Result {
        NotificationService.showSimple(
            applicationContext,
            "Daily Spend Summary",
            "Open Saviour to see how much you spent today.",
            id = 1001,
        )
        return androidx.work.ListenableWorker.Result.success()
    }
}

class SavingsReminderWorker(
    appContext: Context,
    params: androidx.work.WorkerParameters,
) : androidx.work.CoroutineWorker(appContext, params) {
    override suspend fun doWork(): androidx.work.ListenableWorker.Result {
        val name = inputData.getString("categoryName") ?: "category"
        val saving = inputData.getString("saving") ?: "0"
        NotificationService.showSimple(
            applicationContext,
            "Weekly $name Check-in",
            "You could save ₹$saving on $name this month. Staying on track?",
            id = "savings_${name}".hashCode(),
        )
        return androidx.work.ListenableWorker.Result.success()
    }
}

class TrialReminderWorker(
    appContext: Context,
    params: androidx.work.WorkerParameters,
) : androidx.work.CoroutineWorker(appContext, params) {
    override suspend fun doWork(): androidx.work.ListenableWorker.Result {
        NotificationService.showSimple(
            applicationContext,
            title = "Your Plus trial is almost over",
            body  = "2 days left of your Plus trial — don't lose your AI assistant.",
            id    = 2001,
        )
        return androidx.work.ListenableWorker.Result.success()
    }
}
