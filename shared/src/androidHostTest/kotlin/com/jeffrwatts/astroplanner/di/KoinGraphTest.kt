package com.jeffrwatts.astroplanner.di

import androidx.test.core.app.ApplicationProvider
import com.jeffrwatts.astroplanner.settings.SettingsViewModel
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.skytonight.SkyTonightViewModel
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.test.KoinTest
import org.koin.test.get
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertNotNull

/**
 * Builds the real dependency graph, as the app does at launch, and resolves the screen's
 * ViewModel. A missing or mistyped binding fails here instead of crashing on a device.
 */
@RunWith(RobolectricTestRunner::class)
class KoinGraphTest : KoinTest {

    @After
    fun tearDown() = stopKoin()

    @Test
    fun skyTonightViewModelResolves() {
        startKoin {
            androidContext(ApplicationProvider.getApplicationContext())
            modules(sharedModules())
        }

        assertNotNull(get<SkyTonightViewModel>())
    }

    @Test
    fun siteRepositoryResolves() {
        startKoin {
            androidContext(ApplicationProvider.getApplicationContext())
            modules(sharedModules())
        }

        assertNotNull(get<SiteRepository>())
        assertNotNull(get<SettingsViewModel>())
    }
}
