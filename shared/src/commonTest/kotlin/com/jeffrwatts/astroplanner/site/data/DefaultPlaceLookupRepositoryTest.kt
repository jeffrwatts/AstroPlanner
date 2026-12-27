package com.jeffrwatts.astroplanner.site.data

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.core.network.createHttpClient
import com.jeffrwatts.astroplanner.site.data.device.GeocoderDataSource
import com.jeffrwatts.astroplanner.site.data.network.OpenMeteoPointDetailsNetworkDataSource
import com.jeffrwatts.astroplanner.site.model.PlaceSuggestion
import com.jeffrwatts.astroplanner.site.model.PointDetails
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

class DefaultPlaceLookupRepositoryTest {

    private val maunaKea = GeoLocation(19.8207, -155.4681)

    private class FakeGeocoder(
        val name: String? = "Mauna Kea",
        val results: List<PlaceSuggestion> = emptyList(),
        val fail: Boolean = false,
    ) : GeocoderDataSource {
        override suspend fun search(query: String, near: GeoLocation?): List<PlaceSuggestion> =
            if (fail) throw IOException("offline") else results

        override suspend fun placeName(location: GeoLocation): String? = if (fail) throw IOException("offline") else name
    }

    private fun network(body: String, status: HttpStatusCode = HttpStatusCode.OK, onUrl: (String) -> Unit = {}) =
        OpenMeteoPointDetailsNetworkDataSource(
            createHttpClient(
                MockEngine { request ->
                    onUrl(request.url.toString())
                    if (status == HttpStatusCode.OK) respond(body, status, headersOf(HttpHeaders.ContentType, "application/json")) else respondError(status)
                },
            ),
            url = "https://meteo.test/v1/forecast",
        )

    @Test
    fun describeCombinesThePlaceNameWithOpenMeteosTimeZoneAndElevation() = runTest {
        var url = ""
        val repository = DefaultPlaceLookupRepository(
            FakeGeocoder(),
            network("""{"latitude":19.86,"longitude":-155.48,"utc_offset_seconds":-36000,"timezone":"Pacific/Honolulu","elevation":4196.0}""") { url = it },
        )

        assertEquals(PointDetails("Mauna Kea", 4196.0, "Pacific/Honolulu"), repository.describe(maunaKea))
        assertEquals("https://meteo.test/v1/forecast?latitude=19.8207&longitude=-155.4681&timezone=auto", url)
    }

    @Test
    fun eachLookupFailsOnItsOwn() = runTest {
        val noNetwork = DefaultPlaceLookupRepository(FakeGeocoder(), network("", HttpStatusCode.ServiceUnavailable))
        assertEquals(PointDetails("Mauna Kea", null, null), noNetwork.describe(maunaKea))

        val noGeocoder = DefaultPlaceLookupRepository(FakeGeocoder(fail = true), network("""{"timezone":"Pacific/Honolulu","elevation":4196.0}"""))
        assertEquals(PointDetails(null, 4196.0, "Pacific/Honolulu"), noGeocoder.describe(maunaKea))
    }

    @Test
    fun unknownTimeZonesAndBlankNamesAreDropped() = runTest {
        val repository = DefaultPlaceLookupRepository(FakeGeocoder(name = "  "), network("""{"timezone":"Mars/Olympus_Mons","elevation":12.0}"""))

        assertEquals(PointDetails(null, 12.0, null), repository.describe(maunaKea))
    }

    @Test
    fun searchGivesNoResultsWhenTheGeocoderFails() = runTest {
        val place = PlaceSuggestion("Mauna Kea", "Hawaii, United States", maunaKea)
        assertEquals(listOf(place), DefaultPlaceLookupRepository(FakeGeocoder(results = listOf(place)), network("{}")).search(" mauna ", null))
        assertEquals(emptyList(), DefaultPlaceLookupRepository(FakeGeocoder(fail = true), network("{}")).search("mauna", null))
    }
}
