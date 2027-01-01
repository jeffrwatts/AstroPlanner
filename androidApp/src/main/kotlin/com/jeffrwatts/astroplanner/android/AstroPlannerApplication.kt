package com.jeffrwatts.astroplanner.android

import android.app.Application
import android.os.Build
import android.provider.Settings
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.jeffrwatts.astroplanner.android.image.SuccessOnlyCacheStrategy
import com.jeffrwatts.astroplanner.core.sync.StartupSync
import com.jeffrwatts.astroplanner.skyimage.data.SKY_IMAGE_USER_AGENT
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import com.jeffrwatts.astroplanner.core.crashreporting.initCrashReporting
import com.jeffrwatts.astroplanner.di.sharedModules
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class AstroPlannerApplication : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        // First, so crashes during startup are reported too.
        initCrashReporting(
            dsn = BuildConfig.SENTRY_DSN,
            environment = if (BuildConfig.DEBUG) "debug" else "release",
            release = "${BuildConfig.APPLICATION_ID}@${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}",
            // Play's pre-launch report runs on Firebase Test Lab devices, which set this; Play's app
            // review runs on emulators that don't.
            onTestDevice = Settings.System.getString(contentResolver, "firebase.test.lab") == "true" || isEmulator(),
        )
        // Before anything asks for an App Check token. Auto-refresh is off so tokens are fetched
        // only when a lookup needs one, not on every launch (each Play Integrity call counts
        // against a daily quota). FirebaseApp is null when the Firebase config resources are
        // missing, as in some host tests; lookups then go without a token.
        FirebaseApp.initializeApp(this)?.let { app ->
            FirebaseAppCheck.getInstance(app).installAppCheckProviderFactory(appCheckProviderFactory(), false)
        }
        startKoin {
            androidContext(this@AstroPlannerApplication)
            modules(sharedModules())
        }.koin.get<StartupSync>().start()
    }

    /**
     * The app's image loader. A 3000-pixel survey image is a few megabytes, so reads get a minute
     * on a slow connection rather than OkHttp's 10-second default. Every image request names the
     * app, so image services can see who is asking. Only images are kept on disk, never error
     * answers ([SuccessOnlyCacheStrategy]).
     */
    @OptIn(ExperimentalCoilApi::class)
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(
                OkHttpNetworkFetcherFactory(
                    callFactory = {
                        OkHttpClient.Builder()
                            .readTimeout(60, TimeUnit.SECONDS)
                            .addInterceptor { chain ->
                                chain.proceed(chain.request().newBuilder().header("User-Agent", SKY_IMAGE_USER_AGENT).build())
                            }
                            .build()
                    },
                    cacheStrategy = { SuccessOnlyCacheStrategy() },
                ),
            )
        }
        .build()
}

/** True on an Android emulator image, which can never pass Play Integrity. */
private fun isEmulator(): Boolean =
    Build.HARDWARE in setOf("ranchu", "goldfish") || Build.PRODUCT.startsWith("sdk_gphone") || Build.FINGERPRINT.startsWith("generic")
