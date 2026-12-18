package com.jeffrwatts.astroplanner.core.format

import kotlin.math.abs
import kotlin.math.roundToLong

/** Right ascension as "20h 22m 13s", rounded to the nearest second. */
fun formatRightAscension(hours: Double): String {
    val totalSeconds = (((hours % 24.0) + 24.0) % 24.0 * 3600.0).roundToLong() % (24 * 3600)
    return "${totalSeconds / 3600}h ${pad(totalSeconds / 60 % 60)}m ${pad(totalSeconds % 60)}s"
}

/** Declination as "+40° 15′ 24″" or "−5° 23′ 28″", rounded to the nearest arcsecond. */
fun formatDeclination(degrees: Double): String {
    val totalSeconds = (abs(degrees) * 3600.0).roundToLong()
    val sign = if (degrees < 0 && totalSeconds > 0) "−" else "+"
    return "$sign${totalSeconds / 3600}° ${pad(totalSeconds / 60 % 60)}′ ${pad(totalSeconds % 60)}″"
}

private fun pad(value: Long) = value.toString().padStart(2, '0')
