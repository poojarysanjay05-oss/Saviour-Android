package com.expensetracker.saviour.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.saviour.data.stores.CategoryStore
import com.expensetracker.saviour.ui.theme.DMSansFamily
import com.expensetracker.saviour.ui.theme.SaviourColors
import com.expensetracker.saviour.ui.theme.LocalSaviourColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCategorySheet(
    categoryStore: CategoryStore,
    onDismiss: () -> Unit
) {
    val SaviourColors = LocalSaviourColors.current
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("📌") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SaviourColors.Background)
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .navigationBarsPadding()
    ) {
        // Top Action Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = SaviourColors.Accent, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            }
            Text(
                "New Category",
                color = SaviourColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            TextButton(
                onClick = {
                    if (name.isNotBlank()) {
                        categoryStore.addCategory(name, emoji)
                        onDismiss()
                    }
                },
                enabled = name.isNotBlank()
            ) {
                Text(
                    "Create",
                    color = if (name.isNotBlank()) SaviourColors.Accent else SaviourColors.Muted,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.height(32.dp))

        // Large Preview Icon
        Box(
            modifier = Modifier
                .size(100.dp)
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(28.dp))
                .background(SaviourColors.Panel),
            contentAlignment = Alignment.Center
        ) {
            Text(emoji, fontSize = 48.sp)
        }

        Spacer(Modifier.height(48.dp))

        // Name Input
        Text(
            "Category Name",
            color = SaviourColors.Muted,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Surface(
            color = SaviourColors.Panel,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.padding(horizontal = 16.dp)) {
                BasicTextField(
                    value = name,
                    onValueChange = { name = it },
                    textStyle = TextStyle(color = SaviourColors.TextPrimary, fontSize = 16.sp, fontFamily = DMSansFamily),
                    cursorBrush = SolidColor(SaviourColors.Accent),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (name.isEmpty()) {
                            Text("e.g. Gym, Pets, Travel", color = Color(0xFF55555A), fontSize = 16.sp, fontFamily = DMSansFamily)
                        }
                        inner()
                    }
                )
            }
        }

        Spacer(Modifier.height(24.dp))

        // Emoji Input (Simple text field for now, normally an emoji picker)
        Text(
            "Emoji",
            color = SaviourColors.Muted,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Surface(
            color = SaviourColors.Panel,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.padding(horizontal = 16.dp)) {
                BasicTextField(
                    value = emoji,
                    onValueChange = { if (it.length <= 2) emoji = it }, // Rough check for emoji length
                    textStyle = TextStyle(color = SaviourColors.TextPrimary, fontSize = 16.sp, fontFamily = DMSansFamily),
                    cursorBrush = SolidColor(SaviourColors.Accent),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (emoji.isEmpty()) {
                            Text("Tap to pick an emoji", color = Color(0xFF55555A), fontSize = 16.sp, fontFamily = DMSansFamily)
                        }
                        inner()
                    }
                )
            }
        }
        
        Spacer(Modifier.height(48.dp))
    }
}
