package com.expensetracker.saviour.ui.screens

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val PREFS_COLOR_PICKER = "color_picker_prefs"
private const val KEY_RECENT_COLORS  = "recent_colors"
private const val MAX_RECENTS        = 5

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorPickerSheet(
    initialColor: Color,
    onColorSelected: (Color) -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences(PREFS_COLOR_PICKER, Context.MODE_PRIVATE) }

    // Recent colors — persisted across sheet opens
    val recentColors = remember {
        mutableStateListOf<Color>().also { list ->
            prefs.getString(KEY_RECENT_COLORS, null)
                ?.split(",")
                ?.mapNotNull { hex ->
                    runCatching { Color(android.graphics.Color.parseColor("#$hex")) }.getOrNull()
                }
                ?.take(MAX_RECENTS)
                ?.forEach { list.add(it) }
        }
    }

    fun pushRecent(color: Color) {
        recentColors.removeAll { colorDistance(it, color) < 0.01f }
        recentColors.add(0, color)
        while (recentColors.size > MAX_RECENTS) recentColors.removeAt(recentColors.lastIndex)
        prefs.edit().putString(KEY_RECENT_COLORS, recentColors.joinToString(",") { c ->
            "%02X%02X%02X".format((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())
        }).apply()
    }

    var selectedColor by remember { mutableStateOf(initialColor) }
    var selectedTab  by remember { mutableIntStateOf(0) }

    // Hex input state
    var hexInput by remember(selectedColor) {
        mutableStateOf("%02X%02X%02X".format(
            (selectedColor.red   * 255).toInt(),
            (selectedColor.green * 255).toInt(),
            (selectedColor.blue  * 255).toInt()
        ))
    }

    fun applyHex(raw: String) {
        val cleaned = raw.trimStart('#').take(6)
        if (cleaned.length == 6) {
            runCatching { Color(android.graphics.Color.parseColor("#$cleaned")) }.getOrNull()?.let {
                selectedColor = it
                onColorSelected(it)
            }
        }
    }

    // On dismiss, push the final color to recents
    val wrappedDismiss = {
        if (selectedColor != initialColor) pushRecent(selectedColor)
        onDismiss()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1C1C1E))
            .padding(bottom = 32.dp)
            .navigationBarsPadding()
    ) {
        // ── Header: hex input + close ──────────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Hex input chip
            Row(
                modifier = Modifier
                    .background(Color(0xFF2C2C2E), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("#", color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                BasicTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        val filtered = raw.filter { it.isLetterOrDigit() }.uppercase().take(6)
                        hexInput = filtered
                        applyHex(filtered)
                    },
                    textStyle = TextStyle(
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.sp
                    ),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii
                    ),
                    singleLine = true,
                    modifier = Modifier.width(54.dp)
                )
            }

            IconButton(onClick = wrappedDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Close",
                    tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(24.dp))
            }
        }

        // ── Tab selector ───────────────────────────────────────────────────
        Surface(
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
            color = Color(0xFF2C2C2E),
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(modifier = Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                TabItem("Grid",     selectedTab == 0, Modifier.weight(1f)) { selectedTab = 0 }
                TabItem("Spectrum", selectedTab == 1, Modifier.weight(1f)) { selectedTab = 1 }
                TabItem("Sliders",  selectedTab == 2, Modifier.weight(1f)) { selectedTab = 2 }
            }
        }

        Spacer(Modifier.height(16.dp))

        // ── Tab content ────────────────────────────────────────────────────
        key(selectedTab) {
            when (selectedTab) {
                0 -> ColorGrid {
                    selectedColor = it
                    onColorSelected(it)
                    pushRecent(it)
                }
                1 -> SpectrumView(selectedColor) { selectedColor = it; onColorSelected(it) }
                2 -> SlidersView(selectedColor)  { selectedColor = it; onColorSelected(it) }
            }
        }

        Spacer(Modifier.height(24.dp))

        // ── Bottom bar: preview + recents ──────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Large preview swatch
            Surface(modifier = Modifier.size(80.dp), shape = RoundedCornerShape(12.dp), color = selectedColor) {}

            // Recent color circles
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                recentColors.take(MAX_RECENTS).forEach { recent ->
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(recent)
                            .border(
                                width = if (colorDistance(recent, selectedColor) < 0.01f) 2.dp else 0.dp,
                                color = Color.White,
                                shape = CircleShape
                            )
                            .clickable {
                                selectedColor = recent
                                onColorSelected(recent)
                            }
                    )
                }
                // Empty slots (dim placeholder circles)
                repeat((MAX_RECENTS - recentColors.size).coerceAtLeast(0)) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                    )
                }
            }
        }
    }
}

