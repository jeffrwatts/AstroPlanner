package com.jeffrwatts.astroplanner.fieldofview

import com.jeffrwatts.astroplanner.astro.ImageStretch
import kotlin.test.Test
import kotlin.test.assertEquals

class FieldContrastTest {
    @Test
    fun mappingIsTheStretchOnAZeroToOneScale() {
        val stretch = ImageStretch.stretch(148.0, 0.75)
        val mapping = FieldContrast.mapping(148.0, 0.75)
        for (level in listOf(0.0, 100.0, 148.0, 200.0)) {
            val expected = (level - stretch.blackPoint) * stretch.gain / 255.0
            assertEquals(expected, level / 255.0 * mapping.gain + mapping.offset, 1e-9)
        }
    }

    @Test
    fun noContrastOrNoMeasurementIsTheIdentity() {
        for (mapping in listOf(FieldContrast.mapping(null, 0.75), FieldContrast.mapping(148.0, 0.0))) {
            assertEquals(1.0, mapping.gain)
            assertEquals(0.0, mapping.offset, 1e-12)
        }
    }

    @Test
    fun backgroundIsTheCommonestGrey() {
        val histogram = List(256) { if (it == 40) 1000 else 1 }
        // Smoothed over ±2 bins, so the first bin whose window reaches the peak.
        assertEquals(40.0, FieldContrast.backgroundLevel(histogram)!!, 2.0)
    }
}
