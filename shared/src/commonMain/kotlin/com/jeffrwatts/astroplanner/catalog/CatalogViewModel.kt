package com.jeffrwatts.astroplanner.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the catalog screen renders. */
data class CatalogUiState(
    /**
     * Cached objects matching [selectedType], or null until the database has answered for the
     * first time.
     */
    val objects: List<DeepSkyObject>? = null,
    /** The active type filter; null means all types. */
    val selectedType: ObjectType? = null,
    /** Types present in the unfiltered data, in [ObjectType] declaration order. */
    val availableTypes: List<ObjectType> = emptyList(),
    val isRefreshing: Boolean = false,
    /** The last refresh failure, until the UI reports it has been shown. */
    val refreshError: RefreshError? = null,
)

/**
 * State holder for the catalog screen. State flows down as one immutable [CatalogUiState];
 * user events come up as function calls ([refresh], [refreshErrorShown], [onTypeSelected]).
 *
 * The list always comes from the database (offline-first). A refresh starts when the screen is
 * first created, and on demand.
 */
class CatalogViewModel(
    private val deepSkyObjects: DeepSkyObjectRepository,
) : ViewModel() {

    private val isRefreshing = MutableStateFlow(false)
    private val refreshError = MutableStateFlow<RefreshError?>(null)
    private val selectedType = MutableStateFlow<ObjectType?>(null)

    // Recomputed whenever any input emits: the database list (after a refresh writes to it),
    // the refresh flag, the error, or the selected chip. The screen only ever sees the result.
    val uiState: StateFlow<CatalogUiState> = combine(
        deepSkyObjects.observeDeepSkyObjects(),
        isRefreshing,
        refreshError,
        selectedType,
    ) { objects, refreshing, error, selected ->
        // The chips: every type at least one object has, in ObjectType declaration order. Taken
        // from the unfiltered list, so selecting a chip does not hide the others.
        val available = ObjectType.entries.filter { type -> objects.any { it.type == type } }
        // The filter actually applied. A selection whose type has left the data (a refresh
        // removed its last object) counts as "all", so the list is never empty with no chip to
        // tap. The stored selection is kept: if that type comes back, the filter applies again.
        val effective = selected?.takeIf { it in available }
        CatalogUiState(
            objects = if (effective == null) objects else objects.filter { it.type == effective },
            selectedType = effective,
            availableTypes = available,
            isRefreshing = refreshing,
            refreshError = error,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CatalogUiState(isRefreshing = true),
    )

    init {
        refresh()
    }

    fun refresh() {
        if (isRefreshing.value) return
        isRefreshing.value = true
        refreshError.value = null
        viewModelScope.launch {
            try {
                val result = deepSkyObjects.refresh()
                if (result is RefreshResult.Failure) refreshError.value = result.error
            } finally {
                isRefreshing.value = false
            }
        }
    }

    fun refreshErrorShown() {
        refreshError.value = null
    }

    /** Selects [type] as the filter; selecting the current type, or null, shows all types. */
    fun onTypeSelected(type: ObjectType?) {
        selectedType.value = if (type == selectedType.value) null else type
    }
}
