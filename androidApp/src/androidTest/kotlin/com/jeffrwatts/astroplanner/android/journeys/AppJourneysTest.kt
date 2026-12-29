package com.jeffrwatts.astroplanner.android.journeys

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jeffrwatts.astroplanner.android.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Journeys through the real app, network included: the catalog and the photometry index come
 * from the public bucket, as on a user's phone. Nothing here calls the lookup service, so no
 * App Check token is needed. Waits are generous for a first launch on a slow connection.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AppJourneysTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(TestSiteRule()).around(compose)

    @Test
    fun skyShowsTheNightAtTheChosenSite() {
        // The date header (with its arrows to other nights) appears once the catalog is loaded,
        // with the site on its first line.
        compose.waitUntilAtLeastOneExists(hasContentDescription("Next night"), CATALOG_TIMEOUT)
        compose.waitUntilAtLeastOneExists(hasText(TEST_SITE_NAME), TIMEOUT)
    }

    @Test
    fun theSiteLineOpensTheSiteSheet() {
        compose.waitUntilAtLeastOneExists(hasContentDescription("Next night"), CATALOG_TIMEOUT)
        compose.onNode(hasContentDescription("Change observing site", substring = true)).performClick()
        compose.waitUntilAtLeastOneExists(hasText("Observing site"), TIMEOUT)
        compose.waitUntilAtLeastOneExists(hasText("Add or edit sites"), TIMEOUT)
    }

    @Test
    fun searchingSkyOpensAnObjectsDetails() {
        compose.waitUntilAtLeastOneExists(hasContentDescription("Next night"), CATALOG_TIMEOUT)
        compose.onNode(hasContentDescription("Search")).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Andromeda")
        compose.waitUntilAtLeastOneExists(hasText("Andromeda Galaxy"), TIMEOUT)
        compose.onNode(hasText("Andromeda Galaxy")).performClick()
        // Object Details: its Field of view button, and the night's dark hours at the test site.
        compose.waitUntilAtLeastOneExists(hasText("Field of view"), TIMEOUT)
        compose.waitUntilAtLeastOneExists(hasText("Dark ", substring = true), TIMEOUT)
    }

    @Test
    fun photometrySearchFindsAVariableStar() {
        compose.onNode(hasText("Photometry") and hasClickAction()).performClick()
        // The button on an empty tab, or the search icon once targets are added.
        compose.waitUntilAtLeastOneExists(hasText("Find a variable star") or hasContentDescription("Find a variable star"), TIMEOUT)
        compose.onAllNodes(hasText("Find a variable star") or hasContentDescription("Find a variable star")).onFirst().performClick()
        compose.onNode(hasSetTextAction()).performTextInput("MP UMa")
        // The first launch downloads the index (about 0.7 MB) before it can search.
        compose.waitUntilAtLeastOneExists(hasText("MP UMa") and !hasSetTextAction(), INDEX_TIMEOUT)
    }

    @Test
    fun photometrySearchOffersCampaigns() {
        compose.onNode(hasText("Photometry") and hasClickAction()).performClick()
        compose.waitUntilAtLeastOneExists(hasText("AAVSO campaigns") or hasContentDescription("Find a variable star"), TIMEOUT)
        compose.onAllNodes(hasText("AAVSO campaigns") or hasContentDescription("Find a variable star")).onFirst().performClick()
        compose.onNode(hasText("Campaigns") and hasClickAction()).performClick()
        compose.waitUntilAtLeastOneExists(hasText("Campaign or star name"), TIMEOUT)
    }

    @Test
    fun toolsOpensBackUpAndRestore() {
        compose.onNode(hasText("Tools") and hasClickAction()).performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Back up and restore"))
        compose.onNode(hasText("Back up and restore") and hasClickAction()).performClick()
        compose.waitUntilAtLeastOneExists(hasText("Save a backup"), TIMEOUT)
        compose.onNode(hasText("Restore from a backup") and hasClickAction()).assertExists()
    }

    @Test
    fun addSiteOpensTheMapAndCancels() {
        compose.onNode(hasText("Tools") and hasClickAction()).performClick()
        compose.onNode(hasText("Sites") and hasClickAction()).performClick()
        compose.waitUntilAtLeastOneExists(hasText("Add site"), TIMEOUT)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Add site"))
        compose.onNode(hasText("Add site") and hasClickAction()).performClick()
        compose.waitUntilAtLeastOneExists(hasText("Search for a place"), TIMEOUT)
        compose.onNode(hasContentDescription("Cancel")).performClick()
        compose.waitUntilAtLeastOneExists(hasText("Add site"), TIMEOUT)
    }

    private companion object {
        const val TIMEOUT = 10_000L
        const val CATALOG_TIMEOUT = 60_000L
        const val INDEX_TIMEOUT = 120_000L
    }
}
