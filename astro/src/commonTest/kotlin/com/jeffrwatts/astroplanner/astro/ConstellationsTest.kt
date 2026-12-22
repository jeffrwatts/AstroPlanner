package com.jeffrwatts.astroplanner.astro

import kotlin.test.Test
import kotlin.test.assertEquals

class ConstellationsTest {
    @Test
    fun knownObjectsFallInTheirConstellations() {
        assertEquals(Constellation("Orion", "Ori"), Constellations.at(5.588, -5.39)) // M42
        assertEquals(Constellation("Andromeda", "And"), Constellations.at(0.712, 41.27)) // M31
        assertEquals(Constellation("Cepheus", "Cep"), Constellations.at(22.79, 58.13)) // NGC 7380
    }
}
