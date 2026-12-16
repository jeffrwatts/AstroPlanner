package com.jeffrwatts.astroplanner

import android.os.Build

private class AndroidPlatform : Platform {
    override val name: String = "Android ${Build.VERSION.RELEASE}"
}

actual fun currentPlatform(): Platform = AndroidPlatform()
