package com.jeffrwatts.astroplanner.deepsky.model

/** A deep-sky photography target: from the catalog, or one the user looked up and saved. */
data class DeepSkyObject(
    /** Stable lowercase identifier, e.g. `ngc869`. */
    val id: String,
    val name: String,
    val rightAscensionHours: Double,
    val declinationDegrees: Double,
    val type: ObjectType,
    /** Finer classification, e.g. "Emission Nebula". */
    val subType: String,
    /** IAU constellation name, or null when the catalog could not resolve one. */
    val constellation: String?,
    /** IAU three-letter abbreviation of [constellation], e.g. "Ori". */
    val constellationAbbreviation: String? = null,
    /** True for an object the user saved from a lookup; false for catalog objects. */
    val isCustom: Boolean = false,
    /** For saved objects, the name the lookup source uses, e.g. "UGC 1810". Null for catalog objects. */
    val designation: String? = null,
    /** Catalog designations, best first (`M 42`, `NGC 1976`). Empty for saved objects. */
    val designations: List<String> = emptyList(),
    /** Other common names, besides [name]. */
    val aliases: List<String> = emptyList(),
    /** Catalogs it is listed in: `messier`, `caldwell`, `sharpless`, … */
    val catalogs: List<String> = emptyList(),
    /** Angular size in arcminutes, where the catalog has one. */
    val size: AngularSize? = null,
    /** The field of its thumbnail and hero image, in whole arcminutes; null for saved objects. */
    val frameArcmin: Int? = null,
)

/** Major axis, and minor axis when known, in arcminutes. */
data class AngularSize(val majorArcmin: Double, val minorArcmin: Double? = null)

/**
 * What an object is. The catalog's types come first; [VARIABLE_STAR] and [STANDARD_FIELD] are the
 * photometry targets (ADR 0031), which have no catalog feed value.
 */
enum class ObjectType {
    GALAXY, NEBULA, CLUSTER, STAR, OTHER, VARIABLE_STAR, STANDARD_FIELD;

    /** A photometry target: timed or calibrated against, not framed. */
    val isPhotometry: Boolean get() = this == VARIABLE_STAR || this == STANDARD_FIELD
}
