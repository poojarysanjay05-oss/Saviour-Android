package com.expensetracker.saviour.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Mirrors iOS Theme.swift — keep these in sync if visual parity matters.
 */
object SaviourColors {
    val Background    = Color(0xFF0D0D0F)
    val Panel         = Color(0xFF1F1F21)
    val PanelElevated = Color(0xFF242427)
    val Stroke        = Color(0xFF2E2E33)
    val TextPrimary   = Color(0xFFFAFAFA)
    val TextSecondary = Color(0xFFC7C7C7)
    val Muted         = Color(0xFF8C8C8C)
    val Accent        = Color(0xFFE6C763)
    val SendAccent    = Color(0xFF9E8038)
    val BrandBlue     = Color(0xFF1C75F5)

    // Category default pastel colors (mirrors CategoryColorStore.defaults on iOS)
    val FoodPastel          = Color(0xFFFCD3AD)
    val TransportPastel     = Color(0xFFADD9FC)
    val ShoppingPastel      = Color(0xFFFCC2E0)
    val EntertainmentPastel = Color(0xFFD6C2FC)
    val BillsPastel         = Color(0xFFFCF2AD)
    val HealthPastel        = Color(0xFFBDF5D1)
    val GroceriesPastel     = Color(0xFFFCE0AD)
    val OtherPastel         = Color(0xFFDBDBE6)
}
