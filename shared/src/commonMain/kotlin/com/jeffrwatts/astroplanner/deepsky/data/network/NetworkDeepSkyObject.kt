package com.jeffrwatts.astroplanner.deepsky.data.network

import kotlinx.serialization.Serializable

/** The published catalog, format version 2 (AstroPlannerBackend `specs/catalog-v2.md`). */
@Serializable
internal data class NetworkCatalog(
    val version: Int,
    val objects: List<NetworkDeepSkyObject>,
)

/** One object of the catalog; fields the app does not read are ignored. */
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
    val designations: List<String> = emptyList(),
    val aliases: List<String> = emptyList(),
    val catalogs: List<String> = emptyList(),
    val sizeArcmin: NetworkSize? = null,
    /** Added within v2; absent from catalogs published before it. */
    val frameArcmin: Int? = null,
)

/** Angular size in arcminutes; `minor` is absent for round objects. */
@Serializable
internal data class NetworkSize(val major: Double, val minor: Double? = null)
