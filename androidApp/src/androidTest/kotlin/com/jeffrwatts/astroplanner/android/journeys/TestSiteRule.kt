package com.jeffrwatts.astroplanner.android.journeys

import com.jeffrwatts.astroplanner.astro.GeoLocation
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.site.model.ActiveSite
import com.jeffrwatts.astroplanner.site.model.NewSite
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.koin.core.context.GlobalContext

/** The site every journey observes from: a fixed place, so results don't depend on the device's location. */
const val TEST_SITE_NAME = "Journey test site"

/**
 * Adds and selects [TEST_SITE_NAME] (Mauna Kea, which has a dark night all year) before the
 * activity starts, and afterwards puts back the site that was selected and deletes the test site,
 * so a run on a developer's emulator leaves its data as it found it. Must be the outer rule.
 */
class TestSiteRule : TestRule {
    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            val sites: SiteRepository = GlobalContext.get().get()
            val before = runBlocking { sites.observeActiveSite().first() }
            val testSiteId = runBlocking {
                sites.observeSavedSites().first().firstOrNull { it.name == TEST_SITE_NAME }?.id
                    ?: sites.addSite(NewSite(TEST_SITE_NAME, GeoLocation(19.8207, -155.4681, 4205.0), "Pacific/Honolulu"))
            }
            runBlocking { sites.selectSavedSite(testSiteId) }
            try {
                base.evaluate()
            } finally {
                runBlocking {
                    when (before) {
                        is ActiveSite.Saved -> if (before.site.id != testSiteId) sites.selectSavedSite(before.site.id) else sites.selectDeviceLocation()
                        else -> sites.selectDeviceLocation()
                    }
                    sites.deleteSite(testSiteId)
                }
            }
        }
    }
}
