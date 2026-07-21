package com.expensetracker.saviour.data.models

import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.util.UUID

@Serializable
enum class TransactionType { income, expense }

@Serializable
enum class ExpenseSyncStatus { pending, synced, failed }

/**
 * BigDecimal is the Kotlin equivalent of Swift's Decimal — exact monetary math, no floating-point loss.
 * We serialize it as a string in JSON to preserve precision.
 */
@Serializable
data class Expense(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    @Serializable(with = BigDecimalAsStringSerializer::class)
    val amount: BigDecimal,
    val category: Category,
    val createdAtEpochMs: Long,
    val type: TransactionType,
)

data class ExpenseSummary(
    val todayTotal: BigDecimal,
    val weekTotal: BigDecimal,
    val monthTotal: BigDecimal,
)

@Serializable
data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: Role,
    val text: String,
    val attachment: Attachment? = null,
    val actionChips: List<String> = emptyList(),
) {
    @Serializable
    enum class Role { assistant, user }

    @Serializable
    data class Attachment(
        val kind: Kind,
        val emoji: String? = null,
        val title: String,
        val subtitle: String? = null,
        val amount: String,
        val expenseId: String? = null,   // links bubble → Expense for edit/delete
    ) {
        @Serializable
        enum class Kind { expense, deletion }
    }
}
