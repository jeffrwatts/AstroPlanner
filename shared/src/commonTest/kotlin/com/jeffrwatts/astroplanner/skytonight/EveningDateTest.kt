package com.jeffrwatts.astroplanner.skytonight

import com.jeffrwatts.astroplanner.astro.MoonPhase
import com.jeffrwatts.astroplanner.astro.Night
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class EveningDateTest {
    private val zone = TimeZone.of("Pacific/Honolulu")
    // Dusk 7:40 PM HST on 15 Jan, dawn 5:50 AM on the 16th.
    private val night = Night(Instant.parse("2026-01-16T05:40:00Z"), Instant.parse("2026-01-16T15:50:00Z"))
    private val sky = SkyTonight(night, MoonSummary(MoonPhase(0.5, true), null, null, upAtDusk = false), emptyList())

    @Test
    fun afterMidnightStillTheEveningBefore() {
        val state = SkyTonightUiState(time = Instant.parse("2026-01-16T12:00:00Z"), nightProgress = 0.6f, sky = sky)
        assertEquals(LocalDate(2026, 1, 15), state.eveningDate(zone))
    }

    @Test
    fun daytimeIsTheTimeShown() {
        val state = SkyTonightUiState(time = Instant.parse("2026-01-16T22:00:00Z"), nightProgress = null, sky = sky)
        assertEquals(LocalDate(2026, 1, 16), state.eveningDate(zone))
    }

    @Test
    fun nothingKnownYetIsNow() {
        assertEquals(LocalDate(2026, 3, 1), SkyTonightUiState().eveningDate(zone, now = Instant.parse("2026-03-01T20:00:00Z")))
    }
}
