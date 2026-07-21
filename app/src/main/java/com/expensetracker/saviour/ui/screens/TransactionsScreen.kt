package com.expensetracker.saviour.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.saviour.data.models.CurrencyFormatter
import com.expensetracker.saviour.data.models.Expense
import com.expensetracker.saviour.data.stores.CategoryStore
import com.expensetracker.saviour.data.stores.ExpenseStore
import com.expensetracker.saviour.ui.components.CategoryIcon
import com.expensetracker.saviour.ui.components.SaviourBottomSheet
import com.expensetracker.saviour.ui.theme.SaviourColors
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt
import com.expensetracker.saviour.ui.theme.LocalSaviourColors

private enum class TransactionPeriod(val label: String) {
    All("All"),
    Today("Today"),
    Month("This Month"),
}

private enum class TransactionDragValue { Start, End }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TransactionsScreen(
    store: ExpenseStore,
    categoryStore: CategoryStore,
    onBack: () -> Unit,
    onNavigateToChat: () -> Unit = {}
) {
    val SaviourColors = LocalSaviourColors.current
    val ctx = LocalContext.current
    var period by remember { mutableStateOf(TransactionPeriod.All) }
    var editingExpense by remember { mutableStateOf<Expense?>(null) }
    var swipedExpenseId by remember { mutableStateOf<String?>(null) }

    if (editingExpense != null) {
        SaviourBottomSheet(
            onDismiss = { editingExpense = null },
        ) {
            EditExpenseSheet(
                expense = editingExpense!!,
                store = store,
                categoryStore = categoryStore,
                onDismiss = { editingExpense = null }
            )
        }
    }

    // Key on the full list snapshot (not just size) so edits to existing expenses
    // (title, amount, category, date) trigger a recomposition immediately.
    val expensesSnapshot = store.expenses.toList()
    val filteredExpenses = remember(expensesSnapshot, period) {
        val now = Calendar.getInstance()
        val startOfToday = now.apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val startOfMonth = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        store.expenses.filter {
            when (period) {
                TransactionPeriod.All -> true
                TransactionPeriod.Today -> it.createdAtEpochMs >= startOfToday
                TransactionPeriod.Month -> it.createdAtEpochMs >= startOfMonth
            }
        }.sortedByDescending { it.createdAtEpochMs }
    }

    val groupedExpenses = remember(filteredExpenses) {
        filteredExpenses.groupBy {
            SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(Date(it.createdAtEpochMs))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SaviourColors.Background)
            .statusBarsPadding()
    ) {
        // Top Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = SaviourColors.Panel,
                modifier = Modifier
                    .size(40.dp)
                    .align(Alignment.CenterStart)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Back", tint = SaviourColors.TextPrimary)
                }
            }
            Text(
                "Transactions",
                color = SaviourColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Period Toggle
        PeriodToggle(current = period, onChange = { period = it })

        if (filteredExpenses.isEmpty()) {
            EmptyState(onNavigateToChat)
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { swipedExpenseId = null }
                    ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                groupedExpenses.forEach { (date, expenses) ->
                    item {
                        Text(
                            date,
                            color = SaviourColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                        )
                    }
                    items(expenses, key = { it.id }) { expense ->
                        Box(modifier = Modifier.animateItem()) {
                            SwipeableTransactionCard(
                                expense = expense,
                                isOpened = swipedExpenseId == expense.id,
                                onOpen = { swipedExpenseId = expense.id },
                                onClose = { if (swipedExpenseId == expense.id) swipedExpenseId = null },
                                onTap = {
                                    // A revealed swipe is dismissed first; an
                                    // untouched row opens the edit sheet (iOS).
                                    if (swipedExpenseId != null) swipedExpenseId = null
                                    else editingExpense = expense
                                },
                                onEdit = { editingExpense = expense },
                                onDelete = { store.removeExpense(expense) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodToggle(current: TransactionPeriod, onChange: (TransactionPeriod) -> Unit) {
    val SaviourColors = LocalSaviourColors.current
    val options = TransactionPeriod.entries
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = SaviourColors.Panel,
        modifier = Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .padding(4.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEach { option ->
                val isSelected = current == option
                val backgroundColor by animateColorAsState(
                    targetValue = if (isSelected) SaviourColors.PanelElevated else Color.Transparent,
                    animationSpec = tween(durationMillis = 200),
                    label = "bg"
                )
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) SaviourColors.TextPrimary else SaviourColors.Muted,
                    animationSpec = tween(durationMillis = 200),
                    label = "text"
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(backgroundColor)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onChange(option) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = option.label,
                        color = textColor,
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SwipeableTransactionCard(
    expense: Expense,
    isOpened: Boolean,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    onTap: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val SaviourColors = LocalSaviourColors.current
    val density = LocalDensity.current
    val actionWidthPx = with(density) { 110.dp.toPx() }

    val state = remember {
        AnchoredDraggableState(
            initialValue = TransactionDragValue.Start,
            anchors = DraggableAnchors {
                TransactionDragValue.Start at 0f
                TransactionDragValue.End at -actionWidthPx
            },
            positionalThreshold = { distance: Float -> distance * 0.3f },
            velocityThreshold = { with(density) { 100.dp.toPx() } },
            snapAnimationSpec = spring(
                dampingRatio = 0.7f,
                stiffness = 300f
            ),
            decayAnimationSpec = exponentialDecay()
        )
    }

    // Close this row's swipe when another row opens or the user taps elsewhere.
    LaunchedEffect(isOpened) {
        if (!isOpened && state.targetValue == TransactionDragValue.End) {
            state.animateTo(TransactionDragValue.Start)
        }
    }
    LaunchedEffect(state.targetValue) {
        if (state.targetValue == TransactionDragValue.End) onOpen()
        else if (state.targetValue == TransactionDragValue.Start) onClose()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(intrinsicSize = IntrinsicSize.Min)
    ) {
        // Actions Background
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onEdit,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF007AFF))
            ) {
                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF3B30))
            ) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }

        // Foreground content
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(state.requireOffset().roundToInt(), 0) }
                .anchoredDraggable(state, Orientation.Horizontal)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onTap
                ),
            shape = RoundedCornerShape(24.dp),
            color = SaviourColors.Panel
        ) {
            TransactionCard(expense)
        }
    }
}

@Composable
private fun TransactionCard(e: Expense) {
    val SaviourColors = LocalSaviourColors.current
    val timeStr = remember(e.createdAtEpochMs) {
        SimpleDateFormat("d MMMM yyyy 'at' h:mm a", Locale.getDefault())
            .format(Date(e.createdAtEpochMs))
    }
    Surface(
        color = SaviourColors.Panel,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SaviourColors.PanelElevated),
                contentAlignment = Alignment.Center
            ) {
                CategoryIcon(e.category, size = 36.dp)
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    e.title,
                    color = SaviourColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                )
                Text(
                    e.category.name,
                    color = SaviourColors.Muted,
                    fontSize = 13.sp,
                )
                Text(
                    timeStr,
                    color = SaviourColors.Muted,
                    fontSize = 11.sp,
                )
            }
            Text(
                CurrencyFormatter.string(e.amount),
                color = SaviourColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
            )
        }
    }
}
