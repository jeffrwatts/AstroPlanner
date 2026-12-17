package com.jeffrwatts.astroplanner.android

import android.app.Application
import com.jeffrwatts.astroplanner.di.sharedModules
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class AstroPlannerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@AstroPlannerApplication)
            modules(sharedModules())
        }
    }
}
