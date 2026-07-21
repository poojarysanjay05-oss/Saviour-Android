package com.expensetracker.saviour

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.core.view.WindowCompat
import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.services.AuthService
import com.expensetracker.saviour.data.services.NotificationService
import com.expensetracker.saviour.data.sms.ExpenseSuggestionService
import com.expensetracker.saviour.ui.screens.AddExpenseScreen
import com.expensetracker.saviour.ui.screens.BudgetEditSheet
import com.expensetracker.saviour.ui.screens.BudgetSettingsScreen
import com.expensetracker.saviour.ui.screens.ChatHomeScreen
import com.expensetracker.saviour.ui.screens.ChatViewModel
import com.expensetracker.saviour.ui.screens.ExpensesScreen
import com.expensetracker.saviour.ui.screens.LoginScreen
import com.expensetracker.saviour.ui.screens.MoneyCoachScreen
import com.expensetracker.saviour.ui.screens.OnboardingScreen
import com.expensetracker.saviour.ui.screens.ProfileScreen
import com.expensetracker.saviour.ui.screens.PrivacyPolicyScreen
import com.expensetracker.saviour.ui.screens.CategoryCustomisationScreen
import com.expensetracker.saviour.ui.screens.CancellationScreen
import com.expensetracker.saviour.ui.screens.CancellationStats
import com.expensetracker.saviour.ui.screens.SmsReviewScreen
import com.expensetracker.saviour.ui.screens.SubscriptionScreen
import com.expensetracker.saviour.ui.screens.TransactionsScreen
import com.expensetracker.saviour.ui.screens.VerificationPendingScreen
import com.expensetracker.saviour.ui.screens.WalkthroughOverlay
import com.expensetracker.saviour.ui.theme.SaviourColors
import com.expensetracker.saviour.ui.components.SaviourBottomSheet
import com.expensetracker.saviour.ui.theme.SaviourTheme
import com.expensetracker.saviour.data.services.InAppUpdateManager
import kotlinx.coroutines.launch
import com.expensetracker.saviour.ui.theme.LocalSaviourColors
import com.expensetracker.saviour.data.stores.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {

    private val onboardingKey = "hasSeenOnboarding"

    // Suggestion state set by the Auto Detect Transactions notification "Add" tap.
    // Observed by MainTabs to pre-fill AddExpenseScreen.
    var pendingSuggestionAmount     by mutableStateOf<String?>(null)
    var pendingSuggestionTitle       by mutableStateOf<String?>(null)
    var pendingSuggestionCategoryId  by mutableStateOf<String?>(null)

    // In-app update — true when a flexible update download is complete and
    // ready to install. Observed by MainTabs to show the "Restart" snackbar.
    var updateDownloaded by mutableStateOf(false)

    // Constructed in onCreate so registerForActivityResult is called at the
    // right time (before the activity is started).
    private lateinit var inAppUpdateManager: InAppUpdateManager

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val app = application as SaviourApplication

        // Must be created before super.onCreate completes so the internal
        // ActivityResultLauncher is registered at the correct lifecycle stage.
        inAppUpdateManager = InAppUpdateManager(this) { updateDownloaded = true }

        splashScreen.setKeepOnScreenCondition {
            app.authService.isCheckingAuth
        }

        app.authService.startListening()
        requestPermissionsIfNeeded()
        handleAuthIntent(intent)
        handleSuggestionIntent(intent) // cold-start from notification tap

        setContent {
            val activeTheme by app.personalizationStore.theme.collectAsState()
            SaviourTheme(appTheme = activeTheme) {
                Root(app = app, hasSeenOnboardingInit = readOnboardingFlag())
            }
        }
    }

    override fun onResume() {
        super.onResume()
        inAppUpdateManager.onResume()
    }

    override fun onPause() {
        super.onPause()
        inAppUpdateManager.onPause()
    }

    /** Completes a downloaded flexible update and restarts the app. */
    fun completeAppUpdate() {
        inAppUpdateManager.completeFlexibleUpdate()
    }

    /** Called when the app is already running (singleTop) and the user taps Edit/the notification. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAuthIntent(intent)
        handleSuggestionIntent(intent)
    }

    private fun handleAuthIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        lifecycleScope.launch {
            (application as SaviourApplication).authService.handleEmailActionLink(uri)
        }
    }

    private fun handleSuggestionIntent(intent: Intent?) {
        if (intent?.action != ExpenseSuggestionService.ACTION_ADD_EXPENSE) return
        pendingSuggestionAmount     = intent.getStringExtra(ExpenseSuggestionService.EXTRA_AMOUNT)
        pendingSuggestionTitle      = intent.getStringExtra(ExpenseSuggestionService.EXTRA_TITLE)
        pendingSuggestionCategoryId = intent.getStringExtra(ExpenseSuggestionService.EXTRA_CATEGORY_ID)
        // Dismiss the source notification so it doesn't linger after the user taps Edit/tap
        intent.getStringExtra(ExpenseSuggestionService.EXTRA_NOTIF_ID)?.toIntOrNull()?.let { id ->
            val nm = androidx.core.content.ContextCompat.getSystemService(this, android.app.NotificationManager::class.java)
            nm?.cancel(id)
        }
    }

    private fun readOnboardingFlag(): Boolean =
        getSharedPreferences("saviour_prefs", MODE_PRIVATE).getBoolean(onboardingKey, false)

    fun setOnboardingFlag() =
        getSharedPreferences("saviour_prefs", MODE_PRIVATE).edit().putBoolean(onboardingKey, true).apply()

    fun readWalkthroughFlag(): Boolean =
        getSharedPreferences("saviour_prefs", MODE_PRIVATE).getBoolean("hasSeenWalkthrough", false)

    fun setWalkthroughFlag() =
        getSharedPreferences("saviour_prefs", MODE_PRIVATE).edit().putBoolean("hasSeenWalkthrough", true).apply()

    private fun requestPermissionsIfNeeded() {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        // RECEIVE_SMS is requested on-demand in ProfileScreen when the user opts in.
        // READ_SMS is intentionally NOT requested — we never query the SMS inbox.

        val toRequest = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (toRequest.isNotEmpty()) {
            registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
                if (results[Manifest.permission.POST_NOTIFICATIONS] == true) {
                    NotificationService.scheduleDailySpendSummary(this)
                }
            }.launch(toRequest.toTypedArray())
        } else {
            NotificationService.scheduleDailySpendSummary(this)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Root(app: SaviourApplication, hasSeenOnboardingInit: Boolean) {
    val SaviourColors = LocalSaviourColors.current
    val activity = LocalContext.current as MainActivity
    val auth: AuthService = app.authService
    val scope = rememberCoroutineScope()

    var hasSeenOnboarding by rememberSaveable { mutableStateOf(hasSeenOnboardingInit) }

    val chatViewModel = remember {
        ChatViewModel(
            application = app,
            syncService = app.syncService,
            expenseStore = app.expenseStore,
            categoryStore = app.categoryStore,
            subscriptionStore = app.subscriptionStore,
            personalizationStore = app.personalizationStore,
        )
    }

    when {
        auth.isSignedIn && !auth.isEmailVerified -> {
            // Poll silently every 3 s — app transitions automatically once the link is clicked.
            LaunchedEffect(Unit) {
                while (true) {
                    kotlinx.coroutines.delay(3_000)
                    auth.reloadUserSilent()
                }
            }
            VerificationPendingScreen(
                email                 = auth.email,
                isLoading             = auth.isLoading,
                errorMessage          = auth.errorMessage,
                verificationEmailSent = auth.verificationEmailSent,
                onResendEmail         = { scope.launch { auth.resendVerificationEmail() } },
                onSignOut             = { auth.signOut(); auth.errorMessage = null; app.personalizationStore.setTheme(AppTheme.CLASSIC) },
            )
        }
        auth.isSignedIn -> {
            // First-time wiring after auth becomes available
            LaunchedEffect(auth.user?.uid) {
                val uid = auth.user?.uid ?: return@LaunchedEffect
                app.expenseStore.configureForUser(uid)
                app.categoryStore.configureForUser(uid)
                com.expensetracker.saviour.data.services.AIService.fetchRemoteKey()
                val cloud = app.syncService.fetchAll(app.categoryStore.customCategories)
                if (cloud.isNotEmpty()) app.expenseStore.replaceExpensesFromCloud(cloud)
                app.syncService.startExpenseListener(uid, app.categoryStore.customCategories) { list ->
                    app.expenseStore.replaceExpensesFromCloud(list)
                }
                app.syncService.onAuthError = {
                    auth.signOut()
                    app.personalizationStore.setTheme(AppTheme.CLASSIC)
                }
                app.expenseStore.categoryBudgets.putAll(app.syncService.fetchCategoryBudgets())
            }
            MainTabs(app, chatViewModel)
        }
        !hasSeenOnboarding -> OnboardingScreen(
            isAuthenticating = auth.isLoading,
            errorMessage = auth.errorMessage,
            onClearError = { auth.errorMessage = null },
            onSignInWithEmail = { email, password ->
                scope.launch {
                    auth.signInWithEmail(email, password)
                    if (auth.isSignedIn) {
                        activity.setOnboardingFlag()
                        hasSeenOnboarding = true
                    }
                }
            },
            onSignUpWithEmail = { name, email, password ->
                scope.launch {
                    auth.signUpWithEmail(name, email, password)
                    // isSignedIn is true even before verification — mark onboarding done
                    // so the user lands on VerificationPendingScreen, not back here.
                    if (auth.isSignedIn) {
                        activity.setOnboardingFlag()
                        hasSeenOnboarding = true
                    }
                }
            },
            onForgotPassword = { email -> scope.launch { auth.sendPasswordResetEmail(email) } },
            onContinueWithGoogle = {
                scope.launch {
                    auth.signInWithGoogle(activity)
                    if (auth.isSignedIn) {
                        activity.setOnboardingFlag()
                        hasSeenOnboarding = true
                    }
                }
            },
        )
        else -> LoginScreen(
            isLoading = auth.isLoading,
            errorMessage = auth.errorMessage,
            onContinueWithGoogle = { scope.launch { auth.signInWithGoogle(activity) } },
            onSignInWithEmail = { email, password -> scope.launch { auth.signInWithEmail(email, password) } },
            onSignUpWithEmail = { name, email, password -> scope.launch { auth.signUpWithEmail(name, email, password) } },
            onForgotPassword = { email -> scope.launch { auth.sendPasswordResetEmail(email) } },
            onClearError = { auth.errorMessage = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainTabs(app: SaviourApplication, chatViewModel: ChatViewModel) {
    val SaviourColors = LocalSaviourColors.current
    val activity = LocalContext.current as MainActivity
    val appTheme = com.expensetracker.saviour.ui.theme.LocalAppTheme.current
    val isGenZ = appTheme == com.expensetracker.saviour.data.stores.AppTheme.GENZ
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showBudgets by rememberSaveable { mutableStateOf(false) }
    // Held here (not inside BudgetSettingsScreen) to avoid a nested ModalBottomSheet.
    // BudgetSettingsScreen calls onEditCategory; we open the sheet at the top level.
    var budgetEditCategory by remember { mutableStateOf<Category?>(null) }
    var showCategoryCustomisation by rememberSaveable { mutableStateOf(false) }
    val profileListState = androidx.compose.foundation.lazy.rememberLazyListState()
    var showPrivacyPolicy by rememberSaveable { mutableStateOf(false) }
    var showTransactions by rememberSaveable { mutableStateOf(false) }
    var showMoneyCoach by rememberSaveable { mutableStateOf(false) }
    var showSmsReview by rememberSaveable { mutableStateOf(false) }
    val smsQueue by app.smsReviewFlow.collectAsState()
    var showSubscription by rememberSaveable { mutableStateOf(false) }
    var showCancellation by rememberSaveable { mutableStateOf(false) }
    var showAddExpense by rememberSaveable { mutableStateOf(false) }

    var showWalkthrough by rememberSaveable { mutableStateOf<Boolean>(!activity.readWalkthroughFlag()) }

    val isPro by app.subscriptionStore.isPro.collectAsState()
    val subscriptionPlan by app.subscriptionStore.subscriptionPlan.collectAsState()
    val isMonthlySubscriber = isPro && subscriptionPlan == "monthly"
    val isAnnualSubscriber = isPro && subscriptionPlan == "annual"
    val onShowSubscription: () -> Unit = { showSubscription = true }

    // Stats for the annual subscriber card
    val annualSubStats = remember(app.expenseStore.expenses.size) {
        val monthStart = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.DAY_OF_MONTH, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val monthExpenses = app.expenseStore.expenses.filter {
            it.createdAtEpochMs >= monthStart && it.type == com.expensetracker.saviour.data.models.TransactionType.expense
        }
        val opportunities = com.expensetracker.saviour.data.coach.SavingsCoachEngine
            .getOpportunities(app.expenseStore.expenses.toList())
        val totalSaving = opportunities.fold(java.math.BigDecimal.ZERO) { acc, o -> acc + o.potentialSaving }
        Triple(
            totalSaving,
            monthExpenses.size,
            opportunities.size,
        )
    }

    // Stats for the cancellation retention screen (last 30 days)
    val cancellationStats = remember(app.expenseStore.expenses.size, app.expenseStore.categoryBudgets.size) {
        val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        val recentExpenses = app.expenseStore.expenses.filter {
            it.createdAtEpochMs >= thirtyDaysAgo &&
                it.type == com.expensetracker.saviour.data.models.TransactionType.expense
        }
        val totalTracked = recentExpenses.fold(java.math.BigDecimal.ZERO) { acc, e -> acc + e.amount }
        val opportunities = com.expensetracker.saviour.data.coach.SavingsCoachEngine
            .getOpportunities(app.expenseStore.expenses.toList())
        val savingsAmount = opportunities.fold(java.math.BigDecimal.ZERO) { acc, o -> acc + o.potentialSaving }
        val budgetCount = app.expenseStore.categoryBudgets.count { (_, v) -> v > 0 }
        CancellationStats(
            totalTracked     = totalTracked,
            transactionCount = recentExpenses.size,
            savingsAmount    = savingsAmount,
            budgetCount      = budgetCount,
            aiInsightCount   = opportunities.size,
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }

    // Auto Detect Transactions — open AddExpense when user taps "Add" in suggestion notification
    LaunchedEffect(activity.pendingSuggestionAmount) {
        if (activity.pendingSuggestionAmount != null) {
            showAddExpense = true
        }
    }

    // In-app update — show a non-disruptive snackbar when a flexible update
    // has finished downloading in the background.
    LaunchedEffect(activity.updateDownloaded) {
        if (activity.updateDownloaded) {
            val result = snackbarHostState.showSnackbar(
                message = "Update ready",
                actionLabel = "Restart",
                duration = SnackbarDuration.Indefinite,
            )
            if (result == SnackbarResult.ActionPerformed) {
                activity.completeAppUpdate()
            }
        }
    }

    // Post-onboarding trial offer — show once the walkthrough has been dismissed.
    // Keying on showWalkthrough means this block re-runs when the walkthrough closes.
    LaunchedEffect(showWalkthrough) {
        if (showWalkthrough) return@LaunchedEffect // wait until walkthrough is done
        if (!app.subscriptionStore.hasUsedTrial && !app.subscriptionStore.isPro.value) {
            kotlinx.coroutines.delay(800) // let the main screen settle first
            app.subscriptionStore.markTrialUsed()
            showSubscription = true
        }
    }

    // Observe paywall requests from ChatViewModel (AI limit / SMS gate)
    LaunchedEffect(chatViewModel.paywallRequested) {
        if (chatViewModel.paywallRequested) {
            showSubscription = true
            chatViewModel.paywallRequested = false
        }
    }

    // ── Back-press handling ───────────────────────────────────────────────────
    // Priority order (highest first): overlays → sheets → sub-screens → tabs → exit
    val anyOverlayOpen = showAddExpense || showSubscription || showSmsReview ||
            showCancellation || app.expenseStore.isRecordingVoice
    val anySheetOpen   = showMoneyCoach || showBudgets || showCategoryCustomisation ||
            budgetEditCategory != null
    val anySubScreen   = showTransactions || showPrivacyPolicy

    BackHandler(enabled = anyOverlayOpen || anySheetOpen || anySubScreen || tab != 0) {
        when {
            showAddExpense              -> { showAddExpense = false }
            showSmsReview               -> { showSmsReview = false }
            showCancellation            -> { showCancellation = false }
            showSubscription            -> { showSubscription = false }
            app.expenseStore.isRecordingVoice -> { app.expenseStore.isRecordingVoice = false }
            showMoneyCoach              -> { showMoneyCoach = false }
            // Dismiss the budget edit sheet before the budget list screen
            budgetEditCategory != null  -> { budgetEditCategory = null }
            showBudgets                 -> { showBudgets = false }
            showCategoryCustomisation   -> { showCategoryCustomisation = false }
            showTransactions            -> { showTransactions = false }
            showPrivacyPolicy           -> { showPrivacyPolicy = false }
            tab != 0                    -> { tab = 0 }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0), // we handle insets manually in bottomBar
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            androidx.compose.animation.AnimatedVisibility(
                visible = !app.expenseStore.isRecordingVoice && !showSubscription,
                enter = slideInVertically(animationSpec = com.expensetracker.saviour.ui.theme.Motion.springSpatialDefaultIO) { it } + fadeIn(),
                exit = slideOutVertically(animationSpec = com.expensetracker.saviour.ui.theme.Motion.springSpatialDefaultIO) { it } + fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()   // lifts the pill above the system nav bar
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(32.dp),
                        color = if (isGenZ) Color.White else SaviourColors.Panel,
                        modifier = Modifier.fillMaxWidth().height(72.dp),
                        shadowElevation = 8.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceAround
                        ) {
                            // Chat
                            NavItem(
                                selected = tab == 0,
                                onClick = { tab = 0 },
                                icon = Icons.Default.Chat,
                                label = "Chat"
                            )
                            // Analytics
                            NavItem(
                                selected = tab == 1,
                                onClick = { tab = 1 },
                                icon = Icons.Default.BarChart,
                                label = "Analytics"
                            )
                            // Profile
                            NavItem(
                                selected = tab == 2,
                                onClick = { tab = 2 },
                                icon = Icons.Default.Person,
                                label = "Profile"
                            )
                        }
                    }
                }
            }
        },
    ) { pad ->
        val onNavigateToChat = {
            tab = 0
            showBudgets = false
            showCategoryCustomisation = false
            showPrivacyPolicy = false
            showTransactions = false
            showMoneyCoach = false
        }

        androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
            // ── Tab content ───────────────────────────────────────────────
            when {
                tab == 0 -> ChatHomeScreen(
                    messages = app.expenseStore.messages,
                    isAssistantTyping = app.expenseStore.isAssistantTyping,
                    expenseStore = app.expenseStore,
                    categoryStore = app.categoryStore,
                    scaffoldPadding = pad,
                    onSend = { chatViewModel.handleInput(it) },
                    onClear = { app.expenseStore.clearChat() },
                    onRemoveChips = { app.expenseStore.removeActionChips(it) },
                    pendingMessage = app.expenseStore.pendingChatMessage,
                    onClearPendingMessage = { app.expenseStore.pendingChatMessage = null },
                    onReceiptScanned = { chatViewModel.handleScannedReceipt(it) },
                    onAddManually = { showAddExpense = true },
                    onDeleteUserMessage = { app.expenseStore.deleteUserMessageThread(it) },
                    userName = app.authService.displayName,
                )
                else -> Box(modifier = Modifier.padding(pad)) {
                    when {
                        tab == 1 -> {
                            if (showTransactions) {
                                TransactionsScreen(app.expenseStore, app.categoryStore, onBack = { showTransactions = false }, onNavigateToChat = onNavigateToChat)
                            } else {
                                ExpensesScreen(
                                    store = app.expenseStore,
                                    categoryStore = app.categoryStore,
                                    categoryColorStore = app.categoryColorStore,
                                    categoryEmojiStore = app.categoryEmojiStore,
                                    syncService = app.syncService,
                                    onShowAll = { showTransactions = true },
                                    onNavigateToChat = onNavigateToChat,
                                    onOpenMoneyCoach = { showMoneyCoach = true },
                                    onInsightCardClick = { prompt ->
                                        app.expenseStore.pendingChatMessage = prompt
                                        onNavigateToChat()
                                    },
                                    isPro = isPro,
                                    onShowSubscription = onShowSubscription,
                                    onSubscribePlan = { plan ->
                                        scope.launch {
                                            app.billingService.launchPurchaseFlow(
                                                activity,
                                                if (plan == "annual") com.expensetracker.saviour.data.services.BillingService.Plan.ANNUAL
                                                else com.expensetracker.saviour.data.services.BillingService.Plan.MONTHLY
                                            )
                                        }
                                    },
                                    pendingSmsCount = smsQueue.size,
                                    onReviewSms = { showSmsReview = true },
                                )
                            }
                            if (showMoneyCoach) {
                                SaviourBottomSheet(onDismiss = { showMoneyCoach = false }, dragHandle = {}) {
                                    MoneyCoachScreen(
                                        store = app.expenseStore,
                                        syncService = app.syncService,
                                        userName = app.authService.displayName,
                                        onDismiss = { showMoneyCoach = false },
                                        onNavigateToBudget = { catId ->
                                            showMoneyCoach = false
                                            tab = 2
                                            showBudgets = true
                                            app.expenseStore.pendingBudgetCategoryId = catId
                                        },
                                        onNavigateToChat = { prompt ->
                                            showMoneyCoach = false
                                            onNavigateToChat()
                                            app.expenseStore.pendingChatMessage = prompt
                                        }
                                    )
                                }
                            }
                        }
                        tab == 2 -> {
                            when {
                                showBudgets -> BudgetSettingsScreen(
                                    store = app.expenseStore,
                                    categoryStore = app.categoryStore,
                                    syncService = app.syncService,
                                    onBack = { showBudgets = false },
                                    onEditCategory = { budgetEditCategory = it },
                                )
                                showCategoryCustomisation -> CategoryCustomisationScreen(app.categoryStore, app.categoryColorStore, onBack = { showCategoryCustomisation = false })
                                showPrivacyPolicy -> PrivacyPolicyScreen(onBack = { showPrivacyPolicy = false })
                                else -> ProfileScreen(
                                    auth = app.authService,
                                    store = app.expenseStore,
                                    isPro = isPro,
                                    listState = profileListState,
                                    onOpenBudgets = { showBudgets = true },
                                    onOpenCategoryCustomisation = { showCategoryCustomisation = true },
                                    onOpenPrivacyPolicy = { showPrivacyPolicy = true },
                                    onOpenSubscription = { showSubscription = true },
                                    onSignOut = { app.authService.signOut(); app.personalizationStore.setTheme(AppTheme.CLASSIC) },
                                    personalizationStore = app.personalizationStore,
                                )
                            }
                        }
                    }
                }
            }

        }

        // ── Budget edit sheet (top-level — avoids nested ModalBottomSheet) ──
        if (budgetEditCategory != null) {
            val cat = budgetEditCategory!!
            SaviourBottomSheet(onDismiss = { budgetEditCategory = null }) {
                BudgetEditSheet(
                    category = cat,
                    currentBudget = app.expenseStore.categoryBudgets[cat.id],
                    expenses = app.expenseStore.expenses.toList(),
                    onDismiss = { budgetEditCategory = null },
                    onSave = { amount ->
                        app.expenseStore.categoryBudgets[cat.id] = amount
                        scope.launch { runCatching { app.syncService.saveCategoryBudget(cat.id, amount) } }
                        budgetEditCategory = null
                    },
                    onRemove = {
                        app.expenseStore.categoryBudgets.remove(cat.id)
                        scope.launch { runCatching { app.syncService.removeCategoryBudget(cat.id) } }
                        budgetEditCategory = null
                    },
                )
            }
        }

        // ── Add Expense bottom sheet ──────────────────────────────────────
        if (showAddExpense) {
            // Capture suggestion data at the time the sheet opens; clear after dismiss
            val initAmount = activity.pendingSuggestionAmount ?: ""
            val initTitle  = activity.pendingSuggestionTitle  ?: ""
            val initCategory = activity.pendingSuggestionCategoryId?.let { catId ->
                (Category.allBuiltIn + app.categoryStore.customCategories).firstOrNull { it.id == catId }
            }
            val clearSuggestion = {
                activity.pendingSuggestionAmount     = null
                activity.pendingSuggestionTitle      = null
                activity.pendingSuggestionCategoryId = null
            }
            SaviourBottomSheet(
                onDismiss = { showAddExpense = false; clearSuggestion() },
                dragHandle = {},
            ) {
                AddExpenseScreen(
                    store = app.expenseStore,
                    categoryStore = app.categoryStore,
                    onBack = { showAddExpense = false; clearSuggestion() },
                    isPro = isPro,
                    onShowSubscription = onShowSubscription,
                    initialAmount   = initAmount,
                    initialTitle    = initTitle,
                    initialCategory = initCategory,
                )
            }
        }

    } // end Scaffold content lambda

    // ── Subscription sheet overlay — animated independently of Scaffold ───

    // 1. Scrim: fades in/out
    androidx.compose.animation.AnimatedVisibility(
        visible = showSubscription,
        enter = fadeIn(animationSpec = tween(300)),
        exit  = fadeOut(animationSpec = tween(300)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    indication = null,
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                ) { showSubscription = false },
        )
    }

    // 2. Sheet: slides up/down with a spring entrance, smooth ease-out exit
    androidx.compose.animation.AnimatedVisibility(
        visible = showSubscription,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(
            initialOffsetY = { fullHeight -> fullHeight },
            animationSpec = spring(
                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                stiffness    = androidx.compose.animation.core.Spring.StiffnessMediumLow,
            ),
        ) + fadeIn(tween(200)),
        exit  = slideOutVertically(
            targetOffsetY  = { fullHeight -> fullHeight },
            animationSpec  = tween(280, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        ) + fadeOut(tween(200)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)),
        ) {
            SubscriptionScreen(
                onClose = { showSubscription = false },
                isMonthlySubscriber = isMonthlySubscriber,
                isAnnualSubscriber = isAnnualSubscriber,
                annualSavingsAmount = annualSubStats.first,
                annualTransactionCount = annualSubStats.second,
                annualPatternsCount = annualSubStats.third,
                onCancelRequest = {
                    showSubscription = false
                    showCancellation = true
                },
                onSubscribe = { plan ->
                    scope.launch {
                        app.billingService.launchPurchaseFlow(
                            activity,
                            if (plan == "annual") com.expensetracker.saviour.data.services.BillingService.Plan.ANNUAL
                            else com.expensetracker.saviour.data.services.BillingService.Plan.MONTHLY
                        )
                        showSubscription = false
                    }
                },
            )
        }
    }

    // ── Cancellation retention sheet ──────────────────────────────────────────

    // Scrim
    androidx.compose.animation.AnimatedVisibility(
        visible = showCancellation,
        enter = fadeIn(animationSpec = tween(300)),
        exit  = fadeOut(animationSpec = tween(300)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    indication = null,
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                ) { showCancellation = false },
        )
    }

    // Sheet
    androidx.compose.animation.AnimatedVisibility(
        visible = showCancellation,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = spring(
                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                stiffness    = androidx.compose.animation.core.Spring.StiffnessMediumLow,
            ),
        ) + fadeIn(tween(200)),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = tween(280, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        ) + fadeOut(tween(200)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)),
        ) {
            CancellationScreen(
                stats = cancellationStats,
                onKeep = { showCancellation = false },
                onContinueCancel = {
                    showCancellation = false
                    val uri = android.net.Uri.parse(
                        "https://play.google.com/store/account/subscriptions?package=${activity.packageName}"
                    )
                    activity.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri))
                },
                onClose = { showCancellation = false },
            )
        }
    }

    // ── SMS review overlay (full-screen, shown when user taps the Analytics banner) ─
    // Note: do NOT auto-dismiss when smsQueue drains — SmsReviewScreen shows its own
    // success screen and calls onDismiss when the user taps "Go to Home".
    androidx.compose.animation.AnimatedVisibility(
        visible = showSmsReview,
        enter = fadeIn(tween(220)) + slideInVertically(initialOffsetY = { it / 6 }),
        exit  = fadeOut(tween(220)),
    ) {
        SmsReviewScreen(
            drafts   = smsQueue,
            onAccept = { draft ->
                val expense = com.expensetracker.saviour.data.models.Expense(
                    title            = draft.title,
                    amount           = draft.amount,
                    category         = draft.category,
                    type             = com.expensetracker.saviour.data.models.TransactionType.expense,
                    createdAtEpochMs = System.currentTimeMillis(),
                )
                app.expenseStore.addExpense(expense)
                app.dequeueSmsReview(draft.id)
            },
            onSkip             = { draft -> app.dequeueSmsReview(draft.id) },
            onDismiss          = { showSmsReview = false },
            categoryColorStore = app.categoryColorStore,
        )
    }

    // ── First-launch walkthrough overlay ─────────────────────────────────────
    // Shown once after the user first signs in. Dismissed via Skip or "Let's go!".
    // The subscription trial offer is delayed until after this overlay closes.
    if (showWalkthrough) {
        WalkthroughOverlay(onDismiss = {
            showWalkthrough = false
            activity.setWalkthroughFlag()
        })
    }

    } // end outer Box
}

@Composable
private fun NavItem(
    selected: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String
) {
    val SaviourColors = LocalSaviourColors.current
    val isGenZ = com.expensetracker.saviour.ui.theme.LocalAppTheme.current ==
                 com.expensetracker.saviour.data.stores.AppTheme.GENZ
    // In GenZ theme the pill is white, so selected = blue pill + white icon,
    // unselected = no pill + blue icon/label
    val selectedIconBg   = if (isGenZ) SaviourColors.Background else SaviourColors.Accent
    val selectedIconTint = if (isGenZ) Color.White              else SaviourColors.onAccent
    val unselectedTint   = if (isGenZ) SaviourColors.Background else SaviourColors.Muted
    val selectedLabel    = if (isGenZ) SaviourColors.Background else SaviourColors.TextPrimary
    val unselectedLabel  = if (isGenZ) SaviourColors.Background.copy(alpha = 0.5f) else SaviourColors.TextSecondary

    Column(
        modifier = Modifier
            .width(72.dp)
            .fillMaxHeight()
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 56.dp, height = 32.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (selected) selectedIconBg else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) selectedIconTint else unselectedTint,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            color = if (selected) selectedLabel else unselectedLabel,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
