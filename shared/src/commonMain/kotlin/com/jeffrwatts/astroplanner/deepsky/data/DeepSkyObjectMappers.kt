package com.jeffrwatts.astroplanner.deepsky.data

import com.jeffrwatts.astroplanner.deepsky.data.local.CustomObjectEntity
import com.jeffrwatts.astroplanner.deepsky.data.local.DeepSkyObjectEntity
import com.jeffrwatts.astroplanner.deepsky.data.network.NetworkDeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.IauConstellations
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType

internal fun NetworkDeepSkyObject.toEntity() = DeepSkyObjectEntity(
    objectId = objectId,
    displayName = displayName,
    raHours = ra,
    decDegrees = dec,
    type = type,
    subType = subType,
    constellation = constellation,
)

internal fun DeepSkyObjectEntity.toDomain() = DeepSkyObject(
    id = objectId,
    name = displayName,
    rightAscensionHours = raHours,
    declinationDegrees = decDegrees,
    type = objectTypeOf(type),
    subType = subType,
    constellation = constellation,
    constellationAbbreviation = constellation?.let { IauConstellations.abbreviation(it) },
)

internal fun CustomObjectEntity.toDomain() = DeepSkyObject(
    id = objectId,
    name = displayName,
    rightAscensionHours = raHours,
    declinationDegrees = decDegrees,
    type = objectTypeOf(type),
    subType = subType,
    constellation = constellation,
    constellationAbbreviation = constellation?.let { IauConstellations.abbreviation(it) },
    isCustom = true,
    designation = designation,
)

/** Unknown categories map to [ObjectType.OTHER] so a new feed value never breaks installed apps. */
internal fun objectTypeOf(feedType: String): ObjectType = when (feedType.lowercase()) {
    "galaxy" -> ObjectType.GALAXY
    "nebula" -> ObjectType.NEBULA
    "cluster" -> ObjectType.CLUSTER
    "star" -> ObjectType.STAR
    else -> ObjectType.OTHER
}
