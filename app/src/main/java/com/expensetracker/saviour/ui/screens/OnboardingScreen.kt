package com.expensetracker.saviour.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.saviour.R
import com.expensetracker.saviour.ui.theme.DMSansFamily
import com.expensetracker.saviour.ui.theme.Motion
import com.expensetracker.saviour.ui.theme.Radius
import com.expensetracker.saviour.ui.theme.SaviourColors
import com.expensetracker.saviour.ui.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.expensetracker.saviour.ui.theme.LocalSaviourColors

// ----- Shared animation specs (Material 3 Expressive) -----
//
// Spatial springs are used for entrance translation; effects springs for fades.
// Expressive uses slightly bouncy spatial motion (damping 0.7) and critically
// damped effects (damping 1.0) — see ui/theme/Motion.kt for the canonical values.

private val springEnter   = Motion.springSpatialDefault
private val springEnterIO = Motion.springSpatialDefaultIO
private val springBarFill = Motion.springSpatialSlow
private val fadeOutSpec   = Motion.fadeOut250
private val quickFadeIn   = Motion.fadeIn200
private val quickFadeOut  = Motion.fadeOut250

/**
 * Layout-preserving fade-and-slide wrapper. Unlike AnimatedVisibility, this
 * keeps the composable fully measured + laid out even while invisible — it
 * only animates `alpha` and `translationY` via graphicsLayer. This matches
 * iOS's `.opacity(...).offset(y: ...)` modifier behaviour and prevents the
 * surrounding card from collapsing as the staged animation progresses.
 *
 * @param slideOffsetDp How far below the resting position the element starts.
 *                     Defaults to 12dp, matching the iOS values.
 */
@Composable
private fun AnimatedItem(
    visible: Boolean,
    modifier: Modifier = Modifier,
    enter: AnimationSpec<Float> = springEnter,
    exit: AnimationSpec<Float> = quickFadeOut,
    slideOffsetDp: Float = 12f,
    content: @Composable () -> Unit,
) {
    val SaviourColors = LocalSaviourColors.current
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (visible) enter else exit,
        label = "alpha",
    )
    val translation by animateFloatAsState(
        targetValue = if (visible) 0f else slideOffsetDp,
        animationSpec = if (visible) enter else exit,
        label = "translation",
    )
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha
            translationY = with(density) { translation.dp.toPx() }
        }
    ) { content() }
}

// ============================================================================
//  Main onboarding scaffold (outer chrome unchanged)
// ============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    isAuthenticating: Boolean,
    errorMessage: String?,
    onClearError: () -> Unit,
    onSignInWithEmail: (email: String, password: String) -> Unit = { _, _ -> },
    onSignUpWithEmail: (name: String, email: String, password: String) -> Unit = { _, _, _ -> },
    onForgotPassword: (email: String) -> Unit = {},
    onContinueWithGoogle: () -> Unit = {},
) {
    val SaviourColors = LocalSaviourColors.current
    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    val isLast = pagerState.currentPage == 2

    // ── Email bottom sheet state ───────────────────────────────────────────────
    var showEmailSheet by remember { mutableStateOf(false) }
    var openSheetAsNewUser by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    if (showEmailSheet) {
        ModalBottomSheet(
            onDismissRequest = { showEmailSheet = false },
            sheetState       = sheetState,
            containerColor   = Color.Black,
            dragHandle       = { BottomSheetDefaults.DragHandle(color = SaviourColors.Stroke) },
        ) {
            EmailSignInSheetContent(
                isLoading           = isAuthenticating,
                errorMessage        = errorMessage,
                onClearError        = onClearError,
                onSignIn            = { e, p -> onSignInWithEmail(e, p) },
                onSignUp            = { n, e, p -> onSignUpWithEmail(n, e, p) },
                onForgotPassword    = onForgotPassword,
                onContinueWithGoogle = onContinueWithGoogle,
                initialIsNewUser    = openSheetAsNewUser,
            )
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
        Column(
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { idx ->
                // Only run heavy animations on the currently visible page.
                val isActive = pagerState.currentPage == idx
                when (idx) {
                    0 -> OnboardingPage1(isActive = isActive)
                    1 -> OnboardingPage2(isActive = isActive)
                    2 -> OnboardingPage3(isActive = isActive)
                }
            }

            // Page indicator
            Row(
                modifier = Modifier.padding(vertical = Spacing.xl),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                repeat(3) { i ->
                    val width = if (i == pagerState.currentPage) Spacing.xxl else Spacing.sm
                    val color = if (i == pagerState.currentPage) SaviourColors.Accent
                                else Color.White.copy(alpha = 0.18f)
                    Box(
                        modifier = Modifier
                            .height(Spacing.sm)
                            .width(width)
                            .clip(RoundedCornerShape(Radius.xs))
                            .background(color)
                    )
                }
            }

            // CTA
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.xxxl, vertical = Spacing.xxl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                if (isLast) {
                    // Primary: Log In
                    Button(
                        onClick = { openSheetAsNewUser = false; showEmailSheet = true },
                        enabled = !isAuthenticating,
                        modifier = Modifier.fillMaxWidth().height(Spacing.gap7),
                        shape = RoundedCornerShape(Radius.xl),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SaviourColors.Accent,
                            contentColor = Color.Black,
                        ),
                    ) {
                        if (isAuthenticating) {
                            CircularProgressIndicator(
                                color = Color.Black,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(Spacing.xl)
                            )
                        } else {
                            Text("Log In", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                    }
                    // Divider section
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "New To Saviour?",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = DMSansFamily,
                    )
                    // Secondary: Create Account
                    OutlinedButton(
                        onClick = { openSheetAsNewUser = true; showEmailSheet = true },
                        enabled = !isAuthenticating,
                        modifier = Modifier.fillMaxWidth().height(Spacing.gap7),
                        shape = RoundedCornerShape(Radius.xl),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp, Color.White.copy(alpha = 0.35f)
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Color.White,
                        ),
                    ) {
                        Text("Create Account", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                } else {
                    Button(
                        onClick = {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        },
                        modifier = Modifier.fillMaxWidth().height(Spacing.gap7),
                        shape = RoundedCornerShape(Radius.xl),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SaviourColors.Accent,
                            contentColor = Color.Black,
                        ),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Next", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Spacer(Modifier.width(Spacing.sm))
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(Spacing.xl),
                            )
                        }
                    }
                }
            }
        }
    }

}

