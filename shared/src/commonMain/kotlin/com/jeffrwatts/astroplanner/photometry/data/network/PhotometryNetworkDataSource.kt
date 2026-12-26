package com.jeffrwatts.astroplanner.photometry.data.network

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import kotlinx.serialization.SerializationException

internal const val PHOTOMETRY_URL = "https://storage.googleapis.com/astroplanner-sky-images/photometry/v1/targets.json"

/** The variable list the app searches (backend ADR 0008): about 0.7 MB gzipped, which the engines decompress. */
internal const val VARIABLE_LIST_URL = "https://storage.googleapis.com/astroplanner-sky-images/photometry/v1/variables.json"

/** The format this app reads. A later, incompatible format is published at a new path. */
internal const val PHOTOMETRY_VERSION = 1

/** Reads the published photometry files from the bucket: the targets, and the variable list. */
internal interface PhotometryNetworkDataSource {
    suspend fun fetchTargets(): List<NetworkPhotometryTarget>

    suspend fun fetchVariableList(): NetworkVariableFile
}

internal class KtorPhotometryNetworkDataSource(
    private val client: HttpClient,
    private val url: String = PHOTOMETRY_URL,
    private val variableListUrl: String = VARIABLE_LIST_URL,
) : PhotometryNetworkDataSource {
    override suspend fun fetchTargets(): List<NetworkPhotometryTarget> {
        val file: NetworkPhotometryFile = client.get(url).body()
        if (file.version != PHOTOMETRY_VERSION) throw SerializationException("photometry format ${file.version}, expected $PHOTOMETRY_VERSION")
        return file.objects
    }

    override suspend fun fetchVariableList(): NetworkVariableFile {
        // A larger download than the other files: allow it more time on a slow connection.
        val file: NetworkVariableFile = client.get(variableListUrl) { timeout { requestTimeoutMillis = 120_000 } }.body()
        if (file.version != PHOTOMETRY_VERSION) throw SerializationException("variable list format ${file.version}, expected $PHOTOMETRY_VERSION")
        return file
    }
}
