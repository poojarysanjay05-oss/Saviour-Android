package com.expensetracker.saviour.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.expensetracker.saviour.data.coach.BudgetAlertService
import com.expensetracker.saviour.data.coach.BudgetInsightEngine
import com.expensetracker.saviour.data.coach.DynamicActionChipService
import com.expensetracker.saviour.data.coach.NudgeEngine
import com.expensetracker.saviour.data.coach.SavingsCoachEngine
import com.expensetracker.saviour.data.coach.SmartResponseEngine
import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.models.ChatMessage
import com.expensetracker.saviour.data.models.CurrencyFormatter
import com.expensetracker.saviour.data.models.Expense
import com.expensetracker.saviour.data.models.TransactionType
import com.expensetracker.saviour.data.parsers.BudgetSuggestionService
import com.expensetracker.saviour.data.parsers.DeleteExpenseParser
import com.expensetracker.saviour.data.parsers.DeleteExpenseRequest
import com.expensetracker.saviour.data.parsers.ExpenseParser
import com.expensetracker.saviour.data.parsers.FinanceQueryService
import com.expensetracker.saviour.data.parsers.IndiaBudgetInsights
import com.expensetracker.saviour.data.parsers.IndiaExpenseParser
import com.expensetracker.saviour.data.parsers.SMSBillParser
import com.expensetracker.saviour.data.parsers.SMSTransactionParser
import com.expensetracker.saviour.data.services.AIAction
import com.expensetracker.saviour.data.services.AIService
import com.expensetracker.saviour.data.services.AIServiceError
import com.expensetracker.saviour.data.services.ScannedExpenseData
import com.expensetracker.saviour.data.services.SyncService
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.expensetracker.saviour.data.stores.CategoryStore
import com.expensetracker.saviour.data.stores.ExpenseStore
import com.expensetracker.saviour.data.stores.PendingBillReminder
import com.expensetracker.saviour.data.stores.SubscriptionStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.util.UUID

/**
 * The central "handleInput" dispatcher from ExpenseModels.swift, restructured for Android.
 * Owns ExpenseStore + SyncService + CategoryStore. Created once at app startup and shared.
 */
