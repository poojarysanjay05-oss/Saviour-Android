package com.expensetracker.saviour.ui.screens

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.expensetracker.saviour.R
import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.models.ChatMessage
import com.expensetracker.saviour.data.services.ReceiptOCR
import com.expensetracker.saviour.data.services.VoiceRecognizer
import com.expensetracker.saviour.ui.components.CategoryIcon
import com.expensetracker.saviour.ui.components.SaviourBottomSheet
import com.expensetracker.saviour.ui.theme.DMSansFamily
import com.expensetracker.saviour.ui.theme.Motion
import com.expensetracker.saviour.ui.theme.PTSerifFamily
import com.expensetracker.saviour.ui.theme.SaviourColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.expensetracker.saviour.data.stores.CategoryStore
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import com.expensetracker.saviour.ui.theme.LocalSaviourColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatHomeScreen(
    messages: SnapshotStateList<ChatMessage>,
    isAssistantTyping: Boolean,
    expenseStore: com.expensetracker.saviour.data.stores.ExpenseStore,
    categoryStore: CategoryStore,
    scaffoldPadding: PaddingValues,
    onSend: (String) -> Unit,
    onClear: () -> Unit,
    onRemoveChips: (String) -> Unit = {},
    pendingMessage: String? = null,
    onClearPendingMessage: () -> Unit = {},
    onReceiptScanned: (com.expensetracker.saviour.data.services.ScannedExpenseData) -> Unit = {},
    onAddManually: () -> Unit = {},
    onDeleteUserMessage: (messageId: String) -> Unit = {},
    userName: String = "there",
) {
    val SaviourColors = LocalSaviourColors.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // Persisted in ExpenseStore so the draft and any pending edit survive tab switches.
    // Use expenseStore.chatDraft directly as Kotlin local variables don't support custom getters/setters.
    val listState = rememberLazyListState()

    // Tracks which message bubbles have already played their iMessage-style
    // spring entrance, so scrolling an old bubble back into view never replays
    // it. Pre-seeded with the history already on screen when the Chat tab opens,
    // so the existing conversation doesn't all pop in at once.
    val seenMessageIds = remember { mutableSetOf<String>() }
    remember { seenMessageIds.addAll(messages.map { it.id }) }

    // ----- Receipt Handling -----
    var showAddSheet by remember { mutableStateOf(false) }
    var showImageSourceSheet by remember { mutableStateOf(false) }
    var capturedImageUri by remember { mutableStateOf<Uri?>(null) }

    val pickMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            scope.launch {
                val bitmap = loadBitmapFromUri(ctx, it)
                if (bitmap != null) {
                    val data = ReceiptOCR.process(bitmap)
                    onReceiptScanned(data)
                }
            }
        }
    }

    val takePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            capturedImageUri?.let { uri ->
                scope.launch {
                    val bitmap = loadBitmapFromUri(ctx, uri)
                    if (bitmap != null) {
                        val data = ReceiptOCR.process(bitmap)
                        onReceiptScanned(data)
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        SaviourBottomSheet(
            onDismiss = { showAddSheet = false },
            containerColor = SaviourColors.PanelElevated,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 48.dp, start = 24.dp, end = 24.dp)
            ) {
                Text(
                    "Add Expense",
                    color = SaviourColors.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
                Surface(
                    onClick = {
                        showAddSheet = false
                        onAddManually()
                    },
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 12.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = SaviourColors.Accent)
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text("Add Expense Manually", color = SaviourColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Text("Type in a title and amount", color = SaviourColors.Muted, fontSize = 13.sp)
                        }
                    }
                }
                Surface(
                    onClick = {
                        showAddSheet = false
                        showImageSourceSheet = true
                    },
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 12.dp)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, tint = SaviourColors.Accent)
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text("Scan Receipt", color = SaviourColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Text("Take a photo or pick from gallery", color = SaviourColors.Muted, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }

    if (showImageSourceSheet) {
        SaviourBottomSheet(
            onDismiss = { showImageSourceSheet = false },
            containerColor = SaviourColors.PanelElevated,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 48.dp, start = 24.dp, end = 24.dp)
            ) {
                Text(
                    "Log Receipt",
                    color = SaviourColors.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
                
                Surface(
                    onClick = {
                        showImageSourceSheet = false
                        pickMediaLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 12.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = SaviourColors.Accent)
                        Spacer(Modifier.width(16.dp))
                        Text("Choose from Gallery", color = SaviourColors.TextPrimary, fontSize = 16.sp)
                    }
                }

                Surface(
                    onClick = {
                        showImageSourceSheet = false
                        createTempImageUri(ctx)?.let { uri ->
                            capturedImageUri = uri
                            takePhotoLauncher.launch(uri)
                        }
                    },
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 12.dp)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, tint = SaviourColors.Accent)
                        Spacer(Modifier.width(16.dp))
                        Text("Take Photo", color = SaviourColors.TextPrimary, fontSize = 16.sp)
                    }
                }
            }
        }
    }

    // ----- Voice recognition (screen-local, with RECORD_AUDIO permission) -----
    val voice = remember { VoiceRecognizer(ctx) }
    // When true, the user just cancelled and we should drop the transcript on stop.
    var voiceCancelled by remember { mutableStateOf(false) }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) { voiceCancelled = false; voice.start() }
        else Toast.makeText(ctx, "Microphone permission denied", Toast.LENGTH_SHORT).show()
    }
    LaunchedEffect(voice.isRecording) {
        // Sync the recording state to the store so the navigation bar can hide
        expenseStore.isRecordingVoice = voice.isRecording
    }
    LaunchedEffect(voice.errorMessage) {
        voice.errorMessage?.let { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show() }
    }
    // When recording ends, submit the captured transcript (unless cancelled).
    var wasRecording by remember { mutableStateOf(false) }
    LaunchedEffect(voice.isRecording) {
        if (wasRecording && !voice.isRecording) {
            val text = voice.transcript.trim()
            if (!voiceCancelled && text.isNotEmpty()) onSend(text)
            voiceCancelled = false
        }
        wasRecording = voice.isRecording
    }

    // Handle pending message from other screens (like AI Coach)
    LaunchedEffect(pendingMessage) {
        pendingMessage?.let {
            onSend(it)
            onClearPendingMessage()
        }
    }

    var showClearDialog by remember { mutableStateOf(false) }

    if (showClearDialog) {
        ClearChatDialog(
            onConfirm = {
                onClear()
                showClearDialog = false
            },
            onDismiss = { showClearDialog = false }
        )
    }

    // Removed LaunchedEffect for manual scrolling as we now use reverseLayout = true
    // which naturally anchors the list to the bottom.

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(scaffoldPadding)
            // Tell imePadding() that scaffoldPadding already accounted for the
            // bottom nav, so the IME inset isn't double-counted when the
            // keyboard opens (which is what left the gap above the keyboard).
            .consumeWindowInsets(scaffoldPadding)
            .imePadding()
            .background(SaviourColors.Background)
    ) {
        Header(onClear = { showClearDialog = true })
        Text(
            ctx.getString(R.string.chat_disclaimer),
            color = SaviourColors.Muted.copy(alpha = 0.6f),
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, bottom = 8.dp),
        )

        Box(modifier = Modifier.weight(1f)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                reverseLayout = true,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item { Spacer(Modifier.height(8.dp)) }
                item(key = "typing-indicator") {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        AnimatedTypingIndicator(visible = isAssistantTyping)
                    }
                }
                val newestId = messages.lastOrNull()?.id
                items(messages.asReversed(), key = { it.id }) { msg ->
                    val animateEntrance = remember(msg.id) {
                        msg.id == newestId && seenMessageIds.add(msg.id)
                    }
                    Box(modifier = Modifier.animateItem(fadeInSpec = null)) {
                        AnimatedChatBubble(
                            msg = msg,
                            animateEntrance = animateEntrance,
                            onChipClick = { chip ->
                                onRemoveChips(msg.id)
                                onSend(chip)
                            },
                            onEditUserMessage = { msgId, text ->
                                expenseStore.pendingEditMessageId = msgId
                                expenseStore.chatDraft = text
                            },
                            onDeleteUserMessage = onDeleteUserMessage,
                        )
                    }
                }
            }

            // Empty state — shown when no messages exist
            androidx.compose.animation.AnimatedVisibility(
                visible = messages.isEmpty(),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                ChatEmptyState(userName = userName, onSend = onSend)
            }
        }

        Composer(
            text = expenseStore.chatDraft,
            onTextChange = {
                expenseStore.chatDraft = it
                if (it.isEmpty()) expenseStore.pendingEditMessageId = null
            },
            onSend = {
                val s = expenseStore.chatDraft.trim()
                if (s.isNotEmpty()) {
                    // If the user was editing a previous message, delete that thread now.
                    expenseStore.pendingEditMessageId?.let {
                        onDeleteUserMessage(it)
                        expenseStore.pendingEditMessageId = null
                    }
                    onSend(s)
                    expenseStore.chatDraft = ""
                }
            },
            isRecording = voice.isRecording,
            onMic = {
                if (voice.isRecording) {
                    voice.stop()
                } else {
                    val granted = ContextCompat.checkSelfPermission(
                        ctx, Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) { voiceCancelled = false; voice.start() }
                    else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            onAdd = { showAddSheet = true }
        )
    }    // end Column

    // Voice overlay — drifting orbs + transcript + cancel/mic/send controls.
    // Matches iOS asymmetric transition: fade-in on enter, scale-0.94 + fade on exit.
    AnimatedVoiceOverlay(
        visible = voice.isRecording,
        voice = voice,
        onCancel = { voiceCancelled = true; voice.stop() }
    )

    }    // end Box
}

