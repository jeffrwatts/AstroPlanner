package com.jeffrwatts.astroplanner.image.data

import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject

/**
 * Re-keys [photos] (photo id → URL) by catalog id. The photo list names objects with the owner's
 * ids, which need not be the catalog's: the Witch Head photo is `ic2118`, while the catalog files
 * that object as `ngc1909` with IC 2118 among its designations. A photo matches an object by its
 * id or by any of its designations, compared as [photoKey]s. Photos matching no object (the Moon,
 * the planets, combined framings) keep their own id.
 */
fun photosByObjectId(objects: List<DeepSkyObject>, photos: Map<String, String>): Map<String, String> {
    if (photos.isEmpty()) return photos
    val byKey = photos.entries.associate { (id, url) -> photoKey(id) to url }
    val matched = objects.mapNotNull { o ->
        if (o.id in photos) return@mapNotNull null
        o.designations.firstNotNullOfOrNull { byKey[photoKey(it)] }?.let { o.id to it }
    }
    return photos + matched
}

/** `IC 2118`, `ic2118` and `IC2118` share a key; `barnard72` reads as `B 72`. */
internal fun photoKey(name: String): String =
    name.lowercase().filter(Char::isLetterOrDigit).replace(BARNARD, "b")

private val BARNARD = Regex("^barnard(?=\\d)")
