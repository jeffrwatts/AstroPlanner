package com.jeffrwatts.astroplanner.deepsky.data.network

import kotlinx.serialization.Serializable

/** The published catalog, format version 2 (AstroPlannerBackend `specs/catalog-v2.md`). */
@Serializable
internal data class NetworkCatalog(
    val version: Int,
    val objects: List<NetworkDeepSkyObject>,
)

/** One object of the catalog, with the fields the app reads today; others are ignored. */
@Serializable
internal data class NetworkDeepSkyObject(
    val id: String,
    val name: String,
    /** Decimal hours, [0, 24). */
    val raHours: Double,
    /** Decimal degrees, [-90, 90]. */
    val decDegrees: Double,
    val type: String,
    val subType: String,
)
