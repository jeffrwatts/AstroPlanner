package com.jeffrwatts.astroplanner.core.format

import com.jeffrwatts.astroplanner.astro.FieldOfView
import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.deepsky.model.AngularSize
import kotlin.math.abs
import kotlin.math.roundToLong

// Number text shared by the Android and iOS screens, so both show the same digits. Common Kotlin
// has no String.format; these round half up and always use "." as the decimal point.

/** [value] with [places] decimals: 1.234 → "1.23"; [showPlus] gives "+1.2" (and "+0.0"). */
fun formatDecimal(value: Double, places: Int, showPlus: Boolean = false): String {
    require(places in 0..9) { "places must be 0–9" }
    if (!value.isFinite()) return value.toString()
    var scale = 1L
    repeat(places) { scale *= 10 }
    val scaled = (abs(value) * scale).roundToLong()
    val whole = scaled / scale
    val digits = if (places == 0) "$whole" else "$whole.${(scaled % scale).toString().padStart(places, '0')}"
    val sign = when {
        value < 0 && scaled != 0L -> "-"
        showPlus -> "+"
        else -> ""
    }
    return sign + digits
}

/** A multiplier such as a focal reducer's, without trailing zeros: 0.63 → "0.63", 2.0 → "2". */
fun formatFactor(value: Double): String = formatDecimal(value, 2).trimEnd('0').trimEnd('.')

/** "19.7610°, -155.4558°": about 10 m of precision, enough to tell sites apart. */
fun formatCoordinates(location: GeoLocation): String =
    "${formatDecimal(location.latitudeDegrees, 4)}°, ${formatDecimal(location.longitudeDegrees, 4)}°"

/** "30 m" below a kilometre, else "2 km". */
fun formatDistance(meters: Double): String =
    if (meters < 1_000) "${formatDecimal(meters, 0)} m" else "${formatDecimal(meters / 1_000, 0)} km"

/**
 * "0.86° × 0.58°": always degrees, so setups compare at a glance (arcminutes, "52′", were easy to
 * misread as 0.52°).
 */
fun formatFieldSize(fov: FieldOfView): String =
    "${formatDecimal(fov.widthDegrees, 2)}° × ${formatDecimal(fov.heightDegrees, 2)}°"

/** Image scale in arcseconds per pixel, "0.75"; the screens add the unit. */
fun formatPixelScale(fov: FieldOfView): String = formatDecimal(fov.arcsecondsPerPixel, 2)

/**
 * An object's angular size: degrees from 1° up, "1.33° × 1.00°", like [formatFieldSize] so it
 * compares with a field at a glance; arcminutes below, "20′ × 17′" or "0.8′", where degrees would
 * round small objects to nothing. One unit for both axes, chosen by the major axis.
 */
fun formatAngularSize(size: AngularSize): String {
    val axes = listOfNotNull(size.majorArcmin, size.minorArcmin)
    return if (size.majorArcmin >= 60) {
        axes.joinToString(" × ") { "${formatDecimal(it / 60, 2)}°" }
    } else {
        axes.joinToString(" × ") { "${formatDecimal(it, if (size.majorArcmin < 10) 1 else 0)}′" }
    }
}
