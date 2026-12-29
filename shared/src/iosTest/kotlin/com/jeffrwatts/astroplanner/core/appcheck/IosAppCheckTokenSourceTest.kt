package com.jeffrwatts.astroplanner.core.appcheck

import com.jeffrwatts.astroplanner.core.crashreporting.HandledFailure
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class IosAppCheckTokenSourceTest {
    private class FakeTokens(
        private val token: String?,
        private val errorCode: String? = null,
        private val errorMessage: String? = null,
    ) : IosAppCheckTokens {
        var calls = 0
        override fun fetchToken(onResult: (String?, String?, String?) -> Unit) {
            calls++
            onResult(token, errorCode, errorMessage)
        }
    }

    @Test
    fun theAppsTokenIsPassedOn() = runTest {
        val tokens = FakeTokens("attested")
        val reported = mutableListOf<Throwable>()
        assertEquals("attested", IosAppCheckTokenSource(tokens, errors = { reported += it }).token())
        assertEquals(1, tokens.calls)
        assertTrue(reported.isEmpty())
    }

    @Test
    fun aFailedAttestationIsNullAndReportedWithItsCode() = runTest {
        val reported = mutableListOf<Throwable>()
        val tokens = FakeTokens(null, "com.apple.devicecheck.error 2", "The operation couldn't be completed.")
        assertNull(IosAppCheckTokenSource(tokens, errors = { reported += it }).token())
        val failure = assertIs<HandledFailure>(reported.single())
        assertEquals("appcheck.token", failure.feature)
        assertEquals("com.apple.devicecheck.error_2", failure.reason)
        assertEquals("app_attest", failure.details["provider"])
    }
}
