package com.jeffrwatts.astroplanner.objectdetails

import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import kotlin.test.Test
import kotlin.test.assertEquals

class AstroBinLinkTest {

    private fun dso(designations: List<String> = emptyList(), designation: String? = null) = DeepSkyObject(
        id = "x", name = "Rosette Nebula", rightAscensionHours = 6.5, declinationDegrees = 5.0,
        type = ObjectType.NEBULA, subType = "", constellation = null,
        designations = designations, designation = designation,
    )

    @Test
    fun theBestDesignationIsSearchedBeforeTheName() {
        assertEquals("NGC 2237", AstroBinLink.searchTerm("Rosette Nebula", dso(listOf("NGC 2237", "C 49"))))
    }

    @Test
    fun aCaldwellNumberIsSkippedForTheNextDesignation() {
        assertEquals("NGC 2392", AstroBinLink.searchTerm("Eskimo Nebula", dso(listOf("C 39", "NGC 2392"))))
    }

    @Test
    fun aCaldwellNumberAloneIsSpelledOut() {
        assertEquals("Caldwell 99", AstroBinLink.searchTerm("Coalsack", dso(listOf("C 99"))))
    }

    @Test
    fun aSavedObjectSearchesItsSourceName() {
        assertEquals("UGC 1810", AstroBinLink.searchTerm("Arp 273", dso(designation = "UGC 1810")))
    }

    @Test
    fun theMoonAndPlanetsSearchTheirName() {
        assertEquals("Jupiter", AstroBinLink.searchTerm("Jupiter", null))
    }

    @Test
    fun spacesAndPunctuationAreEncoded() {
        assertEquals("https://www.astrobin.com/search/?q=NGC+2237&d=i&t=all", AstroBinLink.searchUrl("NGC 2237"))
        assertEquals("https://www.astrobin.com/search/?q=Mairan%27s+Nebula%26Co&d=i&t=all", AstroBinLink.searchUrl(" Mairan's Nebula&Co "))
        assertEquals("https://www.astrobin.com/search/?q=Bo%C3%B6tes&d=i&t=all", AstroBinLink.searchUrl("Boötes"))
    }
}
