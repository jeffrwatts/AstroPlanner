package com.jeffrwatts.astroplanner.deepsky.data.network

import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import com.jeffrwatts.astroplanner.core.coroutines.RecordingDispatcher
import com.jeffrwatts.astroplanner.core.coroutines.recordingDispatchers
import com.jeffrwatts.astroplanner.core.network.createHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.ResponseException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class KtorDeepSkyObjectNetworkDataSourceTest {

    private fun dataSource(body: String, status: HttpStatusCode = HttpStatusCode.OK, dispatchers: AppDispatchers = AppDispatchers.Platform): KtorDeepSkyObjectNetworkDataSource {
        val engine = MockEngine { request ->
            assertEquals(CATALOG_URL, request.url.toString())
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        return KtorDeepSkyObjectNetworkDataSource(createHttpClient(engine), dispatchers)
    }

    /** ADR 0041: the reply is decoded off the caller's thread, which in the app is the main thread. */
    @Test
    fun decodesOnTheDefaultDispatcher() = runTest {
        val recording = RecordingDispatcher()
        dataSource("""{"version":2,"objects":[]}""", dispatchers = recordingDispatchers(recording)).fetchDeepSkyObjects()
        assertTrue(recording.dispatches > 0, "decoded on the caller's thread")
    }

    @Test
    fun parsesCatalogObjects() = runTest {
        val result = dataSource(
            """
            {"version":2,"credits":[{"source":"OpenNGC","url":"https://github.com/mattiaverga/OpenNGC"}],"objects":[
              {"id":"m42","name":"Orion Nebula","designations":["M 42","NGC 1976"],"aliases":["Great Orion Nebula"],
               "catalogs":["messier"],"raHours":5.5879111,"decDegrees":-5.3896667,"type":"nebula",
               "subType":"Emission Nebula","sizeArcmin":{"major":90.0,"minor":60.0},"frameArcmin":123}]}
            """,
        ).fetchDeepSkyObjects()

        assertEquals(
            listOf(
                NetworkDeepSkyObject(
                    "m42", "Orion Nebula", 5.5879111, -5.3896667, "nebula", "Emission Nebula",
                    designations = listOf("M 42", "NGC 1976"),
                    aliases = listOf("Great Orion Nebula"),
                    catalogs = listOf("messier"),
                    sizeArcmin = NetworkSize(90.0, 60.0),
                    frameArcmin = 123,
                ),
            ),
            result,
        )
    }

    @Test
    fun anotherFormatVersionIsRefused() = runTest {
        assertFailsWith<SerializationException> {
            dataSource("""{"version":3,"objects":[]}""").fetchDeepSkyObjects()
        }
    }

    @Test
    fun errorStatusThrows() = runTest {
        assertFailsWith<ResponseException> {
            dataSource("", HttpStatusCode.NotFound).fetchDeepSkyObjects()
        }
    }
}
