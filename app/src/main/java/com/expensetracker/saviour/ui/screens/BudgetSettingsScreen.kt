@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.expensetracker.saviour.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.services.SyncService
import com.expensetracker.saviour.data.stores.CategoryStore
import com.expensetracker.saviour.data.stores.ExpenseStore
import com.expensetracker.saviour.ui.components.CategoryIcon
import com.expensetracker.saviour.ui.theme.DMSansFamily
import com.expensetracker.saviour.ui.theme.SaviourColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.expensetracker.saviour.ui.theme.LocalSaviourColors

// MARK: - Main screen

@Composable
fun BudgetSettingsScreen(
    store: ExpenseStore,
    categoryStore: CategoryStore,
    syncService: SyncService,
    onBack: () -> Unit,
    /**
     * Called when the user taps a category row. The caller is responsible for
     * opening the edit sheet at the appropriate level in the composition hierarchy,
     * avoiding nested [ModalBottomSheet] issues.
     */
    onEditCategory: (Category) -> Unit,
) {
    val SaviourColors = LocalSaviourColors.current
    val allCategories = Category.allBuiltIn + categoryStore.customCategories

    val pinnedIds = listOf("food", "shopping", "transport")
    val orderedCategories = remember(allCategories) {
        val pinned = pinnedIds.mapNotNull { id -> allCategories.firstOrNull { it.id == id } }
        val rest = allCategories.filter { it.id !in pinnedIds }
        pinned + rest
    }

    // Auto-open edit sheet if navigated here from Money Coach with a pre-selected category.
    LaunchedEffect(Unit) {
        store.pendingBudgetCategoryId?.let { id ->
            allCategories.firstOrNull { it.id == id }?.let { onEditCategory(it) }
            store.pendingBudgetCategoryId = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 16.dp, start = 20.dp, end = 20.dp),
    ) {
        // Drag handle
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 12.dp, bottom = 4.dp)
                .size(width = 36.dp, height = 4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(SaviourColors.Stroke),
        )

        // Header: title + close button — matches Add Expense sheet
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Manage Budgets",
                color = SaviourColors.TextPrimary,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
            )
            IconButton(onClick = onBack) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = SaviourColors.TextSecondary)
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(
            "Tap a category to set or edit its monthly limit.",
            color = SaviourColors.Muted,
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(16.dp))

        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(orderedCategories) { category ->
                Surface(
                    color = SaviourColors.Panel,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    BudgetListRow(
                        category = category,
                        budget = store.categoryBudgets[category.id],
                        onClick = { onEditCategory(category) }
                    )
                }
            }
        }
    }
}

// MARK: - List row

@Composable
private fun BudgetListRow(
    category: Category,
    budget: Double?,
    onClick: () -> Unit
) {
    val SaviourColors = LocalSaviourColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        CategoryIcon(category, size = 28.dp)

        Text(
            category.name,
            color = SaviourColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = DMSansFamily,
            modifier = Modifier.weight(1f)
        )

        if (budget != null) {
            Text(
                "₹${budget.toInt()}",
                color = SaviourColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = DMSansFamily
            )
        } else {
            Text(
                "No budget",
                color = SaviourColors.Muted,
                fontSize = 14.sp,
                fontFamily = DMSansFamily
            )
        }

        Icon(
            Icons.Default.ChevronRight,
            contentDescription = null,
            tint = SaviourColors.Muted,
            modifier = Modifier.size(16.dp)
        )
    }
}

// MARK: - Edit bottom sheet

private data class BudgetSuggestion(val avgMonthlySpend: Double, val suggestedBudget: Double)

