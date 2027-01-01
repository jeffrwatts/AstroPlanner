package com.jeffrwatts.astroplanner.photometry.data.network

import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import com.jeffrwatts.astroplanner.core.coroutines.RecordingDispatcher
import com.jeffrwatts.astroplanner.core.coroutines.recordingDispatchers
import com.jeffrwatts.astroplanner.core.network.createHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.ServerResponseException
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

class KtorPhotometryNetworkDataSourceTest {

    /** Answers [files] by URL; 404 for anything else, as the bucket does. */
    private fun dataSource(vararg files: Pair<String, String>, status: HttpStatusCode = HttpStatusCode.OK, dispatchers: AppDispatchers = AppDispatchers.Platform): KtorPhotometryNetworkDataSource {
        val byUrl = files.toMap()
        val engine = MockEngine { request ->
            val body = byUrl[request.url.toString()]
            if (body == null) {
                respond("<Error><Code>NoSuchKey</Code></Error>", HttpStatusCode.NotFound)
            } else {
                respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
            }
        }
        return KtorPhotometryNetworkDataSource(createHttpClient(engine), dispatchers)
    }

    /** ADR 0041: the reply is decoded off the caller's thread, which in the app is the main thread. */
    @Test
    fun decodesOnTheDefaultDispatcher() = runTest {
        val recording = RecordingDispatcher()
        val source = dataSource("$PHOTOMETRY_BASE_URL/index.json" to INDEX, "$PHOTOMETRY_BASE_URL/stars/vsx136545.json" to STAR_FILE, dispatchers = recordingDispatchers(recording))
        source.fetchIndex()
        val afterIndex = recording.dispatches
        assertTrue(afterIndex > 0, "index decoded on the caller's thread")
        source.fetchTargetFile("vsx136545", "variable")
        assertTrue(recording.dispatches > afterIndex, "target file decoded on the caller's thread")
        assertTrue(recording.dispatches > 0, "decoded on the caller's thread")
    }

    @Test
    fun readsTheIndexWithBothKinds() = runTest {
        val file = dataSource("$PHOTOMETRY_BASE_URL/index.json" to INDEX).fetchIndex()

        assertEquals("2026-10-18", file.vsxVersion)
        assertEquals(listOf("vsx136545", "sa95"), file.targets.map { it.id })
        assertEquals(5e-8, file.targets[0].periodUncertaintyDays)
        assertEquals(30, file.targets[0].frameArcmin)
        assertEquals("standard_field", file.targets[1].kind)
        assertNull(file.targets[1].periodDays)
    }

    @Test
    fun aVariablesFileIsUnderStarsAndAFieldsUnderFields() = runTest {
        val source = dataSource(
            "$PHOTOMETRY_BASE_URL/stars/vsx136545.json" to STAR_FILE,
            "$PHOTOMETRY_BASE_URL/fields/sa95.json" to FIELD_FILE,
        )

        val star = source.fetchTargetFile("vsx136545", "variable")!!
        assertEquals("2027-01-15", star.fetchedAt)
        assertEquals("X43505SJB", star.star.chartId)
        assertEquals(listOf(NetworkBand("V", 10.927, 0.05)), star.star.comparisonStars.single().bands)
        assertEquals("X43505WKB", source.fetchTargetFile("sa95", "standard_field")!!.star.chartId)
    }

    @Test
    fun aFileNotThereYetIsNull() = runTest {
        assertNull(dataSource().fetchTargetFile("vsx1", "variable"))
    }

    @Test
    fun aServerErrorIsNotTakenForAMissingFile() = runTest {
        val source = dataSource("$PHOTOMETRY_BASE_URL/stars/vsx1.json" to "{}", status = HttpStatusCode.ServiceUnavailable)
        assertFailsWith<ServerResponseException> { source.fetchTargetFile("vsx1", "variable") }
    }

    @Test
    fun anotherFormatVersionIsRefused() = runTest {
        val source = dataSource("$PHOTOMETRY_BASE_URL/index.json" to """{"version":2,"vsxVersion":"x","targets":[]}""")
        assertFailsWith<SerializationException> { source.fetchIndex() }
    }

    companion object {
        /** Two lines of the published index, as the backend writes them. */
        val INDEX = """
            {"version":1,"vsxVersion":"2026-10-18","credits":[],"targets":[
              {"id":"vsx136545","kind":"variable","name":"MP UMa","raHours":11.343798,"decDegrees":39.35017,"frameArcmin":30,"vsxOid":136545,"variableType":"DSCT","magnitudeBright":11.74,"magnitudeFaint":11.85,"magnitudeBand":"V","periodDays":0.0712805,"periodUncertaintyDays":5.0E-8,"epochHjd":2456824.769,"epochKind":"max"},
              {"id":"sa95","kind":"standard_field","name":"SA 95","raHours":3.9033333,"decDegrees":0.2,"frameArcmin":60}
            ]}
        """.trimIndent()

        val STAR_FILE = """
            {"version":1,"fetchedAt":"2027-01-15","credits":[],"star":
              {"id":"vsx136545","name":"MP UMa","kind":"variable","raHours":11.3437978,"decDegrees":39.35017,"frameArcmin":30,
               "auid":"000-BFQ-621","chartId":"X43505SJB","chartFovArcmin":180,"chartMagLimit":15.0,
               "comparisonStars":[{"auid":"000-BQM-263","raHours":11.3575167,"decDegrees":39.500833,"label":"109",
                 "bands":[{"band":"V","mag":10.927,"error":0.05}]}]}}
        """.trimIndent()

        val FIELD_FILE = """
            {"version":1,"fetchedAt":"2026-12-25","credits":[],"star":
              {"id":"sa95","name":"SA 95","kind":"standard_field","raHours":3.9033333,"decDegrees":0.2,"frameArcmin":60,
               "chartId":"X43505WKB","chartFovArcmin":60,"chartMagLimit":16.0,"comparisonStars":[]}}
        """.trimIndent()
    }
}