// ============================================================================
//  Email sign-in sheet (shown on top of onboarding when "Sign In" is tapped)
// ============================================================================

internal enum class SheetStep { EMAIL, PASSWORD }

@OptIn(ExperimentalAnimationApi::class)
@Composable
internal fun EmailSignInSheetContent(
    isLoading: Boolean,
    errorMessage: String?,
    onClearError: () -> Unit,
    onSignIn: (String, String) -> Unit,
    onSignUp: (String, String, String) -> Unit,
    onForgotPassword: (String) -> Unit,
    onContinueWithGoogle: () -> Unit = {},
    initialIsNewUser: Boolean = false,
) {
    val colors       = LocalSaviourColors.current
    val focusManager = LocalFocusManager.current
    val passwordFocus = remember { FocusRequester() }

    var step      by remember { mutableStateOf(SheetStep.EMAIL) }
    var name      by remember { mutableStateOf("") }
    var email     by remember { mutableStateOf("") }
    var isNewUser by remember { mutableStateOf(initialIsNewUser) }
    var password  by remember { mutableStateOf("") }
    var showPwd   by remember { mutableStateOf(false) }
    var showForgot by remember { mutableStateOf(false) }

    val emailValid        = email.contains("@") && email.contains(".")
    val canSubmitPassword = password.length >= 6 && !isLoading

    // Auto-flip mode based on auth error.
    LaunchedEffect(errorMessage) {
        if (errorMessage == null || step != SheetStep.PASSWORD) return@LaunchedEffect
        when {
            !isNewUser && errorMessage.contains("No account found", ignoreCase = true) -> {
                isNewUser = true
                onClearError()
            }
            isNewUser && errorMessage.contains("already exists", ignoreCase = true) -> {
                isNewUser = false
                onClearError()
            }
        }
    }

    fun goBack() {
        step = SheetStep.EMAIL
        password = ""
        onClearError()
    }

    if (showForgot) {
        var resetEmail by remember { mutableStateOf(email) }
        AlertDialog(
            onDismissRequest  = { showForgot = false },
            containerColor    = colors.PanelElevated,
            titleContentColor = colors.TextPrimary,
            textContentColor  = colors.TextSecondary,
            title = { Text("Reset password", fontFamily = DMSansFamily, fontWeight = FontWeight.Bold) },
            text  = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter your email and we'll send a reset link.", fontFamily = DMSansFamily)
                    OutlinedTextField(
                        value         = resetEmail,
                        onValueChange = { resetEmail = it },
                        label         = { Text("Email", fontFamily = DMSansFamily) },
                        singleLine    = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor   = colors.Accent,
                            unfocusedBorderColor = colors.Stroke,
                            focusedTextColor     = colors.TextPrimary,
                            unfocusedTextColor   = colors.TextPrimary,
                            cursorColor          = colors.Accent,
                        ),
                        shape    = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { onForgotPassword(resetEmail); showForgot = false }) {
                    Text("Send link", color = colors.Accent, fontFamily = DMSansFamily, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgot = false }) {
                    Text("Cancel", color = colors.TextSecondary, fontFamily = DMSansFamily)
                }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .padding(horizontal = 24.dp)
            .padding(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (isNewUser) {
            // ── Create Account: single-page form ──────────────────────────────
            val nameValid  = name.isNotBlank()
            val canSignUp  = nameValid && emailValid && password.length >= 6 && !isLoading

            Column(
                modifier            = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Header
                Text(
                    "Let's get you started",
                    color      = colors.TextPrimary,
                    fontSize   = 22.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = DMSansFamily,
                )
                // Sub header
                Text(
                    "Create your free Saviour account",
                    color      = colors.TextSecondary,
                    fontSize   = 14.sp,
                    fontFamily = DMSansFamily,
                    textAlign  = TextAlign.Center,
                )

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor   = colors.Accent,
                    unfocusedBorderColor = colors.Stroke,
                    focusedTextColor     = colors.TextPrimary,
                    unfocusedTextColor   = colors.TextPrimary,
                    focusedLabelColor    = colors.Accent,
                    unfocusedLabelColor  = colors.TextSecondary,
                    cursorColor          = colors.Accent,
                )
                val fieldShape = RoundedCornerShape(14.dp)

                // Name
                OutlinedTextField(
                    value         = name,
                    onValueChange = { name = it; onClearError() },
                    label         = { Text("Name", fontFamily = DMSansFamily) },
                    singleLine    = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Next),
                    colors   = fieldColors,
                    shape    = fieldShape,
                    modifier = Modifier.fillMaxWidth(),
                )
                // Email
                OutlinedTextField(
                    value         = email,
                    onValueChange = { email = it; onClearError() },
                    label         = { Text("Email", fontFamily = DMSansFamily) },
                    singleLine    = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    colors   = fieldColors,
                    shape    = fieldShape,
                    modifier = Modifier.fillMaxWidth(),
                )
                // Password
                OutlinedTextField(
                    value         = password,
                    onValueChange = { password = it; onClearError() },
                    label         = { Text("Password", fontFamily = DMSansFamily) },
                    singleLine    = true,
                    visualTransformation = if (showPwd) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        focusManager.clearFocus()
                        if (canSignUp) onSignUp(name, email, password)
                    }),
                    trailingIcon = {
                        IconButton(onClick = { showPwd = !showPwd }) {
                            Icon(
                                if (showPwd) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null,
                                tint = colors.TextSecondary,
                            )
                        }
                    },
                    colors   = fieldColors,
                    shape    = fieldShape,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (errorMessage != null) {
                    Text(errorMessage, color = Color(0xFFEF4444), fontSize = 12.sp, textAlign = TextAlign.Center, fontFamily = DMSansFamily)
                }

                // Create an Account button
                Button(
                    onClick = { focusManager.clearFocus(); onSignUp(name, email, password) },
                    enabled  = canSignUp,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape    = RoundedCornerShape(20.dp),
                    colors   = ButtonDefaults.buttonColors(
                        containerColor         = colors.Accent,
                        contentColor           = Color.Black,
                        disabledContainerColor = colors.Accent.copy(alpha = 0.4f),
                        disabledContentColor   = Color.Black.copy(alpha = 0.5f),
                    ),
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    } else {
                        Text("Create an Account", fontWeight = FontWeight.SemiBold, fontFamily = DMSansFamily, fontSize = 15.sp)
                    }
                }

                // or divider
                Row(
                    modifier          = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = colors.Stroke)
                    Text("or", color = colors.TextSecondary, fontSize = 13.sp, fontFamily = DMSansFamily)
                    HorizontalDivider(modifier = Modifier.weight(1f), color = colors.Stroke)
                }

                // Continue with Google
                OutlinedButton(
                    onClick  = onContinueWithGoogle,
                    enabled  = !isLoading,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape    = RoundedCornerShape(20.dp),
                    border   = androidx.compose.foundation.BorderStroke(1.dp, colors.Accent),
                    colors   = ButtonDefaults.outlinedButtonColors(contentColor = colors.TextPrimary),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(colors.Stroke),
                            contentAlignment = Alignment.Center,
                        ) { Text("G", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = colors.TextPrimary) }
                        Spacer(Modifier.width(10.dp))
                        Text("Continue with Google", fontWeight = FontWeight.SemiBold, fontFamily = DMSansFamily, fontSize = 15.sp)
                    }
                }

                Spacer(Modifier.height(32.dp))

                // Already have an account? Log In
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment     = Alignment.CenterVertically,
                ) {
                    Text(
                        "Already have an account? ",
                        color      = colors.TextSecondary,
                        fontSize   = 14.sp,
                        fontFamily = DMSansFamily,
                    )
                    Text(
                        "Log In",
                        color      = colors.Accent,
                        fontSize   = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = DMSansFamily,
                        modifier   = Modifier.clickable { isNewUser = false; onClearError() },
                    )
                }

                HorizontalDivider(color = colors.Stroke)

                // Legal footer with clickable links
                val uriHandler = LocalUriHandler.current
                val legalText = buildAnnotatedString {
                    append("By continuing, you agree to our ")
                    pushStringAnnotation("URL", "https://www.saviourmoney.com/privacy-policy")
                    withStyle(SpanStyle(color = colors.Accent, textDecoration = TextDecoration.Underline)) {
                        append("Privacy Policy")
                    }
                    pop()
                    append(" and ")
                    pushStringAnnotation("URL", "https://www.saviourmoney.com/terms")
                    withStyle(SpanStyle(color = colors.Accent, textDecoration = TextDecoration.Underline)) {
                        append("Terms of Service")
                    }
                    pop()
                }
                androidx.compose.foundation.text.ClickableText(
                    text  = legalText,
                    style = androidx.compose.ui.text.TextStyle(
                        color      = colors.TextSecondary,
                        fontSize   = 12.sp,
                        fontFamily = DMSansFamily,
                        textAlign  = TextAlign.Center,
                        lineHeight = 18.sp,
                    ),
                    onClick = { offset ->
                        legalText.getStringAnnotations("URL", offset, offset)
                            .firstOrNull()?.let { uriHandler.openUri(it.item) }
                    },
                )
            }
        } else {
            // ── Sign In: two-step flow + shared footer ────────────────────────
            Column(
                modifier            = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // ── Single-page Sign In form ──────────────────────────────────
                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor   = colors.Accent,
                    unfocusedBorderColor = colors.Stroke,
                    focusedTextColor     = colors.TextPrimary,
                    unfocusedTextColor   = colors.TextPrimary,
                    focusedLabelColor    = colors.Accent,
                    unfocusedLabelColor  = colors.TextSecondary,
                    cursorColor          = colors.Accent,
                )
                val fieldShape = RoundedCornerShape(14.dp)

                Text(
                    "Sign In",
                    color      = colors.TextPrimary,
                    fontSize   = 22.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = DMSansFamily,
                )
                Text(
                    "Welcome Back",
                    color      = colors.TextSecondary,
                    fontSize   = 14.sp,
                    fontFamily = DMSansFamily,
                    textAlign  = TextAlign.Center,
                )

                OutlinedTextField(
                    value         = email,
                    onValueChange = { email = it; onClearError() },
                    label         = { Text("Email", fontFamily = DMSansFamily) },
                    singleLine    = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    colors   = fieldColors,
                    shape    = fieldShape,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value         = password,
                    onValueChange = { password = it; onClearError() },
                    label         = { Text("Password", fontFamily = DMSansFamily) },
                    singleLine    = true,
                    visualTransformation = if (showPwd) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        focusManager.clearFocus()
                        if (canSubmitPassword) onSignIn(email, password)
                    }),
                    trailingIcon = {
                        IconButton(onClick = { showPwd = !showPwd }) {
                            Icon(
                                if (showPwd) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null,
                                tint = colors.TextSecondary,
                            )
                        }
                    },
                    colors   = fieldColors,
                    shape    = fieldShape,
                    modifier = Modifier.fillMaxWidth().focusRequester(passwordFocus),
                )

                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    Text(
                        "Forgot password?",
                        color      = colors.Accent,
                        fontSize   = 13.sp,
                        fontFamily = DMSansFamily,
                        fontWeight = FontWeight.Medium,
                        modifier   = Modifier.clickable { showForgot = true },
                    )
                }

                if (errorMessage != null) {
                    Text(errorMessage, color = Color(0xFFEF4444), fontSize = 12.sp, textAlign = TextAlign.Center, fontFamily = DMSansFamily)
                }

                Button(
                    onClick = { focusManager.clearFocus(); onSignIn(email, password) },
                    enabled  = canSubmitPassword,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape    = RoundedCornerShape(20.dp),
                    colors   = ButtonDefaults.buttonColors(
                        containerColor         = colors.Accent,
                        contentColor           = Color.Black,
                        disabledContainerColor = colors.Accent.copy(alpha = 0.4f),
                        disabledContentColor   = Color.Black.copy(alpha = 0.5f),
                    ),
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    } else {
                        Text("Sign In", fontWeight = FontWeight.SemiBold, fontFamily = DMSansFamily, fontSize = 15.sp)
                    }
                }

                // or divider
                Row(
                    modifier          = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = colors.Stroke)
                    Text("or", color = colors.TextSecondary, fontSize = 13.sp, fontFamily = DMSansFamily)
                    HorizontalDivider(modifier = Modifier.weight(1f), color = colors.Stroke)
                }

                // Continue with Google (golden stroke)
                OutlinedButton(
                    onClick  = onContinueWithGoogle,
                    enabled  = !isLoading,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape    = RoundedCornerShape(20.dp),
                    border   = androidx.compose.foundation.BorderStroke(1.dp, colors.Accent),
                    colors   = ButtonDefaults.outlinedButtonColors(contentColor = colors.TextPrimary),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(colors.Stroke),
                            contentAlignment = Alignment.Center,
                        ) { Text("G", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = colors.TextPrimary) }
                        Spacer(Modifier.width(10.dp))
                        Text("Continue with Google", fontWeight = FontWeight.SemiBold, fontFamily = DMSansFamily, fontSize = 15.sp)
                    }
                }

                Spacer(Modifier.height(32.dp))

                // New to Saviour? Create Account
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment     = Alignment.CenterVertically,
                ) {
                    Text(
                        "New to Saviour? ",
                        color      = colors.TextSecondary,
                        fontSize   = 14.sp,
                        fontFamily = DMSansFamily,
                    )
                    Text(
                        "Create Account",
                        color      = colors.Accent,
                        fontSize   = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = DMSansFamily,
                        modifier   = Modifier.clickable { isNewUser = true; step = SheetStep.EMAIL; onClearError() },
                    )
                }

                HorizontalDivider(color = colors.Stroke)

                // Legal footer
                val uriHandlerSignIn = LocalUriHandler.current
                val legalTextSignIn = buildAnnotatedString {
                    append("By continuing, you agree to our ")
                    pushStringAnnotation("URL", "https://www.saviourmoney.com/privacy-policy")
                    withStyle(SpanStyle(color = colors.Accent, textDecoration = TextDecoration.Underline)) {
                        append("Privacy Policy")
                    }
                    pop()
                    append(" and ")
                    pushStringAnnotation("URL", "https://www.saviourmoney.com/terms")
                    withStyle(SpanStyle(color = colors.Accent, textDecoration = TextDecoration.Underline)) {
                        append("Terms of Service")
                    }
                    pop()
                }
                androidx.compose.foundation.text.ClickableText(
                    text  = legalTextSignIn,
                    style = androidx.compose.ui.text.TextStyle(
                        color      = colors.TextSecondary,
                        fontSize   = 12.sp,
                        fontFamily = DMSansFamily,
                        textAlign  = TextAlign.Center,
                        lineHeight = 18.sp,
                    ),
                    onClick = { offset ->
                        legalTextSignIn.getStringAnnotations("URL", offset, offset)
                            .firstOrNull()?.let { uriHandlerSignIn.openUri(it.item) }
                    },
                )
            }
        }
    }
}