private fun computeSuggestion(
    categoryId: String,
    expenses: List<com.expensetracker.saviour.data.models.Expense>
): BudgetSuggestion? {
    val cal = java.util.Calendar.getInstance()
    val now = java.util.Date()
    // gather last 3 months of expense amounts for this category
    val monthlyTotals = (0..2).map { monthsBack ->
        cal.time = now
        cal.add(java.util.Calendar.MONTH, -monthsBack)
        val year = cal.get(java.util.Calendar.YEAR)
        val month = cal.get(java.util.Calendar.MONTH)
        expenses.filter { e ->
            val ec = java.util.Calendar.getInstance().also { it.timeInMillis = e.createdAtEpochMs }
            e.category.id == categoryId &&
                e.type == com.expensetracker.saviour.data.models.TransactionType.expense &&
                ec.get(java.util.Calendar.YEAR) == year &&
                ec.get(java.util.Calendar.MONTH) == month
        }.sumOf { it.amount.toDouble() }
    }
    val avg = monthlyTotals.average()
    if (avg < 100) return null
    return BudgetSuggestion(avgMonthlySpend = avg, suggestedBudget = (avg * 1.1).let { Math.ceil(it / 100) * 100 })
}

@Composable
internal fun BudgetEditSheet(
    category: Category,
    currentBudget: Double?,
    expenses: List<com.expensetracker.saviour.data.models.Expense>,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit,
    onRemove: () -> Unit
) {
    val SaviourColors = LocalSaviourColors.current
    val focusRequester = remember { FocusRequester() }
    var textValue by remember { mutableStateOf(currentBudget?.toInt()?.toString() ?: "") }
    val suggestion = remember { computeSuggestion(category.id, expenses) }

    LaunchedEffect(Unit) {
        delay(200)
        focusRequester.requestFocus()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 24.dp)
    ) {
        // Title bar with close button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
        ) {
            Text(
                "Edit Budget",
                modifier = Modifier.align(Alignment.Center),
                color = SaviourColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = DMSansFamily
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(SaviourColors.PanelElevated)
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Close",
                    tint = SaviourColors.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Category header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(bottom = 20.dp)
        ) {
            CategoryIcon(category, size = 36.dp)
            Column {
                Text(
                    category.name,
                    color = SaviourColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = DMSansFamily
                )
                Text(
                    "Monthly budget",
                    color = SaviourColors.TextSecondary,
                    fontSize = 13.sp,
                    fontFamily = DMSansFamily
                )
            }
        }

        // Amount input
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "₹",
                color = Color(0xFF3C3C3E),
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = DMSansFamily
            )
            BasicTextField(
                value = textValue,
                onValueChange = { textValue = it.filter { c -> c.isDigit() } },
                textStyle = TextStyle(
                    color = Color(0xFF1C1C1E),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = DMSansFamily
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                cursorBrush = SolidColor(SaviourColors.Accent),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                decorationBox = { inner ->
                    if (textValue.isEmpty()) {
                        Text(
                            "0",
                            color = Color(0xFF8E8E93),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = DMSansFamily
                        )
                    }
                    inner()
                }
            )
        }

        // Suggestion chip
        if (suggestion != null) {
            Spacer(Modifier.height(12.dp))
            Surface(
                onClick = { textValue = suggestion!!.suggestedBudget.toInt().toString() },
                shape = RoundedCornerShape(50.dp),
                color = SaviourColors.Accent.copy(alpha = 0.1f),
                modifier = Modifier.wrapContentWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text("✦", color = SaviourColors.Accent, fontSize = 10.sp)
                    Text(
                        "Suggested ₹${suggestion!!.suggestedBudget.toInt()}  ·  Avg ₹${suggestion.avgMonthlySpend.toInt()}",
                        color = SaviourColors.TextSecondary,
                        fontSize = 12.sp,
                        fontFamily = DMSansFamily
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        // Buttons
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (currentBudget != null) {
                Surface(
                    onClick = onRemove,
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Red.copy(alpha = 0.08f),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 15.dp)
                    ) {
                        Text(
                            "Remove",
                            color = Color.Red,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = DMSansFamily
                        )
                    }
                }
            }

            val amount = textValue.toDoubleOrNull()
            Surface(
                onClick = { amount?.let { onSave(it) } },
                shape = RoundedCornerShape(14.dp),
                color = if (amount != null && amount > 0) SaviourColors.Accent else SaviourColors.Accent.copy(alpha = 0.4f),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 15.dp)
                ) {
                    Text(
                        "Save",
                        color = Color.Black,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = DMSansFamily
                    )
                }
            }
        }
    }
}
