package com.jeffrwatts.astroplanner.photometry.data.network

import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.plugins.ClientRequestException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException

/** The public bucket's photometry files (ADR 0032): read directly, with no backend call. */
internal const val PHOTOMETRY_BASE_URL = "https://storage.googleapis.com/astroplanner-sky-images/photometry/v1"

/** The format this app reads. A later, incompatible format is published at a new path. */
internal const val PHOTOMETRY_VERSION = 1

/** Reads the published photometry files: the index, and each target's own file. */
internal interface PhotometryNetworkDataSource {
    /** About 0.7 MB gzipped, which the engines decompress. */
    suspend fun fetchIndex(): NetworkIndexFile

    /** The file of [id], a target of [kind]; null when it doesn't exist (a variable no one has added yet). */
    suspend fun fetchTargetFile(id: String, kind: String): NetworkTargetFile?
}

internal class KtorPhotometryNetworkDataSource(
    private val client: HttpClient,
    private val dispatchers: AppDispatchers,
    private val baseUrl: String = PHOTOMETRY_BASE_URL,
) : PhotometryNetworkDataSource {
    override suspend fun fetchIndex(): NetworkIndexFile {
        // A larger download than the other files: allow it more time on a slow connection.
        val file: NetworkIndexFile = withContext(dispatchers.default) { client.get("$baseUrl/index.json") { timeout { requestTimeoutMillis = 120_000 } }.body() }
        if (file.version != PHOTOMETRY_VERSION) throw SerializationException("photometry index format ${file.version}, expected $PHOTOMETRY_VERSION")
        return file
    }

    override suspend fun fetchTargetFile(id: String, kind: String): NetworkTargetFile? {
        // The client throws for any non-2xx answer; only "not there" is an answer here.
        val file: NetworkTargetFile = try {
            withContext(dispatchers.default) { client.get(targetFileUrl(baseUrl, id, kind)).body() }
        } catch (e: ClientRequestException) {
            if (e.response.status == HttpStatusCode.NotFound) return null
            throw e
        }
        if (file.version != PHOTOMETRY_VERSION) throw SerializationException("target file format ${file.version}, expected $PHOTOMETRY_VERSION")
        return file
    }
}

/** Variables' files are under `stars/`, standard fields' under `fields/` (backend `specs/photometry-index-v1.md`). */
internal fun targetFileUrl(baseUrl: String, id: String, kind: String): String =
    "$baseUrl/${if (kind == "standard_field") "fields" else "stars"}/$id.json"
