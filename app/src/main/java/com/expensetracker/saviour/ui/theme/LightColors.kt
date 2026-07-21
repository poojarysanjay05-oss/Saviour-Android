package com.expensetracker.saviour.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Light theme palette — clean white background, slate-indigo accent.
 */
object LightColors {
    // Backgrounds
    val Background    = Color(0xFFF7F7F8)   // off-white
    val Panel         = Color(0xFFFFFFFF)   // pure white card
    val PanelElevated = Color(0xFFF0F0F3)   // slightly lifted surface
    val Stroke        = Color(0xFFE0E0E5)   // subtle divider

    // Text — black-first for maximum contrast on white
    val TextPrimary   = Color(0xFF000000)
    val TextSecondary = Color(0xFF1A1A1A)
    val Muted         = Color(0xFF555555)

    // Accent — gold (matches Classic palette)
    val Accent        = Color(0xFFE6C763)
    val AccentSoft    = Color(0xFFC9A227)
    val SendAccent    = Color(0xFF9E8038)
    val BrandBlue     = Color(0xFFC9A227)   // deep gold (aurora orb 2)

    // Extras — aurora orb tints are warm amber/gold so insight cards glow golden
    val Mint          = Color(0xFF10B981)
    val Coral         = Color(0xFFE6A817)   // warm amber (used for aurora orb 1)
    val Gold          = Color(0xFFD97706)
    val Glass         = Color(0x0A000000)
    val GlassBorder   = Color(0x33E6C763)

    // Category pastels — deepened for contrast on white background
    val FoodPastel          = Color(0xFFFFAA6B)   // warm orange
    val TransportPastel     = Color(0xFF6FB8F5)   // sky blue
    val ShoppingPastel      = Color(0xFFF57AC0)   // rose pink
    val EntertainmentPastel = Color(0xFFA87EF0)   // medium purple
    val BillsPastel         = Color(0xFFFFCC3A)   // amber yellow
    val HealthPastel        = Color(0xFF4DD98A)   // medium green
    val GroceriesPastel     = Color(0xFFFFB03A)   // deep amber
    val OtherPastel         = Color(0xFFA0A0B8)   // slate gray
}
