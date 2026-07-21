package com.expensetracker.saviour.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expensetracker.saviour.data.stores.AppTheme

/**
 * A theme-aware colour palette whose property names exactly mirror [SaviourColors].
 * Screens can shadow the static object with one line:
 *   val SaviourColors = LocalSaviourColors.current
 * and all existing SaviourColors.X references will automatically resolve to
 * whichever theme is active — no other changes needed.
 */
data class ThemeColors(
    // Core palette — same names as SaviourColors so the shadow trick works
    val Background: Color,
    val Panel: Color,
    val PanelElevated: Color,
    val Stroke: Color,
    val TextPrimary: Color,
    val TextSecondary: Color,
    val Muted: Color,
    val Accent: Color,
    val SendAccent: Color,
    val BrandBlue: Color,
    // Extra theme tokens
    val AccentSoft: Color,
    val Mint: Color,
    val Coral: Color,
    val Gold: Color,
    val Glass: Color,
    val GlassBorder: Color,
    val CardRadius: Dp,
    // Text/icon color to use ON top of an Accent-coloured surface
    val onAccent: Color,
    // Category pastels
    val FoodPastel: Color,
    val TransportPastel: Color,
    val ShoppingPastel: Color,
    val EntertainmentPastel: Color,
    val BillsPastel: Color,
    val HealthPastel: Color,
    val GroceriesPastel: Color,
    val OtherPastel: Color,
)

/** Provides the active ThemeColors throughout the composition. */
val LocalSaviourColors = compositionLocalOf<ThemeColors> { ClassicThemeColors }

val ClassicThemeColors = ThemeColors(
    Background      = SaviourColors.Background,
    Panel           = SaviourColors.Panel,
    PanelElevated   = SaviourColors.PanelElevated,
    Stroke          = SaviourColors.Stroke,
    TextPrimary     = SaviourColors.TextPrimary,
    TextSecondary   = SaviourColors.TextSecondary,
    Muted           = SaviourColors.Muted,
    Accent          = SaviourColors.Accent,
    SendAccent      = SaviourColors.SendAccent,
    BrandBlue       = SaviourColors.BrandBlue,
    AccentSoft      = Color(0xFFC9A227),
    Mint            = Color(0xFF4AFFC0),
    Coral           = Color(0xFFFF6B6B),
    Gold            = SaviourColors.Accent,
    Glass           = Color(0x1AFFFFFF),
    GlassBorder     = Color(0x33E6C763),
    CardRadius      = 24.dp,
    onAccent        = Color.Black,  // gold pill → black icon/text
    FoodPastel          = SaviourColors.FoodPastel,
    TransportPastel     = SaviourColors.TransportPastel,
    ShoppingPastel      = SaviourColors.ShoppingPastel,
    EntertainmentPastel = SaviourColors.EntertainmentPastel,
    BillsPastel         = SaviourColors.BillsPastel,
    HealthPastel        = SaviourColors.HealthPastel,
    GroceriesPastel     = SaviourColors.GroceriesPastel,
    OtherPastel         = SaviourColors.OtherPastel,
)

val GenZThemeColors = ThemeColors(
    Background      = GenZColors.Background,
    Panel           = GenZColors.Panel,
    PanelElevated   = GenZColors.PanelElevated,
    Stroke          = GenZColors.Stroke,
    TextPrimary     = GenZColors.TextPrimary,
    TextSecondary   = GenZColors.TextSecondary,
    Muted           = GenZColors.Muted,
    Accent          = GenZColors.Accent,
    SendAccent      = GenZColors.SendAccent,
    BrandBlue       = GenZColors.ElectricBlue,
    AccentSoft      = GenZColors.AccentSoft,
    Mint            = GenZColors.Mint,
    Coral           = GenZColors.Coral,
    Gold            = GenZColors.Gold,
    Glass           = GenZColors.Glass,
    GlassBorder     = GenZColors.GlassBorder,
    CardRadius      = 28.dp,
    onAccent        = Color.Black,  // white pill → black icon/text
    FoodPastel          = GenZColors.FoodPastel,
    TransportPastel     = GenZColors.TransportPastel,
    ShoppingPastel      = GenZColors.ShoppingPastel,
    EntertainmentPastel = GenZColors.EntertainmentPastel,
    BillsPastel         = GenZColors.BillsPastel,
    HealthPastel        = GenZColors.HealthPastel,
    GroceriesPastel     = GenZColors.GroceriesPastel,
    OtherPastel         = GenZColors.OtherPastel,
)

val LightThemeColors = ThemeColors(
    Background      = LightColors.Background,
    Panel           = LightColors.Panel,
    PanelElevated   = LightColors.PanelElevated,
    Stroke          = LightColors.Stroke,
    TextPrimary     = LightColors.TextPrimary,
    TextSecondary   = LightColors.TextSecondary,
    Muted           = LightColors.Muted,
    Accent          = LightColors.Accent,
    SendAccent      = LightColors.SendAccent,
    BrandBlue       = LightColors.BrandBlue,
    AccentSoft      = LightColors.AccentSoft,
    Mint            = LightColors.Mint,
    Coral           = LightColors.Coral,
    Gold            = LightColors.Gold,
    Glass           = LightColors.Glass,
    GlassBorder     = LightColors.GlassBorder,
    CardRadius      = 24.dp,
    onAccent        = Color.Black,  // gold pill → black icon/text
    FoodPastel          = LightColors.FoodPastel,
    TransportPastel     = LightColors.TransportPastel,
    ShoppingPastel      = LightColors.ShoppingPastel,
    EntertainmentPastel = LightColors.EntertainmentPastel,
    BillsPastel         = LightColors.BillsPastel,
    HealthPastel        = LightColors.HealthPastel,
    GroceriesPastel     = LightColors.GroceriesPastel,
    OtherPastel         = LightColors.OtherPastel,
)

fun themeColorsFor(theme: AppTheme) = when (theme) {
    AppTheme.CLASSIC -> ClassicThemeColors
    AppTheme.GENZ    -> GenZThemeColors
    AppTheme.LIGHT   -> LightThemeColors
}
