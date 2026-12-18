package com.jeffrwatts.astroplanner.android

import android.app.Application
import com.jeffrwatts.astroplanner.core.crashreporting.initCrashReporting
import com.jeffrwatts.astroplanner.di.sharedModules
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class AstroPlannerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // First, so crashes during startup are reported too.
        initCrashReporting(
            dsn = BuildConfig.SENTRY_DSN,
            environment = if (BuildConfig.DEBUG) "debug" else "release",
            release = "${BuildConfig.APPLICATION_ID}@${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}",
        )
        startKoin {
            androidContext(this@AstroPlannerApplication)
            modules(sharedModules())
        }
    }
}
