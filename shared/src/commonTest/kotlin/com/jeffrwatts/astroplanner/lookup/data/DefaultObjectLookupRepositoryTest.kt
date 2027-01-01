package com.jeffrwatts.astroplanner.lookup.data

import com.jeffrwatts.astroplanner.core.appcheck.AppCheckTokenSource
import com.jeffrwatts.astroplanner.core.appcheck.NoAppCheckTokenSource
import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import com.jeffrwatts.astroplanner.core.coroutines.RecordingDispatcher
import com.jeffrwatts.astroplanner.core.coroutines.recordingDispatchers
import com.jeffrwatts.astroplanner.core.crashreporting.ErrorReporter
import com.jeffrwatts.astroplanner.core.crashreporting.HandledFailure
import com.jeffrwatts.astroplanner.core.network.createHttpClient
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.lookup.data.network.KtorObjectLookupNetworkDataSource
import com.jeffrwatts.astroplanner.lookup.model.LookupResult
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.errors.IOException
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import com.jeffrwatts.astroplanner.lookup.data.network.NetworkResolvedObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class DefaultObjectLookupRepositoryTest {
    private var requestedUrl: String? = null
    private var installId: String? = null
    private var appCheckHeader: String? = null
    private var sentAppCheckHeader = false

    private fun repository(
        status: HttpStatusCode = HttpStatusCode.OK,
        body: String = FOUND,
        appCheck: AppCheckTokenSource = NoAppCheckTokenSource,
        errors: ErrorReporter = ErrorReporter { },
        dispatchers: AppDispatchers = AppDispatchers.Platform,
    ) = DefaultObjectLookupRepository(
        KtorObjectLookupNetworkDataSource(
            createHttpClient(
                MockEngine { request ->
                    requestedUrl = request.url.toString()
                    installId = request.headers["X-Install-Id"]
                    appCheckHeader = request.headers["X-Firebase-AppCheck"]
                    sentAppCheckHeader = request.headers.contains("X-Firebase-AppCheck")
                    respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
                },
            ),
            dispatchers = dispatchers,
            appCheck = appCheck,
            baseUrl = "https://lookup.test",
            installId = "3f1c2a9e-8b7d-4c6a-9e2f-1a2b3c4d5e6f",
        ),
        errors = errors,
    )

    /** ADR 0041: the reply is decoded off the caller's thread, which in the app is the main thread. */
    @Test
    fun decodesOnTheDefaultDispatcher() = runTest {
        val recording = RecordingDispatcher()
        repository(dispatchers = recordingDispatchers(recording)).lookUp("M 31")
        assertTrue(recording.dispatches > 0, "decoded on the caller's thread")
    }

    @Test
    fun foundObjectIsMappedForTheApp() = runTest {
        val result = assertIs<LookupResult.Found>(repository().lookUp(" Arp 273 "))
        assertEquals("https://lookup.test/v1/objects/resolve?name=Arp+273", requestedUrl)
        assertEquals("3f1c2a9e-8b7d-4c6a-9e2f-1a2b3c4d5e6f", installId)
        with(result.obj) {
            assertEquals("UGC 1810", designation)
            assertEquals(listOf("Arp 273"), otherNames)
            assertEquals(35.3696 / 15, rightAscensionHours, 1e-9)
            assertEquals(ObjectType.GALAXY, type)
            assertEquals("Interacting Galaxies", subType)
            assertEquals("Andromeda", constellation)
            assertNull(catalogId)
            assertEquals(30, frameArcmin, "the frame its pictures are made at (backend ADR 0006)")
        }
    }

    @Test
    fun constellationUsesTheIauSpelling() {
        // IC 342, in Camelopardalis, which Astronomy Engine spells "Camelopardis".
        val found = NetworkResolvedObject("IC 342", emptyList(), 56.702, 68.096, "galaxy", "Spiral Galaxy", source = "openngc").toFoundObject()
        assertEquals("Camelopardalis", found.constellation)
    }

    @Test
    fun appCheckTokenIsSentWhenThereIsOne() = runTest {
        val tokens = object : AppCheckTokenSource {
            override suspend fun token() = "token-from-play-integrity"
        }
        repository(appCheck = tokens).lookUp("Arp 273")
        assertEquals("token-from-play-integrity", appCheckHeader)
    }

    @Test
    fun lookupGoesWithoutAppCheckHeaderWhenThereIsNoToken() = runTest {
        assertIs<LookupResult.Found>(repository().lookUp("Arp 273"))
        assertEquals(false, sentAppCheckHeader)
    }

    @Test
    fun statusCodesMapToResults() = runTest {
        assertEquals(LookupResult.NotFound, repository(HttpStatusCode.NotFound, """{"status":"notFound"}""").lookUp("Notreal"))
        assertEquals(LookupResult.InvalidName, repository(HttpStatusCode.BadRequest, """{"error":"x"}""").lookUp("x"))
        assertEquals(LookupResult.TooManyLookups, repository(HttpStatusCode.TooManyRequests, """{"error":"x"}""").lookUp("x"))
        assertEquals(LookupResult.Unavailable, repository(HttpStatusCode.ServiceUnavailable, """{"status":"unavailable"}""").lookUp("x"))
        assertEquals(LookupResult.Unavailable, repository(HttpStatusCode.Forbidden, "<html/>").lookUp("x"))
        assertEquals(LookupResult.Unavailable, repository(body = "not json").lookUp("x"))
    }

    @Test
    fun refusalsAreReportedAsAppCheckAndOtherServiceFailuresAsTheService() = runTest {
        val reported = mutableListOf<String>()
        val errors = ErrorReporter { reported += (it as HandledFailure).key }
        repository(HttpStatusCode.Unauthorized, "", errors = errors).lookUp("x")
        repository(HttpStatusCode.ServiceUnavailable, """{"status":"unavailable"}""", errors = errors).lookUp("x")
        repository(body = "not json", errors = errors).lookUp("x")
        repository(HttpStatusCode.NotFound, """{"status":"not_found"}""", errors = errors).lookUp("x")
        assertEquals(listOf("appcheck.refused/http_401", "lookup.service/http_503", "lookup.service/unreadable"), reported)
    }

    @Test
    fun noConnectionIsOffline() = runTest {
        val offline = DefaultObjectLookupRepository(
            KtorObjectLookupNetworkDataSource(createHttpClient(MockEngine { throw IOException("no route") }), AppDispatchers.Platform, NoAppCheckTokenSource, baseUrl = "https://lookup.test"),
        )
        assertEquals(LookupResult.Offline, offline.lookUp("M31"))
    }

    private fun failing(vararg failures: Throwable?, reported: MutableList<Throwable>): Pair<DefaultObjectLookupRepository, () -> Int> {
        var calls = 0
        val engine = MockEngine { request ->
            val failure = failures.getOrNull(calls++)
            if (failure != null) throw failure
            respond(FOUND, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val repository = DefaultObjectLookupRepository(
            KtorObjectLookupNetworkDataSource(createHttpClient(engine), AppDispatchers.Platform, NoAppCheckTokenSource, baseUrl = "https://lookup.test"),
            errors = { reported += it },
        )
        return repository to { calls }
    }

    @Test
    fun droppedConnectionIsTriedOnceMoreAndReported() = runTest {
        val reported = mutableListOf<Throwable>()
        val (repository, calls) = failing(IOException("unexpected end of stream"), null, reported = reported)
        assertIs<LookupResult.Found>(repository.lookUp("M90"))
        assertEquals(2, calls())
        assertEquals(listOf("unexpected end of stream"), reported.map { it.message })
    }

    @Test
    fun twoDroppedConnectionsAreOffline() = runTest {
        val reported = mutableListOf<Throwable>()
        val (repository, calls) = failing(IOException("reset"), IOException("reset"), reported = reported)
        assertEquals(LookupResult.Offline, repository.lookUp("M90"))
        assertEquals(2, calls())
        assertEquals(2, reported.size)
    }

    @Test
    fun timeoutsAreNotRetriedAndCountAsUnavailable() = runTest {
        for (timeout in listOf(SocketTimeoutException("read timed out"), HttpRequestTimeoutException("https://lookup.test", 30_000))) {
            val reported = mutableListOf<Throwable>()
            val (repository, calls) = failing(timeout, reported = reported)
            assertEquals(LookupResult.Unavailable, repository.lookUp("M90"), timeout.toString())
            assertEquals(1, calls())
            assertEquals(1, reported.size)
        }
    }

    @Test
    fun emptyOrOverlongNamesNeverLeaveThePhone() = runTest {
        val repository = repository()
        assertEquals(LookupResult.InvalidName, repository.lookUp("   "))
        assertEquals(LookupResult.InvalidName, repository.lookUp("x".repeat(65)))
        assertNull(requestedUrl)
    }

    private companion object {
        const val FOUND = """{"status":"found","obj":{"mainId":"UGC 1810","names":["Arp 273","UGC 1810"],"raDegrees":35.3696,"decDegrees":39.3756,
            "type":"galaxy","subType":"Interacting Galaxies","sourceType":"IG","source":"sesame","catalogId":null,"frameArcmin":30},"cached":false,"message":null}"""
    }
}
