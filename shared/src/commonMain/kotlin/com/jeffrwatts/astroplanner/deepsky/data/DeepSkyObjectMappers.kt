package com.jeffrwatts.astroplanner.deepsky.data

import com.jeffrwatts.astroplanner.astro.Constellations
import com.jeffrwatts.astroplanner.deepsky.data.local.CustomObjectEntity
import com.jeffrwatts.astroplanner.deepsky.data.local.DeepSkyObjectEntity
import com.jeffrwatts.astroplanner.deepsky.data.local.joinLines
import com.jeffrwatts.astroplanner.deepsky.data.local.splitLines
import com.jeffrwatts.astroplanner.deepsky.data.network.NetworkDeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.AngularSize
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.IauConstellations
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType

/**
 * The catalog has no constellation; it comes from the position, by the IAU boundaries. The name is
 * the IAU spelling for the abbreviation (Astronomy Engine spells one the old way, "Camelopardis").
 */
internal fun NetworkDeepSkyObject.toEntity() = DeepSkyObjectEntity(
    objectId = id,
    displayName = name,
    raHours = raHours,
    decDegrees = decDegrees,
    type = type,
    subType = subType,
    constellation = IauConstellations.name(Constellations.at(raHours, decDegrees).abbreviation),
    designations = designations.joinLines(),
    aliases = aliases.joinLines(),
    catalogs = catalogs.joinLines(),
    sizeMajorArcmin = sizeArcmin?.major,
    sizeMinorArcmin = sizeArcmin?.minor,
    frameArcmin = frameArcmin,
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
    designations = designations.splitLines(),
    aliases = aliases.splitLines(),
    catalogs = catalogs.splitLines(),
    size = sizeMajorArcmin?.let { AngularSize(it, sizeMinorArcmin) },
    frameArcmin = frameArcmin,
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
    frameArcmin = frameArcmin,
)

/** Unknown categories map to [ObjectType.OTHER] so a new feed value never breaks installed apps. */
internal fun objectTypeOf(feedType: String): ObjectType = when (feedType.lowercase()) {
    "galaxy" -> ObjectType.GALAXY
    "nebula" -> ObjectType.NEBULA
    "cluster" -> ObjectType.CLUSTER
    "star" -> ObjectType.STAR
    else -> ObjectType.OTHER
}
