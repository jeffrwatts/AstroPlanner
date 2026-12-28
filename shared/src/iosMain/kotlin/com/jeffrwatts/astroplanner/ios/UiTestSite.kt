package com.jeffrwatts.astroplanner.ios

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.site.model.ActiveSite
import com.jeffrwatts.astroplanner.site.model.NewSite
import kotlinx.coroutines.flow.first
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import platform.Foundation.NSUserDefaults

/**
 * The site the iOS UI tests observe from (iosApp/AstroPlannerUITests, docs/testing.md): a fixed
 * place, so results don't depend on where the simulator or device is. The UI tests run in their
 * own process and can't reach the app's code, so they launch it with `-uiTestSite`, and debug
 * builds call [select]; `-uiTestRestore` calls [restore]. Release builds never call either.
 */
object UiTestSite : KoinComponent {
    const val NAME = "Journey test site"

    /** The site selected before the first [select]: its id, or -1 for the device location. */
    private const val PREVIOUS_KEY = "uiTestPreviousSiteId"

    private val sites: SiteRepository by inject()
    private val defaults get() = NSUserDefaults.standardUserDefaults

    /** Adds the test site if needed and selects it, remembering what was selected before. */
    suspend fun select() {
        val id = testSiteId() ?: sites.addSite(NewSite(NAME, GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu"))
        if (defaults.objectForKey(PREVIOUS_KEY) == null) {
            val before = sites.observeActiveSite().first()
            defaults.setInteger((before as? ActiveSite.Saved)?.site?.id?.takeIf { it != id } ?: -1L, PREVIOUS_KEY)
        }
        sites.selectSavedSite(id)
    }

    /** Selects the site that was selected before [select] and deletes the test site. */
    suspend fun restore() {
        val previous = if (defaults.objectForKey(PREVIOUS_KEY) == null) -1L else defaults.integerForKey(PREVIOUS_KEY)
        if (previous >= 0) sites.selectSavedSite(previous) else sites.selectDeviceLocation()
        testSiteId()?.let { sites.deleteSite(it) }
        defaults.removeObjectForKey(PREVIOUS_KEY)
    }

    private suspend fun testSiteId(): Long? = sites.observeSavedSites().first().firstOrNull { it.name == NAME }?.id
}
