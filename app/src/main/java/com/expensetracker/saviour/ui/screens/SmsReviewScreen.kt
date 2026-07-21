package com.expensetracker.saviour.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.expensetracker.saviour.R
import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.sms.SmsExpenseDraft
import com.expensetracker.saviour.data.stores.CategoryColorStore
import com.expensetracker.saviour.ui.components.CategoryIcon
import com.expensetracker.saviour.ui.theme.DMMonoFamily
import com.expensetracker.saviour.ui.theme.DMSansFamily
import com.expensetracker.saviour.ui.theme.LocalSaviourColors
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.*

// ─────────────────────────────────────────────────────────────────────────────
// Scalloped bottom shape for the receipt card
// ─────────────────────────────────────────────────────────────────────────────

private class ScallopBottomShape(private val scallopRadius: Float) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height - scallopRadius)
            val count = (size.width / (scallopRadius * 2)).toInt().coerceAtLeast(1)
            val step = size.width / count
            for (i in count downTo 1) {
                val cx = i * step - step / 2f
                arcTo(
                    rect = Rect(
                        left   = cx - scallopRadius,
                        top    = size.height - scallopRadius * 2,
                        right  = cx + scallopRadius,
                        bottom = size.height,
                    ),
                    startAngleDegrees = 0f,
                    sweepAngleDegrees = 180f,
                    forceMoveTo       = false,
                )
            }
            lineTo(0f, size.height - scallopRadius)
            close()
        }
        return Outline.Generic(path)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Dashed divider
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun DashedDivider(
    modifier: Modifier = Modifier,
    color: Color = Color.White.copy(alpha = 0.15f),
    dashWidth: Dp = 8.dp,
    gapWidth: Dp = 4.dp,
    strokeWidth: Dp = 1.dp,
) {
    val dashPx   = with(LocalDensity.current) { dashWidth.toPx() }
    val gapPx    = with(LocalDensity.current) { gapWidth.toPx() }
    val strokePx = with(LocalDensity.current) { strokeWidth.toPx() }
    Canvas(modifier = modifier.fillMaxWidth().height(strokeWidth)) {
        val paint = Paint().apply {
            this.color       = color
            this.strokeWidth = strokePx
            pathEffect       = PathEffect.dashPathEffect(floatArrayOf(dashPx, gapPx))
        }
        drawContext.canvas.drawLine(
            p1    = Offset(0f, strokePx / 2),
            p2    = Offset(size.width, strokePx / 2),
            paint = paint,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Currency formatter
// ─────────────────────────────────────────────────────────────────────────────

private fun formatAmount(amount: BigDecimal): String {
    val fmt = NumberFormat.getNumberInstance(Locale("en", "IN"))
    fmt.maximumFractionDigits = 0
    fmt.minimumFractionDigits = 0
    return "₹${fmt.format(amount)}"
}

// ─────────────────────────────────────────────────────────────────────────────
// Main screen
// ─────────────────────────────────────────────────────────────────────────────

// ─────────────────────────────────────────────────────────────────────────────
// Success screen shown when all drafts have been reviewed
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun SmsReviewSuccessScreen(onDismiss: () -> Unit) {
    // Card animates in, but the background renders IMMEDIATELY on the first
    // frame so there is no flash of the underlying screen.
    var cardVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { cardVisible = true }

    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(R.raw.success_confetti)
    )

    // Theme-aware colors
    val themeColors  = LocalSaviourColors.current
    val isLight      = themeColors.Background.luminance() > 0.5f
    val screenBg     = themeColors.Background
    val cardBg       = if (isLight) Color(0xFF0D0D0F) else Color(0xFFF2F2F2)
    val cardText     = if (isLight) Color.White       else Color(0xFF0D0D0F)
    val mutedText    = if (isLight) Color.White.copy(alpha = 0.55f) else Color(0xFF666666)
    val buttonBorder = if (isLight) Color.White.copy(alpha = 0.35f) else Color(0xFF0D0D0F)

    val headerHeight  = 130.dp
    val lottieSize    = 100.dp
    val lottieOverlap = lottieSize / 2

    // Background — always visible, covers screen immediately (no flash)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBg)
            .systemBarsPadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Only the card fades + scales in
        AnimatedVisibility(
            visible = cardVisible,
            enter = fadeIn(tween(350, easing = FastOutSlowInEasing)) +
                    scaleIn(initialScale = 0.92f, animationSpec = tween(350, easing = FastOutSlowInEasing)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // ── Card body ──────────────────────────────────────────────
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                ) {
                    Column {
                        // Green grid header
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(headerHeight)
                                .background(Color(0xFFC8F0D8)),
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val gridColor = Color(0xFFADE4C0)
                                val step = 32.dp.toPx()
                                var x = 0f
                                while (x <= size.width) {
                                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1f)
                                    x += step
                                }
                                var y = 0f
                                while (y <= size.height) {
                                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1f)
                                    y += step
                                }
                            }
                        }

                        // Body — top padding leaves room for the overlapping circle
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(cardBg)
                                .padding(
                                    top   = lottieOverlap + 20.dp,
                                    bottom = 28.dp,
                                    start  = 24.dp,
                                    end    = 24.dp,
                                ),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "All caught up! New expenses will appear as they're detected.",
                                    fontFamily = DMSansFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 22.sp,
                                    color = cardText,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 30.sp,
                                )

                                Spacer(Modifier.height(28.dp))

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.5.dp, buttonBorder, RoundedCornerShape(10.dp))
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(onClick = onDismiss)
                                        .padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "Go to Home",
                                        fontFamily = DMSansFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 16.sp,
                                        color = cardText,
                                    )
                                }
                            }
                        }
                    }

                    // Lottie circle overlapping the green/white seam
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = headerHeight - lottieOverlap)
                            .size(lottieSize)
                            .clip(CircleShape)
                            .background(Color(0xFF3DC86A)),
                        contentAlignment = Alignment.Center,
                    ) {
                        // Oversize significantly so the animation fills the circle edge-to-edge;
                        // the CircleShape clip above contains any overflow.
                        LottieAnimation(
                            composition = composition,
                            iterations = LottieConstants.IterateForever,
                            modifier = Modifier.size(lottieSize * 3f),
                        )
                    }
                }

                // ── Scalloped receipt bottom edge ──────────────────────────
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp),
                ) {
                    val scallops = 14
                    val scW = size.width / scallops
                    val r   = scW / 2f
                    val path = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width, 0f)
                        lineTo(size.width, r)
                        for (i in scallops - 1 downTo 0) {
                            val cx = scW * i + r
                            arcTo(
                                rect = Rect(cx - r, 0f, cx + r, size.height),
                                startAngleDegrees = 0f,
                                sweepAngleDegrees = 180f,
                                forceMoveTo = false,
                            )
                        }
                        lineTo(0f, r)
                        close()
                    }
                    drawPath(path, cardBg)
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun SmsReviewScreen(
    drafts: List<SmsExpenseDraft>,
    onAccept: (SmsExpenseDraft) -> Unit,
    onSkip: (SmsExpenseDraft) -> Unit,
    onDismiss: () -> Unit,
    categoryColorStore: CategoryColorStore,
) {
    // hadDrafts is true when the screen opened with at least one draft.
    // It is initialized once and never changes — no LaunchedEffect needed.
    // showSuccess is derived synchronously: we had drafts, and now we have none.
    val hadDrafts = remember { drafts.isNotEmpty() }
    val showSuccess = hadDrafts && drafts.isEmpty()

    // Opened with 0 drafts (shouldn't normally happen) — dismiss immediately.
    if (!hadDrafts) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    // All drafts reviewed — show animated success screen and stop rendering review UI.
    if (showSuccess) {
        SmsReviewSuccessScreen(onDismiss = onDismiss)
        return
    }

    var currentIndex by remember(drafts.size) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    // Swipe (accept / skip)
    val swipeX = remember { Animatable(0f) }
    // Deck animation: 0→1 means top card shrinks into the back of the stack (used for both Next and Back)
    val deckProgress = remember { Animatable(0f) }
    var isTransitioning by remember { mutableStateOf(false) }
    // Set true before a Back animation so the previous card is placed behind the
    // current one immediately — prevents it from jumping in after the index change.
    var isGoingBack by remember { mutableStateOf(false) }
    // Ghost card: the card currently flying off screen after a swipe commit.
    // We call onAccept/onSkip immediately (so the deck shows the next card at once)
    // then keep showing exitingDraft in the top slot until swipeX finishes.
    var exitingDraft by remember { mutableStateOf<SmsExpenseDraft?>(null) }

    val swipeThreshold = 300f
    val hasMultiple    = drafts.size > 1
    val draft          = drafts[currentIndex.coerceIn(0, drafts.lastIndex)]

    val density  = LocalDensity.current
    // Each level behind the front card is shifted +20 dp downward and scaled 7 % smaller — prominent stack
    val stackYPx   = with(density) { 20.dp.toPx() }
    val stackScale = 0.07f
    // Card arcs UP by this amount at mid-transition before settling into the back of the stack
    val arcPx      = with(density) { 120.dp.toPx() }

    // ── Navigation ───────────────────────────────────────────────────────────

    fun navigateNext() {
        if (isTransitioning || currentIndex >= drafts.lastIndex) return
        isTransitioning = true
        scope.launch {
            // Animate top card going to the back of the stack
            deckProgress.animateTo(
                1f,
                tween(durationMillis = 620),
            )
            currentIndex++
            deckProgress.snapTo(0f)
            isTransitioning = false
        }
    }

    fun navigateBack() {
        if (isTransitioning || currentIndex <= 0) return
        isTransitioning = true
        // Place the previous card behind the current one BEFORE the animation starts,
        // so it rises naturally to the front rather than jumping in after index change.
        isGoingBack = true
        scope.launch {
            deckProgress.animateTo(1f, tween(durationMillis = 620))
            currentIndex--
            isGoingBack = false
            deckProgress.snapTo(0f)
            isTransitioning = false
        }
    }

    fun commitAccept(initialVelocity: Float = 3000f) {
        if (isTransitioning || exitingDraft != null) return
        val captured = draft
        exitingDraft = captured          // ghost keeps showing this card while it flies off
        onAccept(captured)               // immediately: deck recomposes with next card underneath
        scope.launch {
            swipeX.animateTo(
                targetValue     = 1200f,
                animationSpec   = spring(
                    stiffness    = Spring.StiffnessMedium,
                    dampingRatio = Spring.DampingRatioNoBouncy,
                ),
                initialVelocity = initialVelocity.coerceAtLeast(1500f),
            )
            exitingDraft = null // new card revealed at swipeX=1200f (off-screen) — invisible
            swipeX.snapTo(0f)  // then snap to centre — no flash
        }
    }

    fun commitSkip(initialVelocity: Float = -3000f) {
        if (isTransitioning || exitingDraft != null) return
        val captured = draft
        exitingDraft = captured
        onSkip(captured)
        scope.launch {
            swipeX.animateTo(
                targetValue     = -1200f,
                animationSpec   = spring(
                    stiffness    = Spring.StiffnessMedium,
                    dampingRatio = Spring.DampingRatioNoBouncy,
                ),
                initialVelocity = initialVelocity.coerceAtMost(-1500f),
            )
            exitingDraft = null
            swipeX.snapTo(0f)
        }
    }

    val canGoBack = hasMultiple && currentIndex > 0            && !isTransitioning
    val canGoNext = hasMultiple && currentIndex < drafts.lastIndex && !isTransitioning

    val colors = LocalSaviourColors.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.Background)
            .systemBarsPadding(),
    ) {
        // ── Close button ─────────────────────────────────────────────────────
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 4.dp, end = 4.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Close",
                tint = colors.TextPrimary,
            )
        }

        // ── Swipe hint + Card deck (grouped so hint sits 16 dp above the card) ──
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Swipe right to add as expense",
                    color = colors.TextPrimary,
                    fontFamily = DMSansFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                )
                Text(
                    text = ">>",
                    color = colors.TextPrimary,
                    fontFamily = DMSansFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
            }

        // ── Card deck ────────────────────────────────────────────────────────
        // ── Next: top card arcs UP then sinks into the back (phase-split so back cards
        //         only move forward in the second half, after the top card peaks).
        // ── Back: previous card rises from behind to front; current card pushes straight
        //         back (no arc) — the reverse motion.
        // Z-order flips at p=0.5 so the incoming card properly appears on top.

        val goingBack    = isGoingBack   // stable snapshot read at composition time
        // Z-order flips at p=0.5 for both directions.
        // For Next: top card is above the rising card until mid-point — safe because the arc
        //   lifts it high above the stack, so both cards are well-separated at the flip.
        // For Back: the current card gets a DOWNWARD arc so it is already below the rising
        //   previous card at p=0.5 — the flip is therefore invisible.
        val topCardOnTop by remember { derivedStateOf { deckProgress.value <= 0.5f } }

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            // swipeAbsP: 0 at rest, 1 when card is fully off screen (900 px).
            // Background cards read this inside graphicsLayer so they rise in real time
            // as the user drags — giving instant visual feedback without waiting for commit.
            // (graphicsLayer lambdas re-run on every frame automatically for Animatable reads.)

            // Third card (deepest).
            val thirdIdx = currentIndex + 2
            if (!goingBack && thirdIdx <= drafts.lastIndex) {
                Box(modifier = Modifier.graphicsLayer {
                    val p          = deckProgress.value.coerceIn(0f, 1f)
                    val halfP      = ((p - 0.5f) * 2f).coerceIn(0f, 1f)
                    val swipeAbsP  = (abs(swipeX.value) / 900f).coerceIn(0f, 1f)
                    // Rises with deck animation OR swipe, whichever is further along
                    val lvl        = minOf(2f - halfP, 2f - swipeAbsP)
                    scaleX       = 1f - stackScale * lvl
                    scaleY       = 1f - stackScale * lvl
                    translationY = stackYPx * lvl
                }) {
                    ReceiptCard(draft = drafts[thirdIdx], categoryColorStore = categoryColorStore)
                }
            }

            // Second card.
            val secondIdx = if (goingBack && currentIndex > 0) currentIndex - 1 else currentIndex + 1
            if (secondIdx in drafts.indices && secondIdx != currentIndex) {
                Box(modifier = Modifier
                    .zIndex(if (topCardOnTop) 0f else 2f)
                    .graphicsLayer {
                        val p         = deckProgress.value.coerceIn(0f, 1f)
                        val swipeAbsP = (abs(swipeX.value) / 900f).coerceIn(0f, 1f)
                        val deckLvl   = if (goingBack) {
                            1f - p
                        } else {
                            val halfP = ((p - 0.5f) * 2f).coerceIn(0f, 1f)
                            1f - halfP
                        }
                        // Card rises with deck animation OR swipe, whichever is further
                        val lvl = minOf(deckLvl, 1f - swipeAbsP)
                        scaleX       = 1f - stackScale * lvl
                        scaleY       = 1f - stackScale * lvl
                        translationY = stackYPx * lvl
                    }) {
                    ReceiptCard(draft = drafts[secondIdx], categoryColorStore = categoryColorStore)
                }
            }

            // Incoming card: shown ONLY during a swipe-exit (exitingDraft != null).
            // onAccept/onSkip fires immediately, so `draft` is already the NEXT card.
            // We render it rising from level 1 → 0 behind the ghost so it's always visible —
            // this fixes the "last card invisible" bug where secondIdx goes out of bounds
            // after the list shrinks.
            if (exitingDraft != null) {
                Box(modifier = Modifier
                    .zIndex(0.5f)
                    .graphicsLayer {
                        val swipeAbsP = (abs(swipeX.value) / 900f).coerceIn(0f, 1f)
                        val lvl = 1f - swipeAbsP
                        scaleX       = 1f - stackScale * lvl
                        scaleY       = 1f - stackScale * lvl
                        translationY = stackYPx * lvl
                    }
                ) {
                    ReceiptCard(draft = draft, categoryColorStore = categoryColorStore)
                }
            }

            // Top card (current).
            // Next: arcs UP then sinks to back (sine arc).
            // Back: pushes straight DOWN into the back (no arc) — the reverse motion.
            Box(
                modifier = Modifier
                    .zIndex(if (topCardOnTop) 1f else 0f)
                    .graphicsLayer {
                        val p  = deckProgress.value.coerceIn(0f, 1f)
                        scaleX = 1f - stackScale * p
                        scaleY = 1f - stackScale * p
                        translationY = if (goingBack) {
                            // Downward arc: card dips deeper than its final stack position at
                            // the midpoint, so it is already below the rising previous card
                            // when the Z-order flips at p=0.5 — swap is invisible.
                            stackYPx * p + arcPx * 0.5f * sin(p * PI).toFloat()
                        } else {
                            stackYPx * p - arcPx * sin(p * PI).toFloat()   // arc up then sink
                        }
                        translationX = swipeX.value
                        rotationZ    = swipeX.value / 40f
                        // Full opacity for first 50% of travel, then fade to 0 by 900 px.
                        alpha = (1f - ((abs(swipeX.value) - 450f) / 450f)).coerceIn(0f, 1f)
                    }
                    .pointerInput(draft.id) {
                        val velocityTracker = VelocityTracker()
                        detectHorizontalDragGestures(
                            onDragStart = {
                                velocityTracker.resetTracking()
                            },
                            onDragEnd = {
                                val velocity = velocityTracker.calculateVelocity().x
                                when {
                                    swipeX.value > swipeThreshold || velocity > 800f   -> commitAccept(velocity)
                                    swipeX.value < -swipeThreshold || velocity < -800f -> commitSkip(velocity)
                                    else -> scope.launch {
                                        swipeX.animateTo(
                                            targetValue     = 0f,
                                            animationSpec   = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness    = Spring.StiffnessMedium,
                                            ),
                                            initialVelocity = velocity,
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch { swipeX.animateTo(0f, spring()) }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                if (!isTransitioning && exitingDraft == null) {
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    scope.launch { swipeX.snapTo(swipeX.value + dragAmount) }
                                }
                            },
                        )
                    },
            ) {
                // Show the ghost (exiting) card while it flies off; otherwise the live draft
                ReceiptCard(draft = exitingDraft ?: draft, categoryColorStore = categoryColorStore)

                // ── ADD indicator (swipe right → green tick) ──────────────────
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 20.dp, top = 24.dp)
                        .graphicsLayer {
                            alpha     = (swipeX.value / swipeThreshold).coerceIn(0f, 1f)
                            rotationZ = -12f
                        }
                        .border(3.dp, Color(0xFF4CAF50), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color(0xFF4CAF50),
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "ADD",
                            color = Color(0xFF4CAF50),
                            fontFamily = DMSansFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            letterSpacing = 1.sp,
                        )
                    }
                }

                // ── SKIP indicator (swipe left → red cross) ───────────────────
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 20.dp, top = 24.dp)
                        .graphicsLayer {
                            alpha     = (-swipeX.value / swipeThreshold).coerceIn(0f, 1f)
                            rotationZ = 12f
                        }
                        .border(3.dp, Color(0xFFE53935), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = Color(0xFFE53935),
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "SKIP",
                            color = Color(0xFFE53935),
                            fontFamily = DMSansFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            letterSpacing = 1.sp,
                        )
                    }
                }
            }
        }
        } // end Column (hint + deck)

        // ── Page indicator ───────────────────────────────────────────────────
        Text(
            text = "${currentIndex + 1}/${drafts.size}",
            color = colors.TextPrimary,
            fontFamily = DMSansFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 80.dp),
        )

        // ── Back / Next buttons ──────────────────────────────────────────────
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick  = { navigateBack() },
                enabled  = canGoBack,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = if (canGoBack) colors.TextPrimary else colors.TextPrimary.copy(alpha = 0.3f),
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Back",
                    color = if (canGoBack) colors.TextPrimary else colors.TextPrimary.copy(alpha = 0.3f),
                    fontFamily = DMSansFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                )
            }

            TextButton(
                onClick  = { navigateNext() },
                enabled  = canGoNext,
            ) {
                Text(
                    text = "Next",
                    color = if (canGoNext) colors.TextPrimary else colors.TextPrimary.copy(alpha = 0.3f),
                    fontFamily = DMSansFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Next",
                    tint = if (canGoNext) colors.TextPrimary else colors.TextPrimary.copy(alpha = 0.3f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }

    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Receipt card
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun ReceiptCard(draft: SmsExpenseDraft, categoryColorStore: CategoryColorStore) {
    val scallopRadius = 18f
    val SaviourColors = LocalSaviourColors.current
    val isLight = SaviourColors.Background.luminance() > 0.5f
    val categoryColor = categoryColorStore.color(draft.category, SaviourColors)
    // In dark theme the card body flips to white; in light theme it stays dark
    val cardBodyBg    = if (isLight) Color(0xFF0D0D0F) else Color(0xFFF2F2F2)
    val cardBodyText  = if (isLight) Color.White       else Color(0xFF0D0D0F)
    val cardBodyMuted = if (isLight) Color.White.copy(alpha = 0.45f) else Color(0xFF0D0D0F).copy(alpha = 0.45f)
    val iconCircleBg  = if (isLight) Color(0xFF2A2A2D) else Color(0xFFDEDEDE)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 20.dp,
                shape = RoundedCornerShape(20.dp),
                ambientColor = Color.Black.copy(alpha = 0.25f),
                spotColor = Color.Black.copy(alpha = 0.35f),
            )
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .clip(ScallopBottomShape(scallopRadius))
            .background(cardBodyBg),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            CardHeader(category = draft.category, headerColor = categoryColor)

            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ReceiptField(label = "Date",     value = draft.dateLabel,       textColor = cardBodyText, mutedColor = cardBodyMuted)
                    ReceiptField(label = "Expense",  value = draft.title,           textColor = cardBodyText, mutedColor = cardBodyMuted)
                    ReceiptField(label = "Category", value = draft.category.name,   textColor = cardBodyText, mutedColor = cardBodyMuted)
                    DashedDivider(color = cardBodyMuted)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Amount",
                            color = cardBodyMuted,
                            fontFamily = DMSansFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            letterSpacing = 0.5.sp,
                        )
                        Text(
                            text = formatAmount(draft.amount),
                            color = cardBodyText,
                            fontFamily = DMMonoFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 36.sp,
                        )
                    }
                }

                // Category icon — floats at the top-right of the body section
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 20.dp)
                        .offset(y = (-28).dp)
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(iconCircleBg),
                    contentAlignment = Alignment.Center,
                ) {
                    CategoryIcon(category = draft.category, size = 36.dp)
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Card header — expense illustration PNG
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun CardHeader(category: Category, headerColor: Color) {
    // Derive a slightly darker shade for the grid lines
    val gridColor = headerColor.copy(
        red   = (headerColor.red   * 0.88f).coerceIn(0f, 1f),
        green = (headerColor.green * 0.88f).coerceIn(0f, 1f),
        blue  = (headerColor.blue  * 0.88f).coerceIn(0f, 1f),
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .background(headerColor),
        contentAlignment = Alignment.Center,
    ) {
        // Grid background
        Canvas(modifier = Modifier.fillMaxSize()) {
            val gridStep  = 26.dp.toPx()
            var gx = 0f
            while (gx <= size.width) {
                drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                gx += gridStep
            }
            var gy = 0f
            while (gy <= size.height) {
                drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                gy += gridStep
            }
        }
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(
                id = com.expensetracker.saviour.R.drawable.sms_expense_illustration,
            ),
            contentDescription = null,
            modifier = Modifier
                .height(160.dp)
                .wrapContentWidth(),
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Label + value receipt field
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun ReceiptField(
    label: String,
    value: String,
    textColor: Color = Color.White,
    mutedColor: Color = Color.White.copy(alpha = 0.45f),
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            color = mutedColor,
            fontFamily = DMSansFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            letterSpacing = 0.5.sp,
        )
        Text(
            text = value,
            color = textColor,
            fontFamily = DMMonoFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 22.sp,
        )
    }
}

