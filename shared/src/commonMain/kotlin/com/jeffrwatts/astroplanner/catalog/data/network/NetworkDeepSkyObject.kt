package com.jeffrwatts.astroplanner.catalog.data.network

import kotlinx.serialization.Serializable

/** One entry of the `dso.json` feed, exactly as published (see AstroPlannerData's dso_json_spec). */
@Serializable
internal data class NetworkDeepSkyObject(
    val objectId: String,
    val displayName: String,
    /** Decimal hours, [0, 24). */
    val ra: Double,
    /** Decimal degrees, [-90, 90]. */
    val dec: Double,
    val type: String,
    val subType: String,
    val constellation: String? = null,
)
