package com.jeffrwatts.astroplanner.preferences.data

import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import com.jeffrwatts.astroplanner.preferences.data.local.ObservingPreferencesDao
import com.jeffrwatts.astroplanner.preferences.data.local.ObservingPreferencesEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlin.time.Clock

/** How the user likes to observe. */
interface ObservingPreferencesRepository {
    /**
     * The altitude below which the user does not image, in degrees ([DEFAULT_MINIMUM_ALTITUDE]
     * until changed). Charts mark when objects cross it.
     */
    fun observeMinimumAltitude(): Flow<Double>

    /** Kept within [MINIMUM_ALTITUDE_RANGE]. */
    suspend fun setMinimumAltitude(degrees: Double)

    companion object {
        const val DEFAULT_MINIMUM_ALTITUDE = 30.0
        val MINIMUM_ALTITUDE_RANGE = 0.0..80.0
    }
}

internal class DefaultObservingPreferencesRepository(
    private val dao: ObservingPreferencesDao,
    private val dispatchers: AppDispatchers,
    private val clock: Clock = Clock.System,
) : ObservingPreferencesRepository {

    override fun observeMinimumAltitude(): Flow<Double> =
        dao.observe().map { it?.minimumAltitudeDegrees ?: ObservingPreferencesRepository.DEFAULT_MINIMUM_ALTITUDE }.flowOn(dispatchers.default)

    override suspend fun setMinimumAltitude(degrees: Double) {
        val range = ObservingPreferencesRepository.MINIMUM_ALTITUDE_RANGE
        dao.upsert(
            ObservingPreferencesEntity(
                minimumAltitudeDegrees = degrees.coerceIn(range.start, range.endInclusive),
                updatedAtEpochMillis = clock.now().toEpochMilliseconds(),
            ),
        )
    }
}
