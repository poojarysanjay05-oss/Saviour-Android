package com.expensetracker.saviour.data.parsers

import com.expensetracker.saviour.data.models.CurrencyFormatter
import com.expensetracker.saviour.data.models.Expense
import com.expensetracker.saviour.data.models.TransactionType
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale

/** Local "no-network" answers for common spending questions. */
object FinanceQueryService {

    fun answer(input: String, expenses: List<Expense>, categoryBudgets: Map<String, Double>): String? {
        val lower = input.lowercase().trim()
        return when {
            lower.contains("today")  -> todayAnswer(expenses)
            lower.contains("week")   -> weekAnswer(expenses)
            lower.contains("month")  -> monthAnswer(expenses, categoryBudgets)
            lower.contains("top")    -> topCategoryAnswer(expenses)
            lower.contains("biggest") || lower.contains("largest") -> biggestAnswer(expenses)
            else -> null
        }
    }

    private fun totalsInWindow(expenses: List<Expense>, sinceEpochMs: Long): BigDecimal {
        var total = BigDecimal.ZERO
        for (e in expenses) {
            if (e.type == TransactionType.expense && e.createdAtEpochMs >= sinceEpochMs) total += e.amount
        }
        return total
    }

    private fun startOfTodayMs(): Long =
        LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun startOfWeekMs(): Long =
        LocalDate.now().with(WeekFields.of(Locale.getDefault()).dayOfWeek(), 1)
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun startOfMonthMs(): Long =
        LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun todayAnswer(expenses: List<Expense>): String {
        val t = totalsInWindow(expenses, startOfTodayMs())
        return "You've spent ${CurrencyFormatter.string(t)} today."
    }

    private fun weekAnswer(expenses: List<Expense>): String {
        val t = totalsInWindow(expenses, startOfWeekMs())
        return "You've spent ${CurrencyFormatter.string(t)} this week."
    }

    private fun monthAnswer(expenses: List<Expense>, categoryBudgets: Map<String, Double>): String {
        val sinceMs = startOfMonthMs()
        val month = expenses.filter { it.type == TransactionType.expense && it.createdAtEpochMs >= sinceMs }
        val total = month.sumOfBig { it.amount }
        val cat = month.groupBy { it.category.id }.maxByOrNull { it.value.sumOfBig { e -> e.amount } }
        val catName = cat?.value?.firstOrNull()?.category?.name ?: "—"
        val catTotal = cat?.value?.sumOfBig { it.amount } ?: BigDecimal.ZERO
        return "This month: ${CurrencyFormatter.string(total)}. Biggest category: $catName (${CurrencyFormatter.string(catTotal)})."
    }

    private fun topCategoryAnswer(expenses: List<Expense>): String {
        val grouped = expenses.filter { it.type == TransactionType.expense }
            .groupBy { it.category.id }
            .mapValues { it.value.sumOfBig { e -> e.amount } }
            .toList().sortedByDescending { it.second }
            .take(3)
        if (grouped.isEmpty()) return "No expenses logged yet."
        val list = grouped.joinToString("\n") { (cat, total) ->
            "• ${cat.replaceFirstChar { it.titlecase() }}: ${CurrencyFormatter.string(total)}"
        }
        return "Top spending categories:\n$list"
    }

    private fun biggestAnswer(expenses: List<Expense>): String {
        val biggest = expenses.filter { it.type == TransactionType.expense }
            .maxByOrNull { it.amount } ?: return "No expenses yet."
        return "Biggest expense so far: ${biggest.title} — ${CurrencyFormatter.string(biggest.amount)}."
    }
}

private inline fun <T> Iterable<T>.sumOfBig(selector: (T) -> BigDecimal): BigDecimal {
    var acc = BigDecimal.ZERO; for (e in this) acc += selector(e); return acc
}
