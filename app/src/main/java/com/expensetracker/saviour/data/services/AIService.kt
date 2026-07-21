package com.expensetracker.saviour.data.services

import com.google.firebase.remoteconfig.ktx.remoteConfig
import com.google.firebase.remoteconfig.ktx.remoteConfigSettings
import com.google.firebase.ktx.Firebase
import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.models.ChatMessage
import com.expensetracker.saviour.data.models.Expense
import com.expensetracker.saviour.data.models.ExpenseSummary
import com.expensetracker.saviour.data.models.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.buildJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

// MARK: - Domain types

sealed class AIServiceError(msg: String) : Exception(msg) {
    object NoApiKey : AIServiceError("No API key configured")
    class NetworkError(cause: Throwable) : AIServiceError(cause.localizedMessage ?: "Network error")
    class HttpError(val code: Int, val body: String) : AIServiceError("HTTP $code: $body")
    object ParseError : AIServiceError("Could not parse response")
}

data class AILogItem(
    val title: String,
    val amount: BigDecimal,
    val category: Category,
    val type: TransactionType,
    val date: Date,
)

sealed class AIAction {
    data class Log(val item: AILogItem) : AIAction()
    data class MultiLog(val items: List<AILogItem>) : AIAction()
    object DeleteLast : AIAction()
    data class DeleteMatch(val title: String) : AIAction()
    data class SetCategoryBudget(val categoryId: String, val amount: BigDecimal) : AIAction()
    object Chat : AIAction()
}

data class AIResult(val reply: String, val action: AIAction)

/**
 * Gemini API client — mirrors ClaudeService.swift (named AIService here for consistency).
 * Key delivery: Firebase Remote Config parameter `gemini_api_key`.
 */
object AIService {

