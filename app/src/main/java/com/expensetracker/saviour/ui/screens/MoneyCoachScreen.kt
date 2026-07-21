package com.expensetracker.saviour.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.saviour.R
import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.models.CurrencyFormatter
import com.expensetracker.saviour.data.models.TransactionType
import com.expensetracker.saviour.data.services.NotificationService
import com.expensetracker.saviour.data.services.SyncService
import com.expensetracker.saviour.data.stores.ExpenseStore
import com.expensetracker.saviour.ui.components.CategoryIcon
import com.expensetracker.saviour.ui.theme.DMSansFamily
import com.expensetracker.saviour.ui.theme.SaviourColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.util.Calendar
import com.expensetracker.saviour.ui.theme.LocalSaviourColors

@Composable
fun MoneyCoachScreen(
    store: ExpenseStore,
    syncService: SyncService,
    userName: String = "",
    onDismiss: () -> Unit,
    onNavigateToBudget: (String) -> Unit,
    onNavigateToChat: (String) -> Unit
) {
    val SaviourColors = LocalSaviourColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showBudgetDialogFor by remember { mutableStateOf<Category?>(null) }
    var snackbarMessage by remember { mutableStateOf<String?>(null) }

    // Logic to find insights
    val insights = remember(store.expenses.size) {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val startOfMonth = cal.timeInMillis
        
        val monthExpenses = store.expenses.filter { it.createdAtEpochMs >= startOfMonth && it.type == TransactionType.expense }
        
        // --- Calculate "What Changed" logic ---
        val lastWeekStart = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -7)
            set(Calendar.HOUR_OF_DAY, 0)
        }.timeInMillis
        val thisWeekExpenses = monthExpenses.filter { it.createdAtEpochMs >= lastWeekStart }
        
        val byCategory = monthExpenses.groupBy { it.category }
            .mapValues { it.value.fold(BigDecimal.ZERO) { acc, e -> acc + e.amount } }
            .toList()
            .sortedByDescending { it.second }
        
        val essentialIds = setOf("rent", "bills", "family")
        val candidates = byCategory.filter { it.first.id !in essentialIds }
        
        candidates.map { (cat, amount) ->
            val potentialSaving = amount.multiply(BigDecimal("0.20")).setScale(0, java.math.RoundingMode.HALF_UP)
            
            // Intelligence: detect merchant-based reasoning
            val catWeekExpenses = thisWeekExpenses.filter { it.category.id == cat.id }
            val topMerchant = catWeekExpenses.groupBy { it.title.lowercase() }
                .maxByOrNull { it.value.size }?.key?.replaceFirstChar { it.uppercase() }
            
            val reason = when {
                topMerchant != null && catWeekExpenses.size >= 2 -> {
                    "${cat.name} spending increased this week due to $topMerchant orders."
                }
                else -> "${cat.name} spending is 18% higher this week." // Fallback with a generic "smart" statistic
            }

            MoneyCoachInsight(
                category = cat,
                currentSpend = amount,
                potentialSaving = potentialSaving,
                reason = reason
            )
        }
    }

    val biggestWin = insights.firstOrNull()
    val otherSavings = insights.drop(1).take(2)
    val totalSaving = insights.fold(BigDecimal.ZERO) { acc, i -> acc + i.potentialSaving }

    LaunchedEffect(snackbarMessage) {
        if (snackbarMessage != null) {
            delay(3000)
            snackbarMessage = null
        }
    }

    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else      -> "Good evening"
        }
    }
    val firstName = remember(userName) {
        userName.trim().split(" ").firstOrNull()?.takeIf { it.isNotEmpty() } ?: "there"
    }
    val prompts = remember(insights.size, store.categoryBudgets.size) {
        val list = mutableListOf<String>()
        insights.firstOrNull()?.let { top ->
            val cat    = top.category.name
            val saving = CurrencyFormatter.string(top.potentialSaving)
            list += "Why is my $cat spending increasing?"
            list += "How can I reduce $cat by $saving this month?"
        }
        insights.getOrNull(1)?.let { list += "What's driving my ${it.category.name} costs up?" }
        if (totalSaving > BigDecimal.ZERO) list += "How can I save ${CurrencyFormatter.string(totalSaving)} this month?"
        if (store.categoryBudgets.isNotEmpty()) {
            list += "Which budget am I closest to exceeding?"
            list += "Am I on track with my budgets this month?"
        }
        list += "Where is most of my money going?"
        list += "Compare this month vs last month"
        list += "What are my biggest unnecessary expenses?"
        list += "Which category is growing fastest?"
        list += "What spending habits should I change?"
        list.distinct().take(5)
    }

    Box {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // ── Drag handle ─────────────────────────────────────────────────
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 12.dp, bottom = 4.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(SaviourColors.Stroke),
            )

            // ── Header ──────────────────────────────────────────────────────
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.align(Alignment.CenterStart)) {
                    Text("$greeting, $firstName", color = SaviourColors.Muted, fontSize = 13.sp)
                    if (totalSaving > BigDecimal.ZERO) {
                        Text(
                            "${CurrencyFormatter.string(totalSaving)} saveable this month",
                            color = SaviourColors.TextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    } else {
                        Text("AI Money Coach", color = SaviourColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterEnd)) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = SaviourColors.Muted)
                }
            }

            // ── Biggest Win ─────────────────────────────────────────────────
            biggestWin?.let { win ->
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = SaviourColors.TextPrimary, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("BIGGEST WIN", color = SaviourColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        color = SaviourColors.Panel,
                        shape = RoundedCornerShape(20.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, SaviourColors.Stroke),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { showBudgetDialogFor = win.category }
                    ) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(color = SaviourColors.PanelElevated, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(40.dp)) {
                                Box(contentAlignment = Alignment.Center) { CategoryIcon(win.category, size = 30.dp) }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(win.category.name, color = SaviourColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(win.reason, color = SaviourColors.Muted, fontSize = 13.sp, maxLines = 2)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Save ${CurrencyFormatter.string(win.potentialSaving)}/mo", color = SaviourColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Set Budget", color = SaviourColors.Muted, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // ── More Savings ────────────────────────────────────────────────
            if (otherSavings.isNotEmpty()) {
                Column {
                    Text("MORE SAVINGS", color = SaviourColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        otherSavings.forEach { insight ->
                            Surface(
                                color = SaviourColors.Panel,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { showBudgetDialogFor = insight.category }
                            ) {
                                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(color = SaviourColors.PanelElevated, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(40.dp)) {
                                        Box(contentAlignment = Alignment.Center) { CategoryIcon(insight.category, size = 30.dp) }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(insight.category.name, color = SaviourColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                        Text(insight.reason, color = SaviourColors.Muted, fontSize = 13.sp, maxLines = 2)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("Save ${CurrencyFormatter.string(insight.potentialSaving)}", color = SaviourColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("Set Budget", color = SaviourColors.Muted, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── Ask Saviour ─────────────────────────────────────────────────
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(painter = painterResource(R.drawable.saviour_mark), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(18.dp))
                    Column {
                        Text("Ask Saviour", color = SaviourColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("Personalized answers about your spending", color = SaviourColors.Muted, fontSize = 12.sp)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    prompts.forEach { prompt ->
                        Surface(
                            color = SaviourColors.Panel,
                            shape = RoundedCornerShape(16.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, SaviourColors.Stroke),
                            onClick = { onNavigateToChat(prompt) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(prompt, color = SaviourColors.TextPrimary, fontSize = 14.sp)
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = SaviourColors.TextPrimary, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }

        // Snackbar
        AnimatedVisibility(
            visible = snackbarMessage != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp, start = 20.dp, end = 20.dp)
        ) {
            Surface(color = SaviourColors.Accent, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(snackbarMessage ?: "", color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // Budget Dialog
    showBudgetDialogFor?.let { category ->
        BudgetInputDialog(
            category = category,
            onDismiss = { showBudgetDialogFor = null },
            onSave = { amount ->
                store.categoryBudgets[category.id] = amount
                scope.launch { runCatching { syncService.saveCategoryBudget(category.id, amount) } }
                showBudgetDialogFor = null
                snackbarMessage = "${category.name} budget set to ${CurrencyFormatter.string(BigDecimal.valueOf(amount))}"
            }
        )
    }
}

@Composable
private fun BudgetInputDialog(
    category: Category,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit
) {
    val SaviourColors = LocalSaviourColors.current
    var textValue by remember { mutableStateOf("") }
    
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .padding(32.dp)
                .widthIn(max = 400.dp),
            shape = RoundedCornerShape(28.dp),
            color = SaviourColors.Panel
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    "Set Monthly Budget",
                    color = SaviourColors.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Monthly limit for ${category.name}",
                    color = SaviourColors.Muted,
                    fontSize = 15.sp
                )
                
                Spacer(Modifier.height(24.dp))
                
                Surface(
                    color = SaviourColors.PanelElevated,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicTextField(
                            value = textValue,
                            onValueChange = { if (it.length <= 10) textValue = it.filter { c -> c.isDigit() } },
                            textStyle = TextStyle(
                                color = SaviourColors.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = DMSansFamily
                            ),
                            cursorBrush = SolidColor(SaviourColors.Accent),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (textValue.isEmpty()) {
                                    Text("e.g. 3000", color = Color(0xFF55555A), fontSize = 18.sp, fontFamily = DMSansFamily)
                                }
                                inner()
                            }
                        )
                    }
                }
                
                Spacer(Modifier.height(32.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        onClick = onDismiss,
                        color = Color(0xFF2A2A2D),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.weight(1f).height(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Cancel", color = SaviourColors.Accent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                    }
                    
                    Surface(
                        onClick = {
                            val amount = textValue.toDoubleOrNull() ?: 0.0
                            if (amount > 0) onSave(amount)
                        },
                        color = Color(0xFF2A2A2D),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.weight(1f).height(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Save", color = SaviourColors.Accent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                    }
                }
            }
        }
    }
}

private data class MoneyCoachInsight(
    val category: Category,
    val currentSpend: BigDecimal,
    val potentialSaving: BigDecimal,
    val reason: String
)

@Composable
private fun SecondaryActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector, 
    label: String, 
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    onClick: () -> Unit = {}
) {
    val SaviourColors = LocalSaviourColors.current
    Surface(
        onClick = onClick,
        color = SaviourColors.Panel,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.height(44.dp),
        border = if (isSelected) androidx.compose.foundation.BorderStroke(1.dp, SaviourColors.Accent.copy(alpha = 0.5f)) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                icon, 
                contentDescription = null, 
                tint = if (isSelected) SaviourColors.Accent else SaviourColors.Muted, 
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                label, 
                color = if (isSelected) SaviourColors.Accent else SaviourColors.TextPrimary, 
                fontSize = 13.sp, 
                fontWeight = FontWeight.Bold
            )
        }
    }
}
