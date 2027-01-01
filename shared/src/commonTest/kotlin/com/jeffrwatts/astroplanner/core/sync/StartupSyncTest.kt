package com.jeffrwatts.astroplanner.core.sync

import com.jeffrwatts.astroplanner.image.data.FakeObjectImageRepository
import com.jeffrwatts.astroplanner.photometry.data.FakePhotometryRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class StartupSyncTest {

    private val images = FakeObjectImageRepository()
    private val photometry = FakePhotometryRepository()

    @Test
    fun startRefreshesThePhotosAndThePhotometryDataOnce() = runTest {
        val sync = StartupSync(images, photometry, backgroundScope)

        sync.start()
        sync.start()
        testScheduler.runCurrent()

        assertEquals(1, images.refreshCount)
        assertEquals(1, photometry.refreshCount)
    }

    @Test
    fun nothingRefreshesUntilStarted() = runTest {
        StartupSync(images, photometry, backgroundScope)
        testScheduler.runCurrent()

        assertEquals(0, images.refreshCount)
        assertEquals(0, photometry.refreshCount)
    }
}
