package com.jeffrwatts.astroplanner.objectdetails

import com.jeffrwatts.astroplanner.astro.EquatorialPosition
import com.jeffrwatts.astroplanner.astro.MoonPhase
import com.jeffrwatts.astroplanner.astro.SkyPosition
import com.jeffrwatts.astroplanner.skytonight.MoonSummary
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class NightChartTest {
    private fun night(start: String, end: String, transit: String = start, crossings: List<AltitudeCrossing> = emptyList()) = ObjectNight(
        night = null,
        chartStart = Instant.parse(start),
        chartEnd = Instant.parse(end),
        moon = MoonSummary(MoonPhase(0.5, true), null, null, upAtDusk = false),
        position = SkyPosition(45.0, 180.0, isRising = false),
        apparentEquatorial = EquatorialPosition(0.0, 0.0),
        transit = Instant.parse(transit),
        transitAltitudeDegrees = 70.0,
        rise = null,
        set = null,
        samples = emptyList(),
        minimumAltitudeDegrees = 30.0,
        minimumAltitudeCrossings = crossings,
    )

    @Test
    fun wholeHoursAwayFromTheEnds() {
        // 7:20 PM to 10:10 PM HST: 8 PM and 9 PM; 10 PM is within 30 minutes of the end.
        val ticks = night("2026-01-16T05:20:00Z", "2026-01-16T08:10:00Z").hourTicks(TimeZone.of("Pacific/Honolulu"))
        assertEquals(listOf(20, 21), ticks.map { it.hour })
        assertEquals(Instant.parse("2026-01-16T06:00:00Z"), ticks.first().time)
    }

    @Test
    fun hoursOnTheSitesClockInAHalfHourZone() {
        // India is UTC+5:30: 7:10 PM to 9:50 PM IST has 8 PM and 9 PM, at :30 past the hour in UTC.
        val ticks = night("2026-01-16T13:40:00Z", "2026-01-16T16:20:00Z").hourTicks(TimeZone.of("Asia/Kolkata"))
        assertEquals(listOf(20, 21), ticks.map { it.hour })
        assertEquals(Instant.parse("2026-01-16T14:30:00Z"), ticks.first().time)
    }

    @Test
    fun eventsInTimeOrder() {
        val crossings = listOf(
            AltitudeCrossing(Instant.parse("2026-01-16T06:30:00Z"), isRising = true),
            AltitudeCrossing(Instant.parse("2026-01-16T14:00:00Z"), isRising = false),
        )
        val events = night("2026-01-16T05:40:00Z", "2026-01-16T15:50:00Z", transit = "2026-01-16T10:00:00Z", crossings = crossings).chartEvents()
        assertEquals(
            listOf(ChartEventKind.RISES_ABOVE_MINIMUM, ChartEventKind.MERIDIAN, ChartEventKind.SETS_BELOW_MINIMUM),
            events.map { it.kind },
        )
        assertEquals(listOf(30.0, 70.0, 30.0), events.map { it.altitudeDegrees })
    }

    @Test
    fun transitOutsideTheChartIsLeftOut() {
        val events = night("2026-01-16T05:40:00Z", "2026-01-16T15:50:00Z", transit = "2026-01-16T20:00:00Z").chartEvents()
        assertEquals(emptyList(), events)
    }
}
