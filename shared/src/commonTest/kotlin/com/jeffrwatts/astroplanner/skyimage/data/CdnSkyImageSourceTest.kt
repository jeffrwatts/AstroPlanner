package com.jeffrwatts.astroplanner.skyimage.data

import com.jeffrwatts.astroplanner.astro.EquatorialPosition
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CdnSkyImageSourceTest {
    /**
     * The test vectors of AstroPlannerBackend `specs/sky-images.md` (right ascension given there in
     * degrees, here in hours): the backend writes images at these paths, so the app must ask for
     * exactly the same ones.
     */
    @Test
    fun pathsMatchTheBackendSpec() {
        val vectors = listOf(
            Triple(202.4696, 47.1952, "dss2color/5deg/202.4696_47.1952.jpg"),
            Triple(83.8187, -5.3897, "dss2color/5deg/83.8187_-5.3897.jpg"),
            Triple(0.0, -0.00004, "dss2color/5deg/0.0000_0.0000.jpg"),
            Triple(359.99996, 1.0, "dss2color/5deg/0.0000_1.0000.jpg"),
            Triple(-0.5, 1.0, "dss2color/5deg/359.5000_1.0000.jpg"),
            Triple(360.9, 1.0, "dss2color/5deg/0.9000_1.0000.jpg"),
            Triple(5.0, 90.0, "dss2color/5deg/5.0000_90.0000.jpg"),
        )
        for ((raDegrees, dec, path) in vectors) {
            assertEquals(path, skyImagePath(EquatorialPosition(raDegrees / 15.0, dec)), "ra=$raDegrees dec=$dec")
        }
    }

    @Test
    fun catalogPositionGivesTheBackendsPath() {
        // M51 as the catalog feed gives it (RA in hours): the same double arithmetic as the backend.
        assertEquals("dss2color/5deg/202.4696_47.1952.jpg", skyImagePath(EquatorialPosition(13.497975, 47.1951667)))
    }

    @Test
    fun wideImagesComeFromTheTenDegreeFolder() {
        val center = EquatorialPosition(13.497975, 47.1951667)
        val image = CdnSkyImageSource().imageAround(center, WIDE_FIELD_DEGREES)

        assertEquals("https://storage.googleapis.com/astroplanner-sky-images/dss2color/10deg/202.4696_47.1952.jpg", image.url)
        assertEquals(10.0, image.sizeDegrees)
        assertEquals(SkyViewImageSource().imageAround(center, WIDE_FIELD_DEGREES).url, image.fallbackUrl)
        assertTrue(image.fallbackUrl!!.contains("Size=10.0"), "the fallback is the same field")
    }

    @Test
    fun theFieldSizeSuitsTheFrame() {
        assertEquals(5, fieldDegreesFor(0.86, 0.58), "C8 with reducer, 1.0° across")
        assertEquals(10, fieldDegreesFor(4.48, 3.0), "RedCat 61, 5.4° across")
        assertEquals(10, fieldDegreesFor(3.99, 2.24), "Seestar S30, 4.6° across")
        assertEquals(5, fieldDegreesFor(null, null), "no setup")
    }

    @Test
    fun imageComesFromTheBucketWithSkyViewAsFallback() {
        val center = EquatorialPosition(13.497975, 47.1951667)
        val image = CdnSkyImageSource().imageAround(center)

        assertEquals("https://storage.googleapis.com/astroplanner-sky-images/dss2color/5deg/202.4696_47.1952.jpg", image.url)
        assertEquals(SkyViewImageSource().imageAround(center).url, image.fallbackUrl)
        assertEquals(center, image.center)
        assertEquals(5.0, image.sizeDegrees)
        assertEquals(3000, image.pixels)
    }
}
