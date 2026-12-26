package com.jeffrwatts.astroplanner.photometry.data.network

import com.jeffrwatts.astroplanner.core.appcheck.AppCheckTokenSource
import com.jeffrwatts.astroplanner.core.network.createHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.ServerResponseException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class KtorPreparationNetworkDataSourceTest {
    private val appCheck = object : AppCheckTokenSource {
        override suspend fun token() = "token"
    }

    private fun source(status: HttpStatusCode, retryAfter: String? = null, seen: MutableList<String> = mutableListOf()): KtorPreparationNetworkDataSource {
        val engine = MockEngine { request ->
            seen += "${request.method.value} ${request.url} ${request.headers["X-Firebase-AppCheck"]} ${request.headers["X-Install-Id"]}"
            respond("", status, if (retryAfter != null) headersOf(HttpHeaders.RetryAfter, retryAfter) else headersOf())
        }
        return KtorPreparationNetworkDataSource(createHttpClient(engine), appCheck, "https://lookup.test", installId = "install")
    }

    @Test
    fun postsWithAppCheckAndInstallIdAndAccepts202() = runTest {
        val seen = mutableListOf<String>()
        assertEquals(PreparationAnswer.ACCEPTED, source(HttpStatusCode.Accepted, seen = seen).requestPreparation("vsx25269"))
        assertEquals(listOf("${HttpMethod.Post.value} https://lookup.test/v1/prepare/vsx25269 token install"), seen)
    }

    @Test
    fun aLongRetryAfterIsTheDailyQuota() = runTest {
        assertEquals(PreparationAnswer.DAILY_LIMIT, source(HttpStatusCode.TooManyRequests, retryAfter = "21600").requestPreparation("vsx1"))
    }

    @Test
    fun aShortRetryAfterAndOtherRefusalsAreRetriedLater() = runTest {
        assertFailsWith<ClientRequestException> { source(HttpStatusCode.TooManyRequests, retryAfter = "120").requestPreparation("vsx1") }
        assertFailsWith<ClientRequestException> { source(HttpStatusCode.Unauthorized).requestPreparation("vsx1") }
        assertFailsWith<ServerResponseException> { source(HttpStatusCode.ServiceUnavailable).requestPreparation("vsx1") }
    }
}
