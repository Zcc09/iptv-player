package com.zcc09.iptvplayer.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zcc09.iptvplayer.R
import com.zcc09.iptvplayer.core.L10n

/**
 * Visual direction: Amber-OLED (the Zcc09 design identity, tokens v1.0).
 *
 * Product: a player for someone who watches one live panel every day, on a phone
 * in the morning and a TV at night. Character: quiet, exact, night-first.
 * World: OLED-black broadcast desk — tiny obsidian elevation steps, ice-periwinkle
 * ink, one amber signal for "live / primary action", and ultraviolet reserved for
 * in-app accents (selection, progress, the active tab underline).
 *
 * The rules that matter here:
 *  - Canvas is true black (#000000), not near-black: on an OLED the pixels switch off.
 *  - Elevation is four steps (#000 → #08080C → #101017 → #181822) and hairlines;
 *    no drop shadows, no glows.
 *  - Amber is two tokens: #FF7309 for text, icons, focus rings and tracks on black
 *    (7.7:1), #B84200 for filled surfaces that carry white ink (5.5:1).
 *  - Ultraviolet (#6700FF / text #B180FF) never leaves the app UI — never an icon.
 *  - IBM Plex Sans for copy, IBM Plex Mono (tabular) for every live figure.
 *  - Sentence case only; 8dp control radius, 12dp card radius.
 */
private val Void = Color(0xFF000000) // root canvas, pixels off
private val Surface1 = Color(0xFF08080C) // cards and panels
private val Surface2 = Color(0xFF101017) // inputs, secondary buttons
private val Surface3 = Color(0xFF181822) // pressed states, slider troughs

private val InkPrimary = Color(0xFFFFFFFF) // 21:1 on black
private val InkSecondary = Color(0xFFD2D9FB) // body text, 15.1:1
private val InkMuted = Color(0xFF8C93B5) // metadata, 7.0:1
private val InkDisabled = Color(0xFF555B78)

private val LineSubtle = Color(0x17D2D9FB) // hairline, quietest
private val LineDefault = Color(0x29D2D9FB) // hairline, default
private val LineStrong = Color(0x47D2D9FB) // hairline, emphasis

private val AmberFill = Color(0xFFB84200) // filled primary, white ink
private val AmberSignal = Color(0xFFFF7309) // amber ink on black, focus, tracks
private val AmberSoft = Color(0x24FF7309) // amber as a container tint

private val VioletSignal = Color(0xFF6700FF) // in-app only: selection, progress
private val VioletInk = Color(0xFFB180FF) // violet text on dark, 7.4:1
private val VioletSoft = Color(0x2E6700FF) // selected surface tint

private val Bad = Color(0xFFF43F5E)
private val BadSoft = Color(0xFF350D19)

/**
 * Amber-OLED tokens that Material's ColorScheme has no slot for. Read these by
 * name; the scheme's slots are for Material components.
 */
object Oled {
    val Good = Color(0xFF22C55E)      // "Connected", guide source ok
    val Warn = Color(0xFFF59E0B)
    val Bad = Color(0xFFF43F5E)       // recording / failure
    val InkMuted = Color(0xFF8C93B5)  // metadata, captions
    val InkDisabled = Color(0xFF555B78)
    val VioletSignal = Color(0xFF6700FF) // in-app accent: progress, active underline
    val VioletInk = Color(0xFFB180FF)
    val AmberSignal = Color(0xFFFF7309)
    val AmberFill = Color(0xFFB84200)
    val LineSubtle = Color(0x17D2D9FB)
    val LineDefault = Color(0x29D2D9FB)
    val LineStrong = Color(0x47D2D9FB)
}

/** IBM Plex Sans — UI copy. Bundled OFL files from the design system. */
val PlexSans = FontFamily(
    Font(R.font.ibm_plex_sans_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_semibold, FontWeight.SemiBold)
)

