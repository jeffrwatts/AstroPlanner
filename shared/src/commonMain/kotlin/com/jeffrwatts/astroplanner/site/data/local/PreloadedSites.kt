package com.jeffrwatts.astroplanner.site.data.local

import androidx.sqlite.SQLiteConnection

/**
 * Sites every install starts with. Users can delete them like any other site. Each has a fixed id,
 * so the same preloaded site on two devices is one record when their data is merged (ADR 0039).
 * Written as plain SQL because it runs while the database is being created, before DAOs are usable.
 */
internal val PRELOADED_SITES = listOf(
    // Onizuka Center for International Astronomy, the Mauna Kea Visitor Information Station.
    ObservingSiteEntity(
        id = "preloaded-mauna-kea-visitor-center",
        name = "Mauna Kea Visitor Center",
        latitudeDegrees = 19.7610,
        longitudeDegrees = -155.4558,
        elevationMeters = 2804.0,
        timeZoneId = "Pacific/Honolulu",
        updatedAtEpochMillis = 0,
    ),
)

internal fun insertPreloadedSites(connection: SQLiteConnection) {
    for (site in PRELOADED_SITES) {
        connection.prepare(
            "INSERT INTO observing_sites (id, name, latitudeDegrees, longitudeDegrees, elevationMeters, timeZoneId, " +
                "updatedAtEpochMillis) VALUES (?, ?, ?, ?, ?, ?, ?)",
        ).use { statement ->
            statement.bindText(1, site.id)
            statement.bindText(2, site.name)
            statement.bindDouble(3, site.latitudeDegrees)
            statement.bindDouble(4, site.longitudeDegrees)
            statement.bindDouble(5, site.elevationMeters)
            statement.bindText(6, site.timeZoneId)
            statement.bindLong(7, site.updatedAtEpochMillis)
            statement.step()
        }
    }
}
