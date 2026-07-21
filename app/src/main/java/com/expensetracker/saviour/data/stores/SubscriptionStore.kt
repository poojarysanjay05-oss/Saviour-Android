package com.expensetracker.saviour.data.stores

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Manages subscription entitlement state and daily AI query quota.
 *
 * isPro:
 *   - Set to true after a successful Google Play purchase is verified.
 *   - Persisted in SharedPreferences so the app remembers across launches
 *     until the billing client re-validates on next start.
 *
 * Daily AI quota (free users only):
 *   - 5 queries per calendar day.
 *   - Counter is stored as "<date>:<count>" and resets automatically on a new day.
 */
class SubscriptionStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ---- Subscription state ----

    private val _isPro = MutableStateFlow(prefs.getBoolean(KEY_IS_PRO, false))
    val isPro: StateFlow<Boolean> = _isPro

    fun setIsPro(value: Boolean) {
        prefs.edit().putBoolean(KEY_IS_PRO, value).apply()
        _isPro.value = value
    }

    /** "monthly", "annual", or null when not subscribed. */
    private val _subscriptionPlan = MutableStateFlow(prefs.getString(KEY_PLAN, null))
    val subscriptionPlan: StateFlow<String?> = _subscriptionPlan

    fun setSubscriptionPlan(plan: String?) {
        prefs.edit().putString(KEY_PLAN, plan).apply()
        _subscriptionPlan.value = plan
    }

    /**
     * Purchase token for the active subscription.
     * Required by Google Play to pass SubscriptionUpdateParams when the user upgrades
     * (e.g. monthly → annual) so Play can cancel the old subscription and prorate correctly.
     */
    var activePurchaseToken: String?
        get() = prefs.getString(KEY_PURCHASE_TOKEN, null)
        set(value) { prefs.edit().putString(KEY_PURCHASE_TOKEN, value).apply() }

    // ---- Trial state ----

    /** True if the user has already started or consumed a trial. */
    val hasUsedTrial: Boolean
        get() = prefs.getBoolean(KEY_HAS_USED_TRIAL, false)

    /**
     * Epoch-ms when the trial was first activated, or -1 if never started.
     * Used to schedule the Day-12 "2 days left" reminder.
     */
    val trialStartEpochMs: Long
        get() = prefs.getLong(KEY_TRIAL_START, -1L)

    fun markTrialUsed() {
        prefs.edit()
            .putBoolean(KEY_HAS_USED_TRIAL, true)
            .putLong(KEY_TRIAL_START, System.currentTimeMillis())
            .apply()
    }

    // ---- Daily AI query quota ----

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    /** Returns how many AI queries the free user has used today (0–5). */
    val dailyAiQueriesUsed: Int
        get() {
            val today = dateFormat.format(Date())
            val stored = prefs.getString(KEY_DAILY_AI, null) ?: return 0
            val (date, count) = stored.split(":").let { it[0] to (it.getOrNull(1)?.toIntOrNull() ?: 0) }
            return if (date == today) count else 0
        }

    /** Returns true if this user can still make an AI query today. */
    val canUseAiToday: Boolean
        get() = _isPro.value || dailyAiQueriesUsed < FREE_DAILY_AI_LIMIT

    /** Records one AI query usage. Call after a successful AI response. */
    fun recordAiQuery() {
        if (_isPro.value) return // Pro users are uncapped
        val today = dateFormat.format(Date())
        val used = dailyAiQueriesUsed + 1
        prefs.edit().putString(KEY_DAILY_AI, "$today:$used").apply()
    }

    /** Remaining free AI queries for today (always 0 for Pro). */
    val remainingFreeAiQueries: Int
        get() = if (_isPro.value) Int.MAX_VALUE
                else maxOf(0, FREE_DAILY_AI_LIMIT - dailyAiQueriesUsed)

    companion object {
        const val FREE_DAILY_AI_LIMIT = 5

        private const val PREFS_NAME         = "saviour_subscription"
        private const val KEY_IS_PRO         = "isPro"
        private const val KEY_HAS_USED_TRIAL = "hasUsedTrial"
        private const val KEY_TRIAL_START    = "trialStartEpochMs"
        private const val KEY_DAILY_AI       = "dailyAiQueries"
        private const val KEY_PLAN           = "subscriptionPlan"
        private const val KEY_PURCHASE_TOKEN = "activePurchaseToken"
    }
}
