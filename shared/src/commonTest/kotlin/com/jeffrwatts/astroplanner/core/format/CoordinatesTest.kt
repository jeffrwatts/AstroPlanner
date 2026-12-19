package com.jeffrwatts.astroplanner.core.format

import kotlin.test.Test
import kotlin.test.assertEquals

class CoordinatesTest {
    @Test
    fun rightAscension() {
        assertEquals("20h 22m 14s", formatRightAscension(20.3704694))
        assertEquals("5h 35m 17s", formatRightAscension(5.5881))
        assertEquals("0h 00m 00s", formatRightAscension(23.99999999), "rounds up past 24h to 0h")
    }

    @Test
    fun declination() {
        assertEquals("+40° 15′ 24″", formatDeclination(40.2566944))
        assertEquals("−5° 23′ 28″", formatDeclination(-5.3911))
        assertEquals("+0° 00′ 00″", formatDeclination(-0.00001), "no minus sign on zero")
    }
}