// ============================================================================
//  Page 1 — Chat
// ============================================================================

@Composable
private fun OnboardingPage1(isActive: Boolean) {
    val SaviourColors = LocalSaviourColors.current
    PageScaffold(
        icon = {
            Image(
                painter = painterResource(R.drawable.saviour_mark),
                contentDescription = null,
                modifier = Modifier.size(Spacing.gap7),
            )
        },
        title = buildAnnotatedString {
            append("Track expenses as ")
            withStyle(
                SpanStyle(
                    color = SaviourColors.Accent,
                    fontStyle = FontStyle.Italic,
                )
            ) { append("naturally") }
            append(" as you spend")
        },
        subtitle = "Just type things like \"chai 20\" or \"zomato 450\" and Saviour logs it instantly.",
        note = null,
    ) {
        AnimatedChatIllustration(isActive = isActive)
    }
}

private data class ChatExample(
    val userMessage: String,
    val emoji: String,
    val loggedTitle: String,
    val loggedSubtitle: String,
    val time: String,
)

@Composable
private fun AnimatedChatIllustration(isActive: Boolean) {
    val SaviourColors = LocalSaviourColors.current
    val examples = remember {
        listOf(
            ChatExample("swiggy 450", "🍔", "Logged ₹450", "Swiggy • Food", "10:45 AM"),
            ChatExample("uber 300", "🚕", "Logged ₹300", "Uber • Transport", "10:46 AM"),
        )
    }
    var index by remember { mutableIntStateOf(0) }
    var showUserBubble by remember { mutableStateOf(false) }
    var showUserTick by remember { mutableStateOf(false) }
    var showSaviourLabel by remember { mutableStateOf(false) }
    var showResponse by remember { mutableStateOf(false) }
    var showResponseTime by remember { mutableStateOf(false) }
    val current = examples[index]

    LaunchedEffect(isActive) {
        if (!isActive) return@LaunchedEffect
        while (true) {
            delay(400);  showUserBubble = true
            delay(450);  showUserTick = true
            delay(350);  showSaviourLabel = true
            delay(200);  showResponse = true
            delay(350);  showResponseTime = true
            delay(1600)
            // Fade everything out together
            showUserBubble = false
            showUserTick = false
            showSaviourLabel = false
            showResponse = false
            showResponseTime = false
            delay(450)
            index = (index + 1) % examples.size
            delay(150)
        }
    }

    GlassCard {
        // The Column reserves space for every row at all times — children only
        // animate alpha + translation (via AnimatedItem), never their layout slot.
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.xl),
        ) {
            // ----- User bubble (right aligned) -----
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                AnimatedItem(visible = showUserBubble) {
                    Column(horizontalAlignment = Alignment.End) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(SaviourColors.SendAccent)
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                        ) {
                            Text(
                                current.userMessage,
                                color = SaviourColors.TextPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        AnimatedItem(
                            visible = showUserTick,
                            enter = quickFadeIn,
                            slideOffsetDp = 0f,
                        ) {
                            Row(
                                modifier = Modifier.padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(current.time, color = SaviourColors.Muted, fontSize = 12.sp)
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = SaviourColors.Accent,
                                    modifier = Modifier.size(12.dp),
                                )
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = SaviourColors.Accent,
                                    modifier = Modifier.size(12.dp).offset(x = (-4).dp),
                                )
                            }
                        }
                    }
                }
            }

            // ----- Saviour response (left aligned) -----
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AnimatedItem(
                    visible = showSaviourLabel,
                    enter = tween(200),
                    slideOffsetDp = 0f,
                ) {
                    Text(
                        "Saviour",
                        color = SaviourColors.Accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                AnimatedItem(visible = showResponse) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(SaviourColors.PanelElevated)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(current.emoji, fontSize = 24.sp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                current.loggedTitle,
                                color = SaviourColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                current.loggedSubtitle,
                                color = SaviourColors.TextSecondary,
                                fontSize = 14.sp,
                            )
                        }
                    }
                }
                AnimatedItem(
                    visible = showResponseTime,
                    enter = quickFadeIn,
                    slideOffsetDp = 0f,
                ) {
                    Text(
                        current.time,
                        color = SaviourColors.Muted,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}

// ============================================================================
//  Page 2 — Savings
// ============================================================================

@Composable
private fun OnboardingPage2(isActive: Boolean) {
    val SaviourColors = LocalSaviourColors.current
    PageScaffold(
        icon = {
            Icon(
                Icons.Default.Search,
                contentDescription = null,
                tint = SaviourColors.Accent,
                modifier = Modifier.size(Spacing.gap6),
            )
        },
        title = buildAnnotatedString { append("Know where your money leaks") },
        subtitle = "Saviour finds saving opportunities and helps you spend smarter every month.",
        note = null,
    ) {
        AnimatedSavingsIllustration(isActive = isActive)
    }
}

private data class BudgetRowData(
    val emoji: String,
    val name: String,
    val progress: Float,
    val amount: String,
    val isOver: Boolean,
)

@Composable
private fun AnimatedSavingsIllustration(isActive: Boolean) {
    val SaviourColors = LocalSaviourColors.current
    val rows = remember {
        listOf(
            BudgetRowData("🍔", "Food", 0.84f, "₹4,920", isOver = true),
            BudgetRowData("🚕", "Transport", 0.45f, "₹1,350", isOver = false),
            BudgetRowData("🛍", "Shopping", 0.67f, "₹3,400", isOver = false),
        )
    }
    val bar0 = remember { Animatable(0f) }
    val bar1 = remember { Animatable(0f) }
    val bar2 = remember { Animatable(0f) }
    var showingInsight by remember { mutableStateOf(false) }
    var showWin by remember { mutableStateOf(false) }

    LaunchedEffect(isActive) {
        if (!isActive) return@LaunchedEffect
        while (true) {
            // --- Phase 1: budget chart ---
            showingInsight = false
            showWin = false
            bar0.snapTo(0f); bar1.snapTo(0f); bar2.snapTo(0f)
            delay(350)
            launch { bar0.animateTo(rows[0].progress, springBarFill) }
            delay(180)
            launch { bar1.animateTo(rows[1].progress, springBarFill) }
            delay(180)
            launch { bar2.animateTo(rows[2].progress, springBarFill) }
            delay(1800)

            // --- Phase 2: savings insight ---
            showingInsight = true
            delay(600)
            showWin = true
            delay(1800)

            // Reset for the next loop
            showWin = false
            delay(150)
        }
    }

    GlassCard {
        // Pin the card to a height that fits the LARGER of the two phases
        // (the savings insight). The Crossfade now swaps content inside a
        // fixed slot, so the card no longer resizes during the transition.
        // Phase 1 spreads its rows across this same height (see SpaceBetween
        // below) so neither phase ends up with empty trailing space.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .padding(20.dp),
        ) {
            Crossfade(
                targetState = showingInsight,
                animationSpec = tween(400, easing = FastOutSlowInEasing),
                label = "savings_phase",
            ) { insight ->
                if (insight) {
                    SavingsInsightContent(showWin = showWin)
                } else {
                    BudgetChartContent(rows = rows, progressList = listOf(bar0.value, bar1.value, bar2.value))
                }
            }
        }
    }
}

