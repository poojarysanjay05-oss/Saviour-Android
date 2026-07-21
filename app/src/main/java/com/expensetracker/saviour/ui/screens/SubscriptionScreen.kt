package com.expensetracker.saviour.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.expensetracker.saviour.ui.theme.PTSerifFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.saviour.R
import com.expensetracker.saviour.data.stores.AppTheme
import com.expensetracker.saviour.ui.theme.LocalAppTheme
import com.expensetracker.saviour.ui.theme.SaviourColors
import com.expensetracker.saviour.ui.theme.LocalSaviourColors

// ── Gold constants ────────────────────────────────────────────────────────────
// Used for the PlusBadge on all themes, and for the Classic theme accent colours.
private val GoldBadgeTop    = Color(0xFFD4A017)
private val GoldBadgeMid    = Color(0xFFE6C763)
private val GoldBadgeBot    = Color(0xFFAA8A0A)
private val GoldBadgeText   = Color(0xFF1A1500)

// ── Feature data ──────────────────────────────────────────────────────────────

private data class Feature(val drawableRes: Int, val label: String)

private val features = listOf(
    Feature(R.drawable.plus_ai_inputs,  "Unlimited AI Inputs"),
    Feature(R.drawable.plus_logging,    "Unlimited Logging"),
    Feature(R.drawable.plus_insights,   "Saviour Smart Insights"),
    Feature(R.drawable.plus_spending,   "Spending Patterns Tracker"),
    Feature(R.drawable.plus_category,   "Intelligent Expense Category"),
    Feature(R.drawable.plus_alerts,     "AI Budget Alerts"),
)

// ── Main screen ───────────────────────────────────────────────────────────────

