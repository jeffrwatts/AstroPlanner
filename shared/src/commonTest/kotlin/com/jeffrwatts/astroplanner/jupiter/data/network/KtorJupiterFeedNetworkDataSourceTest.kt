package com.jeffrwatts.astroplanner.jupiter.data.network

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

class KtorJupiterFeedNetworkDataSourceTest {

    private fun dataSource(body: String, status: HttpStatusCode = HttpStatusCode.OK): KtorJupiterFeedNetworkDataSource {
        val engine = MockEngine { request ->
            assertEquals(JUPITER_FEED_URL, request.url.toString())
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        return KtorJupiterFeedNetworkDataSource(createHttpClient(engine))
    }

    @Test
    fun parsesTheRedSpotAndIgnoresUnknownFields() = runTest {
        val feed = dataSource(
            """
            {"version":1,"greatRedSpot":{"systemIILongitudeDegrees":91.0,"epoch":"2026-06-01",
             "driftDegreesPerMonth":1.75,"source":"JUPOS","uncertainty":2}}
            """,
        ).fetchFeed()

        assertEquals(NetworkJupiterFeed(NetworkRedSpot(91.0, "2026-06-01", 1.75)), feed)
    }

    @Test
    fun errorStatusThrows() = runTest {
        assertFailsWith<ResponseException> { dataSource("", HttpStatusCode.NotFound).fetchFeed() }
    }
}
