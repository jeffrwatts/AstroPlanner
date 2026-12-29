package com.jeffrwatts.astroplanner.core.crashreporting

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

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
}
