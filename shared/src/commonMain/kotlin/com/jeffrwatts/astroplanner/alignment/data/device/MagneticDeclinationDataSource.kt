package com.jeffrwatts.astroplanner.alignment.data.device

import com.jeffrwatts.astroplanner.astro.GeoLocation
import kotlin.time.Instant

/** Angle from true to magnetic north at a place and time, east positive, from a field model. */
internal interface MagneticDeclinationDataSource {
    fun declinationDegrees(location: GeoLocation, at: Instant): Double
}
