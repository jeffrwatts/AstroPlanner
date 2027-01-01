package com.jeffrwatts.astroplanner.core.sync

import com.jeffrwatts.astroplanner.image.data.ObjectImageRepository
import com.jeffrwatts.astroplanner.photometry.data.PhotometryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Refreshes the data the whole app works from, once per launch (ADR 0041): the photo list, and the
 * photometry index with the added targets' files, so they are cached for offline use without
 * opening their screens. Each platform's entry point starts it after dependency injection, in the
 * application's [scope], so it doesn't depend on a screen being open and outlives them all.
 *
 * Each refresh reports its own download failures; no screen shows them. The catalog isn't here:
 * the Objects screen refreshes it, because that screen shows the download and its errors.
 */
class StartupSync(
    private val images: ObjectImageRepository,
    private val photometry: PhotometryRepository,
    private val scope: CoroutineScope,
) {
    private val started = MutableStateFlow(false)

    /** Starts the refreshes; later calls do nothing. */
    fun start() {
        if (!started.compareAndSet(expect = false, update = true)) return
        scope.launch { images.refresh() }
        scope.launch { photometry.refresh() }
    }
}