@Composable
fun SubscriptionScreen(
    onClose: () -> Unit,
    onSubscribe: (plan: String) -> Unit = {},
    subtitle: String = "Spend smarter and save more\nwith Saviour Plus",
    embedded: Boolean = false,
    isMonthlySubscriber: Boolean = false,
    isAnnualSubscriber: Boolean = false,
    annualSavingsAmount: java.math.BigDecimal = java.math.BigDecimal.ZERO,
    annualTransactionCount: Int = 0,
    annualPatternsCount: Int = 0,
    onCancelRequest: () -> Unit = {},
) {
    val SaviourColors = LocalSaviourColors.current
    // Classic + Light use the gold gradient; only GenZ uses the white panel.
    val useGold = LocalAppTheme.current != AppTheme.GENZ
    val goldGradient = Brush.verticalGradient(listOf(GoldBadgeTop, GoldBadgeMid, GoldBadgeBot))
    var selectedPlan by remember { mutableStateOf(if (isMonthlySubscriber) "annual" else "monthly") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SaviourColors.Background)
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // ── Drag handle ───────────────────────────────────────────────────────
        if (!embedded) {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(SaviourColors.Stroke),
            )
        }

        // ── Header ────────────────────────────────────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (embedded) 24.dp else 20.dp, start = 20.dp, end = 8.dp),
        ) {
            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                androidx.compose.foundation.Image(
                    painter = painterResource(R.drawable.saviour_mark),
                    contentDescription = null,
                    modifier = Modifier.size(52.dp),
                )
                Text(
                    "Saviour",
                    color = SaviourColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontFamily = PTSerifFamily,
                    fontSize = 34.sp,
                )
                PlusBadge()
            }
            if (!embedded) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.align(Alignment.CenterEnd),
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = SaviourColors.TextSecondary)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // ── Subtitle ──────────────────────────────────────────────────────────
        Text(
            text = subtitle,
            color = SaviourColors.TextPrimary,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
            lineHeight = 22.sp,
            modifier = Modifier.padding(horizontal = 32.dp),
        )

        Spacer(Modifier.height(20.dp))

        // ── Feature grid (3 × 2) ──────────────────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            features.chunked(3).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { feature ->
                        FeatureTile(feature = feature, modifier = Modifier.weight(1f))
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        Spacer(Modifier.height(if (isAnnualSubscriber) 16.dp else 24.dp))

        // ── Cards + accent overlay ────────────────────────────────────────────
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 80.dp)
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .then(
                        if (useGold) Modifier.background(brush = goldGradient)
                        else Modifier.background(Color.White)
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            top = when {
                                isAnnualSubscriber  -> 84.dp
                                isMonthlySubscriber -> 24.dp
                                else                -> 136.dp
                            },
                            bottom = if (embedded) 28.dp else 24.dp,
                        )
                        .then(if (!embedded) Modifier.navigationBarsPadding() else Modifier),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (embedded) 6.dp else 10.dp),
                ) {
                    if (!isAnnualSubscriber) {
                        // Classic / Light: transparent pill with a dark stroke border sitting on
                        // the gold gradient panel — matches the reference design.
                        // GenZ: solid dark pill with white text.
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .height(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .then(
                                    if (useGold)
                                        Modifier
                                            // Lighter, brighter gold gradient inside the button
                                            // so it reads as a raised surface on the darker panel
                                            .background(
                                                brush = Brush.verticalGradient(
                                                    listOf(
                                                        Color(0xFFEDD875),  // bright pale gold
                                                        Color(0xFFD4BC50),  // mid gold
                                                        Color(0xFFC0A030),  // warm amber base
                                                    )
                                                )
                                            )
                                            .border(1.5.dp, Color(0xFF0D0D0F).copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                                    else
                                        Modifier.background(Color(0xFF0D0D0F))
                                )
                                .clickable { onSubscribe(selectedPlan) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (isMonthlySubscriber) "Upgrade Now" else "Try it Free",
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = if (useGold) GoldBadgeText else Color.White,
                            )
                        }
                    }
                    if (!isAnnualSubscriber) {
                        val footerText = when {
                            isMonthlySubscriber  -> "₹599/year · save ₹349 vs monthly"
                            selectedPlan == "monthly" -> "14 days free, then ₹79/month"
                            else -> "14 days free, then ₹599/year"
                        }
                        // Classic: dark text sits on the gold panel.
                        // GenZ / Light: dark text sits on the white panel.
                        Text(
                            text = footerText,
                            color = if (useGold) GoldBadgeText else Color(0xFF3C3C3E),
                            fontWeight = FontWeight.Medium,
                            fontSize = 16.sp,
                        )
                    }
                    if (isMonthlySubscriber || isAnnualSubscriber) {
                        TextButton(onClick = onCancelRequest) {
                            Text(
                                "Cancel Subscription",
                                color = if (useGold) GoldBadgeText.copy(alpha = 0.7f) else Color(0xFF3C3C3E),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            if (isAnnualSubscriber) {
                // Stats recap card for annual subscribers
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    SaviourColors.Panel.copy(alpha = 0.92f),
                                    SaviourColors.Background.copy(alpha = 0.96f),
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                0.0f to SaviourColors.Accent.copy(alpha = 0.55f),
                                0.5f to SaviourColors.Accent.copy(alpha = 0.20f),
                                1.0f to SaviourColors.Accent.copy(alpha = 0.08f),
                            ),
                            shape = RoundedCornerShape(20.dp),
                        )
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val fmt = com.expensetracker.saviour.data.models.CurrencyFormatter
                    listOf(
                        "💰" to "Saviour helped you identify ${fmt.string(annualSavingsAmount)}/month in potential savings",
                        "📊" to "$annualTransactionCount transactions tracked this month",
                        "🎯" to "$annualPatternsCount spending patterns detected",
                    ).forEach { (emoji, text) ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(emoji, fontSize = 20.sp)
                            Text(text, color = SaviourColors.TextPrimary, fontSize = 14.sp, lineHeight = 20.sp)
                        }
                    }
                }
            } else if (isMonthlySubscriber) {
                // Already on monthly — horizontal annual card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(SaviourColors.PanelElevated)
                            .border(1.dp, SaviourColors.Accent, RoundedCornerShape(20.dp))
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        androidx.compose.foundation.Image(
                            painter = painterResource(R.drawable.plus_plan_annual),
                            contentDescription = "Annual",
                            modifier = Modifier.size(64.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "Annual",
                                color = SaviourColors.Accent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp,
                            )
                            Text(
                                "₹599/year, Cancel Anytime",
                                color = SaviourColors.TextSecondary,
                                fontSize = 13.sp,
                            )
                        }
                    }
                    // Save badge
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = (-12).dp, y = (-10).dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(SaviourColors.Accent)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            "Save 37%",
                            color = Color(0xFF0D0D0F),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PlanCard(
                        title = "Monthly",
                        price = "₹79/month",
                        subtitle = "Cancel Anytime",
                        selected = selectedPlan == "monthly",
                        iconRes = R.drawable.plus_plan_monthly,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedPlan = "monthly" },
                        iconSize = 72.dp,
                    )
                    PlanCard(
                        title = "Annual",
                        price = "₹599/year",
                        subtitle = "Cancel Anytime",
                        selected = selectedPlan == "annual",
                        iconRes = R.drawable.plus_plan_annual,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedPlan = "annual" },
                        savingsBadge = "Save 37%",
                        iconSize = 72.dp,
                    )
                }
            }
        }
    }
}

