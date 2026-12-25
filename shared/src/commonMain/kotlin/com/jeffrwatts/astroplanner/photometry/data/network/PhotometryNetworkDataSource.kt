package com.jeffrwatts.astroplanner.photometry.data.network

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.serialization.SerializationException

internal const val PHOTOMETRY_URL = "https://storage.googleapis.com/astroplanner-sky-images/photometry/v1/targets.json"

/** The format this app reads. A later, incompatible format is published at a new path. */
internal const val PHOTOMETRY_VERSION = 1

/** Reads the published photometry targets. */
internal interface PhotometryNetworkDataSource {
    suspend fun fetchTargets(): List<NetworkPhotometryTarget>
}

internal class KtorPhotometryNetworkDataSource(
    private val client: HttpClient,
    private val url: String = PHOTOMETRY_URL,
) : PhotometryNetworkDataSource {
    override suspend fun fetchTargets(): List<NetworkPhotometryTarget> {
        val file: NetworkPhotometryFile = client.get(url).body()
        if (file.version != PHOTOMETRY_VERSION) throw SerializationException("photometry format ${file.version}, expected $PHOTOMETRY_VERSION")
        return file.objects
    }
}
