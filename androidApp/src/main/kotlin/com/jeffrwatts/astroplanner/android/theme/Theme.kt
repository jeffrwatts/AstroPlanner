package com.jeffrwatts.astroplanner.android.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Dark, high-contrast palette: the app is used outdoors at night. Text is near-white on black
 * rather than mid-grey, for legibility.
 */
private val NightColors = darkColorScheme(
    primary = Color(0xFF9CC9FF),
    onPrimary = Color(0xFF00213F),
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
    val MoonTrack = Color(0xFF90B8E0)
}

/**
 * Material's scale with the small styles raised (body and labels 16 sp instead of 14) and the
 * titles kept at Material's sizes: readable at arm's length without costing too many rows.
 */
private val ReadableTypography = Typography().run {
    copy(
        headlineSmall = headlineSmall.copy(fontSize = 24.sp, lineHeight = 32.sp),
        titleLarge = titleLarge.copy(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
        bodyLarge = bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp),
        bodyMedium = bodyMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
        labelLarge = labelLarge.copy(fontSize = 16.sp, lineHeight = 20.sp),
    )
}

@Composable
fun AstroPlannerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = NightColors, typography = ReadableTypography, content = content)
}
