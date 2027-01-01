package com.jeffrwatts.astroplanner.android.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

/**
 * Dark, high-contrast palette: the app is used outdoors at night. Text is near-white on black
 * rather than mid-grey, for legibility.
 */
private val NightColors = darkColorScheme(
    primary = Color(0xFF9CC9FF),
    onPrimary = Color(0xFF00213F),
    // The rest of the blue family, so no element falls back to Material's default purple.
    primaryContainer = Color(0xFF00497D),
    onPrimaryContainer = Color(0xFFD1E4FF),
    secondary = Color(0xFFBBC7DB),
    onSecondary = Color(0xFF253140),
    secondaryContainer = Color(0xFF2A3A4E),
    onSecondaryContainer = Color(0xFFD7E3F7),
    surfaceVariant = Color(0xFF42474E),
    surfaceContainerLowest = Color(0xFF0B0D10),
    surfaceContainerLow = Color(0xFF16191D),
    surfaceContainer = Color(0xFF1B1E22),
    surfaceContainerHigh = Color(0xFF24282D),
    surfaceContainerHighest = Color(0xFF2E3238),
    outline = Color(0xFF8C9199),
    background = Color.Black,
    onBackground = Color(0xFFF2F2F2),
    surface = Color.Black,
    onSurface = Color(0xFFF2F2F2),
    onSurfaceVariant = Color(0xFFD0D0D0),
    outlineVariant = Color(0xFF3A3A3A),
    error = Color(0xFFFFB4AB),
)

/** Rising and setting markers: distinct from each other and readable on black. */
object SkyColors {
    val Rising = Color(0xFF5FD47A)
    val Setting = Color(0xFFFFA040)

    /** Altitude chart: the object in warm orange, the Moon in cool blue. */
    val ObjectTrack = Color(0xFFFFA040)
    /** A variable star's predicted maximum or minimum, in the light-curve blue of its picture. */
    val PredictedEvent = Color(0xFF7FD4FF)
    /** Altitude chart: the light shade over the time outside astronomical night. */
    val Twilight = Color.White.copy(alpha = 0.10f)
    val MoonTrack = Color(0xFF90B8E0)
}

/**
 * Material's standard type scale. Readability comes from following the phone's font-size
 * setting (all sizes are in sp), not from enlarged built-in sizes; layouts are checked at 130%
 * and 200%. Titles are semibold for contrast at night.
 */
private val ReadableTypography = Typography().run {
    copy(titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold))
}

@Composable
fun AstroPlannerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = NightColors, typography = ReadableTypography, content = content)
}
