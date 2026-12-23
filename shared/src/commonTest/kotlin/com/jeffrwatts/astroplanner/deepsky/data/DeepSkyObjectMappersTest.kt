package com.jeffrwatts.astroplanner.deepsky.data

import com.jeffrwatts.astroplanner.astro.Constellations
import com.jeffrwatts.astroplanner.deepsky.data.local.DeepSkyObjectEntity
import com.jeffrwatts.astroplanner.deepsky.data.network.NetworkDeepSkyObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DeepSkyObjectMappersTest {

    @Test
    fun constellationAbbreviationIsAdded() {
        assertEquals("Ori", entity(constellation = "Orion").toDomain().constellationAbbreviation)
        assertEquals("UMa", entity(constellation = "Ursa Major").toDomain().constellationAbbreviation)
    }

    @Test
    fun serpensHalvesShareOneAbbreviation() {
        assertEquals("Ser", entity(constellation = "Serpens Cauda").toDomain().constellationAbbreviation)
    }

    @Test
    fun objectsSavedWithTheOldCamelopardalisSpellingStillMap() {
        assertEquals("Cam", entity(constellation = "Camelopardis").toDomain().constellationAbbreviation)
    }

    @Test
    fun missingConstellationHasNoAbbreviation() {
        assertNull(entity(constellation = null).toDomain().constellationAbbreviation)
    }

    @Test
    fun catalogObjectsGetTheirConstellationFromPosition() {
        val m42 = NetworkDeepSkyObject("m42", "Orion Nebula", 5.5879111, -5.3896667, "nebula", "Emission Nebula").toEntity()
        assertEquals("Orion", m42.constellation)
        assertEquals("Ori", m42.toDomain().constellationAbbreviation)
    }

    @Test
    fun everyConstellationNameFromPositionHasAnAbbreviation() {
        for (ra in 0 until 24) for (dec in -85..85 step 5) {
            val entity = NetworkDeepSkyObject("x", "X", ra + 0.5, dec.toDouble(), "nebula", "S").toEntity()
            assertEquals(Constellations.at(ra + 0.5, dec.toDouble()).abbreviation, entity.toDomain().constellationAbbreviation, "${entity.constellation}")
        }
    }

    private fun entity(constellation: String?) = DeepSkyObjectEntity(
        objectId = "x",
        displayName = "X",
        raHours = 1.0,
        decDegrees = 2.0,
        type = "nebula",
        subType = "Emission Nebula",
        constellation = constellation,
    )
}
