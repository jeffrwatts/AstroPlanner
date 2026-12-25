package com.jeffrwatts.astroplanner.image.data

import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import kotlin.test.Test
import kotlin.test.assertEquals

class PhotosByObjectIdTest {
    private fun dso(id: String, vararg designations: String) = DeepSkyObject(
        id = id, name = id, rightAscensionHours = 5.0, declinationDegrees = -7.0,
        type = ObjectType.NEBULA, subType = "Reflection Nebula", constellation = "Eridanus",
        designations = designations.toList(),
    )

    @Test
    fun aPhotoMatchesAnObjectByAnyOfItsDesignations() {
        val objects = listOf(dso("ngc1909", "NGC 1909", "IC 2118"), dso("b72", "B 72"), dso("m42", "M 42"))
        val photos = mapOf("ic2118" to "witch", "barnard72" to "snake", "m42" to "orion", "moon" to "moon")

        val byObject = photosByObjectId(objects, photos)

        assertEquals("witch", byObject["ngc1909"])
        assertEquals("snake", byObject["b72"])
        assertEquals("orion", byObject["m42"])
        assertEquals("moon", byObject["moon"], "a photo matching no object keeps its id")
    }

    @Test
    fun anObjectsOwnIdWinsOverADesignation() {
        val objects = listOf(dso("ngc1909", "NGC 1909", "IC 2118"))
        val byObject = photosByObjectId(objects, mapOf("ngc1909" to "own", "ic2118" to "other"))
        assertEquals("own", byObject["ngc1909"])
    }
}
