package com.jeffrwatts.astroplanner.di

import com.jeffrwatts.astroplanner.alignment.data.device.DeviceOrientationDataSource
import com.jeffrwatts.astroplanner.alignment.data.device.MagneticDeclinationDataSource
import com.jeffrwatts.astroplanner.alignment.data.device.CoreMotionDeviceOrientationDataSource
import com.jeffrwatts.astroplanner.alignment.data.device.TrueNorthMagneticDeclinationDataSource
import com.jeffrwatts.astroplanner.core.appcheck.AppCheckTokenSource
import com.jeffrwatts.astroplanner.core.appcheck.NoAppCheckTokenSource
import com.jeffrwatts.astroplanner.core.database.databaseBuilder
import com.jeffrwatts.astroplanner.site.data.device.DeviceLocationDataSource
import com.jeffrwatts.astroplanner.site.data.device.AppleGeocoderDataSource
import com.jeffrwatts.astroplanner.site.data.device.GeocoderDataSource
import com.jeffrwatts.astroplanner.site.data.device.CoreLocationDeviceLocationDataSource
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual val platformModule: Module = module {
    single<HttpClientEngine> { Darwin.create() }
    single<AppCheckTokenSource> { NoAppCheckTokenSource }
    single { databaseBuilder() }
    single<DeviceLocationDataSource> { CoreLocationDeviceLocationDataSource() }
    single<GeocoderDataSource> { AppleGeocoderDataSource() }
    single<DeviceOrientationDataSource> { CoreMotionDeviceOrientationDataSource() }
    single<MagneticDeclinationDataSource> { TrueNorthMagneticDeclinationDataSource() }
}
