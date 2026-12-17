package com.jeffrwatts.astroplanner

/** Describes the platform the shared code is running on. */
interface Platform {
    val name: String
}

expect fun currentPlatform(): Platform

/** Builds the app title line shown by the scaffold screen. */
fun appTitle(platform: Platform = currentPlatform()): String = "AstroPlanner on ${platform.name}"
