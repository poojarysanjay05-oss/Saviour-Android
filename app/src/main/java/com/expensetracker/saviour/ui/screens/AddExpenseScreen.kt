package com.expensetracker.saviour.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.*
import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.models.Expense
import com.expensetracker.saviour.data.models.TransactionType
import com.expensetracker.saviour.data.sms.SmsParser
import com.expensetracker.saviour.data.stores.CategoryStore
import com.expensetracker.saviour.data.stores.ExpenseStore
import com.expensetracker.saviour.ui.components.CategoryIcon
import com.expensetracker.saviour.ui.components.SaviourBottomSheet
import com.expensetracker.saviour.ui.theme.DMMonoFamily
import com.expensetracker.saviour.ui.theme.DMSansFamily
import com.expensetracker.saviour.ui.theme.SaviourColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import com.expensetracker.saviour.ui.theme.LocalSaviourColors

// ─── Receipt preview card ───────────────────────────────────────────────────

/**
 * White receipt card with rounded top corners and a zigzag (torn-edge) bottom.
 * Updates live as the user fills in title, amount, category, and date.
 */
@Composable
internal fun ReceiptPreviewCard(
    title: String,
    amount: String,
    category: Category,
    dateStr: String,
    modifier: Modifier = Modifier,
) {
    val SaviourColors = LocalSaviourColors.current
    // Animatable lets us control the exact start time.
    // The delay(200) ensures the bottom sheet has finished sliding in before
    // the receipt starts rolling — without it the sheet pre-composes the content
    // while off-screen and LaunchedEffect fires before the user ever sees it.
    val rollAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(200)
        rollAnim.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness    = Spring.StiffnessVeryLow,
            ),
        )
    }

    val zigH    = 10.dp
    val zigW    = 16.dp
    val cornerR = 16.dp

    val progress = rollAnim.value

    // Outer wrapper: clips the card so it appears to feed out from under the strip.
    // clipToBounds() is layout-neutral — sheet size is fixed from the start.
    Box(modifier = modifier.fillMaxWidth().clipToBounds()) {

    Box(
        modifier = Modifier
            .fillMaxWidth()
            // translationY is render-only (no layout impact) so the sheet never resizes.
            // Card starts fully above its position (off-screen upward) and slides down.
            .graphicsLayer {
                translationY    = -(size.height * (1f - progress))
                shadowElevation = progress * 20f
            }
            .drawBehind {
                val zh = zigH.toPx()
                val zw = zigW.toPx()
                val cr = cornerR.toPx()
                val cardH = (size.height - zh).coerceAtLeast(0f)

                val path = Path().apply {
                    // Top-left → top-right via rounded corners
                    moveTo(cr, 0f)
                    lineTo(size.width - cr, 0f)
                    arcTo(
                        rect = Rect(size.width - cr * 2, 0f, size.width, cr * 2),
                        startAngleDegrees = 270f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false,
                    )
                    // Right side
                    lineTo(size.width, cardH)
                    // Zigzag bottom — fit teeth exactly so both ends align flush
                    val numTeeth = (size.width / zw).toInt().coerceAtLeast(1)
                    val halfStep = size.width / (numTeeth * 2)
                    var x = size.width
                    repeat(numTeeth * 2) { i ->
                        x -= halfStep
                        lineTo(x, if (i % 2 == 0) cardH + zh else cardH)
                    }
                    // Left side
                    lineTo(0f, cardH)
                    lineTo(0f, cr)
                    arcTo(
                        rect = Rect(0f, 0f, cr * 2, cr * 2),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false,
                    )
                    close()
                }
                // Metallic diagonal sheen: dark-silver → bright-white → silver
                val gradient = Brush.linearGradient(
                    colorStops = arrayOf(
                        0.00f to Color(0xFFB8B8B8),
                        0.35f to Color(0xFFFFFFFF),
                        0.60f to Color(0xFFF0F0F0),
                        1.00f to Color(0xFFC8C8C8),
                    ),
                    start = Offset(0f, 0f),
                    end   = Offset(size.width, size.height),
                )
                drawPath(path, brush = gradient)

                // Paper texture: horizontal fiber lines + cross-grain, clipped to receipt shape
                withTransform({
                    clipPath(path)
                }) {
                    val fiberColor = Color(0xFF7A5C3A)   // warm sepia — reads as paper grain
                    val lineGap    = 2.5.dp.toPx()
                    var y = 0f
                    while (y < size.height) {
                        drawLine(
                            color       = fiberColor.copy(alpha = 0.11f),
                            start       = Offset(0f, y),
                            end         = Offset(size.width, y),
                            strokeWidth = 0.7f,
                        )
                        y += lineGap
                    }
                    // Cross-grain (vertical), wider spacing, half alpha
                    val grainGap = 6.dp.toPx()
                    var gx = 0f
                    while (gx < size.width) {
                        drawLine(
                            color       = fiberColor.copy(alpha = 0.055f),
                            start       = Offset(gx, 0f),
                            end         = Offset(gx, size.height),
                            strokeWidth = 0.7f,
                        )
                        gx += grainGap
                    }
                }
            }
            .padding(bottom = zigH + 4.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 36.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Icon + category name on one row, monospace + wide letter-spacing
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                CategoryIcon(category, size = 34.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = category.name.uppercase(),
                    color = Color(0xFF1C1C1E),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 4.sp,
                    fontFamily = DMSansFamily,
                )
            }

            Spacer(Modifier.height(6.dp))

            // Date
            Text(
                text = dateStr,
                color = Color(0xFF3C3C3E),
                fontSize = 12.sp,
                letterSpacing = 2.sp,
                fontFamily = DMSansFamily,
            )

            Spacer(Modifier.height(20.dp))

            // Top "header" row: equal dashed lines on each side of the "Expense" label
            // This guarantees the label is perfectly centred on the stroke.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Canvas(modifier = Modifier.weight(1f).height(1.dp)) {
                    drawLine(
                        color       = Color(0xFF2C2C2E),
                        start       = Offset(0f, size.height / 2),
                        end         = Offset(size.width, size.height / 2),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect  = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f),
                    )
                }
                Text(
                    text          = "Expense",
                    modifier      = Modifier.padding(horizontal = 8.dp),
                    color         = Color(0xFF3C3C3E),
                    fontSize      = 11.sp,
                    letterSpacing = 1.sp,
                    fontFamily    = DMSansFamily,
                )
                Canvas(modifier = Modifier.weight(1f).height(1.dp)) {
                    drawLine(
                        color       = Color(0xFF2C2C2E),
                        start       = Offset(0f, size.height / 2),
                        end         = Offset(size.width, size.height / 2),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect  = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f),
                    )
                }
            }

            // 3-sided dashed box (left + bottom + right only; top line is the Row above)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawIntoCanvas { canvas ->
                            val paint = Paint().apply {
                                style       = PaintingStyle.Stroke
                                strokeWidth = 1.2.dp.toPx()
                                color       = Color(0xFF2C2C2E)
                                pathEffect  = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                            }
                            val r = 8.dp.toPx()
                            // Open path: left side → bottom-left corner → bottom →
                            //            bottom-right corner → right side  (no top)
                            val path = Path().apply {
                                moveTo(0f, 0f)
                                lineTo(0f, size.height - r)
                                arcTo(
                                    rect = Rect(0f, size.height - 2 * r, 2 * r, size.height),
                                    startAngleDegrees = 180f, sweepAngleDegrees = -90f,
                                    forceMoveTo = false,
                                )
                                lineTo(size.width - r, size.height)
                                arcTo(
                                    rect = Rect(size.width - 2 * r, size.height - 2 * r, size.width, size.height),
                                    startAngleDegrees = 90f, sweepAngleDegrees = -90f,
                                    forceMoveTo = false,
                                )
                                lineTo(size.width, 0f)
                            }
                            canvas.drawPath(path, paint)
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 16.dp),
            ) {
                Text(
                    text          = title.ifBlank { "—" },
                    color         = Color(0xFF1C1C1E),
                    fontSize      = 20.sp,
                    fontWeight    = FontWeight.Bold,
                    letterSpacing = 2.sp,
                    fontFamily    = DMSansFamily,
                    textAlign     = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(16.dp))
            ReceiptDash()
            Spacer(Modifier.height(14.dp))

            // Amount row — large monospace amount
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Amount",
                    color = Color(0xFF8E8E93),
                    fontSize = 14.sp,
                    letterSpacing = 1.sp,
                    fontFamily = DMSansFamily,
                )
                Text(
                    text = if (amount.isNotBlank()) "₹$amount" else "₹—",
                    color = Color(0xFF1C1C1E),
                    fontSize = 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                    fontFamily = DMMonoFamily,
                )
            }

            Spacer(Modifier.height(14.dp))
            ReceiptDash()
        }
    }   // inner Box (animated receipt)

    // Printer strip — always visible, sits on top of the card, acts as the machine slot
    PrinterStrip(modifier = Modifier.align(Alignment.TopCenter))

    }   // outer Box
}

