package com.jeffrwatts.astroplanner.alignment.data.device

import android.hardware.GeomagneticField
import com.jeffrwatts.astroplanner.astro.GeoLocation
import kotlin.time.Instant

/** Android's built-in World Magnetic Model. */
internal class AndroidMagneticDeclinationDataSource : MagneticDeclinationDataSource {
    override fun declinationDegrees(location: GeoLocation, at: Instant): Double = GeomagneticField(
        location.latitudeDegrees.toFloat(),
        location.longitudeDegrees.toFloat(),
        location.elevationMeters.toFloat(),
        at.toEpochMilliseconds(),
    ).declination.toDouble()
}