@Composable
private fun AnimatedTypingIndicator(visible: Boolean) {
    val SaviourColors = LocalSaviourColors.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(Motion.springEffectsFast) +
                slideInHorizontally(Motion.springSpatialFastIO) { -it },
        exit = fadeOut(Motion.springEffectsFast) +
                slideOutHorizontally(Motion.springSpatialFastIO) { -it },
    ) {
        TypingBubble()
    }
}


@Composable
private fun AnimatedVoiceOverlay(
    visible: Boolean,
    voice: VoiceRecognizer,
    onCancel: () -> Unit
) {
    val SaviourColors = LocalSaviourColors.current
    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = ExitTransition.None
    ) {
        VoiceOverlay(
            scope = this,
            transcript = voice.transcript,
            onStop = { voice.stop() },
            onCancel = onCancel,
        )
    }
}

private suspend fun loadBitmapFromUri(context: android.content.Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source)
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
    }.getOrNull()
}

private fun createTempImageUri(context: android.content.Context): Uri? {
    val contentValues = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "receipt_${System.currentTimeMillis()}.jpg")
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
    }
    return context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
}

// ----- Header -----


// ----- Header -----

@Composable
private fun Header(onClear: () -> Unit) {
    val SaviourColors = LocalSaviourColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 0.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.saviour_mark),
            contentDescription = null,
            modifier = Modifier.size(32.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "Saviour",
            fontFamily = PTSerifFamily,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = SaviourColors.TextPrimary,
        )
        Spacer(Modifier.width(8.dp))
        AiAssistantChip()
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onClear) {
            Icon(
                Icons.Default.Delete,
                contentDescription = "Clear chat",
                tint = SaviourColors.Muted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun AiAssistantChip() {
    val SaviourColors = LocalSaviourColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Default.AutoAwesome,
            contentDescription = null,
            tint = SaviourColors.Accent,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            "AI Assistant",
            color = SaviourColors.Muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

// ----- Empty State -----

@Composable
private fun ChatEmptyState(userName: String, onSend: (String) -> Unit) {
    val SaviourColors = LocalSaviourColors.current
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val greeting = when {
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else      -> "Good evening"
    }
    val firstName = userName.trim().split(" ").firstOrNull()?.takeIf { it.isNotBlank() } ?: "there"

    val promptChips = listOf(
        "🌑  Help me set my first budget" to "Help me set my first budget",
        "🐝  Help me save money"     to "How can I save more money?",
        "📊  Build a spending plan"  to "Help me build a spending plan",
        "✨  Show me what you can do" to "What can you do?",
    )
    val exampleChips = listOf(
        "☕ Chai ₹20"               to "Chai 20",
        "🍕 Dinner at Pizza Hut ₹820" to "Dinner at Pizza Hut 820",
        "🛒 Blinkit ₹350"           to "Blinkit 350",
        "🚗 Auto ₹80"               to "Auto 80",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))

        // Logo
        Image(
            painter = painterResource(R.drawable.saviour_mark),
            contentDescription = null,
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.height(16.dp))

        // Greeting
        Text(
            "$greeting, $firstName 👋",
            color      = SaviourColors.TextPrimary,
            fontSize   = 24.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = DMSansFamily,
            textAlign  = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Ask anything about saving, budgeting, or simply tell me what you spent?",
            color      = SaviourColors.TextSecondary,
            fontSize   = 15.sp,
            fontFamily = DMSansFamily,
            textAlign  = TextAlign.Center,
            lineHeight = 22.sp,
        )
        Spacer(Modifier.height(24.dp))

        // 2×2 prompt chip grid
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            promptChips.chunked(2).forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    row.forEach { (label, prompt) ->
                        Surface(
                            onClick = { onSend(prompt) },
                            shape  = RoundedCornerShape(24.dp),
                            color  = SaviourColors.Panel,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                label,
                                modifier   = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                color      = SaviourColors.TextPrimary,
                                fontSize   = 14.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = DMSansFamily,
                                lineHeight = 20.sp,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.weight(1f))

        // "Or just tell me..." section
        Text(
            "Or just tell me what you spent on – like \"zomato 450\" or \"chai 20\", I will log it for you",
            color      = SaviourColors.TextSecondary,
            fontSize   = 14.sp,
            fontFamily = DMSansFamily,
            textAlign  = TextAlign.Center,
            lineHeight = 20.sp,
            modifier   = Modifier.padding(horizontal = 8.dp),
        )
        Spacer(Modifier.height(12.dp))

        // Horizontally scrollable expense example chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            exampleChips.forEach { (label, prompt) ->
                Surface(
                    onClick = { onSend(prompt) },
                    shape = RoundedCornerShape(20.dp),
                    color = SaviourColors.Panel,
                ) {
                    Text(
                        label,
                        modifier   = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        color      = SaviourColors.TextPrimary,
                        fontSize   = 13.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = DMSansFamily,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

// ----- Chat bubbles -----

/**
 * Wraps [ChatBubble] with the iMessage-style spring entrance ported from the
 * iOS ChatHomeView transition.
 *
 * The user's bubble scales up from 35% anchored at the bottom-trailing corner
 * (right above the composer) with a bouncy spring; the assistant's reply scales
 * up from 85% at the bottom-leading corner with a smooth, non-bouncy settle.
 * Both fade in.
 *
 * When [animateEntrance] is false the bubble is shown instantly — used for the
 * existing history and for bubbles scrolled back into view.
 */
@Composable
private fun AnimatedChatBubble(
    msg: ChatMessage,
    animateEntrance: Boolean,
    onChipClick: (String) -> Unit,
    onEditUserMessage: (msgId: String, text: String) -> Unit = { _, _ -> },
    onDeleteUserMessage: (msgId: String) -> Unit = {},
) {
    val SaviourColors = LocalSaviourColors.current
    val isUser = msg.role == ChatMessage.Role.user
    val entranceState = remember {
        MutableTransitionState(initialState = !animateEntrance).apply { targetState = true }
    }
    AnimatedVisibility(
        visibleState = entranceState,
        enter = scaleIn(
            initialScale = if (isUser) 0.35f else 0.85f,
            transformOrigin = if (isUser) TransformOrigin(1f, 1f) else TransformOrigin(0f, 1f),
            animationSpec = if (isUser) Motion.springBubbleUser else Motion.springBubbleAssistant,
        ) + fadeIn(
            animationSpec = if (isUser) Motion.springEffectsFast else Motion.springEffectsDefault,
        ),
        exit = ExitTransition.None,
    ) {
        ChatBubble(
            msg = msg,
            onChipClick = onChipClick,
            onEditUserMessage = onEditUserMessage,
            onDeleteUserMessage = onDeleteUserMessage,
        )
    }
}

@Composable
private fun ChatBubble(
    msg: ChatMessage,
    onChipClick: (String) -> Unit = {},
    onEditUserMessage: (msgId: String, text: String) -> Unit = { _, _ -> },
    onDeleteUserMessage: (msgId: String) -> Unit = {},
) {
    val SaviourColors = LocalSaviourColors.current
    val isUser = msg.role == ChatMessage.Role.user
    var showMenu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        // Anchor box for the dropdown — only user messages get long-press
        Box {
            Column(
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (isUser) SaviourColors.Accent else SaviourColors.Panel)
                    .then(
                        if (isUser) Modifier.pointerInput(msg.id) {
                            detectTapGestures(onLongPress = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showMenu = true
                            })
                        } else Modifier
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                if (msg.text.isNotEmpty()) {
                    Text(
                        msg.text,
                        color = if (isUser) SaviourColors.onAccent else SaviourColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = if (isUser) FontWeight.Medium else FontWeight.Normal,
                        lineHeight = 20.sp,
                    )
                }
                msg.attachment?.let { att ->
                    if (msg.text.isNotEmpty()) Spacer(Modifier.height(8.dp))
                    ExpenseAttachmentCard(att, isUserBubble = isUser)
                }
            }

            // Long-press popup menu for user messages
            if (isUser) {
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    containerColor = SaviourColors.PanelElevated,
                ) {
                    DropdownMenuItem(
                        text = { Text("Edit", color = SaviourColors.TextPrimary, fontSize = 15.sp) },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, tint = SaviourColors.Muted, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showMenu = false
                            onEditUserMessage(msg.id, msg.text)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = Color(0xFFFF3B30), fontSize = 15.sp) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFFF3B30), modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showMenu = false
                            onDeleteUserMessage(msg.id)
                        },
                    )
                }
            }
        }
        
        if (msg.actionChips.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                msg.actionChips.forEach { chip ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SaviourColors.PanelElevated,
                        border = androidx.compose.foundation.BorderStroke(1.dp, SaviourColors.Stroke),
                        onClick = { onChipClick(chip) }
                    ) {
                        Text(
                            chip,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            color = SaviourColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

    }
}

@Composable
private fun ExpenseAttachmentCard(att: ChatMessage.Attachment, isUserBubble: Boolean) {
    val SaviourColors = LocalSaviourColors.current
    val cardColor = if (isUserBubble) Color.Black.copy(alpha = 0.10f) else SaviourColors.PanelElevated
    // Resolve the built-in category from the stored category name so the card
    // shows the same illustration as the rest of the app. Custom categories and
    // multi-log / deletion cards (no name match) keep the stored emoji.
    val category = att.subtitle?.let { name ->
        Category.allBuiltIn.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
    Surface(shape = RoundedCornerShape(16.dp), color = cardColor) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (category != null) {
                CategoryIcon(category, size = 26.dp)
                Spacer(Modifier.width(8.dp))
            } else {
                att.emoji?.let {
                    Text(it, fontSize = 20.sp)
                    Spacer(Modifier.width(8.dp))
                }
            }
            val pieces = listOfNotNull(att.amount, att.title, att.subtitle)
                .filter { it.isNotBlank() }
            Text(
                pieces.joinToString(" • "),
                color = if (isUserBubble) SaviourColors.onAccent else SaviourColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun TypingBubble() {
    val SaviourColors = LocalSaviourColors.current
    // Content-sized pill (no fillMaxWidth wrapper) so the AnimatedVisibility
    // slide travels by the pill's own width rather than the whole screen.
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = SaviourColors.Panel,
        modifier = Modifier.padding(bottom = 4.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TypingDot(0)
            TypingDot(1)
            TypingDot(2)
        }
    }
}

@Composable
private fun TypingDot(index: Int) {
    val SaviourColors = LocalSaviourColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "typing")
    val dy by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -6f,
        animationSpec = infiniteRepeatable(
            animation = tween(400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
            initialStartOffset = StartOffset(index * 150)
        ),
        label = "dot"
    )

    Box(
        modifier = Modifier
            .size(8.dp)
            .offset(y = dy.dp)
            .clip(CircleShape)
            .background(SaviourColors.TextSecondary.copy(alpha = 0.6f))
    )
}

// ----- Composer -----

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Composer(
    text: String,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    isRecording: Boolean,
    onMic: () -> Unit,
    onAdd: () -> Unit,
) {
    val SaviourColors = LocalSaviourColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = SaviourColors.Panel,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shadowElevation = 4.dp
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp),
            ) {
                // Image/Attachment Add (+) on the left inside input
                IconButton(onClick = onAdd) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "Add Attachment",
                        tint = SaviourColors.TextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                BasicTextField(
                    value = text,
                    onValueChange = onTextChange,
                    textStyle = TextStyle(
                        color = SaviourColors.TextPrimary,
                        fontSize = 16.sp,
                        fontFamily = DMSansFamily
                    ),
                    cursorBrush = SolidColor(SaviourColors.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSend() }),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (text.isEmpty()) {
                                Text(
                                    if (isRecording) "Listening…" else "Try \"zomato 450\" or \"rent 15k\"...",
                                    color = SaviourColors.Muted,
                                    fontSize = 15.sp,
                                    fontFamily = DMSansFamily
                                )
                            }
                            inner()
                        }
                    },
                )

                // Voice / Send Icon
                IconButton(
                    onClick = { if (text.isNotBlank()) onSend() else onMic() }
                ) {
                    AnimatedContent(
                        targetState = if (text.isNotBlank()) Icons.AutoMirrored.Filled.Send else Icons.Default.Mic,
                        transitionSpec = {
                            (scaleIn() + fadeIn()).togetherWith(scaleOut() + fadeOut())
                        },
                        label = "input_action"
                    ) { icon ->
                        Icon(
                            icon,
                            contentDescription = "Action",
                            tint = if (text.isNotBlank()) SaviourColors.Accent else SaviourColors.TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

// ----- Dialogs -----

@Composable
private fun ClearChatDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val SaviourColors = LocalSaviourColors.current
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = SaviourColors.PanelElevated,
            modifier = Modifier.width(320.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Clear Chat",
                    color = SaviourColors.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Chat history will be removed. Your expense data stays.",
                    color = SaviourColors.TextSecondary,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 20.sp
                )
                Spacer(Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Cancel Button
                    Surface(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        color = SaviourColors.PanelElevated
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                "Cancel",
                                color = SaviourColors.Accent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                    }
                    // Delete Button
                    Surface(
                        onClick = onConfirm,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        color = SaviourColors.PanelElevated
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                "Delete",
                                color = Color(0xFFFF3B30),
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
