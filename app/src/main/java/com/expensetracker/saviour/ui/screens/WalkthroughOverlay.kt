package com.expensetracker.saviour.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.saviour.ui.theme.DMSansFamily
import com.expensetracker.saviour.ui.theme.LocalSaviourColors

// ── Spotlight types ────────────────────────────────────────────────────────────

private enum class SpotlightType { NONE, NAV_CIRCLE, CHAT_INPUT }

// ── Data ──────────────────────────────────────────────────────────────────────

private data class WalkthroughStep(
    val emoji: String,
    val title: String,
    val body: String,
    val spotlight: SpotlightType = SpotlightType.NONE,
    /** Horizontal fraction (0..1) of screen width; only used for NAV_CIRCLE. */
    val navXFraction: Float? = null,
    val secondaryCtaLabel: String? = null,
)

// ── Overlay ───────────────────────────────────────────────────────────────────

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun WalkthroughOverlay(onDismiss: () -> Unit) {
    val colors  = LocalSaviourColors.current
    val density = LocalDensity.current

    // System nav bar height.
    val sysNav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Nav pill is 72dp + 16dp padding = 88dp total; icon centre ≈ sysNav + 48dp.
    val navIconFromBottom = sysNav + 48.dp

    val steps = remember {
        listOf(
            // ── Step 1: Chat input ────────────────────────────────────────────
            WalkthroughStep(
                emoji     = "💬",
                title     = "Say it, Saviour logs it",
                body      = "Type 'zomato 450' or 'paid 200 for petrol'. No forms — just natural language.",
                spotlight = SpotlightType.CHAT_INPUT,
            ),
            // ── Step 2: Analytics nav ─────────────────────────────────────────
            WalkthroughStep(
                emoji        = "📊",
                title        = "Track your spending",
                body         = "Charts, budgets, and savings insights — tap Analytics to explore.",
                spotlight    = SpotlightType.NAV_CIRCLE,
                navXFraction = 0.5f,
            ),
            // ── Step 3: SMS auto-detect (no spotlight) ───────────────────────
            WalkthroughStep(
                emoji = "📩",
                title = "Enable SMS auto-detect",
                body  = "Saviour can read your bank SMSes and log expenses automatically.\n\nGo to Profile → toggle SMS on.",
            ),
        )
    }

    var stepIndex by remember { mutableIntStateOf(0) }
    val current = steps[stepIndex]
    val hasSpotlight = current.spotlight != SpotlightType.NONE

    // Bouncing arrow for spotlight steps.
    val bounce by rememberInfiniteTransition(label = "wt_bounce").animateFloat(
        initialValue  = 0f,
        targetValue   = 8f,
        animationSpec = infiniteRepeatable(
            animation  = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "wt_bounce_y",
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication        = null,
                onClick           = {},
            )
    ) {
        val sw = maxWidth

        // ── Scrim + spotlight cutout ──────────────────────────────────────────
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        ) {
            drawRect(Color.Black.copy(alpha = 0.78f))
            when (current.spotlight) {
                SpotlightType.NAV_CIRCLE -> {
                    drawCircle(
                        color     = Color.Transparent,
                        radius    = with(density) { 44.dp.toPx() },
                        center    = Offset(
                            x = size.width * (current.navXFraction ?: 0.5f),
                            y = size.height - with(density) { navIconFromBottom.toPx() },
                        ),
                        blendMode = BlendMode.Clear,
                    )
                }
                SpotlightType.CHAT_INPUT -> {
                    val inputH   = with(density) { 64.dp.toPx() }
                    val hPad     = with(density) { 16.dp.toPx() }
                    // Spotlight bottom aligns with the nav bar top (sysNav + 88dp).
                    val bottom   = size.height - with(density) { (sysNav + 88.dp).toPx() }
                    drawRoundRect(
                        color        = Color.Transparent,
                        topLeft      = Offset(hPad, bottom - inputH),
                        size         = Size(size.width - hPad * 2, inputH),
                        cornerRadius = CornerRadius(with(density) { 28.dp.toPx() }),
                        blendMode    = BlendMode.Clear,
                    )
                }
                SpotlightType.NONE -> { /* full scrim */ }
            }
        }

        // ── Bouncing arrow ────────────────────────────────────────────────────
        if (hasSpotlight) {
            val arrowXOffset = when (current.spotlight) {
                SpotlightType.NAV_CIRCLE -> sw * ((current.navXFraction ?: 0.5f) - 0.5f)
                else                     -> 0.dp
            }
            val arrowBottomPad = when (current.spotlight) {
                SpotlightType.CHAT_INPUT -> sysNav + 152.dp
                else                     -> 120.dp
            }
            Icon(
                imageVector        = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint               = Color.White.copy(alpha = 0.85f),
                modifier           = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = arrowBottomPad)
                    .offset(x = arrowXOffset)
                    .size(28.dp)
                    .graphicsLayer {
                        rotationZ    = 90f   // point downward
                        translationY = with(density) { bounce.dp.toPx() }
                    },
            )
        }

        // ── Step card ─────────────────────────────────────────────────────────
        val cardModifier = when (current.spotlight) {
            SpotlightType.CHAT_INPUT -> Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 20.dp, end = 20.dp, bottom = sysNav + 175.dp)
            SpotlightType.NAV_CIRCLE -> Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 100.dp)
            SpotlightType.NONE -> Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp)
        }

        AnimatedContent(
            targetState  = stepIndex,
            transitionSpec = {
                slideInHorizontally(tween(320)) { it / 3 } + fadeIn(tween(280)) togetherWith
                    slideOutHorizontally(tween(240)) { -it / 3 } + fadeOut(tween(200))
            },
            modifier = cardModifier,
            label    = "wt_step",
        ) { idx ->
            WalkthroughCard(
                step      = steps[idx],
                stepIndex = idx,
                total     = steps.size,
                isLast    = idx == steps.lastIndex,
                onNext    = { stepIndex++ },
                onBack    = { if (stepIndex > 0) stepIndex-- },
                onFinish  = onDismiss,
                onSkip    = onDismiss,
                onSecondaryCta = {},
            )
        }
    }
}

