package com.jeffrwatts.astroplanner.core.sync

import com.jeffrwatts.astroplanner.campaigns.data.CampaignRepository
import com.jeffrwatts.astroplanner.image.data.ObjectImageRepository
import com.jeffrwatts.astroplanner.photometry.data.PhotometryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Refreshes the data the whole app works from (ADR 0041): the photo list, the campaigns, and the
 * photometry index with the added targets' files, so they are cached for offline use without
 * opening their screens. Each platform's entry point calls [start] after dependency injection; the
 * work runs in the application's [scope], so it doesn't depend on a screen being open and outlives
 * them all.
 *
 * The campaigns come before the photometry refresh: a star that is only in a campaign, not in the
 * index, has no entry until the campaigns are stored, and its file is fetched only once it has one.
 * Each refresh reports its own download failures; no screen shows them. The catalog isn't here:
 * the Objects screen refreshes it, because that screen shows the download and its errors.
 */
class StartupSync(
    private val images: ObjectImageRepository,
    private val campaigns: CampaignRepository,
    private val photometry: PhotometryRepository,
    private val scope: CoroutineScope,
) {
    private val started = MutableStateFlow(false)

    /** Starts the refreshes once per launch; later calls do nothing. */
    fun start() {
        if (!started.compareAndSet(expect = false, update = true)) return
        scope.launch { images.refresh() }
        refreshTargets()
    }

    /**
     * After a restore: the restored photometry targets get their entries and files, as at launch.
     * A backup keeps only which targets were added, not their data.
     */
    fun afterRestore() = refreshTargets()

    private fun refreshTargets() {
        scope.launch {
            campaigns.refresh()
            photometry.refresh()
        }
    }
}
