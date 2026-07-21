package com.expensetracker.saviour.data.parsers

import java.math.BigDecimal

data class DeleteExpenseRequest(val target: Target) {
    sealed class Target {
        object Last : Target()
        data class Match(val title: String, val amount: BigDecimal?) : Target()
    }
}

object DeleteExpenseParser {
    fun parse(input: String): DeleteExpenseRequest? {
        val lower = input.lowercase().trim()
        val verbs = listOf("delete", "remove", "undo", "erase")
        if (verbs.none { lower == it || lower.startsWith("$it ") || lower.startsWith("$it the ") }) return null
        if (verbs.any { lower == it } || lower == "delete last" || lower == "remove last" || lower == "undo") {
            return DeleteExpenseRequest(DeleteExpenseRequest.Target.Last)
        }
        val rest = lower
            .removePrefix("delete the ").removePrefix("delete ")
            .removePrefix("remove the ").removePrefix("remove ")
            .removePrefix("undo ").removePrefix("erase ")
            .trim()
        val amount = ExpenseParser.parseAmount(rest)
        val title = rest.replace(Regex("\\d+(?:\\.\\d+)?\\s*k?"), "").trim()
        if (title.isEmpty() && amount == null) return DeleteExpenseRequest(DeleteExpenseRequest.Target.Last)
        return DeleteExpenseRequest(DeleteExpenseRequest.Target.Match(title, amount))
    }
}