@Composable
private fun PrinterStrip(modifier: Modifier = Modifier) {
    val SaviourColors = LocalSaviourColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(16.dp)
            .shadow(elevation = 8.dp, shape = RoundedCornerShape(8.dp))
            .background(
                brush = Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0.00f to SaviourColors.Background,
                        0.35f to SaviourColors.Background.copy(alpha = 0.85f),
                        0.50f to SaviourColors.Background.copy(alpha = 0.70f),
                        0.65f to SaviourColors.Background.copy(alpha = 0.85f),
                        1.00f to SaviourColors.Background,
                    ),
                ),
                shape = RoundedCornerShape(8.dp),
            )
    )
}

@Composable
internal fun ReceiptDash(modifier: Modifier = Modifier) {
    val SaviourColors = LocalSaviourColors.current
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp),
    ) {
        val dashPx = 6.dp.toPx()
        val gapPx  = 4.dp.toPx()
        var x = 0f
        while (x < size.width) {
            drawLine(
                color = Color(0xFFD1D1D6),
                start = Offset(x, 0f),
                end   = Offset((x + dashPx).coerceAtMost(size.width), 0f),
                strokeWidth = 1.5f,
            )
            x += dashPx + gapPx
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExpenseScreen(
    store: ExpenseStore,
    categoryStore: CategoryStore,
    onBack: () -> Unit = {},
    isPro: Boolean = false,
    onShowSubscription: () -> Unit = {},
    initialAmount: String = "",
    initialTitle: String = "",
    initialCategory: Category? = null,
) {
    val SaviourColors = LocalSaviourColors.current
    val context = LocalContext.current
    // True when this sheet was opened from an SMS suggestion notification.
    // Used to teach the merchant→category mapping if the user changes the category.
    val isSmsSource = initialCategory != null

    var amount by rememberSaveable { mutableStateOf(initialAmount) }
    var title  by rememberSaveable { mutableStateOf(initialTitle) }
    var selectedCategory by remember { mutableStateOf(initialCategory ?: Category.food) }
    var suggestedCategory by remember { mutableStateOf<Category?>(null) }
    
    var selectedDate by remember { mutableStateOf(Date()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showAddCategory by remember { mutableStateOf(false) }
    val dateStr = remember(selectedDate) { 
        SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(selectedDate) 
    }

    if (showAddCategory) {
        SaviourBottomSheet(onDismiss = { showAddCategory = false }) {
            AddCategorySheet(
                categoryStore = categoryStore,
                onDismiss = { showAddCategory = false }
            )
        }
    }

    // Heuristic for suggesting categories based on title
    LaunchedEffect(title) {
        val lowerTitle = title.lowercase().trim()
        if (lowerTitle.isEmpty()) {
            suggestedCategory = null
            return@LaunchedEffect
        }

        val suggestedId = when {
            lowerTitle.contains("uber") || lowerTitle.contains("ola") || lowerTitle.contains("rapido") || lowerTitle.contains("metro") || lowerTitle.contains("fuel") -> "transport"
            lowerTitle.contains("zomato") || lowerTitle.contains("swiggy") || lowerTitle.contains("starbucks") || lowerTitle.contains("coffee") || lowerTitle.contains("tea") || lowerTitle.contains("chai") -> "food"
            lowerTitle.contains("amazon") || lowerTitle.contains("flipkart") || lowerTitle.contains("myntra") || lowerTitle.contains("zara") || lowerTitle.contains("hm") -> "shopping"
            lowerTitle.contains("blinkit") || lowerTitle.contains("zepto") || lowerTitle.contains("instamart") || lowerTitle.contains("market") || lowerTitle.contains("milk") -> "groceries"
            lowerTitle.contains("netflix") || lowerTitle.contains("hotstar") || lowerTitle.contains("cinema") || lowerTitle.contains("movie") || lowerTitle.contains("game") -> "entertainment"
            lowerTitle.contains("recharge") || lowerTitle.contains("electricity") || lowerTitle.contains("water") || lowerTitle.contains("wifi") || lowerTitle.contains("internet") -> "bills"
            lowerTitle.contains("doctor") || lowerTitle.contains("pharmacy") || lowerTitle.contains("medicine") || lowerTitle.contains("hospital") -> "health"
            lowerTitle.contains("rent") -> "rent"
            else -> null
        }

        if (suggestedId != null) {
            val cat = (Category.allBuiltIn + categoryStore.customCategories).firstOrNull { it.id == suggestedId }
            if (cat != null) {
                suggestedCategory = cat
            }
        } else {
            suggestedCategory = null
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.time
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let {
                        selectedDate = Date(it)
                    }
                    showDatePicker = false
                }) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SaviourColors.Background)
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
                .background(Color(0xFF48484A)),
        )

        // Header: title + close button
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Add Expense",
                color = SaviourColors.TextPrimary,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
            )
            IconButton(onClick = onBack) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = SaviourColors.TextSecondary)
            }
        }

        Spacer(Modifier.height(16.dp))

        // Receipt-style live preview card
        ReceiptPreviewCard(
            title = title,
            amount = amount,
            category = selectedCategory,
            dateStr = dateStr,
        )

        Spacer(Modifier.height(16.dp))

        // Date pill row
        Row(verticalAlignment = Alignment.CenterVertically) {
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
        }

        Spacer(Modifier.height(16.dp))

        // Large title input
        BasicTextField(
            value = title,
            onValueChange = { title = it },
            textStyle = TextStyle(
                color = SaviourColors.TextPrimary,
                fontSize = 28.sp,
                fontWeight = FontWeight.W900,
                fontFamily = DMSansFamily
            ),
            cursorBrush = SolidColor(SaviourColors.Accent),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                if (title.isEmpty()) {
                    Text("What did you spend on?", color = SaviourColors.Muted, fontSize = 28.sp, fontWeight = FontWeight.W900, fontFamily = DMSansFamily)
                }
                inner()
            }
        )

        Spacer(Modifier.height(8.dp))

        // Large amount input
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("₹", color = if (amount.isEmpty()) SaviourColors.Muted else SaviourColors.TextPrimary, fontSize = 32.sp, fontWeight = FontWeight.W900, fontFamily = DMSansFamily)
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = amount,
                onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' } },
                textStyle = TextStyle(
                    color = if (amount.isEmpty()) SaviourColors.Muted else SaviourColors.TextPrimary,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.W900,
                    fontFamily = DMSansFamily
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                cursorBrush = SolidColor(SaviourColors.Accent),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    if (amount.isEmpty()) {
                        Text("0", color = SaviourColors.Muted, fontSize = 32.sp, fontWeight = FontWeight.Bold, fontFamily = DMSansFamily)
                    }
                    inner()
                }
            )
        }

        Spacer(Modifier.height(20.dp))

        // Category horizontal row — selected/suggested category always first so it's visible.
        val categories = remember(suggestedCategory, selectedCategory, categoryStore.customCategories) {
            val all = (Category.allBuiltIn + categoryStore.customCategories)
            val anchor = suggestedCategory ?: selectedCategory
            listOf(anchor) + all.filter { it.id != anchor.id }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { cat ->
                val isSelected = cat.id == selectedCategory.id
                val isSuggestedThisCat = cat.id == suggestedCategory?.id

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isSelected && !isSuggestedThisCat) SaviourColors.Accent else SaviourColors.Panel,
                    border = if (isSuggestedThisCat) BorderStroke(1.dp, SaviourColors.Accent.copy(alpha = 0.5f)) else null,
                    onClick = {
                        selectedCategory = cat
                        // We don't clear suggestedCategory on click now,
                        // so it stays at the front even if deselected
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isSuggestedThisCat) {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = SaviourColors.Accent,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        CategoryIcon(cat, size = 26.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            cat.name,
                            color = if (isSelected && !isSuggestedThisCat) Color.Black else SaviourColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (isSelected && !isSuggestedThisCat) {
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

        Spacer(Modifier.height(24.dp))

        // Bottom Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Delete/Trash button
            Surface(
                modifier = Modifier.size(56.dp),
                shape = RoundedCornerShape(20.dp),
                color = SaviourColors.Panel,
                onClick = { 
                    amount = ""
                    title = ""
                    selectedDate = Date()
                }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Delete, contentDescription = "Clear", tint = SaviourColors.Muted)
                }
            }

            // Save/Confirm button
            Surface(
                modifier = Modifier
                    .width(72.dp)
                    .height(56.dp),
                shape = RoundedCornerShape(20.dp),
                color = if (amount.isNotEmpty()) SaviourColors.Accent else SaviourColors.Panel,
                onClick = {
                    val amt = amount.toBigDecimalOrNull() ?: return@Surface
                    if (amt.signum() <= 0) return@Surface
                    val expense = Expense(
                        id = UUID.randomUUID().toString(),
                        title = title.ifBlank { selectedCategory.name },
                        amount = amt,
                        category = selectedCategory,
                        createdAtEpochMs = selectedDate.time,
                        type = TransactionType.expense,
                    )
                    val monthlyCount = store.expenses.count { it.type == TransactionType.expense }
                    if (!isPro && monthlyCount >= 50) {
                        onShowSubscription()
                        return@Surface
                    }
                    store.addExpense(expense)

                    // Merchant learning: if this was an SMS suggestion and the user
                    // picked a different category, remember merchant → chosen category
                    // so future SMS from this merchant are categorized correctly.
                    if (isSmsSource &&
                        initialTitle.isNotBlank() &&
                        selectedCategory.id != (initialCategory?.id ?: "")
                    ) {
                        SmsParser(context).teach(
                            merchant = initialTitle,
                            category = selectedCategory,
                        )
                    }

                    amount = ""; title = ""
                    selectedDate = Date()
                    onBack()
                }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = "Save",
                        tint = if (amount.isNotEmpty()) Color.Black else SaviourColors.Muted
                    )
                }
            }
        }
    }
}
