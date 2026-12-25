package com.jeffrwatts.astroplanner.skytonight

import com.jeffrwatts.astroplanner.astro.Night
import com.jeffrwatts.astroplanner.planning.data.PlanningTimeRepository
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * The header's time controls, for a ViewModel that shows the sky at a time. The time is now
 * (every minute) or the planned time in [planning], which every such screen shares: a point in a
 * night chosen with the slider, a night stepped to by days or picked by date, or the start of
 * tonight. Work runs in the owning ViewModel's [scope].
 */
internal class PlanningTimeControls(
    private val planning: PlanningTimeRepository,
    private val sites: SiteRepository,
    private val computeSkyTonight: ComputeSkyTonightUseCase,
    private val clock: Clock,
    private val computeDispatcher: CoroutineDispatcher,
    private val scope: CoroutineScope,
) {
    /** The time to show: the planned time, or now, refreshed on every tick. */
    fun shownTime(ticks: Flow<Unit>): Flow<Instant> =
        combine(planning.plannedTime, ticks.onStart { emit(Unit) }) { planned, _ -> planned ?: clock.now() }

    /** Moves within [night]: [fraction] 0 is dusk, 1 is dawn. */
    fun scrubNight(night: Night?, fraction: Float) {
        night ?: return
        planning.plan(night.darkStart + (night.darkEnd - night.darkStart) * fraction.coerceIn(0f, 1f).toDouble())
    }

    /** Shows the start of [night], the coming one (used during the day). */
    fun showTonight(night: Night?) {
        planning.plan(night?.darkStart ?: return)
    }

    /**
     * Moves the shown time by whole days (negative for earlier). A time that lands in daylight
     * moves to the start of that evening's night, so the screen always shows a night.
     */
    fun shiftNights(nights: Int) {
        val target = (planning.plannedTime.value ?: clock.now()) + nights.days
        scope.launch { planning.plan(snapToNight(target)) }
    }

    /** Shows the start of the night that begins on the evening of [date], in [zoneId]. */
    fun selectNight(date: LocalDate, zoneId: String?) {
        val zone = zoneId?.let { TimeZone.of(it) } ?: return
        val noon = date.atTime(LocalTime(NOON, 0)).toInstant(zone)
        scope.launch { planning.plan(snapToNight(noon)) }
    }

    fun returnToNow() = planning.plan(null)

    private suspend fun snapToNight(target: Instant): Instant {
        val location = sites.observeActiveSite().first().location ?: return target
        val night = withContext(computeDispatcher) { computeSkyTonight.nightAround(location, target) } ?: return target
        return if (target < night.darkStart) night.darkStart else target
    }

    private companion object {
        const val NOON = 12
    }
}

/** Emits once a minute, aligned to the start of each minute. */
internal fun everyMinute(clock: Clock = Clock.System): Flow<Unit> = flow {
    while (true) {
        val millisIntoMinute = clock.now().toEpochMilliseconds() % 60_000
        delay(1.minutes.inWholeMilliseconds - millisIntoMinute)
        emit(Unit)
    }
}
