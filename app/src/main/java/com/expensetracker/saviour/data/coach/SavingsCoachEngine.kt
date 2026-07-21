package com.expensetracker.saviour.data.coach

import com.expensetracker.saviour.data.models.CurrencyFormatter
import com.expensetracker.saviour.data.models.Expense
import com.expensetracker.saviour.data.models.TransactionType
import com.expensetracker.saviour.data.stores.Personality
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar

data class SavingsOpportunity(
    val categoryId: String,
    val potentialSaving: BigDecimal,
    val message: String,
    val quickWin: String,
    val actionChips: List<String>
)

object SavingsCoachEngine {

    private data class CategoryConfig(
        val threshold: Int,
        val savingPercent: Double,
        val quickWin: String,
        val chips: List<String>
    )

    private val config = mapOf(
        "food" to CategoryConfig(
            threshold = 2000, 
            savingPercent = 0.30, 
            quickWin = "Skip 2 orders",
            chips = listOf("Set Food Budget", "Weekend Limit", "Smarter Food Spending")
        ),
        "groceries" to CategoryConfig(
            threshold = 3000, 
            savingPercent = 0.20, 
            quickWin = "Buy in bulk",
            chips = listOf("Bulk Buy", "List Only", "Optimize Groceries")
        ),
        "shopping" to CategoryConfig(
            threshold = 3000, 
            savingPercent = 0.25, 
            quickWin = "Pause 1 purchase",
            chips = listOf("Set Shopping Cap", "Pause Impulse Buys", "Compare Last Month")
        ),
        "entertainment" to CategoryConfig(
            threshold = 1000, 
            savingPercent = 0.30, 
            quickWin = "Cancel 1 subscription",
            chips = listOf("Subscription Audit", "Free Alternatives")
        ),
        "transport" to CategoryConfig(
            threshold = 2000, 
            savingPercent = 0.20, 
            quickWin = "2 public transit days",
            chips = listOf("Carpool", "Public Transit")
        )
    )

    fun getSavingsReport(
        expenses: List<Expense>,
        personality: Personality = Personality.FRIENDLY,
    ): String {
        val ops = getOpportunities(expenses)
        if (ops.isEmpty()) return when (personality) {
            Personality.MUMBAI -> "Bhai, kharcha ekdum set hai is mahine! Keep it up 🎯"
            else -> "Your spending looks very efficient this month! Keep it up. 🎯"
        }

        val totalSaving = ops.fold(BigDecimal.ZERO) { acc, op -> acc + op.potentialSaving }
        if (totalSaving < BigDecimal(500)) return when (personality) {
            Personality.MUMBAI -> "Abhi kuch bada nahi dikh raha — logging jaari rakh bhai! 📈"
            else -> "No major savings detected yet, keep logging! 📈"
        }

        val topNames = ops.take(2).map { catIdToName(it.categoryId) }
        val namesStr = if (topNames.size > 1) "${topNames[0]} aur ${topNames[1]}" else topNames[0]

        return when (personality) {
            Personality.MUMBAI ->
                "Arre bhai, maine tera kharcha dekha 👀\n" +
                "$namesStr pe thoda dhyan dena padega.\n" +
                "In ${topNames.size} jagah pe focus karein toh ${CurrencyFormatter.string(totalSaving)}/month bach sakta hai! 💰\n\n" +
                "Kaunse se shuru karein?"
            else -> {
                val andStr = if (topNames.size > 1) "${topNames[0]} and ${topNames[1]}" else topNames[0]
                "I reviewed your spending patterns 👀\n" +
                "$andStr are your biggest opportunities right now.\n" +
                "If we focus on these ${topNames.size} areas, you could save ${CurrencyFormatter.string(totalSaving)}/month.\n\n" +
                "Which one would you like help with first?"
            }
        }
    }

    fun getDetailedCategorySavingPlan(
        catId: String,
        total: BigDecimal,
        personality: Personality = Personality.FRIENDLY,
    ): String {
        val catName = catIdToName(catId)
        val conf = config[catId] ?: return when (personality) {
            Personality.MUMBAI -> "$catName ka budget lagaate hain kya? 🤔"
            else -> "Shall we set a budget for $catName?"
        }

        val savingPercent = (conf.savingPercent * 100).toInt()
        val monthlySaving = total.multiply(BigDecimal.valueOf(conf.savingPercent)).setScale(0, RoundingMode.HALF_UP)
        val quickWin = conf.quickWin

        return when (personality) {
            Personality.MUMBAI ->
                "$catName pe ${CurrencyFormatter.string(total)} ho gaya is mahine! 😅\n\n" +
                "🎯 Ek Kaam Kar: $quickWin\n" +
                "Bas itna kiya toh $savingPercent% kam ho jayega — ${CurrencyFormatter.string(monthlySaving)}/month bachega yaar! 💸\n\n" +
                "$catName ka budget set karein kya?"
            else ->
                "$catName spending is at ${CurrencyFormatter.string(total)} this month.\n\n" +
                "🎯 Quick Win: $quickWin\n" +
                "This and other small changes can cut spend by $savingPercent% — that's ${CurrencyFormatter.string(monthlySaving)}/month back in your pocket.\n\n" +
                "Want to set a $catName Budget?"
        }
    }

    fun getOpportunities(expenses: List<Expense>): List<SavingsOpportunity> {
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

        val totals = monthExpenses.groupBy { it.category.id }
            .mapValues { it.value.fold(BigDecimal.ZERO) { acc, e -> acc + e.amount } }

        return totals.mapNotNull { (catId, total) ->
            val conf = config[catId] ?: return@mapNotNull null
            if (total < BigDecimal(conf.threshold)) return@mapNotNull null

            val potential = total.multiply(BigDecimal.valueOf(conf.savingPercent)).setScale(0, RoundingMode.HALF_UP)
            
            SavingsOpportunity(
                categoryId = catId,
                potentialSaving = potential,
                message = getCategorySummaryMessage(catId),
                quickWin = conf.quickWin,
                actionChips = conf.chips
            )
        }.sortedByDescending { it.potentialSaving }
    }

    private fun catIdToName(catId: String): String = when(catId) {
        "food" -> "Food"
        "groceries" -> "Groceries"
        "transport" -> "Transport"
        "shopping" -> "Shopping"
        "entertainment" -> "Entertainment"
        "bills" -> "Bills"
        else -> catId.replaceFirstChar { it.uppercase() }
    }

    private fun getCategorySummaryMessage(catId: String): String = when (catId) {
        "food" -> "Smarter food spending"
        "shopping" -> "Trim shopping costs"
        "transport" -> "Optimize commute"
        "entertainment" -> "Review digital subs"
        "groceries" -> "Optimize groceries"
        "bills" -> "Review bill plans"
        else -> "Optimize spending"
    }
}
