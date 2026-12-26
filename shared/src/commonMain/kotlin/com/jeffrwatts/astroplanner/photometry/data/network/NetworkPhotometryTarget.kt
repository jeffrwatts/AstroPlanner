package com.jeffrwatts.astroplanner.photometry.data.network

import kotlinx.serialization.Serializable

/** Everything that can be added, format version 1 (AstroPlannerBackend `specs/photometry-index-v1.md`). */
@Serializable
internal data class NetworkIndexFile(
    val version: Int,
    val vsxVersion: String,
    val targets: List<NetworkIndexEntry>,
)

/** One entry; fields the app does not read are ignored. */
@Serializable
internal data class NetworkIndexEntry(
    val id: String,
    /** `variable` or `standard_field`; others are skipped. */
    val kind: String,
    val name: String,
    val raHours: Double,
    val decDegrees: Double,
    val frameArcmin: Int,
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
)

/**
 * One target's own file (backend `specs/photometry-stars-v1.md`): a prepared variable star, or a
 * standard field. `star` holds the target for both.
 */
@Serializable
internal data class NetworkTargetFile(
    val version: Int,
    val fetchedAt: String,
    val star: NetworkTargetChart,
)

/** The part of a target's file the index doesn't have: its chart. */
@Serializable
internal data class NetworkTargetChart(
    val id: String,
    val chartId: String,
    val auid: String? = null,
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
