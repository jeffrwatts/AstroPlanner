package com.jeffrwatts.astroplanner.equipment.model

import com.jeffrwatts.astroplanner.equipment.data.ASI2600MC
import com.jeffrwatts.astroplanner.equipment.data.C8
import com.jeffrwatts.astroplanner.equipment.data.ED_REDUCER
import com.jeffrwatts.astroplanner.equipment.data.POWERMATE_2X
import com.jeffrwatts.astroplanner.equipment.data.REDCAT_61
import com.jeffrwatts.astroplanner.equipment.data.SAMPLE_CATALOG
import com.jeffrwatts.astroplanner.equipment.data.SCT_REDUCER
import com.jeffrwatts.astroplanner.equipment.data.SEESTAR_S50
import kotlin.test.Test
import kotlin.test.assertEquals

class EquipmentCatalogTest {

    @Test
    fun blankQueryListsEveryEntryOfTheKind() {
        assertEquals(listOf(C8, REDCAT_61, SEESTAR_S50), SAMPLE_CATALOG.search(EquipmentKind.TELESCOPE, " "))
        assertEquals(listOf(ASI2600MC), SAMPLE_CATALOG.search(EquipmentKind.CAMERA, ""))
    }

    @Test
    fun smartTelescopesAreSearchedWithTelescopes() {
        assertEquals(listOf(SEESTAR_S50), SAMPLE_CATALOG.search(EquipmentKind.TELESCOPE, "seestar"))
    }

    @Test
    fun everyWordMustMatchBrandModelOrAlias() {
        assertEquals(listOf(C8), SAMPLE_CATALOG.search(EquipmentKind.TELESCOPE, "celestron c8"))
        assertEquals(listOf(C8), SAMPLE_CATALOG.search(EquipmentKind.TELESCOPE, "nexstar 8se"))
        assertEquals(emptyList(), SAMPLE_CATALOG.search(EquipmentKind.TELESCOPE, "celestron redcat"))
    }

    @Test
    fun spacesAndHyphensDoNotMatter() {
        assertEquals(listOf(REDCAT_61), SAMPLE_CATALOG.search(EquipmentKind.TELESCOPE, "REDCAT61"))
        assertEquals(listOf(ASI2600MC), SAMPLE_CATALOG.search(EquipmentKind.CAMERA, "asi 2600"))
        assertEquals(listOf(ASI2600MC), SAMPLE_CATALOG.search(EquipmentKind.CAMERA, "asi-2600mc"))
    }

    @Test
    fun reducersMadeForTheTelescopeComeFirstThenGeneralOnesThenTheRest() {
        assertEquals(listOf(SCT_REDUCER, POWERMATE_2X, ED_REDUCER), SAMPLE_CATALOG.search(EquipmentKind.REDUCER, "", "Celestron C8"))
        // Without a telescope the general parts lead, then the dedicated ones by brand.
        assertEquals(listOf(POWERMATE_2X, SCT_REDUCER, ED_REDUCER), SAMPLE_CATALOG.search(EquipmentKind.REDUCER, ""))
        assertEquals(listOf(SCT_REDUCER), SAMPLE_CATALOG.search(EquipmentKind.REDUCER, "6.3", "Celestron C8"))
    }

    @Test
    fun aPartAboveOneIsABarlow() {
        assertEquals(true, POWERMATE_2X.isBarlow)
        assertEquals(false, SCT_REDUCER.isBarlow)
    }

    @Test
    fun nameIsBrandAndModel() {
        assertEquals("William Optics RedCat 61", REDCAT_61.name)
    }
}
