package com.expensetracker.saviour.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.saviour.ui.theme.SaviourColors
import com.expensetracker.saviour.ui.theme.Spacing

/**
 * Full-screen voice recording overlay — Android port of iOS VoiceOverlayView.
 *
 * Visual layers (back to front):
 *   1. Near-black background (#0A0A0F)
 *   2. Three slowly drifting blurred orbs (gold / gold / orange) — give the
 *      screen a living, breathing feel while the user speaks.
 *   3. Centered transcript area — either three pulsing "Listening…" dots
 *      or the live transcript text in big gold type.
 *   4. Bottom controls — cancel (X), big pulsing mic (Stop), and send-up
 *      arrow that lights up when there's a transcript to submit.
 *
 * All loops use [rememberInfiniteTransition] with [RepeatMode.Reverse] to
 * mirror SwiftUI's `repeatForever(autoreverses: true)` exactly.
 */
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalAnimationApi
import com.expensetracker.saviour.ui.theme.Motion
import com.expensetracker.saviour.ui.theme.LocalSaviourColors

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun VoiceOverlay(
    scope: AnimatedVisibilityScope,
    transcript: String,
    onStop: () -> Unit,
    onCancel: () -> Unit,
) {
    val SaviourColors = LocalSaviourColors.current
    // Hardware back = cancel, just like the X button.
    BackHandler(onBack = onCancel)

    // Drift/pulse phases — durations match the iOS values exactly.
    val infinite = rememberInfiniteTransition(label = "voice-overlay")
    val phase1 by infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "orb1",
    )
    val phase2 by infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "orb2",
    )
    val phase3 by infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "orb3",
    )
    val pulse by infinite.animateFloat(
        initialValue = 1f, targetValue = 1.22f,
        animationSpec = infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0A0A0F))) {
        Orbs(phase1 = phase1, phase2 = phase2, phase3 = phase3)
        
        TranscriptArea(
            transcript = transcript,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = Spacing.gap6 - Spacing.xs)
                .then(scope.run {
                    Modifier.animateEnterExit(
                        enter = fadeIn(tween(Motion.durationMedium4, delayMillis = 100)) + 
                                scaleIn(initialScale = 0.92f, animationSpec = Motion.springSpatialDefault),
                        exit = fadeOut(tween(Motion.durationMedium2))
                    )
                }),
        )
        
        // Navigation bar height area — sliding in/out to match main nav swap
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(88.dp)
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)
                .then(scope.run {
                    Modifier.animateEnterExit(
                        enter = slideInVertically(animationSpec = Motion.springSpatialDefaultIO) { it } + fadeIn(),
                        exit = slideOutVertically(animationSpec = Motion.springSpatialDefaultIO) { it } + fadeOut()
                    )
                })
        ) {
            ControlsRow(
                transcript = transcript,
                pulse = pulse,
                onStop = onStop,
                onCancel = onCancel,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

// Remove the failed helper

// ---- Layers ----

@Composable
private fun Orbs(phase1: Float, phase2: Float, phase3: Float) {
    val SaviourColors = LocalSaviourColors.current
    // Each orb is a soft radial gradient — bright at the center, fading to fully
    // transparent at the rim. This gives the same look as SwiftUI's `.blur(radius:)`
    // on a filled Circle without depending on Modifier.blur (which is bounded to
    // the layer rect, only available on API 31+, and visibly clips into squares).
    val accent = SaviourColors.Accent
    val orange = Color(0xFFFA751A)

    // Orb 1 — large gold, drifts top-left → center-right.
    Box(
        modifier = Modifier
            .size(420.dp)
            .offset(x = (-160 + phase1 * 280).dp, y = (-340 + phase1 * 380).dp)
            .background(
                brush = Brush.radialGradient(
                    0f to accent.copy(alpha = 0.50f),
                    0.20f to accent.copy(alpha = 0.40f),
                    0.45f to accent.copy(alpha = 0.18f),
                    0.70f to accent.copy(alpha = 0.05f),
                    1f to Color.Transparent,
                ),
                shape = CircleShape,
            )
    )
    // Orb 2 — smaller gold accent, drifts center → top-right.
    Box(
        modifier = Modifier
            .size(280.dp)
            .offset(x = (-80 + phase2 * 240).dp, y = (-60 - phase2 * 240).dp)
            .background(
                brush = Brush.radialGradient(
                    0f to accent.copy(alpha = 0.34f),
                    0.30f to accent.copy(alpha = 0.22f),
                    0.65f to accent.copy(alpha = 0.06f),
                    1f to Color.Transparent,
                ),
                shape = CircleShape,
            )
    )
    // Orb 3 — orange, drifts bottom-right → top-left.
    Box(
        modifier = Modifier
            .size(380.dp)
            .offset(x = (120 - phase3 * 280).dp, y = (300 - phase3 * 440).dp)
            .background(
                brush = Brush.radialGradient(
                    0f to orange.copy(alpha = 0.45f),
                    0.20f to orange.copy(alpha = 0.34f),
                    0.50f to orange.copy(alpha = 0.14f),
                    0.75f to orange.copy(alpha = 0.04f),
                    1f to Color.Transparent,
                ),
                shape = CircleShape,
            )
    )
}

@Composable
private fun TranscriptArea(
    transcript: String,
    modifier: Modifier = Modifier,
) {
    val SaviourColors = LocalSaviourColors.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (transcript.isEmpty()) {
            ListeningDots()
            Spacer(Modifier.height(Spacing.xxl))
            Text(
                "Listening…",
                color = SaviourColors.Muted,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.5.sp,
            )
        } else {
            Text(
                transcript,
                color = SaviourColors.Accent,
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 48.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ListeningDots() {
    val SaviourColors = LocalSaviourColors.current
    val infinite = rememberInfiniteTransition(label = "dots")
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md - Spacing.xxs)) {  // 10dp gap
        repeat(3) { i ->
            // Staggered pulse — each dot starts 200ms later than the previous one.
            val scale by infinite.animateFloat(
                initialValue = 1f, targetValue = 1.22f,
                animationSpec = infiniteRepeatable(
                    animation = tween(650, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                    initialStartOffset = StartOffset(i * 200),
                ),
                label = "dot$i",
            )
            Box(
                modifier = Modifier
                    .size(Spacing.md - Spacing.xxs - Spacing.xxs)  // 8dp — visually balanced
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .clip(CircleShape)
                    .background(SaviourColors.Accent.copy(alpha = 0.45f)),
            )
        }
    }
}

@Composable
private fun ControlsRow(
    transcript: String,
    pulse: Float,
    onStop: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val SaviourColors = LocalSaviourColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Cancel
        CircleButton(
            background = Color.White.copy(alpha = 0.07f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
            size = 48.dp,
            onClick = onCancel,
        ) {
            Icon(
                Icons.Default.Close,
                contentDescription = "Cancel",
                tint = SaviourColors.TextSecondary,
                modifier = Modifier.size(Spacing.xl),
            )
        }

        // Mic (Stop)
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .clickable(onClick = onStop),
            contentAlignment = Alignment.Center,
        ) {
            // Outer pulsing ring
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .graphicsLayer { scaleX = pulse; scaleY = pulse }
                    .border(
                        width = 1.5.dp,
                        color = SaviourColors.Accent.copy(alpha = 0.28f),
                        shape = CircleShape,
                    ),
            )
            // Solid mic disc
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(SaviourColors.Accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Mic,
                    contentDescription = "Stop",
                    tint = Color.Black,
                    modifier = Modifier.size(Spacing.xxl + Spacing.xs),   // 28dp
                )
            }
        }

        // Send (only enabled when there's a transcript)
        val canSend = transcript.isNotEmpty()
        CircleButton(
            background = if (canSend) SaviourColors.Accent else Color.White.copy(alpha = 0.06f),
            border = if (canSend) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            size = 48.dp,
            onClick = { if (canSend) onStop() },
            enabled = canSend,
        ) {
            Icon(
                Icons.Default.ArrowUpward,
                contentDescription = "Send",
                tint = if (canSend) Color.Black else SaviourColors.Muted,
                modifier = Modifier.size(Spacing.xl),
            )
        }
    }
}

@Composable
private fun CircleButton(
    background: Color,
    border: BorderStroke?,
    size: androidx.compose.ui.unit.Dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val SaviourColors = LocalSaviourColors.current
    val base = Modifier
        .size(size)
        .clip(CircleShape)
        .background(background)
    val withBorder = if (border != null) base.border(border, CircleShape) else base
    Box(
        modifier = withBorder.clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}
