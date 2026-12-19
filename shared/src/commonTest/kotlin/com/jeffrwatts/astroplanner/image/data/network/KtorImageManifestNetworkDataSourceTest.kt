package com.jeffrwatts.astroplanner.image.data.network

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

class KtorImageManifestNetworkDataSourceTest {

    private fun dataSource(body: String, status: HttpStatusCode = HttpStatusCode.OK): KtorImageManifestNetworkDataSource {
        val engine = MockEngine { request ->
            assertEquals(IMAGE_MANIFEST_URL, request.url.toString())
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        return KtorImageManifestNetworkDataSource(createHttpClient(engine))
    }

    @Test
    fun parsesPhotosWithRegionsAndCrops() = runTest {
        val result = dataSource(
            """
            [{"objectId":"ngc7000","cloudinaryId":"island-skies-astro/na","title":"North America",
              "thumbnailCrops":[{"objectId":"ic5070","x":0.8,"y":0.45,"size":0.25}]},
             {"objectId":"ngc6960","region":"western","cloudinaryId":"island-skies-astro/veil-w"}]
            """,
        ).fetchImages()

        assertEquals(
            listOf(
                NetworkImage(
                    objectId = "ngc7000",
                    cloudinaryId = "island-skies-astro/na",
                    thumbnailCrops = listOf(NetworkThumbnailCrop("ic5070", 0.8, 0.45, 0.25)),
                ),
                NetworkImage(objectId = "ngc6960", region = "western", cloudinaryId = "island-skies-astro/veil-w"),
            ),
            result,
        )
    }

    @Test
    fun photoWithoutAnObjectParses() = runTest {
        val result = dataSource("""[{"cloudinaryId":"island-skies-astro/widefield"}]""").fetchImages()

        assertEquals(listOf(NetworkImage(cloudinaryId = "island-skies-astro/widefield")), result)
    }

    @Test
    fun errorStatusThrows() = runTest {
        assertFailsWith<ResponseException> {
            dataSource("", HttpStatusCode.NotFound).fetchImages()
        }
    }
}
