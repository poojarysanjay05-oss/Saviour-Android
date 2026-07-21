package com.expensetracker.saviour.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.saviour.ui.theme.SaviourColors
import com.expensetracker.saviour.ui.theme.LocalSaviourColors


/**
 * Lightweight bottom sheet shown when a free user hits a paywall.
 *
 * Trigger examples:
 *   - 51st expense attempt
 *   - 6th AI query in a day
 *   - SMS auto-parse tap
 *   - Analytics history > 30 days
 *
 * @param trigger         Short reason string shown in the message (e.g. "AI queries").
 * @param onUpgrade       Called when user taps the upgrade button → navigate to SubscriptionScreen.
 * @param onDismiss       Called when user taps "Maybe later".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaywallSheet(
    trigger: PaywallTrigger,
    onUpgrade: () -> Unit,
    onDismiss: () -> Unit,
) {
    val SaviourColors = LocalSaviourColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SaviourColors.Background,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(SaviourColors.Stroke)
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Icon
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(SaviourColors.Accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = SaviourColors.Accent,
                    modifier = Modifier.size(32.dp),
                )
            }

            Text(
                text = trigger.title,
                color = SaviourColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                textAlign = TextAlign.Center,
            )

            Text(
                text = trigger.message,
                color = SaviourColors.TextSecondary,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp,
            )

            Spacer(Modifier.height(4.dp))

            // Upgrade CTA
            Button(
                onClick = onUpgrade,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SaviourColors.Accent,
                    contentColor = SaviourColors.Background,
                ),
            ) {
                Text(
                    "Upgrade to Plus",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
            }

            // Dismiss
            TextButton(onClick = onDismiss) {
                Text(
                    "Maybe later",
                    color = SaviourColors.Muted,
                    fontSize = 14.sp,
                )
            }
        }
    }
}

// ── Trigger presets ───────────────────────────────────────────────────────────

data class PaywallTrigger(val title: String, val message: String) {
    companion object {
        val AI_LIMIT = PaywallTrigger(
            title = "You've used today's free AI",
            message = "You've used all 5 free AI messages for today.\nUpgrade to Plus for unlimited access — ₹99/month."
        )
        val EXPENSE_LIMIT = PaywallTrigger(
            title = "50-expense limit reached",
            message = "Free accounts can log up to 50 expenses per month.\nUpgrade to Plus to log without limits."
        )
        val SMS_PARSE = PaywallTrigger(
            title = "Auto-parse is a Plus feature",
            message = "Let Saviour read your bank SMS and log expenses automatically.\nUpgrade to unlock."
        )
        val ANALYTICS_HISTORY = PaywallTrigger(
            title = "Unlock full history",
            message = "Free accounts can only view the current month.\nUpgrade to Plus to see your complete spending history."
        )
        val CLOUD_SYNC = PaywallTrigger(
            title = "Sync across devices",
            message = "Your expenses are stored locally on this device.\nUpgrade to Plus to sync to the cloud and access from anywhere."
        )
    }
}
