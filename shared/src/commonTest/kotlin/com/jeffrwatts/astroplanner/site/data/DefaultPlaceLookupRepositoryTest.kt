package com.jeffrwatts.astroplanner.site.data

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import com.jeffrwatts.astroplanner.core.coroutines.RecordingDispatcher
import com.jeffrwatts.astroplanner.core.coroutines.recordingDispatchers
import com.jeffrwatts.astroplanner.core.crashreporting.HandledFailure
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
import kotlin.test.assertTrue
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

    private fun network(body: String, status: HttpStatusCode = HttpStatusCode.OK, dispatchers: AppDispatchers = AppDispatchers.Platform, onUrl: (String) -> Unit = {}) =
        OpenMeteoPointDetailsNetworkDataSource(
            createHttpClient(
                MockEngine { request ->
                    onUrl(request.url.toString())
                    if (status == HttpStatusCode.OK) respond(body, status, headersOf(HttpHeaders.ContentType, "application/json")) else respondError(status)
                },
            ),
            dispatchers = dispatchers,
            url = "https://meteo.test/v1/forecast",
        )

    /** ADR 0041: the reply is decoded off the caller's thread, which in the app is the main thread. */
    @Test
    fun decodesOnTheDefaultDispatcher() = runTest {
        val recording = RecordingDispatcher()
        network("""{"timezone":"Pacific/Honolulu","elevation":4196.0}""", dispatchers = recordingDispatchers(recording)).fetchDetails(19.86, -155.48)
        assertTrue(recording.dispatches > 0, "decoded on the caller's thread")
    }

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

    @Test
    fun serviceFailuresAndUnknownTimeZonesAreReportedButBeingOfflineIsNot() = runTest {
        val reported = mutableListOf<Throwable>()
        DefaultPlaceLookupRepository(FakeGeocoder(fail = true), network("", HttpStatusCode.InternalServerError), errors = { reported += it })
            .describe(maunaKea)
        assertEquals(listOf("site.point_details/http_500"), reported.map { (it as HandledFailure).key })

        reported.clear()
        val newZone = DefaultPlaceLookupRepository(
            FakeGeocoder(),
            network("""{"timezone":"Mars/Olympus_Mons","elevation":4196.0}"""),
            errors = { reported += it },
        ).describe(maunaKea)
        assertEquals(null, newZone.timeZoneId)
        val failure = reported.single() as HandledFailure
        assertEquals("site.point_details/unknown_time_zone", failure.key)
        assertEquals("Mars/Olympus_Mons", failure.details["timeZone"])
    }
}
