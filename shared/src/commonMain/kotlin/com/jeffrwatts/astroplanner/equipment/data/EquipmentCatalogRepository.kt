package com.jeffrwatts.astroplanner.equipment.data

import com.jeffrwatts.astroplanner.core.crashreporting.ErrorReporter
import com.jeffrwatts.astroplanner.core.crashreporting.HandledFailure
import com.jeffrwatts.astroplanner.core.crashreporting.reportDownloadFailure
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.equipment.data.local.BUNDLED_EQUIPMENT_LIST
import com.jeffrwatts.astroplanner.equipment.data.network.EquipmentListNetworkDataSource
import com.jeffrwatts.astroplanner.equipment.data.network.NetworkEquipmentList
import com.jeffrwatts.astroplanner.equipment.model.CatalogCamera
import com.jeffrwatts.astroplanner.equipment.model.CatalogReducer
import com.jeffrwatts.astroplanner.equipment.model.CatalogSmartTelescope
import com.jeffrwatts.astroplanner.equipment.model.CatalogTelescope
import com.jeffrwatts.astroplanner.equipment.model.EquipmentCatalog
import io.ktor.client.plugins.ResponseException
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** The equipment the setup picker offers (backend ADR 0009): read-only published reference data. */
interface EquipmentCatalogRepository {
    /** The bundled list at first, then the published one once [refresh] finds a newer release. */
    fun observeCatalog(): Flow<EquipmentCatalog>

    /** Fetches the published list once per launch; later calls return the first result. */
    suspend fun refresh(): RefreshResult
}

/**
 * Starts from the copy built into the app, so the picker works offline and before any download, and
 * keeps the published list in memory for the rest of the launch. The list is small and changes
 * rarely, so it is not stored: each launch starts from the bundled copy and fetches again.
 */
internal class DefaultEquipmentCatalogRepository(
    private val network: EquipmentListNetworkDataSource,
    bundledJson: String = BUNDLED_EQUIPMENT_LIST,
    private val errors: ErrorReporter = ErrorReporter { },
) : EquipmentCatalogRepository {

    private val catalog = MutableStateFlow(parse(bundledJson))
    private val refreshLock = Mutex()
    private var refreshed: RefreshResult? = null

    override fun observeCatalog(): Flow<EquipmentCatalog> = catalog.asStateFlow()

    override suspend fun refresh(): RefreshResult = refreshLock.withLock {
        refreshed?.let { return it }
        val result = fetch()
        if (result is RefreshResult.Success) refreshed = result
        result
    }

    private suspend fun fetch(): RefreshResult {
        val list = try {
            network.fetchList()
        } catch (e: IOException) {
            return RefreshResult.Failure(RefreshError.NETWORK)
        } catch (e: ResponseException) {
            errors.reportDownloadFailure("feed.equipment", e)
            return RefreshResult.Failure(RefreshError.NETWORK)
        } catch (e: ContentConvertException) {
            errors.reportDownloadFailure("feed.equipment", e)
            return RefreshResult.Failure(RefreshError.INVALID_DATA)
        } catch (e: SerializationException) {
            errors.reportDownloadFailure("feed.equipment", e)
            return RefreshResult.Failure(RefreshError.INVALID_DATA)
        }
        if (list.version != 1) {
            errors.report(HandledFailure("feed.equipment", "unknown_version", details = mapOf("version" to list.version.toString())))
            return RefreshResult.Failure(RefreshError.INVALID_DATA)
        }
        val published = list.toDomain()
        // ISO dates compare as text; an older published copy never replaces a newer bundled one.
        if (published.released >= catalog.value.released) catalog.value = published
        return RefreshResult.Success(
            itemCount = published.telescopes.size + published.cameras.size + published.smartTelescopes.size + published.reducers.size,
        )
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): EquipmentCatalog = json.decodeFromString<NetworkEquipmentList>(text).toDomain()
    }
}

internal fun NetworkEquipmentList.toDomain() = EquipmentCatalog(
    released = released,
    telescopes = telescopes.map {
        CatalogTelescope(it.id, it.brand, it.model, it.aliases, it.focalLengthMm, it.apertureMm, it.design)
    },
    cameras = cameras.map {
        CatalogCamera(it.id, it.brand, it.model, it.aliases, it.sensor, it.color, it.pixelSizeUm, it.widthPx, it.heightPx)
    },
    smartTelescopes = smartTelescopes.map {
        CatalogSmartTelescope(it.id, it.brand, it.model, it.aliases, it.focalLengthMm, it.apertureMm, it.sensor, it.pixelSizeUm, it.widthPx, it.heightPx)
    },
    // A part rated above 1 is a Barlow or extender whatever the published type; one at exactly 1
    // changes nothing and is left out.
    reducers = reducers.filter { it.factor > 0 && it.factor != 1.0 }.map { reducer ->
        CatalogReducer(
            reducer.id, reducer.brand, reducer.model, reducer.aliases, reducer.factor,
            fits = reducer.fits.mapNotNull { id -> telescopes.firstOrNull { it.id == id }?.let { "${it.brand} ${it.model}" } },
        )
    },
)
