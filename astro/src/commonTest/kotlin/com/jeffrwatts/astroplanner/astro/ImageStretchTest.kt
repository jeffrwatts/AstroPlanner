package com.jeffrwatts.astroplanner.astro

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ImageStretchTest {
    /** Mostly sky around [peak], a few bright stars. */
    private fun field(peak: Int): IntArray {
        val h = IntArray(256)
        for (d in -6..6) h[peak + d] = 1000 - 120 * abs(d)
        for (i in 240..255) h[i] = 3
        return h
    }

    @Test fun findsBackgroundNearThePeak() {
        assertEquals(195.0, ImageStretch.backgroundLevel(field(195))!!, 2.0)
        assertEquals(148.0, ImageStretch.backgroundLevel(field(148))!!, 2.0)
    }

    @Test fun emptyHistogramHasNoBackground() {
        assertNull(ImageStretch.backgroundLevel(IntArray(256)))
    }

    @Test fun maxContrastDarkensEveryFieldTheSame() {
        val m51 = ImageStretch.stretch(148.0, 1.0)
        val ngc = ImageStretch.stretch(195.0, 1.0)
        assertEquals(135.0, m51.blackPoint, 0.5)
        assertTrue(ngc.blackPoint < 195.0)
        val a = m51.apply(148.0)
        val b = ngc.apply(195.0)
        assertTrue(abs(a - b) < 1.0, "backgrounds after stretch: $a vs $b")
        assertTrue(b < 40.0, "dark enough: $b")
    }

    @Test fun fixedBlackPointLeavesBrightBackgroundWashedOut() {
        // The previous behaviour: black point 135 whatever the field.
        val fixed = Stretch(135.0, 255.0 / 120.0)
        assertTrue(fixed.apply(195.0) > 100.0)
        assertTrue(ImageStretch.stretch(195.0, 1.0).apply(195.0) < 40.0)
    }

    @Test fun zeroContrastLeavesImageUnchanged() {
        val s = ImageStretch.stretch(195.0, 0.0)
        assertEquals(Stretch(0.0, 1.0), s)
        assertEquals(100.0, s.apply(100.0), 1e-9)
        assertEquals(Stretch(0.0, 1.0), ImageStretch.stretch(null, 1.0))
    }

    @Test fun darkSkyContrastBrightensFaintDetail() {
        val s = ImageStretch.stretch(34.0, 1.0)
        assertTrue(s.apply(60.0) > 80.0, "faint nebulosity lifted: ${s.apply(60.0)}")
        assertTrue(s.gain > 1.4, "gain ${s.gain}")
        assertEquals(255.0, s.apply(255.0), 1e-9)
    }

    @Test fun darkSkyEffectGrowsWithContrast() {
        val half = ImageStretch.stretch(34.0, 0.5).apply(60.0)
        val full = ImageStretch.stretch(34.0, 1.0).apply(60.0)
        assertTrue(half > 60.0 && full > half, "$half $full")
    }

    @Test fun brightSkyKeepsWhitePointAt255() {
        val s = ImageStretch.stretch(148.0, 1.0)
        assertEquals(255.0 / (255.0 - s.blackPoint), s.gain, 1e-9)
    }

    @Test fun starsStayWhite() {
        assertEquals(255.0, ImageStretch.stretch(195.0, 1.0).apply(255.0), 1e-9)
    }
}