// ── Spectrum (HSV 2-D picker + hue bar) ───────────────────────────────────────

@Composable
private fun SpectrumView(initialColor: Color, onColorChanged: (Color) -> Unit) {
    val initHsv = remember {
        FloatArray(3).also {
            android.graphics.Color.RGBToHSV(
                (initialColor.red   * 255).toInt(),
                (initialColor.green * 255).toInt(),
                (initialColor.blue  * 255).toInt(),
                it
            )
        }
    }
    var hue by remember { mutableFloatStateOf(initHsv[0]) }
    var sat by remember { mutableFloatStateOf(initHsv[1]) }
    var bri by remember { mutableFloatStateOf(initHsv[2]) }

    val hueColor = remember(hue) {
        Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))
    }
    fun currentColor() = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, bri)))
    fun emit() = onColorChanged(currentColor())

    val density = LocalDensity.current
    var sbW by remember { mutableFloatStateOf(1f) }
    var sbH by remember { mutableFloatStateOf(1f) }
    var hueW by remember { mutableFloatStateOf(1f) }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 2-D saturation / brightness box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(8.dp))
                .onSizeChanged { sbW = it.width.toFloat(); sbH = it.height.toFloat() }
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        sat = (pos.x / sbW).coerceIn(0f, 1f)
                        bri = 1f - (pos.y / sbH).coerceIn(0f, 1f)
                        emit()
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        sat = (change.position.x / sbW).coerceIn(0f, 1f)
                        bri = 1f - (change.position.y / sbH).coerceIn(0f, 1f)
                        emit()
                    }
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.horizontalGradient(listOf(Color.White, hueColor)))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            }
            val indX = with(density) { (sat * sbW).toDp() }
            val indY = with(density) { ((1f - bri) * sbH).toDp() }
            Box(
                Modifier
                    .offset(x = indX - 9.dp, y = indY - 9.dp)
                    .size(18.dp)
                    .border(2.dp, Color.White, CircleShape)
                    .clip(CircleShape)
                    .background(currentColor())
            )
        }

        // Hue bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .clip(RoundedCornerShape(14.dp))
                .onSizeChanged { hueW = it.width.toFloat() }
                .background(
                    Brush.horizontalGradient(
                        (0..12).map { i ->
                            Color(android.graphics.Color.HSVToColor(floatArrayOf(i * 30f, 1f, 1f)))
                        }
                    )
                )
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        hue = (pos.x / hueW * 360f).coerceIn(0f, 360f)
                        emit()
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        hue = (change.position.x / hueW * 360f).coerceIn(0f, 360f)
                        emit()
                    }
                }
        ) {
            val thumbX = with(density) { (hue / 360f * hueW).toDp() }
            Box(
                Modifier
                    .offset(x = thumbX - 14.dp)
                    .size(28.dp)
                    .border(3.dp, Color.White, CircleShape)
                    .clip(CircleShape)
                    .background(hueColor)
            )
        }
    }
}

// ── Sliders (RGB + editable hex) ──────────────────────────────────────────────

@Composable
private fun SlidersView(initialColor: Color, onColorChanged: (Color) -> Unit) {
    var red   by remember { mutableFloatStateOf(initialColor.red) }
    var green by remember { mutableFloatStateOf(initialColor.green) }
    var blue  by remember { mutableFloatStateOf(initialColor.blue) }
    fun emit() = onColorChanged(Color(red, green, blue))

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        GradientSlider("R", red,   Color(0xFF1C1C1E), Color.Red)   { red   = it; emit() }
        GradientSlider("G", green, Color(0xFF1C1C1E), Color.Green) { green = it; emit() }
        GradientSlider("B", blue,  Color(0xFF1C1C1E), Color.Blue)  { blue  = it; emit() }
    }
}

@Composable
private fun GradientSlider(
    label: String,
    value: Float,
    startColor: Color,
    endColor: Color,
    onValueChange: (Float) -> Unit
) {
    val density = LocalDensity.current
    var trackW by remember { mutableFloatStateOf(1f) }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, modifier = Modifier.width(14.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .height(28.dp)
                .clip(RoundedCornerShape(14.dp))
                .onSizeChanged { trackW = it.width.toFloat() }
                .background(Brush.horizontalGradient(listOf(startColor, endColor)))
                .pointerInput(Unit) {
                    detectTapGestures { pos -> onValueChange((pos.x / trackW).coerceIn(0f, 1f)) }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        onValueChange((change.position.x / trackW).coerceIn(0f, 1f))
                    }
                }
        ) {
            val thumbX = with(density) { (value * trackW).toDp() }
            Box(
                Modifier
                    .offset(x = thumbX - 14.dp)
                    .size(28.dp)
                    .border(2.dp, Color.White, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.25f))
            )
        }

        Text(
            text = (value * 255).toInt().toString(),
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 12.sp,
            modifier = Modifier.width(32.dp)
        )
    }
}

