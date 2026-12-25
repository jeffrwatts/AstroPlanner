package com.jeffrwatts.astroplanner.planning.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Instant

/**
 * The time the user is planning for, shared by the tabs that show the sky at a time (Tonight and
 * My list), so moving it on one moves it on the other. Null means now. It lives for the app's
 * process: a fresh start shows now.
 */
interface PlanningTimeRepository {
    val plannedTime: StateFlow<Instant?>

    /** Plans for [time], or returns to now with null. */
    fun plan(time: Instant?)
}

/** Holds the planned time in memory. */
class InMemoryPlanningTimeRepository : PlanningTimeRepository {
    private val time = MutableStateFlow<Instant?>(null)

    override val plannedTime: StateFlow<Instant?> = time.asStateFlow()

    override fun plan(time: Instant?) {
        this.time.value = time
    }
}
