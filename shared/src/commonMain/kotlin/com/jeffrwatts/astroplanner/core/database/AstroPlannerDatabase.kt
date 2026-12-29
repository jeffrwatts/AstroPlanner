package com.jeffrwatts.astroplanner.core.database

import com.jeffrwatts.astroplanner.backup.data.local.UserDataDao
import com.jeffrwatts.astroplanner.campaigns.data.local.CampaignDao
import com.jeffrwatts.astroplanner.campaigns.data.local.CampaignEntity
import com.jeffrwatts.astroplanner.campaigns.data.local.CampaignStarEntity
import com.jeffrwatts.astroplanner.campaigns.data.local.CampaignTargetEntity
import com.jeffrwatts.astroplanner.campaigns.data.local.CampaignsInfoEntity
import com.jeffrwatts.astroplanner.photometry.data.local.AddedTargetEntity
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryEntryView
import com.jeffrwatts.astroplanner.photometry.data.local.ComparisonStarEntity
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryDao
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryIndexEntity
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryIndexInfoEntity
import com.jeffrwatts.astroplanner.photometry.data.local.TargetDetailsEntity
import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.jeffrwatts.astroplanner.deepsky.data.local.CustomObjectDao
import com.jeffrwatts.astroplanner.deepsky.data.local.CustomObjectEntity
import com.jeffrwatts.astroplanner.deepsky.data.local.DeepSkyObjectDao
import com.jeffrwatts.astroplanner.deepsky.data.local.DeepSkyObjectEntity
import com.jeffrwatts.astroplanner.equipment.data.local.EquipmentDao
import com.jeffrwatts.astroplanner.equipment.data.local.EquipmentSettingsEntity
import com.jeffrwatts.astroplanner.equipment.data.local.EquipmentSetupEntity
import com.jeffrwatts.astroplanner.equipment.data.local.insertPresetEquipment
import com.jeffrwatts.astroplanner.site.data.local.ObservingSiteEntity
import com.jeffrwatts.astroplanner.image.data.local.ObjectImageDao
import com.jeffrwatts.astroplanner.image.data.local.ObjectImageEntity
import com.jeffrwatts.astroplanner.plans.data.local.ObjectPlanDao
import com.jeffrwatts.astroplanner.plans.data.local.ObjectPlanEntity
import com.jeffrwatts.astroplanner.preferences.data.local.ObservingPreferencesDao
import com.jeffrwatts.astroplanner.preferences.data.local.ObservingPreferencesEntity
import com.jeffrwatts.astroplanner.site.data.local.SiteDao
import com.jeffrwatts.astroplanner.site.data.local.SiteSettingsEntity
import com.jeffrwatts.astroplanner.site.data.local.insertPreloadedSites
import androidx.room.AutoMigration
import androidx.room.DeleteTable
import androidx.room.migration.AutoMigrationSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

internal const val DATABASE_NAME = "astroplanner.db"

/** Version 2: the Red Spot feed's one-row cache goes; nothing in it was user data. */
@DeleteTable(tableName = "red_spot")
internal class DropRedSpotTable : AutoMigrationSpec

/**
 * Version history (schemas in `shared/schemas`):
 * 1. Reset (ADR 0039): the tables as they stood at version 18 of the earlier history, with text
 *    ids for sites and setups and a last-changed time on user data. A file from that history
 *    (versions 1–18, the owner's installs only) is wiped and starts fresh. Every change from here
 *    on needs a migration from 1.
 * 2. `red_spot` dropped: the Great Red Spot's position is built in (`RedSpot.Current`), not fetched (#167).
 */
@Database(
    entities = [
        DeepSkyObjectEntity::class, ObservingSiteEntity::class, SiteSettingsEntity::class, ObjectImageEntity::class,
        EquipmentSetupEntity::class, EquipmentSettingsEntity::class, ObservingPreferencesEntity::class,
        CustomObjectEntity::class, ObjectPlanEntity::class,
        PhotometryIndexEntity::class, PhotometryIndexInfoEntity::class, AddedTargetEntity::class,
        TargetDetailsEntity::class, ComparisonStarEntity::class,
        CampaignEntity::class, CampaignTargetEntity::class, CampaignStarEntity::class, CampaignsInfoEntity::class,
    ],
    views = [PhotometryEntryView::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2, spec = DropRedSpotTable::class)],
)
@ConstructedBy(AstroPlannerDatabaseConstructor::class)
internal abstract class AstroPlannerDatabase : RoomDatabase() {
    abstract fun deepSkyObjectDao(): DeepSkyObjectDao
    abstract fun siteDao(): SiteDao
    abstract fun objectImageDao(): ObjectImageDao
    abstract fun equipmentDao(): EquipmentDao
    abstract fun observingPreferencesDao(): ObservingPreferencesDao
    abstract fun customObjectDao(): CustomObjectDao
    abstract fun objectPlanDao(): ObjectPlanDao
    abstract fun photometryDao(): PhotometryDao
    abstract fun campaignDao(): CampaignDao
    abstract fun userDataDao(): UserDataDao
}

/**
 * Inserts the preloaded sites and preset equipment when the database file is first created, and
 * after a file from before the reset is wiped. Room calls [onDestructiveMigration] before it
 * recreates the tables, so that case waits for [onOpen].
 */
internal class PreloadDefaults : RoomDatabase.Callback() {
    private var wiped = false

    override fun onCreate(connection: SQLiteConnection) = insertDefaults(connection)

    override fun onDestructiveMigration(connection: SQLiteConnection) {
        wiped = true
    }

    override fun onOpen(connection: SQLiteConnection) {
        if (wiped) {
            wiped = false
            connection.execSQL("BEGIN IMMEDIATE TRANSACTION")
            insertDefaults(connection)
            connection.execSQL("END TRANSACTION")
        }
    }

    private fun insertDefaults(connection: SQLiteConnection) {
        insertPreloadedSites(connection)
        insertPresetEquipment(connection)
    }
}

// Room's compiler generates the actual implementations for each platform.
@Suppress("KotlinNoActualForExpect")
internal expect object AstroPlannerDatabaseConstructor : RoomDatabaseConstructor<AstroPlannerDatabase> {
    override fun initialize(): AstroPlannerDatabase
}

/**
 * Finishes a platform-specific builder with the settings shared by every platform: the bundled
 * SQLite driver (same SQLite version everywhere), queries off the main thread, and
 * [astroPlannerDefaults].
 */
internal fun RoomDatabase.Builder<AstroPlannerDatabase>.buildAstroPlannerDatabase(): AstroPlannerDatabase =
    setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .astroPlannerDefaults()
        .build()

/**
 * The preloaded sites and preset equipment on a new install, and a fresh start for a file from
 * before the reset to version 1 (a version above the current one; ADR 0039).
 */
internal fun RoomDatabase.Builder<AstroPlannerDatabase>.astroPlannerDefaults(): RoomDatabase.Builder<AstroPlannerDatabase> =
    addCallback(PreloadDefaults())
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
