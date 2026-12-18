package com.jeffrwatts.astroplanner.deepsky.model

/** A deep-sky photography target from the catalog. */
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
)

enum class ObjectType { GALAXY, NEBULA, CLUSTER, STAR, OTHER }
