package com.jeffrwatts.astroplanner.lookup.data.network

import kotlinx.serialization.Serializable

/**
 * The lookup service's reply to `GET /v1/objects/resolve`, as specified in
 * AstroPlannerBackend's `specs/openapi.yaml`. Positions are J2000 degrees.
 */
@Serializable
internal data class NetworkResolveResponse(
    val status: String,
    val obj: NetworkResolvedObject? = null,
    val cached: Boolean = false,
    val message: String? = null,
)

@Serializable
internal data class NetworkResolvedObject(
    val mainId: String,
    val names: List<String> = emptyList(),
    val raDegrees: Double,
    val decDegrees: Double,
    val type: String,
    val subType: String,
    val sourceType: String? = null,
    val source: String,
    val catalogId: String? = null,
    /** The square field of its thumbnail and hero (backend ADR 0006); absent from services before it. */
    val frameArcmin: Int? = null,
)
