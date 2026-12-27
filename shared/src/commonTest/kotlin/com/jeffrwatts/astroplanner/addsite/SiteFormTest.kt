package com.jeffrwatts.astroplanner.addsite

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.site.model.NewSite
import kotlin.test.Test
import kotlin.test.assertEquals

class SiteFormTest {

    private val valid = SiteForm(name = " Mauna Kea ", latitude = "19.8207", longitude = "-155.4681", elevation = "4205", timeZoneId = "Pacific/Honolulu")

    @Test
    fun validFieldsMakeATrimmedSite() {
        assertEquals(
            SiteFormCheck.Valid(NewSite("Mauna Kea", GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu")),
            valid.check(),
        )
    }

    @Test
    fun aBlankElevationCountsAsSeaLevel() {
        assertEquals(0.0, (valid.copy(elevation = " ").check() as SiteFormCheck.Valid).site.location.elevationMeters)
    }

    @Test
    fun theFirstProblemIsReported() {
        assertEquals(SiteFormCheck.Invalid(SiteFormError.NAME_BLANK), valid.copy(name = "  ", latitude = "95").check())
        assertEquals(SiteFormCheck.Invalid(SiteFormError.LATITUDE_INVALID), valid.copy(latitude = "95").check())
        assertEquals(SiteFormCheck.Invalid(SiteFormError.LONGITUDE_INVALID), valid.copy(longitude = "east").check())
        assertEquals(SiteFormCheck.Invalid(SiteFormError.ELEVATION_INVALID), valid.copy(elevation = "high").check())
        assertEquals(SiteFormCheck.Invalid(SiteFormError.TIME_ZONE_UNKNOWN), valid.copy(timeZoneId = "Hawaii/Nowhere").check())
    }
}