// ── Composable helpers ────────────────────────────────────────────────────────

@Composable
private fun PlusBadge() {
    // Always gold — intentional brand choice on both themes
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                Brush.verticalGradient(
                    0.0f to GoldBadgeTop,
                    0.5f to GoldBadgeMid,
                    1.0f to GoldBadgeBot,
                )
            )
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            "PLUS",
            color = GoldBadgeText,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 12.sp,
            letterSpacing = 0.8.sp,
        )
    }
}

@Composable
private fun FeatureTile(feature: Feature, modifier: Modifier = Modifier) {
    val SaviourColors = LocalSaviourColors.current
    Column(
        modifier = modifier.padding(vertical = 2.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        androidx.compose.foundation.Image(
            painter = painterResource(feature.drawableRes),
            contentDescription = feature.label,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(72.dp),
        )
        Text(
            text = feature.label,
            color = SaviourColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            lineHeight = 20.sp,
        )
    }
}

@Composable
private fun PlanCard(
    title: String,
    price: String,
    subtitle: String,
    selected: Boolean,
    iconRes: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    savingsBadge: String? = null,
    iconSize: androidx.compose.ui.unit.Dp = 72.dp,
) {
    val SaviourColors = LocalSaviourColors.current
    // Classic + Light: selected state uses gold accent. GenZ: white text on deep blue.
    val useGold = LocalAppTheme.current != AppTheme.GENZ
    val selectedAccent   = if (useGold) GoldBadgeMid else Color.White
    val selectedSubtitle = if (useGold) GoldBadgeBot  else Color.White.copy(alpha = 0.7f)

    // GenZ: deep-blue card when selected — contrasts the white outer panel and keeps text readable.
    // Classic/Light: near-black card when selected, gold text.
    val selectedBg   = if (useGold) Color(0xFF0D0D0F) else SaviourColors.Background
    val selectedText = if (useGold) selectedAccent else Color.White
    val selectedSub  = if (useGold) selectedSubtitle else Color.White.copy(alpha = 0.7f)

    // Unselected: full-opacity panel on all themes — no transparency.
    // The "disabled" feel comes purely from muted text colours below.
    val unselectedBg     = SaviourColors.Panel
    val unselectedBorder = if (useGold) SaviourColors.Stroke else Color.White.copy(alpha = 0.15f)
    val selectedBorder   = if (useGold) selectedAccent else Color.White.copy(alpha = 0.6f)

    val borderColor by animateColorAsState(
        targetValue = if (selected) selectedBorder else unselectedBorder,
        animationSpec = tween(200), label = "border"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) selectedBg else unselectedBg,
        animationSpec = tween(200), label = "bg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) selectedText else SaviourColors.Muted,
        animationSpec = tween(200), label = "title"
    )
    val priceColor by animateColorAsState(
        targetValue = if (selected) selectedText else SaviourColors.Muted,
        animationSpec = tween(200), label = "price"
    )

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(bgColor)
                .border(1.dp, borderColor, RoundedCornerShape(20.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 20.dp, horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            androidx.compose.foundation.Image(
                painter = painterResource(iconRes),
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(iconSize),
            )
            Spacer(Modifier.height(4.dp))
            Text(title, color = textColor, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(price, color = priceColor, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(subtitle, color = if (selected) selectedSub else SaviourColors.Muted, fontSize = 11.sp)
        }

        if (savingsBadge != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-8).dp, y = (-10).dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SaviourColors.Accent)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            ) {
                Text(
                    savingsBadge,
                    color = Color(0xFF0D0D0F),
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                )
            }
        }
    }
}
