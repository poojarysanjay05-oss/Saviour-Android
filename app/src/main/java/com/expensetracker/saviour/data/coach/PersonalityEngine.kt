package com.expensetracker.saviour.data.coach

import com.expensetracker.saviour.data.models.CurrencyFormatter
import com.expensetracker.saviour.data.stores.Personality
import java.math.BigDecimal

/**
 * Central source of personality-driven copy across the app.
 * Financial data (amounts, dates, categories) is always passed through unchanged.
 */
object PersonalityEngine {

    // ── Expense logging ──────────────────────────────────────────────────────

    fun expenseAdded(personality: Personality, amount: BigDecimal, title: String): String =
        when (personality) {
            Personality.MUMBAI -> "Paisa jama! ${CurrencyFormatter.string(amount)} for $title 💸"
            else               -> "Got it! ${CurrencyFormatter.string(amount)} for $title added ✓"
        }

    fun foodLogged(personality: Personality, amount: BigDecimal, merchant: String): String =
        when (personality) {
            Personality.MUMBAI -> "Khaana sorted! ${CurrencyFormatter.string(amount)} $merchant logged 🍱"
            else               -> "${CurrencyFormatter.string(amount)} $merchant order logged 🍔"
        }

    fun rideLogged(personality: Personality, amount: BigDecimal, merchant: String): String =
        when (personality) {
            Personality.MUMBAI -> "Niklo bhai! ${CurrencyFormatter.string(amount)} $merchant saved 🛺"
            else               -> "Ride with $merchant for ${CurrencyFormatter.string(amount)} logged 🚗"
        }

    fun shoppingLogged(personality: Personality, amount: BigDecimal, merchant: String): String =
        when (personality) {
            Personality.MUMBAI -> "Kharcha kela! ${CurrencyFormatter.string(amount)} $merchant 🛍️"
            else               -> "Shopping at $merchant for ${CurrencyFormatter.string(amount)} added 🛍️"
        }

    fun coffeeLogged(personality: Personality, amount: BigDecimal): String =
        when (personality) {
            Personality.MUMBAI -> "Cutting chai milali! ${CurrencyFormatter.string(amount)} logged ☕"
            else               -> "Caffeine fix sorted! ${CurrencyFormatter.string(amount)} logged ☕"
        }

    // ── Category fallbacks ───────────────────────────────────────────────────

    fun categoryFallback(personality: Personality, categoryId: String, amount: BigDecimal): String =
        when (personality) {
            Personality.MUMBAI -> mumbaiModeFallback(categoryId, amount)
            else               -> friendlyFallback(categoryId, amount)
        }

    private fun friendlyFallback(categoryId: String, amount: BigDecimal) = when (categoryId) {
        "rent"          -> "Biggest spend sorted 🏠"
        "bills"         -> "One less thing to worry about 💡"
        "shopping"      -> "New find! ${CurrencyFormatter.string(amount)} added 🛍️"
        "food"          -> "${CurrencyFormatter.string(amount)} for food logged 🍕"
        "transport"     -> "On the move! ${CurrencyFormatter.string(amount)} logged 🚲"
        "groceries"     -> "Kitchen restocked! ${CurrencyFormatter.string(amount)} added 🛒"
        "health"        -> "Health is wealth! ${CurrencyFormatter.string(amount)} logged 🏥"
        "entertainment" -> "Good times! ${CurrencyFormatter.string(amount)} logged 🎬"
        else            -> "Logged ${CurrencyFormatter.string(amount)} ✓"
    }

    private fun mumbaiModeFallback(categoryId: String, amount: BigDecimal) = when (categoryId) {
        "rent"          -> "Ghar ka kharcha sorted! ${CurrencyFormatter.string(amount)} 🏠"
        "bills"         -> "Bill bharla! ${CurrencyFormatter.string(amount)} jama 💡"
        "shopping"      -> "Kharcha kela! ${CurrencyFormatter.string(amount)} logged 🛍️"
        "food"          -> "Pet bhar khaylo! ${CurrencyFormatter.string(amount)} noted 🍛"
        "transport"     -> "Chal nikal! ${CurrencyFormatter.string(amount)} gaadi kharch 🚌"
        "groceries"     -> "Kirana done! ${CurrencyFormatter.string(amount)} jama 🛒"
        "health"        -> "Tandurosti pehle! ${CurrencyFormatter.string(amount)} logged 💊"
        "entertainment" -> "Mast time! ${CurrencyFormatter.string(amount)} enjoy 🎭"
        else            -> "Paisa jama! ${CurrencyFormatter.string(amount)} 💸"
    }

    // ── Budget alerts ────────────────────────────────────────────────────────

    fun budgetExceeded(personality: Personality, categoryName: String): String =
        when (personality) {
            Personality.MUMBAI -> "Arre bhai, $categoryName budget uda diya! 😅"
            else               -> "You've crossed your $categoryName budget 👀"
        }

    fun budgetWarning(personality: Personality, categoryName: String, percent: Int): String =
        when (personality) {
            Personality.MUMBAI -> "Boss, $categoryName budget line cross hotoy! 🚨 ($percent% used)"
            else               -> "$categoryName budget is $percent% used. Watch out! ⚠️"
        }

    fun budgetHealthy(personality: Personality): String =
        when (personality) {
            Personality.MUMBAI -> "Ekdum set hai! 😎"
            else               -> "Your budgets are looking healthy! 💚"
        }

