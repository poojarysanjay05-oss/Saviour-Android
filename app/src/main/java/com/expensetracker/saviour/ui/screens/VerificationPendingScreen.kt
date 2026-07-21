package com.expensetracker.saviour.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.saviour.ui.theme.DMSansFamily
import com.expensetracker.saviour.ui.theme.LocalSaviourColors
import kotlinx.coroutines.delay

@Composable
fun VerificationPendingScreen(
    email: String,
    isLoading: Boolean,
    errorMessage: String?,
    verificationEmailSent: Boolean,
    onResendEmail: () -> Unit,
    onSignOut: () -> Unit,
) {
    val colors = LocalSaviourColors.current

    // Cooldown timer — starts at 60 s on first appearance (email just sent on signup),
    // and resets to 60 s every time the user taps "Resend email".
    var resendTrigger by remember { mutableIntStateOf(0) }
    var cooldownSeconds by remember { mutableIntStateOf(60) }
    LaunchedEffect(resendTrigger) {
        cooldownSeconds = 60
        while (cooldownSeconds > 0) {
            delay(1_000)
            cooldownSeconds--
        }
    }

    // Transient "email sent" confirmation banner — auto-hides after 3 s.
    var showSentBanner by remember { mutableStateOf(false) }
    LaunchedEffect(verificationEmailSent) {
        if (verificationEmailSent) {
            showSentBanner = true
            delay(3_000)
            showSentBanner = false
        }
    }

    Surface(color = colors.Background, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // ── Icon ─────────────────────────────────────────────────────────
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(colors.Accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector        = Icons.Default.MarkEmailRead,
                    contentDescription = null,
                    tint               = colors.Accent,
                    modifier           = Modifier.size(44.dp),
                )
            }

            Spacer(Modifier.height(28.dp))

            // ── Heading ───────────────────────────────────────────────────────
            Text(
                text       = "Check your inbox",
                color      = colors.TextPrimary,
                fontSize   = 26.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = DMSansFamily,
                textAlign  = TextAlign.Center,
            )

            Spacer(Modifier.height(12.dp))

            Text(
                text      = "We sent a verification link to",
                color     = colors.TextSecondary,
                fontSize  = 15.sp,
                fontFamily = DMSansFamily,
                textAlign = TextAlign.Center,
            )
            Text(
                text       = email,
                color      = colors.TextPrimary,
                fontSize   = 15.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = DMSansFamily,
                textAlign  = TextAlign.Center,
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text      = "Click the link in the email — the app will open automatically.",
                color     = colors.TextSecondary,
                fontSize  = 14.sp,
                fontFamily = DMSansFamily,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(28.dp))

            // ── Auto-checking indicator ───────────────────────────────────────
            Row(
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(
                    color       = colors.Accent.copy(alpha = 0.6f),
                    strokeWidth = 2.dp,
                    modifier    = Modifier.size(14.dp),
                )
                Text(
                    text      = "Checking automatically…",
                    color     = colors.Muted,
                    fontSize  = 13.sp,
                    fontFamily = DMSansFamily,
                )
            }

            Spacer(Modifier.height(28.dp))

            // ── "Sent" success banner ─────────────────────────────────────────
            AnimatedVisibility(
                visible  = showSentBanner,
                enter    = fadeIn(tween(300)) + slideInVertically(tween(300)) { -it / 2 },
                exit     = fadeOut(tween(300)),
                modifier = Modifier.padding(bottom = 16.dp),
            ) {
                Row(
                    modifier              = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF16A34A).copy(alpha = 0.15f))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector        = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint               = Color(0xFF16A34A),
                        modifier           = Modifier.size(18.dp),
                    )
                    Text(
                        text       = "Verification email sent!",
                        color      = Color(0xFF16A34A),
                        fontSize   = 13.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = DMSansFamily,
                    )
                }
            }

            // ── Error message ─────────────────────────────────────────────────
            if (errorMessage != null) {
                Text(
                    text      = errorMessage,
                    color     = Color(0xFFEF4444),
                    fontSize  = 13.sp,
                    textAlign = TextAlign.Center,
                    fontFamily = DMSansFamily,
                    modifier  = Modifier.padding(bottom = 12.dp),
                )
            }

            // ── Resend (disabled for 60 s after each send) ───────────────────
            val canResend = cooldownSeconds <= 0 && !isLoading
            OutlinedButton(
                onClick  = {
                    onResendEmail()
                    resendTrigger++
                },
                enabled  = canResend,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape    = RoundedCornerShape(20.dp),
                colors   = ButtonDefaults.outlinedButtonColors(
                    contentColor         = colors.TextPrimary,
                    disabledContentColor = colors.Muted,
                ),
            ) {
                Icon(
                    imageVector        = Icons.Default.Email,
                    contentDescription = null,
                    modifier           = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text       = if (cooldownSeconds > 0) "Resend email (${cooldownSeconds}s)" else "Resend email",
                    fontWeight = FontWeight.Medium,
                    fontFamily = DMSansFamily,
                    fontSize   = 15.sp,
                )
            }

            Spacer(Modifier.height(16.dp))

            // ── Use different account ─────────────────────────────────────────
            TextButton(onClick = onSignOut) {
                Text(
                    "Use a different account",
                    color      = colors.TextSecondary,
                    fontSize   = 13.sp,
                    fontFamily = DMSansFamily,
                )
            }
        }
    }
}
