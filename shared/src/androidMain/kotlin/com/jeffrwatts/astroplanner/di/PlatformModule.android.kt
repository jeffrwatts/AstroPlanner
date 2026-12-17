package com.jeffrwatts.astroplanner.di

import com.jeffrwatts.astroplanner.core.database.databaseBuilder
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual val platformModule: Module = module {
    single<HttpClientEngine> { OkHttp.create() }
    single { databaseBuilder(androidContext()) }
}
