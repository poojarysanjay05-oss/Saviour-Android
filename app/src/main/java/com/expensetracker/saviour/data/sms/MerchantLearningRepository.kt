package com.expensetracker.saviour.data.sms

import android.content.SharedPreferences
import com.expensetracker.saviour.data.models.Category

/**
 * Persists user-corrected merchant → category mappings in SharedPreferences.
 *
 * When a user edits a detected expense and changes its category, the caller
 * should invoke [learnMapping] so future detections from the same merchant are
 * automatically assigned the correct category.
 *
 * Merchant keys are normalized (lowercased + trimmed) before storage so that
 * "Swiggy", "swiggy", and "SWIGGY" all resolve to the same entry.
 *
 * Storage key format: "merchant_cat_<normalized-merchant>"
 *
 * @param prefs SharedPreferences instance. For production pass `context.getSharedPreferences(
 *   "saviour_prefs", Context.MODE_PRIVATE)`. For tests pass an in-memory fake.
 */
class MerchantLearningRepository(private val prefs: SharedPreferences) {

    companion object {
        private const val KEY_PREFIX = "merchant_cat_"
    }

    /** Persist a user-corrected merchant → category mapping. */
    fun learnMapping(merchant: String, category: Category) {
        if (merchant.isBlank()) return
        prefs.edit().putString(prefKey(merchant), category.id).apply()
    }

    /**
     * Retrieve the learned category for a merchant, or null if the user
     * has never corrected it.
     */
    fun getLearnedCategory(merchant: String): Category? {
        if (merchant.isBlank()) return null
        val id = prefs.getString(prefKey(merchant), null) ?: return null
        return Category.from(id)
    }

    /** Remove a learned mapping (e.g. if the user resets app data). */
    fun clearMapping(merchant: String) {
        if (merchant.isBlank()) return
        prefs.edit().remove(prefKey(merchant)).apply()
    }

    /** Remove all learned mappings. */
    fun clearAll() {
        val toRemove = prefs.all.keys.filter { it.startsWith(KEY_PREFIX) }
        prefs.edit().apply {
            toRemove.forEach { remove(it) }
        }.apply()
    }

    /** Return all currently-learned merchant → category pairs. */
    fun getAllMappings(): Map<String, Category> =
        prefs.all
            .filterKeys { it.startsWith(KEY_PREFIX) }
            .mapNotNull { (key, value) ->
                val merchant = key.removePrefix(KEY_PREFIX)
                val categoryId = value as? String ?: return@mapNotNull null
                merchant to Category.from(categoryId)
            }
            .toMap()

    private fun prefKey(merchant: String) = "$KEY_PREFIX${merchant.lowercase().trim()}"
}
