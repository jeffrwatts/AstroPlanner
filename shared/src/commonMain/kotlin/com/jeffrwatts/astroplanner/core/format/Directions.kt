package com.jeffrwatts.astroplanner.core.format

import kotlin.math.roundToInt

private val COMPASS = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")

/** The nearest of the 16 compass points for an azimuth of 0–360°: 100° → "E". */
fun compassPoint(azimuthDegrees: Double): String = COMPASS[(azimuthDegrees / 22.5).roundToInt() % 16]

/** Azimuth to the nearest degree, 0–359: 359.6° reads as 0°, not 360°. */
fun wholeAzimuth(azimuthDegrees: Double): Int = azimuthDegrees.roundToInt() % 360
