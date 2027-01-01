package com.jeffrwatts.astroplanner.campaigns.data.network

import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import com.jeffrwatts.astroplanner.core.coroutines.RecordingDispatcher
import com.jeffrwatts.astroplanner.core.coroutines.recordingDispatchers
import com.jeffrwatts.astroplanner.core.network.createHttpClient
import com.jeffrwatts.astroplanner.photometry.data.network.PHOTOMETRY_BASE_URL
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class KtorCampaignNetworkDataSourceTest {
    private fun dataSource(body: String, dispatchers: AppDispatchers = AppDispatchers.Platform) = KtorCampaignNetworkDataSource(
        createHttpClient(
            MockEngine { request ->
                if (request.url.toString() == "$PHOTOMETRY_BASE_URL/campaigns.json") {
                    respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                } else {
                    respond("", HttpStatusCode.NotFound)
                }
            },
        ),
        dispatchers,
    )

    /** ADR 0041: the reply is decoded off the caller's thread, which in the app is the main thread. */
    @Test
    fun decodesOnTheDefaultDispatcher() = runTest {
        val recording = RecordingDispatcher()
        dataSource(FILE, recordingDispatchers(recording)).fetchCampaigns()
        assertTrue(recording.dispatches > 0, "decoded on the caller's thread")
    }

    @Test
    fun readsCampaignsAndTheirTargets() = runTest {
        val file = dataSource(FILE).fetchCampaigns()
        assertEquals("2026-12-28T11:00:05Z", file.fetchedAt)
        val c = file.campaigns.single()
        assertEquals(926, c.id)
        assertNull(c.endDate, "open-ended")
        assertEquals(listOf("vsx20866", null), c.targets.map { it.id })
        assertEquals("V0380 Oph", c.targets[0].vsxName)
    }

    @Test
    fun aLaterFormatIsRefused() = runTest {
        assertFailsWith<SerializationException> { dataSource(FILE.replace("\"version\":1", "\"version\":2")).fetchCampaigns() }
    }

    private companion object {
        const val FILE = """{"version":1,"fetchedAt":"2026-12-28T11:00:05Z","credits":[{"source":"AAVSO Observing Campaigns","url":"https://www.aavso.org/observing-campaigns"}],
            "campaigns":[{"id":926,"title":"Monitoring Cataclysmic Variables","abstract":"…","startDate":"2026-05-13","requestedDataTypes":"Photometry",
            "targets":[{"name":"V380 Oph","id":"vsx20866","vsxName":"V0380 Oph","raHours":17.8371173,"decDegrees":6.09147,"vsxOid":20866,"futureField":1},{"name":"Unknown 1"}]}]}"""
    }
}
