package com.jeffrwatts.astroplanner.deepsky.data

import com.jeffrwatts.astroplanner.deepsky.data.local.DeepSkyObjectEntity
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
    fun missingConstellationHasNoAbbreviation() {
        assertNull(entity(constellation = null).toDomain().constellationAbbreviation)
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
