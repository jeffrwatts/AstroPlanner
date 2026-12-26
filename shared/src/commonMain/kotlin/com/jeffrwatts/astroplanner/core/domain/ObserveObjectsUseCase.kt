package com.jeffrwatts.astroplanner.core.domain

import com.jeffrwatts.astroplanner.astro.Constellations
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.photometry.data.PhotometryRepository
import com.jeffrwatts.astroplanner.photometry.model.objectType
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import com.jeffrwatts.astroplanner.photometry.model.typeLabel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Every fixed object a screen can open by id: the catalog, the user's saved objects and the
 * photometry targets (ADR 0031). Photometry targets come as [DeepSkyObject]s of type
 * [ObjectType.VARIABLE_STAR] or [ObjectType.STANDARD_FIELD], so details, the field of view and
 * My list treat them like any other object; what is particular to photometry is read from
 * [PhotometryRepository] by id.
 */
class ObserveObjectsUseCase(
    private val deepSky: DeepSkyObjectRepository,
    private val photometry: PhotometryRepository,
) {
    operator fun invoke(): Flow<List<DeepSkyObject>> =
        combine(deepSky.observeDeepSkyObjects(), photometry.observeTargets()) { objects, targets ->
            objects + targets.map { it.asSkyObject() }
        }

    /**
     * The same, plus [id] when it is a star of the variable list not yet added (backend ADR 0008), so a
     * search result opens like any other object without the whole list joining every screen.
     */
    operator fun invoke(id: String): Flow<List<DeepSkyObject>> =
        combine(invoke(), photometry.observeTarget(id)) { objects, target ->
            if (target == null || objects.any { it.id == id }) objects else objects + target.asSkyObject()
        }
}

/** A photometry target as a fixed object: its name, type in words, constellation and picture frame. */
fun PhotometryTarget.asSkyObject(): DeepSkyObject {
    val constellation = Constellations.at(rightAscensionHours, declinationDegrees)
    return DeepSkyObject(
        id = id,
        name = name,
        rightAscensionHours = rightAscensionHours,
        declinationDegrees = declinationDegrees,
        type = kind.objectType,
        subType = typeLabel,
        constellation = constellation.name,
        constellationAbbreviation = constellation.abbreviation,
        designation = name,
        frameArcmin = frameArcmin,
    )
}
