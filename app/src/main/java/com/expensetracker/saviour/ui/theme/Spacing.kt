package com.expensetracker.saviour.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Saviour spacing scale — strict 4-point grid.
 *
 * Use these tokens instead of literal dp values so the entire app stays on the
 * grid. Mapping from iOS values (which often use 14/18/22) → grid tokens:
 *
 *   iOS  5  →  xs     (4)
 *   iOS  6  →  xs     (4)   or sm (8) if larger feel needed
 *   iOS  10 →  md     (12)
 *   iOS  14 →  lg     (16)
 *   iOS  18 →  lg     (16)  or xl (20)
 *   iOS  22 →  xl     (20)  or xxl (24)
 *   iOS  26 →  xxl    (24)  or xxxl (28)
 */
object Spacing {
    val none  = 0.dp
    val xxs   = 2.dp     // hairlines, dividers
    val xs    = 4.dp     // tight inline gaps
    val sm    = 8.dp
    val md    = 12.dp
    val lg    = 16.dp    // default content padding
    val xl    = 20.dp
    val xxl   = 24.dp
    val xxxl  = 28.dp    // iOS-style screen edge padding
    val huge  = 32.dp
    val gap5  = 40.dp
    val gap6  = 48.dp
    val gap7  = 56.dp
    val gap8  = 64.dp
}

/**
 * Saviour corner-radius scale — also on the 4-point grid.
 *
 * Maps to common card / chip / button sizes from the iOS design.
 */
object Radius {
    val xs    = 4.dp     // pill text
    val sm    = 8.dp
    val md    = 12.dp    // chips, small buttons
    val lg    = 16.dp    // standard buttons, expense cards
    val xl    = 20.dp    // panel cards, intro card
    val xxl   = 24.dp    // large panels (profile, budgets)
    val pill  = 9999.dp  // fully rounded
}
