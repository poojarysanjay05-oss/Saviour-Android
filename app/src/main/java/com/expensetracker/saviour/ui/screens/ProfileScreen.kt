package com.expensetracker.saviour.ui.screens

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.Image
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.saviour.data.models.CurrencyFormatter
import com.expensetracker.saviour.data.models.TransactionType
import com.expensetracker.saviour.data.services.AuthService
import com.expensetracker.saviour.data.services.NotificationService
import com.expensetracker.saviour.data.services.SMSReceiver
import com.expensetracker.saviour.data.stores.ExpenseStore
import com.expensetracker.saviour.R
import com.expensetracker.saviour.ui.theme.PTSerifFamily
import com.expensetracker.saviour.ui.theme.SaviourColors
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import com.expensetracker.saviour.ui.theme.LocalSaviourColors

private const val PREFS_NAME = "saviour_prefs"
private const val PREF_DAILY_SUMMARY_ENABLED = "dailySummaryEnabled"
private const val PREF_DAILY_SUMMARY_HOUR = "dailySummaryHour"
private const val PREF_DAILY_SUMMARY_MINUTE = "dailySummaryMinute"

@Composable
fun ProfileScreen(
    auth: AuthService,
    store: ExpenseStore,
    isPro: Boolean = false,
    listState: LazyListState = LazyListState(),
    onOpenBudgets: () -> Unit,
    onOpenCategoryCustomisation: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenSubscription: () -> Unit = {},
    onSignOut: () -> Unit,
    personalizationStore: com.expensetracker.saviour.data.stores.PersonalizationStore? = null,
) {
    val SaviourColors = LocalSaviourColors.current
    val context = LocalContext.current
    val scope   = rememberCoroutineScope()
    val prefs   = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    // ----- Edit profile state -----
    var showEditNameDialog by remember { mutableStateOf(false) }
    var editNameValue by remember { mutableStateOf("") }
    var localPhotoUri by remember {
        mutableStateOf(prefs.getString("profilePhotoUri", null)?.let { Uri.parse(it) })
    }
    // Incremented on every pick to bust Coil's memory cache.
    var photoVersion by remember { mutableIntStateOf(0) }
    var showPhotoOptions by remember { mutableStateOf(false) }

    // Photo picker — requests persistent read permission so URI survives restarts.
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            localPhotoUri = uri
            photoVersion++
            prefs.edit().putString("profilePhotoUri", uri.toString()).apply()
        }
    }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest  = { showEditNameDialog = false },
            containerColor    = SaviourColors.PanelElevated,
            titleContentColor = SaviourColors.TextPrimary,
            textContentColor  = SaviourColors.TextSecondary,
            title = {
                Text("Edit name", fontWeight = FontWeight.Bold,
                    color = SaviourColors.TextPrimary)
            },
            text = {
                OutlinedTextField(
                    value         = editNameValue,
                    onValueChange = { editNameValue = it },
                    label         = { Text("Display name") },
                    singleLine    = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor   = SaviourColors.Accent,
                        unfocusedBorderColor = SaviourColors.Stroke,
                        focusedTextColor     = SaviourColors.TextPrimary,
                        unfocusedTextColor   = SaviourColors.TextPrimary,
                        focusedLabelColor    = SaviourColors.Accent,
                        unfocusedLabelColor  = SaviourColors.TextSecondary,
                        cursorColor          = SaviourColors.Accent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = editNameValue.trim()
                        if (name.isNotEmpty()) {
                            scope.launch { auth.updateProfile(displayName = name) }
                        }
                        showEditNameDialog = false
                    }
                ) {
                    Text("Save", color = SaviourColors.Accent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) {
                    Text("Cancel", color = SaviourColors.TextSecondary)
                }
            },
        )
    }

    // ----- Photo options dialog -----
    if (showPhotoOptions) {
        AlertDialog(
            onDismissRequest  = { showPhotoOptions = false },
            containerColor    = SaviourColors.PanelElevated,
            titleContentColor = SaviourColors.TextPrimary,
            title = { Text("Profile photo", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            showPhotoOptions = false
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "Change photo",
                            color     = SaviourColors.TextPrimary,
                            modifier  = Modifier.fillMaxWidth(),
                        )
                    }
                    if (localPhotoUri != null) {
                        TextButton(
                            onClick = {
                                showPhotoOptions = false
                                localPhotoUri = null
                                photoVersion++
                                prefs.edit().remove("profilePhotoUri").apply()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "Remove photo",
                                color    = SaviourColors.Coral,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPhotoOptions = false }) {
                    Text("Cancel", color = SaviourColors.TextSecondary)
                }
            },
        )
    }

    // ----- Notification toggle + time state (persisted) -----
    var dailySummaryEnabled by remember {
        mutableStateOf(prefs.getBoolean(PREF_DAILY_SUMMARY_ENABLED, true))
    }
    var summaryHour by remember { mutableStateOf(prefs.getInt(PREF_DAILY_SUMMARY_HOUR, 21)) }
    var summaryMinute by remember { mutableStateOf(prefs.getInt(PREF_DAILY_SUMMARY_MINUTE, 0)) }

    // ----- Auto Detect Transactions state -----
    var smsDetectionEnabled by remember {
        mutableStateOf(prefs.getBoolean(SMSReceiver.PREF_SMS_DETECTION_ENABLED, false))
    }

    // ----- Personalization state -----
    val appTheme by (personalizationStore?.theme
        ?: kotlinx.coroutines.flow.MutableStateFlow(com.expensetracker.saviour.data.stores.AppTheme.CLASSIC))
        .collectAsState()

    // ----- Stats -----
    val now = remember { Date() }
    val monthName = remember(now) { SimpleDateFormat("MMMM", Locale.getDefault()).format(now).uppercase() }

    val monthExpenses = remember(store.expenses.size) {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val startOfMonth = cal.timeInMillis
        store.expenses.filter { it.createdAtEpochMs >= startOfMonth }
    }
    val spent = remember(monthExpenses) {
        monthExpenses.filter { it.type == TransactionType.expense }
            .fold(BigDecimal.ZERO) { acc, e -> acc + e.amount }
    }
    val income = remember(monthExpenses) {
        monthExpenses.filter { it.type == TransactionType.income }
            .fold(BigDecimal.ZERO) { acc, e -> acc + e.amount }
    }
    val savingsRate = remember(spent, income) {
        if (income.signum() > 0) {
            val saved = income - spent
            if (saved.signum() > 0) {
                (saved.toDouble() / income.toDouble() * 100).toInt().toString() + "%"
            } else "0%"
        } else null
    }

    val topCategory = remember(monthExpenses) {
        monthExpenses.filter { it.type == TransactionType.expense }
            .groupBy { it.category }
            .mapValues { it.value.fold(BigDecimal.ZERO) { acc, e -> acc + e.amount } }
            .maxByOrNull { it.value }?.key?.name ?: "None"
    }
    val transactionCount = monthExpenses.size

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(SaviourColors.Background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item {
            Text(
                "Profile",
                color = SaviourColors.TextPrimary,
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        item {
            UserProfileCard(
                name         = auth.displayName,
                email        = auth.email,
                photoUri     = localPhotoUri,
                photoVersion = photoVersion,
                onEditName = {
                    editNameValue = auth.displayName
                    showEditNameDialog = true
                },
                onEditPhoto = {
                    if (localPhotoUri != null) showPhotoOptions = true
                    else photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
            )
        }

        item {
            Column {
                ProfileSectionHeader(title = monthName, icon = Icons.Default.DateRange)
                Spacer(Modifier.height(12.dp))
                Surface(color = SaviourColors.Panel, shape = RoundedCornerShape(24.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatItem("Spent", CurrencyFormatter.string(spent), Modifier.weight(1f), SaviourColors.TextPrimary)
                        VerticalDivider(color = SaviourColors.Stroke, modifier = Modifier.height(32.dp).width(1.dp))
                        StatItem("Top Category", topCategory, Modifier.weight(1f), SaviourColors.TextPrimary)
                        VerticalDivider(color = SaviourColors.Stroke, modifier = Modifier.height(32.dp).width(1.dp))
                        if (savingsRate != null) {
                            StatItem("Saved", savingsRate, Modifier.weight(1f), Color(0xFF22C55E))
                        } else {
                            StatItem("Transactions", transactionCount.toString(), Modifier.weight(1f), SaviourColors.TextPrimary)
                        }
                    }
                }
            }
        }

        // ----- Notifications: now actually wired -----
        item {
            val timeLabel = remember(summaryHour, summaryMinute) {
                val cal = java.util.Calendar.getInstance().apply {
                    set(java.util.Calendar.HOUR_OF_DAY, summaryHour)
                    set(java.util.Calendar.MINUTE, summaryMinute)
                }
                java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(cal.time)
            }

            Column {
                ProfileSectionHeader(title = "NOTIFICATIONS", icon = Icons.Default.Notifications)
                Spacer(Modifier.height(12.dp))
                Surface(color = SaviourColors.Panel, shape = RoundedCornerShape(24.dp)) {
                    Column {
                        NotificationToggleRow(
                            title = "Daily Spend Summary",
                            subtitle = "Daily recap of your spending",
                            checked = dailySummaryEnabled,
                            onCheckedChange = { enabled ->
                                dailySummaryEnabled = enabled
                                prefs.edit().putBoolean(PREF_DAILY_SUMMARY_ENABLED, enabled).apply()
                                if (enabled) {
                                    NotificationService.scheduleDailySpendSummary(context, summaryHour, summaryMinute)
                                    Toast.makeText(context, "Daily summary scheduled for $timeLabel", Toast.LENGTH_SHORT).show()
                                } else {
                                    NotificationService.cancelDailySpendSummary(context)
                                    Toast.makeText(context, "Daily summary turned off", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                        HorizontalDivider(color = SaviourColors.Stroke, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = dailySummaryEnabled) {
                                    TimePickerDialog(
                                        context,
                                        { _, hour, minute ->
                                            summaryHour = hour
                                            summaryMinute = minute
                                            prefs.edit()
                                                .putInt(PREF_DAILY_SUMMARY_HOUR, hour)
                                                .putInt(PREF_DAILY_SUMMARY_MINUTE, minute)
                                                .apply()
                                            NotificationService.scheduleDailySpendSummary(context, hour, minute)
                                            val newLabel = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
                                                .format(java.util.Calendar.getInstance().apply {
                                                    set(java.util.Calendar.HOUR_OF_DAY, hour)
                                                    set(java.util.Calendar.MINUTE, minute)
                                                }.time)
                                            Toast.makeText(context, "Rescheduled for $newLabel", Toast.LENGTH_SHORT).show()
                                        },
                                        summaryHour,
                                        summaryMinute,
                                        false
                                    ).show()
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val contentAlpha = if (dailySummaryEnabled) 1f else 0.4f
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Notification Time",
                                    color = SaviourColors.TextPrimary.copy(alpha = contentAlpha),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "Fires every day at this time",
                                    color = SaviourColors.Muted.copy(alpha = contentAlpha),
                                    fontSize = 12.sp
                                )
                            }
                            Text(
                                timeLabel,
                                color = (if (dailySummaryEnabled) SaviourColors.TextPrimary else SaviourColors.Muted).copy(alpha = contentAlpha),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = SaviourColors.Muted.copy(alpha = contentAlpha),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // ----- Auto Detect Transactions -----
        item {
            val smsPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    smsDetectionEnabled = true
                    prefs.edit().putBoolean(SMSReceiver.PREF_SMS_DETECTION_ENABLED, true).apply()
                    Toast.makeText(context, "Auto Detect Transactions enabled", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "SMS permission is required for this feature", Toast.LENGTH_SHORT).show()
                }
            }

            Column {
                ProfileSectionHeader(title = "AUTO DETECT TRANSACTIONS", icon = Icons.Default.AutoAwesome)
                Spacer(Modifier.height(12.dp))
                Surface(color = SaviourColors.Panel, shape = RoundedCornerShape(24.dp)) {
                    Column {
                        // Main toggle row
                        NotificationToggleRow(
                            title = "Auto Detect Transactions",
                            subtitle = "Detect spending from bank and UPI SMS",
                            checked = smsDetectionEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    val hasPermission = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.RECEIVE_SMS
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasPermission) {
                                        smsDetectionEnabled = true
                                        prefs.edit().putBoolean(SMSReceiver.PREF_SMS_DETECTION_ENABLED, true).apply()
                                    } else {
                                        smsPermissionLauncher.launch(Manifest.permission.RECEIVE_SMS)
                                    }
                                } else {
                                    smsDetectionEnabled = false
                                    prefs.edit().putBoolean(SMSReceiver.PREF_SMS_DETECTION_ENABLED, false).apply()
                                    Toast.makeText(context, "Auto Detect Transactions disabled", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )

                        HorizontalDivider(color = SaviourColors.Stroke, modifier = Modifier.padding(horizontal = 16.dp))

                        // Summary + expandable full detail
                        var showPrivacyDetails by remember { mutableStateOf(false) }
                        Column(modifier = Modifier.animateContentSize()) {
                            // Always-visible summary row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = SaviourColors.Muted,
                                    modifier = Modifier.size(16.dp).padding(top = 2.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                    Text(
                                        "All parsing happens on-device. Personal messages are never stored or analyzed.",
                                        color = SaviourColors.Muted,
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp
                                    )
                                    Text(
                                        if (showPrivacyDetails) "View less" else "View more",
                                        color = SaviourColors.TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable { showPrivacyDetails = !showPrivacyDetails }
                                    )
                                }
                            }

                            // Expandable detail
                            AnimatedVisibility(
                                visible = showPrivacyDetails,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                                    HorizontalDivider(color = SaviourColors.Stroke)
                                    Spacer(Modifier.height(12.dp))
                                    // How it works
                                    PrivacyDetailRow(Icons.Default.Info, "When enabled, Saviour reads new transaction messages from banks and payment apps to suggest expenses. OTPs, personal messages, and promotions are ignored automatically.")
                                    Spacer(Modifier.height(10.dp))
                                    // Detailed privacy points
                                    PrivacyDetailRow(Icons.Default.PhoneAndroid, "SMS permissions are read-only. Saviour can never send messages on your behalf.")
                                    Spacer(Modifier.height(10.dp))
                                    PrivacyDetailRow(Icons.Default.FilterAlt, "Only messages from known bank and UPI senders are processed. All others are skipped immediately.")
                                    Spacer(Modifier.height(10.dp))
                                    PrivacyDetailRow(Icons.Default.CloudOff, "No SMS content is uploaded to any server. Transaction data stays on your device.")
                                    Spacer(Modifier.height(10.dp))
                                    PrivacyDetailRow(Icons.Default.DeleteForever, "Raw message text is discarded after parsing. Only the extracted amount, merchant, and date are stored.")
                                    Spacer(Modifier.height(10.dp))
                                    PrivacyDetailRow(Icons.Default.Settings, "You can revoke SMS access anytime in Android Settings → Apps → Saviour → Permissions.")
                                    Spacer(Modifier.height(2.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // ----- Saviour Plus upsell -----
        item {
            val infiniteTransition = rememberInfiniteTransition(label = "plusGlow")
            val glowAngle by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(3000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "glowAngle"
            )
            val cornerRadius = 20.dp
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(cornerRadius))
                    .background(SaviourColors.Panel)
                    .drawWithContent {
                        drawContent()
                        val strokePx = 1.5.dp.toPx()
                        val r = cornerRadius.toPx()
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val accentFull  = SaviourColors.Accent.copy(alpha = 1.00f).toArgb()
                        val accentMid   = SaviourColors.Accent.copy(alpha = 0.70f).toArgb()
                        val accentLow   = SaviourColors.Accent.copy(alpha = 0.20f).toArgb()
                        val accentNone  = SaviourColors.Accent.copy(alpha = 0.00f).toArgb()
                        val shader = android.graphics.SweepGradient(
                            cx, cy,
                            intArrayOf(accentFull, accentMid, accentMid, accentLow, accentNone, accentFull),
                            floatArrayOf(0f, 0.2f, 0.4f, 0.6f, 0.8f, 1f)
                        ).also { s ->
                            s.setLocalMatrix(android.graphics.Matrix().apply {
                                postRotate(glowAngle, cx, cy)
                            })
                        }
                        drawRoundRect(
                            brush = ShaderBrush(shader),
                            topLeft = Offset(strokePx / 2, strokePx / 2),
                            size = Size(size.width - strokePx, size.height - strokePx),
                            cornerRadius = CornerRadius(r - strokePx / 2),
                            style = Stroke(strokePx)
                        )
                    }
                    .clickable { onOpenSubscription() }
                    .padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        // Header: logo + title
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.saviour_mark),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                if (isPro) "Saviour" else "Upgrade to Saviour Plus",
                                color = SaviourColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                fontFamily = PTSerifFamily
                            )
                            if (isPro) Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0xFFD4A017), Color(0xFFE6C763), Color(0xFFAA8A0A))
                                        )
                                    )
                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    "PLUS",
                                    color = Color(0xFF1A1500),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 10.sp,
                                    letterSpacing = 0.6.sp
                                )
                            }
                        }

                        // Subtitle
                        Text(
                            if (isPro) "Your subscription is active"
                            else "Spend smarter and save more with\nSaviour Plus",
                            color = SaviourColors.TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )

                        // Feature icons row
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                R.drawable.plus_ai_inputs,
                                R.drawable.plus_logging,
                                R.drawable.plus_insights,
                                R.drawable.plus_alerts
                            ).forEach { res ->
                                Image(
                                    painter = painterResource(id = res),
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(12.dp))

                    // Accent chevron button
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(SaviourColors.Accent)
                    ) {
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = SaviourColors.Background,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // ----- Personalization -----
        item {
            PersonalizationSection(
                appTheme = appTheme,
                onThemeChange = { personalizationStore?.setTheme(it) },
            )
        }

        // ----- Settings -----
        item {
            Column {
                ProfileSectionHeader(title = "SETTINGS", icon = Icons.Default.Settings)
                Spacer(Modifier.height(12.dp))
                Surface(color = SaviourColors.Panel, shape = RoundedCornerShape(24.dp)) {
                    Column {
                        SettingsActionRow(
                            icon = Icons.Default.BarChart,
                            label = "Manage Budgets",
                            onClick = onOpenBudgets
                        )
                        HorizontalDivider(color = SaviourColors.Stroke, thickness = 0.5.dp, modifier = Modifier.padding(start = 52.dp))
                        SettingsActionRow(
                            icon = Icons.Default.Palette,
                            label = "Customise Categories",
                            onClick = onOpenCategoryCustomisation
                        )
                    }
                }
            }
        }

        item {
            Column {
                ProfileSectionHeader(title = "ABOUT", icon = Icons.Default.Info)
                Spacer(Modifier.height(12.dp))
                Surface(color = SaviourColors.Panel, shape = RoundedCornerShape(24.dp)) {
                    Column {
                        AboutInfoRow(label = "Version", value = "1.1.6", icon = Icons.Default.Info)
                        HorizontalDivider(color = SaviourColors.Stroke, thickness = 1.dp, modifier = Modifier.padding(start = 16.dp))
                        SettingsActionRow(
                            icon = Icons.Default.Language,
                            label = "Visit Website",
                            trailingIcon = Icons.Default.OpenInNew,
                            onClick = {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.saviourmoney.com/"))
                                )
                            },
                        )
                        HorizontalDivider(color = SaviourColors.Stroke, thickness = 1.dp, modifier = Modifier.padding(start = 52.dp))
                        SettingsActionRow(
                            icon = Icons.Default.Shield,
                            label = "Privacy Policy",
                            onClick = onOpenPrivacyPolicy,
                        )
                        HorizontalDivider(color = SaviourColors.Stroke, thickness = 1.dp, modifier = Modifier.padding(start = 52.dp))
                        HorizontalDivider(color = SaviourColors.Stroke, thickness = 1.dp, modifier = Modifier.padding(start = 52.dp))
                        SettingsActionRow(
                            icon = Icons.Default.Star,
                            label = "Rate Saviour",
                            trailingIcon = Icons.Default.OpenInNew,
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    data = Uri.parse("market://details?id=${context.packageName}")
                                    addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY or
                                             Intent.FLAG_ACTIVITY_NEW_DOCUMENT or
                                             Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
                                }
                                runCatching { context.startActivity(intent) }.onFailure {
                                    // Fallback to browser if Play Store isn't installed
                                    context.startActivity(Intent(Intent.ACTION_VIEW,
                                        Uri.parse("https://play.google.com/store/apps/details?id=${context.packageName}")))
                                }
                            }
                        )
                        HorizontalDivider(color = SaviourColors.Stroke, thickness = 1.dp, modifier = Modifier.padding(start = 52.dp))
                        SettingsActionRow(
                            icon = Icons.AutoMirrored.Filled.Message,
                            label = "Send Feedback",
                            trailingIcon = Icons.Default.OpenInNew,
                            onClick = {
                                val intent = Intent(Intent.ACTION_SENDTO).apply {
                                    data = Uri.parse("mailto:")
                                    putExtra(Intent.EXTRA_EMAIL, arrayOf("feedbacksaviourapp@gmail.com"))
                                    putExtra(Intent.EXTRA_SUBJECT, "Saviour Android — Feedback")
                                    putExtra(Intent.EXTRA_TEXT, "Hi Saviour team,\n\n")
                                }
                                runCatching { context.startActivity(intent) }
                                    .onFailure {
                                        Toast.makeText(context, "No email app installed", Toast.LENGTH_SHORT).show()
                                    }
                            }
                        )
                    }
                }
            }
        }

        item {
            Surface(
                onClick = onSignOut,
                color = SaviourColors.Panel,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = Color(0xFFEF4444))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out", color = Color(0xFFEF4444), fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun UserProfileCard(
    name         : String,
    email        : String,
    photoUri     : Uri?,
    photoVersion : Int = 0,
    onEditName   : () -> Unit,
    onEditPhoto  : () -> Unit,
) {
    val SaviourColors = LocalSaviourColors.current
    val context = LocalContext.current
    Surface(
        color    = SaviourColors.Panel,
        shape    = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier          = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // ── Avatar with camera edit badge ─────────────────────────────────
            Box(
                modifier        = Modifier.size(64.dp),
                contentAlignment = Alignment.BottomEnd,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(Color(0xFFE65100))
                        .clickable { onEditPhoto() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (photoUri != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(photoUri)
                                .memoryCacheKey("profile_photo_$photoVersion")
                                .diskCacheKey("profile_photo_$photoVersion")
                                .crossfade(true)
                                .build(),
                            contentDescription = "Profile photo",
                            contentScale       = ContentScale.Crop,
                            modifier           = Modifier.fillMaxSize().clip(CircleShape),
                        )
                    } else {
                        Text(
                            name.firstOrNull()?.toString()?.uppercase() ?: "U",
                            color      = Color.White,
                            fontSize   = 28.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                // Camera badge
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(SaviourColors.Accent)
                        .clickable { onEditPhoto() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.CameraAlt,
                        contentDescription = "Change photo",
                        tint               = Color.Black,
                        modifier           = Modifier.size(12.dp),
                    )
                }
            }

            Spacer(Modifier.width(16.dp))

            // ── Name + email + edit pencil ────────────────────────────────────
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    name,
                    color      = SaviourColors.TextPrimary,
                    fontSize   = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    email,
                    color      = SaviourColors.Muted,
                    fontSize   = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            IconButton(onClick = onEditName) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = "Edit name",
                    tint               = SaviourColors.Muted,
                    modifier           = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun StatItem(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = SaviourColors.TextPrimary) {
    val SaviourColors = LocalSaviourColors.current
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = valueColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(label, color = SaviourColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ProfileSectionHeader(title: String, icon: ImageVector) {
    val SaviourColors = LocalSaviourColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = SaviourColors.Muted, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, color = SaviourColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun NotificationToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val SaviourColors = LocalSaviourColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = SaviourColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(subtitle, color = SaviourColors.Muted, fontSize = 13.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF34C759),
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color(0xFF3E3E42)
            )
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    trailingIcon: ImageVector = Icons.Default.ChevronRight,
) {
    val SaviourColors = LocalSaviourColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = SaviourColors.Muted, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = SaviourColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.weight(1f))
        Icon(trailingIcon, contentDescription = null, tint = SaviourColors.Muted, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun AboutInfoRow(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    val SaviourColors = LocalSaviourColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = SaviourColors.Muted, modifier = Modifier.size(22.dp))
        }
        Text(label, color = SaviourColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.weight(1f))
        Text(value, color = SaviourColors.Muted, fontSize = 16.sp)
    }
}

@Composable
private fun PrivacyDetailRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    val SaviourColors = LocalSaviourColors.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(icon, contentDescription = null, tint = SaviourColors.Muted, modifier = Modifier.size(14.dp).padding(top = 2.dp))
        Text(text, color = SaviourColors.Muted, fontSize = 12.sp, lineHeight = 18.sp)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Personalization Section
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun PersonalizationSection(
    appTheme: com.expensetracker.saviour.data.stores.AppTheme,
    onThemeChange: (com.expensetracker.saviour.data.stores.AppTheme) -> Unit,
) {
    val SaviourColors = LocalSaviourColors.current
    Column {
        ProfileSectionHeader(title = "PERSONALIZATION", icon = Icons.Default.Tune)
        Spacer(Modifier.height(12.dp))

        // ── Theme picker ─────────────────────────────────────────────────────
        Surface(color = SaviourColors.Panel, shape = RoundedCornerShape(24.dp)) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🎨", fontSize = 18.sp)
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Theme",
                            color = SaviourColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                        )
                        Text(
                            "Give Saviour a fresh new vibe.",
                            color = SaviourColors.Muted,
                            fontSize = 12.sp,
                        )
                    }
                }
                HorizontalDivider(color = SaviourColors.Stroke, thickness = 0.5.dp)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ThemeCard(
                            label = "🟡 Classic",
                            description = "Black & Gold",
                            personality = "🤝 Friendly",
                            selected = appTheme == com.expensetracker.saviour.data.stores.AppTheme.CLASSIC,
                            accentColor = Color(0xFFE6C763),
                            swatchColors = listOf(Color(0xFF1A1A1F), Color(0xFFE6C763)),
                            modifier = Modifier.weight(1f),
                            onClick = { onThemeChange(com.expensetracker.saviour.data.stores.AppTheme.CLASSIC) },
                        )
                        ThemeCard(
                            label = "☀️ Light",
                            description = "Clean & Minimal",
                            personality = "🤝 Friendly",
                            selected = appTheme == com.expensetracker.saviour.data.stores.AppTheme.LIGHT,
                            accentColor = Color(0xFFE6C763),
                            swatchColors = listOf(Color(0xFFF7F7F8), Color(0xFFE6C763)),
                            modifier = Modifier.weight(1f),
                            onClick = { onThemeChange(com.expensetracker.saviour.data.stores.AppTheme.LIGHT) },
                        )
                    }
                    ThemeCard(
                        label = "🔵 Gen Z",
                        description = "Vibrant & Fresh",
                        personality = "🇮🇳 Hinglish",
                        selected = appTheme == com.expensetracker.saviour.data.stores.AppTheme.GENZ,
                        accentColor = Color(0xFFFFFFFF),
                        swatchColors = listOf(Color(0xFF2B2BF2), Color(0xFF5555FF)),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onThemeChange(com.expensetracker.saviour.data.stores.AppTheme.GENZ) },
                    )
                }
            }
        }
    }
}


@Composable
private fun ThemeCard(
    label: String,
    description: String,
    personality: String,
    selected: Boolean,
    accentColor: Color,
    swatchColors: List<Color>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val SaviourColors = LocalSaviourColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .then(
                if (selected) Modifier.border(2.dp, accentColor, RoundedCornerShape(18.dp))
                else Modifier.border(1.dp, SaviourColors.Stroke, RoundedCornerShape(18.dp))
            )
            .background(SaviourColors.PanelElevated)
            .clickable { onClick() }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Colour swatch strip — always shows the theme's own palette
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Brush.horizontalGradient(swatchColors))
        )
        Text(
            label,
            color = if (selected) accentColor else SaviourColors.TextPrimary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            fontSize = 13.sp,
        )
        Text(
            description,
            color = SaviourColors.Muted,
            fontSize = 11.sp,
        )
        Text(
            personality,
            color = SaviourColors.Muted,
            fontSize = 11.sp,
        )
        Text(
            "Active",
            color = if (selected) accentColor else Color.Transparent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
