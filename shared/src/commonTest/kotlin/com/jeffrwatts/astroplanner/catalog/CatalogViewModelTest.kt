package com.jeffrwatts.astroplanner.catalog

import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogViewModelTest {

    private val repository = FakeDeepSkyObjectRepository()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /** Keeps [CatalogViewModel.uiState] subscribed for the duration of the test. */
    private fun TestScope.collectState(viewModel: CatalogViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    @Test
    fun refreshesOnCreationAndShowsRefreshingUntilDone() = runTest {
        val viewModel = CatalogViewModel(repository)
        collectState(viewModel)

        assertTrue(viewModel.uiState.value.isRefreshing)
        assertEquals(1, repository.refreshCalls)

        repository.completeRefresh(RefreshResult.Success(itemCount = 0))

        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    @Test
    fun showsObjectsFromRepository() = runTest {
        val viewModel = CatalogViewModel(repository)
        collectState(viewModel)

        repository.objects.value = listOf(sampleObject("m42"))

        assertEquals(listOf("m42"), viewModel.uiState.value.objects?.map { it.id })
    }

    @Test
    fun failedRefreshSurfacesErrorUntilShown() = runTest {
        val viewModel = CatalogViewModel(repository)
        collectState(viewModel)

        repository.completeRefresh(RefreshResult.Failure(RefreshError.NETWORK))
        assertEquals(RefreshError.NETWORK, viewModel.uiState.value.refreshError)

        viewModel.refreshErrorShown()
        assertNull(viewModel.uiState.value.refreshError)
    }

    @Test
    fun refreshWhileRefreshingIsIgnored() = runTest {
        val viewModel = CatalogViewModel(repository)
        collectState(viewModel)

        viewModel.refresh()

        assertEquals(1, repository.refreshCalls)
    }

    private val mixed = listOf(
        sampleObject("n1", ObjectType.NEBULA),
        sampleObject("g1", ObjectType.GALAXY),
        sampleObject("g2", ObjectType.GALAXY),
    )

    @Test
    fun noFilterShowsAllAndListsPresentTypesInEnumOrder() = runTest {
        val viewModel = CatalogViewModel(repository)
        collectState(viewModel)
        repository.objects.value = mixed

        val state = viewModel.uiState.value
        assertEquals(listOf("n1", "g1", "g2"), state.objects?.map { it.id })
        assertNull(state.selectedType)
        assertEquals(listOf(ObjectType.GALAXY, ObjectType.NEBULA), state.availableTypes)
    }

    @Test
    fun selectingTypeFiltersList() = runTest {
        val viewModel = CatalogViewModel(repository)
        collectState(viewModel)
        repository.objects.value = mixed

        viewModel.onTypeSelected(ObjectType.GALAXY)

        assertEquals(ObjectType.GALAXY, viewModel.uiState.value.selectedType)
        assertEquals(listOf("g1", "g2"), viewModel.uiState.value.objects?.map { it.id })
        assertEquals(2, viewModel.uiState.value.availableTypes.size)
    }

    @Test
    fun selectingSameTypeOrNullClearsFilter() = runTest {
        val viewModel = CatalogViewModel(repository)
        collectState(viewModel)
        repository.objects.value = mixed

        viewModel.onTypeSelected(ObjectType.GALAXY)
        viewModel.onTypeSelected(ObjectType.GALAXY)
        assertNull(viewModel.uiState.value.selectedType)
        assertEquals(3, viewModel.uiState.value.objects?.size)

        viewModel.onTypeSelected(ObjectType.NEBULA)
        viewModel.onTypeSelected(null)
        assertNull(viewModel.uiState.value.selectedType)
        assertEquals(3, viewModel.uiState.value.objects?.size)
    }

    @Test
    fun selectionSurvivesRefreshAndDatabaseEmissions() = runTest {
        val viewModel = CatalogViewModel(repository)
        collectState(viewModel)
        repository.objects.value = mixed
        viewModel.onTypeSelected(ObjectType.GALAXY)

        repository.completeRefresh(RefreshResult.Success(itemCount = 3))
        viewModel.refresh()
        repository.objects.value = mixed + sampleObject("g3", ObjectType.GALAXY)

        assertEquals(ObjectType.GALAXY, viewModel.uiState.value.selectedType)
        assertEquals(listOf("g1", "g2", "g3"), viewModel.uiState.value.objects?.map { it.id })
    }

    @Test
    fun selectedTypeThatVanishesFallsBackToFullList() = runTest {
        val viewModel = CatalogViewModel(repository)
        collectState(viewModel)
        repository.objects.value = mixed
        viewModel.onTypeSelected(ObjectType.NEBULA)

        repository.objects.value = mixed.filter { it.type == ObjectType.GALAXY }

        assertNull(viewModel.uiState.value.selectedType)
        assertEquals(listOf("g1", "g2"), viewModel.uiState.value.objects?.map { it.id })
    }

    private fun sampleObject(id: String, type: ObjectType = ObjectType.NEBULA) = DeepSkyObject(
        id = id,
        name = id.uppercase(),
        rightAscensionHours = 5.5,
        declinationDegrees = -5.4,
        type = type,
        subType = "Emission Nebula",
        constellation = "Orion",
    )
}

/** Refreshes suspend until the test completes them, so in-progress state can be observed. */
private class FakeDeepSkyObjectRepository : DeepSkyObjectRepository {
    val objects = MutableStateFlow<List<DeepSkyObject>?>(emptyList())
    var refreshCalls = 0
    private var pending = CompletableDeferred<RefreshResult>()

    fun completeRefresh(result: RefreshResult) {
        pending.complete(result)
    }

    override fun observeDeepSkyObjects(): Flow<List<DeepSkyObject>> = objects.filterNotNull()

    override suspend fun refresh(): RefreshResult {
        refreshCalls++
        pending = CompletableDeferred()
        return pending.await()
    }
}
