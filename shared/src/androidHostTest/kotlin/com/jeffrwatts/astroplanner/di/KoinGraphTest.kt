package com.jeffrwatts.astroplanner.di

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jeffrwatts.astroplanner.core.database.AstroPlannerDatabase
import com.jeffrwatts.astroplanner.jupiter.JupiterViewModel
import com.jeffrwatts.astroplanner.tools.EquipmentViewModel
import com.jeffrwatts.astroplanner.tools.SitesViewModel
import com.jeffrwatts.astroplanner.backup.BackupViewModel
import com.jeffrwatts.astroplanner.site.SiteChoiceViewModel
import com.jeffrwatts.astroplanner.plans.data.ObjectPlanRepository
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.skytonight.SkyTonightViewModel
import com.jeffrwatts.astroplanner.objectdetails.ObjectDetailsViewModel
import com.jeffrwatts.astroplanner.fieldofview.FieldOfViewViewModel
import com.jeffrwatts.astroplanner.alignment.PolarAlignmentViewModel
import com.jeffrwatts.astroplanner.mylist.MyListViewModel
import org.koin.core.parameter.parametersOf
import kotlin.time.Instant
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.koin.test.KoinTest
import org.koin.test.get
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertNotNull

/**
 * Builds the real dependency graph, as the app does at launch, and resolves the screen's
 * ViewModel. A missing or mistyped binding fails here instead of crashing on a device.
 *
 * The database is swapped for an in-memory one on the platform SQLite (see DeepSkyObjectDaoTest):
 * the ViewModels read it as soon as they are created, and the bundled driver's native code does
 * not load on the machine running host tests. Left in place, that failure surfaced after this
 * test ended and was reported against whichever coroutine test ran next.
 */
@RunWith(RobolectricTestRunner::class)
class KoinGraphTest : KoinTest {

    private val database = Room.inMemoryDatabaseBuilder<AstroPlannerDatabase>(
        ApplicationProvider.getApplicationContext(),
    ).build()
    private val testDatabase = module { single<AstroPlannerDatabase> { database } }

    @After
    fun tearDown() {
        stopKoin()
        database.close()
    }

    @Test
    fun skyTonightViewModelResolves() {
        startKoin {
            androidContext(ApplicationProvider.getApplicationContext())
            modules(sharedModules() + testDatabase)
        }

        assertNotNull(get<SkyTonightViewModel>())
        assertNotNull(get<ObjectDetailsViewModel> { parametersOf("m42", Instant.parse("2025-01-02T08:00:00Z")) })
        assertNotNull(get<FieldOfViewViewModel> { parametersOf("m42") })
        assertNotNull(get<PolarAlignmentViewModel>())
        assertNotNull(get<MyListViewModel>())
        assertNotNull(get<JupiterViewModel> { parametersOf(Instant.parse("2025-01-02T08:00:00Z")) })
    }

    @Test
    fun siteRepositoryResolves() {
        startKoin {
            androidContext(ApplicationProvider.getApplicationContext())
            modules(sharedModules() + testDatabase)
        }

        assertNotNull(get<SiteRepository>())
        assertNotNull(get<SitesViewModel>())
        assertNotNull(get<SiteChoiceViewModel>())
        assertNotNull(get<BackupViewModel>())
        assertNotNull(get<EquipmentViewModel>())
    }

    @Test
    fun myListRepositoryResolves() {
        startKoin {
            androidContext(ApplicationProvider.getApplicationContext())
            modules(sharedModules() + testDatabase)
        }

        assertNotNull(get<ObjectPlanRepository>())
    }
}
