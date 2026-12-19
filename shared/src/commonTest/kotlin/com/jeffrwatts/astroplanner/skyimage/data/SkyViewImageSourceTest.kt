package com.jeffrwatts.astroplanner.skyimage.data

import com.jeffrwatts.astroplanner.astro.EquatorialPosition
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SkyViewImageSourceTest {

    @Test
    fun requestsAFiveDegreeDssJpegCentredOnTheObject() {
        val image = SkyViewImageSource().imageAround(EquatorialPosition(13.4979, 47.1952))

        assertEquals(5.0, image.sizeDegrees)
        assertEquals(3000, image.pixels)
        assertTrue(image.url.startsWith("$SKYVIEW_URL?"))
        listOf("Survey=DSS", "Position=202.4685,47.1952", "coordinates=J2000", "Projection=Tan", "Size=5.0", "Pixels=3000", "Return=JPEG")
            .forEach { assertTrue(it in image.url, "$it in ${image.url}") }
    }

    @Test
    fun theSameObjectAlwaysGivesTheSameUrl() {
        val source = SkyViewImageSource()

        assertEquals(
            source.imageAround(EquatorialPosition(5.588133333, -5.391111)).url,
            source.imageAround(EquatorialPosition(5.588133334, -5.391112)).url,
        )
    }
}
