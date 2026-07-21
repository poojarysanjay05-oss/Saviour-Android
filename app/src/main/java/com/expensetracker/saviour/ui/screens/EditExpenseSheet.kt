package com.expensetracker.saviour.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import com.expensetracker.saviour.ui.components.SaviourBottomSheet
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.models.Expense
import com.expensetracker.saviour.data.stores.CategoryStore
import com.expensetracker.saviour.data.stores.ExpenseStore
import com.expensetracker.saviour.ui.components.CategoryIcon
import com.expensetracker.saviour.ui.theme.DMSansFamily
import com.expensetracker.saviour.ui.theme.SaviourColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.expensetracker.saviour.ui.theme.LocalSaviourColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditExpenseSheet(
    expense: Expense,
    store: ExpenseStore,
    categoryStore: CategoryStore,
    onDismiss: () -> Unit
) {
    val SaviourColors = LocalSaviourColors.current
    var amount by remember { mutableStateOf(expense.amount.toPlainString()) }
    var title by remember { mutableStateOf(expense.title) }
    var selectedCategory by remember { mutableStateOf(expense.category) }
    var selectedDate by remember { mutableStateOf(Date(expense.createdAtEpochMs)) }
    
    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAddCategory by remember { mutableStateOf(false) }
    val dateStr = remember(selectedDate) {
        SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(selectedDate)
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = selectedDate.time)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { pickedUtcMidnight ->
                        // The picker returns UTC midnight of the chosen day.
                        // Preserve the original hour / minute / second from the expense
                        // so we only update the calendar date, not the wall-clock time.
                        val originalCal = java.util.Calendar.getInstance().apply {
                            timeInMillis = expense.createdAtEpochMs
                        }
                        val pickedCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                            timeInMillis = pickedUtcMidnight
                        }
                        val merged = java.util.Calendar.getInstance().apply {
                            set(
                                pickedCal.get(java.util.Calendar.YEAR),
                                pickedCal.get(java.util.Calendar.MONTH),
                                pickedCal.get(java.util.Calendar.DAY_OF_MONTH),
                                originalCal.get(java.util.Calendar.HOUR_OF_DAY),
                                originalCal.get(java.util.Calendar.MINUTE),
                                originalCal.get(java.util.Calendar.SECOND),
                            )
                            set(java.util.Calendar.MILLISECOND, 0)
                        }
                        selectedDate = merged.time
                    }
                    showDatePicker = false
                }) { Text("OK") }
            }
        ) { DatePicker(state = datePickerState) }
    }

    if (showAddCategory) {
        SaviourBottomSheet(onDismiss = { showAddCategory = false }) {
            AddCategorySheet(
                categoryStore = categoryStore,
                onDismiss = { showAddCategory = false }
            )
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = SaviourColors.PanelElevated,
            titleContentColor = SaviourColors.TextPrimary,
            textContentColor = SaviourColors.TextSecondary,
            title = { Text("Delete transaction?") },
            text = { Text("This permanently removes this transaction.") },
            confirmButton = {
                TextButton(onClick = {
                    store.removeExpense(expense)
                    showDeleteConfirm = false
                    onDismiss()
                }) {
                    Text("Delete", color = Color(0xFFFF3B30), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = SaviourColors.Accent)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SaviourColors.Background)
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp)
            .navigationBarsPadding()
    ) {
        // Header
        Text(
            "Edit Transaction",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            color = SaviourColors.TextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(16.dp))

        // Receipt-style live preview card
        ReceiptPreviewCard(
            title = title,
            amount = amount,
            category = selectedCategory,
            dateStr = dateStr,
        )

        Spacer(Modifier.height(16.dp))

        // Date pill
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SaviourColors.Panel,
            onClick = { showDatePicker = true }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(dateStr, color = SaviourColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = SaviourColors.Muted, modifier = Modifier.size(16.dp))
            }
        }

        Spacer(Modifier.height(12.dp))

        // Title input
        BasicTextField(
            value = title,
            onValueChange = { title = it },
            textStyle = TextStyle(color = SaviourColors.TextPrimary, fontSize = 32.sp, fontWeight = FontWeight.Bold, fontFamily = DMSansFamily),
            cursorBrush = SolidColor(SaviourColors.Accent),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(6.dp))

        // Amount input
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("₹", color = SaviourColors.Accent, fontSize = 32.sp, fontWeight = FontWeight.Bold, fontFamily = DMSansFamily)
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = amount,
                onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' } },
                textStyle = TextStyle(color = SaviourColors.Accent, fontSize = 32.sp, fontWeight = FontWeight.Bold, fontFamily = DMSansFamily),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                cursorBrush = SolidColor(SaviourColors.Accent),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.height(16.dp))

        // Category row
        val categories = (Category.allBuiltIn + categoryStore.customCategories)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { cat ->
                val isSelected = cat.id == selectedCategory.id
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isSelected) SaviourColors.Accent else SaviourColors.Panel,
                    onClick = { selectedCategory = cat }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryIcon(cat, size = 26.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            cat.name,
                            color = if (isSelected) Color.Black else SaviourColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (isSelected) {
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color.Black.copy(alpha = 0.5f), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // "+ New" button
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SaviourColors.Panel,
                onClick = { showAddCategory = true }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = null,
                        tint = SaviourColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "New",
                        color = SaviourColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Spacer(Modifier.height(40.dp))

        // Save is enabled only when the form is valid AND something actually
        // changed from the original transaction.
        val parsedAmount = amount.toBigDecimalOrNull()
        val isValid = title.isNotBlank() && parsedAmount != null && parsedAmount.signum() > 0
        val hasChanges = title.trim() != expense.title.trim() ||
            parsedAmount == null ||
            parsedAmount.compareTo(expense.amount) != 0 ||
            selectedCategory.id != expense.category.id ||
            selectedDate.time != expense.createdAtEpochMs
        val canSave = isValid && hasChanges

        // Bottom Actions — Delete on the left, Save on the right (matches iOS).
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.height(52.dp),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFFF3B30).copy(alpha = 0.15f),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFFF3B30)),
                onClick = { showDeleteConfirm = true }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = null,
                        tint = Color(0xFFFF3B30),
                        modifier = Modifier.size(18.dp)
                    )
                    Text("Delete", color = Color(0xFFFF3B30), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Surface(
                modifier = Modifier.width(72.dp).height(52.dp),
                shape = RoundedCornerShape(18.dp),
                color = if (canSave) SaviourColors.Accent else SaviourColors.Stroke,
                enabled = canSave,
                onClick = {
                    val amt = amount.toBigDecimalOrNull() ?: return@Surface
                    val updated = expense.copy(
                        title = title,
                        amount = amt,
                        category = selectedCategory,
                        createdAtEpochMs = selectedDate.time
                    )
                    store.updateExpense(updated)
                    onDismiss()
                }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = "Save",
                        tint = if (canSave) Color.Black else SaviourColors.Muted
                    )
                }
            }
        }
    }
}
