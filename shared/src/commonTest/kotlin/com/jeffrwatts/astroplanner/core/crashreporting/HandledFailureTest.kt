package com.jeffrwatts.astroplanner.core.crashreporting

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ServerResponseException
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HandledFailureTest {

    @Test
    fun eachFailureIsSentOncePerLaunchAndRepeatsOnlyNoted() {
        val sent = mutableListOf<String>()
        val repeats = mutableListOf<String>()
        val reporter = OncePerLaunch(send = { sent += it.message.orEmpty() }, repeated = { repeats += it.key })

        reporter.report(HandledFailure("photometry.preparation", "slow", subject = "000-bbb-111"))
        reporter.report(HandledFailure("photometry.preparation", "slow", subject = "000-bbb-111"))
        reporter.report(HandledFailure("photometry.preparation", "slow", subject = "000-ccc-222"))
        reporter.report(IllegalStateException("plain"))
        reporter.report(IllegalStateException("plain"))

        assertEquals(
            listOf("photometry.preparation: slow 000-bbb-111", "photometry.preparation: slow 000-ccc-222", "plain", "plain"),
            sent,
        )
        assertEquals(listOf("photometry.preparation/slow/000-bbb-111"), repeats)
    }

    @Test
    fun aLostConnectionIsNoFaultButStatusesAndBadFilesAre() = runTest {
        assertNull(downloadFailureReason(IOException("no route")))
        assertNull(downloadFailureReason(HttpRequestTimeoutException("https://example.test", 1000)))
        assertEquals("unreadable", downloadFailureReason(SerializationException("bad")))
        assertEquals("unexpected", downloadFailureReason(IllegalStateException("odd")))

        val client = HttpClient(MockEngine { respond("", HttpStatusCode.Forbidden) }) { expectSuccess = true }
        val refused = assertFailsWith<ClientRequestException> { client.get("https://example.test/file.json") }
        assertEquals("http_403", downloadFailureReason(refused))
    }

    @Test
    fun aTransientGatewayErrorIsNoFaultButOtherServerErrorsAre() = runTest {
        listOf(HttpStatusCode.BadGateway, HttpStatusCode.ServiceUnavailable, HttpStatusCode.GatewayTimeout).forEach { status ->
            val client = HttpClient(MockEngine { respond("", status) }) { expectSuccess = true }
            val failed = assertFailsWith<ServerResponseException> { client.get("https://example.test/file.json") }
            assertNull(downloadFailureReason(failed), "${status.value}")
        }
        val broken = HttpClient(MockEngine { respond("", HttpStatusCode.InternalServerError) }) { expectSuccess = true }
        assertEquals("http_500", downloadFailureReason(assertFailsWith<ServerResponseException> { broken.get("https://example.test/file.json") }))
        val missing = HttpClient(MockEngine { respond("", HttpStatusCode.NotFound) }) { expectSuccess = true }
        assertEquals("http_404", downloadFailureReason(assertFailsWith<ClientRequestException> { missing.get("https://example.test/file.json") }))
    }

    @Test
    fun aReportedCauseKeepsNoPositionSearchOrResponseText() = runTest {
        val client = HttpClient(MockEngine { respond("""{"reason":"Daily API request limit exceeded near Kona"}""", HttpStatusCode.TooManyRequests) }) {
            expectSuccess = true
        }
        val refused = assertFailsWith<ClientRequestException> {
            client.get("https://api.open-meteo.com/v1/forecast?latitude=19.6400&longitude=-155.9969&timezone=auto")
        }

        val cause = HandledFailure("site.point_details", "http_429", cause = refused).cause

        assertIs<ReportedCause>(cause)
        val reported = cause.message.orEmpty()
        assertTrue(reported.startsWith("ClientRequestException: "), reported)
        assertTrue("https://api.open-meteo.com/v1/forecast" in reported, reported)
        assertTrue("429" in reported, reported)
        listOf("latitude", "19.64", "155.99", "Kona", "Daily").forEach { assertFalse(it in reported, "$it in $reported") }
    }

    @Test
    fun aReportedCauseDropsTheFileTextAndKeepsTheChainsTypes() {
        val unreadable = IllegalStateException(
            "restore failed",
            SerializationException("Unexpected JSON token at offset 40: expected number at path: \$.sites[0].latitude\nJSON input: {\"sites\":[{\"name\":\"Home\",\"latitude\":19.6400}]}"),
        )

        val cause = HandledFailure("backup.read", "unreadable", cause = unreadable).cause

        assertIs<ReportedCause>(cause)
        assertEquals("IllegalStateException: restore failed", cause.message)
        val inner = assertIs<ReportedCause>(cause.cause)
        assertEquals("SerializationException: Unexpected JSON token at offset 40: expected number at path: \$.sites[0].latitude", inner.message)
    }

    @Test
    fun anErrorMessageLosesQueriesAndPreciseNumbers() {
        assertEquals("GET https://example.test/v1/x failed", "GET https://example.test/v1/x?q=Mauna+Kea&near=19.82,-155.47 failed".withoutPersonalData())
        assertEquals("at # #", "at 19.8206 -155.4681".withoutPersonalData())
        assertEquals("version 2.5 of 3", "version 2.5 of 3".withoutPersonalData())
        assertEquals(200, "x".repeat(500).withoutPersonalData().length)
    }

    @Test
    fun openMeteosDailyLimitIsNeverReported() {
        val limit = HandledFailure("site.point_details", "http_429")
        assertFalse(isReportedFrom(limit, onTestDevice = false))
        assertFalse(isReportedFrom(limit, onTestDevice = true))
    }

    @Test
    fun onlyAppCheckIsQuietOnTestDevices() {
        val quiet = listOf(
            HandledFailure("appcheck.token", "http_403"),
            HandledFailure("appcheck.refused", "http_401"),
        )
        quiet.forEach {
            assertFalse(isReportedFrom(it, onTestDevice = true), it.key)
            assertTrue(isReportedFrom(it, onTestDevice = false), it.key)
        }
        assertTrue(isReportedFrom(HandledFailure("site.point_details", "http_500"), onTestDevice = true))
        assertTrue(isReportedFrom(HandledFailure("feed.catalog", "http_429"), onTestDevice = true))
        assertTrue(isReportedFrom(HandledFailure("lookup.service", "http_500"), onTestDevice = true))
    }
}
