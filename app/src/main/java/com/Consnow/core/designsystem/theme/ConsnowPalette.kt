package com.Consnow.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Consnow design tokens (Nov 2026 redesign).
 *
 * Used by the redesigned screens: Welcome, Sign in / Create account, Permission priming and
 * the Add friend sheet. Home and the friend profile still use Theme.kt for now.
 *
 * Dark is the identity (navy neutrals + Consnow teal). Light is the same system, darkened
 * where needed so every text colour stays at 4.5:1 or better.
 *
 * Rules:
 *  - accent (teal) = the one action colour: primary buttons, focus, links, progress.
 *  - Text on a teal button is dark ink, not white: white on #38B6A3 is only 2.5:1.
 *  - active (green) / inactive (coral) = status only, always next to words.
 *  - error = genuinely wrong input or failed actions. Offline is not an error: it uses textSecondary.
 */
@Immutable
data class ConsnowPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,        // cards, sheets
    val inset: Color,          // fields and wells inside a surface
    val divider: Color,        // hairlines between rows
    val fieldBorder: Color,    // input outlines (3:1 against their container)
    val text: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,     // secondary accent: links on dark, icon tint on tiles
    val accentTint: Color,     // icon-tile background
    val active: Color,
    val activeText: Color,
    val inactive: Color,
    val error: Color,
    val errorTint: Color,
)

val ConsnowDark = ConsnowPalette(
    isDark = true,
    background = Color(0xFF101827),
    surface = Color(0xFF1C2739),
    inset = Color(0xFF101827),
    divider = Color(0xFF314256),
    fieldBorder = Color(0xFF64748B),
    text = Color(0xFFF1F5F9),
    textSecondary = Color(0xFF94A3B8),
    accent = Color(0xFF38B6A3),
    onAccent = Color(0xFF06201C),
    accentSoft = Color(0xFFA7DCD3),
    accentTint = Color(0xFF38B6A3).copy(alpha = 0.14f),
    active = Color(0xFF34C759),
    activeText = Color(0xFF54D68B),
    inactive = Color(0xFFE87979),
    error = Color(0xFFE87979),
    errorTint = Color(0xFFE87979).copy(alpha = 0.12f),
)

val ConsnowLight = ConsnowPalette(
    isDark = false,
    background = Color(0xFFF8FAFC),
    surface = Color(0xFFFFFFFF),
    inset = Color(0xFFF1F5F9),
    divider = Color(0xFFE2E8F0),
    fieldBorder = Color(0xFF7B8AA0),
    text = Color(0xFF0F172A),
    textSecondary = Color(0xFF5B6B7F),
    accent = Color(0xFF1F7F71),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0xFF1F7F71),
    accentTint = Color(0xFF1F7F71).copy(alpha = 0.10f),
    active = Color(0xFF1E9E50),
    activeText = Color(0xFF187A3E),
    inactive = Color(0xFFC85A5A),
    error = Color(0xFFB84A4A),
    errorTint = Color(0xFFB84A4A).copy(alpha = 0.10f),
)

/** Follows whatever theme the app is drawing (system light/dark), like the friends list does. */
@Composable
fun consnowPalette(): ConsnowPalette =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) ConsnowDark else ConsnowLight

/**
 * Type scale. Roboto (the platform font, no extra download); two working weights,
 * Normal and SemiBold, so hierarchy comes from size and colour rather than bold everywhere.
 */
object ConsnowType {
    val screenTitle = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp)
    val sheetTitle = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
    val itemTitle = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal)
    val supporting = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)
    val label = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    val overline = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp)
    val button = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp)
    val code = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
}

/** 4 dp grid. Screen edge 24, between related items 8–12, between groups 24–32. */
object ConsnowSpace {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val screen = 24.dp
}

/** Radii: 12 = fields, tiles, code cells; 14 = buttons; 24 = sheet top corners. */
object ConsnowShape {
    val small = 12.dp
    val button = 14.dp
    val sheet = 24.dp
}
