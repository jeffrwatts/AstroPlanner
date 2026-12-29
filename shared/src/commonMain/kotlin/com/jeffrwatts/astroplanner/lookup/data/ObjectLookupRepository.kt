package com.jeffrwatts.astroplanner.lookup.data

import com.jeffrwatts.astroplanner.astro.Constellations
import com.jeffrwatts.astroplanner.core.crashreporting.ErrorReporter
import com.jeffrwatts.astroplanner.core.crashreporting.HandledFailure
import com.jeffrwatts.astroplanner.deepsky.data.objectTypeOf
import com.jeffrwatts.astroplanner.deepsky.model.IauConstellations
import com.jeffrwatts.astroplanner.lookup.data.network.NetworkResolvedObject
import com.jeffrwatts.astroplanner.lookup.data.network.ObjectLookupNetworkDataSource
import com.jeffrwatts.astroplanner.lookup.model.FoundObject
import com.jeffrwatts.astroplanner.lookup.model.LookupResult
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import io.ktor.serialization.ContentConvertException
import io.ktor.http.HttpStatusCode
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException

/** Finds objects outside the catalog by name. */
interface ObjectLookupRepository {
    suspend fun lookUp(name: String): LookupResult
}

/**
 * Maps the service's replies and every expected failure to [LookupResult] at this boundary.
 * Nothing is cached on the phone: the service caches for everyone, and a saved object is stored
 * by [com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository].
 *
 * A dropped connection is tried once more before the lookup counts as offline; a timeout is
 * not, since the service was reached and is slow. Both are reported to [errors], so their
 * causes show in crash reporting instead of only as a message on the phone.
 */
internal class DefaultObjectLookupRepository(
    private val network: ObjectLookupNetworkDataSource,
    private val errors: ErrorReporter = ErrorReporter { },
) : ObjectLookupRepository {

    override suspend fun lookUp(name: String): LookupResult {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_NAME_LENGTH) return LookupResult.InvalidName
        return try {
            val response = resolveRetryingOnce(trimmed)
            response.obj?.takeIf { response.status == "found" }?.let { LookupResult.Found(it.toFoundObject()) }
                ?: LookupResult.NotFound
        } catch (e: ResponseException) {
            when (e.response.status) {
                HttpStatusCode.NotFound -> LookupResult.NotFound
                HttpStatusCode.BadRequest -> LookupResult.InvalidName
                HttpStatusCode.TooManyRequests -> LookupResult.TooManyLookups
                else -> {
                    // 401 or 403: the service refused the app's App Check token, or got none.
                    val feature = if (e.response.status.value in REFUSED) "appcheck.refused" else "lookup.service"
                    errors.report(HandledFailure(feature, "http_${e.response.status.value}", details = mapOf("service" to "lookup"), cause = e))
                    LookupResult.Unavailable
                }
            }
        } catch (e: HttpRequestTimeoutException) {
            errors.report(e)
            LookupResult.Unavailable
        } catch (e: SocketTimeoutException) {
            errors.report(e)
            LookupResult.Unavailable
        } catch (e: IOException) {
            errors.report(e)
            LookupResult.Offline
        } catch (e: ContentConvertException) {
            errors.report(HandledFailure("lookup.service", "unreadable", cause = e))
            LookupResult.Unavailable
        } catch (e: SerializationException) {
            errors.report(HandledFailure("lookup.service", "unreadable", cause = e))
            LookupResult.Unavailable
        }
    }

    private suspend fun resolveRetryingOnce(name: String) = try {
        network.resolve(name)
    } catch (e: HttpRequestTimeoutException) {
        throw e
    } catch (e: SocketTimeoutException) {
        throw e
    } catch (e: IOException) {
        errors.report(e)
        network.resolve(name)
    }

    private companion object {
        /** The service's limit (AstroPlannerBackend ADR 0003). */
        const val MAX_NAME_LENGTH = 64

        /** What the service answers when App Check turns a request away. */
        val REFUSED = setOf(401, 403)
    }
}

internal fun NetworkResolvedObject.toFoundObject(): FoundObject {
    val raHours = ((raDegrees % 360 + 360) % 360) / 15.0
    val valid = decDegrees in -90.0..90.0
    return FoundObject(
        designation = mainId,
        otherNames = names.filter { it != mainId },
        rightAscensionHours = raHours,
        declinationDegrees = decDegrees,
        type = objectTypeOf(type),
        subType = subType,
        // The IAU spelling: Astronomy Engine spells one constellation the old way ("Camelopardis").
        constellation = if (valid) IauConstellations.name(Constellations.at(raHours, decDegrees).abbreviation) else null,
        source = source,
        catalogId = catalogId,
        frameArcmin = frameArcmin?.takeIf { it in 3..300 },
    )
}
