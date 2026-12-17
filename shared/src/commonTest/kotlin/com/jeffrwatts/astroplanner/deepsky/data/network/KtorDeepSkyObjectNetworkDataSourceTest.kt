package com.jeffrwatts.astroplanner.deepsky.data.network

import com.jeffrwatts.astroplanner.core.network.createHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.ResponseException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class KtorDeepSkyObjectNetworkDataSourceTest {

    private fun dataSource(body: String, status: HttpStatusCode = HttpStatusCode.OK): KtorDeepSkyObjectNetworkDataSource {
        val engine = MockEngine { request ->
            assertEquals(DSO_FEED_URL, request.url.toString())
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        return KtorDeepSkyObjectNetworkDataSource(createHttpClient(engine))
    }

    @Test
    fun parsesFeedEntries() = runTest {
        val result = dataSource(
            """
            [{"displayName":"Bode's and Cigar Galaxies","objectId":"m81m82","ra":9.9330533,
              "dec":69.3292,"type":"galaxy","subType":"Galaxy Group","constellation":"Ursa Major"}]
            """,
        ).fetchDeepSkyObjects()

        assertEquals(
            listOf(
                NetworkDeepSkyObject(
                    objectId = "m81m82",
                    displayName = "Bode's and Cigar Galaxies",
                    ra = 9.9330533,
                    dec = 69.3292,
                    type = "galaxy",
                    subType = "Galaxy Group",
                    constellation = "Ursa Major",
                ),
            ),
            result,
        )
    }

    @Test
    fun constellationIsOptionalAndUnknownFieldsAreIgnored() = runTest {
        val result = dataSource(
            """[{"displayName":"X","objectId":"x","ra":1.0,"dec":2.0,"type":"nebula","subType":"S","addedLater":true}]""",
        ).fetchDeepSkyObjects()

        assertNull(result.single().constellation)
    }

    @Test
    fun errorStatusThrows() = runTest {
        assertFailsWith<ResponseException> {
            dataSource("", HttpStatusCode.NotFound).fetchDeepSkyObjects()
        }
    }
}
