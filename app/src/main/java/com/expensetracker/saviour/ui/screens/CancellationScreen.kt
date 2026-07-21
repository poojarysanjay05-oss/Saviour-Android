package com.expensetracker.saviour.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import com.expensetracker.saviour.R
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.saviour.data.models.CurrencyFormatter
import com.expensetracker.saviour.ui.theme.PTSerifFamily
import com.expensetracker.saviour.ui.theme.SaviourColors
import java.math.BigDecimal
import com.expensetracker.saviour.ui.theme.LocalSaviourColors

// ── Colour aliases ────────────────────────────────────────────────────────────

private val CancelGold       = Color(0xFFE6C763)
private val CancelGoldDim    = Color(0xFF9E8038)
private val CancelBg         = Color(0xFF0C0C0F)
private val CancelDarkGold   = Color(0xFF4A3500)

// ── Data ──────────────────────────────────────────────────────────────────────

data class CancellationStats(
    /** Sum of all expense amounts in the last 30 days. */
    val totalTracked: BigDecimal,
    /** Number of expense transactions in the last 30 days. */
    val transactionCount: Int,
    /** Potential monthly savings identified by SavingsCoachEngine. */
    val savingsAmount: BigDecimal,
    /** Number of categories with a budget set. */
    val budgetCount: Int,
    /** Number of spending patterns / savings opportunities detected. */
    val aiInsightCount: Int,
)

// ── Screen ────────────────────────────────────────────────────────────────────

/**
 * "Before You Go" cancellation retention screen.
 *
 * Designed to be shown as a bottom sheet before redirecting to Play Store
 * subscription management. Highlights personalised value to reduce cancellations
 * without using dark patterns.
 *
 * @param stats           Personalised usage data to display.
 * @param onKeep          User taps "Keep Saviour Plus" — dismiss the sheet.
 * @param onContinueCancel User confirms cancellation — open Play Store.
 * @param onClose         X button / drag-to-dismiss.
 */