/** IBM Plex Mono — channel numbers, timecodes, bitrates, versions. Never Arabic. */
val PlexMono = FontFamily(
    Font(R.font.ibm_plex_mono_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_mono_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_mono_semibold, FontWeight.SemiBold)
)

/**
 * Material slots, mapped to the Amber-OLED semantics:
 *  primary          amber ink (#FF7309) — text, icons, focus, tracks on black
 *  primaryContainer filled amber (#B84200) with white ink — "the one loud card/button"
 *  onPrimary        black — any default Filled Button (amber #FF7309 behind black text)
 *  secondary        semantic good — the "Connected" line
 *  secondaryContainer violet soft + violet ink — FilterChip selected (selection is violet)
 *  tertiary         ultraviolet — in-app accent: progress bars, active underline, badges
 */
private val IptvColors = darkColorScheme(
    primary = AmberSignal,
    onPrimary = Void,
    primaryContainer = AmberFill,
    onPrimaryContainer = InkPrimary,
    inversePrimary = AmberSignal,
    secondary = VioletInk,
    onSecondary = Void,
    secondaryContainer = VioletSoft,
    onSecondaryContainer = VioletInk,
    tertiary = VioletSignal,
    onTertiary = InkPrimary,
    tertiaryContainer = VioletSoft,
    onTertiaryContainer = VioletInk,
    background = Void,
    onBackground = InkPrimary,
    surface = Surface1,
    onSurface = InkPrimary,
    surfaceVariant = Surface2,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLow = Surface1,
    surfaceContainer = Surface1,
    surfaceContainerHigh = Surface2,
    surfaceContainerHighest = Surface3,
    surfaceTint = AmberSignal,
    outline = LineDefault,
    outlineVariant = LineSubtle,
    error = Bad,
    onError = InkPrimary,
    errorContainer = BadSoft,
    onErrorContainer = Color(0xFFFECDD3),
    scrim = Void
)

/**
 * A short scale on two weights (400 / 500). Hierarchy comes from size and
 * colour, not from 700-weight headings; IBM Plex Sans replaces the system face.
 */
private fun typeScale(family: FontFamily): Typography = Typography(
    titleLarge = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp
    ),
    bodySmall = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp
    ),
    labelLarge = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.4.sp
    )
)

private val IptvType = typeScale(PlexSans)

/**
 * Arabic keeps the same sizes but the system family: IBM Plex Sans ships here
 * without Arabic glyphs, and the system face is what shapes the script cleanly.
 * Zero tracking everywhere — positive letter spacing pulls Arabic's joined
 * letters apart. Monospace is never applied to Arabic text.
 */
private fun TextStyle.flat(): TextStyle = copy(letterSpacing = 0.sp, fontFamily = FontFamily.Default)

private val IptvTypeArabic: Typography = with(typeScale(FontFamily.Default)) {
    Typography(
        displayLarge = displayLarge.flat(), displayMedium = displayMedium.flat(),
        displaySmall = displaySmall.flat(), headlineLarge = headlineLarge.flat(),
        headlineMedium = headlineMedium.flat(), headlineSmall = headlineSmall.flat(),
        titleLarge = titleLarge.flat(), titleMedium = titleMedium.flat(),
        titleSmall = titleSmall.flat(), bodyLarge = bodyLarge.flat(),
        bodyMedium = bodyMedium.flat(), bodySmall = bodySmall.flat(),
        labelLarge = labelLarge.flat(), labelMedium = labelMedium.flat(),
        labelSmall = labelSmall.flat()
    )
}

/** 8dp controls, 12dp cards, 16dp sheets — nested radii from the identity spec. */
private val IptvShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun IptvTheme(content: @Composable () -> Unit) {
    val language by L10n.tag.collectAsState()
    MaterialTheme(
        colorScheme = IptvColors,
        typography = if (L10n.isArabic(language)) IptvTypeArabic else IptvType,
        shapes = IptvShapes,
        content = content
    )
}
