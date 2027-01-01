package com.jeffrwatts.astroplanner.site.data

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import com.jeffrwatts.astroplanner.core.crashreporting.ErrorReporter
import com.jeffrwatts.astroplanner.core.crashreporting.HandledFailure
import com.jeffrwatts.astroplanner.core.database.newRecordId
import com.jeffrwatts.astroplanner.site.data.device.DeviceLocationDataSource
import com.jeffrwatts.astroplanner.site.data.device.DeviceLocationResult
import com.jeffrwatts.astroplanner.site.data.local.ObservingSiteEntity
import com.jeffrwatts.astroplanner.site.data.local.SiteDao
import com.jeffrwatts.astroplanner.site.data.local.SiteSettingsEntity
import com.jeffrwatts.astroplanner.site.model.ActiveSite
import com.jeffrwatts.astroplanner.site.model.LocationFix
import com.jeffrwatts.astroplanner.site.model.LocationRefreshResult
import com.jeffrwatts.astroplanner.site.model.NewSite
import com.jeffrwatts.astroplanner.site.model.ObservingSite
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * Sites and the selection live in the database; the device position comes from
 * [DeviceLocationDataSource] and is stored as the last fix, with the device's time zone at that
 * moment, so the app still has a location offline at a dark site.
 *
 * A much less precise position (worse than [POOR_ACCURACY_METERS]) does not replace a precise
 * fix (within [GOOD_ACCURACY_METERS]) taken in the last [RECENT]: a rough network-only estimate
 * should not move a good site by tens of kilometers. Once the good fix is older, any new fix
 * wins, since the observer may have moved.
 */
internal class DefaultSiteRepository(
    private val dao: SiteDao,
    private val deviceLocation: DeviceLocationDataSource,
    private val dispatchers: AppDispatchers,
    private val clock: Clock = Clock.System,
    private val deviceTimeZoneId: () -> String = { TimeZone.currentSystemDefault().id },
    private val errors: ErrorReporter = ErrorReporter { },
) : SiteRepository {

    override fun observeSavedSites(): Flow<List<ObservingSite>> =
        dao.observeSites().map { sites -> sites.map { it.toDomain() } }.flowOn(dispatchers.default)

    override fun observeActiveSite(): Flow<ActiveSite> =
        combine(dao.observeSettings(), dao.observeSites()) { settings, sites ->
            val selected = settings?.selectedSiteId?.let { id -> sites.firstOrNull { it.id == id } }
            if (selected != null) ActiveSite.Saved(selected.toDomain()) else ActiveSite.DeviceLocation(settings?.lastFix())
        }.flowOn(dispatchers.default)

    override fun observeLastDeviceFix(): Flow<LocationFix?> = dao.observeSettings().map { it?.lastFix() }.flowOn(dispatchers.default)

    override suspend fun selectSavedSite(siteId: String) = dao.selectSite(siteId, nowMillis())

    override suspend fun selectDeviceLocation() = dao.selectSite(null, nowMillis())

    override suspend fun addSite(site: NewSite): String {
        val id = newRecordId()
        dao.insertSite(
            ObservingSiteEntity(
                id = id,
                name = site.name.trim(),
                latitudeDegrees = site.location.latitudeDegrees,
                longitudeDegrees = site.location.longitudeDegrees,
                elevationMeters = site.location.elevationMeters,
                timeZoneId = site.timeZoneId,
                updatedAtEpochMillis = nowMillis(),
            ),
        )
        return id
    }

    override suspend fun deleteSite(siteId: String) = dao.deleteSite(siteId, nowMillis())

    private fun nowMillis() = clock.now().toEpochMilliseconds()

    override suspend fun refreshDeviceLocation(): LocationRefreshResult =
        when (val result = deviceLocation.currentLocation()) {
            is DeviceLocationResult.Fix -> {
                val fix = LocationFix(result.location, deviceTimeZoneId(), clock.now(), result.accuracyMeters)
                val previous = dao.observeSettings().first()?.lastFix()
                if (previous != null && shouldKeep(previous, fix)) {
                    LocationRefreshResult.IgnoredImprecise(fix.accuracyMeters ?: 0.0, kept = previous)
                } else {
                    dao.recordFix(
                        latitude = fix.location.latitudeDegrees,
                        longitude = fix.location.longitudeDegrees,
                        elevation = fix.location.elevationMeters,
                        timeZoneId = fix.timeZoneId,
                        epochMillis = fix.recordedAt.toEpochMilliseconds(),
                        accuracy = fix.accuracyMeters,
                    )
                    LocationRefreshResult.Updated(fix)
                }
            }
            DeviceLocationResult.PermissionDenied -> LocationRefreshResult.PermissionDenied
            is DeviceLocationResult.Unavailable -> {
                // No fix before the timeout is normal (indoors, airplane mode, location off).
                if (result.reason != TIMEOUT_REASON) {
                    errors.report(HandledFailure("site.location", result.reason))
                }
                LocationRefreshResult.Unavailable
            }
        }
}

private fun shouldKeep(previous: LocationFix, new: LocationFix): Boolean {
    val newAccuracy = new.accuracyMeters ?: return false
    val previousAccuracy = previous.accuracyMeters ?: return false
    return newAccuracy > POOR_ACCURACY_METERS &&
        previousAccuracy <= GOOD_ACCURACY_METERS &&
        new.recordedAt - previous.recordedAt < RECENT
}

private const val TIMEOUT_REASON = "timeout"
internal const val POOR_ACCURACY_METERS = 10_000.0
internal const val GOOD_ACCURACY_METERS = 1_000.0
internal val RECENT = 1.days

private fun ObservingSiteEntity.toDomain() = ObservingSite(
    id = id,
    name = name,
    location = GeoLocation(latitudeDegrees, longitudeDegrees, elevationMeters),
    timeZoneId = timeZoneId,
)

private fun SiteSettingsEntity.lastFix(): LocationFix? {
    val latitude = fixLatitudeDegrees ?: return null
    val longitude = fixLongitudeDegrees ?: return null
    val timeZoneId = fixTimeZoneId ?: return null
    val epochMillis = fixEpochMillis ?: return null
    return LocationFix(
        location = GeoLocation(latitude, longitude, fixElevationMeters ?: 0.0),
        timeZoneId = timeZoneId,
        recordedAt = Instant.fromEpochMilliseconds(epochMillis),
        accuracyMeters = fixAccuracyMeters,
    )
}