// ── Shared helpers ─────────────────────────────────────────────────────────────

@Composable
private fun TabItem(text: String, isSelected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(32.dp),
        color = if (isSelected) Color(0xFF636366) else Color.Transparent,
        shape = RoundedCornerShape(8.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text,
                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.6f),
                fontSize = 13.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ColorGrid(onColorClick: (Color) -> Unit) {
    val colors = remember { generateColorGrid() }
    LazyVerticalGrid(
        columns = GridCells.Fixed(12),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(8.dp)),
        verticalArrangement = Arrangement.spacedBy(1.dp),
        horizontalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        items(colors) { color ->
            Box(
                modifier = Modifier
                    .aspectRatio(1f)
                    .background(color)
                    .clickable { onColorClick(color) }
            )
        }
    }
}

private fun colorDistance(a: Color, b: Color): Float {
    val dr = a.red   - b.red
    val dg = a.green - b.green
    val db = a.blue  - b.blue
    return dr * dr + dg * dg + db * db
}

private fun generateColorGrid(): List<Color> {
    val list = mutableListOf<Color>()
    listOf(
        0xFFFFFFFF, 0xFFE5E5E5, 0xFFCCCCCC, 0xFFB2B2B2, 0xFF999999, 0xFF808080,
        0xFF666666, 0xFF4D4D4D, 0xFF333333, 0xFF1A1A1A, 0xFF000000, 0xFF000000
    ).forEach { list.add(Color(it)) }
    listOf(
        listOf(0xFF003366L,0xFF000066L,0xFF330066L,0xFF660066L,0xFF990033L,0xFF990000L,0xFF993300L,0xFF996600L,0xFF999900L,0xFF669900L,0xFF339900L,0xFF006600L),
        listOf(0xFF0066CCL,0xFF0000CCL,0xFF6600CCL,0xFFCC00CCL,0xFFCC0066L,0xFFCC0000L,0xFFCC6600L,0xFFCCCC00L,0xFF66CC00L,0xFF33CC00L,0xFF00CC00L,0xFF00CC66L),
        listOf(0xFF0099FFL,0xFF3333FFL,0xFF9933FFL,0xFFFF33FFL,0xFFFF3399L,0xFFFF0000L,0xFFFF9900L,0xFFFFFF00L,0xFF99FF00L,0xFF33FF00L,0xFF00FF00L,0xFF00FF99L),
        listOf(0xFF33CCFFL,0xFF6666FFL,0xFFCC66FFL,0xFFFF66FFL,0xFFFF66B2L,0xFFFF6666L,0xFFFFB266L,0xFFFFFF66L,0xFFB2FF66L,0xFF66FF66L,0xFF66FFB2L,0xFF66FFCCL),
        listOf(0xFF66DBFFL,0xFF9999FFL,0xFFD699FFL,0xFFFF99FFL,0xFFFF99CCL,0xFFFF9999L,0xFFFFCC99L,0xFFFFFF99L,0xFF99FF99L,0xFF99FF99L,0xFF99FFCCL,0xFF99FFFFL),
        listOf(0xFF99E6FFL,0xFFB2B2FFL,0xFFE6B2FFL,0xFFFFB2FFL,0xFFFFB2D6L,0xFFFFB2B2L,0xFFFFD6B2L,0xFFFFFFB2L,0xFFB2FFB2L,0xFFB2FFB2L,0xFFB2FFE6L,0xFFB2FFFFL),
        listOf(0xFFCCEFFFL,0xFFCCCCFFL,0xFFE6CCFFL,0xFFFFCCFFL,0xFFFFCCE6L,0xFFFFCCCCL,0xFFFFE6CCL,0xFFFFFFCCL,0xFFCCFFCCL,0xFFCCFFCCL,0xFFCCFFE6L,0xFFCCFFFFL),
        listOf(0xFFE5F7FFL,0xFFE5E5FFL,0xFFF2E5FFL,0xFFFFE5FFL,0xFFFFE5F2L,0xFFFFE5E5L,0xFFFFF2E5L,0xFFFFFFE5L,0xFFE5FFE5L,0xFFE5FFE5L,0xFFE5FFF2L,0xFFE5FFFFL)
    ).forEach { row -> row.forEach { list.add(Color(it)) } }
    return list
}
