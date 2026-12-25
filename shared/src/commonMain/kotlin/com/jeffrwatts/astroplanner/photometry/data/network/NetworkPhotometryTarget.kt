package com.jeffrwatts.astroplanner.photometry.data.network

import kotlinx.serialization.Serializable

/** The published photometry targets, format version 1 (AstroPlannerBackend `specs/photometry-v1.md`). */
@Serializable
internal data class NetworkPhotometryFile(
    val version: Int,
    val objects: List<NetworkPhotometryTarget>,
)

/** One target; fields the app does not read are ignored. */
@Serializable
internal data class NetworkPhotometryTarget(
    val id: String,
    val name: String,
    /** `variable` or `standard_field`; others are skipped. */
    val kind: String,
    val raHours: Double,
    val decDegrees: Double,
    val frameArcmin: Int,
    val auid: String? = null,
    val vsxOid: Long? = null,
    val variableType: String? = null,
    val magnitudeBright: Double? = null,
    val magnitudeFaint: Double? = null,
    val magnitudeBand: String? = null,
    val periodDays: Double? = null,
    val periodUncertaintyDays: Double? = null,
    val epochHjd: Double? = null,
    /** `max` or `min`. */
    val epochKind: String? = null,
    val chartId: String,
    val comparisonStars: List<NetworkComparisonStar> = emptyList(),
)

@Serializable
internal data class NetworkComparisonStar(
    val auid: String,
    val raHours: Double,
    val decDegrees: Double,
    val label: String,
    val bands: List<NetworkBand> = emptyList(),
)

@Serializable
internal data class NetworkBand(val band: String, val mag: Double, val error: Double? = null)
