package com.jeffrwatts.astroplanner.photometry.model

import com.jeffrwatts.astroplanner.astro.Ephemeris
import com.jeffrwatts.astroplanner.core.format.formatDecimal
import com.jeffrwatts.astroplanner.photometry.formatPeriod
import com.jeffrwatts.astroplanner.photometry.rangeText

enum class PhotometryKind {
    /** A variable star to time. */
    VARIABLE,

    /** A field of Landolt standards, for transformation coefficients. */
    STANDARD_FIELD,
}

/** What a variable's ephemeris predicts: maxima for pulsating stars, minima for eclipsing binaries. */
enum class EventKind { MAXIMUM, MINIMUM }

/** A Photometry tab target (AstroPlannerBackend `specs/photometry-v1.md`). */
data class PhotometryTarget(
    /** Stable lowercase id, never one the catalog uses (`mpuma`, `sa98`). */
    val id: String,
    val name: String,
    val kind: PhotometryKind,
    /** J2000; a field's centre for standard fields. */
    val rightAscensionHours: Double,
    val declinationDegrees: Double,
    /** The field of its thumbnail and hero image, in arcminutes. */
    val frameArcmin: Int,
    /** AAVSO Unique Identifier; variables only. */
    val auid: String? = null,
    /** VSX's object id; variables only. */
    val vsxOid: Long? = null,
    /** VSX's variability type (`DSCT`); variables only. */
    val variableType: String? = null,
    val magnitudeBright: Double? = null,
    val magnitudeFaint: Double? = null,
    val magnitudeBand: String? = null,
    /** Maxima or minima at the epoch plus whole periods, for variables that have one. */
    val ephemeris: Ephemeris? = null,
    val eventKind: EventKind? = null,
    /** The AAVSO chart the comparison stars come from, reported with each measurement. */
    val chartId: String,
)

/** A comparison or standard star from the target's AAVSO chart. */
data class ComparisonStar(
    val auid: String,
    val rightAscensionHours: Double,
    val declinationDegrees: Double,
    /** The chart label, V × 10 rounded (`"89"` is 8.9). */
    val label: String,
    /** Each band VSP lists, brightest first by V across the chart. */
    val magnitudes: List<BandMagnitude>,
) {
    val v: Double? get() = magnitudes.firstOrNull { it.band == "V" }?.magnitude
}

data class BandMagnitude(val band: String, val magnitude: Double, val error: Double? = null)

/** An entry of the index as a search or browse result (ADR 0032): a variable star or a standard field. */
data class TargetMatch(
    /** The id to open it by: `vsx<oid>` for a variable, the field's id (`sa95`) for a standard field. */
    val id: String,
    val name: String,
    val kind: PhotometryKind,
    /** "High-amplitude δ Scuti variable", "Landolt standard field". */
    val typeLabel: String,
    /** "9.95–10.62 V · 1 h 45.0 min" for a variable; "60′ field · Orion" for a standard field. */
    val summary: String,
    /** Already in the Photometry tab. */
    val inPhotometry: Boolean,
)

/** "9.95–10.62 V · 1 h 45.0 min" or "… · 12.40 d": what a variable's result row shows under the name. */
internal fun variableSummary(magnitudeBright: Double?, magnitudeFaint: Double?, magnitudeBand: String?, periodDays: Double?): String {
    val period = periodDays?.let { if (it < 1) formatPeriod(it).substringBefore(" (") else "${formatDecimal(it, 2)} d" }
    val range = magnitudeBright?.let { rangeText(it, magnitudeFaint, magnitudeBand) }
    return listOfNotNull(range, period).joinToString(" · ")
}

/**
 * A star name normalised for matching: lower case, letters and digits only, and a variable's
 * zero-padded number unpadded, so "V703 Sco", "V0703 Sco" and "v0703sco" all read `v703sco`.
 */
fun variableSearchKey(name: String): String {
    val plain = name.lowercase().filter { it.isLetterOrDigit() }
    return VARIABLE_NUMBER_PADDING.replace(plain, "v")
}

private val VARIABLE_NUMBER_PADDING = Regex("^v0+(?=\\d)")
