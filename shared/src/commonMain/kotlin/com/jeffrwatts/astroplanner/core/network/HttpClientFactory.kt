package com.jeffrwatts.astroplanner.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * Builds the app's single HTTP client. The engine is supplied by the caller: OkHttp on Android,
 * Darwin on iOS, and a mock engine in tests.
 *
 * Non-2xx responses throw (`expectSuccess`), and unknown JSON fields are ignored so the
 * server can add fields without breaking installed apps.
 *
 * The socket timeout matches the request timeout. Left unset, OkHttp's own 10 s read timeout
 * applies, and a reply that is merely slow (the lookup service starting from cold) fails as if
 * the phone were offline.
 */
internal fun createHttpClient(engine: HttpClientEngine): HttpClient = HttpClient(engine) {
    expectSuccess = true
    install(ContentNegotiation) {
        json(Json { ignoreUnknownKeys = true })
    }
    install(HttpTimeout) {
        requestTimeoutMillis = 30_000
        socketTimeoutMillis = 30_000
    }
}
