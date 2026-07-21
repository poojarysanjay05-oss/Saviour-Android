package com.expensetracker.saviour.data.coach

import com.expensetracker.saviour.data.models.CurrencyFormatter
import com.expensetracker.saviour.data.models.Expense
import java.math.BigDecimal
import java.math.RoundingMode

object DynamicActionChipService {

    fun getChipsForReport(expenses: List<Expense>): List<String> {
        val ops = SavingsCoachEngine.getOpportunities(expenses)
        if (ops.isEmpty()) return listOf("Weekly Goal", "Find More Savings")
        
        // If we have opportunities, prioritize the specific category chips
        val topOp = ops.first()
        return getChipsForCategory(topOp.categoryId, topOp.potentialSaving)
    }

    fun getChipsForCategory(catId: String, totalSpentOrSaving: BigDecimal = BigDecimal.ZERO): List<String> {
        val weeklyTarget = if (totalSpentOrSaving.signum() > 0) {
            totalSpentOrSaving.divide(BigDecimal(4), 0, RoundingMode.HALF_UP)
        } else null

        val weeklyGoalText = if (weeklyTarget != null) {
            "Keep under ${CurrencyFormatter.string(weeklyTarget)}/week"
        } else "Weekly Goal"

        return when (catId) {
            "food" -> listOf("Set Food Budget", "Weekend Limit", "Smarter Food Spending")
            "shopping" -> listOf("Set Shopping Cap", "Trim Shopping Costs", "Compare Last Month")
            "groceries" -> listOf("Set Groceries Budget", weeklyGoalText, "Optimize Groceries")
            "transport" -> listOf("Set Travel Budget", "Weekly Limit", "Save on Commute")
            "entertainment" -> listOf("Subscription Audit", "Weekly Goal", "Find More Savings")
            else -> listOf("Set Budget", "Weekly Goal", "Find More Savings")
        }
    }
}
