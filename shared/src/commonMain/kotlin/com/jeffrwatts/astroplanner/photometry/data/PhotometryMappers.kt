package com.jeffrwatts.astroplanner.photometry.data

import com.jeffrwatts.astroplanner.astro.Ephemeris
import com.jeffrwatts.astroplanner.photometry.data.local.ComparisonStarEntity
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryTargetEntity
import com.jeffrwatts.astroplanner.photometry.data.local.VariableStarEntity
import com.jeffrwatts.astroplanner.photometry.data.local.PreparedComparisonStarEntity
import com.jeffrwatts.astroplanner.photometry.data.local.PreparedStarEntity
import com.jeffrwatts.astroplanner.photometry.data.network.NetworkStarFile
import com.jeffrwatts.astroplanner.photometry.data.network.NetworkBand
import com.jeffrwatts.astroplanner.photometry.data.network.NetworkPhotometryTarget
import com.jeffrwatts.astroplanner.photometry.data.network.NetworkVariable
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

/** Targets of a kind this app knows, in the file's order; others (from a later v1) are skipped. */
internal fun List<NetworkPhotometryTarget>.known() = filter { it.kind == KIND_VARIABLE || it.kind == KIND_STANDARD_FIELD }

internal fun NetworkPhotometryTarget.toEntity(position: Int) = PhotometryTargetEntity(
    targetId = id, displayName = name, kind = kind, raHours = raHours, decDegrees = decDegrees, frameArcmin = frameArcmin,
    auid = auid, vsxOid = vsxOid, variableType = variableType,
    magnitudeBright = magnitudeBright, magnitudeFaint = magnitudeFaint, magnitudeBand = magnitudeBand,
    periodDays = periodDays, periodUncertaintyDays = periodUncertaintyDays, epochHjd = epochHjd, epochKind = epochKind,
    chartId = chartId, position = position,
)

internal fun NetworkPhotometryTarget.comparisonStarEntities() = comparisonStars.mapIndexed { i, s ->
    ComparisonStarEntity(id, s.auid, s.raHours, s.decDegrees, s.label, json.encodeToString(bandsSerializer, s.bands), i)
}

internal fun PhotometryTargetEntity.toDomain(): PhotometryTarget {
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
        ephemeris = ephemeris, eventKind = eventKind.takeIf { ephemeris != null }, chartId = chartId,
    )
}

internal fun ComparisonStarEntity.toDomain() = ComparisonStar(
    auid = auid, rightAscensionHours = raHours, declinationDegrees = decDegrees, label = label,
    magnitudes = json.decodeFromString(bandsSerializer, bandsJson).map { BandMagnitude(it.band, it.mag, it.error) },
)

/** List stars of a kind this app can predict; others (from a later v1) are skipped. */
internal fun List<NetworkVariable>.predictable() = filter { (it.epochKind == "max" || it.epochKind == "min") && it.periodDays > 0 }

internal fun NetworkVariable.toEntity() = VariableStarEntity(
    starId = id, vsxOid = vsxOid, displayName = name, searchKey = variableSearchKey(name),
    raHours = raHours, decDegrees = decDegrees, variableType = variableType,
    magnitudeBright = magnitudeBright, magnitudeFaint = magnitudeFaint, magnitudeBand = magnitudeBand,
    periodDays = periodDays, periodUncertaintyDays = periodUncertaintyDays, epochHjd = epochHjd, epochKind = epochKind,
)

/**
 * A list star as a target. Until the backend prepares it (backend ADR 0008) it has no AAVSO chart, so no
 * comparison stars ([PhotometryTarget.chartId] empty) and no survey pictures (frame 0).
 */
internal fun VariableStarEntity.toDomain(prepared: PreparedStarEntity? = null) = PhotometryTarget(
    id = starId, name = displayName, kind = PhotometryKind.VARIABLE,
    rightAscensionHours = raHours, declinationDegrees = decDegrees, frameArcmin = 0,
    vsxOid = vsxOid, variableType = variableType,
    magnitudeBright = magnitudeBright, magnitudeFaint = magnitudeFaint, magnitudeBand = magnitudeBand,
    ephemeris = Ephemeris(epochHjd, periodDays, periodUncertaintyDays),
    eventKind = if (epochKind == "min") EventKind.MINIMUM else EventKind.MAXIMUM,
    auid = prepared?.auid,
    // Blank until the backend has prepared the star: no comparison stars yet.
    chartId = prepared?.chartId.orEmpty(),
)

internal fun NetworkStarFile.toEntity() = PreparedStarEntity(starId = star.id, chartId = star.chartId, auid = star.auid, fetchedAt = fetchedAt)

internal fun NetworkStarFile.comparisonEntities() = star.comparisonStars.mapIndexed { i, s ->
    PreparedComparisonStarEntity(star.id, s.auid, s.raHours, s.decDegrees, s.label, json.encodeToString(bandsSerializer, s.bands), i)
}

internal fun PreparedComparisonStarEntity.toDomain() = ComparisonStar(
    auid = auid, rightAscensionHours = raHours, declinationDegrees = decDegrees, label = label,
    magnitudes = json.decodeFromString(bandsSerializer, bandsJson).map { BandMagnitude(it.band, it.mag, it.error) },
)
