package com.jeffrwatts.astroplanner.addobject

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.deepsky.data.customObjectId
import com.jeffrwatts.astroplanner.lookup.data.ObjectLookupRepository
import com.jeffrwatts.astroplanner.lookup.model.FoundObject
import com.jeffrwatts.astroplanner.lookup.model.LookupResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the Add Object screen renders. */
data class AddObjectUiState(
    val query: String = "",
    val isLooking: Boolean = false,
    /** The last lookup's outcome; null before the first lookup and after the query changes. */
    val result: LookupResult? = null,
    /** The name to save under; starts as what the user typed, which is usually what they call it. */
    val name: String = "",
    /**
     * Set when the found object is already in the list: its catalog id, or the id it was saved
     * under before. The screen offers to open it instead of saving it again.
     */
    val existingId: String? = null,
    /** True when [existingId] is a catalog object rather than one saved earlier. */
    val existingIsCatalog: Boolean = false,
    val isSaving: Boolean = false,
    /** Set once saved: the screen opens the object and reports it with [savedHandled]. */
    val savedId: String? = null,
    /**
     * True from the moment Save is pressed until a new lookup. The object being saved appears in
     * the list as it is written, and must not read as "already saved" while the screen closes.
     */
    val hasSaved: Boolean = false,
)

/**
 * State holder for looking up an object by name and saving it. The lookup is explicit (a button
 * or the keyboard's search key), never per keystroke, since each one may reach outside services.
 */
class AddObjectViewModel(
    initialQuery: String,
    private val lookup: ObjectLookupRepository,
    private val deepSkyObjects: DeepSkyObjectRepository,
) : ViewModel() {

    private val form = MutableStateFlow(AddObjectUiState(query = initialQuery.trim(), name = initialQuery.trim()))

    val uiState: StateFlow<AddObjectUiState> = combine(form, deepSkyObjects.observeDeepSkyObjects()) { state, objects ->
        val found = (state.result as? LookupResult.Found)?.obj?.takeUnless { state.hasSaved }
            ?: return@combine state.copy(existingId = null, existingIsCatalog = false)
        val catalogId = found.catalogId?.takeIf { id -> objects.any { it.id == id && !it.isCustom } }
        val savedId = customObjectId(found.designation).takeIf { id -> objects.any { it.id == id } }
        state.copy(existingId = catalogId ?: savedId, existingIsCatalog = catalogId != null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), form.value)

    fun setQuery(query: String) {
        form.value = form.value.copy(query = query, result = null, name = query.trim(), hasSaved = false)
    }

    fun setName(name: String) {
        form.value = form.value.copy(name = name)
    }

    fun lookUp() {
        val state = form.value
        if (state.isLooking || state.query.isBlank()) return
        form.value = state.copy(isLooking = true, result = null, hasSaved = false)
        viewModelScope.launch {
            val result = lookup.lookUp(state.query)
            form.value = form.value.copy(isLooking = false, result = result)
        }
    }

    fun save() {
        val state = form.value
        val found: FoundObject = (state.result as? LookupResult.Found)?.obj ?: return
        if (state.isSaving) return
        form.value = state.copy(isSaving = true, hasSaved = true)
        viewModelScope.launch {
            val id = deepSkyObjects.saveCustomObject(found, state.name)
            form.value = form.value.copy(isSaving = false, savedId = id)
        }
    }

    fun savedHandled() {
        form.value = form.value.copy(savedId = null)
    }
}
