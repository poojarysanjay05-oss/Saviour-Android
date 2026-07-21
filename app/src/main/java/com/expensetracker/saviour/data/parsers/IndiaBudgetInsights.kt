package com.expensetracker.saviour.data.parsers

import com.expensetracker.saviour.data.models.CurrencyFormatter
import com.expensetracker.saviour.data.models.Expense
import com.expensetracker.saviour.data.models.TransactionType
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

object IndiaBudgetInsights {

    fun chatSummary(expenses: List<Expense>, categoryBudgets: Map<String, Double>): String? {
        if (expenses.isEmpty()) return null
        val monthStart = LocalDate.now().withDayOfMonth(1)
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val monthExpenses = expenses.filter {
            it.type == TransactionType.expense && it.createdAtEpochMs >= monthStart
        }
        if (monthExpenses.isEmpty()) return null

        val totalsByCat = monthExpenses.groupBy { it.category }
            .mapValues { it.value.fold(BigDecimal.ZERO) { a, b -> a + b.amount } }
        val overBudget = totalsByCat.mapNotNull { (cat, total) ->
            val budget = categoryBudgets[cat.id] ?: return@mapNotNull null
            if (total.toDouble() > budget) cat.name to (total.toDouble() - budget) else null
        }
        if (overBudget.isEmpty()) return null

        return overBudget.joinToString("\n") { (name, over) ->
            "⚠️ $name: over budget by ${CurrencyFormatter.string(BigDecimal.valueOf(over))} this month."
        }
    }
}
