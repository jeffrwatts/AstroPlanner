package com.jeffrwatts.astroplanner.lookup.model

import com.jeffrwatts.astroplanner.deepsky.model.ObjectType

/** An object the lookup service found by name. Position is J2000. */
data class FoundObject(
    /** The source's main identifier, e.g. "UGC 1810". */
    val designation: String,
    /** Other names the source knows, e.g. "Arp 273". */
    val otherNames: List<String>,
    val rightAscensionHours: Double,
    val declinationDegrees: Double,
    val type: ObjectType,
    val subType: String,
    /** Computed on the phone from the position; null only if the position is invalid. */
    val constellation: String?,
    /** Which source answered: "catalog", "openngc", "simbad" or "ned" ("sesame" on older answers). */
    val source: String,
    /** Set when the object is already in the app's catalog: its catalog id. */
    val catalogId: String?,
    /**
     * The square field of its survey thumbnail and hero, in arcminutes, by the catalog's rule. The
     * lookup asked for those pictures (backend ADR 0006), so a saved object shows them once made.
     */
    val frameArcmin: Int? = null,
)

/** The outcome of looking up a name, with every failure the UI explains differently. */
sealed interface LookupResult {
    data class Found(val obj: FoundObject) : LookupResult

    /** Every source answered, and none knows the name. */
    data object NotFound : LookupResult

    /** The name has characters no object name uses, or is too long. */
    data object InvalidName : LookupResult

    /** Too many lookups from this phone or network; try again later. */
    data object TooManyLookups : LookupResult

    /** The phone couldn't reach the service. */
    data object Offline : LookupResult

    /** The service or its sources couldn't answer right now, or the reply took too long. */
    data object Unavailable : LookupResult
}
