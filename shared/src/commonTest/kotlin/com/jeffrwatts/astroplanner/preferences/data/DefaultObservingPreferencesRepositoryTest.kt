package com.jeffrwatts.astroplanner.preferences.data

import com.jeffrwatts.astroplanner.core.coroutines.RecordingDispatcher
import com.jeffrwatts.astroplanner.core.coroutines.UnconfinedDispatchers
import com.jeffrwatts.astroplanner.core.coroutines.recordingDispatchers
import com.jeffrwatts.astroplanner.preferences.data.local.ObservingPreferencesDao
import com.jeffrwatts.astroplanner.preferences.data.local.ObservingPreferencesEntity
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DefaultObservingPreferencesRepositoryTest {

    private val dao = FakeObservingPreferencesDao()
    private val repository = DefaultObservingPreferencesRepository(dao, UnconfinedDispatchers)

    /** ADR 0041: the mapping behind each Flow runs off the collector's thread, which in the app is the main thread. */
    @Test
    fun flowsMapOnTheDefaultDispatcher() = runTest {
        val recording = RecordingDispatcher()
        val mainSafe = DefaultObservingPreferencesRepository(dao, recordingDispatchers(recording))
        val before1 = recording.dispatches
        mainSafe.observeMinimumAltitude().first()
        assertTrue(recording.dispatches > before1, "observeMinimumAltitude mapped on the collector's thread")
    }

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
