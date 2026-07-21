package com.expensetracker.saviour.data.coach

import com.expensetracker.saviour.data.models.Expense
import com.expensetracker.saviour.data.models.TransactionType
import com.expensetracker.saviour.data.stores.Personality
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar

object NudgeEngine {

    fun generateSecondaryNudge(
        newExpense: Expense,
        allExpenses: List<Expense>,
        personality: Personality = Personality.FRIENDLY,
    ): String? {
        val now = Calendar.getInstance()
        val monthStart = now.apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val monthExpenses = allExpenses.filter {
            it.type == TransactionType.expense && it.createdAtEpochMs >= monthStart
        }

        val categoryExpenses = monthExpenses.filter { it.category.id == newExpense.category.id }
        val count = categoryExpenses.size + 1
        val total = categoryExpenses.fold(BigDecimal.ZERO) { acc, e -> acc + e.amount } + newExpense.amount

        return when (newExpense.category.id) {
            "food" -> {
                if (count >= 5 || total > BigDecimal(2500)) {
                    val saving = total.multiply(BigDecimal("0.30")).setScale(0, RoundingMode.HALF_UP)
                    PersonalityEngine.foodNudge(personality, count, total, saving)
                } else null
            }
            "shopping" -> {
                if (count >= 3) {
                    val saving = total.multiply(BigDecimal("0.25")).setScale(0, RoundingMode.HALF_UP)
                    PersonalityEngine.shoppingNudge(personality, count, total, saving)
                } else null
            }
            "entertainment" -> {
                if (total > BigDecimal(800)) {
                    PersonalityEngine.entertainmentNudge(personality, total)
                } else null
            }
            else -> null
        }
    }
}
