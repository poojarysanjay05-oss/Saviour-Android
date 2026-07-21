package com.expensetracker.saviour.data.coach

import com.expensetracker.saviour.data.models.CurrencyFormatter
import com.expensetracker.saviour.data.models.Expense
import com.expensetracker.saviour.data.stores.Personality
import java.math.BigDecimal
import java.util.Calendar

object SmartResponseEngine {

    fun generateResponse(
        newExpense: Expense,
        allExpenses: List<Expense>,
        personality: Personality = Personality.FRIENDLY,
    ): String {
        // 1. Merchant match
        val merchantResponse = getMerchantResponse(newExpense, personality)
        if (merchantResponse != null) return merchantResponse

        val now = Calendar.getInstance()
        val todayStart = now.apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val todayExpenses = allExpenses.filter { it.createdAtEpochMs >= todayStart }
        val categoryToday = todayExpenses.filter { it.category.id == newExpense.category.id }
        val countToday = categoryToday.size + 1
        val totalToday = categoryToday.fold(BigDecimal.ZERO) { acc, e -> acc + e.amount } + newExpense.amount

        // 2. Repeated category today >= 3x
        if (countToday >= 3) {
            return when (personality) {
                Personality.MUMBAI ->
                    "Arre! ${countToday} baar ${newExpense.category.name.lowercase()} aaj — ${CurrencyFormatter.string(totalToday)} total! 😅"
                else ->
                    "${CurrencyFormatter.string(newExpense.amount)} — ${newExpense.category.name.lowercase()} again (${countToday}x today). ${CurrencyFormatter.string(totalToday)} on ${newExpense.category.name.lowercase()} today."
            }
        }

        // 3. 2nd in category today
        if (countToday == 2) {
            return when (personality) {
                Personality.MUMBAI ->
                    "Phir se ${newExpense.category.name.lowercase()}! Aaj ka total: ${CurrencyFormatter.string(totalToday)} 👀"
                else ->
                    "2nd ${newExpense.category.name.lowercase()} spend today. Running total: ${CurrencyFormatter.string(totalToday)}"
            }
        }

        // 4. Category fallback
        return PersonalityEngine.categoryFallback(personality, newExpense.category.id, newExpense.amount)
    }

    private fun getMerchantResponse(e: Expense, personality: Personality): String? {
        val title = e.title.lowercase()
        return when {
            title.contains("zomato") || title.contains("swiggy") ->
                PersonalityEngine.foodLogged(personality, e.amount, e.title)
            title.contains("uber") || title.contains("ola") ->
                PersonalityEngine.rideLogged(personality, e.amount, e.title)
            title.contains("amazon") || title.contains("flipkart") ->
                PersonalityEngine.shoppingLogged(personality, e.amount, e.title)
            title.contains("starbucks") || title.contains("chai") ||
            (title.contains("coffee") && !title.contains("coffee table") &&
             !title.contains("coffee maker") && !title.contains("coffee machine") &&
             !title.contains("coffee mug")) ->
                PersonalityEngine.coffeeLogged(personality, e.amount)
            else -> null
        }
    }
}
