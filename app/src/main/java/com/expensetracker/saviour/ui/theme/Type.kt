package com.expensetracker.saviour.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font as GFont
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.sp
import com.expensetracker.saviour.R

/**
 * Google Fonts provider — used for downloadable fonts (DM Mono).
 */
private val googleFontProvider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
)

/**
 * DM Mono — monospace font for numbers, amounts, dates.
 */
val DMMonoFamily: FontFamily = FontFamily(
    GFont(
        googleFont = GoogleFont("DM Mono"),
        fontProvider = googleFontProvider,
        weight = FontWeight.Normal,
    ),
    GFont(
        googleFont = GoogleFont("DM Mono"),
        fontProvider = googleFontProvider,
        weight = FontWeight.Medium,
    ),
)

/**
 * DM Sans variable font setup.
 */
val DMSansFamily: FontFamily = FontFamily(
    Font(R.font.dm_sans, FontWeight.Normal),
    Font(R.font.dm_sans, FontWeight.Medium),
    Font(R.font.dm_sans, FontWeight.SemiBold),
    Font(R.font.dm_sans, FontWeight.Bold),
)

/**
 * PT Serif — used for the "Saviour" wordmark, matching iOS's serif design.
 */
val PTSerifFamily: FontFamily = FontFamily(
    Font(R.font.pt_serif, FontWeight.Normal),
    Font(R.font.pt_serif, FontWeight.SemiBold),
    Font(R.font.pt_serif, FontWeight.Bold),
)

val SaviourTypography = Typography(
    bodyLarge = TextStyle(fontFamily = DMSansFamily, fontWeight = FontWeight.Normal, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = DMSansFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp),
    bodySmall = TextStyle(fontFamily = DMSansFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp),
    titleLarge = TextStyle(fontFamily = DMSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
    titleMedium = TextStyle(fontFamily = DMSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
    titleSmall = TextStyle(fontFamily = DMSansFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp),
    labelLarge = TextStyle(fontFamily = DMSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = DMSansFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = DMSansFamily, fontWeight = FontWeight.Medium, fontSize = 10.sp),
)
