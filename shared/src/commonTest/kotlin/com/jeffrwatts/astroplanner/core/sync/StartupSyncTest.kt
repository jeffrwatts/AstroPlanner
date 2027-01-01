package com.jeffrwatts.astroplanner.core.sync

import com.jeffrwatts.astroplanner.campaigns.data.CampaignRepository
import com.jeffrwatts.astroplanner.campaigns.data.FakeCampaignRepository
import com.jeffrwatts.astroplanner.core.data.RefreshResult
import com.jeffrwatts.astroplanner.image.data.FakeObjectImageRepository
import com.jeffrwatts.astroplanner.photometry.data.FakePhotometryRepository
import com.jeffrwatts.astroplanner.photometry.data.PhotometryRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration

class StartupSyncTest {

    private val images = FakeObjectImageRepository()
    private val order = mutableListOf<String>()
    private val fakeCampaigns = FakeCampaignRepository()
    private val fakePhotometry = FakePhotometryRepository()
    private val campaigns = object : CampaignRepository by fakeCampaigns {
        override suspend fun refresh(maxAge: Duration): RefreshResult = fakeCampaigns.refresh(maxAge).also { order += "campaigns" }
    }
    private val photometry = object : PhotometryRepository by fakePhotometry {
        override suspend fun refresh(maxIndexAge: Duration): RefreshResult = fakePhotometry.refresh(maxIndexAge).also { order += "photometry" }
    }

    @Test
    fun startRefreshesEachOnce() = runTest {
        val sync = StartupSync(images, campaigns, photometry, backgroundScope)

        sync.start()
        sync.start()
        testScheduler.runCurrent()

        assertEquals(1, images.refreshCount)
        assertEquals(listOf("campaigns", "photometry"), order)
    }

    @Test
    fun nothingRefreshesUntilStarted() = runTest {
        StartupSync(images, campaigns, photometry, backgroundScope)
        testScheduler.runCurrent()

        assertEquals(0, images.refreshCount)
        assertEquals(emptyList(), order)
    }

    /** A star only in a campaign has no entry, and so no file, until the campaigns are stored. */
    @Test
    fun afterRestoreRefreshesTheCampaignsThenThePhotometryData() = runTest {
        val sync = StartupSync(images, campaigns, photometry, backgroundScope)
        sync.start()
        testScheduler.runCurrent()
        order.clear()

        sync.afterRestore()
        testScheduler.runCurrent()

        assertEquals(listOf("campaigns", "photometry"), order)
        assertEquals(1, images.refreshCount, "the photos aren't user data")
    }
}