    private var remoteApiKey: String = ""
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }
    private val modelFallbacks = listOf(
        "gemini-2.5-flash",
        "gemini-2.0-flash",
        "gemini-2.0-flash-lite",
        "gemini-flash-latest",
    )

    suspend fun fetchRemoteKey(minimumFetchIntervalSeconds: Long = 0) {
        val config = Firebase.remoteConfig
        config.setConfigSettingsAsync(
            remoteConfigSettings { minimumFetchIntervalInSeconds = minimumFetchIntervalSeconds }
        ).await()
        runCatching { config.fetchAndActivate().await() }
        val key = listOf("gemini_api_key", "Gemini_api_key")
            .map { config.getString(it).trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()
        if (key.isNotEmpty()) remoteApiKey = key
    }

    suspend fun process(
        message: String,
        expenses: List<Expense>,
        summary: ExpenseSummary,
        customCategories: List<Category> = emptyList(),
        recentMessages: List<ChatMessage> = emptyList(),
        categoryBudgets: Map<String, Double> = emptyMap(),
        personality: com.expensetracker.saviour.data.stores.Personality = com.expensetracker.saviour.data.stores.Personality.FRIENDLY,
    ): AIResult = withContext(Dispatchers.IO) {
        if (remoteApiKey.isEmpty()) fetchRemoteKey()
        val key = remoteApiKey
        if (key.isEmpty()) throw AIServiceError.NoApiKey

        val context = buildContext(expenses, summary, categoryBudgets)
        val contents = buildContents(context, recentMessages, message)

        val payload = buildJsonObject {
            putJsonObject("system_instruction") {
                putJsonArray("parts") {
                    add(buildJsonObject { put("text", systemPrompt(customCategories, personality)) })
                }
            }
            put("contents", kotlinx.serialization.json.JsonArray(contents))
            putJsonObject("generationConfig") {
                put("maxOutputTokens", 2048)
                put("temperature", 0.2)
                put("responseMimeType", "application/json")
            }
        }

        val available = listGenerateContentModels(key)
        val preferred = modelFallbacks.filter { available.contains(it) }
        val rest = available.filterNot { modelFallbacks.contains(it) }
        val candidates = preferred.ifEmpty { modelFallbacks } + rest

        var lastError: Throwable = AIServiceError.ParseError
        for (model in candidates) {
            try {
                return@withContext callModel(key, model, payload.toString(), customCategories)
            } catch (e: AIServiceError.HttpError) {
                if (e.code == 404) { lastError = AIServiceError.HttpError(404, "$model not available"); continue }
                if (e.code == 429) { lastError = AIServiceError.HttpError(429, "Quota exceeded — try again shortly"); continue }
                if (e.code == 401) {
                    // Key may be stale — force-refresh so the next user message retries with a fresh key.
                    remoteApiKey = ""
                    runCatching { fetchRemoteKey() }
                }
                throw e
            }
        }
        throw lastError
    }

    // ----- HTTP -----

    private suspend fun listGenerateContentModels(key: String): List<String> = withContext(Dispatchers.IO) {
        val url = "https://generativelanguage.googleapis.com/v1beta/models?key=$key"
        runCatching {
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val body = resp.body?.string().orEmpty()
                val obj = Json.parseToJsonElement(body).jsonObject
                val models = obj["models"]?.jsonArray ?: return@withContext emptyList()
                models.mapNotNull { m ->
                    val o = m.jsonObject
                    val name = o["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val supported = o["supportedGenerationMethods"]?.jsonArray
                        ?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: return@mapNotNull null
                    if (!supported.contains("generateContent")) null
                    else name.removePrefix("models/")
                }
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun callModel(
        key: String,
        model: String,
        payloadJson: String,
        customCategories: List<Category>,
    ): AIResult = withContext(Dispatchers.IO) {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key"
        val req = Request.Builder()
            .url(url)
            .post(payloadJson.toRequestBody("application/json".toMediaType()))
            .build()

        val resp = try {
            httpClient.newCall(req).execute()
        } catch (t: Throwable) {
            throw AIServiceError.NetworkError(t)
        }

        resp.use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw AIServiceError.HttpError(r.code, body)
            val obj = runCatching { Json.parseToJsonElement(body).jsonObject }
                .getOrElse { throw AIServiceError.ParseError }
            val text = obj["candidates"]?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("content")?.jsonObject
                ?.get("parts")?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
                ?: throw AIServiceError.ParseError
            return@withContext parseResult(text, customCategories)
        }
    }

    // ----- Prompt + context -----

    private fun systemPrompt(customCategories: List<Category>, personality: com.expensetracker.saviour.data.stores.Personality = com.expensetracker.saviour.data.stores.Personality.FRIENDLY): String {
        val builtIn = "\"food\" | \"transport\" | \"shopping\" | \"entertainment\" | \"bills\" | \"health\" | \"groceries\" | \"rent\" | \"family\" | \"other\""
        val custom = if (customCategories.isEmpty()) "" else " | " +
            customCategories.joinToString(" | ") { "\"${it.name.lowercase()}\"" }
        val categoryOptions = builtIn + custom
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        val personalityInstruction = com.expensetracker.saviour.data.coach.PersonalityEngine.aiPersonalityInstruction(personality)
        val isMumbai = personality == com.expensetracker.saviour.data.stores.Personality.MUMBAI

        return """
        You are Saviour, a personal finance assistant for Indian users. Currency is ₹ (Indian Rupees).
        Today's date is $today.
        You ONLY handle personal finance topics: logging expenses/income, spending summaries, budgeting advice, and financial questions.
        If the user asks about anything unrelated to personal finance or money, respond with action "chat" and a reply like "${if (isMumbai) "Arre bhai, sirf finance ka kaam karta hun main! 😄" else "I can only help with finance and expense tracking."}".

        PERSONALITY — follow this strictly for every reply field:
        $personalityInstruction

        Respond ONLY with a single valid JSON object — no markdown, no extra text.
        The "reply" field in every response MUST follow the PERSONALITY tone above — especially for Hinglish Mode, always use Hinglish in every reply. For all other modes, always reply in English only regardless of prior conversation language.

        For a SINGLE expense:
        {
          "action": "log",
          "title": "Merchant or description (Title Case)",
          "amount": 0.0,
          "category": $categoryOptions,
          "type": "expense" | "income",
          "date": "YYYY-MM-DD (only if user specified a past date; omit for today)",
          "reply": "${if (isMumbai) "Hinglish reply e.g. 'Kadak! ₹450 Zomato log ho gaya 🍱'" else "Short friendly reply (≤12 words)"}"
        }

        For MULTIPLE expenses in one message:
        {
          "action": "multi_log",
          "date": "YYYY-MM-DD (only if user specified a past date; omit for today)",
          "items": [{"title": "Chai", "amount": 30, "category": "food", "type": "expense"}],
          "reply": "${if (isMumbai) "Hinglish reply e.g. 'Bhai, 3 kharche log ho gaye! Total ₹X 💸'" else "Logged N expenses. Total ₹X."}"
        }

        For per-category budget:
        {
          "action": "set_category_budget",
          "category": $categoryOptions,
          "amount": 5000,
          "reply": "${if (isMumbai) "Hinglish reply e.g. 'Set hai! Food budget ₹5,000 fix kar diya 🔥'" else "Food budget set to ₹5,000 per month."}"
        }

        For delete / chat / off-topic:
        {
          "action": "delete_last" | "delete_match" | "chat",
          "delete_title": "fuzzy title to match for deletion",
          "reply": "${if (isMumbai) "Hinglish reply — must use Mumbai slang and emojis" else "Short friendly reply (≤12 words)"}"
        }

        CRITICAL — Questions vs Expenses:
        A message is a QUESTION (action: chat) if it starts with or contains: how, why, what, which, where, when, compare, am I, show me, tell me, analyse, analyze, is my, are my, can I, should I, help me, give me, explain, summarize, summarise, suggest, recommend, rate, score.
        NEVER log a question as an expense — even if it mentions a number, amount, or category name.
        Examples that must ALWAYS be action "chat":
        - "Why is my food spending increasing?" → chat
        - "How can I reduce Food by ₹389 this month?" → chat (this is advice, not a spend)
        - "Which budget am I closest to exceeding?" → chat
        - "How much did I spend on food?" → chat
        - "Compare this month vs last month" → chat
        - "What are my biggest expenses?" → chat
        - "Which merchant did I spend the most at?" → chat, group transaction titles by merchant and sum amounts, reply with top 3
        - "Where did I spend the most?" → chat, reply with top category and amount
        - "Give me a financial health score out of 100" → chat, analyse spending and give a score with brief reasoning (never log this)
        - "Explain my spending like I'm five" → chat, give a simple friendly explanation
        - "Suggest ways to save money" → chat, give actionable tips based on transaction history
        - "Food vs Groceries" → chat, compare the two category totals and highlight the difference
        ${if (isMumbai) """
        Hinglish Mode examples (always reply like this):
        - "Shopping kamm kaise karu?" → {"action":"chat","reply":"Arre yaar, shopping pe ₹5,789 ho gaya! Pehle ek cap lagaate hain — ₹4,000 theek rahega kya? 🛍️"}
        - "Kamm karna hai" → {"action":"chat","reply":"Chal bhai, ₹4,000 ka shopping budget set karte hain — ₹1,789 bachega is mahine! Set hai? 💰"}
        - "Mera paisa kuthe jato?" → {"action":"chat","reply":"Bhai, sabse jada food pe ₹X aur shopping pe ₹Y gaya is mahine 👀"}
        """ else ""}

        Rules:
        - multi_log when user lists 2+ expenses
        - k/K suffix means ×1000
        - Strip ₹, Rs, INR from amounts before parsing
        - Income signals: salary, received, credit, refund, freelance, stipend, bonus, earned → type: income
        - Delete signals: delete, remove, undo, erase
        - Bank SMS → extract amount and merchant, action: log
        - Spend/summary/budget questions → action: chat, reply contains the actual analysis (up to 80 words)
        - reply must always be present; ≤12 words for logging; up to 80 for summaries
        - India categories: rent/PG → "rent"; maid/bai/family expense → "family"; kirana/zepto/blinkit/bigbasket → "groceries"; auto/rapido/uber/ola/petrol/metro → "transport"; airtel/jio/recharge/EMI/electricity → "bills"
        - UPI payments: gpay/phonepe/paytm prefix is just the payment method — classify by merchant/item
        """.trimIndent()
    }

    private fun buildContext(
        expenses: List<Expense>,
        summary: ExpenseSummary,
        categoryBudgets: Map<String, Double> = emptyMap(),
    ): String {
        if (expenses.isEmpty()) return ""
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val txLines = expenses.take(50).joinToString("\n") { e ->
            val d = fmt.format(Date(e.createdAtEpochMs))
            val t = if (e.type == TransactionType.income) "income" else "expense"
            "- $d | ${e.title}: ₹${e.amount} [${e.category.name}, $t]"
        }
        val catTotals = mutableMapOf<String, BigDecimal>()
        for (e in expenses) if (e.type == TransactionType.expense) {
            catTotals[e.category.name] = (catTotals[e.category.name] ?: BigDecimal.ZERO) + e.amount
        }
        val catLines = catTotals.entries.sortedByDescending { it.value }
            .joinToString("\n") { "  ${it.key}: ₹${it.value}" }
        val overflow = if (expenses.size > 50) "\n...and ${expenses.size - 50} older transactions" else ""

        val budgetSection = if (categoryBudgets.isNotEmpty()) {
            val budgetLines = categoryBudgets.entries.joinToString("\n") { (catId, limit) ->
                val catName = catId.replaceFirstChar { it.uppercase() }
                val spent = catTotals[catName] ?: catTotals.entries
                    .firstOrNull { it.key.lowercase() == catId.lowercase() }?.value ?: BigDecimal.ZERO
                val remaining = BigDecimal.valueOf(limit) - spent
                val pct = if (limit > 0) (spent.toDouble() / limit * 100).toInt() else 0
                "  $catName: budget ₹$limit | spent ₹$spent ($pct%) | remaining ₹$remaining"
            }
            "\n\nCategory budgets (monthly):\n$budgetLines"
        } else {
            "\n\nCategory budgets: none set"
        }

        return "[Transaction history (${expenses.size} total):\n$txLines$overflow\n\nCategory totals (all time, expenses only):\n$catLines$budgetSection\n\nSpending totals — Today: ₹${summary.todayTotal} | This week: ₹${summary.weekTotal} | This month: ₹${summary.monthTotal}]"
    }

    private fun buildContents(
        context: String,
        history: List<ChatMessage>,
        currentMessage: String,
    ): List<JsonObject> {
        // Gemini requires strict user/model alternation, starting with user.
        val turns = history.takeLast(10).filter { it.text.isNotEmpty() }.toMutableList()
        while (turns.isNotEmpty() && turns.first().role == ChatMessage.Role.assistant) turns.removeAt(0)

        val alternating = mutableListOf<ChatMessage>()
        for (msg in turns) {
            val last = alternating.lastOrNull()
            if (last != null && last.role == msg.role) {
                alternating[alternating.size - 1] = last.copy(text = last.text + "\n" + msg.text)
            } else alternating += msg
        }

        val contents = mutableListOf<JsonObject>()
        alternating.forEachIndexed { i, m ->
            val role = if (m.role == ChatMessage.Role.user) "user" else "model"
            val text = if (i == 0 && m.role == ChatMessage.Role.user && context.isNotEmpty())
                "$context\n\n${m.text}" else m.text
            contents += buildJsonObject {
                put("role", role)
                putJsonArray("parts") { add(buildJsonObject { put("text", text) }) }
            }
        }
        val hasInjectedContext = alternating.firstOrNull()?.role == ChatMessage.Role.user && context.isNotEmpty()
        val currentText = if (!hasInjectedContext && context.isNotEmpty())
            "$context\n\n$currentMessage" else currentMessage
        contents += buildJsonObject {
            put("role", "user")
            putJsonArray("parts") { add(buildJsonObject { put("text", currentText) }) }
        }
        return contents
    }

    // ----- Response parsing -----

    /** Regex to pull the reply value even from a truncated JSON response. */
    private val replyRegex = Regex(""""reply"\s*:\s*"((?:[^"\\]|\\.)*)""")

    private fun parseResult(text: String, customCategories: List<Category>): AIResult {
        val trimmed = text.trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')

        // Happy path — valid JSON bounds found
        val jsonString = if (start >= 0 && end > start) trimmed.substring(start, end + 1) else null
        val obj = jsonString?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }

        // If JSON parse failed (truncated / malformed), rescue the reply field via regex
        if (obj == null) {
            val rescued = replyRegex.find(trimmed)?.groupValues?.getOrNull(1)
            if (!rescued.isNullOrBlank()) {
                return AIResult(rescued, AIAction.Chat)
            }
            // Nothing salvageable — return neutral fallback
            return AIResult("I'm not sure how to help with that. Try logging an expense like \"coffee 50\".", AIAction.Chat)
        }

        val action  = obj["action"]?.jsonPrimitive?.contentOrNull ?: "chat"
        val reply   = obj["reply"]?.jsonPrimitive?.contentOrNull ?: "Got it."
        val title   = (obj["title"]?.jsonPrimitive?.contentOrNull ?: "Expense").titleCased()
        val amount  = decimalFrom(obj["amount"])
        val catStr  = obj["category"]?.jsonPrimitive?.contentOrNull ?: "other"
        val typeStr = obj["type"]?.jsonPrimitive?.contentOrNull ?: "expense"
        val delTitle = obj["delete_title"]?.jsonPrimitive?.contentOrNull ?: ""
        val txDate  = obj["date"]?.jsonPrimitive?.contentOrNull?.let { parseISODate(it) } ?: Date()

        val category = resolveCategory(catStr, customCategories)
        val txType = if (typeStr == "income") TransactionType.income else TransactionType.expense

        return when (action) {
            "log" -> AIResult(reply, AIAction.Log(
                AILogItem(title, amount, category, txType, txDate)
            ))
            "multi_log" -> {
                val rawItems = obj["items"]?.jsonArray ?: kotlinx.serialization.json.JsonArray(emptyList())
                val items = rawItems.map { it.jsonObject }.map { item ->
                    AILogItem(
                        title = (item["title"]?.jsonPrimitive?.contentOrNull ?: "Expense").titleCased(),
                        amount = decimalFrom(item["amount"]),
                        category = resolveCategory(item["category"]?.jsonPrimitive?.contentOrNull ?: "other", customCategories),
                        type = if (item["type"]?.jsonPrimitive?.contentOrNull == "income") TransactionType.income else TransactionType.expense,
                        date = item["date"]?.jsonPrimitive?.contentOrNull?.let { parseISODate(it) } ?: txDate,
                    )
                }
                if (items.size > 1) AIResult(reply, AIAction.MultiLog(items))
                else AIResult(reply, AIAction.Log(items.firstOrNull() ?: AILogItem(title, amount, category, txType, txDate)))
            }
            "delete_last" -> AIResult(reply, AIAction.DeleteLast)
            "delete_match" -> AIResult(reply, AIAction.DeleteMatch(delTitle))
            "set_category_budget" -> AIResult(reply, AIAction.SetCategoryBudget(resolveCategory(catStr, customCategories).id, amount))
            else -> AIResult(reply, AIAction.Chat)
        }
    }

    private fun resolveCategory(catStr: String, customCategories: List<Category>): Category {
        val all = Category.allBuiltIn + customCategories
        val s = catStr.lowercase()
        return all.firstOrNull { it.name.lowercase() == s }
            ?: all.firstOrNull { it.id == s }
            ?: Category.other
    }

    private fun parseISODate(s: String): Date? {
        return runCatching {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(s) ?: return null
            if (date.after(Date())) null else date
        }.getOrNull()
    }

    private fun decimalFrom(v: kotlinx.serialization.json.JsonElement?): BigDecimal {
        if (v == null) return BigDecimal.ZERO
        val p = (v as? kotlinx.serialization.json.JsonPrimitive) ?: return BigDecimal.ZERO
        return p.doubleOrNull?.let { BigDecimal.valueOf(it) }
            ?: p.contentOrNull?.toDoubleOrNull()?.let { BigDecimal.valueOf(it) }
            ?: BigDecimal.ZERO
    }
}

private fun String.titleCased(): String = split(" ").joinToString(" ") { w ->
    w.lowercase().replaceFirstChar { it.titlecase() }
}
