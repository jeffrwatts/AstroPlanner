package com.jeffrwatts.astroplanner.alignment.data.device

import kotlin.test.Test
import kotlin.test.assertEquals

class CoreMotionAxesTest {
    @Test
    fun flatScreenUpTopToNorthIsTheWorldFrame() {
        // Phone x = east = −(reference y), phone y = north = reference x, phone z = up.
        // M takes reference to phone, so its rows are the phone axes in reference coordinates.
        val world = toWorld(
            0.0, -1.0, 0.0,
            1.0, 0.0, 0.0,
            0.0, 0.0, 1.0,
        )
        assertEquals(listOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0), world.map { it + 0.0 })
    }

    @Test
    fun flatTopToEast() {
        // Phone y (top) points east, so phone x points south.
        // Phone x in reference coords: south = (−1, 0, 0); phone y: east = (0, −1, 0).
        val world = toWorld(
            -1.0, 0.0, 0.0,
            0.0, -1.0, 0.0,
            0.0, 0.0, 1.0,
        )
        // Row-major phone→world: columns are the phone axes in (east, north, up).
        // Phone x = south = (0, −1, 0); phone y = east = (1, 0, 0); phone z = up.
        assertEquals(listOf(0.0, 1.0, 0.0, -1.0, 0.0, 0.0, 0.0, 0.0, 1.0), world.map { it + 0.0 })
    }
}
