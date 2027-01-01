package com.jeffrwatts.astroplanner.campaigns.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jeffrwatts.astroplanner.campaigns.data.network.CampaignNetworkDataSource
import com.jeffrwatts.astroplanner.campaigns.data.network.NetworkCampaignsFile
import com.jeffrwatts.astroplanner.core.coroutines.RecordingDispatcher
import com.jeffrwatts.astroplanner.core.coroutines.UnconfinedDispatchers
import com.jeffrwatts.astroplanner.core.coroutines.recordingDispatchers
import com.jeffrwatts.astroplanner.core.data.RefreshError
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.core.database.AstroPlannerDatabase
import com.jeffrwatts.astroplanner.photometry.data.local.AddedTargetEntity
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryIndexEntity
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryIndexInfoEntity
import com.jeffrwatts.astroplanner.photometry.data.toDomain
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** The repository over the DAOs' real SQL and the `photometry_entries` view, on an in-memory database. */
@RunWith(RobolectricTestRunner::class)
class CampaignRepositoryTest {

    private val database = Room.inMemoryDatabaseBuilder<AstroPlannerDatabase>(ApplicationProvider.getApplicationContext()).build()
    private var now = Instant.parse("2026-12-28T08:00:00Z")
    private val clock = object : Clock { override fun now() = now }
    private val network = FakeNetwork(file(FILE))
    private val repository = OfflineFirstCampaignRepository(network, database.campaignDao(), UnconfinedDispatchers, clock)
    private val photometry = database.photometryDao()

    @After
    fun closeDatabase() = database.close()

    private class FakeNetwork(var file: NetworkCampaignsFile) : CampaignNetworkDataSource {
        var fail = false
        var downloads = 0
        override suspend fun fetchCampaigns(): NetworkCampaignsFile {
            if (fail) throw IOException("offline")
            downloads++
            return file
        }
    }

    /** MP UMa as the photometry index has it. */
    private val mpUma = PhotometryIndexEntity(
        targetId = "vsx136545", kind = "variable", displayName = "MP UMa", searchKey = "mpuma", raHours = 11.343798, decDegrees = 39.35017,
        frameArcmin = 30, vsxOid = 136545, variableType = "HADS", magnitudeBright = 11.74, magnitudeFaint = 11.85, magnitudeBand = "V",
        periodDays = 0.0712805, periodUncertaintyDays = 5e-8, epochHjd = 2456824.769, epochKind = "max",
    )

    private suspend fun withIndex() = photometry.replaceIndex(listOf(mpUma), PhotometryIndexInfoEntity(vsxVersion = "2026-10-18", downloadedAtEpochMillis = 0))

    /** ADR 0041: the mapping behind each Flow runs off the collector's thread, which in the app is the main thread. */
    @Test
    fun flowsMapOnTheDefaultDispatcher() = runTest {
        val recording = RecordingDispatcher()
        val mainSafe = OfflineFirstCampaignRepository(network, database.campaignDao(), recordingDispatchers(recording), clock)
        val before1 = recording.dispatches
        mainSafe.observeCampaigns().first()
        assertTrue(recording.dispatches > before1, "observeCampaigns mapped on the collector's thread")
        val before2 = recording.dispatches
        mainSafe.observeCampaign(926).first()
        assertTrue(recording.dispatches > before2, "observeCampaign mapped on the collector's thread")
        val before3 = recording.dispatches
        mainSafe.observeCampaignsByTarget().first()
        assertTrue(recording.dispatches > before3, "observeCampaignsByTarget mapped on the collector's thread")
        val before4 = recording.dispatches
        mainSafe.observeCampaignTargets().first()
        assertTrue(recording.dispatches > before4, "observeCampaignTargets mapped on the collector's thread")
    }

    @Test
    fun campaignsAreListedNewestFirstWithTheirTargetCounts() = runTest {
        assertEquals(RefreshResult.Success(2), repository.refresh())

        val list = repository.observeCampaigns().first()
        assertEquals(listOf(938, 926), list.map { it.id })
        assertEquals(LocalDate(2027, 4, 30), list[0].endDate)
        assertEquals(listOf(2, 3), list.map { it.targetCount })
    }

