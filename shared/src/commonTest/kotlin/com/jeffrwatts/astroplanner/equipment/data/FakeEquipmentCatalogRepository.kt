package com.jeffrwatts.astroplanner.equipment.data

import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.equipment.model.CatalogCamera
import com.jeffrwatts.astroplanner.equipment.model.CatalogReducer
import com.jeffrwatts.astroplanner.equipment.model.CatalogSmartTelescope
import com.jeffrwatts.astroplanner.equipment.model.CatalogTelescope
import com.jeffrwatts.astroplanner.equipment.model.EquipmentCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeEquipmentCatalogRepository(catalog: EquipmentCatalog = SAMPLE_CATALOG) : EquipmentCatalogRepository {
    val catalog = MutableStateFlow(catalog)
    var refreshCount = 0
        private set

    override fun observeCatalog(): Flow<EquipmentCatalog> = catalog

    override suspend fun refresh(): RefreshResult {
        refreshCount++
        return RefreshResult.Success(itemCount = 0)
    }
}

val C8 = CatalogTelescope("celestron-c8", "Celestron", "C8", listOf("NexStar 8SE"), 2032.0, 203.2, "sct")
val REDCAT_61 = CatalogTelescope("william-optics-redcat-61", "William Optics", "RedCat 61", emptyList(), 300.0, 61.0, "refractor")
val ASI2600MC = CatalogCamera("zwo-asi2600mc", "ZWO", "ASI2600MC", listOf("ASI2600MC Pro"), "IMX571", true, 3.76, 6248, 4176)
val SEESTAR_S50 = CatalogSmartTelescope("zwo-seestar-s50", "ZWO", "Seestar S50", emptyList(), 250.0, 50.0, "IMX462", 2.9, 1920, 1080)

val SCT_REDUCER = CatalogReducer("celestron-reducer-corrector-f6-3", "Celestron", "Reducer/Corrector f/6.3", listOf("f/6.3 reducer"), 0.63, fits = listOf("Celestron C8"))
val POWERMATE_2X = CatalogReducer("tele-vue-powermate-2x", "Tele Vue", "Powermate 2x", emptyList(), 2.0)
val ED_REDUCER = CatalogReducer("sky-watcher-evostar-0-85x-reducer-corrector", "Sky-Watcher", "Evostar 0.85x Reducer/Corrector", emptyList(), 0.85, fits = listOf("Sky-Watcher Evostar 80ED"))

val SAMPLE_CATALOG = EquipmentCatalog(
    "2026-12-26", listOf(C8, REDCAT_61), listOf(ASI2600MC), listOf(SEESTAR_S50), listOf(SCT_REDUCER, POWERMATE_2X, ED_REDUCER),
)
