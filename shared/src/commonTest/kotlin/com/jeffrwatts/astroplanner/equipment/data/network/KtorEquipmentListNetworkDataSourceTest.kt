package com.jeffrwatts.astroplanner.equipment.data.network

import com.jeffrwatts.astroplanner.core.coroutines.RecordingDispatcher
import com.jeffrwatts.astroplanner.core.coroutines.recordingDispatchers
import com.jeffrwatts.astroplanner.core.network.createHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KtorEquipmentListNetworkDataSourceTest {

    /** ADR 0041: the reply is decoded off the caller's thread, which in the app is the main thread. */
    @Test
    fun decodesOnTheDefaultDispatcher() = runTest {
        val recording = RecordingDispatcher()
        val engine = MockEngine { request ->
            assertEquals(EQUIPMENT_LIST_URL, request.url.toString())
            respond(
                """{"version":1,"released":"2026-12-28","telescopes":[],"cameras":[],"smartTelescopes":[]}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val list = KtorEquipmentListNetworkDataSource(createHttpClient(engine), recordingDispatchers(recording)).fetchList()

        assertEquals("2026-12-28", list.released)
        assertTrue(recording.dispatches > 0, "decoded on the caller's thread")
    }
}
