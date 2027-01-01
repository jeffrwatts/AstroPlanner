package com.jeffrwatts.astroplanner.ios

import com.jeffrwatts.astroplanner.core.appcheck.AppCheckTokenSource
import com.jeffrwatts.astroplanner.core.appcheck.IosAppCheckTokenSource
import com.jeffrwatts.astroplanner.core.appcheck.IosAppCheckTokens
import com.jeffrwatts.astroplanner.core.crashreporting.initCrashReporting
import com.jeffrwatts.astroplanner.core.sync.StartupSync
import com.jeffrwatts.astroplanner.di.sharedModules
import org.koin.core.context.startKoin
import org.koin.dsl.module

/**
 * The iOS app's start-up, called once from the SwiftUI `App`'s initializer: crash reporting
 * first, so start-up crashes are reported, then dependency injection, then the app-wide
 * refreshes ([StartupSync]). Mirrors
 * `AstroPlannerApplication.onCreate` on Android. [appCheckTokens] is the app's Firebase App Check, or
 * null when Firebase isn't configured.
 */
fun startAstroPlanner(sentryDsn: String, environment: String, release: String, appCheckTokens: IosAppCheckTokens?) {
    initCrashReporting(dsn = sentryDsn, environment = environment, release = release)
    startKoin {
        modules(sharedModules())
        // Without Firebase configured (no GoogleService-Info.plist, as in local and CI builds),
        // the platform module's NoAppCheckTokenSource stays: requests go out without a token.
        appCheckTokens?.let { tokens ->
            allowOverride(true)
            modules(module { single<AppCheckTokenSource> { IosAppCheckTokenSource(tokens, errors = get()) } })
        }
    }.koin.get<StartupSync>().start()
}
