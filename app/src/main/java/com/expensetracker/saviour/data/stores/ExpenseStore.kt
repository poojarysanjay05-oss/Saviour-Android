package com.expensetracker.saviour.data.stores

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.expensetracker.saviour.data.models.ChatMessage
import com.expensetracker.saviour.data.models.Expense
import com.expensetracker.saviour.data.models.ExpenseSummary
import com.expensetracker.saviour.data.models.ExpenseSyncStatus
import com.expensetracker.saviour.data.services.SyncService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale

data class PendingBillReminder(
    val billerName: String,
    val amount: java.math.BigDecimal,
    val dueDate: java.util.Date?,
)

/**
 * Mirrors ExpenseStore in iOS. Persists with namespaced SharedPreferences,
 * exposes Compose-friendly mutable state, and pushes writes through SyncService.
 *
 * Most of the heavyweight "handleInput" dispatcher lives here too — see the iOS
 * ExpenseModels.swift for the original logic. Voice input, AI calls and parsers
 * are wired through the ChatViewModel / AIService / IndiaExpenseParser modules.
 */
class ExpenseStore(context: Context, private val syncService: SyncService) {
    private val prefs = PreferenceStore(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var isLoading = false
    private var userId: String? = null

    val expenses = mutableStateListOf<Expense>()
    val messages = mutableStateListOf<ChatMessage>()
    val syncStatuses = mutableStateMapOf<String, ExpenseSyncStatus>()
    val categoryBudgets = mutableStateMapOf<String, Double>()
    val trackedCategoryIds = mutableStateMapOf<String, Boolean>()

    var isAssistantTyping by mutableStateOf(false)
    var pendingChatMessage by mutableStateOf<String?>(null)
    // Draft survives tab-switches; cleared on send.
    var chatDraft by mutableStateOf("")
    // When non-null, the user is editing a message — delete this thread on next send.
    var pendingEditMessageId by mutableStateOf<String?>(null)
    var pendingTabIndex by mutableStateOf<Int?>(null)
    var pendingBudgetCategoryId by mutableStateOf<String?>(null)
    /** Stores the detected bill reminder while waiting for the user to tap "✓ Log as Paid" or "Dismiss". */
    var pendingBillReminder by mutableStateOf<PendingBillReminder?>(null)
    var isRecordingVoice by mutableStateOf(false)

    private val expensesKey get() = userId?.let { "savedExpenses.$it" }
    private val messagesKey get() = userId?.let { "savedMessages.$it" }
    private val syncStatusesKey get() = userId?.let { "expenseSyncStatuses.$it" }
    private val trackedKey get() = userId?.let { "trackedCategoryIds.$it" }

    fun configureForUser(uid: String) {
        if (userId == uid) return
        userId = uid
        isLoading = true
        loadExpenses()
        loadMessages()
        loadSyncStatuses()
        loadTrackedCategories()
        isLoading = false
    }

    fun clearForSignedOutUser() {
        userId = null
        isLoading = true
        expenses.clear()
        messages.clear()
        syncStatuses.clear()
        categoryBudgets.clear()
        trackedCategoryIds.clear()
        isAssistantTyping = false
        pendingChatMessage = null
        pendingTabIndex = null
        pendingBudgetCategoryId = null
        pendingBillReminder = null
        isLoading = false
    }

    fun replaceExpensesFromCloud(cloud: List<Expense>) {
        expenses.clear()
        expenses.addAll(cloud.sortedByDescending { it.createdAtEpochMs })
        syncStatuses.clear()
        cloud.forEach { syncStatuses[it.id] = ExpenseSyncStatus.synced }
        if (!isLoading) saveAll()
    }

    fun addExpense(expense: Expense, assistantMessage: ChatMessage? = null) {
        expenses.add(0, expense)
        syncStatuses[expense.id] = ExpenseSyncStatus.pending
        if (assistantMessage != null) messages.add(assistantMessage)
        saveAll()
        pushSync(expense)
    }

    fun addExpenses(newExpenses: List<Expense>) {
        if (newExpenses.isEmpty()) return
        expenses.addAll(0, newExpenses)
        newExpenses.forEach { e ->
            syncStatuses[e.id] = ExpenseSyncStatus.pending
            pushSync(e)
        }
        saveAll()
    }

    fun updateExpense(expense: Expense) {
        val idx = expenses.indexOfFirst { it.id == expense.id }
        if (idx < 0) return
        expenses[idx] = expense
        syncStatuses[expense.id] = ExpenseSyncStatus.pending
        saveAll()
        pushSync(expense)
    }

    fun removeExpense(expense: Expense): Boolean {
        val idx = expenses.indexOfFirst { it.id == expense.id }
        if (idx < 0) return false
        expenses.removeAt(idx)
        syncStatuses.remove(expense.id)
        saveAll()
        scope.launch {
            runCatching { syncService.delete(expense.id) }
                .onFailure { syncStatuses[expense.id] = ExpenseSyncStatus.failed }
        }
        return true
    }

    fun retryFailedSyncs() {
        expenses.filter { syncStatuses[it.id] == ExpenseSyncStatus.failed }
            .forEach {
                syncStatuses[it.id] = ExpenseSyncStatus.pending
                pushSync(it)
            }
    }

    fun appendMessage(role: ChatMessage.Role, text: String) {
        messages.add(ChatMessage(role = role, text = text))
        saveMessages()
    }

    fun appendAssistantMessage(message: ChatMessage) {
        messages.add(message)
        saveMessages()
    }

    fun clearChat() {
        messages.clear()
        saveMessages()
    }

    /**
     * Deletes a user message and all immediately-following assistant replies.
     * Any expense linked via [ChatMessage.Attachment.expenseId] is also removed
     * from the store and queued for remote deletion.
     */
    fun deleteUserMessageThread(userMessageId: String) {
        val userIdx = messages.indexOfFirst { it.id == userMessageId }
        if (userIdx < 0) return

        val toRemove = mutableListOf(messages[userIdx])
        var i = userIdx + 1
        while (i < messages.size && messages[i].role == ChatMessage.Role.assistant) {
            toRemove.add(messages[i])
            i++
        }

        // Delete any expenses that were logged as part of this thread
        toRemove.forEach { msg ->
            msg.attachment?.expenseId?.let { expId ->
                val eIdx = expenses.indexOfFirst { it.id == expId }
                if (eIdx >= 0) {
                    val exp = expenses[eIdx]
                    expenses.removeAt(eIdx)
                    syncStatuses.remove(exp.id)
                    scope.launch { runCatching { syncService.delete(exp.id) } }
                }
            }
        }

        messages.removeAll(toRemove.toSet())
        saveAll()
    }

    fun removeActionChips(messageId: String) {
        val idx = messages.indexOfFirst { it.id == messageId }
        if (idx >= 0) {
            messages[idx] = messages[idx].copy(actionChips = emptyList())
            saveMessages()
        }
    }

    // ----- Summary -----

    val summary: ExpenseSummary
        get() {
            val today = LocalDate.now()
            val zone = ZoneId.systemDefault()
            val startOfWeek = today.with(WeekFields.of(Locale.getDefault()).dayOfWeek(), 1)
            val startOfMonth = today.withDayOfMonth(1)
            fun atStart(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
            val weekStart = atStart(startOfWeek)
            val monthStart = atStart(startOfMonth)
            val todayStart = atStart(today)

            var dayTotal = BigDecimal.ZERO
            var weekTotal = BigDecimal.ZERO
            var monthTotal = BigDecimal.ZERO
            for (e in expenses) {
                if (e.createdAtEpochMs >= todayStart) dayTotal = dayTotal + e.amount
                if (e.createdAtEpochMs >= weekStart)  weekTotal = weekTotal + e.amount
                if (e.createdAtEpochMs >= monthStart) monthTotal = monthTotal + e.amount
            }
            return ExpenseSummary(dayTotal, weekTotal, monthTotal)
        }

    // ----- Persistence helpers -----

    private fun saveAll() {
        if (isLoading) return
        saveExpenses(); saveSyncStatuses()
    }

    private fun saveExpenses() {
        val k = expensesKey ?: return
        prefs.setString(k, Json.encodeToString(ListSerializer(Expense.serializer()), expenses.toList()))
    }

    private fun saveMessages() {
        val k = messagesKey ?: return
        val capped = if (messages.size > 200) messages.takeLast(200) else messages.toList()
        prefs.setString(k, Json.encodeToString(ListSerializer(ChatMessage.serializer()), capped))
    }

    private fun saveSyncStatuses() {
        val k = syncStatusesKey ?: return
        val raw = syncStatuses.mapValues { it.value.name }
        prefs.setString(k, Json.encodeToString(MapSerializer(String.serializer(), String.serializer()), raw))
    }

    private fun saveTrackedCategories() {
        val k = trackedKey ?: return
        val raw = trackedCategoryIds.filter { it.value }.keys.toList()
        prefs.setString(k, Json.encodeToString(ListSerializer(String.serializer()), raw))
    }

    private fun loadExpenses() {
        val k = expensesKey ?: return run { expenses.clear() }
        val raw = prefs.getString(k)
        expenses.clear()
        if (raw != null) {
            runCatching { Json.decodeFromString(ListSerializer(Expense.serializer()), raw) }
                .getOrNull()?.let { expenses.addAll(it) }
        }
    }

    private fun loadMessages() {
        val k = messagesKey ?: return run { messages.clear() }
        val raw = prefs.getString(k)
        messages.clear()
        if (raw != null) {
            runCatching { Json.decodeFromString(ListSerializer(ChatMessage.serializer()), raw) }
                .getOrNull()?.let { messages.addAll(it) }
        }
    }

    private fun loadSyncStatuses() {
        val k = syncStatusesKey ?: return run { syncStatuses.clear() }
        val raw = prefs.getString(k)
        syncStatuses.clear()
        if (raw != null) {
            val decoded = runCatching {
                Json.decodeFromString(MapSerializer(String.serializer(), String.serializer()), raw)
            }.getOrNull() ?: return
            decoded.forEach { (id, status) ->
                syncStatuses[id] = runCatching { ExpenseSyncStatus.valueOf(status) }
                    .getOrDefault(ExpenseSyncStatus.synced)
            }
        }
    }

    private fun loadTrackedCategories() {
        val k = trackedKey ?: return run { trackedCategoryIds.clear() }
        val raw = prefs.getString(k)
        trackedCategoryIds.clear()
        if (raw != null) {
            runCatching { Json.decodeFromString(ListSerializer(String.serializer()), raw) }
                .getOrNull()?.forEach { trackedCategoryIds[it] = true }
        }
    }

    private fun pushSync(expense: Expense) {
        scope.launch {
            runCatching { syncService.upload(expense) }
                .onSuccess { syncStatuses[expense.id] = ExpenseSyncStatus.synced }
                .onFailure { syncStatuses[expense.id] = ExpenseSyncStatus.failed }
        }
    }
}
