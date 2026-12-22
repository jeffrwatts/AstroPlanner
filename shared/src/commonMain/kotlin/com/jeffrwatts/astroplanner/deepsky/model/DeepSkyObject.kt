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
)

enum class ObjectType { GALAXY, NEBULA, CLUSTER, STAR, OTHER }