// ── Card ──────────────────────────────────────────────────────────────────────

@Composable
private fun WalkthroughCard(
    step           : WalkthroughStep,
    stepIndex      : Int,
    total          : Int,
    isLast         : Boolean,
    onNext         : () -> Unit,
    onBack         : () -> Unit,
    onFinish       : () -> Unit,
    onSkip         : () -> Unit,
    onSecondaryCta : () -> Unit,
) {
    val colors = LocalSaviourColors.current

    Surface(
        shape           = RoundedCornerShape(24.dp),
        color           = colors.PanelElevated,
        shadowElevation = 20.dp,
        tonalElevation  = 4.dp,
    ) {
        Column(
            modifier            = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ── Header: [back] emoji · dots · Skip ────────────────────────────
            Row(
                modifier              = Modifier.fillMaxWidth(),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (stepIndex > 0) {
                        IconButton(
                            onClick  = onBack,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint               = colors.TextSecondary,
                                modifier           = Modifier.size(18.dp),
                            )
                        }
                    }
                    Text(step.emoji, fontSize = 30.sp)
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                ) {
                    repeat(total) { i ->
                        val isActive = i == stepIndex
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(if (isActive) 22.dp else 8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isActive) colors.Accent else colors.Stroke)
                        )
                    }
                }

                TextButton(
                    onClick        = onSkip,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                ) {
                    Text(
                        "Skip",
                        color      = colors.TextSecondary,
                        fontSize   = 14.sp,
                        fontFamily = DMSansFamily,
                    )
                }
            }

            // ── Copy ─────────────────────────────────────────────────────────
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text       = step.title,
                    color      = colors.TextPrimary,
                    fontSize   = 21.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = DMSansFamily,
                    lineHeight = 27.sp,
                )
                Text(
                    text       = step.body,
                    color      = colors.TextSecondary,
                    fontSize   = 14.sp,
                    fontFamily = DMSansFamily,
                    lineHeight = 21.sp,
                )
            }

            // ── Primary CTA ───────────────────────────────────────────────────
            Button(
                onClick  = if (isLast) onFinish else onNext,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape    = RoundedCornerShape(14.dp),
                colors   = ButtonDefaults.buttonColors(
                    containerColor = colors.Accent,
                    contentColor   = Color.Black,
                ),
            ) {
                Text(
                    text       = if (isLast) "Let's go!" else "Next",
                    fontWeight = FontWeight.Bold,
                    fontFamily = DMSansFamily,
                    fontSize   = 15.sp,
                )
            }

            // ── Secondary CTA ─────────────────────────────────────────────────
            if (step.secondaryCtaLabel != null) {
                OutlinedButton(
                    onClick  = onSecondaryCta,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape    = RoundedCornerShape(14.dp),
                    border   = ButtonDefaults.outlinedButtonBorder,
                    colors   = ButtonDefaults.outlinedButtonColors(
                        contentColor = colors.Accent,
                    ),
                ) {
                    Text(
                        text       = step.secondaryCtaLabel,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = DMSansFamily,
                        fontSize   = 15.sp,
                    )
                }
            }
        }
    }
}
