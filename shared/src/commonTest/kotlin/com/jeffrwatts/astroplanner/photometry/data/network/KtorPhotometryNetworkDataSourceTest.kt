package com.jeffrwatts.astroplanner.photometry.data.network

import com.jeffrwatts.astroplanner.core.network.createHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import com.jeffrwatts.astroplanner.core.appcheck.NoAppCheckTokenSource
import com.jeffrwatts.astroplanner.lookup.data.network.LOOKUP_SERVICE_URL
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class KtorPhotometryNetworkDataSourceTest {

    private fun dataSource(body: String): KtorPhotometryNetworkDataSource {
        val engine = MockEngine { request ->
            assertEquals(PHOTOMETRY_URL, request.url.toString())
            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        return KtorPhotometryNetworkDataSource(createHttpClient(engine))
    }

    @Test
    fun parsesAVariableAndAField() = runTest {
        val targets = dataSource(SAMPLE).fetchTargets()

        assertEquals(listOf("mpuma", "sa98"), targets.map { it.id })
        val mp = targets[0]
        assertEquals(0.0712805, mp.periodDays)
        assertEquals("max", mp.epochKind)
        assertEquals(listOf(NetworkBand("V", 10.927, 0.05)), mp.comparisonStars.single().bands)
        assertEquals(null, targets[1].periodDays)
    }

    @Test
    fun readsTheVariableListFromItsOwnPath() = runTest {
        // A line of the published file, as photometry/out/variables.json writes it.
        val body = """{"version":1,"vsxVersion":"2026-10-18","credits":[],"variables":[
            {"id":"vsx195","vsxOid":195,"name":"GM And","raHours":0.001014,"decDegrees":35.36286,"variableType":"RRAB","magnitudeBright":12.43,"magnitudeFaint":13.3,"magnitudeBand":"V","periodDays":0.7067585,"periodUncertaintyDays":5.0E-8,"epochHjd":2452925.656,"epochKind":"max"}]}"""
        val engine = MockEngine { request ->
            assertEquals(VARIABLE_LIST_URL, request.url.toString())
            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val file = KtorPhotometryNetworkDataSource(createHttpClient(engine)).fetchVariableList()

        assertEquals("2026-10-18", file.vsxVersion)
        assertEquals("GM And", file.variables.single().name)
        assertEquals(5e-8, file.variables.single().periodUncertaintyDays)
    }

    @Test
    fun aStarIsPreparingThenReady() = runTest {
        var ready = false
        val engine = MockEngine { request ->
            assertEquals("$LOOKUP_SERVICE_URL/v1/photometry/stars/vsx136545", request.url.toString())
            assertEquals("POST", request.method.value)
            if (!ready) {
                respond("""{"status":"preparing","retryAfterSeconds":60}""", HttpStatusCode.Accepted, headersOf(HttpHeaders.ContentType, "application/json"))
            } else {
                respond(
                    """{"version":1,"fetchedAt":"2027-01-15","credits":[],"star":${starJson()}}""",
                    HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }
        }
        val source = KtorPreparedStarNetworkDataSource(createHttpClient(engine), NoAppCheckTokenSource)

        assertEquals(PreparedStarReply.Preparing(60), source.requestStar("vsx136545"))
        ready = true
        val file = (source.requestStar("vsx136545") as PreparedStarReply.Ready).file
        assertEquals("2027-01-15", file.fetchedAt)
        assertEquals("X43505SJB", file.star.chartId)
        assertEquals(1, file.star.comparisonStars.size)
    }

    /** MP UMa from [SAMPLE], as the backend writes a star. */
    private fun starJson(): String {
        val objects = kotlinx.serialization.json.Json.parseToJsonElement(SAMPLE).jsonObject.getValue("objects").jsonArray
        return objects.first().toString()
    }

    @Test
    fun anotherFormatVersionIsRefused() = runTest {
        assertFailsWith<SerializationException> { dataSource("""{"version":2,"objects":[]}""").fetchTargets() }
    }

    companion object {
        val SAMPLE = """
            {"version":1,"credits":[{"source":"AAVSO VSP","url":"https://apps.aavso.org/vsp/"}],"objects":[
              {"id":"mpuma","name":"MP UMa","kind":"variable","raHours":11.3437978,"decDegrees":39.35017,"frameArcmin":30,
               "auid":"000-BFQ-621","vsxOid":136545,"variableType":"DSCT","magnitudeBright":11.74,"magnitudeFaint":11.85,
               "magnitudeBand":"V","periodDays":0.0712805,"periodUncertaintyDays":5.0E-8,"epochHjd":2456824.769,"epochKind":"max",
               "chartId":"X43505SJB","chartFovArcmin":120,"chartMagLimit":15.0,
               "comparisonStars":[{"auid":"000-BQM-263","raHours":11.3575167,"decDegrees":39.500833,"label":"109",
                 "bands":[{"band":"V","mag":10.927,"error":0.05}]}]},
              {"id":"sa98","name":"SA 98","kind":"standard_field","raHours":6.8666667,"decDegrees":-0.33,"frameArcmin":30,
               "chartId":"X43505SJE","chartFovArcmin":30,"chartMagLimit":16.0,"comparisonStars":[]}]}
        """.trimIndent()
    }
}
