package com.jeffrwatts.astroplanner.equipment.data

import com.jeffrwatts.astroplanner.core.crashreporting.HandledFailure
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.equipment.data.local.BUNDLED_EQUIPMENT_LIST
import com.jeffrwatts.astroplanner.equipment.data.network.EquipmentListNetworkDataSource
import com.jeffrwatts.astroplanner.equipment.data.network.NetworkEquipmentList
import com.jeffrwatts.astroplanner.equipment.data.network.NetworkTelescope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DefaultEquipmentCatalogRepositoryTest {

    private val bundled = """
        {"version":1,"released":"2026-12-26",
         "telescopes":[{"id":"celestron-c8","brand":"Celestron","model":"C8","aliases":["NexStar 8SE"],"focalLengthMm":2032,"apertureMm":203.2,"design":"sct","futureField":1}],
         "cameras":[{"id":"zwo-asi2600mc","brand":"ZWO","model":"ASI2600MC","sensor":"IMX571","color":true,"pixelSizeUm":3.76,"widthPx":6248,"heightPx":4176}],
         "smartTelescopes":[]}
    """.trimIndent()

    private class FakeNetwork(var list: () -> NetworkEquipmentList) : EquipmentListNetworkDataSource {
        var calls = 0
        override suspend fun fetchList(): NetworkEquipmentList {
            calls++
            return list()
        }
    }

    private fun published(released: String, version: Int = 1) = NetworkEquipmentList(
        version = version,
        released = released,
        telescopes = listOf(NetworkTelescope("askar-fra400", "Askar", "FRA400", focalLengthMm = 400.0, design = "refractor")),
        cameras = emptyList(),
        smartTelescopes = emptyList(),
    )

    @Test
    fun startsFromTheBundledCopy() = runTest {
        val catalog = DefaultEquipmentCatalogRepository(FakeNetwork { error("not called") }, bundled).observeCatalog().first()

        assertEquals("2026-12-26", catalog.released)
        assertEquals("Celestron C8", catalog.telescopes.single().name)
        assertEquals(listOf("NexStar 8SE"), catalog.telescopes.single().aliases)
        assertEquals(3.76, catalog.cameras.single().pixelSizeMicrometers)
        assertEquals(emptyList(), catalog.cameras.single().aliases)
    }

    @Test
    fun theAppsOwnBundledListParses() = runTest {
        val catalog = DefaultEquipmentCatalogRepository(FakeNetwork { error("not called") }).observeCatalog().first()

        assertTrue(catalog.telescopes.size > 100 && catalog.cameras.size > 40 && catalog.smartTelescopes.isNotEmpty())
        // Reducers name the telescopes they fit, resolved from the telescope ids.
        val sctReducer = catalog.reducers.first { it.id == "celestron-reducer-corrector-f6-3" }
        assertTrue("Celestron C8" in sctReducer.fits && sctReducer.factor == 0.63)
        assertTrue(catalog.reducers.all { it.factor != 1.0 && it.fits.size == it.fits.distinct().size })
        assertTrue(BUNDLED_EQUIPMENT_LIST.isNotEmpty())
    }

    @Test
    fun aNewerPublishedListReplacesTheBundledOne() = runTest {
        val repository = DefaultEquipmentCatalogRepository(FakeNetwork { published("2027-02-01") }, bundled)

        assertIs<RefreshResult.Success>(repository.refresh())

        assertEquals("Askar FRA400", repository.observeCatalog().first().telescopes.single().name)
    }

    @Test
    fun anOlderPublishedListIsIgnored() = runTest {
        val repository = DefaultEquipmentCatalogRepository(FakeNetwork { published("2026-11-01") }, bundled)

        repository.refresh()

        assertEquals("Celestron C8", repository.observeCatalog().first().telescopes.single().name)
    }

    @Test
    fun aFailedFetchKeepsTheBundledListAndIsTriedAgain() = runTest {
        val network = FakeNetwork { throw IOException("offline") }
        val repository = DefaultEquipmentCatalogRepository(network, bundled)

        assertEquals(RefreshResult.Failure(RefreshError.NETWORK), repository.refresh())
        assertEquals("Celestron C8", repository.observeCatalog().first().telescopes.single().name)

        network.list = { published("2027-02-01") }
        assertIs<RefreshResult.Success>(repository.refresh())
        assertEquals(2, network.calls)
    }

    @Test
    fun aSuccessfulFetchHappensOncePerLaunch() = runTest {
        val network = FakeNetwork { published("2027-02-01") }
        val repository = DefaultEquipmentCatalogRepository(network, bundled)

        repository.refresh()
        repository.refresh()

        assertEquals(1, network.calls)
    }

    @Test
    fun anUnknownFormatVersionIsInvalidData() = runTest {
        val repository = DefaultEquipmentCatalogRepository(FakeNetwork { published("2027-02-01", version = 2) }, bundled)

        assertEquals(RefreshResult.Failure(RefreshError.INVALID_DATA), repository.refresh())
        assertEquals("Celestron C8", repository.observeCatalog().first().telescopes.single().name)
    }

    @Test
    fun anUnreadableListIsReportedButBeingOfflineIsNot() = runTest {
        val reported = mutableListOf<Throwable>()
        val offline = DefaultEquipmentCatalogRepository(FakeNetwork { throw IOException("offline") }, bundled, errors = { reported += it })
        offline.refresh()
        assertTrue(reported.isEmpty())

        val broken = DefaultEquipmentCatalogRepository(FakeNetwork { throw SerializationException("bad") }, bundled, errors = { reported += it })
        assertEquals(RefreshResult.Failure(RefreshError.INVALID_DATA), broken.refresh())
        val failure = assertIs<HandledFailure>(reported.single())
        assertEquals("feed.equipment/unreadable", failure.key)
    }

    @Test
    fun anUnknownFormatVersionIsReported() = runTest {
        val reported = mutableListOf<Throwable>()
        DefaultEquipmentCatalogRepository(FakeNetwork { published("2027-01-01", version = 2) }, bundled, errors = { reported += it }).refresh()
        val failure = assertIs<HandledFailure>(reported.single())
        assertEquals("feed.equipment/unknown_version", failure.key)
        assertEquals("2", failure.details["version"])
    }
}
