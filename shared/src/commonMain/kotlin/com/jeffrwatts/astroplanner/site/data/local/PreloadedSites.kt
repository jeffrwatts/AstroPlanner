package com.jeffrwatts.astroplanner.site.data.local

import androidx.sqlite.SQLiteConnection

/**
 * Sites every install starts with. Users can delete them like any other site. Written as plain
 * SQL because it runs while the database is being created or migrated, before DAOs are usable.
 */
internal val PRELOADED_SITES = listOf(
    // Onizuka Center for International Astronomy, the Mauna Kea Visitor Information Station.
    ObservingSiteEntity(
        name = "Mauna Kea Visitor Center",
        latitudeDegrees = 19.7610,
        longitudeDegrees = -155.4558,
        elevationMeters = 2804.0,
        timeZoneId = "Pacific/Honolulu",
    ),
)

internal fun insertPreloadedSites(connection: SQLiteConnection) {
    for (site in PRELOADED_SITES) {
        connection.prepare(
            "INSERT INTO observing_sites (name, latitudeDegrees, longitudeDegrees, elevationMeters, timeZoneId) " +
                "VALUES (?, ?, ?, ?, ?)",
        ).use { statement ->
            statement.bindText(1, site.name)
            statement.bindDouble(2, site.latitudeDegrees)
            statement.bindDouble(3, site.longitudeDegrees)
            statement.bindDouble(4, site.elevationMeters)
            statement.bindText(5, site.timeZoneId)
            statement.step()
        }
    }
}
