package com.expensetracker.saviour.data.parsers

import com.expensetracker.saviour.data.models.Category

/**
 * Port of IndiaMerchantMappingService.swift (condensed).
 *
 * The iOS version has ~250 merchants. This Kotlin version covers the same
 * high-frequency Indian merchants split by category, plus the same scoring approach
 * for fuzzy text matching. If you want every entry from the original, see the
 * Swift file — adding them here is mechanical.
 */
object MerchantMapping {

    /** Best-effort category for either a known merchant name or arbitrary SMS text. */
    fun bestCategory(merchant: String, smsText: String): Category {
        val haystack = (merchant + " " + smsText).lowercase()
        var best: Pair<Category, Int>? = null
        for ((cat, keywords) in byCategory) {
            for (k in keywords) {
                if (k in haystack) {
                    val score = k.length    // prefer longer / more specific matches
                    if (best == null || score > best!!.second) best = cat to score
                }
            }
        }
        return best?.first ?: Category.other
    }

    fun inferCategory(text: String): Category = bestCategory(merchant = text, smsText = "")

    // Map: category -> keywords (lowercased)
    private val byCategory: Map<Category, List<String>> = mapOf(
        // -- Food
        Category.food to listOf(
            "food", "zomato", "swiggy", "magicpin", "faasos", "rebel foods", "box8",
            "wow momo", "biryani by kilo", "barbeque nation", "barbeque",
            "mcdonald", "mcdonalds", "mcd", "dominos", "domino's", "pizza hut",
            "burger king", "haldirams", "haldiram", "chai point", "chaayos",
            "starbucks", "cafe coffee day", "ccd", "tiwari", "kfc", "subway",
            "behrouz", "ovenstory", "freshmenu", "kitchen", "restaurant", "cafe",
            "tea", "chai", "coffee", "samosa", "biryani", "thali", "dosa"
        ),
        // -- Groceries
        Category.groceries to listOf(
            "groceries", "blinkit", "grofers", "zepto", "bigbasket", "big basket", "jiomart",
            "jio mart", "dmart", "d mart", "dunzo", "reliance fresh", "reliance smart",
            "kirana", "sabzi", "vegetables", "fruits", "milk", "bread", "egg"
        ),
        // -- Transport
        Category.transport to listOf(
            "transport", "uber", "ola", "rapido", "namma yatri", "irctc", "redbus", "abhibus",
            "indigo", "air india", "spicejet", "akasa", "vistara", "auto", "metro",
            "petrol", "diesel", "fuel", "parking", "toll", "fastag"
        ),
        // -- Shopping (furniture compound terms listed first so longer match wins over "coffee" etc.)
        Category.shopping to listOf(
            "coffee table", "coffee maker", "coffee mug", "coffee machine",  // must beat bare "coffee"
            "dining table", "centre table", "center table", "side table", "study table",
            "sofa", "couch", "recliner", "armchair", "bean bag",
            "wardrobe", "cupboard", "almirah", "bookshelf", "bookcase", "shelf",
            "mattress", "bedframe", "bed frame", "headboard", "bunk bed",
            "curtain", "blinds", "rug", "carpet", "doormat",
            "lamp", "chandelier", "ceiling fan", "exhaust fan",
            "furniture", "ikea", "pepperfry", "urban ladder", "duroflex", "wakefit",
            "shopping", "amazon", "flipkart", "myntra", "nykaa", "ajio", "meesho", "snapdeal",
            "croma", "vijay sales", "decathlon", "h&m", "zara", "uniqlo"
        ),
        // -- Entertainment
        Category.entertainment to listOf(
            "entertainment", "netflix", "hotstar", "disney", "sonyliv", "sony liv", "jiocinema",
            "jio cinema", "zee5", "mxplayer", "mx player", "bookmyshow",
            "book my show", "pvr", "inox", "cinepolis", "carnival", "spotify",
            "youtube premium", "prime video"
        ),
        // -- Bills & telecom
        Category.bills to listOf(
            "bills", "airtel", "jio", "bsnl", "vi ", "vodafone", "tata sky", "dishtv",
            "dish tv", "recharge", "electricity", "water bill", "gas bill",
            "broadband", "wifi", "emi"
        ),
        // -- Health
        Category.health to listOf(
            "health", "apollo pharmacy", "medplus", "1mg", "tata 1mg", "netmeds", "pharmeasy",
            "practo", "hospital", "clinic", "doctor", "medicine", "pharmacy"
        ),
        // -- Rent / housing
        Category.rent to listOf(
            "rent", "house rent", "pg ", "hostel", "society maintenance",
            "society", "maintenance"
        ),
        // -- Family / household
        Category.family to listOf(
            "family", "maid", "bai", "house help", "domestic help", "cook", "driver"
        ),
    )
}
