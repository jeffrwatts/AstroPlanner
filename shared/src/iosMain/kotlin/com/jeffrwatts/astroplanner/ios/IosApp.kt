package com.jeffrwatts.astroplanner.ios

import com.jeffrwatts.astroplanner.core.crashreporting.initCrashReporting
import com.jeffrwatts.astroplanner.di.sharedModules
import org.koin.core.context.startKoin

/**
 * The iOS app's start-up, called once from the SwiftUI `App`'s initializer: crash reporting
 * first, so start-up crashes are reported, then dependency injection. Mirrors
 * `AstroPlannerApplication.onCreate` on Android.
 */
fun startAstroPlanner(sentryDsn: String, environment: String, release: String) {
    initCrashReporting(dsn = sentryDsn, environment = environment, release = release)
    startKoin { modules(sharedModules()) }
}
