package com.jeffrwatts.astroplanner.core.appcheck

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class IosAppCheckTokenSourceTest {
    private class FakeTokens(private val token: String?) : IosAppCheckTokens {
        var calls = 0
        override fun fetchToken(onResult: (String?) -> Unit) {
            calls++
            onResult(token)
        }
    }

    @Test
    fun theAppsTokenIsPassedOn() = runTest {
        val tokens = FakeTokens("attested")
        assertEquals("attested", IosAppCheckTokenSource(tokens).token())
        assertEquals(1, tokens.calls)
    }

    @Test
    fun noTokenFromTheAppIsNull() = runTest {
        assertNull(IosAppCheckTokenSource(FakeTokens(null)).token())
    }
}
