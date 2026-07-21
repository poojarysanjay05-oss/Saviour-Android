package com.expensetracker.saviour.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.expensetracker.saviour.R
import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.models.CurrencyFormatter
import com.expensetracker.saviour.data.models.Expense
import com.expensetracker.saviour.data.models.TransactionType
import com.expensetracker.saviour.data.stores.CategoryStore
import com.expensetracker.saviour.data.stores.ExpenseStore
import com.expensetracker.saviour.ui.components.CategoryIcon
import com.expensetracker.saviour.ui.components.SaviourBottomSheet
import com.expensetracker.saviour.ui.theme.DMSansFamily
import com.expensetracker.saviour.ui.theme.SaviourColors
import kotlin.math.roundToInt
import java.math.BigDecimal
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Date
import java.util.Locale
import com.expensetracker.saviour.ui.theme.LocalSaviourColors

private enum class Period(val label: String) {
    Today("Today"),
    Week("This Week"),
    Month("This Month"),
    AllTime("All Time"),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ExpensesScreen(
    store: ExpenseStore,
    categoryStore: CategoryStore,
    categoryColorStore: com.expensetracker.saviour.data.stores.CategoryColorStore,
    categoryEmojiStore: com.expensetracker.saviour.data.stores.CategoryEmojiStore,
    syncService: com.expensetracker.saviour.data.services.SyncService,
    onShowAll: () -> Unit = {},
    onNavigateToChat: () -> Unit = {},
    onOpenMoneyCoach: () -> Unit = {},
    onInsightCardClick: (prompt: String) -> Unit = {},
    isPro: Boolean = false,
    onShowSubscription: () -> Unit = {},
    onSubscribePlan: (plan: String) -> Unit = {},
    pendingSmsCount: Int = 0,
    onReviewSms: () -> Unit = {},
) {
    val SaviourColors = LocalSaviourColors.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var period by remember { mutableStateOf(Period.Month) }
    var editingExpense by remember { mutableStateOf<Expense?>(null) }
    var selectedCategoryForDetail by remember { mutableStateOf<Category?>(null) }
    var showHeatmapSheet by remember { mutableStateOf(false) }
    var showBudgetSetupSheet by remember { mutableStateOf(false) }
    // Held here (not inside BudgetSettingsScreen) so the edit sheet is a sibling
    // ModalBottomSheet rather than a nested one — avoids z-order/back-gesture conflicts.
    var budgetEditCategory by remember { mutableStateOf<Category?>(null) }
    var swipedExpenseId by remember { mutableStateOf<String?>(null) }
    val cutoff = remember(period) { startEpochFor(period) }
    val expenses = store.expenses
    val windowExpenses = expenses.filter {
        it.createdAtEpochMs >= cutoff && it.type == TransactionType.expense
    }

    // Auto-close swipe when key states change (any other action)
    LaunchedEffect(period, selectedCategoryForDetail, showHeatmapSheet, editingExpense) {
        swipedExpenseId = null
    }

    if (editingExpense != null) {
        SaviourBottomSheet(onDismiss = { editingExpense = null }) {
            EditExpenseSheet(
                expense = editingExpense!!,
                store = store,
                categoryStore = categoryStore,
                onDismiss = { editingExpense = null }
            )
        }
    }

    if (showBudgetSetupSheet) {
        SaviourBottomSheet(onDismiss = { showBudgetSetupSheet = false }) {
            BudgetSettingsScreen(
                store = store,
                categoryStore = categoryStore,
                syncService = syncService,
                onBack = { showBudgetSetupSheet = false },
                onEditCategory = { budgetEditCategory = it },
            )
        }
    }

    if (budgetEditCategory != null) {
        val cat = budgetEditCategory!!
        SaviourBottomSheet(onDismiss = { budgetEditCategory = null }) {
            BudgetEditSheet(
                category = cat,
                currentBudget = store.categoryBudgets[cat.id],
                expenses = store.expenses.toList(),
                onDismiss = { budgetEditCategory = null },
                onSave = { amount ->
                    store.categoryBudgets[cat.id] = amount
                    scope.launch { runCatching { syncService.saveCategoryBudget(cat.id, amount) } }
                    budgetEditCategory = null
                },
                onRemove = {
                    store.categoryBudgets.remove(cat.id)
                    scope.launch { runCatching { syncService.removeCategoryBudget(cat.id) } }
                    budgetEditCategory = null
                },
            )
        }
    }

    if (selectedCategoryForDetail != null) {
        val cat = selectedCategoryForDetail!!
        val catExpenses = windowExpenses.filter { it.category.id == cat.id }
        val catTotal = catExpenses.fold(BigDecimal.ZERO) { a, b -> a + b.amount }
        // skipPartiallyExpanded = false so this sheet can start half-open then drag to full
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
        SaviourBottomSheet(
            onDismiss = { selectedCategoryForDetail = null },
            sheetState = sheetState,
            dragHandle = null, // CategoryDetailSheet draws its own coloured header
        ) {
            CategoryDetailSheet(
                category = cat,
                emoji = categoryEmojiStore.overrides[cat.id] ?: cat.defaultEmoji,
                color = categoryColorStore.color(cat, SaviourColors),
                total = catTotal,
                expenses = catExpenses,
                store = store,
                syncService = syncService,
                sheetState = sheetState,
                onEdit = { editingExpense = it },
                onDismiss = { selectedCategoryForDetail = null }
            )
        }
    }

    if (showHeatmapSheet) {
        SaviourBottomSheet(onDismiss = { showHeatmapSheet = false }) {
            SpendingHeatmapSheet(store = store, onDismiss = { showHeatmapSheet = false })
        }
    }

    val total = windowExpenses.fold(BigDecimal.ZERO) { a, e -> a + e.amount }
    val totalExpenseCount = remember(expenses) { expenses.count { it.type == TransactionType.expense } }
    val isLocked = !isPro && totalExpenseCount > 50

    val byCategory = windowExpenses.groupBy { it.category }
        .mapValues { it.value.fold(BigDecimal.ZERO) { a, b -> a + b.amount } }
        .toList()
        .sortedByDescending { it.second }
    val recent = windowExpenses.sortedByDescending { it.createdAtEpochMs }.take(5)

    // Only show the Spending Patterns if there are at least 5 days of spending history.
    val daysWithSpending = remember(expenses) {
        expenses.filter { it.type == TransactionType.expense }
            .map {
                Instant.ofEpochMilli(it.createdAtEpochMs)
                    .atZone(ZoneId.systemDefault())
                    .toLocalDate()
            }
            .distinct()
            .size
    }

    // Calculate potential savings — same logic as MoneyCoach so numbers match:
    // exclude essential categories (rent, bills, family), take 20% of each non-essential category.
    val monthlyCutoff = remember(store.expenses.size) { startEpochFor(Period.Month) }
    val monthlyByCategory = remember(store.expenses.size, monthlyCutoff) {
        val essentialIds = setOf("rent", "bills", "family")
        expenses
            .filter { it.createdAtEpochMs >= monthlyCutoff && it.type == TransactionType.expense }
            .groupBy { it.category }
            .filterKeys { it.id !in essentialIds }
            .map { (_, exps) -> exps.fold(BigDecimal.ZERO) { acc, e -> acc + e.amount } }
    }
    val potentialSaving = monthlyByCategory
        .fold(BigDecimal.ZERO) { acc, amt -> acc + amt.multiply(BigDecimal("0.20")) }
        .setScale(0, java.math.RoundingMode.HALF_UP)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { swipedExpenseId = null }
            )
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(SaviourColors.Background)
                .statusBarsPadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { swipedExpenseId = null }
                ),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(
                    "Analytics",
                    color = SaviourColors.TextPrimary,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            item {
                PeriodToggle(current = period, onChange = { newPeriod ->
                    period = newPeriod
                })
            }
            item { BigTotal(total = total) }

            // SMS Detected Banner — shown when there are unreviewed SMS-captured expenses
            item {
                androidx.compose.animation.AnimatedVisibility(
                    visible = pendingSmsCount > 0,
                    enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
                    exit  = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut(),
                ) {
                    SmsDetectedCard(count = pendingSmsCount, onClick = onReviewSms)
                }
            }

            // Insight Cards — horizontal pager with savings, top category, weekly trend
            if (windowExpenses.isNotEmpty()) {
                item {
                    InsightCardsSection(
                        total = total,
                        byCategory = byCategory,
                        potentialSaving = potentialSaving,
                        windowExpenses = windowExpenses,
                        allExpenses = expenses,
                        onCardClick = onInsightCardClick,
                    )
                }
            }

            // Category Breakdown — always shown; empty-state placeholder when window is empty
            item { SectionTitle("Category Breakdown") }
            item {
                if (byCategory.isEmpty()) {
                    EmptyCategoryBreakdownCard(period = period, onNavigateToChat = onNavigateToChat)
                } else {
                    CategoryBreakdownCard(
                        byCategory = byCategory,
                        total = total,
                        store = store,
                        categoryColorStore = categoryColorStore,
                        onCategoryClick = { selectedCategoryForDetail = it }
                    )
                }
            }

            // Spending Patterns — compact week strip; tap opens the full month
            if (daysWithSpending >= 5) {
                item { SectionTitle("Spending Patterns") }
                item { SpendingWeekCard(store = store, onOpen = {
                    // PAYWALL DISABLED — if (isPro) showHeatmapSheet = true else onShowSubscription()
                    showHeatmapSheet = true
                }) }
            }

            // Budget Health — nudge to set budgets if none are configured
            item { SectionTitle("Budget Health") }
            if (store.categoryBudgets.isNotEmpty()) {
                item { BudgetHealthCard(store = store, windowExpenses = windowExpenses) }
            } else {
                item { NoBudgetNudgeCard(onSetBudgets = { showBudgetSetupSheet = true }) }
            }

            // Transactions — always shown; placeholder card when the period is empty
            item { SectionTitle("Transactions") }
            if (windowExpenses.isEmpty()) {
                item { EmptyTransactionsCard(period = period, onNavigateToChat = onNavigateToChat) }
            } else {
                items(recent, key = { it.id }) { e ->
                    Box(modifier = Modifier.animateItem()) {
                        SwipeableTransactionRow(
                            expense = e,
                            isOpened = swipedExpenseId == e.id,
                            onOpen = { swipedExpenseId = e.id },
                            onClose = { if (swipedExpenseId == e.id) swipedExpenseId = null },
                            onTap = {
                                if (swipedExpenseId != null) swipedExpenseId = null
                                else editingExpense = e
                            },
                            onEdit = { editingExpense = e },
                            onDelete = { store.removeExpense(e) }
                        )
                    }
                }
                if (windowExpenses.size > 5) {
                    item { ViewAllButton(count = windowExpenses.size, onClick = onShowAll) }
                }
            }
        }

        // Saviour Insights floating pill (matches iOS screenshot)
        Surface(
            onClick = { onOpenMoneyCoach() },
            color = Color(0xFF0D0D0F),
            shape = RoundedCornerShape(18.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, SaviourColors.Accent.copy(alpha = 0.45f)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 4.dp, end = 20.dp),
            shadowElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.saviour_mark),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        "Saviour Insights",
                        color = Color.White.copy(alpha = 0.5f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        "Save ${CurrencyFormatter.string(potentialSaving)}/mo",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = SaviourColors.Accent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        if (isLocked) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)))
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = isLocked,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(initialOffsetY = { it }, animationSpec = spring(
                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
            )) + fadeIn(tween(200)),
            exit = ExitTransition.None,
        ) {
            Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))) {
                SubscriptionScreen(
                    onClose = { },
                    onSubscribe = { plan -> onSubscribePlan(plan) },
                    subtitle = "You've reached $totalExpenseCount transactions.\nUnlock Saviour Plus to continue.",
                    embedded = true,
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// SMS Detected Banner
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun SmsDetectedCard(count: Int, onClick: () -> Unit) {
    val SaviourColors = LocalSaviourColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = SaviourColors.Panel,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = 0.5.dp,
            color = SaviourColors.Stroke,
        ),
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(SaviourColors.Panel),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "💬",
                    fontSize = 17.sp,
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (count == 1) "1 New Expense Detected" else "$count New Expenses Detected",
                    color = SaviourColors.TextPrimary,
                    fontFamily = DMSansFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
                Text(
                    text = "Captured from SMS — tap to review",
                    color = SaviourColors.Muted,
                    fontFamily = DMSansFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 12.sp,
                )
            }

            Icon(
                Icons.Default.ChevronRight,
                contentDescription = "Review",
                tint = SaviourColors.Accent,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun EmptyCategoryBreakdownCard(period: Period, onNavigateToChat: () -> Unit) {
    val SaviourColors = LocalSaviourColors.current
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = SaviourColors.Panel,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Fan of 3 category cards
            Box(
                modifier = Modifier.size(width = 260.dp, height = 190.dp),
                contentAlignment = Alignment.Center
            ) {
                EmptyCategoryCard(
                    drawableRes = R.drawable.category_transport,
                    modifier = Modifier
                        .offset(x = (-72).dp, y = 18.dp)
                        .graphicsLayer { rotationZ = -13f }
                        .zIndex(0f)
                )
                EmptyCategoryCard(
                    drawableRes = R.drawable.category_health,
                    modifier = Modifier
                        .offset(x = 72.dp, y = 18.dp)
                        .graphicsLayer { rotationZ = 13f }
                        .zIndex(0f)
                )
                EmptyCategoryCard(
                    drawableRes = R.drawable.category_food,
                    modifier = Modifier.zIndex(1f)
                )
            }

            Spacer(Modifier.height(20.dp))

            Text(
                "No expenses logged ${period.label.lowercase()}",
                color = SaviourColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Add your first expense to unlock spending insights and category breakdown",
                color = SaviourColors.TextSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = onNavigateToChat,
                colors = ButtonDefaults.buttonColors(containerColor = SaviourColors.Accent),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .height(52.dp)
                    .fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = Color(0xFF1A1A1A), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add Expense", color = Color(0xFF1A1A1A), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun EmptyTransactionsCard(period: Period, onNavigateToChat: () -> Unit) {
    val SaviourColors = LocalSaviourColors.current
    val message = when (period) {
        Period.Today  -> "No transactions logged for today."
        Period.Week   -> "No transactions logged this week."
        Period.Month  -> "No transactions logged this month."
        Period.AllTime -> "No transactions yet."
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SaviourColors.Panel,
        modifier = Modifier.fillMaxWidth().clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onNavigateToChat,
        ),
    ) {
        Text(
            message,
            color = SaviourColors.TextSecondary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
        )
    }
}


// ----- Category Detail Sheet -----

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDetailSheet(
    category: Category,
    emoji: String,
    color: Color,
    total: BigDecimal,
    expenses: List<Expense>,
    store: ExpenseStore,
    syncService: com.expensetracker.saviour.data.services.SyncService,
    sheetState: SheetState,
    onEdit: (Expense) -> Unit,
    onDismiss: () -> Unit
) {
    val SaviourColors = LocalSaviourColors.current
    val scope = rememberCoroutineScope()
    var swipedExpenseId by remember { mutableStateOf<String?>(null) }

    // Auto-close swipe when the sheet content changes or is scrolled
    LaunchedEffect(expenses.size) {
        swipedExpenseId = null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SaviourColors.Background)
            .navigationBarsPadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { swipedExpenseId = null }
            )
    ) {
        // Header — the category colour tinted at 35% over the dark background.
        // Per Material guidelines, a full-screen modal bottom sheet shows a
        // Close icon (a dismiss affordance, not a back arrow) where the drag
        // handle would otherwise sit.
        val isFullScreen = sheetState.targetValue == SheetValue.Expanded
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(color.copy(alpha = 0.35f))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Manual Drag Handle (visible when not full screen)
                if (!isFullScreen) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 32.dp, height = 4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(SaviourColors.TextPrimary.copy(alpha = 0.2f))
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .padding(
                            start = 24.dp,
                            end = 12.dp,
                            bottom = 20.dp,
                            top = if (isFullScreen) 56.dp else 16.dp 
                        ),
                    verticalAlignment = Alignment.Top
                ) {
                    CategoryIcon(category, size = 54.dp, emojiOverride = emoji)
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            category.name,
                            color = SaviourColors.TextPrimary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            CurrencyFormatter.string(total),
                            color = SaviourColors.TextSecondary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    
                    Column(horizontalAlignment = Alignment.End) {
                        if (isFullScreen) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Close",
                                    tint = SaviourColors.TextPrimary.copy(alpha = 0.6f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                        Text(
                            "${expenses.size} transactions",
                            color = SaviourColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = SaviourColors.Stroke)

        // Monthly-budget card — fixed above the scrolling transaction list.
        val budget = store.categoryBudgets[category.id]
        var budgetText by remember(category.id) {
            mutableStateOf(budget?.let { it.toInt().toString() } ?: "")
        }
        val hasChanges = (budgetText.toDoubleOrNull() ?: 0.0) != (budget ?: 0.0)

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SaviourColors.Panel,
            border = androidx.compose.foundation.BorderStroke(1.dp, SaviourColors.Stroke),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("₹", color = SaviourColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "MONTHLY BUDGET",
                        color = SaviourColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp
                    )
                }

                if (budget != null) {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Current budget",
                            color = SaviourColors.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            CurrencyFormatter.string(BigDecimal.valueOf(budget)),
                            color = SaviourColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SaviourColors.Background.copy(alpha = 0.6f),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("₹", color = SaviourColors.TextSecondary, fontSize = 16.sp)
                                Spacer(Modifier.width(8.dp))
                                BasicTextField(
                                    value = budgetText,
                                    onValueChange = { budgetText = it.filter { c -> c.isDigit() } },
                                    textStyle = TextStyle(
                                        color = SaviourColors.TextPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFamily = DMSansFamily
                                    ),
                                    singleLine = true,
                                    cursorBrush = SolidColor(SaviourColors.Accent),
                                    decorationBox = { inner ->
                                        Box(contentAlignment = Alignment.CenterStart) {
                                            if (budgetText.isEmpty()) {
                                                Text("Enter amount", color = SaviourColors.Muted, fontSize = 16.sp)
                                            }
                                            inner()
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = {
                            val newBudget = budgetText.toDoubleOrNull() ?: 0.0
                            if (newBudget > 0) {
                                store.categoryBudgets[category.id] = newBudget
                                scope.launch {
                                    runCatching { syncService.saveCategoryBudget(category.id, newBudget) }
                                }
                            } else {
                                store.categoryBudgets.remove(category.id)
                                scope.launch {
                                    runCatching { syncService.removeCategoryBudget(category.id) }
                                }
                            }
                        },
                        enabled = hasChanges,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SaviourColors.Accent,
                            contentColor = Color.Black,
                            disabledContainerColor = SaviourColors.Accent.copy(alpha = 0.35f),
                            disabledContentColor = Color.Black.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.height(48.dp),
                        contentPadding = PaddingValues(horizontal = 22.dp)
                    ) {
                        Text("Save", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        HorizontalDivider(color = SaviourColors.Stroke)

        // Transaction list — only this scrolls, the header + budget card stay put.
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { swipedExpenseId = null }
                ),
            contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
        ) {
            items(expenses.sortedByDescending { it.createdAtEpochMs }, key = { it.id }) { e ->
                Box(modifier = Modifier.animateItem().padding(horizontal = 20.dp, vertical = 5.dp)) {
                    SwipeableTransactionRow(
                        expense = e,
                        isOpened = swipedExpenseId == e.id,
                        onOpen = { swipedExpenseId = e.id },
                        onClose = { if (swipedExpenseId == e.id) swipedExpenseId = null },
                        onTap = {
                            // A revealed swipe is dismissed first; an untouched
                            // row opens the edit sheet (as on iOS).
                            if (swipedExpenseId != null) swipedExpenseId = null
                            else onEdit(e)
                        },
                        onEdit = { onEdit(e) },
                        onDelete = { store.removeExpense(e) }
                    )
                }
            }
        }
    }
}

// ----- Subcomponents -----

@Composable
fun EmptyState(onNavigateToChat: () -> Unit) {
    val SaviourColors = LocalSaviourColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SaviourColors.Background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            // Fan of 3 category cards
            Box(
                modifier = Modifier
                    .size(width = 260.dp, height = 200.dp),
                contentAlignment = Alignment.Center
            ) {
                // Left card — Transport, rotated left, behind center
                EmptyCategoryCard(
                    drawableRes = R.drawable.category_transport,
                    modifier = Modifier
                        .offset(x = (-72).dp, y = 18.dp)
                        .graphicsLayer { rotationZ = -13f }
                        .zIndex(0f)
                )
                // Right card — Health, rotated right, behind center
                EmptyCategoryCard(
                    drawableRes = R.drawable.category_health,
                    modifier = Modifier
                        .offset(x = 72.dp, y = 18.dp)
                        .graphicsLayer { rotationZ = 13f }
                        .zIndex(0f)
                )
                // Center card — Food, no rotation, on top
                EmptyCategoryCard(
                    drawableRes = R.drawable.category_food,
                    modifier = Modifier.zIndex(1f)
                )
            }

            Spacer(Modifier.height(28.dp))

            Text(
                "No expenses logged today",
                color = SaviourColors.TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(10.dp))

            Text(
                "Add your first expense to unlock spending insights and category breakdown",
                color = SaviourColors.Muted,
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )

            Spacer(Modifier.height(28.dp))

            Button(
                onClick = onNavigateToChat,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SaviourColors.Accent,
                    contentColor = Color(0xFF1A1A1A)
                )
            ) {
                Text(
                    "Add Expense",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun EmptyCategoryCard(
    drawableRes: Int,
    modifier: Modifier = Modifier
) {
    val SaviourColors = LocalSaviourColors.current
    val cardShape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .size(width = 110.dp, height = 148.dp)
            .graphicsLayer {
                shadowElevation = 28.dp.toPx()
                shape = cardShape
                clip = true
                ambientShadowColor = Color.Black
                spotShadowColor = Color(0xFFE6C763)
            }
            .background(Color(0xFF1E1E24))
            .border(
                width = 1.dp,
                color = SaviourColors.Accent.copy(alpha = 0.45f),
                shape = cardShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(drawableRes),
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    val SaviourColors = LocalSaviourColors.current
    Text(
        text,
        color = SaviourColors.Muted,
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun PeriodToggle(current: Period, onChange: (Period) -> Unit) {
    val SaviourColors = LocalSaviourColors.current
    val options = Period.entries
    
    Surface(
        onClick = {
            val nextIndex = (options.indexOf(current) + 1) % options.size
            onChange(options[nextIndex])
        },
        shape = RoundedCornerShape(16.dp),
        color = SaviourColors.Panel,
        border = androidx.compose.foundation.BorderStroke(1.dp, SaviourColors.Stroke),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = current.label,
                color = SaviourColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Default.UnfoldMore,
                contentDescription = "Switch Period",
                tint = SaviourColors.Muted,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun BigTotal(total: BigDecimal) {
    val SaviourColors = LocalSaviourColors.current
    val formatted = remember(total) {
        NumberFormat.getNumberInstance(Locale("en", "IN")).format(total)
    }
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            "₹",
            color = SaviourColors.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        Spacer(Modifier.width(8.dp))
        AnimatedContent(
            targetState = formatted,
            transitionSpec = {
                if (targetState.length > initialState.length || (targetState.length == initialState.length && targetState > initialState)) {
                    (slideInVertically { it } + fadeIn()).togetherWith(slideOutVertically { -it } + fadeOut())
                } else {
                    (slideInVertically { -it } + fadeIn()).togetherWith(slideOutVertically { it } + fadeOut())
                }.using(SizeTransform(clip = false))
            },
            label = "total_anim"
        ) { text ->
            Text(
                text,
                color = SaviourColors.TextPrimary,
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

// ----- Category Breakdown bar chart -----

@Composable
private fun CategoryBreakdownCard(
    byCategory: List<Pair<Category, BigDecimal>>,
    total: BigDecimal,
    store: ExpenseStore,
    categoryColorStore: com.expensetracker.saviour.data.stores.CategoryColorStore,
    onCategoryClick: (Category) -> Unit
) {
    val SaviourColors = LocalSaviourColors.current
    val isGenZ = com.expensetracker.saviour.ui.theme.LocalAppTheme.current ==
                 com.expensetracker.saviour.data.stores.AppTheme.GENZ
    val cardShape = RoundedCornerShape(24.dp)

    Surface(
        shape = cardShape,
        color = SaviourColors.Glass,
        border = androidx.compose.foundation.BorderStroke(0.8.dp, SaviourColors.GlassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
            Box {
                // ── Bar row ───────────────────────────────────────────────
                // If any category has a budget, use the highest budget as the common scale so
                // all bars (budgeted or not) are comparable on the same axis — matching iOS.
                // If no budgets exist, normalise against the largest spending category.
                val maxBudgetRef: Double = run {
                    val budgets = byCategory.mapNotNull { (cat, _) ->
                        store.categoryBudgets[cat.id]?.toDouble()?.takeIf { it > 0 }
                    }
                    if (budgets.isNotEmpty()) budgets.max()
                    else byCategory.maxOfOrNull { it.second.toDouble() } ?: 1.0
                }

                Row(
                    modifier = Modifier
                        .padding(vertical = 24.dp)
                        .height(320.dp)
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(Modifier.width(8.dp))

                    byCategory.forEachIndexed { index, (cat, amount) ->
                        val budget = store.categoryBudgets[cat.id]
                        val hasBudget = budget != null && budget > 0

                        // All bars use the same maxBudgetRef scale so relative sizes are honest
                        val fillPercent = (amount.toDouble() / maxBudgetRef).coerceIn(0.0, 1.0).toFloat()

                        // Label = % of own budget used — hidden when no budget for this category
                        val displayPercent = if (hasBudget) {
                            (amount.toDouble() / budget!!.toDouble()).coerceIn(0.0, 1.5).toFloat()
                        } else 0f

                        // GenZ theme: white bars at 80% opacity; other themes: category pastel
                        val barColor = if (isGenZ) Color.White.copy(alpha = 0.8f)
                                       else categoryColorStore.color(cat, SaviourColors)

                        CategoryBar(
                            category = cat,
                            amount = amount,
                            percent = fillPercent,
                            displayPercent = displayPercent,
                            fillColor = barColor,
                            patternIndex = index,
                            hasBudget = hasBudget,
                            modifier = Modifier
                                .width(88.dp)
                                .fillMaxHeight()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onCategoryClick(cat) }
                                ),
                        )
                    }

                    Spacer(Modifier.width(20.dp))
                }
            }
        }
}

private enum class BarPattern { DOTS, WAVES, DIAGONAL, CROSSHATCH }

@Composable
private fun CategoryBar(
    category: Category,
    amount: BigDecimal,
    percent: Float,
    displayPercent: Float = percent,
    fillColor: Color,
    patternIndex: Int = 0,
    hasBudget: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val SaviourColors = LocalSaviourColors.current
    val animatedPercent by animateFloatAsState(
        targetValue = percent,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "bar_percent",
    )
    val pattern = BarPattern.entries[patternIndex % BarPattern.entries.size]
    val patternColor = Color(
        red   = fillColor.red   * 0.58f,
        green = fillColor.green * 0.58f,
        blue  = fillColor.blue  * 0.58f,
        alpha = 0.30f,
    )
    val shadowColor = fillColor.copy(alpha = 0.35f)
    val cornerRadius = 22.dp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier,
    ) {
        // Percentage label — only shown when a budget is set
        if (hasBudget) {
            Text(
                "${(displayPercent * 100).toInt()}%",
                color = SaviourColors.Muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(6.dp))
        }

        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            // Dashed track outline — only shown when a budget is set (mirrors iOS behaviour)
            if (hasBudget) {
                val budgetLineColor = SaviourColors.TextSecondary.copy(alpha = 0.5f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val sw = 1.5f
                    val cr = cornerRadius.toPx()
                    drawRoundRect(
                        color = budgetLineColor,
                        style = Stroke(
                            width = sw,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                        ),
                        cornerRadius = CornerRadius(cr, cr),
                        topLeft = Offset(sw / 2, sw / 2),
                        size = Size(size.width - sw, size.height - sw),
                    )
                }
            }

            // Filled bar with pattern
            val fillFraction = animatedPercent.coerceAtLeast(0.01f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(fillFraction)
                    .align(Alignment.BottomCenter)
                    .clip(RoundedCornerShape(cornerRadius)),
            ) {
                // Solid base
                Box(modifier = Modifier.matchParentSize().background(fillColor))

                // Bottom 3D shadow strip
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, shadowColor)
                            )
                        ),
                )

                // Texture pattern on top
                Canvas(modifier = Modifier.matchParentSize()) {
                    when (pattern) {
                        BarPattern.DOTS -> {
                            val spacing = 11.dp.toPx()
                            val r = 2.2.dp.toPx()
                            var row = 0
                            var y = spacing / 2
                            while (y < size.height) {
                                val xOffset = if (row % 2 == 0) spacing / 2 else spacing
                                var x = xOffset
                                while (x < size.width) {
                                    drawCircle(color = patternColor, radius = r, center = Offset(x, y))
                                    x += spacing
                                }
                                y += spacing
                                row++
                            }
                        }
                        BarPattern.WAVES -> {
                            val lineSpacing = 10.dp.toPx()
                            val amplitude = 3.dp.toPx()
                            val wavelen = 18.dp.toPx()
                            val strokeW = 1.8.dp.toPx()
                            var y = lineSpacing / 2
                            while (y < size.height) {
                                val path = androidx.compose.ui.graphics.Path()
                                var x = 0f
                                path.moveTo(x, y)
                                while (x <= size.width) {
                                    path.lineTo(x, y + amplitude * kotlin.math.sin(2 * Math.PI * x / wavelen).toFloat())
                                    x += 1f
                                }
                                drawPath(path, color = patternColor, style = Stroke(width = strokeW))
                                y += lineSpacing
                            }
                        }
                        BarPattern.DIAGONAL -> {
                            val spacing = 10.dp.toPx()
                            val strokeW = 1.8.dp.toPx()
                            var offset = -size.height
                            while (offset < size.width) {
                                drawLine(
                                    color = patternColor,
                                    start = Offset(offset, 0f),
                                    end = Offset(offset + size.height, size.height),
                                    strokeWidth = strokeW,
                                )
                                offset += spacing
                            }
                        }
                        BarPattern.CROSSHATCH -> {
                            val spacing = 12.dp.toPx()
                            val strokeW = 1.5.dp.toPx()
                            var offset = -size.height
                            while (offset < size.width) {
                                drawLine(patternColor, Offset(offset, 0f), Offset(offset + size.height, size.height), strokeW)
                                offset += spacing
                            }
                            offset = 0f
                            while (offset < size.width + size.height) {
                                drawLine(patternColor, Offset(offset, 0f), Offset(offset - size.height, size.height), strokeW)
                                offset += spacing
                            }
                        }
                    }
                }
            }

        }

        Spacer(Modifier.height(10.dp))
        CategoryIcon(category, size = 32.dp)
        Spacer(Modifier.height(6.dp))
        Text(
            category.name,
            color = SaviourColors.Muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        Text(
            CurrencyFormatter.string(amount),
            color = SaviourColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

// ----- Budget Health -----

@Composable
private fun NoBudgetNudgeCard(onSetBudgets: () -> Unit) {
    val SaviourColors = LocalSaviourColors.current
    Surface(
        color = SaviourColors.Panel,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("🎯", fontSize = 32.sp)

            // Copy
            Text(
                "Set your budget, Track your expenses and Avoid overspending.",
                color = SaviourColors.Muted,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.weight(1f),
            )

            // CTA
            Surface(
                onClick = onSetBudgets,
                shape = RoundedCornerShape(12.dp),
                color = SaviourColors.Accent,
            ) {
                Text(
                    "Set up",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    color = Color.Black,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun BudgetHealthCard(
    store: ExpenseStore,
    windowExpenses: List<Expense>
) {
    val SaviourColors = LocalSaviourColors.current
    val byCat = windowExpenses.groupBy { it.category }
        .mapValues { it.value.fold(BigDecimal.ZERO) { a, e -> a + e.amount } }
    val rows = store.categoryBudgets.entries
        .mapNotNull { (catId, budget) ->
            val cat = Category.allBuiltIn.firstOrNull { it.id == catId } ?: return@mapNotNull null
            Triple(cat, budget, byCat[cat]?.toDouble() ?: 0.0)
        }
        .sortedByDescending { it.second }

    if (rows.isEmpty()) return

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SaviourColors.Panel,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            rows.forEachIndexed { i, (cat, budget, spent) ->
                val percent = if (budget > 0) (spent / budget).toFloat() else 0f
                val left = (budget - spent).coerceAtLeast(0.0)
                BudgetHealthRow(
                    cat = cat,
                    percent = percent,
                    leftText = CurrencyFormatter.string(BigDecimal.valueOf(left)),
                )
                if (i < rows.lastIndex) {
                    HorizontalDivider(
                        color = SaviourColors.Stroke,
                        thickness = 1.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun BudgetHealthRow(cat: Category, percent: Float, leftText: String) {
    val SaviourColors = LocalSaviourColors.current
    val statusColor = when {
        percent > 1f -> Color(0xFFEF4444)
        percent > 0.85f -> Color(0xFFFFA500)
        else -> Color(0xFF22C55E)
    }
    
    val animatedPercent by animateFloatAsState(
        targetValue = percent.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
        label = "health_percent"
    )

    Row(verticalAlignment = Alignment.CenterVertically) {
        CategoryIcon(cat, size = 36.dp)
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    cat.name,
                    color = SaviourColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${(percent * 100).toInt()}% • $leftText left",
                    color = statusColor,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(SaviourColors.Stroke),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedPercent)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(statusColor),
                )
            }
        }
    }
}

// ----- Spending patterns heatmap -----

/**
 * Sums expenses into a per-day map for the half-open date range [start, end).
 */
private fun dailySpend(
    expenses: List<Expense>,
    start: LocalDate,
    endExclusive: LocalDate,
    zone: ZoneId,
): Map<LocalDate, Double> {
    val startMs = start.atStartOfDay(zone).toInstant().toEpochMilli()
    val endMs = endExclusive.atStartOfDay(zone).toInstant().toEpochMilli()
    
    val dayExpenses = expenses.filter { 
        it.type == TransactionType.expense && it.createdAtEpochMs >= startMs && it.createdAtEpochMs < endMs 
    }.groupBy { 
        Instant.ofEpochMilli(it.createdAtEpochMs).atZone(zone).toLocalDate()
    }

    return dayExpenses.mapValues { (_, dayList) ->
        dayList.sumOf { it.amount.toDouble() }
    }
}

/** Single-letter weekday label (Sunday-first calendars read S M T W T F S). */
private fun weekdayLetter(date: LocalDate): String = when (date.dayOfWeek.value) {
    1 -> "M"; 2 -> "T"; 3 -> "W"; 4 -> "T"; 5 -> "F"; 6 -> "S"; else -> "S"
}

/**
 * Compact spending widget — a single row of this week's seven days, each cell
 * shaded by how much was spent. Tapping anywhere opens the full month calendar
 * in a bottom sheet (see [SpendingHeatmapSheet]).
 */
@Composable
private fun SpendingWeekCard(store: ExpenseStore, onOpen: () -> Unit) {
    val SaviourColors = LocalSaviourColors.current
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now()
    // Sunday that starts the current week.
    val weekStart = today.minusDays((today.dayOfWeek.value % 7).toLong())
    val days = (0..6).map { weekStart.plusDays(it.toLong()) }
    val totals = dailySpend(store.expenses, weekStart, weekStart.plusDays(7), zone)
    val maxDaily = days.maxOf { totals[it] ?: 0.0 }
    val weekTotal = days.sumOf { totals[it] ?: 0.0 }

    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(20.dp),
        color = SaviourColors.Glass,
        border = androidx.compose.foundation.BorderStroke(0.8.dp, SaviourColors.GlassBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(vertical = 20.dp, horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "This Week",
                        color = SaviourColors.Muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        CurrencyFormatter.string(BigDecimal.valueOf(weekTotal)),
                        color = SaviourColors.TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )

                    // --- Weekly Insight ---
                    val weekInsight = remember(weekTotal, maxDaily, store.expenses.size) {
                        if (weekTotal <= 0) return@remember "No spending recorded this week"
                        
                        val weekStartMs = weekStart.atStartOfDay(zone).toInstant().toEpochMilli()
                        val weekEndMs = weekStart.plusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()
                        val weekExpenses = store.expenses.filter { 
                            it.type == TransactionType.expense && it.createdAtEpochMs >= weekStartMs && it.createdAtEpochMs < weekEndMs 
                        }
                        
                        val highSpendDays = days.count { (totals[it] ?: 0.0) > 1000.0 }
                    val weekendTotal = days.filter { it.dayOfWeek.value >= 6 }.sumOf { totals[it] ?: 0.0 }
                        
                        val byCategory = weekExpenses.groupBy { it.category }
                            .mapValues { it.value.fold(BigDecimal.ZERO) { acc, e -> acc + e.amount } }
                        val topCategory = byCategory.maxByOrNull { it.value }

                        when {
                            topCategory != null && topCategory.value.toDouble() > (weekTotal * 0.5) -> {
                                val emoji = topCategory.key.defaultEmoji.takeIf { it.isNotBlank() } ?: "📈"
                                "${topCategory.key.name} spending peaked this week $emoji"
                            }
                            highSpendDays >= 3 -> "$highSpendDays high-spend days detected"
                            weekendTotal > (weekTotal * 0.6) -> "Most spending happened on weekends"
                            maxDaily < (weekTotal / 7.0) * 1.5 -> "Your spending was stable this week"
                            else -> "Tracking your weekly patterns"
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Text(
                        weekInsight,
                        color = SaviourColors.Muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = "Open spending patterns",
                    tint = SaviourColors.Muted,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                days.forEach { date ->
                    val amount = totals[date] ?: 0.0
                    val level = levelFor(amount, maxDaily)
                    HeatCell(
                        dayNum = date.dayOfMonth,
                        level = level,
                        isSelected = false,
                        isToday = date == today,
                        onClick = onOpen,
                    )
                }
            }
        }
    }
}

/**
 * Full-screen spending patterns. The grid is fixed at the top with
 * prev/next month navigation; tapping a day loads its transactions into the
 * scrollable panel below — same layout as the iOS SpendingCalendarSheet.
 */
@Composable
private fun SpendingHeatmapSheet(store: ExpenseStore, onDismiss: () -> Unit) {
    val SaviourColors = LocalSaviourColors.current
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now()
    val currentMonthStart = today.withDayOfMonth(1)

    var viewingMonth by remember { mutableStateOf(currentMonthStart) }
    var selectedDay by remember { mutableStateOf(today) }

    // Range from the earliest logged expense's month to one-after-current-month,
    // so the heat colours scale against the all-time busiest day.
    val earliestExpenseMs = store.expenses
        .filter { it.type == TransactionType.expense }
        .minOfOrNull { it.createdAtEpochMs }
    val earliestDate = earliestExpenseMs
        ?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
        ?: today
    val rangeStart = earliestDate.withDayOfMonth(1)
    val rangeEnd = currentMonthStart.plusMonths(1)
    val allTotals = dailySpend(store.expenses, rangeStart, rangeEnd, zone)
    val maxDaily = allTotals.values.maxOrNull() ?: 0.0

    val daysInMonth = viewingMonth.lengthOfMonth()
    val leadingBlanks = viewingMonth.dayOfWeek.value % 7
    val canGoForward = viewingMonth.plusMonths(1) <= currentMonthStart

    // Calculate Highest Spend Day for the viewing month
    val monthTotals = allTotals.filter { it.key.month == viewingMonth.month && it.key.year == viewingMonth.year }
    val monthMaxDaily = monthTotals.values.maxOrNull() ?: 0.0
    val highestSpendDayInfo = if (monthMaxDaily > 0) {
        val peakDate = monthTotals.filterValues { it == monthMaxDaily }.keys.firstOrNull()
        val dayName = peakDate?.dayOfWeek?.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault())
        "Highest spend day: $dayName ${CurrencyFormatter.string(BigDecimal.valueOf(monthMaxDaily))}"
    } else null

    val dayStart = selectedDay.atStartOfDay(zone).toInstant().toEpochMilli()
    val dayEnd = selectedDay.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val dayExpenses = store.expenses
        .filter {
            it.type == TransactionType.expense &&
                it.createdAtEpochMs >= dayStart && it.createdAtEpochMs < dayEnd
        }
        .sortedByDescending { it.createdAtEpochMs }
    val dayTotal = dayExpenses.fold(BigDecimal.ZERO) { a, e -> a + e.amount }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .background(SaviourColors.Background),
    ) {
        // ── Fixed calendar section ─────────────────────────────────
        Column(modifier = Modifier.padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(32.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Spending Patterns",
                    color = SaviourColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    modifier = Modifier.size(32.dp),
                    shape = CircleShape,
                    color = SaviourColors.Panel,
                    border = androidx.compose.foundation.BorderStroke(1.dp, SaviourColors.Stroke),
                    onClick = onDismiss,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close",
                            tint = SaviourColors.TextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))

            // Month navigation
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(32.dp),
                    shape = CircleShape,
                    color = SaviourColors.Panel,
                    border = androidx.compose.foundation.BorderStroke(1.dp, SaviourColors.Stroke),
                    onClick = { viewingMonth = viewingMonth.minusMonths(1) },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.ChevronLeft,
                            contentDescription = "Previous month",
                            tint = SaviourColors.TextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        viewingMonth.month.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()),
                        color = SaviourColors.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        viewingMonth.year.toString(),
                        color = SaviourColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Spacer(Modifier.weight(1f))
                Surface(
                    modifier = Modifier.size(32.dp),
                    shape = CircleShape,
                    color = SaviourColors.Panel,
                    border = androidx.compose.foundation.BorderStroke(1.dp, SaviourColors.Stroke),
                    enabled = canGoForward,
                    onClick = { viewingMonth = viewingMonth.plusMonths(1) },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = "Next month",
                            tint = if (canGoForward) SaviourColors.TextPrimary else SaviourColors.Muted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            // Weekday header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("S", "M", "T", "W", "T", "F", "S").forEach { label ->
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            label,
                            color = SaviourColors.Muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))

            // 6×7 fixed grid so the layout height stays constant as months change.
            for (row in 0 until 6) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (col in 0 until 7) {
                        val cellIdx = row * 7 + col
                        val dayNum = cellIdx - leadingBlanks + 1
                        if (dayNum in 1..daysInMonth) {
                            val date = viewingMonth.withDayOfMonth(dayNum)
                            val amount = allTotals[date] ?: 0.0
                            val level = levelFor(amount, maxDaily)
                            HeatCell(
                                dayNum = dayNum,
                                level = level,
                                isSelected = date == selectedDay,
                                isToday = date == today,
                                onClick = { selectedDay = date },
                            )
                        } else {
                            Box(modifier = Modifier.weight(1f).aspectRatio(1f))
                        }
                    }
                }
                if (row < 5) Spacer(Modifier.height(6.dp))
            }
            Spacer(Modifier.height(14.dp))

            // Legend
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Less", color = SaviourColors.Muted, fontSize = 11.sp)
                Spacer(Modifier.width(6.dp))
                for (lvl in 0..4) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 2.dp)
                            .size(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(heatColor(lvl, SaviourColors)),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text("More", color = SaviourColors.Muted, fontSize = 11.sp)
                
                highestSpendDayInfo?.let { info ->
                    Spacer(Modifier.weight(1f))
                    Text(info, color = SaviourColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        HorizontalDivider(color = SaviourColors.Stroke)

        // ── Scrollable transactions ────────────────────────────────
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${selectedDay.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault())}, " +
                            "${selectedDay.month.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault())} ${selectedDay.dayOfMonth}",
                        color = SaviourColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    if (dayTotal.signum() > 0) {
                        Text(
                            CurrencyFormatter.string(dayTotal),
                            color = SaviourColors.Accent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            if (dayExpenses.isEmpty()) {
                item {
                    val emptyMessage = remember(selectedDay) {
                        listOf(
                            "No expenses logged. A low-spend day 👌",
                            "Looks like a no-spend day.",
                            "Nothing tracked here yet."
                        ).random()
                    }
                    Text(
                        emptyMessage,
                        color = SaviourColors.Muted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            } else {
                itemsIndexed(dayExpenses) { idx, e ->
                    DayExpenseRow(e)
                    if (idx < dayExpenses.lastIndex) {
                        HorizontalDivider(color = SaviourColors.Stroke)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayExpenseRow(e: Expense) {
    val SaviourColors = LocalSaviourColors.current
    val timeStr = remember(e.createdAtEpochMs) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(e.createdAtEpochMs))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(e.category, size = 30.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                e.title,
                color = SaviourColors.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
            )
            Text(
                "${e.category.name} • $timeStr",
                color = SaviourColors.Muted,
                fontSize = 12.sp,
            )
        }
        Text(
            CurrencyFormatter.string(e.amount),
            color = SaviourColors.TextPrimary,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
        )
    }
}

@Composable
private fun RowScope.HeatCell(
    dayNum: Int,
    level: Int,
    isSelected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
) {
    val SaviourColors = LocalSaviourColors.current
    // Selected day → solid accent fill (the most prominent state, mirrors iOS).
    // Today (when not selected) → subtle outline so today is always identifiable.
    val fillColor = if (isSelected) SaviourColors.Accent else heatColor(level, SaviourColors)
    val textColor = when {
        isSelected -> Color.Black
        level >= 3 -> Color(0xFF1A1A1A)
        else -> SaviourColors.TextSecondary
    }

    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.12f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "cell_scale"
    )

    Box(
        modifier = Modifier
            .weight(1f)
            .aspectRatio(1f)
            .zIndex(if (isSelected) 1f else 0f),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(2.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(RoundedCornerShape(10.dp))
                .background(fillColor)
                .clickable(onClick = onClick)
                .then(
                    if (isToday && !isSelected) {
                        Modifier.border(
                            1.5.dp,
                            SaviourColors.TextSecondary.copy(alpha = 0.5f),
                            RoundedCornerShape(10.dp),
                        )
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                dayNum.toString(),
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
            )
        }
    }
}

/** Bucket a day's spend into 0 (none) … 4 (heaviest), relative to the month's peak day. */
private fun levelFor(amount: Double, maxDaily: Double): Int {
    if (amount <= 0.0 || maxDaily <= 0.0) return 0
    return when (amount / maxDaily) {
        in 0.0..0.25 -> 1
        in 0.25..0.50 -> 2
        in 0.50..0.75 -> 3
        else -> 4
    }
}

/** Heatmap cell colour — empty grey through to full accent gold. */
private fun heatColor(level: Int, themeColors: com.expensetracker.saviour.ui.theme.ThemeColors): Color = when (level) {
    0    -> themeColors.PanelElevated
    1    -> themeColors.Accent.copy(alpha = 0.28f)
    2    -> themeColors.Accent.copy(alpha = 0.52f)
    3    -> themeColors.Accent.copy(alpha = 0.76f)
    else -> themeColors.Accent
}

// ----- Transactions list -----

private enum class DragValue { Start, End }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SwipeableTransactionRow(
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
            initialValue = DragValue.Start,
            anchors = DraggableAnchors {
                DragValue.Start at 0f
                DragValue.End at -actionWidthPx
            },
            positionalThreshold = { distance: Float -> distance * 0.3f }, // More responsive to start swiping
            velocityThreshold = { with(density) { 100.dp.toPx() } },
            snapAnimationSpec = androidx.compose.animation.core.spring(
                dampingRatio = 0.7f,
                stiffness = 300f
            ),
            decayAnimationSpec = androidx.compose.animation.core.exponentialDecay()
        )
    }

    LaunchedEffect(isOpened) {
        if (!isOpened && state.targetValue == DragValue.End) {
            state.animateTo(targetValue = DragValue.Start)
        }
    }

    LaunchedEffect(state.targetValue) {
        if (state.targetValue == DragValue.End) {
            onOpen()
        } else if (state.targetValue == DragValue.Start) {
            onClose()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 0.dp) // Spacing reduced by another 4px (total spacing is now 0dp)
            .height(intrinsicSize = IntrinsicSize.Min)
    ) {
        // Actions Background (stays put)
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

        // Foreground content (drags)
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
            TransactionRow(expense)
        }
    }
}

@Composable
private fun TransactionRow(e: Expense) {
    val SaviourColors = LocalSaviourColors.current
    val dateStr = remember(e.createdAtEpochMs) {
        SimpleDateFormat("d MMM 'at' h:mm a", Locale.getDefault())
            .format(Date(e.createdAtEpochMs))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(e.category, size = 36.dp)
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                e.title,
                color = SaviourColors.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
            )
            Text(
                "${e.category.name} • $dateStr",
                color = SaviourColors.Muted,
                fontSize = 12.sp,
            )
        }
        Text(
            CurrencyFormatter.string(e.amount),
            color = SaviourColors.TextPrimary,
            fontWeight = FontWeight.SemiBold,
            fontSize = 17.sp,
        )
    }
}

@Composable
private fun ViewAllButton(count: Int, onClick: () -> Unit) {
    val SaviourColors = LocalSaviourColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SaviourColors.Panel,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "View All ($count)",
                color = SaviourColors.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                modifier = Modifier.weight(1f)
            )
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = SaviourColors.TextPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

// ─── Insight Cards ────────────────────────────────────────────────────────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InsightCardsSection(
    total: BigDecimal,
    byCategory: List<Pair<Category, BigDecimal>>,
    potentialSaving: BigDecimal,
    windowExpenses: List<Expense>,
    allExpenses: List<Expense>,
    onCardClick: (prompt: String) -> Unit = {},
) {
    val SaviourColors = LocalSaviourColors.current
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now()
    val weekStart = today.minusDays((today.dayOfWeek.value % 7).toLong())
    val lastWeekStart = weekStart.minusDays(7)

    val thisWeekTotal = dailySpend(allExpenses, weekStart, weekStart.plusDays(7), zone).values.sum()
    val lastWeekTotal = dailySpend(allExpenses, lastWeekStart, weekStart, zone).values.sum()
    val trendPercent = if (lastWeekTotal > 0) {
        ((thisWeekTotal - lastWeekTotal) / lastWeekTotal * 100).toInt()
    } else 0

    val topCategory = byCategory.firstOrNull()
    val topPercent = if (total.signum() > 0 && topCategory != null) {
        (topCategory.second.toDouble() / total.toDouble() * 100).toInt()
    } else 0

    val largestExpense = windowExpenses.maxByOrNull { it.amount }

    val cardShape = RoundedCornerShape(20.dp)

    val pagerState = rememberPagerState(pageCount = { 3 })
    val pageHeights = remember { mutableStateMapOf<Int, Int>() }
    val density = LocalDensity.current
    val maxHeightDp = if (pageHeights.size == 3) {
        with(density) { pageHeights.values.max().toDp() }
    } else 0.dp

    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            pageSpacing = 12.dp,
            beyondViewportPageCount = 2, // pre-compose all pages so heights are measured upfront
            modifier = Modifier.fillMaxWidth().then(
                if (maxHeightDp > 0.dp) Modifier.height(maxHeightDp) else Modifier
            ),
        ) { page ->
            val prompt = when (page) {
                0 -> "I could potentially save ${CurrencyFormatter.string(potentialSaving)} this month. " +
                     "How can I actually achieve this? Give me specific, actionable tips based on my spending."
                1 -> topCategory?.let {
                        "My top spending category is ${it.first.name} at ${CurrencyFormatter.string(it.second)} " +
                        "($topPercent% of my total spend). How can I reduce my ${it.first.name} spending?"
                     } ?: "What category should I focus on to reduce my spending?"
                2 -> "This week I spent ${CurrencyFormatter.string(BigDecimal.valueOf(thisWeekTotal))}, " +
                     "compared to ${CurrencyFormatter.string(BigDecimal.valueOf(lastWeekTotal))} last week " +
                     "(${if (trendPercent >= 0) "+$trendPercent%" else "$trendPercent%"}). " +
                     "Am I on track? What should I do differently?"
                else -> ""
            }
            InsightCard(
                cardShape = cardShape,
                onClick = { onCardClick(prompt) },
                modifier = Modifier.onSizeChanged { size -> pageHeights[page] = size.height },
            ) {
                when (page) {
                    0 -> SavingsInsightContent(potentialSaving, largestExpense)
                    1 -> TopCategoryContent(topCategory, topPercent, total)
                    2 -> WeeklyTrendContent(thisWeekTotal, lastWeekTotal, trendPercent)
                }
            }
        }

        // Page indicator dots
        Row(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(3) { index ->
                val isSelected = pagerState.currentPage == index
                Box(
                    modifier = Modifier
                        .size(if (isSelected) 6.dp else 4.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) SaviourColors.Accent else SaviourColors.Accent.copy(alpha = 0.32f)),
                )
            }
        }
    }
}

@Composable
private fun InsightCard(
    cardShape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val SaviourColors = LocalSaviourColors.current
    // Animation lives here — changing phases only invalidates the draw scope, not card content
    val infiniteTransition = rememberInfiniteTransition(label = "insight_aurora")
    // Store as State<Float> (no `by`) so .value is read inside drawBehind → draw-only invalidation
    val phase1 = infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "aurora_p1",
    )
    val phase2 = infiniteTransition.animateFloat(
        initialValue = 1f, targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(4700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "aurora_p2",
    )

    // Aurora orb colors — derived from active theme so Gen Z / Classic both look right
    val roseColors  = remember(SaviourColors) { listOf(SaviourColors.Coral.copy(alpha = 0.18f),  Color.Transparent) }
    val blueColors  = remember(SaviourColors) { listOf(SaviourColors.BrandBlue.copy(alpha = 0.15f), Color.Transparent) }
    val goldColors  = remember(SaviourColors) { listOf(SaviourColors.Accent.copy(alpha = 0.12f), Color.Transparent) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(Color(0xFF0D0D0F))
            .border(
                width = 0.6.dp,
                color = Color.White.copy(alpha = 0.08f),
                shape = cardShape,
            )
            .clickable(onClick = onClick)
            // drawBehind reads State.value → only draw layer is invalidated, no recomposition
            .drawBehind {
                val p1 = phase1.value
                val p2 = phase2.value

                val roseCenter = Offset(
                    size.width * 0.05f + p1 * size.width * 0.55f,
                    size.height * 0.80f - p2 * size.height * 0.40f,
                )
                drawCircle(
                    brush = Brush.radialGradient(roseColors, roseCenter, size.maxDimension * 0.55f),
                    radius = size.maxDimension * 0.55f,
                    center = roseCenter,
                )

                val blueCenter = Offset(
                    size.width * 0.90f - p2 * size.width * 0.55f,
                    size.height * 0.20f + p1 * size.height * 0.50f,
                )
                drawCircle(
                    brush = Brush.radialGradient(blueColors, blueCenter, size.maxDimension * 0.48f),
                    radius = size.maxDimension * 0.48f,
                    center = blueCenter,
                )

                val goldCenter = Offset(
                    size.width * 0.20f + p2 * size.width * 0.60f,
                    size.height * 0.50f - p1 * size.height * 0.30f,
                )
                drawCircle(
                    brush = Brush.radialGradient(goldColors, goldCenter, size.maxDimension * 0.42f),
                    radius = size.maxDimension * 0.42f,
                    center = goldCenter,
                )
            },
    ) {
        // Top specular highlight — the "shine" on the glass
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.18f),
                            Color.White.copy(alpha = 0.10f),
                            Color.Transparent,
                        )
                    )
                ),
        )
        // Content — extra end padding leaves room for the chevron
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 36.dp, top = 18.dp, bottom = 18.dp),
        ) { content() }

        // Chevron — top-right, clear of all text
        Icon(
            imageVector        = Icons.Default.ChevronRight,
            contentDescription = null,
            tint               = Color.White.copy(alpha = 0.35f),
            modifier           = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 18.dp, end = 12.dp)
                .size(16.dp),
        )
    }
}