    @Test
    fun aCampaignsTargetsAreIndexStarsCampaignStarsOrUnresolved() = runTest {
        withIndex()
        repository.refresh()

        val c926 = assertNotNull(repository.observeCampaign(926).first())
        assertEquals("https://forums.aavso.org/t/926", c926.forumUrl)
        val (v380, unknown, hs) = c926.targets
        assertEquals("V380 Oph", v380.name, "the campaign's spelling")
        assertEquals("V0380 Oph", v380.target?.name, "VSX's name")
        assertNull(v380.target?.ephemeris, "a campaign star has no ephemeris")
        assertNull(unknown.target)
        assertEquals("V0623 Cam", hs.target?.name, "an alias resolved to its VSX name")

        val mp = assertNotNull(repository.observeCampaign(938).first()).targets.first()
        assertNotNull(mp.target?.ephemeris, "an index star keeps its ephemeris")
    }

    @Test
    fun aCampaignStarCanBeSearchedAddedAndOpenedLikeAnIndexStar() = runTest {
        withIndex()
        repository.refresh()

        assertEquals(listOf("vsx20866"), photometry.search("v380oph", null, 10).map { it.targetId })
        photometry.insertAdded(AddedTargetEntity("vsx20866", 1, updatedAtEpochMillis = 1))
        assertEquals(listOf("V0380 Oph"), photometry.observeAdded().first().map { it.entry.displayName })
        assertEquals("variable", photometry.addedFetchDates().single().kind, "so it is fetched and prepared as a variable")
        assertEquals(1, photometry.search("mpuma", null, 10).size, "a star in the index and a campaign is listed once")
    }

    @Test
    fun anEndedCampaignKeepsTheStarsTheUserAdded() = runTest {
        repository.refresh()
        photometry.insertAdded(AddedTargetEntity("vsx20866", 1, updatedAtEpochMillis = 1))
        assertEquals(listOf("vsx132207"), photometry.search("v623cam", null, 10).map { it.targetId })

        network.file = network.file.copy(campaigns = network.file.campaigns.filter { it.id != 926 })
        now += 13.hours
        repository.refresh()

        assertEquals(listOf(938), repository.observeCampaigns().first().map { it.id })
        assertEquals(listOf("V0380 Oph"), photometry.observeAdded().first().map { it.entry.toDomain().name }, "still on the tab")
        assertTrue(photometry.search("v623cam", null, 10).isEmpty(), "a star no one added goes with its campaign")
    }

    @Test
    fun eachStarListsTheCampaignsAskingForIt() = runTest {
        repository.refresh()

        val byTarget = repository.observeCampaignsByTarget().first()
        assertEquals(listOf(938), byTarget["vsx136545"])
        assertEquals(listOf(926), byTarget["vsx20866"])
    }

    @Test
    fun aFreshFileIsNotDownloadedAgainAndAFailureKeepsTheCachedOne() = runTest {
        repository.refresh()
        now += 1.hours
        repository.refresh()
        assertEquals(1, network.downloads)

        network.fail = true
        now += 12.hours
        assertEquals(RefreshResult.Failure(RefreshError.NETWORK), repository.refresh())
        assertEquals(2, repository.observeCampaigns().first().size)
    }

    private fun file(text: String) = Json { ignoreUnknownKeys = true }.decodeFromString(NetworkCampaignsFile.serializer(), text)

    private companion object {
        const val FILE = """{"version":1,"fetchedAt":"2026-12-28T11:00:05Z","credits":[],"campaigns":[
            {"id":938,"title":"Finding Phase-Step delta Scuti Variables","abstract":"…","startDate":"2026-07-14","endDate":"2027-04-30",
             "requestedDataTypes":"Photometry","forumUrl":"https://forums.aavso.org/t/938","targets":[
              {"name":"MP UMa","id":"vsx136545","inIndex":true,"raHours":11.343798,"decDegrees":39.35017,"vsxOid":136545,"variableType":"HADS"},
              {"name":"GSC 03308-00462","id":"vsx249673","raHours":6.6,"decDegrees":44.1,"vsxOid":249673,"variableType":"DSCT","magnitudeBright":12.13}]},
            {"id":926,"title":"Monitoring Cataclysmic Variables","abstract":"…","startDate":"2026-05-13","endDate":"2027-04-30",
             "requestedDataTypes":"Photometry","forumUrl":"https://forums.aavso.org/t/926","targets":[
              {"name":"V380 Oph","id":"vsx20866","vsxName":"V0380 Oph","raHours":17.8371173,"decDegrees":6.09147,"vsxOid":20866,"variableType":"NL/VY","magnitudeBright":14.3,"magnitudeFaint":19.0,"magnitudeBand":"V"},
              {"name":"Unknown 1"},
              {"name":"HS 0506+7725","id":"vsx132207","vsxName":"V0623 Cam","raHours":5.2,"decDegrees":77.4,"vsxOid":132207,"variableType":"NL/VY"}]}
        ]}"""
    }
}
