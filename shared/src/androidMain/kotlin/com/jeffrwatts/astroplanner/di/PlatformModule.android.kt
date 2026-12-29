package com.jeffrwatts.astroplanner.di

import com.jeffrwatts.astroplanner.alignment.data.device.AndroidDeviceOrientationDataSource
import com.jeffrwatts.astroplanner.alignment.data.device.AndroidMagneticDeclinationDataSource
import com.jeffrwatts.astroplanner.alignment.data.device.DeviceOrientationDataSource
import com.jeffrwatts.astroplanner.alignment.data.device.MagneticDeclinationDataSource
import com.jeffrwatts.astroplanner.core.appcheck.AppCheckTokenSource
import com.jeffrwatts.astroplanner.core.appcheck.FirebaseAppCheckTokenSource
import com.jeffrwatts.astroplanner.core.database.databaseBuilder
import com.jeffrwatts.astroplanner.site.data.device.AndroidGeocoderDataSource
import com.jeffrwatts.astroplanner.site.data.device.DeviceLocationDataSource
import com.jeffrwatts.astroplanner.site.data.device.FusedDeviceLocationDataSource
import com.jeffrwatts.astroplanner.site.data.device.GeocoderDataSource
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual val platformModule: Module = module {
    single<HttpClientEngine> { OkHttp.create() }
    single<AppCheckTokenSource> { FirebaseAppCheckTokenSource(androidContext(), errors = get()) }
    single { databaseBuilder(androidContext()) }
    single<DeviceLocationDataSource> { FusedDeviceLocationDataSource(androidContext()) }
    single<GeocoderDataSource> { AndroidGeocoderDataSource(androidContext()) }
    single<DeviceOrientationDataSource> { AndroidDeviceOrientationDataSource(androidContext()) }
    single<MagneticDeclinationDataSource> { AndroidMagneticDeclinationDataSource() }
}