// Card 1: two-column iOS layout — savings (left) | largest expense (right)
@Composable
private fun SavingsInsightContent(
    potentialSaving: BigDecimal,
    largestExpense: Expense?,
) {
    val SaviourColors = LocalSaviourColors.current
    Row(modifier = Modifier.fillMaxSize()) {
        // Left — savings
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Saviour Insights",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
            Column {
                Text(
                    "Save ${CurrencyFormatter.string(potentialSaving)}",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "on track this month",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 12.sp,
                )
            }
        }

        // Divider
        if (largestExpense != null) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 14.dp)
                    .width(1.dp)
                    .fillMaxHeight(0.75f)
                    .align(Alignment.CenterVertically)
                    .background(Color.White.copy(alpha = 0.15f)),
            )

            // Right — largest expense
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    "Largest expense",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.End,
                )
                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                        Text(
                            largestExpense.title.let { if (it.length > 13) it.take(12) + "…" else it },
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            largestExpense.category.defaultEmoji,
                            fontSize = 14.sp,
                        )
                    }
                    Text(
                        CurrencyFormatter.string(largestExpense.amount),
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

// Card 2: top category
@Composable
private fun TopCategoryContent(
    topCategory: Pair<Category, BigDecimal>?,
    topPercent: Int,
    total: BigDecimal,
) {
    val SaviourColors = LocalSaviourColors.current
    if (topCategory == null) {
        Text("No data yet", color = Color.White.copy(alpha = 0.5f))
        return
    }
    Row(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Top Category",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
            Column {
                Text(
                    "${topCategory.first.defaultEmoji}  ${topCategory.first.name}",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    CurrencyFormatter.string(topCategory.second),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        Box(
            modifier = Modifier
                .padding(horizontal = 14.dp)
                .width(1.dp)
                .fillMaxHeight(0.75f)
                .align(Alignment.CenterVertically)
                .background(Color.White.copy(alpha = 0.15f)),
        )
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                "of total",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End,
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "$topPercent%",
                    color = Color.White,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "spending",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 12.sp,
                )
            }
        }
    }
}

