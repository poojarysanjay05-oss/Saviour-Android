package com.expensetracker.saviour.data.coach

import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.models.Expense
import com.expensetracker.saviour.data.models.TransactionType
import com.expensetracker.saviour.data.stores.Personality
import java.math.BigDecimal
import java.util.Calendar

object BudgetInsightEngine {

    fun checkBudgets(
        expenses: List<Expense>,
        budgets: Map<String, Double>,
        personality: Personality = Personality.FRIENDLY,
    ): List<String> {
        val now = Calendar.getInstance()
        val monthStart = now.apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val monthExpenses = expenses.filter { 
            it.type == TransactionType.expense && it.createdAtEpochMs >= monthStart 
        }

        val insights = mutableListOf<String>()

        budgets.forEach { (catId, limit) ->
            if (limit <= 0) return@forEach
            
            val spent = monthExpenses.filter { it.category.id == catId }
                .fold(BigDecimal.ZERO) { acc, e -> acc + e.amount }
            
            val percent = (spent.toDouble() / limit)
            
            val catName = Category.allBuiltIn.firstOrNull { it.id == catId }?.name ?: catId

            when {
                percent >= 1.0 -> insights.add(PersonalityEngine.budgetExceeded(personality, catName))
                percent >= 0.8 -> insights.add(PersonalityEngine.budgetWarning(personality, catName, (percent * 100).toInt()))
            }
        }

        return insights
    }
}
