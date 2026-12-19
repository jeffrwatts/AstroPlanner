package com.jeffrwatts.astroplanner.preferences.data

import com.jeffrwatts.astroplanner.preferences.data.local.ObservingPreferencesDao
import com.jeffrwatts.astroplanner.preferences.data.local.ObservingPreferencesEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DefaultObservingPreferencesRepositoryTest {

    private val dao = FakeObservingPreferencesDao()
    private val repository = DefaultObservingPreferencesRepository(dao)

    @Test
    fun minimumAltitudeDefaultsToThirtyDegrees() = runTest {
        assertEquals(30.0, repository.observeMinimumAltitude().first())
    }

    @Test
    fun aChosenMinimumAltitudeIsKeptWithinRange() = runTest {
        repository.setMinimumAltitude(25.0)
        assertEquals(25.0, repository.observeMinimumAltitude().first())

        repository.setMinimumAltitude(95.0)
        assertEquals(80.0, repository.observeMinimumAltitude().first())

        repository.setMinimumAltitude(-5.0)
        assertEquals(0.0, repository.observeMinimumAltitude().first())
    }
}

private class FakeObservingPreferencesDao : ObservingPreferencesDao {
    private val row = MutableStateFlow<ObservingPreferencesEntity?>(null)
    override fun observe(): Flow<ObservingPreferencesEntity?> = row
    override suspend fun upsert(preferences: ObservingPreferencesEntity) { row.value = preferences }
}
