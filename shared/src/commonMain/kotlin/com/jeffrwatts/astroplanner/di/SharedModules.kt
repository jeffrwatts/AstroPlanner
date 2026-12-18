package com.jeffrwatts.astroplanner.di

import androidx.room.RoomDatabase
import com.jeffrwatts.astroplanner.core.database.AstroPlannerDatabase
import com.jeffrwatts.astroplanner.core.database.buildAstroPlannerDatabase
import com.jeffrwatts.astroplanner.core.network.createHttpClient
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.deepsky.data.OfflineFirstDeepSkyObjectRepository
import com.jeffrwatts.astroplanner.deepsky.data.network.DeepSkyObjectNetworkDataSource
import com.jeffrwatts.astroplanner.deepsky.data.network.KtorDeepSkyObjectNetworkDataSource
import com.jeffrwatts.astroplanner.settings.SettingsViewModel
import com.jeffrwatts.astroplanner.skytonight.ComputeSkyTonightUseCase
import com.jeffrwatts.astroplanner.skytonight.SkyTonightViewModel
import com.jeffrwatts.astroplanner.site.data.DefaultSiteRepository
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * Platform-specific bindings: an `HttpClientEngine`, a
 * `RoomDatabase.Builder<AstroPlannerDatabase>` and a `DeviceLocationDataSource`.
 */
internal expect val platformModule: Module

internal val coreModule = module {
    single { createHttpClient(engine = get()) }
    single<AstroPlannerDatabase> { get<RoomDatabase.Builder<AstroPlannerDatabase>>().buildAstroPlannerDatabase() }
}

internal val deepSkyModule = module {
    single<DeepSkyObjectNetworkDataSource> { KtorDeepSkyObjectNetworkDataSource(client = get()) }
    single { get<AstroPlannerDatabase>().deepSkyObjectDao() }
    single<DeepSkyObjectRepository> { OfflineFirstDeepSkyObjectRepository(network = get(), dao = get()) }
}

internal val siteModule = module {
    single { get<AstroPlannerDatabase>().siteDao() }
    single<SiteRepository> { DefaultSiteRepository(dao = get(), deviceLocation = get()) }
}

internal val skyTonightModule = module {
    factory { ComputeSkyTonightUseCase() }
}

internal val viewModelModule = module {
    viewModel { SkyTonightViewModel(deepSkyObjects = get(), sites = get(), computeSkyTonight = get()) }
    viewModel { SettingsViewModel(sites = get()) }
}

/** Every module the app needs. Each platform starts Koin with these at launch. */
fun sharedModules(): List<Module> = listOf(platformModule, coreModule, deepSkyModule, siteModule, skyTonightModule, viewModelModule)
