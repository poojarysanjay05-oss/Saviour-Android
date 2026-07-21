package com.expensetracker.saviour.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.saviour.data.models.Category
import com.expensetracker.saviour.data.stores.CategoryColorStore
import com.expensetracker.saviour.data.stores.CategoryStore
import com.expensetracker.saviour.ui.components.CategoryIcon
import com.expensetracker.saviour.ui.components.SaviourBottomSheet
import com.expensetracker.saviour.ui.theme.SaviourColors

import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt
import com.expensetracker.saviour.ui.theme.LocalSaviourColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CategoryCustomisationScreen(
    categoryStore: CategoryStore,
    categoryColorStore: CategoryColorStore,
    onBack: () -> Unit
) {
    val SaviourColors = LocalSaviourColors.current
    var showAddSheet by remember { mutableStateOf(false) }
    var pickingColorForCategory by remember { mutableStateOf<Category?>(null) }
    var editingCategory by remember { mutableStateOf<Category?>(null) }

    if (showAddSheet) {
        SaviourBottomSheet(
            onDismiss = { showAddSheet = false },
        ) {
            AddCategorySheet(
                categoryStore = categoryStore,
                onDismiss = { showAddSheet = false }
            )
        }
    }

    if (editingCategory != null) {
        SaviourBottomSheet(
            onDismiss = { editingCategory = null },
        ) {
            // Reusing AddCategorySheet logic for editing
            EditCategorySheet(
                category = editingCategory!!,
                categoryStore = categoryStore,
                onDismiss = { editingCategory = null }
            )
        }
    }

    if (pickingColorForCategory != null) {
        SaviourBottomSheet(
            onDismiss = { pickingColorForCategory = null },
            containerColor = Color(0xFF1C1C1E),
            dragHandle = null,
        ) {
            ColorPickerSheet(
                initialColor = categoryColorStore.color(pickingColorForCategory!!, SaviourColors),
                onColorSelected = { color ->
                    categoryColorStore.setColor(color, pickingColorForCategory!!)
                },
                onDismiss = { pickingColorForCategory = null }
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SaviourColors.Background)
            .statusBarsPadding()
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = SaviourColors.Panel,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Back", tint = SaviourColors.TextPrimary)
                }
            }
            Text(
                "Customise Categories",
                color = SaviourColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Surface(
                onClick = { showAddSheet = true },
                shape = CircleShape,
                color = SaviourColors.Panel,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Add, contentDescription = "Add", tint = SaviourColors.Accent)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(categoryStore.all, key = { it.id }) { cat ->
                SwipeableCategoryRow(
                    cat = cat,
                    color = categoryColorStore.color(cat, SaviourColors),
                    isCustomised = categoryColorStore.isCustomised(cat),
                    onColorClick = { pickingColorForCategory = cat },
                    onResetColor = { categoryColorStore.resetColor(cat) },
                    onEdit = { editingCategory = cat },
                    onDelete = { categoryStore.deleteCategory(cat) }
                )
            }
        }
    }
}

private enum class CategoryDragValue { Start, End }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SwipeableCategoryRow(
    cat: Category,
    color: Color,
    isCustomised: Boolean,
    onColorClick: () -> Unit,
    onResetColor: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val SaviourColors = LocalSaviourColors.current
    if (cat.isBuiltIn) {
        CategoryCustomRow(cat, color, isCustomised, onColorClick, onResetColor)
        return
    }

    val density = LocalDensity.current
    val actionWidthPx = with(density) { 110.dp.toPx() }

    val state = remember {
        AnchoredDraggableState(
            initialValue = CategoryDragValue.Start,
            anchors = DraggableAnchors {
                CategoryDragValue.Start at 0f
                CategoryDragValue.End at -actionWidthPx
            },
            positionalThreshold = { distance: Float -> distance * 0.3f },
            velocityThreshold = { with(density) { 100.dp.toPx() } },
            snapAnimationSpec = spring(dampingRatio = 0.7f, stiffness = 300f),
            decayAnimationSpec = exponentialDecay()
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(intrinsicSize = IntrinsicSize.Min)
    ) {
        // Actions Background
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onEdit,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF007AFF))
            ) {
                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF3B30))
            ) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }

        // Foreground content
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(state.requireOffset().roundToInt(), 0) }
                .anchoredDraggable(state, Orientation.Horizontal),
            shape = RoundedCornerShape(24.dp),
            color = SaviourColors.Panel
        ) {
            CategoryCustomRow(cat, color, isCustomised, onColorClick, onResetColor)
        }
    }
}

@Composable
private fun EditCategorySheet(
    category: Category,
    categoryStore: CategoryStore,
    onDismiss: () -> Unit
) {
    val SaviourColors = LocalSaviourColors.current
    var name by remember { mutableStateOf(category.name) }
    var emoji by remember { mutableStateOf(category.defaultEmoji) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Edit Category", color = SaviourColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(24.dp))
        
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Emoji Input
            Surface(
                color = SaviourColors.PanelElevated,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    BasicTextField(
                        value = emoji,
                        onValueChange = { if (it.length <= 2) emoji = it },
                        textStyle = TextStyle(fontSize = 24.sp, textAlign = TextAlign.Center),
                        modifier = Modifier.width(40.dp)
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            // Name Input
            Surface(
                color = SaviourColors.PanelElevated,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(56.dp)
            ) {
                Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.padding(horizontal = 16.dp)) {
                    BasicTextField(
                        value = name,
                        onValueChange = { name = it },
                        textStyle = TextStyle(color = SaviourColors.TextPrimary, fontSize = 16.sp),
                        cursorBrush = SolidColor(SaviourColors.Accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        
        Spacer(Modifier.height(32.dp))
        
        Button(
            onClick = {
                categoryStore.updateCategory(category, name, emoji)
                onDismiss()
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SaviourColors.Accent)
        ) {
            Text("Save Changes", color = Color.Black, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CategoryCustomRow(
    cat: Category,
    color: Color,
    isCustomised: Boolean,
    onColorClick: () -> Unit,
    onResetColor: () -> Unit
) {
    val SaviourColors = LocalSaviourColors.current
    Surface(
        color = SaviourColors.Panel,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(color),
                contentAlignment = Alignment.Center
            ) {
                CategoryIcon(cat, size = 36.dp)
            }
            Spacer(Modifier.width(16.dp))
            Text(
                cat.name,
                color = SaviourColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                modifier = Modifier.weight(1f)
            )
            
            // Color Indicator Circle (Gradient matching reference)
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.sweepGradient(
                            listOf(
                                Color(0xFFFF9500),
                                Color(0xFFFFCC00),
                                Color(0xFF34C759),
                                Color(0xFF007AFF),
                                Color(0xFF5856D6),
                                Color(0xFFAF52DE),
                                Color(0xFFFF2D55),
                                Color(0xFFFF9500)
                            )
                        )
                    )
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(SaviourColors.Panel)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(color)
                    .clickable { onColorClick() }
            )

            if (isCustomised) {
                Spacer(Modifier.width(12.dp))
                Text(
                    "Reset",
                    color = SaviourColors.Muted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable { onResetColor() }
                )
            }
        }
    }
}

