package com.expensetracker.saviour.data.coach

import android.content.Context
import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.models.Expense
import com.expensetracker.saviour.data.models.TransactionType
import com.expensetracker.saviour.data.services.NotificationService
import java.math.BigDecimal
import java.util.Calendar

object BudgetAlertService {

    fun checkAndNotify(context: Context, expenses: List<Expense>, budgets: Map<String, Double>) {
        val now = Calendar.getInstance()
        val monthStart = now.apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
        }.timeInMillis

        val monthExpenses = expenses.filter { 
            it.type == TransactionType.expense && it.createdAtEpochMs >= monthStart 
        }

        budgets.forEach { (catId, limit) ->
            if (limit <= 0) return@forEach
            
            val spent = monthExpenses.filter { it.category.id == catId }
                .fold(BigDecimal.ZERO) { acc, e -> acc + e.amount }
            
            val percent = (spent.toDouble() / limit)
            
            if (percent >= 0.8) {
                val catName = Category.allBuiltIn.firstOrNull { it.id == catId }?.name ?: catId
                val message = if (percent >= 1.0) {
                    "You've exceeded your $catName budget! 🚨"
                } else {
                    "Your $catName budget is ${ (percent * 100).toInt() }% used. ⚠️"
                }
                
                // We should probably check if we already notified for this level today
                // to avoid spamming, but for now let's just trigger it.
                NotificationService.showSimple(
                    context, 
                    title = "Budget Alert", 
                    body = message,
                    id = catId.hashCode()
                )
            }
        }
    }
}
