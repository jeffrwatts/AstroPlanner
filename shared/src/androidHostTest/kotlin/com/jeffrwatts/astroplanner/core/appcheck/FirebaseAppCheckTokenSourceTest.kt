package com.jeffrwatts.astroplanner.core.appcheck

import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseException
import com.jeffrwatts.astroplanner.core.crashreporting.ErrorReporter
import com.jeffrwatts.astroplanner.core.crashreporting.HandledFailure
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class FirebaseAppCheckTokenSourceTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val reported = mutableListOf<HandledFailure>()
    private val errors = ErrorReporter { (it as? HandledFailure)?.let(reported::add) }

    private fun source(fetch: suspend () -> String?) =
        FirebaseAppCheckTokenSource(context, errors, isConfigured = { true }, fetchToken = fetch)

    @Test
    fun aRefusedAttestationIsReportedWithAStableReason() = runTest {
        val failure = FirebaseException("Error returned from API. code: 403 body: App attestation failed.")
        val token = source { throw RuntimeException("wrapper", failure) }.token()

        assertNull(token)
        val report = reported.single()
        assertEquals("appcheck.token", report.feature)
        assertEquals("http_403", report.reason)
        assertEquals("play_integrity", report.details["provider"])
        assertTrue("playServicesVersion" in report.details && "playServicesStatus" in report.details)
    }

    @Test
    fun otherFailuresUseFixedReasons() = runTest {
        source { throw FirebaseException("no status here") }.token()
        source { throw IllegalStateException("boom") }.token()

        assertEquals(listOf("firebase", "unknown"), reported.map { it.reason })
    }

    @Test
    fun aTokenIsReturnedWithoutReport() = runTest {
        assertEquals("abc", source { "abc" }.token())
        assertTrue(reported.isEmpty())
    }
}
