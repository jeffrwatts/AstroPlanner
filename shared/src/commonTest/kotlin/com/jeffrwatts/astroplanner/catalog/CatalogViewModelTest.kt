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

    private fun sampleObject(id: String) = DeepSkyObject(
        id = id,
        name = id.uppercase(),
        rightAscensionHours = 5.5,
        declinationDegrees = -5.4,
        type = ObjectType.NEBULA,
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