// Card 3: weekly trend
@Composable
private fun WeeklyTrendContent(
    thisWeek: Double,
    lastWeek: Double,
    trendPercent: Int,
) {
    val SaviourColors = LocalSaviourColors.current
    val isDown = trendPercent <= 0
    val trendColor = if (isDown) Color(0xFF47D97A) else Color(0xFFF25757)
    val trendLabel = if (isDown) "↓ ${kotlin.math.abs(trendPercent)}% vs last week"
                     else "↑ $trendPercent% vs last week"

    Row(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Weekly Trend",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
            Column {
                Text(
                    "This week",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 12.sp,
                )
                Text(
                    CurrencyFormatter.string(BigDecimal.valueOf(thisWeek)),
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Box(
            modifier = Modifier
                .padding(horizontal = 14.dp)
                .width(1.dp)
                .fillMaxHeight(0.75f)
                .align(Alignment.CenterVertically)
                .background(Color.White.copy(alpha = 0.15f)),
        )
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                "Last week",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End,
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    CurrencyFormatter.string(BigDecimal.valueOf(lastWeek)),
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    trendLabel,
                    color = trendColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────

private fun startEpochFor(p: Period): Long {
    val today = LocalDate.now()
    val zone = ZoneId.systemDefault()
    fun atStart(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
    return when (p) {
        Period.Today -> atStart(today)
        Period.Week -> atStart(today.with(WeekFields.of(Locale.getDefault()).dayOfWeek(), 1))
        Period.Month -> atStart(today.withDayOfMonth(1))
        Period.AllTime -> 0L
    }
}
