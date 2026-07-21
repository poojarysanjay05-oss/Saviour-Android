package com.expensetracker.saviour.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.expensetracker.saviour.ui.theme.SaviourColors
import androidx.compose.ui.graphics.Color
import com.expensetracker.saviour.ui.theme.LocalSaviourColors

/**
 * App-wide bottom sheet wrapper.
 *
 * Standardises:
 *   - Corner radius      : 28dp top-start / top-end
 *   - Drag handle        : Muted 40% — override with null if the sheet draws its own header
 *   - Container colour   : SaviourColors.Background — override for elevated-panel sheets
 *   - Insets             : zero (callers handle their own padding)
 *   - Animation          : Material3 spring (DampingRatioNoBouncy, StiffnessMediumLow)
 *                          via skipPartiallyExpanded = true — sheet snaps directly to full
 *
 * Pass a custom [sheetState] when the caller needs a reference to it
 * (e.g. CategoryDetailSheet which passes state down to its content).
 */
@ExperimentalMaterial3Api
@Composable
fun SaviourBottomSheet(
    onDismiss: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor: Color? = null,   // null → resolved from active theme inside the function
    dragHandle: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val themeColors = LocalSaviourColors.current
    val resolvedContainer = containerColor ?: themeColors.Background
    val resolvedHandle: (@Composable () -> Unit)? = dragHandle ?: {
        BottomSheetDefaults.DragHandle(color = themeColors.Muted.copy(alpha = 0.4f))
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = resolvedContainer,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = resolvedHandle,
        contentWindowInsets = { WindowInsets(0) },
        content = content,
    )
}
