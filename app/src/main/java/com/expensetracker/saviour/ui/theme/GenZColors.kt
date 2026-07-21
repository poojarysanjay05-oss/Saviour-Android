package com.expensetracker.saviour.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Gen Z theme palette — vibrant electric blue background, white text.
 * Reference: bold blue × orange × white like the reference screenshot.
 */
object GenZColors {
    // Backgrounds — vibrant electric blue
    val Background    = Color(0xFF2B2BF2)   // deep electric blue
    val Panel         = Color(0xFF3535FF)   // slightly brighter card surface
    val PanelElevated = Color(0xFF4242FF)   // elevated card
    val Stroke        = Color(0x555555FF)   // subtle blue-tinted border

    // Text — white on blue
    val TextPrimary   = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xCCFFFFFF)   // 80% white
    val Muted         = Color(0x99FFFFFF)   // 60% white

    // Primary accent — white (clean contrast on blue)
    val Accent        = Color(0xFFFFFFFF)
    val AccentSoft    = Color(0xCCFFFFFF)
    val SendAccent    = Color(0xAAFFFFFF)

    // Secondary accents — all white/blue tints
    val Mint          = Color(0xFFFFFFFF)
    val Coral         = Color(0xFFFFFFFF)
    val ElectricBlue  = Color(0xFF82B1FF)
    val Gold          = Color(0xFFFFFFFF)

    // Gradient stops — blue only
    val GradientStart = Color(0xFF2B2BF2)
    val GradientMid   = Color(0xFF3D3DFF)
    val GradientEnd   = Color(0xFF5555FF)

    // Glass overlay
    val Glass         = Color(0x22FFFFFF)
    val GlassBorder   = Color(0x44FFFFFF)

    // Category pastels — white tints on blue
    val FoodPastel          = Color(0xCCFFFFFF)
    val TransportPastel     = Color(0xAAFFFFFF)
    val ShoppingPastel      = Color(0xCCFFFFFF)
    val EntertainmentPastel = Color(0xAAFFFFFF)
    val BillsPastel         = Color(0xCCFFFFFF)
    val HealthPastel        = Color(0xAAFFFFFF)
    val GroceriesPastel     = Color(0xCCFFFFFF)
    val OtherPastel         = Color(0xAAFFFFFF)
}