@Composable
fun CancellationScreen(
    stats: CancellationStats,
    onKeep: () -> Unit,
    onContinueCancel: () -> Unit,
    onClose: () -> Unit,
) {
    val SaviourColors = LocalSaviourColors.current
    // Pulse animation on the hero icon
    val pulse = rememberInfiniteTransition(label = "icon_pulse")
    val iconScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue  = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scale",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CancelBg)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Drag handle
        Box(
            modifier = Modifier
                .padding(top = 12.dp)
                .size(width = 36.dp, height = 4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0xFF48484A)),
        )

        // Close button row
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, end = 8.dp),
        ) {
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.CenterEnd)) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = SaviourColors.TextSecondary)
            }
        }

        // ── Hero ──────────────────────────────────────────────────────────────

        Image(
            painter = painterResource(R.drawable.saviour_mark),
            contentDescription = null,
            modifier = Modifier
                .size(72.dp)
                .scale(iconScale),
        )

        Spacer(Modifier.height(12.dp))

        Text(
            text = "Before You Go",
            fontFamily = PTSerifFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            color = SaviourColors.TextPrimary,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = "Here's what Saviour has done\nfor you in the last 30 days.",
            fontSize = 15.sp,
            fontWeight = FontWeight.Normal,
            color = SaviourColors.TextSecondary,
            textAlign = TextAlign.Center,
            lineHeight = 22.sp,
            modifier = Modifier.padding(horizontal = 40.dp),
        )

        Spacer(Modifier.height(28.dp))

        // ── Value recap tiles ─────────────────────────────────────────────────

        val tiles = buildList {
            if (stats.totalTracked > BigDecimal.ZERO) {
                add(StatTile("💸", CurrencyFormatter.string(stats.totalTracked), "tracked this month"))
            }
            if (stats.transactionCount > 0) {
                add(StatTile("📋", "${stats.transactionCount}", "transactions logged"))
            }
            if (stats.savingsAmount > BigDecimal.ZERO) {
                add(StatTile("💰", "${CurrencyFormatter.string(stats.savingsAmount)}/mo", "in potential savings"))
            }
            if (stats.budgetCount > 0) {
                add(StatTile("🎯", "${stats.budgetCount}", if (stats.budgetCount == 1) "budget managed" else "budgets managed"))
            }
            if (stats.aiInsightCount > 0) {
                add(StatTile("🤖", "${stats.aiInsightCount}", if (stats.aiInsightCount == 1) "AI insight generated" else "AI insights generated"))
            }
        }.take(4)

        // 2-column grid
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            tiles.chunked(2).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    row.forEach { tile ->
                        StatTileCard(tile = tile, modifier = Modifier.weight(1f))
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        // ── Supportive message ────────────────────────────────────────────────

        Text(
            text = "Your spending insights, budgets, and AI\nrecommendations are ready whenever you need them.",
            fontSize = 14.sp,
            color = SaviourColors.Muted,
            textAlign = TextAlign.Center,
            lineHeight = 21.sp,
            modifier = Modifier.padding(horizontal = 32.dp),
        )

        Spacer(Modifier.height(28.dp))

        // ── CTAs ──────────────────────────────────────────────────────────────

        // Primary: Keep Saviour Plus (gold, full-width)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .height(56.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFFE6C763),
                            Color(0xFFF2D67D),
                            Color(0xFFD8BD65),
                        )
                    )
                )
                .border(1.dp, Color.Black, RoundedCornerShape(28.dp))
                .clickable { onKeep() },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Keep Saviour Plus",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = Color.Black,
            )
        }

        Spacer(Modifier.height(12.dp))

        // Secondary: Continue Cancellation (plain text)
        TextButton(onClick = onContinueCancel) {
            Text(
                text = "Continue Cancellation",
                color = SaviourColors.Muted,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        Spacer(Modifier.height(32.dp))
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

// ── Retention offer card ──────────────────────────────────────────────────────

@Composable
private fun RetentionOfferCard(modifier: Modifier = Modifier) {
    val SaviourColors = LocalSaviourColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF1E1A0A),
                        Color(0xFF151208),
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    0.0f to CancelGold.copy(alpha = 0.60f),
                    0.5f to CancelGold.copy(alpha = 0.22f),
                    1.0f to CancelGold.copy(alpha = 0.08f),
                ),
                shape = RoundedCornerShape(20.dp),
            )
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // "Stay and Save" badge
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(CancelGold.copy(alpha = 0.15f))
                .border(1.dp, CancelGold.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                text = "STAY AND SAVE",
                color = CancelGold,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = 0.8.sp,
            )
        }

        Spacer(Modifier.height(4.dp))

        Text(
            text = "Pause instead of cancelling",
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = SaviourColors.TextPrimary,
            textAlign = TextAlign.Center,
        )

        Text(
            text = "If you're not using Saviour right now, you can always come back. Your data, budgets, and insights will be here waiting.",
            fontSize = 13.sp,
            color = SaviourColors.TextSecondary,
            textAlign = TextAlign.Center,
            lineHeight = 19.sp,
        )
    }
}

// ── Stat tile ─────────────────────────────────────────────────────────────────

private data class StatTile(val emoji: String, val value: String, val label: String)

@Composable
private fun StatTileCard(tile: StatTile, modifier: Modifier = Modifier) {
    val SaviourColors = LocalSaviourColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF1C1C20).copy(alpha = 0.95f),
                        Color(0xFF141416).copy(alpha = 0.98f),
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    0.0f to CancelGold.copy(alpha = 0.30f),
                    1.0f to CancelGold.copy(alpha = 0.06f),
                ),
                shape = RoundedCornerShape(16.dp),
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(tile.emoji, fontSize = 22.sp)
        Text(
            text = tile.value,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = SaviourColors.TextPrimary,
        )
        Text(
            text = tile.label,
            fontSize = 12.sp,
            color = SaviourColors.Muted,
            lineHeight = 16.sp,
        )
    }
}
