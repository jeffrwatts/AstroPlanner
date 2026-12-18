package com.jeffrwatts.astroplanner.di

import com.jeffrwatts.astroplanner.core.database.databaseBuilder
import com.jeffrwatts.astroplanner.site.data.device.DeviceLocationDataSource
import com.jeffrwatts.astroplanner.site.data.device.UnavailableDeviceLocationDataSource
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual val platformModule: Module = module {
    single<HttpClientEngine> { Darwin.create() }
    single { databaseBuilder() }
    single<DeviceLocationDataSource> { UnavailableDeviceLocationDataSource() }
}
