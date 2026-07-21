package com.expensetracker.saviour.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.expensetracker.saviour.R
import com.expensetracker.saviour.data.models.Category

/**
 * Built-in category icons — the same illustrated assets the iOS app ships in
 * its xcassets (category_food, category_transport, …), keyed by category id.
 * Custom categories have no illustration and fall back to their emoji, exactly
 * like the iOS CategoryIconView.
 */
private val builtInCategoryIcons: Map<String, Int> = mapOf(
    "food" to R.drawable.category_food,
    "groceries" to R.drawable.category_groceries,
    "transport" to R.drawable.category_transport,
    "bills" to R.drawable.category_bills,
    "rent" to R.drawable.category_rent,
    "shopping" to R.drawable.category_shopping,
    "entertainment" to R.drawable.category_entertainment,
    "health" to R.drawable.category_health,
    "family" to R.drawable.category_family,
    "pets" to R.drawable.category_pets,
    "other" to R.drawable.category_other,
)

/** True when this category has a built-in illustration (vs. an emoji custom category). */
fun Category.hasBuiltInIcon(): Boolean = builtInCategoryIcons.containsKey(id)

/**
 * Renders a category's icon: the built-in illustration when one exists,
 * otherwise the category's emoji (custom categories).
 *
 * @param size square size of the icon.
 * @param emojiOverride emoji to use for custom categories — e.g. a user
 *        customisation. Ignored for built-in categories, which always show the
 *        illustration (matching iOS CategoryIconView).
 */
@Composable
fun CategoryIcon(
    category: Category,
    size: Dp,
    modifier: Modifier = Modifier,
    emojiOverride: String? = null,
) {
    val iconRes = builtInCategoryIcons[category.id]
    if (iconRes != null) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = category.name,
            modifier = modifier.size(size),
            contentScale = ContentScale.Fit,
        )
    } else {
        Text(
            text = emojiOverride ?: category.defaultEmoji,
            fontSize = (size.value * 0.78f).sp,
        )
    }
}
