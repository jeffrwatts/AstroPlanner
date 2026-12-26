package com.jeffrwatts.astroplanner.photometry.data

import com.jeffrwatts.astroplanner.astro.Ephemeris
import com.jeffrwatts.astroplanner.photometry.data.local.ComparisonStarEntity
import com.jeffrwatts.astroplanner.photometry.data.local.IndexEntryWithDetails
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryIndexEntity
import com.jeffrwatts.astroplanner.photometry.data.local.TargetDetailsEntity
import com.jeffrwatts.astroplanner.photometry.data.network.NetworkBand
import com.jeffrwatts.astroplanner.photometry.data.network.NetworkIndexEntry
import com.jeffrwatts.astroplanner.photometry.data.network.NetworkTargetFile
import com.jeffrwatts.astroplanner.photometry.model.BandMagnitude
import com.jeffrwatts.astroplanner.photometry.model.ComparisonStar
import com.jeffrwatts.astroplanner.photometry.model.EventKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import com.jeffrwatts.astroplanner.photometry.model.variableSearchKey
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true }
private val bandsSerializer = ListSerializer(NetworkBand.serializer())

internal const val KIND_VARIABLE = "variable"
internal const val KIND_STANDARD_FIELD = "standard_field"

internal fun PhotometryKind.code() = when (this) {
    PhotometryKind.VARIABLE -> KIND_VARIABLE
    PhotometryKind.STANDARD_FIELD -> KIND_STANDARD_FIELD
}

/**
 * Entries this app can use: standard fields, and variables with an ephemeris it can predict.
 * Others (a kind from a later v1) are skipped.
 */
internal fun List<NetworkIndexEntry>.usable() = filter { e ->
    when (e.kind) {
        KIND_STANDARD_FIELD -> true
        KIND_VARIABLE -> (e.epochKind == "max" || e.epochKind == "min") && (e.periodDays ?: 0.0) > 0 && e.epochHjd != null
        else -> false
    }
}

internal fun NetworkIndexEntry.toEntity() = PhotometryIndexEntity(
    targetId = id, kind = kind, displayName = name, searchKey = variableSearchKey(name),
    raHours = raHours, decDegrees = decDegrees, frameArcmin = frameArcmin,
    vsxOid = vsxOid, variableType = variableType,
    magnitudeBright = magnitudeBright, magnitudeFaint = magnitudeFaint, magnitudeBand = magnitudeBand,
    periodDays = periodDays, periodUncertaintyDays = periodUncertaintyDays, epochHjd = epochHjd, epochKind = epochKind,
)

internal fun NetworkTargetFile.toDetails() = TargetDetailsEntity(targetId = star.id, chartId = star.chartId, auid = star.auid, fetchedAt = fetchedAt)

internal fun NetworkTargetFile.comparisonEntities() = star.comparisonStars.mapIndexed { i, s ->
    ComparisonStarEntity(star.id, s.auid, s.raHours, s.decDegrees, s.label, json.encodeToString(bandsSerializer, s.bands), i)
}

internal fun IndexEntryWithDetails.toDomain() = entry.toDomain(chartId, auid)

/**
 * An index entry as a target. Until its own file is fetched it has no chart: [PhotometryTarget.chartId]
 * is blank and it has no comparison stars.
 */
internal fun PhotometryIndexEntity.toDomain(chartId: String? = null, auid: String? = null): PhotometryTarget {
    val eventKind = when (epochKind) {
        "max" -> EventKind.MAXIMUM
        "min" -> EventKind.MINIMUM
        else -> null
    }
    val period = periodDays?.takeIf { it > 0 }
    val ephemeris = if (period != null && epochHjd != null && eventKind != null) Ephemeris(epochHjd, period, periodUncertaintyDays ?: 0.0) else null
    return PhotometryTarget(
        id = targetId, name = displayName,
        kind = if (kind == KIND_STANDARD_FIELD) PhotometryKind.STANDARD_FIELD else PhotometryKind.VARIABLE,
        rightAscensionHours = raHours, declinationDegrees = decDegrees, frameArcmin = frameArcmin,
        auid = auid, vsxOid = vsxOid, variableType = variableType,
        magnitudeBright = magnitudeBright, magnitudeFaint = magnitudeFaint, magnitudeBand = magnitudeBand,
        ephemeris = ephemeris, eventKind = eventKind.takeIf { ephemeris != null }, chartId = chartId.orEmpty(),
    )
}

internal fun ComparisonStarEntity.toDomain() = ComparisonStar(
    auid = auid, rightAscensionHours = raHours, declinationDegrees = decDegrees, label = label,
    magnitudes = json.decodeFromString(bandsSerializer, bandsJson).map { BandMagnitude(it.band, it.mag, it.error) },
)
