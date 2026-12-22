package com.jeffrwatts.astroplanner.astro

import io.github.cosinekitty.astronomy.constellation

/** An IAU constellation: its name ("Orion") and three-letter abbreviation ("Ori"). */
data class Constellation(val name: String, val abbreviation: String)

/** Which constellation a position lies in, by the IAU boundaries (Astronomy Engine, ADR 0012). */
object Constellations {
    /** The constellation containing the J2000 position [rightAscensionHours], [declinationDegrees]. */
    fun at(rightAscensionHours: Double, declinationDegrees: Double): Constellation {
        val info = constellation(rightAscensionHours, declinationDegrees)
        return Constellation(info.name, info.symbol)
    }
}
