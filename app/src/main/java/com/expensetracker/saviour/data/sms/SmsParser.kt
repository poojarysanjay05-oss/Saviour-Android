package com.expensetracker.saviour.data.sms

import android.content.Context
import android.util.Log
import com.expensetracker.saviour.SaviourApplication
import com.expensetracker.saviour.data.models.Category
import com.google.firebase.ktx.Firebase
import com.google.firebase.remoteconfig.ktx.remoteConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Public entry point for the SMS transaction parsing pipeline.
 *
 * Instantiate once per [Context] (e.g. in [SMSReceiver.onReceive] via the
 * application context) and reuse the instance for all SMS in that session.
 *
 * Usage — async (full pipeline, Gemini enrichment if confidence < 70):
 * ```kotlin
 * val result: ParsedTransaction? = SmsParser(context).parse(smsBody)
 * ```
 *
 * Usage — sync (regex-only, safe to call from main thread or BroadcastReceiver):
 * ```kotlin
 * val result: ParsedTransaction? = SmsParser(context).parseSync(smsBody)
 * ```
 *
 * Teaching a merchant correction:
 * ```kotlin
 * smsParser.teach(merchant = "Vikram Nanhelal", category = Category.food)
 * ```
 *
 * The Gemini API key is fetched lazily from Firebase Remote Config on the first
 * [parse] call. [parseSync] never makes network calls.
 *
 * @param context Any [Context]; application context is stored internally.
 */
class SmsParser(context: Context) {

    companion object {
        private const val TAG             = "SmsParser"
        private const val PREFS_NAME      = "saviour_prefs"
        private const val REMOTE_KEY_API  = "gemini_api_key"
    }

    private val appContext = context.applicationContext

    // ── Shared prefs for learned mappings ────────────────────────────────────
    val learningRepo: MerchantLearningRepository by lazy {
        MerchantLearningRepository(
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        )
    }

    // ── Gemini key cache ──────────────────────────────────────────────────────
    private var cachedApiKey: String? = null

    // ── Engines ───────────────────────────────────────────────────────────────
    /** Engine without Gemini — used by [parseSync]. */
    private val syncEngine: TransactionDetectionEngine by lazy {
        val classifier = MerchantClassifier(learningRepo = learningRepo, geminiAnalyzer = null)
        TransactionDetectionEngine(classifier = classifier, geminiAnalyzer = null)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Public API
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Full pipeline. Suspends to fetch the Gemini API key on the first call,
     * then runs the detection pipeline (including Gemini enrichment if needed).
     *
     * Safe to call from any coroutine scope, including a [BroadcastReceiver]
     * using [goAsync].
     */
    suspend fun parse(smsBody: String): ParsedTransaction? {
        val apiKey = fetchApiKey()
        val gemini = if (apiKey.isNotBlank()) GeminiSmsAnalyzer(apiKey) else null
        val classifier = MerchantClassifier(learningRepo = learningRepo, geminiAnalyzer = gemini)
        val engine = TransactionDetectionEngine(classifier = classifier, geminiAnalyzer = gemini)
        return engine.detect(smsBody).also { result ->
            Log.d(TAG, "parse() → $result")
        }
    }

    /**
     * Regex-only pipeline. No network calls, no coroutine suspension.
     * Always returns immediately. Suitable for [BroadcastReceiver.onReceive]
     * without [goAsync], or anywhere a synchronous result is needed fast.
     */
    fun parseSync(smsBody: String): ParsedTransaction? {
        // syncEngine.detect is a suspend function, but with no async work behind it
        // (both geminiAnalyzer and Gemini stage are null), so we run it in a
        // blocking manner on the calling thread.
        return kotlinx.coroutines.runBlocking { syncEngine.detect(smsBody) }.also { result ->
            Log.d(TAG, "parseSync() → $result")
        }
    }

    /**
     * Record that the user assigned [category] to [merchant].
     * Future detections from the same merchant will use this category directly
     * (skipping DB lookup and Gemini).
     *
     * Call this from the EditExpense screen's onSave when the user changes
     * a suggested category.
     */
    fun teach(merchant: String, category: Category) {
        if (merchant.isBlank()) return
        learningRepo.learnMapping(merchant, category)
        Log.d(TAG, "Learned: '$merchant' → ${category.id}")
    }

    /**
     * Forget a previously-learned mapping, reverting to DB / Gemini classification.
     */
    fun forget(merchant: String) {
        learningRepo.clearMapping(merchant)
    }

    // ─────────────────────────────────────────────────────────────────────────

    private suspend fun fetchApiKey(): String {
        cachedApiKey?.let { return it }
        // Fast path: use key already pre-fetched by SaviourApplication at startup.
        // This avoids a Remote Config network call inside goAsync() in SMSReceiver.
        val appKey = (appContext as? SaviourApplication)?.geminiApiKey.orEmpty()
        if (appKey.isNotBlank()) {
            cachedApiKey = appKey
            Log.d(TAG, "API key from Application cache: ok")
            return appKey
        }
        // Fallback: fetch ourselves (e.g. if accessed outside the main process)
        return withContext(Dispatchers.IO) {
            runCatching {
                val config = Firebase.remoteConfig
                config.fetchAndActivate().await()
                config.getString(REMOTE_KEY_API)
            }.getOrDefault("").also { key ->
                if (key.isNotBlank()) cachedApiKey = key
                Log.d(TAG, "API key fetched directly: ${if (key.isNotBlank()) "ok" else "missing"}")
            }
        }
    }
}
