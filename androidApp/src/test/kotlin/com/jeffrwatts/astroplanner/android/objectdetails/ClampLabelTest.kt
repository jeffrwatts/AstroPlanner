package com.jeffrwatts.astroplanner.android.objectdetails

import kotlin.test.Test
import kotlin.test.assertEquals

/** A chart label must never crash the draw pass when the canvas is smaller than the label. */
class ClampLabelTest {
    @Test
    fun returnsMinWhenRangeIsEmpty() {
        assertEquals(0f, clampLabel(10f, 0f, -34f))
    }

    @Test
    fun clampsWithinNormalRange() {
        assertEquals(5f, clampLabel(5f, 0f, 10f))
        assertEquals(10f, clampLabel(15f, 0f, 10f))
        assertEquals(0f, clampLabel(-3f, 0f, 10f))
    }
}
