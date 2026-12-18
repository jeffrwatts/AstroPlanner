package com.jeffrwatts.astroplanner.site.data

import com.jeffrwatts.astroplanner.astro.GeoLocation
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
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Sites and the selection live in the database; the device position comes from
 * [DeviceLocationDataSource] and is stored as the last fix, with the device's time zone at that
 * moment, so the app still has a location offline at a dark site.
 */
internal class DefaultSiteRepository(
    private val dao: SiteDao,
    private val deviceLocation: DeviceLocationDataSource,
    private val clock: Clock = Clock.System,
    private val deviceTimeZoneId: () -> String = { TimeZone.currentSystemDefault().id },
) : SiteRepository {

    override fun observeSavedSites(): Flow<List<ObservingSite>> =
        dao.observeSites().map { sites -> sites.map { it.toDomain() } }

    override fun observeActiveSite(): Flow<ActiveSite> =
        combine(dao.observeSettings(), dao.observeSites()) { settings, sites ->
            val selected = settings?.selectedSiteId?.let { id -> sites.firstOrNull { it.id == id } }
            if (selected != null) ActiveSite.Saved(selected.toDomain()) else ActiveSite.DeviceLocation(settings?.lastFix())
        }

    override suspend fun selectSavedSite(siteId: Long) = dao.selectSite(siteId)

    override suspend fun selectDeviceLocation() = dao.selectSite(null)

    override suspend fun addSite(site: NewSite): Long = dao.insertSite(
        ObservingSiteEntity(
            name = site.name.trim(),
            latitudeDegrees = site.location.latitudeDegrees,
            longitudeDegrees = site.location.longitudeDegrees,
            elevationMeters = site.location.elevationMeters,
            timeZoneId = site.timeZoneId,
        ),
    )

    override suspend fun deleteSite(siteId: Long) = dao.deleteSite(siteId)

    override suspend fun refreshDeviceLocation(): LocationRefreshResult =
        when (val result = deviceLocation.currentLocation()) {
            is DeviceLocationResult.Fix -> {
                val fix = LocationFix(result.location, deviceTimeZoneId(), clock.now())
                dao.recordFix(
                    latitude = fix.location.latitudeDegrees,
                    longitude = fix.location.longitudeDegrees,
                    elevation = fix.location.elevationMeters,
                    timeZoneId = fix.timeZoneId,
                    epochMillis = fix.recordedAt.toEpochMilliseconds(),
                )
                LocationRefreshResult.Updated(fix)
            }
            DeviceLocationResult.PermissionDenied -> LocationRefreshResult.PermissionDenied
            DeviceLocationResult.Unavailable -> LocationRefreshResult.Unavailable
        }
}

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
    )
}
