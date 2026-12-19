package com.jeffrwatts.astroplanner.android.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.skytonight.MoonSummary
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlin.time.Instant

// Text shared by the observing screens. Times are shown in the site's zone, not the phone's.

/** "Moon 67% waxing · ↑ 21:16 · ↓ 04:02", or up/down all night. */
@Composable
internal fun moonText(moon: MoonSummary, zone: ZoneId): String {
    val phase = stringResource(
        R.string.sky_moon,
        (moon.phase.illuminatedFraction * 100).roundToInt(),
        stringResource(if (moon.phase.isWaxing) R.string.sky_moon_waxing else R.string.sky_moon_waning),
    )
    val events = listOfNotNull(
        moon.riseDuringNight?.let { "↑ ${it.at(zone).format(CLOCK)}" },
        moon.setDuringNight?.let { "↓ ${it.at(zone).format(CLOCK)}" },
    ).ifEmpty { listOf(stringResource(if (moon.upAtDusk) R.string.sky_moon_up_all_night else R.string.sky_moon_down_all_night)) }
    return (listOf(phase) + events).joinToString(" · ")
}

internal fun Instant.at(zone: ZoneId): ZonedDateTime =
    java.time.Instant.ofEpochMilli(toEpochMilliseconds()).atZone(zone)

internal val DATE = DateTimeFormatter.ofPattern("EEE, MMM d")

/** "8:18 PM"; with the weekday, "Sat 2:09 AM"; the zone's abbreviation, "HST". */
internal val CLOCK = DateTimeFormatter.ofPattern("h:mm a")
internal val DAY_CLOCK = DateTimeFormatter.ofPattern("EEE h:mm a")
internal val ZONE = DateTimeFormatter.ofPattern("zzz")

/** Whole hours for chart labels, e.g. "8 PM". */
internal val HOUR = DateTimeFormatter.ofPattern("h a")

private val COMPASS = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")

internal fun compassPoint(azimuthDegrees: Double): String = COMPASS[((azimuthDegrees / 22.5).roundToInt()) % 16]

/** Azimuth to the nearest degree, 0–359: 359.6° reads as 0°, not 360°. */
internal fun wholeAzimuth(azimuthDegrees: Double): Int = azimuthDegrees.roundToInt() % 360
