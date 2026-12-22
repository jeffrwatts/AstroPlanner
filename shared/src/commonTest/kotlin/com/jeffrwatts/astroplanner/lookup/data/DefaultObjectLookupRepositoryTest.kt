package com.jeffrwatts.astroplanner.lookup.data

import com.jeffrwatts.astroplanner.core.network.createHttpClient
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.lookup.data.network.KtorObjectLookupNetworkDataSource
import com.jeffrwatts.astroplanner.lookup.model.LookupResult
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.errors.IOException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class DefaultObjectLookupRepositoryTest {
    private var requestedUrl: String? = null
    private var installId: String? = null

    private fun repository(status: HttpStatusCode = HttpStatusCode.OK, body: String = FOUND) = DefaultObjectLookupRepository(
        KtorObjectLookupNetworkDataSource(
            createHttpClient(
                MockEngine { request ->
                    requestedUrl = request.url.toString()
                    installId = request.headers["X-Install-Id"]
                    respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
                },
            ),
            baseUrl = "https://lookup.test",
            installId = "3f1c2a9e-8b7d-4c6a-9e2f-1a2b3c4d5e6f",
        ),
    )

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
        }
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
    fun noConnectionIsOffline() = runTest {
        val offline = DefaultObjectLookupRepository(
            KtorObjectLookupNetworkDataSource(createHttpClient(MockEngine { throw IOException("no route") }), baseUrl = "https://lookup.test"),
        )
        assertEquals(LookupResult.Offline, offline.lookUp("M31"))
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
            "type":"galaxy","subType":"Interacting Galaxies","sourceType":"IG","source":"sesame","catalogId":null},"cached":false,"message":null}"""
    }
}
