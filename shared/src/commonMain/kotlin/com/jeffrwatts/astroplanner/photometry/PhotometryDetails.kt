package com.jeffrwatts.astroplanner.photometry

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.astro.Sky
import com.jeffrwatts.astroplanner.astro.SkyTarget
import com.jeffrwatts.astroplanner.astro.VariableStars
import com.jeffrwatts.astroplanner.core.format.formatDecimal
import com.jeffrwatts.astroplanner.photometry.model.ComparisonStar
import com.jeffrwatts.astroplanner.photometry.model.EventKind
import com.jeffrwatts.astroplanner.photometry.model.PendingState
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Instant

/** What the details screen adds for a photometry target (ADR 0031). */
data class PhotometryDetails(
    val kind: PhotometryKind,
    /** The AAVSO chart the comparison stars come from, reported with each measurement; null until prepared. */
    val chartId: String?,
    /** "1 h 42.6 min (0.0712805 d)"; null without an ephemeris. */
    val periodText: String? = null,
    /** "10.62–10.71 V"; null when VSX gives none. */
    val rangeText: String? = null,
    /** What [events] are: maxima for pulsating stars, minima for eclipsing binaries. */
    val eventKind: EventKind? = null,
    /** The predicted maxima or minima during the night charted, in time order. */
    val events: List<NightEvent> = emptyList(),
    /** The chart's comparison stars, or a field's standards. */
    val starCount: Int = 0,
    /** The bands those stars are measured in, U B V R I first. */
    val bands: List<String> = emptyList(),
    /** Why its file, with the chart and comparison stars, isn't here yet (ADR 0033); null once it is. */
    val pending: PendingState? = null,
    /** A variable whose AAVSO chart lists no comparison stars: there is no sequence for it yet. */
    val noComparisons: Boolean = false,
) {
    /** The widest uncertainty among the night's [events], for the chart's legend; null with none. */
    val uncertaintyText: String? get() = events.maxByOrNull { it.uncertainty }?.uncertaintyText
}

/** A predicted maximum or minimum, its timing uncertainty, and the star's altitude then. */
data class NightEvent(val time: Instant, val uncertainty: Duration, val altitudeDegrees: Double) {
    /** "±5 min", rounded up to whole minutes so it never claims more than the ephemeris gives. */
    val uncertaintyText: String get() = "±${ceil(uncertainty.inWholeSeconds / 60.0).toInt().coerceAtLeast(1)} min"
}

/**
 * The target's details for the night charted from [start] to [end]: its predicted events with
 * their altitude at [location] (none without a location), and the stars it is measured against.
 */
fun PhotometryTarget.details(
    stars: List<ComparisonStar>,
    start: Instant?,
    end: Instant?,
    location: GeoLocation?,
    pending: PendingState? = PendingState.DOWNLOADING,
): PhotometryDetails {
    val events = if (ephemeris != null && start != null && end != null && location != null) {
        val sky = SkyTarget.Fixed(rightAscensionHours, declinationDegrees)
        VariableStars.eventsBetween(ephemeris, rightAscensionHours, declinationDegrees, start, end).map {
            NightEvent(it.time, it.uncertainty, Sky.position(sky, it.time, location).altitudeDegrees)
        }
    } else {
        emptyList()
    }
    return PhotometryDetails(
        kind = kind,
        chartId = chartId.ifBlank { null },
        periodText = ephemeris?.periodDays?.let(::formatPeriod),
        rangeText = rangeText(),
        eventKind = eventKind,
        events = events,
        starCount = stars.size,
        bands = bandsOf(stars),
        pending = pending.takeIf { chartId.isBlank() },
        noComparisons = kind == PhotometryKind.VARIABLE && chartId.isNotBlank() && stars.isEmpty(),
    )
}

// VSP names the Cousins bands Rc and Ic.
private val BAND_ORDER = listOf("U", "B", "V", "R", "Rc", "I", "Ic")

internal fun bandsOf(stars: List<ComparisonStar>): List<String> =
    stars.flatMap { s -> s.magnitudes.map { it.band } }.distinct()
        .sortedWith(compareBy({ BAND_ORDER.indexOf(it).let { i -> if (i < 0) BAND_ORDER.size else i } }, { it }))

/** Under a day in hours and minutes, else in days, with the published value after it. */
internal fun formatPeriod(days: Double): String {
    val minutes = days * 24 * 60
    val readable = when {
        minutes < 60 -> "${formatDecimal(minutes, 1)} min"
        days < 1 -> {
            val tenths = (minutes * 10).roundToInt()
            "${tenths / 600} h ${formatDecimal((tenths % 600) / 10.0, 1)} min"
        }
        else -> return "${days} d"
    }
    return "$readable (${days} d)"
}

private fun PhotometryTarget.rangeText(): String? = magnitudeBright?.let { rangeText(it, magnitudeFaint, magnitudeBand) }

/** "10.62–10.71 V". */
internal fun rangeText(bright: Double, faint: Double?, band: String?): String {
    val suffix = band?.let { " $it" }.orEmpty()
    return if (faint == null) "${formatDecimal(bright, 2)}$suffix" else "${formatDecimal(bright, 2)}–${formatDecimal(faint, 2)}$suffix"
}
