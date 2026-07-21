package com.expensetracker.saviour

import android.app.Application
import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.ktx.Firebase
import com.google.firebase.remoteconfig.ktx.remoteConfig
import com.expensetracker.saviour.data.services.AuthService
import com.expensetracker.saviour.data.services.BillingService
import com.expensetracker.saviour.data.services.NotificationService
import com.expensetracker.saviour.data.services.SyncService
import com.expensetracker.saviour.data.stores.CategoryColorStore
import com.expensetracker.saviour.data.stores.CategoryEmojiStore
import com.expensetracker.saviour.data.stores.CategoryStore
import com.expensetracker.saviour.data.stores.ExpenseStore
import com.expensetracker.saviour.data.stores.PersonalizationStore
import com.expensetracker.saviour.data.stores.SubscriptionStore
import com.expensetracker.saviour.data.sms.SmsExpenseDraft
import java.math.BigDecimal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * App-level singleton holding the long-lived stores and services.
 * Simpler than Hilt for this scale of app, and matches the iOS structure
 * where the @main App owns the equivalent objects.
 */
class SaviourApplication : Application() {

    /**
     * Gemini API key from Firebase Remote Config, cached at app start so
     * SMSReceiver never pays the Remote Config fetch cost inside goAsync().
     * Empty string until the fetch completes (first few seconds after launch).
     */
    @Volatile var geminiApiKey: String = ""

    // ─── SMS review queue ─────────────────────────────────────────────────────

    /**
     * Queue of SMS-detected transactions waiting for in-app review.
     * [SMSReceiver] pushes drafts here (thread-safe via StateFlow).
     * [SmsReviewScreen] drains the queue as the user accepts or skips each item.
     *
     * The queue is persisted to [SMS_PREFS_NAME] on every mutation so it
     * survives process kill and is restored in [onCreate].
     */
    private val _smsReviewFlow = MutableStateFlow<List<SmsExpenseDraft>>(emptyList())
    val smsReviewFlow = _smsReviewFlow.asStateFlow()

    private val smsPrefs by lazy {
        getSharedPreferences(SMS_PREFS_NAME, Context.MODE_PRIVATE)
    }

    /**
     * Serialise [list] to JSON and write it to SharedPreferences asynchronously.
     * Called after every mutation so the on-disk state always reflects the queue.
     */
    private fun persistSmsQueue(list: List<SmsExpenseDraft>) {
        try {
            val json = Json.encodeToString(ListSerializer(SmsExpenseDraft.serializer()), list)
            smsPrefs.edit().putString(KEY_SMS_QUEUE, json).apply()
        } catch (_: Exception) {
            // Serialisation failure is non-fatal; the worst outcome is the queue
            // is not persisted for this particular update.
        }
    }

    /**
     * Restore the queue from SharedPreferences on app start.
     * Silently no-ops if no data is stored or if deserialisation fails.
     */
    private fun restoreSmsQueue() {
        val json = smsPrefs.getString(KEY_SMS_QUEUE, null) ?: return
        try {
            val drafts = Json.decodeFromString(ListSerializer(SmsExpenseDraft.serializer()), json)
            if (drafts.isNotEmpty()) _smsReviewFlow.value = drafts
        } catch (_: Exception) {
            // Corrupted / incompatible stored data — start with an empty queue.
            smsPrefs.edit().remove(KEY_SMS_QUEUE).apply()
        }
    }

    fun enqueueSmsReview(draft: SmsExpenseDraft) {
        // Skip if the exact same raw SMS is already waiting for review.
        // Once the user skips (removes the draft), the same SMS can be re-detected.
        if (draft.rawSms.isNotBlank() &&
            _smsReviewFlow.value.any { it.rawSms == draft.rawSms }) return
        _smsReviewFlow.update { it + draft }
        persistSmsQueue(_smsReviewFlow.value)
    }

    fun dequeueSmsReview(draftId: String) {
        _smsReviewFlow.update { list -> list.filterNot { it.id == draftId } }
        persistSmsQueue(_smsReviewFlow.value)
    }

    /**
     * Removes any pending draft whose amount and title match the given values.
     * Called by [SilentAddReceiver] after a notification "Add" tap so the same
     * transaction doesn't appear again in the in-app review queue.
     */
    fun dequeueSmsReviewByContent(amount: BigDecimal, title: String) {
        _smsReviewFlow.update { list ->
            list.filterNot {
                it.amount.compareTo(amount) == 0 &&
                it.title.equals(title, ignoreCase = true)
            }
        }
        persistSmsQueue(_smsReviewFlow.value)
    }

    // ─── Services & stores ───────────────────────────────────────────────────

    lateinit var authService: AuthService
    lateinit var syncService: SyncService
    lateinit var expenseStore: ExpenseStore
    lateinit var categoryStore: CategoryStore
    lateinit var categoryEmojiStore: CategoryEmojiStore
    lateinit var categoryColorStore: CategoryColorStore
    lateinit var subscriptionStore: SubscriptionStore
    lateinit var personalizationStore: PersonalizationStore
    lateinit var billingService: BillingService

    override fun onCreate() {
        super.onCreate()
        FirebaseApp.initializeApp(this)

        authService = AuthService(this)
        syncService = SyncService()
        categoryStore = CategoryStore(this)
        categoryEmojiStore = CategoryEmojiStore(this)
        categoryColorStore = CategoryColorStore(this)
        expenseStore = ExpenseStore(this, syncService)
        subscriptionStore = SubscriptionStore(this)
        personalizationStore = PersonalizationStore(this)
        billingService = BillingService(this, subscriptionStore)
        billingService.initialize()

        NotificationService.ensureChannel(this)

        // Restore any drafts that were pending when the process was last killed.
        restoreSmsQueue()

        // Pre-fetch Gemini key so SMSReceiver doesn't pay the cost inside goAsync()
        CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            runCatching {
                val config = Firebase.remoteConfig
                config.fetchAndActivate().await()
                geminiApiKey = config.getString("gemini_api_key")
            }
        }
    }

    companion object {
        private const val SMS_PREFS_NAME = "saviour_sms_queue"
        private const val KEY_SMS_QUEUE  = "pendingDrafts"
    }
}
