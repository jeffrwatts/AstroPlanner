package com.jeffrwatts.astroplanner.site.model

import com.jeffrwatts.astroplanner.astro.GeoLocation
import kotlin.test.Test
import kotlin.test.assertFailsWith

class NewSiteTest {
    private val ok = GeoLocation(19.82, -155.47, 4205.0)

    @Test
    fun acceptsValidSite() {
        NewSite("Mauna Kea", ok, "Pacific/Honolulu")
    }

    @Test
    fun rejectsBlankName() {
        assertFailsWith<IllegalArgumentException> { NewSite("  ", ok, "Pacific/Honolulu") }
    }

    @Test
    fun rejectsUnknownTimeZone() {
        assertFailsWith<IllegalArgumentException> { NewSite("Mauna Kea", ok, "Hawaii/Nowhere") }
    }

    @Test
    fun rejectsOutOfRangeCoordinates() {
        assertFailsWith<IllegalArgumentException> { NewSite("X", GeoLocation(91.0, 0.0), "UTC") }
        assertFailsWith<IllegalArgumentException> { NewSite("X", GeoLocation(0.0, 181.0), "UTC") }
    }
}