    // ── Notifications / daily summaries ─────────────────────────────────────

    fun dailySummaryTitle(personality: Personality): String =
        when (personality) {
            Personality.MUMBAI -> "Aaj paisa kuthe udavla? 👀"
            else               -> "Here's your day in spending 📊"
        }

    fun dailySummaryBody(personality: Personality, total: BigDecimal, topCategory: String): String =
        when (personality) {
            Personality.MUMBAI ->
                "Aaj ${CurrencyFormatter.string(total)} kharch zala — jyada $topCategory var! 💸"
            else ->
                "You spent ${CurrencyFormatter.string(total)} today. Most on $topCategory."
        }

    fun weeklySummaryBody(personality: Personality, total: BigDecimal): String =
        when (personality) {
            Personality.MUMBAI -> "Ya hafta ${CurrencyFormatter.string(total)} kharcha jara jast zala."
            else               -> "You spent ${CurrencyFormatter.string(total)} this week."
        }

    // ── Empty states ─────────────────────────────────────────────────────────

    fun emptyStateTitle(personality: Personality): String =
        when (personality) {
            Personality.MUMBAI -> "Abhi tak kuch nahi!"
            else               -> "Nothing logged yet!"
        }

    fun emptyStateSubtitle(personality: Personality): String =
        when (personality) {
            Personality.MUMBAI -> "Aajcha pahila kharcha add kar 💸"
            else               -> "Type your first expense to get started 🚀"
        }

    // ── Milestones & achievements ────────────────────────────────────────────

    fun firstExpense(personality: Personality): String =
        when (personality) {
            Personality.MUMBAI -> "Kadak! Paisa vachvayla suruvat mast zali! 🔥"
            else               -> "First one's in! You're on your way 🎉"
        }

    fun streakAchievement(personality: Personality, days: Int): String =
        when (personality) {
            Personality.MUMBAI -> "$days din se logging — full on dedication bhai! 🔥"
            else               -> "$days days in a row! You're crushing it 🔥"
        }

    fun savingsAchievement(personality: Personality, amount: BigDecimal): String =
        when (personality) {
            Personality.MUMBAI -> "Arrey waah! ${CurrencyFormatter.string(amount)} vachavta yet! 💰"
            else               -> "Nice! You could save ${CurrencyFormatter.string(amount)} this month 💰"
        }

    // ── Nudges (post-log secondary messages) ────────────────────────────────

    fun foodNudge(personality: Personality, count: Int, total: BigDecimal, saving: BigDecimal): String =
        when (personality) {
            Personality.MUMBAI ->
                "Bhai $count baar order! ${CurrencyFormatter.string(total)} uda diya khaane mein. ${CurrencyFormatter.string(saving)} bachav ho sakta hai 🍛"
            else ->
                "You've made $count food orders this month (${CurrencyFormatter.string(total)} total). A quick review could help save ~${CurrencyFormatter.string(saving)} 🍕"
        }

    fun shoppingNudge(personality: Personality, count: Int, total: BigDecimal, saving: BigDecimal): String =
        when (personality) {
            Personality.MUMBAI ->
                "Arre $count baar shopping? ${CurrencyFormatter.string(saving)} bachav hota re thoda rok! 🛍️"
            else ->
                "That's your ${count}rd shopping purchase this month. Pruning impulse buys could save ${CurrencyFormatter.string(saving)} 🛍️"
        }

    fun entertainmentNudge(personality: Personality, total: BigDecimal): String =
        when (personality) {
            Personality.MUMBAI ->
                "Ek baar subscriptions check kar bhai — ${CurrencyFormatter.string(total)} entertainment mein ja raha hai 🎭"
            else ->
                "Your entertainment spend is ${CurrencyFormatter.string(total)} this month. Sharing subscriptions could save you money! 🎬"
        }

    // ── AI system prompt instruction ─────────────────────────────────────────

    fun aiPersonalityInstruction(personality: Personality): String =
        when (personality) {
            Personality.MUMBAI ->
                """Tone: You MUST reply in Hinglish (Hindi+English mix) with Mumbai/Marathi street flavour. Every single reply field in your JSON must use this style — no plain English replies.
                   Rules:
                   - Mix Hindi/Marathi words into every sentence: "bhai", "yaar", "arre", "ekdum", "kadak", "jama", "set hai", "nako", "kuthe", "kharcha", "paisa", "vachav", "udavla", "ho gaya", "chal"
                   - If the user writes in Hinglish, respond in Hinglish. Match their energy.
                   - Use emojis freely 💸🔥😎🛺
                   - Be encouraging, never offensive about money mistakes.
                   - Facts and numbers must still be accurate — slang wraps the data, never replaces it.
                   Example replies:
                   - "Arre bhai, shopping pe ₹5,789 ho gaya! Budget set karein kya? 🛍️"
                   - "Ekdum sahi! Food aur groceries compare karein — food jada lag raha hai yaar 👀"
                   - "Kadak! ₹450 Zomato ke liye log ho gaya 🍱"
                   - "Chal, ₹4,000 ka shopping cap lagaate hain — baaki ₹1,789 bachega 💰"""
            else ->
                "Tone: Warm, encouraging, and conversational. Use occasional emojis. Make finance feel approachable. CRITICAL: Always reply in English only. Never use Hinglish, Hindi, Marathi, or any other language — even if previous messages in the conversation used them."
        }
}
