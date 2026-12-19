package com.jeffrwatts.astroplanner.preferences.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** In-memory [ObservingPreferencesRepository] with the real one's default and range. */
internal class FakeObservingPreferencesRepository : ObservingPreferencesRepository {
    private val minimumAltitude = MutableStateFlow(ObservingPreferencesRepository.DEFAULT_MINIMUM_ALTITUDE)

    override fun observeMinimumAltitude(): Flow<Double> = minimumAltitude

    override suspend fun setMinimumAltitude(degrees: Double) {
        val range = ObservingPreferencesRepository.MINIMUM_ALTITUDE_RANGE
        minimumAltitude.value = degrees.coerceIn(range.start, range.endInclusive)
    }
}
