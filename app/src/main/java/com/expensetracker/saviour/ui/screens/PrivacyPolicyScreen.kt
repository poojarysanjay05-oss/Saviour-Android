package com.expensetracker.saviour.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.saviour.ui.theme.SaviourColors
import com.expensetracker.saviour.ui.theme.LocalSaviourColors

private data class PolicySection(val title: String, val body: List<String>)

private const val PRIVACY_LAST_UPDATED = "Last updated: June 11, 2026"

private val privacySections: List<PolicySection> = listOf(
    PolicySection(
        "Information We Collect",
        listOf(
            "Account information such as your name, email address, and profile photo when you sign in with Google.",
            "Expense, income, budget, category, receipt, and chat information that you add to Saviour.",
            "Receipt images or text extracted from receipts when you choose to scan or import a receipt.",
            "Voice input when you choose to use speech features.",
            "Device, diagnostic, crash, and performance information used to keep the app reliable.",
        ),
    ),
    PolicySection(
        "How We Use Information",
        listOf(
            "To save, sync, and display your expenses, budgets, categories, insights, and account history.",
            "To provide AI-powered financial assistance, parsing, receipt review, and spending suggestions.",
            "To authenticate your account, keep your data associated with your user profile, and protect access to your information.",
            "To diagnose crashes, fix bugs, improve reliability, and understand whether core features are working as expected.",
        ),
    ),
    PolicySection(
        "AI Features",
        listOf(
            "Saviour may send the expense text, receipt text, chat prompt, or related financial context you provide to an AI service so it can answer your request or classify an expense.",
            "Do not enter highly sensitive information, such as full card numbers, passwords, government identity numbers, or banking credentials into chat or receipt fields.",
        ),
    ),
    PolicySection(
        "Firebase and Google Services",
        listOf(
            "Saviour uses Firebase services such as Authentication, Cloud Firestore, Remote Config, Cloud Messaging, and Crashlytics.",
            "Google Sign-In is used for account access. Firebase stores account-linked app data and helps deliver configuration such as the AI service key without hardcoding it in the app.",
            "These services may process data according to Google's own terms and privacy practices.",
        ),
    ),
    PolicySection(
        "Subscriptions & Billing",
        listOf(
            "Saviour Plus is an optional paid subscription available on a monthly (₹79/month) or annual (₹599/year) basis.",
            "All payments are processed by Google Play. Saviour does not collect, store, or have access to your payment card details.",
            "Subscriptions include a 14-day free trial for new subscribers. After the trial period, your subscription will automatically renew at the selected plan price unless cancelled.",
            "Subscriptions auto-renew unless cancelled at least 24 hours before the end of the current billing period.",
            "You can manage or cancel your subscription at any time through your Google Play account settings.",
            "Saviour stores your subscription status (active or inactive) to determine which features are available to you.",
        ),
    ),
    PolicySection(
        "Permissions",
        listOf(
            "Camera and photo access are used only when you choose to scan or import a receipt.",
            "Microphone and speech recognition access are used only when you choose to speak an expense or prompt.",
            "Notification permission is used only if you enable reminders or spending recap notifications.",
            "SMS (Receive SMS) permission is used only if you enable Auto Detect Transactions in Settings. Saviour listens for new incoming transaction messages in real time to suggest expenses. Saviour does not request permission to read your SMS inbox — only new incoming messages are processed. All parsing happens on-device; message content is never uploaded, stored on our servers, or shared with any third party. OTPs, promotional messages, and personal conversations are automatically ignored.",
        ),
    ),
    PolicySection(
        "Data Sharing",
        listOf(
            "We do not sell your personal information.",
            "We share information only with service providers needed to operate the app, such as Firebase, Google Sign-In, cloud storage, crash reporting, and AI processing providers.",
            "We may disclose information if required by law, to protect users, or to protect the app from abuse or security threats.",
        ),
    ),
    PolicySection(
        "Data Retention and Deletion",
        listOf(
            "Your app data is kept while your account is active or while needed to provide the service.",
            "You can delete expenses or clear app data from inside Saviour where those controls are available.",
            "If you want your account data deleted, contact support using the feedback email in the app.",
        ),
    ),
    PolicySection(
        "Security",
        listOf(
            "We use Firebase security features and account-based access controls to help protect your information.",
            "No system is perfectly secure, so you should avoid adding unnecessary sensitive information to the app.",
        ),
    ),
    PolicySection(
        "Children",
        listOf(
            "Saviour is not intended for children under 13, and we do not knowingly collect personal information from children under 13.",
        ),
    ),
    PolicySection(
        "Changes",
        listOf(
            "We may update this Privacy Policy when the app, service providers, or legal requirements change.",
            "The latest version will be available in the app.",
        ),
    ),
    PolicySection(
        "Contact",
        listOf(
            "For privacy questions or deletion requests, contact feedbacksaviourapp@gmail.com.",
        ),
    ),
)

@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    val SaviourColors = LocalSaviourColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SaviourColors.Background)
            .statusBarsPadding(),
    ) {
        // Top bar
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = SaviourColors.Panel,
                modifier = Modifier.size(40.dp).align(Alignment.CenterStart),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Back", tint = SaviourColors.TextPrimary)
                }
            }
            Text(
                "Privacy Policy",
                color = SaviourColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { PolicyHeader() }
            items(privacySections) { section -> PolicySectionCard(section) }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun PolicyHeader() {
    val SaviourColors = LocalSaviourColors.current
    PolicyCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Saviour Privacy Policy",
                color = SaviourColors.TextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                PRIVACY_LAST_UPDATED,
                color = SaviourColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                "This policy explains what information Saviour collects, how it is used, and the choices you have.",
                color = SaviourColors.TextSecondary,
                fontSize = 16.sp,
                lineHeight = 22.sp,
            )
        }
    }
}

@Composable
private fun PolicySectionCard(section: PolicySection) {
    val SaviourColors = LocalSaviourColors.current
    PolicyCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                section.title,
                color = SaviourColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                section.body.forEach { item -> PolicyBullet(item) }
            }
        }
    }
}

@Composable
private fun PolicyBullet(text: String) {
    val SaviourColors = LocalSaviourColors.current
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .padding(top = 8.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(SaviourColors.Accent),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            color = SaviourColors.TextSecondary,
            fontSize = 16.sp,
            lineHeight = 22.sp,
        )
    }
}

@Composable
private fun PolicyCard(content: @Composable () -> Unit) {
    val SaviourColors = LocalSaviourColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SaviourColors.Panel,
        border = androidx.compose.foundation.BorderStroke(1.dp, SaviourColors.Stroke),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(modifier = Modifier.padding(16.dp)) { content() }
    }
}
