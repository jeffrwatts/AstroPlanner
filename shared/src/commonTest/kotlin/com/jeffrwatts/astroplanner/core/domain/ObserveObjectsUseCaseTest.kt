package com.jeffrwatts.astroplanner.core.domain

import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
import com.jeffrwatts.astroplanner.deepsky.model.ObjectType
import com.jeffrwatts.astroplanner.lookup.model.FoundObject
import com.jeffrwatts.astroplanner.photometry.data.FakePhotometryRepository
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.photometry.model.PhotometryTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ObserveObjectsUseCaseTest {
    private val catalog = object : DeepSkyObjectRepository {
        override fun observeDeepSkyObjects() = MutableStateFlow(listOf(DeepSkyObject("m42", "Orion Nebula", 5.588, -5.39, ObjectType.NEBULA, "Emission Nebula", "Orion")))
        override suspend fun refresh() = RefreshResult.Success(1)
        override suspend fun saveCustomObject(found: FoundObject, name: String) = error("not used")
        override suspend fun removeCustomObject(objectId: String) = error("not used")
    }

    @Test
    fun photometryTargetsJoinTheCatalogAsStars() = runTest {
        val sa98 = PhotometryTarget("sa98", "SA 98", PhotometryKind.STANDARD_FIELD, 6.8666667, -0.33, 30, chartId = "X43505SJE")

        val objects = ObserveObjectsUseCase(catalog, FakePhotometryRepository(listOf(sa98)))().first()

        assertEquals(listOf("m42", "sa98"), objects.map { it.id })
        val field = objects[1]
        assertEquals(ObjectType.STANDARD_FIELD, field.type)
        assertEquals("Landolt standard field", field.subType)
        assertEquals("Monoceros", field.constellation)
        assertEquals(30, field.frameArcmin)
    }
}
