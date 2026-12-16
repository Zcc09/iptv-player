package com.zcc09.iptvplayer.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zcc09.iptvplayer.R
import com.zcc09.iptvplayer.core.L10n
import com.zcc09.iptvplayer.core.ThemePrefs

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
 *  - ONE accent. No violet / second hue: the viewer may pick another accent hue in
 *    Settings -> Appearance, which replaces amber everywhere; surfaces stay derived.
 *  - IBM Plex Sans for copy, IBM Plex Mono (tabular) for every live figure.
 *  - Sentence case only; 8dp control radius, 12dp card radius.
 *  - Viewer-tunable: background + accent (ThemePrefs). Everything else is derived
 *    or fixed, so customisation cannot break contrast or introduce a second accent.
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

/** Blend two colours: t=0 is [a], t=1 is [b]. Used to derive surface steps. */
private fun blend(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = 1f
)

/**
 * One accent, chosen by the viewer (Amber-OLED's #FF7309 by default). Everything
 * else is either fixed identity ink/hairlines or derived from the canvas and the
 * accent — there is no second accent to compete with it.
 *
 *  primary          the accent as text/icons/focus/tracks on the canvas
 *  primaryContainer the same accent darkened for a filled surface under white ink
 *  onPrimary        black — a Filled Button is accent behind black text
 *  secondaryContainer accent at 18% over the canvas + accent ink: the selected chip
 *  tertiary          the accent again (no second hue in the default identity)
 *  surfaces          canvas, then two steps lifted toward the ice-periwinkle ink
 */
private fun schemeFor(style: ThemePrefs.Style): ColorScheme {
    val accent = style.accent?.let { Color(it) } ?: AmberSignal
    val canvas = style.bg?.let { Color(it) } ?: Void
    val customBg = style.bg != null
    val s1 = if (customBg) blend(canvas, InkSecondary, 0.055f) else Surface1
    val s2 = if (customBg) blend(canvas, InkSecondary, 0.10f) else Surface2
    val s3 = if (customBg) blend(canvas, InkSecondary, 0.16f) else Surface3
    val soft = blend(canvas, accent, 0.18f)
    val fill = if (style.accent != null) {
        Color(accent.red * 0.72f, accent.green * 0.72f, accent.blue * 0.72f)
    } else {
        AmberFill
    }
    return darkColorScheme(
        primary = accent,
        onPrimary = Void,
        primaryContainer = fill,
        onPrimaryContainer = InkPrimary,
        inversePrimary = accent,
        secondary = accent,
        onSecondary = Void,
        secondaryContainer = soft,
        onSecondaryContainer = accent,
        tertiary = accent,
        onTertiary = Void,
        tertiaryContainer = soft,
        onTertiaryContainer = accent,
        background = canvas,
        onBackground = InkPrimary,
        surface = s1,
        onSurface = InkPrimary,
        surfaceVariant = s2,
        onSurfaceVariant = InkSecondary,
        surfaceContainerLow = s1,
        surfaceContainer = s1,
        surfaceContainerHigh = s2,
        surfaceContainerHighest = s3,
        surfaceTint = accent,
        outline = LineDefault,
        outlineVariant = LineSubtle,
        error = Bad,
        onError = InkPrimary,
        errorContainer = BadSoft,
        onErrorContainer = Color(0xFFFECDD3),
        scrim = Void
    )
}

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
    val style by ThemePrefs.style.collectAsState()
    val colors = remember(style) { schemeFor(style) }
    MaterialTheme(
        colorScheme = colors,
        typography = if (L10n.isArabic(language)) IptvTypeArabic else IptvType,
        shapes = IptvShapes,
        content = content
    )
}
