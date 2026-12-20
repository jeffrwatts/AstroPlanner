package com.jeffrwatts.astroplanner.core.format

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class ZonesTest {
    private val honolulu = TimeZone.of("Pacific/Honolulu")
    private val losAngeles = TimeZone.of("America/Los_Angeles")
    private val winter = Instant.parse("2026-01-15T08:00:00Z")

    @Test
    fun differentClocks() {
        assertTrue(differsFromPhoneZone(winter, zone = honolulu, phoneZone = losAngeles))
    }

    @Test
    fun sameClockUnderAnotherName() {
        assertFalse(differsFromPhoneZone(winter, zone = TimeZone.of("US/Pacific"), phoneZone = losAngeles))
    }

    @Test
    fun sameOffsetOnlyPartOfTheYear() {
        // Arizona keeps standard time: on Los Angeles's clock in summer, not in winter.
        val phoenix = TimeZone.of("America/Phoenix")
        assertTrue(differsFromPhoneZone(winter, zone = phoenix, phoneZone = losAngeles))
        assertFalse(differsFromPhoneZone(Instant.parse("2026-07-15T08:00:00Z"), zone = phoenix, phoneZone = losAngeles))
    }
}
