package com.jeffrwatts.astroplanner.mylist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.astro.SolarSystemBody
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.equipment.data.EquipmentRepository
import com.jeffrwatts.astroplanner.image.data.ObjectImageRepository
import com.jeffrwatts.astroplanner.mylist.data.MyListItem
import com.jeffrwatts.astroplanner.mylist.data.MyListRepository
import com.jeffrwatts.astroplanner.skyimage.data.thumbnailsWithSurveyPictures
import com.jeffrwatts.astroplanner.skytonight.SkyObjectKind
import com.jeffrwatts.astroplanner.skytonight.SolarSystemObjects
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One row of My list. */
data class MyListRow(
    val id: Long,
    val objectId: String,
    /** The name the item was saved under. */
    val name: String,
    /** "NGC 2237 · Emission Nebula" for deep-sky objects, "Planet" or "Moon" otherwise. */
    val description: String?,
    val kind: SkyObjectKind,
    /** For the drawn picture when there is no thumbnail; null for the Moon and planets. */
    val deepSkyType: ObjectType?,
    /** The owner's photo, else the survey picture; null for neither. */
    val thumbnailUrl: String?,
    /** The chosen equipment setup's name, if any. */
    val setupName: String?,
    /** A framing rather than the object as the catalog frames it. */
    val isFraming: Boolean,
)

data class MyListUiState(
    /** Most recently added first; null until loaded. */
    val rows: List<MyListRow>? = null,
    /** The name of the item just removed, while Undo is offered. */
    val removedName: String? = null,
)

/**
 * State holder for the My list tab (ADR 0029): the saved objects and framings, with their
 * pictures and setups. An object that left the catalog keeps its row, under the name it was
 * saved with.
 */
class MyListViewModel(
    private val myList: MyListRepository,
    deepSkyObjects: DeepSkyObjectRepository,
    images: ObjectImageRepository,
    equipment: EquipmentRepository,
) : ViewModel() {

    private val removed = MutableStateFlow<MyListItem?>(null)

    private val thumbnails = combine(deepSkyObjects.observeDeepSkyObjects(), images.observeThumbnailUrls(), ::thumbnailsWithSurveyPictures)

    val uiState: StateFlow<MyListUiState> = combine(
        myList.observeItems(),
        deepSkyObjects.observeDeepSkyObjects(),
        thumbnails,
        equipment.observeSetups(),
        removed,
    ) { items, objects, thumbnails, setups, removed ->
        val byId = objects.associateBy { it.id }
        val setupNames = setups.associate { it.id to it.name }
        MyListUiState(
            rows = items.map { item ->
                val body = SolarSystemObjects.byId(item.objectId)?.first
                val dso = byId[item.objectId]
                MyListRow(
                    id = item.id,
                    objectId = item.objectId,
                    name = item.name,
                    description = when {
                        body == SolarSystemBody.MOON -> "Moon"
                        body != null -> "Planet"
                        dso != null -> listOfNotNull(
                            (dso.designation ?: dso.designations.firstOrNull())?.takeIf { it != item.name },
                            dso.subType.takeIf { it.isNotBlank() },
                        ).joinToString(" · ").ifEmpty { null }
                        else -> null
                    },
                    kind = when {
                        body == SolarSystemBody.MOON -> SkyObjectKind.MOON
                        body != null -> SkyObjectKind.PLANET
                        else -> SkyObjectKind.DEEP_SKY
                    },
                    deepSkyType = dso?.type,
                    thumbnailUrl = thumbnails[item.objectId],
                    setupName = item.equipmentSetupId?.let(setupNames::get),
                    isFraming = item.framing != null,
                )
            },
            removedName = removed?.name,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MyListUiState())

    /** Removes an item; [undoRemove] puts it back until the next removal or [removalShown]. */
    fun remove(id: Long) {
        viewModelScope.launch {
            val item = item(id) ?: return@launch
            myList.remove(id)
            removed.value = item
        }
    }

    fun undoRemove() {
        val item = removed.value ?: return
        removed.value = null
        viewModelScope.launch { myList.restore(item) }
    }

    /** The screen has finished offering Undo. */
    fun removalShown() {
        removed.value = null
    }

    private suspend fun item(id: Long): MyListItem? =
        myList.observeItems().first().firstOrNull { it.id == id }
}