class ChatViewModel(
    application: Application,
    val syncService: SyncService,
    val expenseStore: ExpenseStore,
    val categoryStore: CategoryStore,
    val subscriptionStore: SubscriptionStore,
    val personalizationStore: com.expensetracker.saviour.data.stores.PersonalizationStore,
) : AndroidViewModel(application) {

    private var lastAICallEpochMs: Long = 0

    /** Set to true when a paywall should be shown; reset by MainActivity after showing. */
    var paywallRequested by mutableStateOf(false)

    private val FREE_LOG_LIMIT = 50

    /**
     * Attempts to add an expense, enforcing the 50-expense free-tier limit.
     * Returns true if the expense was added, false if the paywall was triggered.
     */
    private suspend fun tryAddExpense(expense: Expense): Boolean {
        if (!subscriptionStore.isPro.value) {
            val count = expenseStore.expenses.count { it.type == TransactionType.expense }
            if (count >= FREE_LOG_LIMIT) {
                finishAssistant(ChatMessage(
                    role = ChatMessage.Role.assistant,
                    text = "You've hit your free limit. Upgrade to Plus to log without limits.",
                ))
                return false
            }
        }
        expenseStore.addExpense(expense)
        return true
    }

    /**
     * Batch variant — logs as many expenses as the remaining free quota allows,
     * then shows the paywall if the list was cut short.
     */
    private suspend fun tryAddExpenses(expenses: List<Expense>): Boolean {
        if (subscriptionStore.isPro.value) {
            expenseStore.addExpenses(expenses)
            return true
        }
        val current = expenseStore.expenses.count { it.type == TransactionType.expense }
        val remaining = FREE_LOG_LIMIT - current
        if (remaining <= 0) {
            finishAssistant(ChatMessage(
                role = ChatMessage.Role.assistant,
                text = "You've hit your free limit. Upgrade to Plus to log without limits.",
            ))
            return false
        }
        expenseStore.addExpenses(expenses.take(remaining))
        if (expenses.size > remaining) {
            finishAssistant(ChatMessage(
                role = ChatMessage.Role.assistant,
                text = "You've hit your free limit. Upgrade to Plus to log without limits.",
            ))
            return false
        }
        return true
    }

    fun handleInput(input: String) {
        val normalized = input.trim()
        if (normalized.isEmpty()) return
        viewModelScope.launch { dispatch(normalized) }
    }

    fun handleScannedReceipt(scanned: ScannedExpenseData) {
        viewModelScope.launch {
            expenseStore.isAssistantTyping = true
            val expense = Expense(
                id = UUID.randomUUID().toString(),
                title = scanned.title.ifBlank { "Receipt Scan" },
                amount = scanned.amount ?: BigDecimal.ZERO,
                category = scanned.category ?: Category.other,
                createdAtEpochMs = scanned.date?.time ?: System.currentTimeMillis(),
                type = TransactionType.expense,
            )
            
            if (expense.amount.signum() > 0) {
                if (!tryAddExpense(expense)) { expenseStore.isAssistantTyping = false; return@launch }
                BudgetAlertService.checkAndNotify(getApplication(), expenseStore.expenses, expenseStore.categoryBudgets)
                
                val reply = if (scanned.merchantName != null) {
                    "Logged ${CurrencyFormatter.string(expense.amount)} from ${scanned.merchantName}."
                } else {
                    "Logged your receipt for ${CurrencyFormatter.string(expense.amount)}."
                }
                
                finishAssistant(expenseAttachmentMessage(expense, reply))
            } else {
                finishAssistant(ChatMessage(
                    role = ChatMessage.Role.assistant,
                    text = "I scanned the receipt but couldn't find a clear total amount. Can you tell me how much it was?"
                ))
            }
        }
    }

    private suspend fun dispatch(input: String) {
        val pendingCat = expenseStore.pendingBudgetCategoryId
        if (pendingCat != null) {
            val amount = BudgetSuggestionService.parseBudgetAmount(input)
            if (amount != null && amount > 0) {
                expenseStore.pendingBudgetCategoryId = null
                expenseStore.appendMessage(ChatMessage.Role.user, input)
                expenseStore.isAssistantTyping = true
                expenseStore.categoryBudgets[pendingCat] = amount
                runCatching { syncService.saveCategoryBudget(pendingCat, amount) }
                val catName = (Category.allBuiltIn + categoryStore.customCategories)
                    .firstOrNull { it.id == pendingCat }?.name ?: pendingCat.replaceFirstChar { it.titlecase() }
                finishAssistant(ChatMessage(
                    role = ChatMessage.Role.assistant,
                    text = "$catName budget set to ${CurrencyFormatter.string(BigDecimal.valueOf(amount))}/month. I'll flag you when you're getting close 💪",
                ))
                return
            }
        }

        // 0b. Pending bill reminder — intercept "✓ Log as Paid" / "Dismiss" chip taps
        val pendingBill = expenseStore.pendingBillReminder
        if (pendingBill != null) {
            when (input) {
                "✓ Log as Paid" -> {
                    expenseStore.pendingBillReminder = null
                    expenseStore.appendMessage(ChatMessage.Role.user, "✓ Log as Paid")
                    expenseStore.isAssistantTyping = true
                    val expense = Expense(
                        id = UUID.randomUUID().toString(),
                        title = pendingBill.billerName,
                        amount = pendingBill.amount,
                        category = Category.bills,
                        createdAtEpochMs = pendingBill.dueDate?.time ?: System.currentTimeMillis(),
                        type = TransactionType.expense,
                    )
                    expenseStore.addExpense(expense)
                    BudgetAlertService.checkAndNotify(getApplication(), expenseStore.expenses, expenseStore.categoryBudgets)
                    finishAssistant(expenseAttachmentMessage(
                        expense,
                        "${pendingBill.billerName} bill of ${CurrencyFormatter.string(pendingBill.amount)} logged under Bills. ✓"
                    ))
                    return
                }
                "Dismiss" -> {
                    expenseStore.pendingBillReminder = null
                    expenseStore.appendMessage(ChatMessage.Role.user, "Dismiss")
                    expenseStore.isAssistantTyping = true
                    finishAssistant(ChatMessage(role = ChatMessage.Role.assistant, text = "Got it, I'll skip this one."))
                    return
                }
            }
        }

        expenseStore.appendMessage(ChatMessage.Role.user, input)
        expenseStore.isAssistantTyping = true

        val customCategories = categoryStore.customCategories
        val ctxExpenses = expenseStore.expenses.toList()

        // 0) Question guard — skip all local expense parsers for question-shaped messages
        val questionPrefixes = listOf(
            "how ", "why ", "what ", "which ", "where ", "when ", "compare ",
            "am i ", "are my ", "is my ", "show me", "tell me", "analyse", "analyze",
            "can i ", "should i ", "help me", "give me", "explain ", "summarize ",
            "summarise ", "suggest ", "recommend ", "rate ", "score "
        )
        val questionSubstrings = listOf(" vs ", " versus ", " vs. ")
        // Bare question words with no trailing content (e.g. user typed just "how")
        val bareQuestionWords = listOf("how", "why", "what", "which", "where", "when", "help")
        val lowerInput = input.trim().lowercase()
        if (questionPrefixes.any { lowerInput.startsWith(it) || lowerInput.contains(" $it") }
            || questionSubstrings.any { lowerInput.contains(it) }
            || lowerInput in bareQuestionWords) {
            // Route straight to Gemini as a finance question — skip all local parsers
            if (!subscriptionStore.canUseAiToday) {
                val used = subscriptionStore.dailyAiQueriesUsed
                finishAssistant(ChatMessage(role = ChatMessage.Role.assistant,
                    text = "You've used all $used free AI messages for today. Upgrade to Saviour Plus for unlimited AI — ₹79/month."))
                paywallRequested = true
                return
            }
            try {
                val history = expenseStore.messages.dropLast(1)
                val result = AIService.process(
                    message = input,
                    expenses = ctxExpenses,
                    summary = expenseStore.summary,
                    customCategories = customCategories,
                    recentMessages = history,
                    categoryBudgets = expenseStore.categoryBudgets,
                    personality = personalizationStore.personality.value,
                )
                subscriptionStore.recordAiQuery()
                finishAssistant(applyAIResult(result).first)
            } catch (e: AIServiceError.NoApiKey) {
                finishAssistant(ChatMessage(role = ChatMessage.Role.assistant, text = "Couldn't load the API key."))
            } catch (e: AIServiceError.HttpError) {
                val msg = when (e.code) {
                    401  -> "Couldn't connect to AI — please try again in a moment."
                    429  -> "AI is busy — try again in a moment."
                    else -> "AI error (${e.code}) — please try again."
                }
                finishAssistant(ChatMessage(role = ChatMessage.Role.assistant, text = msg))
            } catch (e: AIServiceError.NetworkError) {
                finishAssistant(ChatMessage(role = ChatMessage.Role.assistant, text = "Couldn't reach the AI right now — please try again in a moment."))
            } catch (e: Throwable) {
                finishAssistant(ChatMessage(role = ChatMessage.Role.assistant, text = "Error: ${e.localizedMessage ?: "unknown"}"))
            }
            return
        }

        // 1) Bill reminder detection — must run BEFORE transaction parser because "payment"
        //    appears in both "is due for payment" and the DEBIT_SIGNALS list.
        SMSBillParser.detect(input)?.let { bill ->
            expenseStore.pendingBillReminder = PendingBillReminder(
                billerName = bill.billerName,
                amount = bill.amount,
                dueDate = bill.dueDate,
            )
            val duePart = bill.dueDate?.let { date ->
                " due on ${java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(date)}"
            } ?: ""
            finishAssistant(ChatMessage(
                role = ChatMessage.Role.assistant,
                text = "Your ${bill.billerName} bill of ${CurrencyFormatter.string(bill.amount)} is$duePart. Want to log it as paid?",
                actionChips = listOf("✓ Log as Paid", "Dismiss"),
            ))
            return
        }

        // 2) Bank SMS detection — available to all users
        SMSTransactionParser.detect(input)?.takeIf { it.category != Category.other }?.let { sms ->
            val expense = Expense(
                id = UUID.randomUUID().toString(),
                title = sms.merchant,
                amount = sms.amount,
                category = sms.category,
                createdAtEpochMs = sms.date.time,
                type = sms.type,
            )
            if (!tryAddExpense(expense)) return
            BudgetAlertService.checkAndNotify(getApplication(), expenseStore.expenses, expenseStore.categoryBudgets)
            val coachResponse = SmartResponseEngine.generateResponse(expense, ctxExpenses, personalizationStore.personality.value)
            finishAssistant(expenseAttachmentMessage(expense, coachResponse))
            val secondaryNudge = NudgeEngine.generateSecondaryNudge(expense, ctxExpenses, personalizationStore.personality.value)
            if (secondaryNudge != null) {
                finishAssistant(ChatMessage(role = ChatMessage.Role.assistant, text = secondaryNudge), delayMs = 1000L)
            }
            return
        }

        // 3) Per-category budget command
        BudgetSuggestionService.parseBudgetCommand(input, customCategories)?.let { (catId, catName, amt) ->
            expenseStore.categoryBudgets[catId] = amt
            runCatching { syncService.saveCategoryBudget(catId, amt) }
            finishAssistant(ChatMessage(
                role = ChatMessage.Role.assistant,
                text = "$catName budget set to ${CurrencyFormatter.string(BigDecimal.valueOf(amt))} per month.",
            ))
            return
        }

        // 3) Delete request
        DeleteExpenseParser.parse(input)?.let { req ->
            val deleted = applyDelete(req)
            if (deleted == null) {
                finishAssistant(ChatMessage(role = ChatMessage.Role.assistant, text = "I couldn't find that transaction to remove."))
            } else {
                finishAssistant(ChatMessage(
                    role = ChatMessage.Role.assistant,
                    text = "Deleted.",
                    attachment = ChatMessage.Attachment(
                        kind = ChatMessage.Attachment.Kind.deletion,
                        emoji = null,
                        title = deleted.title,
                        subtitle = null,
                        amount = CurrencyFormatter.string(deleted.amount),
                    ),
                ))
            }
            return
        }

        // Detect multi-log so we let the AI handle "chai 30, auto 50"
        val segments = input.split(Regex(",|(?i)\\sand\\s")).map { it.trim() }.filter { it.isNotEmpty() }
        val segmentsWithAmount = segments.filter { seg -> seg.split(" ").any { ExpenseParser.parseAmount(it) != null } }
        val isMultiLog = segmentsWithAmount.size >= 2

        if (!isMultiLog) {
            // 4) India parser
            IndiaExpenseParser.parse(input, customCategories)?.takeIf { it.expense.category != Category.other }?.let { parsed ->
                if (!tryAddExpense(parsed.expense)) return
                BudgetAlertService.checkAndNotify(getApplication(), expenseStore.expenses, expenseStore.categoryBudgets)
                val coachResponse = SmartResponseEngine.generateResponse(parsed.expense, ctxExpenses, personalizationStore.personality.value)
                finishAssistant(expenseAttachmentMessage(parsed.expense, coachResponse))

                // Secondary Nudge
                val secondaryNudge = NudgeEngine.generateSecondaryNudge(parsed.expense, ctxExpenses, personalizationStore.personality.value)
                if (secondaryNudge != null) {
                    finishAssistant(ChatMessage(role = ChatMessage.Role.assistant, text = secondaryNudge), delayMs = 1000L)
                }
                return
            }

            // 5) Generic parser
            ExpenseParser.parse(input, customCategories)?.takeIf { it.category != Category.other }?.let { expense ->
                if (!tryAddExpense(expense)) return
                BudgetAlertService.checkAndNotify(getApplication(), expenseStore.expenses, expenseStore.categoryBudgets)
                val coachResponse = SmartResponseEngine.generateResponse(expense, ctxExpenses, personalizationStore.personality.value)
                finishAssistant(expenseAttachmentMessage(expense, coachResponse))
                
                // Secondary Nudge
                val secondaryNudge = NudgeEngine.generateSecondaryNudge(expense, ctxExpenses, personalizationStore.personality.value)
                if (secondaryNudge != null) {
                    finishAssistant(ChatMessage(role = ChatMessage.Role.assistant, text = secondaryNudge), delayMs = 1000L)
                }
                return
            }

            // 6) Savings Inquiry
            if (input.lowercase().contains("save") || input.lowercase().contains("savings")) {
                val ops = SavingsCoachEngine.getOpportunities(ctxExpenses)
                val report = SavingsCoachEngine.getSavingsReport(ctxExpenses, personalizationStore.personality.value)
                val chips = if (ops.isNotEmpty()) {
                    ops.take(2).map { 
                        when(it.categoryId) {
                            "food" -> "Food"
                            "groceries" -> "Groceries"
                            "transport" -> "Transport"
                            "shopping" -> "Shopping"
                            "entertainment" -> "Entertainment"
                            else -> it.categoryId.replaceFirstChar { c -> c.uppercase() }
                        }
                    } + "Show Full Plan"
                } else {
                    DynamicActionChipService.getChipsForReport(ctxExpenses)
                }
                
                finishAssistant(ChatMessage(role = ChatMessage.Role.assistant, text = report, actionChips = chips))
                return
            }

            // 6.05) "Set X Budget" chip — map to budget-setting prompt
            val budgetChipCat = when (input.lowercase().trim()) {
                "set food budget"          -> "food"
                "set groceries budget"     -> "groceries"
                "set travel budget",
                "set transport budget"     -> "transport"
                "set shopping budget"      -> "shopping"
                "set entertainment budget" -> "entertainment"
                "set budget"               -> "other"
                else                       -> null
            }
            if (budgetChipCat != null) {
                val catName = budgetChipCat.replaceFirstChar { it.titlecase() }
                expenseStore.pendingBudgetCategoryId = budgetChipCat
                val isMumbai = personalizationStore.personality.value == com.expensetracker.saviour.data.stores.Personality.MUMBAI
                finishAssistant(ChatMessage(
                    role = ChatMessage.Role.assistant,
                    text = if (isMumbai)
                        "Bhai, $catName ke liye kitna budget set karein? (e.g. 3000) 💰"
                    else
                        "How much would you like to set as your monthly $catName budget? (e.g. 3000)"
                ))
                return
            }

            // 6.1) Detailed Category Savings Flow (Interactive)
            val lowerInput = input.lowercase()
            val categories = listOf("food", "groceries", "transport", "shopping", "entertainment")
            val targetCat = categories.firstOrNull { it == lowerInput || lowerInput.contains(it) }
            
            if (targetCat != null) {
                val now = java.util.Calendar.getInstance()
                val monthStart = now.apply {
                    set(java.util.Calendar.DAY_OF_MONTH, 1)
                    set(java.util.Calendar.HOUR_OF_DAY, 0)
                }.timeInMillis
                
                val catTotal = ctxExpenses.filter { it.category.id == targetCat && it.createdAtEpochMs >= monthStart }
                    .fold(BigDecimal.ZERO) { acc, e -> acc + e.amount }
                
                if (catTotal.signum() > 0) {
                    val detailedPlan = SavingsCoachEngine.getDetailedCategorySavingPlan(targetCat, catTotal, personalizationStore.personality.value)
                    val chips = DynamicActionChipService.getChipsForCategory(targetCat, catTotal)
                    finishAssistant(ChatMessage(role = ChatMessage.Role.assistant, text = detailedPlan, actionChips = chips))
                    return
                }
            }

            // 7) Local finance query
            FinanceQueryService.answer(input, ctxExpenses, expenseStore.categoryBudgets)?.let { answer ->
                val budgetInsights = BudgetInsightEngine.checkBudgets(ctxExpenses, expenseStore.categoryBudgets, personalizationStore.personality.value)
                val insightText = if (budgetInsights.isNotEmpty()) "\n\n${budgetInsights.joinToString("\n")}" else ""
                
                val insight = IndiaBudgetInsights.chatSummary(ctxExpenses, expenseStore.categoryBudgets)
                val full = (if (insight != null) "$answer\n\n$insight" else answer) + insightText
                finishAssistant(ChatMessage(role = ChatMessage.Role.assistant, text = full))
                return
            }
        }

        // 7) Fall through to Gemini — check daily AI quota
        if (!subscriptionStore.canUseAiToday) {
            val used = subscriptionStore.dailyAiQueriesUsed
            finishAssistant(ChatMessage(role = ChatMessage.Role.assistant,
                text = "You've used all $used free AI messages for today. Upgrade to Saviour Plus for unlimited AI — ₹79/month."))
            paywallRequested = true
            return
        }

        val now = System.currentTimeMillis()
        if (now - lastAICallEpochMs < 1500) delay(1500 - (now - lastAICallEpochMs))
        lastAICallEpochMs = System.currentTimeMillis()

        try {
            val history = expenseStore.messages.dropLast(1)  // exclude the just-appended user message
            val result = AIService.process(
                message = input,
                expenses = ctxExpenses,
                summary = expenseStore.summary,
                customCategories = customCategories,
                recentMessages = history,
                categoryBudgets = expenseStore.categoryBudgets,
            )
            val (msg, logged) = applyAIResult(result)
            subscriptionStore.recordAiQuery()
            finishAssistant(msg)
            // could send savings nudge here for `logged`
        } catch (e: AIServiceError.NoApiKey) {
            finishAssistant(ChatMessage(role = ChatMessage.Role.assistant, text =
                "Couldn't load the API key from Firebase Remote Config. Make sure 'gemini_api_key' is published in Remote Config."))
        } catch (e: AIServiceError.HttpError) {
            val msg = if (e.code == 429)
                "The AI is a bit overloaded right now — please try again in a few minutes."
            else {
                val detail = if (e.body.isEmpty()) "" else " — ${e.body.take(120)}"
                "API error (${e.code})$detail"
            }
            finishAssistant(ChatMessage(role = ChatMessage.Role.assistant, text = msg))
        } catch (e: AIServiceError.NetworkError) {
            finishAssistant(ChatMessage(role = ChatMessage.Role.assistant, text =
                "Couldn't reach the AI right now — please try again in a moment. I can still log expenses offline (e.g. \"coffee 50\")."))
        } catch (e: Throwable) {
            finishAssistant(ChatMessage(role = ChatMessage.Role.assistant, text = "Error: ${e.localizedMessage ?: "unknown"}"))
        }
    }

    private fun applyDelete(req: DeleteExpenseRequest): Expense? {
        val target = when (val t = req.target) {
            DeleteExpenseRequest.Target.Last -> expenseStore.expenses.firstOrNull()
            is DeleteExpenseRequest.Target.Match -> {
                expenseStore.expenses.firstOrNull { e ->
                    val titleMatches = t.title.isEmpty() || e.title.lowercase().contains(t.title)
                    val amountMatches = t.amount == null || e.amount == t.amount
                    titleMatches && amountMatches
                }
            }
        }
        return target?.also { expenseStore.removeExpense(it) }
    }

    private suspend fun applyAIResult(result: com.expensetracker.saviour.data.services.AIResult): Pair<ChatMessage, Expense?> {
        val customCategories = categoryStore.customCategories
        return when (val a = result.action) {
            is AIAction.Log -> {
                val e = Expense(
                    id = UUID.randomUUID().toString(),
                    title = a.item.title,
                    amount = a.item.amount,
                    category = a.item.category,
                    createdAtEpochMs = a.item.date.time,
                    type = a.item.type,
                )
                if (!tryAddExpense(e)) return ChatMessage(role = ChatMessage.Role.assistant, text = "") to null
                expenseAttachmentMessage(e, result.reply) to e
            }
            is AIAction.MultiLog -> {
                val es = a.items.map { item ->
                    Expense(
                        id = UUID.randomUUID().toString(),
                        title = item.title,
                        amount = item.amount,
                        category = item.category,
                        createdAtEpochMs = item.date.time,
                        type = item.type,
                    )
                }
                if (!tryAddExpenses(es)) return ChatMessage(role = ChatMessage.Role.assistant, text = "") to null
                ChatMessage(role = ChatMessage.Role.assistant, text = result.reply) to null
            }
            AIAction.DeleteLast -> {
                applyDelete(DeleteExpenseRequest(DeleteExpenseRequest.Target.Last))
                ChatMessage(role = ChatMessage.Role.assistant, text = result.reply) to null
            }
            is AIAction.DeleteMatch -> {
                applyDelete(DeleteExpenseRequest(DeleteExpenseRequest.Target.Match(a.title.lowercase(), null)))
                ChatMessage(role = ChatMessage.Role.assistant, text = result.reply) to null
            }
            is AIAction.SetCategoryBudget -> {
                val amt = a.amount.toDouble()
                expenseStore.categoryBudgets[a.categoryId] = amt
                viewModelScope.launch { runCatching { syncService.saveCategoryBudget(a.categoryId, amt) } }
                ChatMessage(role = ChatMessage.Role.assistant, text = result.reply) to null
            }
            AIAction.Chat -> ChatMessage(role = ChatMessage.Role.assistant, text = result.reply) to null
        }
    }

    private fun expenseAttachmentMessage(expense: Expense, text: String, chips: List<String> = emptyList()): ChatMessage =
        ChatMessage(
            role = ChatMessage.Role.assistant,
            text = text,
            attachment = ChatMessage.Attachment(
                kind = ChatMessage.Attachment.Kind.expense,
                emoji = expense.category.defaultEmoji,
                title = expense.title,
                subtitle = expense.category.name,
                amount = CurrencyFormatter.string(expense.amount),
                expenseId = expense.id,
            ),
            actionChips = chips
        )

    private suspend fun finishAssistant(message: ChatMessage, delayMs: Long = 250L) {
        if (delayMs > 0) delay(delayMs)
        expenseStore.appendAssistantMessage(message)
        expenseStore.isAssistantTyping = false
    }
}
