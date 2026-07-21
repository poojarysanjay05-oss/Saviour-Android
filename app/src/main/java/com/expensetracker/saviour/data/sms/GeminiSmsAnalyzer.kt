package com.expensetracker.saviour.data.sms

import android.util.Log
import com.expensetracker.saviour.data.models.Category
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.math.BigDecimal
import java.util.concurrent.TimeUnit

/**
 * Gemini-powered fallback for SMS messages where regex confidence is below the threshold.
 *
 * Only the raw bank SMS body is sent — no personal data is added or inferred.
 * The bank already transmitted this text to the user's device; we are simply
 * asking the model to structure it. No SMS content is stored or logged by Saviour.
 *
 * Call [analyze] to get enriched fields; call [categorize] for a category-only lookup.
 * Both return null gracefully on network failure, parse error, or missing API key.
 *
 * @param apiKey Gemini API key from Firebase Remote Config ("gemini_api_key").
 *               Pass blank to disable Gemini enrichment entirely.
 */
class GeminiSmsAnalyzer(private val apiKey: String) {

    companion object {
        private const val TAG = "GeminiSmsAnalyzer"
        private const val GEMINI_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash-lite:generateContent"
        private val VALID_CATEGORY_IDS = setOf(
            "food", "groceries", "transport", "shopping", "entertainment",
            "bills", "health", "rent", "family", "pets", "other",
        )
    }

    /** Structured result from a Gemini SMS analysis call. */
    data class GeminiSmsResult(
        val type: SmsTransactionType?,
        val amount: BigDecimal?,
        val account: String?,
        val merchant: String?,
        val date: String?,
        val reference: String?,
        val category: Category?,
    )

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .callTimeout(8, TimeUnit.SECONDS) // Keep within BroadcastReceiver goAsync() budget
            .build()
    }

    /**
     * Full analysis: returns all extractable fields, or null on any failure.
     * Suspends on an IO dispatcher; safe to call from any coroutine scope.
     */
    suspend fun analyze(smsBody: String): GeminiSmsResult? = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            Log.d(TAG, "API key not configured — skipping Gemini enrichment")
            return@withContext null
        }
        runCatching {
            val responseBody = makeRequest(smsBody)
            parseResponse(responseBody)
        }.onFailure { e ->
            Log.e(TAG, "Gemini SMS analysis failed: ${e.message}")
        }.getOrNull()
    }

    /** Category-only lookup — uses [analyze] internally. */
    suspend fun categorize(smsBody: String): Category? =
        analyze(smsBody)?.category

    // ─────────────────────────────────────────────────────────────────────────

    private fun makeRequest(smsBody: String): String {
        val prompt = buildPrompt(smsBody)
        val body = buildRequestJson(prompt)
        val request = Request.Builder()
            .url("$GEMINI_URL?key=$apiKey")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        return httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            response.body?.string() ?: error("Empty response body")
        }
    }

    private fun buildPrompt(smsBody: String): String {
        // Double-escaping: smsBody goes inside a JSON string that is itself in JSON.
        val escapedSms = smsBody
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", " ")
            .replace("\r", "")
        return """You are an Indian bank SMS transaction parser. Extract all transaction fields from the SMS.
Return ONLY a single valid JSON object — no markdown, no explanation. Use null for unknown fields.
{
  "type": "debit" or "credit" or "unknown",
  "amount": number or null,
  "account": "last 4-6 digits of account/card" or null,
  "merchant": "clean payee or merchant name" or null,
  "date": "date string as it appears in SMS" or null,
  "reference": "reference or transaction number" or null,
  "category": one of [food,groceries,transport,shopping,entertainment,bills,health,rent,family,pets,other]
}
SMS: "$escapedSms""""
    }

    private fun buildRequestJson(prompt: String): String {
        // Manual JSON construction to avoid pulling in a serialization dependency here.
        val escaped = prompt
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
        return """{"contents":[{"parts":[{"text":"$escaped"}]}],"generationConfig":{"temperature":0,"maxOutputTokens":300}}"""
    }

    private fun parseResponse(responseBody: String): GeminiSmsResult? {
        return try {
            val root = Json.parseToJsonElement(responseBody).jsonObject
            val text = root["candidates"]
                ?.jsonArray?.getOrNull(0)?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("parts")?.jsonArray?.getOrNull(0)?.jsonObject
                ?.get("text")?.jsonPrimitive?.contentOrNull
                ?: return null

            // Extract JSON block — model may wrap in ```json ... ```
            val jsonText = Regex("""\{[\s\S]+\}""").find(text)?.value ?: return null
            val obj = Json { ignoreUnknownKeys = true }.parseToJsonElement(jsonText).jsonObject

            val typeStr   = obj["type"]?.jsonPrimitive?.contentOrNull
            val amountD   = runCatching { obj["amount"]?.jsonPrimitive?.doubleOrNull }.getOrNull()
            val account   = obj["account"]?.jsonPrimitive?.contentOrNull?.takeIf { it != "null" }
            val merchant  = obj["merchant"]?.jsonPrimitive?.contentOrNull?.takeIf { it != "null" }
            val date      = obj["date"]?.jsonPrimitive?.contentOrNull?.takeIf { it != "null" }
            val reference = obj["reference"]?.jsonPrimitive?.contentOrNull?.takeIf { it != "null" }
            val catId     = obj["category"]?.jsonPrimitive?.contentOrNull

            GeminiSmsResult(
                type = when (typeStr) {
                    "debit"  -> SmsTransactionType.debit
                    "credit" -> SmsTransactionType.credit
                    else     -> SmsTransactionType.unknown
                },
                amount    = amountD?.let { BigDecimal.valueOf(it) },
                account   = account,
                merchant  = merchant,
                date      = date,
                reference = reference,
                // Normalize to lowercase so "Food" and "food" both resolve correctly
                category  = catId?.lowercase()?.takeIf { it in VALID_CATEGORY_IDS }?.let { Category.from(it) },
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse Gemini response: ${e.message}")
            null
        }
    }
}
