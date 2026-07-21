package com.expensetracker.saviour.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.expensetracker.saviour.data.stores.AppTheme

/** Provides the active [AppTheme] to any composable in the tree. */
val LocalAppTheme = staticCompositionLocalOf { AppTheme.CLASSIC }

private fun darkSchemeFor(c: ThemeColors) = darkColorScheme(
    primary        = c.Accent,
    onPrimary      = Color.White,
    secondary      = c.BrandBlue,
    onSecondary    = c.TextPrimary,
    background     = c.Background,
    onBackground   = c.TextPrimary,
    surface        = c.Panel,
    onSurface      = c.TextPrimary,
    surfaceVariant = c.PanelElevated,
    outline        = c.Stroke,
)

private fun lightSchemeFor(c: ThemeColors) = lightColorScheme(
    primary        = c.Accent,
    onPrimary      = Color.White,
    secondary      = c.BrandBlue,
    onSecondary    = Color.White,
    background     = c.Background,
    onBackground   = c.TextPrimary,
    surface        = c.Panel,
    onSurface      = c.TextPrimary,
    surfaceVariant = c.PanelElevated,
    outline        = c.Stroke,
)

@Composable
fun SaviourTheme(
    appTheme: AppTheme = AppTheme.CLASSIC,
    content: @Composable () -> Unit,
) {
    val colors = themeColorsFor(appTheme)
    val colorScheme = if (appTheme == AppTheme.LIGHT) lightSchemeFor(colors) else darkSchemeFor(colors)
    CompositionLocalProvider(LocalSaviourColors provides colors, LocalAppTheme provides appTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography  = SaviourTypography,
            content     = content,
        )
    }
}
