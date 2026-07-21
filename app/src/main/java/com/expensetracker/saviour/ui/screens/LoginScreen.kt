package com.expensetracker.saviour.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.saviour.R
import com.expensetracker.saviour.ui.theme.DMSansFamily
import com.expensetracker.saviour.ui.theme.LocalSaviourColors
import com.expensetracker.saviour.ui.theme.Radius
import com.expensetracker.saviour.ui.theme.Spacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    isLoading: Boolean,
    errorMessage: String?,
    onContinueWithGoogle: () -> Unit,
    onSignInWithEmail: (email: String, password: String) -> Unit,
    onSignUpWithEmail: (name: String, email: String, password: String) -> Unit,
    onForgotPassword: (email: String) -> Unit,
    onClearError: () -> Unit = {},
) {
    val colors = LocalSaviourColors.current
    val ctx    = LocalContext.current

    var showSheet       by remember { mutableStateOf(false) }
    var openAsNewUser   by remember { mutableStateOf(false) }
    val sheetState      = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    if (showSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            sheetState       = sheetState,
            containerColor   = Color.Black,
            dragHandle       = { BottomSheetDefaults.DragHandle(color = colors.Stroke) },
        ) {
            EmailSignInSheetContent(
                isLoading            = isLoading,
                errorMessage         = errorMessage,
                onClearError         = onClearError,
                onSignIn             = { e, p -> onSignInWithEmail(e, p) },
                onSignUp             = { n, e, p -> onSignUpWithEmail(n, e, p) },
                onForgotPassword     = onForgotPassword,
                onContinueWithGoogle = onContinueWithGoogle,
                initialIsNewUser     = openAsNewUser,
            )
        }
    }

    Surface(color = colors.Background, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier            = Modifier.fillMaxSize().imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))

            // ── Brand ─────────────────────────────────────────────────────────
            Image(
                painter            = painterResource(R.drawable.saviour_mark),
                contentDescription = null,
                contentScale       = ContentScale.Fit,
                modifier           = Modifier.size(64.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Saviour",
                color      = colors.TextPrimary,
                fontSize   = 42.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = DMSansFamily,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                ctx.getString(R.string.login_tagline),
                color      = colors.TextSecondary,
                fontSize   = 15.sp,
                textAlign  = TextAlign.Center,
                fontFamily = DMSansFamily,
            )

            Spacer(Modifier.weight(1f))

            // ── CTAs ──────────────────────────────────────────────────────────
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.xxxl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                // Log In — primary
                Button(
                    onClick  = { openAsNewUser = false; showSheet = true },
                    enabled  = !isLoading,
                    modifier = Modifier.fillMaxWidth().height(Spacing.gap7),
                    shape    = RoundedCornerShape(Radius.xl),
                    colors   = ButtonDefaults.buttonColors(
                        containerColor = colors.Accent,
                        contentColor   = Color.Black,
                    ),
                ) {
                    Text("Log In", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    "New To Saviour?",
                    color      = Color.White.copy(alpha = 0.6f),
                    fontSize   = 14.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = DMSansFamily,
                )

                Spacer(Modifier.height(4.dp))

                // Create Account — secondary
                OutlinedButton(
                    onClick  = { openAsNewUser = true; showSheet = true },
                    enabled  = !isLoading,
                    modifier = Modifier.fillMaxWidth().height(Spacing.gap7),
                    shape    = RoundedCornerShape(Radius.xl),
                    border   = androidx.compose.foundation.BorderStroke(
                        1.dp, Color.White.copy(alpha = 0.35f)
                    ),
                    colors   = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                ) {
                    Text("Create Account", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }

            Spacer(Modifier.height(84.dp))
        }
    }
}