@Composable
private fun BudgetChartContent(rows: List<BudgetRowData>, progressList: List<Float>) {
    val SaviourColors = LocalSaviourColors.current
    // SpaceBetween distributes the header + 3 rows evenly across the fixed
    // card height. With 4 children, that means: header pinned at top, Shopping
    // at bottom, and Food/Transport spaced between — eliminating the empty
    // gutter under the last bar.
    Column(
        modifier = Modifier.fillMaxHeight(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            "BUDGET THIS MONTH",
            color = SaviourColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
        )
        rows.forEachIndexed { i, row ->
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(row.emoji, fontSize = 16.sp)
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        row.name,
                        color = SaviourColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        row.amount,
                        color = if (row.isOver) Color(0xFFFF9500) else SaviourColors.TextSecondary,
                        fontSize = 14.sp,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(Spacing.sm)
                        .clip(RoundedCornerShape(Radius.xs))
                        .background(SaviourColors.Stroke),
                ) {
                    val fillColor = if (row.isOver) Color(0xFFFF9500).copy(alpha = 0.85f) else SaviourColors.Accent
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressList[i].coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(Radius.xs))
                            .background(fillColor),
                    )
                }
            }
        }
    }
}

@Composable
private fun SavingsInsightContent(showWin: Boolean) {
    val SaviourColors = LocalSaviourColors.current
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text("You could save", color = SaviourColors.TextSecondary, fontSize = 16.sp)
            Text(
                "₹2,952",
                color = SaviourColors.Accent,
                fontSize = 48.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 52.sp,
            )
            Text("this month", color = SaviourColors.TextSecondary, fontSize = 16.sp)
        }
        HorizontalDivider(color = SaviourColors.Stroke, thickness = 1.dp)
        AnimatedItem(visible = showWin, slideOffsetDp = 8f) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Text(
                    "BIGGEST WIN",
                    color = SaviourColors.Accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(Spacing.gap5)
                            .clip(RoundedCornerShape(Radius.md))
                            .background(SaviourColors.PanelElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("🍔", fontSize = 18.sp)
                    }
                    Spacer(Modifier.width(Spacing.md))
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Text(
                            "Reduce food delivery",
                            color = SaviourColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "→ Save ₹960/mo",
                            color = SaviourColors.Accent,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
//  Page 3 — Features
// ============================================================================

@Composable
private fun OnboardingPage3(isActive: Boolean) {
    val SaviourColors = LocalSaviourColors.current
    PageScaffold(
        icon = {
            Icon(
                Icons.Default.Lock,
                contentDescription = null,
                tint = SaviourColors.Accent,
                modifier = Modifier.size(Spacing.gap6),
            )
        },
        title = buildAnnotatedString { append("Stay in control, securely") },
        subtitle = "Set category budgets, get daily summaries, and keep your expenses safely synced.",
        note = "Private by design. No bank access required.",
    ) {
        AnimatedFeaturesIllustration(isActive = isActive)
    }
}

@Composable
private fun AnimatedFeaturesIllustration(isActive: Boolean) {
    val SaviourColors = LocalSaviourColors.current
    val rowVisible = remember { mutableStateListOf(false, false, false) }
    var toggleOn by remember { mutableStateOf(false) }

    LaunchedEffect(isActive) {
        if (!isActive) return@LaunchedEffect
        while (true) {
            rowVisible[0] = false
            rowVisible[1] = false
            rowVisible[2] = false
            toggleOn = false

            delay(400); rowVisible[0] = true
            delay(300); rowVisible[1] = true
            delay(300); rowVisible[2] = true
            delay(500); toggleOn = true
            delay(2000)

            // Fade everything out together
            rowVisible[0] = false
            rowVisible[1] = false
            rowVisible[2] = false
            delay(500)
        }
    }

    GlassCard {
        Column {
            AnimatedFeatureRow(
                visible = rowVisible[0],
                icon = Icons.Default.BarChart,
                title = "Category Budgets",
                subtitle = "Set monthly limits for what matters",
                trailing = { CheckMark() },
            )
            HorizontalDivider(
                color = SaviourColors.Stroke,
                modifier = Modifier.padding(horizontal = Spacing.lg),
            )
            AnimatedFeatureRow(
                visible = rowVisible[1],
                icon = Icons.Default.Notifications,
                title = "Daily Summaries",
                subtitle = "Get a recap of your spending every day",
                trailing = { AnimatedToggle(on = toggleOn) },
            )
            HorizontalDivider(
                color = SaviourColors.Stroke,
                modifier = Modifier.padding(horizontal = Spacing.lg),
            )
            AnimatedFeatureRow(
                visible = rowVisible[2],
                icon = Icons.Default.Lock,
                title = "Secure Sync",
                subtitle = "Your data is private. No bank access required.",
                trailing = { CheckMark() },
            )
        }
    }
}

@Composable
private fun AnimatedFeatureRow(
    visible: Boolean,
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailing: @Composable () -> Unit,
) {
    val SaviourColors = LocalSaviourColors.current
    // AnimatedItem reserves the row's layout space even while invisible, so
    // the features card holds a constant height through the staggered reveal.
    AnimatedItem(visible = visible) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(Spacing.huge)
                    .clip(RoundedCornerShape(Radius.md))
                    .background(SaviourColors.SendAccent.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = SaviourColors.Accent,
                    modifier = Modifier.size(Spacing.lg),
                )
            }
            Spacer(Modifier.width(Spacing.md))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
            ) {
                Text(
                    title,
                    color = SaviourColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    subtitle,
                    color = SaviourColors.TextSecondary,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.width(Spacing.sm))
            trailing()
        }
    }
}

@Composable
private fun CheckMark() {
    val SaviourColors = LocalSaviourColors.current
    Icon(
        Icons.Default.Check,
        contentDescription = null,
        tint = SaviourColors.Accent,
        modifier = Modifier.size(Spacing.lg),
    )
}

@Composable
private fun AnimatedToggle(on: Boolean) {
    val SaviourColors = LocalSaviourColors.current
    val trackColor by animateColorAsState(
        targetValue = if (on) SaviourColors.Accent else Color.White.copy(alpha = 0.18f),
        animationSpec = tween(Motion.durationMedium2, easing = Motion.emphasized),
        label = "toggle_track",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (on) Spacing.md else -Spacing.md,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 700f),
        label = "toggle_thumb",
    )
    Box(
        modifier = Modifier
            .width(Spacing.gap5)
            .height(Spacing.xxl)
            .clip(RoundedCornerShape(Radius.md))
            .background(trackColor),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(Spacing.xl)
                .offset(x = thumbOffset)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

// ============================================================================
//  Shared page scaffold + glass card
// ============================================================================

@Composable
private fun PageScaffold(
    icon: @Composable () -> Unit,
    title: androidx.compose.ui.text.AnnotatedString,
    subtitle: String,
    note: String?,
    illustration: @Composable () -> Unit,
) {
    val SaviourColors = LocalSaviourColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(40.dp))
        icon()
        Spacer(Modifier.height(28.dp))
        Text(
            title,
            color = SaviourColors.TextPrimary,
            fontSize = 34.sp,
            lineHeight = 40.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            subtitle,
            color = SaviourColors.TextSecondary,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            textAlign = TextAlign.Center,
        )
        if (note != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                note,
                color = SaviourColors.Accent.copy(alpha = 0.75f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
        } else {
            Spacer(Modifier.height(40.dp))
        }
        illustration()
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun GlassCard(content: @Composable () -> Unit) {
    val SaviourColors = LocalSaviourColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SaviourColors.Panel,
        border = BorderStroke(1.dp, SaviourColors.Accent.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        content()
    }
}
